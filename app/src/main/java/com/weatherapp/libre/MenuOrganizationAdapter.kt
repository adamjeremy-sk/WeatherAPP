// The rows of Organize Menu: a section with its switch and the mark of the start section, or a separator.
package com.weatherapp.libre

import com.weatherapp.theme.ColorPalette
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.databinding.ItemMenuOrganizationRowBinding

/** [defaultSubTab] is the start section, [InlineSubTab.CURRENT] for none. [startDrag] is asked for when a finger touches the handle of a row. */
class MenuOrganizationAdapter(
    private val context: Context,
    private val items: MutableList<String>,
    private val enabledFlags: MutableMap<InlineSubTab, Boolean>,
    private var defaultSubTab: InlineSubTab,
    private val palette: ColorPalette,
    private val onItemReordered: () -> Unit,
    private val onDefaultChanged: (InlineSubTab) -> Unit,
    private val startDrag: (RecyclerView.ViewHolder) -> Unit
) : RecyclerView.Adapter<MenuOrganizationAdapter.ViewHolder>() {

    companion object {
        const val VIEW_TYPE_TAB = 0
        const val VIEW_TYPE_SEPARATOR = 1
    }

    fun getItemList(): List<String> = items

    fun updateItems(newItems: List<String>) {
        val copy = newItems.toList()
        items.clear()
        items.addAll(copy)
        notifyDataSetChanged()
    }

    fun moveItem(fromPosition: Int, toPosition: Int) {
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                java.util.Collections.swap(items, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                java.util.Collections.swap(items, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
        onItemReordered()
    }

    override fun getItemViewType(position: Int): Int {
        return if (items[position] == SECTION_SEPARATOR) VIEW_TYPE_SEPARATOR else VIEW_TYPE_TAB
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemMenuOrganizationRowBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position], getItemViewType(position))
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(
        private val binding: ItemMenuOrganizationRowBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(itemKey: String, viewType: Int) {
            binding.cardOrgRow.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
            binding.cardOrgRow.strokeColor = palette.dividerColor
            binding.ivDragHandle.setColorFilter(palette.brandPrimary)
            dragByTheHandle()

            if (viewType == VIEW_TYPE_SEPARATOR) {
                binding.tvOrgItemName.text = context.getString(R.string.label_separator)
                binding.tvOrgItemName.setTextColor(palette.textSecondary)
                binding.tvDefaultBadge.visibility = View.GONE
                binding.switchOrgItemEnabled.visibility = View.GONE
            } else {
                bindSection(InlineSubTab.valueOf(itemKey))
            }
        }

        /** The touch ends here, so that a slow drag is no long press on the row. */
        @SuppressLint("ClickableViewAccessibility") // a tap on the handle does nothing
        private fun dragByTheHandle() = binding.ivDragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) startDrag(this)
            true
        }

        private fun bindSection(section: InlineSubTab) {
            binding.tvOrgItemName.setText(section.nameRes())
            binding.tvOrgItemName.setTextColor(palette.textPrimary)
            binding.tvDefaultBadge.visibility = if (section == defaultSubTab) View.VISIBLE else View.GONE
            binding.tvDefaultBadge.setTextColor(palette.brandPrimary)

            binding.switchOrgItemEnabled.setOnCheckedChangeListener(null)
            binding.switchOrgItemEnabled.isChecked = isShown(section)
            binding.switchOrgItemEnabled.setOnCheckedChangeListener { _, isChecked ->
                enabledFlags[section] = isChecked
                describe(section)
                onItemReordered()
            }

            binding.cardOrgRow.setOnClickListener { binding.switchOrgItemEnabled.toggle() }
            binding.cardOrgRow.setOnLongClickListener {
                chooseOrNot(section)
                true
            }
            describe(section)
        }

        private fun isShown(section: InlineSubTab): Boolean = enabledFlags[section] != false

        /** A screen reader gets the row as one button: name, start section or not, shown or hidden, and what a tap and a long press do. */
        private fun describe(section: InlineSubTab) {
            val row = binding.cardOrgRow
            val isStart = section == defaultSubTab
            val name = context.getString(section.nameRes())
            row.contentDescription = if (isStart) context.getString(R.string.cd_menu_row_start_section, name) else name
            ViewCompat.setStateDescription(row, context.getString(if (isShown(section)) R.string.cd_menu_row_shown else R.string.cd_menu_row_hidden))
            val tap = if (isShown(section)) R.string.cd_menu_row_action_hide else R.string.cd_menu_row_action_show
            val longPress = if (isStart) R.string.cd_menu_row_action_unchoose else R.string.cd_menu_row_action_choose
            ViewCompat.replaceAccessibilityAction(row, AccessibilityActionCompat.ACTION_CLICK, context.getString(tap), null)
            ViewCompat.replaceAccessibilityAction(row, AccessibilityActionCompat.ACTION_LONG_CLICK, context.getString(longPress), null)
        }
    }

    /** A long press: [section] becomes the start section and is shown; when it is that already, there is none any more. */
    private fun chooseOrNot(section: InlineSubTab) {
        val isChosen = section != defaultSubTab
        defaultSubTab = if (isChosen) section else InlineSubTab.CURRENT
        if (isChosen) enabledFlags[section] = true
        notifyDataSetChanged()
        onDefaultChanged(defaultSubTab)
        val message = if (isChosen) {
            context.getString(R.string.toast_default_set, context.getString(section.nameRes()))
        } else {
            context.getString(R.string.toast_default_cleared)
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}
