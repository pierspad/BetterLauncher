package app.olauncher.ui

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.InsetDrawable
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.Window
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.ItemTouchHelper
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Folder
import app.olauncher.databinding.DialogGroupAppsBinding
import app.olauncher.helper.FontHelper
import app.olauncher.helper.FuzzySearch
import app.olauncher.helper.SearchMode
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr

internal fun showGroupAppsPicker(
    inflater: LayoutInflater,
    folder: Folder,
    candidates: List<AppModel.App>,
    searchMode: SearchMode,
    orderLocked: Boolean = false,
    onSave: (Folder) -> Unit,
): Dialog {
    val binding = DialogGroupAppsBinding.inflate(inflater)
    val context = inflater.context
    val selection = GroupAppsSelection(folder.apps, orderLocked)
    val apps = candidates.map { app ->
        GroupApp("${app.appPackage}|${app.user}", app.appLabel)
    }.distinctBy { it.key }

    lateinit var dragHelper: ItemTouchHelper
    val adapter = GroupAppsAdapter(selection, apps) { holder -> dragHelper.startDrag(holder) }
    binding.groupAppsList.layoutManager = LinearLayoutManager(context)
    binding.groupAppsList.adapter = adapter
    dragHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun isLongPressDragEnabled() = false
        override fun getDragDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int =
            if (!selection.orderLocked && !adapter.searching && viewHolder.bindingAdapterPosition.let { adapter.getItemOrNull(it)?.key?.let(selection::contains) == true }) super.getDragDirs(recyclerView, viewHolder) else 0
        override fun canDropOver(recyclerView: RecyclerView, current: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) =
            adapter.getItemOrNull(target.bindingAdapterPosition)?.key?.let(selection::contains) == true
        override fun onMove(recyclerView: RecyclerView, source: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = source.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            val fromKey = adapter.getItemOrNull(from)?.key ?: return false
            val toKey = adapter.getItemOrNull(to)?.key ?: return false
            if (!selection.move(fromKey, toKey)) return false
            adapter.refresh()
            return true
        }
        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit
    })
    dragHelper.attachToRecyclerView(binding.groupAppsList)
    binding.groupAppsTitle.text = folder.name
    binding.groupAppsOrderHint.text = context.getString(
        if (orderLocked) R.string.lock_layout_summary else R.string.group_apps_order_hint
    )
    ViewCompat.setAccessibilityHeading(binding.groupAppsTitle, true)
    binding.groupAppsSearch.doAfterTextChanged { query ->
        adapter.searching = !query.isNullOrBlank()
        binding.groupAppsOrderHint.isVisible = !adapter.searching
        val prepared = FuzzySearch.prepareQuery(query.toString())
        adapter.setFilter(if (query.isNullOrBlank()) {
            { true }
        } else {
            { app ->
                FuzzySearch.score(app.preparedLabel, prepared, searchMode) >= 0
            }
        })
    }
    adapter.refresh()

    val dialog = Dialog(context)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setContentView(binding.root)
    dialog.window?.setBackgroundDrawable(InsetDrawable(Color.TRANSPARENT.toDrawable(), 10.dpToPx()))
    binding.root.requestFocus()
    binding.groupAppsSave.setOnClickListener {
        onSave(folder.copy(apps = selection.keys.toMutableList()))
        dialog.dismiss()
    }
    binding.groupAppsCancel.setOnClickListener { dialog.dismiss() }
    dialog.show()
    dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    return dialog
}

internal data class GroupApp(val key: String, val label: String) {
    val preparedLabel = FuzzySearch.prepareLabel(label)
}

internal class GroupAppsSelection(initialKeys: List<String>, val orderLocked: Boolean = false) {
    val keys: MutableList<String> = initialKeys.distinct().toMutableList()

    fun contains(key: String) = key in keys

    fun toggle(key: String, checked: Boolean) {
        if (checked) {
            if (key !in keys) keys.add(key)
        } else keys.remove(key)
    }

    fun move(fromKey: String, toKey: String): Boolean {
        if (orderLocked) return false
        val from = keys.indexOf(fromKey)
        val to = keys.indexOf(toKey)
        if (from < 0 || to < 0 || from == to) return false
        keys.add(to, keys.removeAt(from))
        return true
    }

    fun ordered(apps: List<GroupApp>): List<GroupApp> =
        apps.sortedBy { if (it.key in keys) keys.indexOf(it.key) else Int.MAX_VALUE }
}

private class GroupAppsAdapter(
    private val selection: GroupAppsSelection,
    private val allApps: List<GroupApp>,
    private val startDrag: (Holder) -> Unit,
) :
    ListAdapter<GroupApp, GroupAppsAdapter.Holder>(object : DiffUtil.ItemCallback<GroupApp>() {
        override fun areItemsTheSame(oldItem: GroupApp, newItem: GroupApp) = oldItem.key == newItem.key
        override fun areContentsTheSame(oldItem: GroupApp, newItem: GroupApp) = oldItem == newItem
    }) {

    class Holder(val checkbox: AppCompatCheckBox) : RecyclerView.ViewHolder(checkbox)

    var searching = false
    private var filter: (GroupApp) -> Boolean = { true }

    fun setFilter(filter: (GroupApp) -> Boolean) {
        this.filter = filter
        refresh()
    }

    fun refresh() = submitList(orderedApps(allApps.filter(filter)))

    fun getItemOrNull(position: Int): GroupApp? = currentList.getOrNull(position)

    fun orderedApps(apps: List<GroupApp>): List<GroupApp> = selection.ordered(apps)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(
        AppCompatCheckBox(parent.context).apply {
            val color = context.getColorFromAttr(R.attr.primaryColor)
            layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            minimumHeight = 52.dpToPx()
            textSize = 16f
            setPaddingRelative(8.dpToPx(), 8.dpToPx(), 8.dpToPx(), 8.dpToPx())
            setTextColor(color)
            buttonTintList = ColorStateList.valueOf(color)
            FontHelper.applyTo(this)
        }
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val app = getItem(position)
        holder.checkbox.apply {
            setOnCheckedChangeListener(null)
            text = app.label
            isChecked = selection.contains(app.key)
            setOnCheckedChangeListener { _, checked ->
                selection.toggle(app.key, checked)
                refresh()
            }
            setOnLongClickListener {
                if (selection.contains(app.key)) startDrag(holder)
                selection.contains(app.key)
            }
        }
    }
}
