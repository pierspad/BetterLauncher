package app.olauncher

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.ui.ReorderController

/** Uses real drag events, including bottom-aligned icons, and isolated persisted settings. */
fun runShortcutIconOrderRegression(context: Context) {
    val prefs = Prefs(context)
    for (count in 2..Constants.SHORTCUT_COUNT) {
        prefs.resetToDefaults()
        // Both explicit targets (with activity/profile identity) and implicit system actions.
        prefs.setShortcutTarget(0, "app.gallery", "app.gallery.Photos", "UserHandle{10}", "Gallery")
        val original = (0 until Constants.SHORTCUT_COUNT).map(prefs::readIconSlot)
        val parent = LinearLayout(context)
        val rows = (0 until Constants.SHORTCUT_COUNT).map { index ->
            ImageView(context).also {
                parent.addView(it)
                it.visibility = if (index < Constants.SHORTCUT_COUNT - count) View.INVISIBLE else View.VISIBLE
                it.layout(0, index * 100, 100, (index + 1) * 100)
            }
        }
        val controller = ReorderController(rows, prefs::reorderIconSlots, {}, {})
        controller.enable()
        fun drag(from: Int, to: Int) {
            val row = rows[Constants.SHORTCUT_COUNT - count + from]
            val start = row.top + 50f
            val end = start + (to - from) * 100f
            listOf(MotionEvent.ACTION_DOWN to start, MotionEvent.ACTION_MOVE to end, MotionEvent.ACTION_UP to end)
                .forEach { (action, y) ->
                    val event = MotionEvent.obtain(0, 100, action, 50f, y, 0)
                    try { check(row.dispatchTouchEvent(event)) } finally { event.recycle() }
                }
        }
        // First -> fifth when count == 5; also exercise all other visible counts.
        drag(0, count - 1)
        val order = (1 until count).toList() + 0
        val expected = order.map { original[it] } + original.drop(count)
        check((0 until Constants.SHORTCUT_COUNT).map(Prefs(context)::readIconSlot) == expected) {
            "Icon, action, or custom app identity did not follow drag with $count icons"
        }
        val backup = prefs.exportToJson()
        prefs.resetToDefaults()
        check(prefs.importFromJson(backup))
        check((0 until Constants.SHORTCUT_COUNT).map(prefs::readIconSlot) == expected) {
            "Reordered actions did not survive backup restore"
        }
        drag(count - 1, 0)
        check((0 until Constants.SHORTCUT_COUNT).map(prefs::readIconSlot) == original)
        // A default action must travel too, even without any explicit app target.
        prefs.clearShortcutTarget(0)
        val defaults = (0 until Constants.SHORTCUT_COUNT).map(prefs::readIconSlot)
        drag(0, count - 1)
        check(prefs.getShortcutDefaultAction(count - 1) == Constants.SHORTCUT_ACTION_BROWSER)
        check(prefs.readIconSlot(count - 1) == defaults[0])
        prefs.resetShortcutIcon(count - 1)
        check(prefs.getShortcutDefaultAction(count - 1) == count - 1)
        check(prefs.getShortcutIconIndex(count - 1) == Constants.SHORTCUT_DEFAULT_ICONS[count - 1])
        check(prefs.getShortcutTargetPackage(count - 1).isEmpty())
        controller.disable()
    }
    prefs.resetToDefaults()
}
