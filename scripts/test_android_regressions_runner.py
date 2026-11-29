"""The Android runner must fail closed, even when am instrument exits successfully."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


class AndroidRegressionRunnerTest(unittest.TestCase):
    def test_results_and_crash_diagnostics(self):
        passes = "\n".join(f"PASS: case {i}" for i in range(15))
        cases = [
            (passes, 0, True),
            ("INSTRUMENTATION_RESULT: shortMsg=Process crashed.", 0, False),
            ("\n".join(passes.splitlines()[:-1]), 0, False),
            (passes + "\nFAIL: invariant violated", 0, False),
            (passes + "\nINSTRUMENTATION_FAILED", 0, False),
            (passes, 1, False),
        ]
        runner = Path(__file__).with_name("run-android-regressions.sh")
        for result, status, succeeds in cases:
            with self.subTest(result=result, status=status), tempfile.TemporaryDirectory() as temp:
                root = Path(temp)
                (root / "scripts").mkdir()
                (root / "bin").mkdir()
                shutil.copy(runner, root / "scripts" / runner.name)
                adb = root / "bin" / "adb"
                adb.write_text('''#!/bin/sh
case "$1" in
    logcat) echo 'FATAL EXCEPTION: main'; echo 'Fixture crash details' ;;
    install) echo Success ;;
    shell) printf '%s\\n' "$FAKE_RESULT"; exit "$FAKE_STATUS" ;;
    *) exit 2 ;;
esac
''')
                adb.chmod(0o755)
                env = dict(os.environ, PATH=f"{root / 'bin'}:{os.environ['PATH']}",
                           FAKE_RESULT=result, FAKE_STATUS=str(status))
                completed = subprocess.run(["bash", str(root / "scripts" / runner.name)],
                                           env=env, capture_output=True, text=True, timeout=10)
                self.assertEqual(completed.returncode == 0, succeeds, completed.stdout + completed.stderr)
                report = root / "app/build/reports/android-regressions"
                self.assertEqual((report / "instrumentation.txt").read_text().strip(), result)
                self.assertIn("Fixture crash details", (report / "logcat.txt").read_text())
                if not succeeds:
                    self.assertIn("FATAL EXCEPTION", completed.stdout)


if __name__ == "__main__":
    unittest.main()
