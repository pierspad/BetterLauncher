package app.olauncher.ui

import android.graphics.drawable.Drawable
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Cache hits bind immediately; cold icon/package/SVG work never blocks the home UI. */
internal class HomeIconLoader(private val scope: CoroutineScope) {
    private val jobs = mutableMapOf<TextView, Job>()

    fun cancel(view: TextView) { jobs.remove(view)?.cancel() }

    fun clear() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    fun bind(view: TextView, cached: Drawable?, load: () -> Drawable?) {
        cancel(view)
        apply(view, cached)
        if (cached != null) return
        jobs[view] = scope.launch {
            val icon = withContext(dispatcher) { load() }
            // Cancellation also prevents a late result from replacing a rebound slot.
            apply(view, icon)
        }
    }

    private fun apply(view: TextView, icon: Drawable?) {
        icon?.let {
            val size = (view.textSize * 1.2).toInt()
            it.setBounds(0, 0, size, size)
        }
        view.setCompoundDrawables(icon, null, null, null)
        view.compoundDrawablePadding = (8 * view.resources.displayMetrics.density).toInt()
    }

    companion object {
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        private val dispatcher = Dispatchers.IO.limitedParallelism(2)
    }
}
