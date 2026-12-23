// The menu organization screen: the order, the separators and the pages of the dropdown menu, and the default page.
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
import com.weatherapp.libre.InlineSubTab
import com.weatherapp.libre.LocationPreferences
import com.weatherapp.libre.MainActivity
import com.weatherapp.libre.MenuOrganizationAdapter
import com.weatherapp.libre.R
import com.weatherapp.libre.databinding.DialogMenuOrganizationScreenBinding
import com.weatherapp.theme.BoutiqueThemeEngine
import com.weatherapp.theme.ColorPalette

class MenuOrganizationScreen(
    private val activity: AppCompatActivity,
    private val locationPreferences: LocationPreferences,
    private val trackDialog: (Dialog) -> Unit
) {

    fun show() {
        if (activity.isFinishing || activity.isDestroyed) return

        val dialog = Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
        val dialogBinding = DialogMenuOrganizationScreenBinding.inflate(activity.layoutInflater)
        dialog.setContentView(dialogBinding.root)

        val palette = BoutiqueThemeEngine.getThemePalette(locationPreferences.getSavedThemeMode())
        styleHeader(dialogBinding, palette)
        dialogBinding.btnBack.setOnClickListener { dialog.dismiss() }
        styleCards(dialogBinding, palette)

        // Saved state
        val orgItems = locationPreferences.getMenuOrder().toMutableList()
        val showSevenDay = locationPreferences.getSevenDayAsMenuItem()

        val enabledFlags = locationPreferences.getMenuEnabledFlags().toMutableMap()

        // Adapter - create first so it can be updated
        val adapter = createAdapter(orgItems, enabledFlags, palette, showSevenDay)

        setUpSevenDaySwitch(dialogBinding, showSevenDay, adapter)

        // Stepper
        val initialSepCount = orgItems.count { it == "SEPARATOR" }
        dialogBinding.tvSeparatorCount.text = initialSepCount.toString()

        setUpStepper(dialogBinding, adapter)

        dialogBinding.rvMenuOrgItems.layoutManager = LinearLayoutManager(activity)
        dialogBinding.rvMenuOrgItems.adapter = adapter
        dialogBinding.rvMenuOrgItems.isNestedScrollingEnabled = false
        dialogBinding.rvMenuOrgItems.setHasFixedSize(false)

        setUpResetButton(dialog, dialogBinding)
        enableDragging(dialogBinding, adapter)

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
        // Palette theming for cards
        dialogBinding.cardSevenDayPlacement.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSevenDayPlacement.strokeColor = palette.dividerColor
        dialogBinding.tvSevenDayPlacementTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSevenDayPlacementDesc.setTextColor(palette.textSecondary)

        dialogBinding.cardSeparatorStepper.setCardBackgroundColor(ColorStateList.valueOf(palette.surfaceCard))
        dialogBinding.cardSeparatorStepper.strokeColor = palette.dividerColor
        dialogBinding.tvNumSeparatorsTitle.setTextColor(palette.textPrimary)
        dialogBinding.tvSeparatorCount.setTextColor(palette.textPrimary)
        dialogBinding.btnMinusSeparators.setColorFilter(palette.brandPrimary)
        dialogBinding.btnPlusSeparators.setColorFilter(palette.brandPrimary)
    }

    private fun createAdapter(
        orgItems: MutableList<String>,
        enabledFlags: MutableMap<InlineSubTab, Boolean>,
        palette: ColorPalette,
        showSevenDay: Boolean
    ): MenuOrganizationAdapter {
        var defaultLaunchSubTab = locationPreferences.getDefaultLaunchSubTab()

        return MenuOrganizationAdapter(
            context = activity,
            items = orgItems,
            enabledFlags = enabledFlags,
            defaultSubTab = defaultLaunchSubTab,
            palette = palette,
            showSevenDayInMenu = showSevenDay,
            onItemReordered = {
                locationPreferences.saveMenuEnabledFlags(enabledFlags)
                locationPreferences.saveMenuOrder(orgItems)
            },
            onDefaultChanged = { newDefault ->
                defaultLaunchSubTab = newDefault
                locationPreferences.saveDefaultLaunchSubTab(newDefault)
                locationPreferences.saveMenuEnabledFlags(enabledFlags)
            },
            onToggleDisabledActiveTab = {
                checkActiveTabValidity()
            }
        )
    }

    // 7-Day Placement Toggle Card
    private fun setUpSevenDaySwitch(
        dialogBinding: DialogMenuOrganizationScreenBinding,
        showSevenDay: Boolean,
        adapter: MenuOrganizationAdapter
    ) {
        dialogBinding.switchSevenDayPlacement.isChecked = showSevenDay
        dialogBinding.tvSevenDayPlacementDesc.text = activity.getString(
            if (showSevenDay) R.string.desc_seven_day_placement_menu else R.string.desc_seven_day_placement_inline
        )

        dialogBinding.switchSevenDayPlacement.setOnCheckedChangeListener { _, isChecked: Boolean ->
            locationPreferences.saveSevenDayAsMenuItem(isChecked)
            dialogBinding.tvSevenDayPlacementDesc.text = activity.getString(
                if (isChecked) R.string.desc_seven_day_placement_menu else R.string.desc_seven_day_placement_inline
            )
            val flags = locationPreferences.getMenuEnabledFlags().toMutableMap()
            flags[InlineSubTab.SEVEN_DAY] = isChecked
            locationPreferences.saveMenuEnabledFlags(flags)

            adapter.updateSevenDayPlacement(isChecked)
            checkActiveTabValidity()
            if (activity is MainActivity) {
                activity.astronomyManager.updateSevenDayForecastVisibility()
            }
        }
    }

    private fun setUpStepper(dialogBinding: DialogMenuOrganizationScreenBinding, adapter: MenuOrganizationAdapter) {
        dialogBinding.btnMinusSeparators.setOnClickListener {
            val currentOrder = locationPreferences.getMenuOrder().toMutableList()
            val count = currentOrder.count { it == "SEPARATOR" }
            if (count > 0) {
                currentOrder.removeAt(currentOrder.lastIndexOf("SEPARATOR"))
                locationPreferences.saveMenuOrder(currentOrder)
                adapter.updateItems(locationPreferences.getMenuOrder())
                dialogBinding.tvSeparatorCount.text = locationPreferences.getMenuOrder().count { it == "SEPARATOR" }.toString()
            }
        }

        dialogBinding.btnPlusSeparators.setOnClickListener {
            val currentOrder = locationPreferences.getMenuOrder().toMutableList()
            val count = currentOrder.count { it == "SEPARATOR" }
            if (count < 6) {
                currentOrder.add("SEPARATOR")
                locationPreferences.saveMenuOrder(currentOrder)
                adapter.updateItems(locationPreferences.getMenuOrder())
                dialogBinding.tvSeparatorCount.text = locationPreferences.getMenuOrder().count { it == "SEPARATOR" }.toString()
            }
        }
    }

    private fun setUpResetButton(dialog: Dialog, dialogBinding: DialogMenuOrganizationScreenBinding) {
        // Reset to Default button
        dialogBinding.btnResetDefaults.setOnClickListener {
            locationPreferences.saveMenuOrder(LocationPreferences.DEFAULT_MENU_ORDER)
            locationPreferences.saveMenuEnabledFlags(InlineSubTab.entries.associateWith { true })
            locationPreferences.saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
            locationPreferences.saveSevenDayAsMenuItem(false)

            checkActiveTabValidity()
            if (activity is MainActivity) {
                activity.astronomyManager.updateSevenDayForecastVisibility()
            }

            Toast.makeText(activity.applicationContext, activity.getString(R.string.toast_reset_default_settings), Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            show()
        }
    }

    private fun enableDragging(dialogBinding: DialogMenuOrganizationScreenBinding, adapter: MenuOrganizationAdapter) {
        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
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

        touchHelper.attachToRecyclerView(dialogBinding.rvMenuOrgItems)
    }

    private fun checkActiveTabValidity() {
        if (activity is MainActivity) {
            val activeTab = activity.astronomyManager.activeInlineSubTab
            val showSevenDay = locationPreferences.getSevenDayAsMenuItem()
            val enabledFlags = locationPreferences.getMenuEnabledFlags()
            val isTabEnabled = enabledFlags[activeTab] ?: true
            val isSevenDayInvalid = (activeTab == InlineSubTab.SEVEN_DAY && !showSevenDay)

            if (!isTabEnabled || isSevenDayInvalid) {
                val defaultTab = locationPreferences.getDefaultLaunchSubTab()
                activity.astronomyManager.switchInlineSubTab(
                    defaultTab,
                    activity.weatherDisplayManager.currentLocation,
                    activity.weatherDisplayManager.locationTimezone
                )
            }
        }
    }
}
