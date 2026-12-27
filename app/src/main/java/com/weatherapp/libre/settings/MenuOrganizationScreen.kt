// The menu organization screen: the order of the sections of the main page, their separators, what is hidden, and the start section.
package com.weatherapp.libre.settings

import android.app.Dialog
import android.content.res.ColorStateList
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.weatherapp.libre.iconOnCard
import com.weatherapp.libre.ControlColours
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.MenuOrganizationAdapter
import com.weatherapp.libre.R
import com.weatherapp.libre.SECTION_SEPARATOR
import com.weatherapp.libre.databinding.DialogMenuOrganizationScreenBinding
import com.weatherapp.libre.organizableItems
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class MenuOrganizationScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    private val menu = locationPreferences.menu

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogMenuOrganizationScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)
        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }
        styleCards(dialogBinding, palette)

        val items = organizableItems(menu.getMenuOrder()).toMutableList()
        val flags = menu.getMenuEnabledFlags().toMutableMap()
        var touchHelper: ItemTouchHelper? = null
        val adapter = createAdapter(items, flags, palette) { row -> touchHelper?.startDrag(row) }
        setUpStepper(dialogBinding, adapter)

        dialogBinding.rvMenuOrgItems.layoutManager = LinearLayoutManager(activity)
        dialogBinding.rvMenuOrgItems.adapter = adapter
        dialogBinding.rvMenuOrgItems.isNestedScrollingEnabled = false
        dialogBinding.rvMenuOrgItems.setHasFixedSize(false)
        dialogBinding.rvMenuOrgItems.isFocusable = false // else it takes the first focus, and the page scrolls down to it; its rows keep theirs

        setUpResetButton(dialog, dialogBinding)
        ControlColours(palette).colourAll(dialogBinding.root)
        touchHelper = dragHelper(adapter).also { it.attachToRecyclerView(dialogBinding.rvMenuOrgItems) }

        trackDialog(dialog)
        dialog.show()
    }

    private fun styleHeader(dialogBinding: DialogMenuOrganizationScreenBinding, palette: ColorPalette) {
        val headerBg = palette.surfaceCard
        val headerTitleColor = getAaaTitleColor(headerBg)

        dialogBinding.root.setBackgroundColor(palette.backgroundLight)
        dialogBinding.cardHeader.setCardBackgroundColor(ColorStateList.valueOf(headerBg))
        dialogBinding.btnBack.setColorFilter(headerTitleColor)
        val headerRow = dialogBinding.cardHeader.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(headerTitleColor)
        dialogBinding.cardHeader.strokeColor = palette.dividerColor

        dialogBinding.tvHeaderTitle.setTextColor(headerTitleColor)
        dialogBinding.tvHeaderDesc.setTextColor(palette.textSecondary)
    }

    private fun styleCards(dialogBinding: DialogMenuOrganizationScreenBinding, palette: ColorPalette) {
        dialogBinding.cardSeparatorStepper.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSeparatorStepper.strokeColor = palette.dividerColor
        dialogBinding.tvNumSeparatorsTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSeparatorCount.setTextColor(palette.textPrimary)
        dialogBinding.btnMinusSeparators.setColorFilter(palette.iconOnCard)
        dialogBinding.btnPlusSeparators.setColorFilter(palette.iconOnCard)
    }

    private fun createAdapter(
        items: MutableList<String>,
        flags: MutableMap<InlineSubTab, Boolean>,
        palette: ColorPalette,
        startDrag: (RecyclerView.ViewHolder) -> Unit
    ) = MenuOrganizationAdapter(
        context = activity,
        items = items,
        enabledFlags = flags,
        defaultSubTab = menu.getDefaultLaunchSubTab(),
        palette = palette,
        onItemReordered = {
            menu.saveMenuEnabledFlags(flags)
            saveOrder(items)
        },
        onDefaultChanged = { newDefault ->
            menu.saveDefaultLaunchSubTab(newDefault)
            menu.saveMenuEnabledFlags(flags)
            showOnMainPage()
        },
        startDrag = startDrag
    )

    /** The current weather is no row, but it has its place in the saved order. */
    private fun saveOrder(items: List<String>) {
        menu.saveMenuOrder(listOf(InlineSubTab.CURRENT.name) + items)
        showOnMainPage()
    }

    private fun setUpStepper(dialogBinding: DialogMenuOrganizationScreenBinding, adapter: MenuOrganizationAdapter) {
        fun count() = adapter.getItemList().count { it == SECTION_SEPARATOR }
        fun change(items: List<String>) {
            saveOrder(items)
            adapter.updateItems(items)
            dialogBinding.tvSeparatorCount.text = count().toString()
        }
        dialogBinding.tvSeparatorCount.text = count().toString()
        dialogBinding.btnMinusSeparators.setOnClickListener {
            val items = adapter.getItemList()
            if (count() > 0) change(items.filterIndexed { place, _ -> place != items.lastIndexOf(SECTION_SEPARATOR) })
        }
        dialogBinding.btnPlusSeparators.setOnClickListener {
            if (count() < MAX_SEPARATORS) change(adapter.getItemList() + SECTION_SEPARATOR)
        }
    }

    private fun setUpResetButton(dialog: Dialog, dialogBinding: DialogMenuOrganizationScreenBinding) {
        // Reset to Default button
        dialogBinding.btnResetDefaults.setOnClickListener {
            menu.reset()
            showOnMainPage()

            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_reset_default_settings), Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            show()
        }
    }

    /** Only the handle starts a drag: a long press on the row chooses the start section. */
    private fun dragHelper(adapter: MenuOrganizationAdapter) =
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun isLongPressDragEnabled(): Boolean = false

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val fromPos = viewHolder.adapterPosition
                val toPos = target.adapterPosition
                if (fromPos != RecyclerView.NO_POSITION && toPos != RecyclerView.NO_POSITION) {
                    adapter.moveItem(fromPos, toPos)
                }
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
        })

    /** The main page follows at once. */
    private fun showOnMainPage() {
        (activity as? MainActivity)?.mainSections?.arrange()
    }

    private companion object {
        const val MAX_SEPARATORS = 6
    }
}
