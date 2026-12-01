import hashlib
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock

from publish_google_play import publish


class PublishTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.bundle = Path(self.temp.name) / 'test.aab'
        self.bundle.write_bytes(b'synthetic bundle')
        self.digest = hashlib.sha256(self.bundle.read_bytes()).hexdigest()
        self.session = Mock()

    def respond(self, *responses):
        self.session.request.side_effect = [
            Mock(ok=True, content=b'json', json=Mock(return_value=value)) for value in responses
        ]

    def test_uploads_new_bundle_and_replaces_pending_review(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]}, {},
                     {'versionCode': 134}, {}, {})
        self.assertEqual(publish(self.session, self.bundle, 'beta', 'completed', 'v1.5.1-dev.1'), '134')
        calls = self.session.request.call_args_list
        self.assertEqual(calls[4].kwargs['json']['releases'][0]['versionCodes'], ['134'])
        self.assertEqual(calls[5].kwargs['params'], {'changesInReviewBehavior': 'CANCEL_IN_REVIEW_AND_SUBMIT'})
        self.assertFalse(any(call.args[0] == 'DELETE' for call in calls))

    def test_rescues_changes_not_sent_for_review_error(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]}, {},
                     {'versionCode': 134}, {})
        failed = Mock(
            ok=False,
            status_code=400,
            json=Mock(return_value={
                'error': {
                    'message': 'Changes cannot be sent for review automatically. '
                               'Please set the query parameter changesNotSentForReview to true. '
                               'Once committed, the changes in this edit can be sent for review '
                               'from the Google Play Console UI.'
                }
            })
        )
        succeeded = Mock(ok=True, content=b'json', json=Mock(return_value={'id': 'edit'}))
        self.session.request.side_effect = [*self.session.request.side_effect, failed, succeeded]
        self.assertEqual(publish(self.session, self.bundle, 'beta', 'completed', 'v1.5.1-dev.1'), '134')
        calls = self.session.request.call_args_list
        self.assertEqual(calls[5].kwargs['params'], {'changesInReviewBehavior': 'CANCEL_IN_REVIEW_AND_SUBMIT'})
        self.assertEqual(calls[6].kwargs['params'], {'changesNotSentForReview': 'true'})
        self.assertFalse(any(call.args[0] == 'DELETE' for call in calls))

    def test_explicit_changes_not_sent_for_review_flag(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]}, {},
                     {'versionCode': 134}, {}, {})
        self.assertEqual(
            publish(self.session, self.bundle, 'beta', 'completed', 'v1.5.1-dev.1',
                    changes_not_sent_for_review=True),
            '134'
        )
        calls = self.session.request.call_args_list
        self.assertEqual(calls[5].kwargs['params'], {'changesNotSentForReview': 'true'})
        self.assertFalse(any(call.args[0] == 'DELETE' for call in calls))

    def test_promotes_uploaded_bundle_to_production_without_reupload(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}, {'track': 'production'}]},
                     {'bundles': [{'versionCode': 133, 'sha256': self.digest}]}, {}, {})
        self.assertEqual(publish(self.session, self.bundle, 'production', 'completed', 'v1.5.0'), '133')
        calls = self.session.request.call_args_list
        self.assertFalse(any('/upload/' in call.args[1] for call in calls))
        self.assertEqual(calls[3].kwargs['json']['track'], 'production')
        self.assertEqual(calls[3].kwargs['json']['releases'][0]['versionCodes'], ['133'])

    def test_already_published_release_is_idempotent(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'production', 'releases': [
            {'versionCodes': ['133'], 'status': 'completed'}]}]},
            {'bundles': [{'versionCode': 133, 'sha256': self.digest}]}, {})
        self.assertEqual(publish(self.session, self.bundle, 'production', 'completed', 'v1.5.0'), '133')
        calls = self.session.request.call_args_list
        self.assertEqual(calls[-1].args[0], 'DELETE')
        self.assertFalse(any(call.args[0] == 'PUT' or call.args[1].endswith(':commit') for call in calls))

    def test_prereleases_cannot_reach_production(self):
        with self.assertRaises(ValueError):
            publish(self.session, self.bundle, 'production', 'completed', 'v1.5.1-dev.1')
        self.session.request.assert_not_called()

    def test_invalid_track_never_contacts_google(self):
        with self.assertRaises(ValueError):
            publish(self.session, self.bundle, 'wear:production', 'completed', 'v1.5.0')
        self.session.request.assert_not_called()

    def test_missing_track_discards_edit_without_upload(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]}, {})
        with self.assertRaises(ValueError):
            publish(self.session, self.bundle, 'production', 'draft', 'v1.5.0')
        self.assertEqual(self.session.request.call_args_list[-1].args[0], 'DELETE')
        self.assertEqual(len(self.session.request.call_args_list), 3)

    def test_rejected_upload_does_not_commit(self):
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]}, {})
        failed = Mock(ok=False, status_code=403, json=Mock(return_value={'error': {'message': 'Permission denied'}}))
        self.session.request.side_effect = [
            *self.session.request.side_effect, failed,
            Mock(ok=True, content=b'', json=Mock(return_value={})),
        ]
        with self.assertRaisesRegex(RuntimeError, 'Permission denied'):
            publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0')
        self.assertFalse(any(call.args[1].endswith(':commit') for call in self.session.request.call_args_list))
        self.assertEqual(self.session.request.call_args_list[-1].args[0], 'DELETE')

    def test_invalid_status_never_contacts_google(self):
        with self.assertRaises(ValueError):
            publish(self.session, self.bundle, 'beta', 'unexpected', 'v1.5.0')
        self.session.request.assert_not_called()

    def metadata(self, locale='en-US'):
        root = Path(self.temp.name) / 'metadata'
        folder = root / locale
        folder.mkdir(parents=True)
        (folder / 'title.txt').write_text('Title')
        (folder / 'short_description.txt').write_text('Short')
        (folder / 'full_description.txt').write_text('Full')
        return root

    def test_invalid_listing_rejected_before_network(self):
        root = self.metadata()
        (root / 'en-US' / 'title.txt').write_text('x' * 31)
        with self.assertRaisesRegex(ValueError, '30-character'):
            publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0', root, ['en-US'])
        self.session.request.assert_not_called()

    def test_listing_update_merges_video_and_commits_even_if_release_same(self):
        root = self.metadata()
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta', 'releases': [
            {'versionCodes': ['134'], 'status': 'draft'}]}]},
            {'bundles': [{'versionCode': 134, 'sha256': self.digest}]},
            {'listings': [{'language': 'en-US', 'title': 'Old', 'shortDescription': 'Short',
                           'fullDescription': 'Full', 'video': 'https://video', 'other': 'keep'}]},
            {}, {})
        self.assertEqual(publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0', root,
                                 ['en-US']), '134')
        calls = self.session.request.call_args_list
        listing_put = next(call for call in calls if call.args[0] == 'PUT' and '/listings/' in call.args[1])
        self.assertEqual(listing_put.kwargs['json'], {
            'language': 'en-US', 'title': 'Title', 'shortDescription': 'Short',
            'fullDescription': 'Full', 'video': 'https://video', 'other': 'keep'})
        self.assertTrue(any(call.args[1].endswith(':commit') for call in calls))

    def test_unchanged_listing_and_release_discards_edit(self):
        root = self.metadata()
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta', 'releases': [
            {'versionCodes': ['134'], 'status': 'draft'}]}]},
            {'bundles': [{'versionCode': 134, 'sha256': self.digest}]},
            {'listings': [{'language': 'en-US', 'title': 'Title', 'shortDescription': 'Short',
                           'fullDescription': 'Full', 'video': 'https://video'}]}, {})
        publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0', root, ['en-US'])
        calls = self.session.request.call_args_list
        self.assertEqual(calls[-1].args[0], 'DELETE')
        self.assertFalse(any(call.args[0] == 'PUT' or call.args[1].endswith(':commit') for call in calls))

    def test_all_selected_locales_validate_before_network(self):
        root = self.metadata()
        for content in (None, '', 'x' * 81):
            with self.subTest(content=content):
                folder = root / 'it-IT'
                folder.mkdir(exist_ok=True)
                (folder / 'title.txt').write_text('Titolo')
                (folder / 'full_description.txt').write_text('Descrizione')
                short = folder / 'short_description.txt'
                if content is not None:
                    short.write_text(content)
                with self.assertRaises(ValueError):
                    publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0',
                            root, ['en-US', 'it-IT'])
                self.session.request.assert_not_called()

    def test_creates_selected_locale_without_touching_other_languages(self):
        root = self.metadata('it-IT')
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta', 'releases': [
            {'versionCodes': ['134'], 'status': 'draft'}]}]},
            {'bundles': [{'versionCode': 134, 'sha256': self.digest}]},
            {'listings': [{'language': 'de-DE', 'title': 'Existing German listing'}]}, {}, {})
        publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0', root, ['it-IT'])
        writes = [call for call in self.session.request.call_args_list if call.args[0] == 'PUT']
        self.assertEqual(len(writes), 1)
        self.assertTrue(writes[0].args[1].endswith('/listings/it-IT'))
        self.assertEqual(writes[0].kwargs['json']['language'], 'it-IT')

    def screenshots(self):
        root = self.metadata()
        folder = root / "en-US" / "images" / "phoneScreenshots"
        folder.mkdir(parents=True)
        for name, content in (("02.jpg", b"\xff\xd8second"), ("01.jpg", b"\xff\xd8first")):
            (folder / name).write_bytes(content)
        return root

    def test_unchanged_screenshots_leave_the_edit_uncommitted(self):
        root = self.screenshots()
        existing = [{"sha256": hashlib.sha256(b"\xff\xd8" + name).hexdigest()}
                    for name in (b"first", b"second")]
        self.respond({"id": "edit"}, {"tracks": [{"track": "beta", "releases": [
            {"versionCodes": ["134"], "status": "draft"}]}]},
            {"bundles": [{"versionCode": 134, "sha256": self.digest}]},
            {"listings": [{"language": "en-US", "title": "Title",
                           "shortDescription": "Short", "fullDescription": "Full"}]},
            {"images": existing}, {})
        publish(self.session, self.bundle, "beta", "draft", "v1.5.0", root, ["en-US"],
                sync_screenshots=True)
        calls = self.session.request.call_args_list
        self.assertFalse(any(call.args[1].endswith(":commit") for call in calls))
        self.assertEqual(calls[-1].args[0], "DELETE")

    def test_replaces_only_english_phone_images_in_filename_order(self):
        root = self.screenshots()
        self.respond({"id": "edit"}, {"tracks": [{"track": "production", "releases": [
            {"versionCodes": ["134"], "status": "completed"}]}]},
            {"bundles": [{"versionCode": 134, "sha256": self.digest}]},
            {"listings": [{"language": "en-US", "title": "Title",
                           "shortDescription": "Short", "fullDescription": "Full"}]},
            {"images": [{"sha256": "old"}]}, {}, {}, {}, {})
        publish(self.session, self.bundle, "production", "completed", "v1.5.0", root, ["en-US"],
                sync_screenshots=True)
        calls = self.session.request.call_args_list
        self.assertEqual(calls[5].args[0], "DELETE")
        self.assertTrue(calls[5].args[1].endswith("/listings/en-US/phoneScreenshots"))
        self.assertEqual([call.kwargs["data"] for call in calls[6:8]],
                         [b"\xff\xd8first", b"\xff\xd8second"])
        self.assertTrue(all("/upload/" in call.args[1] for call in calls[6:8]))
        self.assertTrue(calls[-1].args[1].endswith(":commit"))

    def test_localized_screenshots_are_synced_even_when_english_is_unchanged(self):
        root = self.screenshots()
        self.metadata("it-IT")
        folder = root / "it-IT" / "images" / "phoneScreenshots"
        folder.mkdir(parents=True)
        (folder / "01.jpg").write_bytes(b"\xff\xd8italian-first")
        (folder / "02.jpg").write_bytes(b"\xff\xd8italian-second")
        english = [{"sha256": hashlib.sha256(b"\xff\xd8" + name).hexdigest()}
                   for name in (b"first", b"second")]
        listings = [{"language": language, "title": "Title", "shortDescription": "Short", "fullDescription": "Full"}
                    for language in ("en-US", "it-IT")]
        self.respond({"id": "edit"}, {"tracks": [{"track": "production", "releases": [
            {"versionCodes": ["134"], "status": "completed"}]}]},
            {"bundles": [{"versionCode": 134, "sha256": self.digest}]}, {"listings": listings},
            {"images": english}, {"images": []}, {}, {}, {}, {})
        publish(self.session, self.bundle, "production", "completed", "v1.5.0", root,
                ["en-US", "it-IT"], sync_screenshots=True)
        uploads = [call for call in self.session.request.call_args_list
                   if call.args[0] == "POST" and "/upload/" in call.args[1]]
        self.assertEqual(len(uploads), 2)
        self.assertTrue(all("/listings/it-IT/phoneScreenshots" in call.args[1] for call in uploads))
        self.assertEqual([call.kwargs["data"] for call in uploads],
                         [b"\xff\xd8italian-first", b"\xff\xd8italian-second"])

    def test_incomplete_localized_images_fail_before_opening_an_edit(self):
        root = self.screenshots()
        self.metadata("it-IT")
        folder = root / "it-IT" / "images" / "phoneScreenshots"
        folder.mkdir(parents=True)
        (folder / "01.jpg").write_bytes(b"\xff\xd8single")
        with self.assertRaisesRegex(ValueError, "JPEG phone screenshots for it-IT"):
            publish(self.session, self.bundle, "production", "completed", "v1.5.0", root,
                    ["en-US", "it-IT"], sync_screenshots=True)
        self.session.request.assert_not_called()

    def test_missing_screenshots_fail_before_opening_play_edit(self):
        root = self.metadata()
        with self.assertRaisesRegex(ValueError, "JPEG phone screenshots"):
            publish(self.session, self.bundle, "production", "completed", "v1.5.0", root,
                    ["en-US"], sync_screenshots=True)
        self.session.request.assert_not_called()

    def test_listing_failure_discards_edit(self):
        root = self.metadata()
        self.respond({'id': 'edit'}, {'tracks': [{'track': 'beta'}]},
                     {'bundles': [{'versionCode': 134, 'sha256': self.digest}]}, {})
        failed = Mock(ok=False, status_code=500,
                      json=Mock(return_value={'error': {'message': 'Listing failed'}}))
        self.session.request.side_effect = [*self.session.request.side_effect, failed,
            Mock(ok=True, content=b'', json=Mock(return_value={}))]
        with self.assertRaisesRegex(RuntimeError, 'Listing failed'):
            publish(self.session, self.bundle, 'beta', 'draft', 'v1.5.0', root, ['en-US'])
        calls = self.session.request.call_args_list
        self.assertEqual(calls[-1].args[0], 'DELETE')
        self.assertFalse(any(call.args[1].endswith(':commit') for call in calls))


if __name__ == '__main__':
    unittest.main()
