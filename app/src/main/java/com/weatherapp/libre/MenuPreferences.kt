// The saved settings of Organize Menu: the order of the sections of the main page, which are hidden, and which one is open at the start.
package com.weatherapp.libre

import android.content.SharedPreferences

/** The keys are those of the menu that versions before 0.11.0 had, in the file of [LocationPreferences]. */
class MenuPreferences(private val prefs: SharedPreferences) {

    companion object {
        val DEFAULT_MENU_ORDER = listOf(
            "CURRENT", "HOURLY", "SEVEN_DAY", "SEPARATOR",
            "NATURAL_LIGHT", "LUNAR_CALENDAR", "NIGHT_VISIBILITY", "DARK_SKY",
            "SEPARATOR", "SOLUNAR"
        )

        /** Version 0.11.0, the first one with sections. */
        private const val FIRST_VERSION_WITH_SECTIONS = 34

        /** Version 1.0.0, the first one that starts with all sections closed when the user has not chosen one. */
        private const val FIRST_VERSION_THAT_STARTS_CLOSED = 35

        private const val KEY_ORDER = "app_menu_order_json"
        private const val KEY_ENABLED = "app_menu_enabled_json"
        private const val KEY_START = "app_default_launch_sub_tab"

        /** Read by [moveToSections] only. */
        private const val KEY_SEVEN_DAY_AS_MENU_ITEM = "app_seven_day_as_menu_item"
    }

    /** The names of [InlineSubTab] and [SECTION_SEPARATOR]; a page that the saved order lacks comes at its end. */
    fun getMenuOrder(): List<String> {
        val saved = prefs.getString(KEY_ORDER, null) ?: return DEFAULT_MENU_ORDER
        val order = saved.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val missing = InlineSubTab.entries.map { it.name } - order.toSet()
        if (missing.isEmpty()) return order
        return (order + missing).also(::saveMenuOrder)
    }

    fun saveMenuOrder(order: List<String>) = prefs.edit().putString(KEY_ORDER, order.joinToString(",")).apply()

    /** False is hidden. A page without a flag is shown. */
    fun getMenuEnabledFlags(): Map<InlineSubTab, Boolean> {
        val saved = prefs.getString(KEY_ENABLED, null).orEmpty().split(",").map { it.split(":") }.filter { it.size == 2 }
            .associate { (name, isShown) -> name.trim() to isShown.trim().toBoolean() }
        return InlineSubTab.entries.associateWith { saved[it.name] ?: true }
    }

    fun saveMenuEnabledFlags(flags: Map<InlineSubTab, Boolean>) = prefs.edit().putString(KEY_ENABLED, textOf(flags)).apply()

    private fun textOf(flags: Map<InlineSubTab, Boolean>): String = flags.entries.joinToString(",") { "${it.key.name}:${it.value}" }

    /** The section that is open at the start, [InlineSubTab.CURRENT] for none, also when the user has not chosen. */
    fun getDefaultLaunchSubTab(): InlineSubTab = savedStart() ?: InlineSubTab.CURRENT

    private fun savedStart(): InlineSubTab? = prefs.getString(KEY_START, null)?.let { name -> InlineSubTab.entries.find { it.name == name } }

    fun saveDefaultLaunchSubTab(subTab: InlineSubTab) = prefs.edit().putString(KEY_START, subTab.name).apply()

    fun reset() {
        saveMenuOrder(DEFAULT_MENU_ORDER)
        saveMenuEnabledFlags(InlineSubTab.entries.associateWith { true })
        saveDefaultLaunchSubTab(InlineSubTab.CURRENT)
    }

    /**
     * Once, at the update to a version that starts with all sections closed; a section that the user chose stays the choice.
     *
     * From a version with the menu: there the 7 days stood under the current weather, unless the user had made them a menu
     * item, and their flag said "hidden" although they were in sight. So they get their row.
     *
     * From version 34: its own update wrote the 7 days as the start section for people who had chosen nothing. That cannot
     * be told apart from a choice, so the 7 days are taken away once. Where nothing is saved, as after a new installation of
     * 34, nothing has to be written, but that version opened the 7 days by itself, so they can be open on a restored screen.
     *
     * [editor] must save the version code in the same write: then the change is made as a whole or not at all, and never again.
     * Only an older version in between, which Android installs by adb alone, makes it run a second time.
     *
     * True when this start must open the start section, or none, also of a screen that Android restores. False when it comes
     * from version 34 with another choice, and at every other start: then a restored screen stays as it was.
     */
    fun moveToSections(lastVersion: Int, currentVersion: Int, editor: SharedPreferences.Editor): Boolean {
        if (lastVersion !in 0 until FIRST_VERSION_THAT_STARTS_CLOSED || currentVersion < FIRST_VERSION_THAT_STARTS_CLOSED) return false
        val start = savedStart()
        if (lastVersion >= FIRST_VERSION_WITH_SECTIONS) {
            if (start == InlineSubTab.SEVEN_DAY) editor.putString(KEY_START, InlineSubTab.CURRENT.name)
            return start == null || start == InlineSubTab.SEVEN_DAY
        }
        val wereInSight = !prefs.getBoolean(KEY_SEVEN_DAY_AS_MENU_ITEM, false)
        val flags = getMenuEnabledFlags()
        if (wereInSight && flags[InlineSubTab.SEVEN_DAY] == false) {
            editor.putString(KEY_ENABLED, textOf(flags + (InlineSubTab.SEVEN_DAY to true)))
        }
        if (start == null) editor.putString(KEY_START, InlineSubTab.CURRENT.name)
        return true
    }
}
