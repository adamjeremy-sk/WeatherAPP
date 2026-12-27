// Works out from the saved menu order which sections the main page shows, in which order and groups, and which rows Organize Menu has.
package com.weatherapp.libre

/** What the saved menu order holds between two groups. */
const val SECTION_SEPARATOR = "SEPARATOR"

/**
 * The groups of shown sections: a separator starts a new group, and a group without a section is left out. The current
 * weather is no section, it stands above them. A name that no section has, or that comes twice, is skipped.
 */
fun sectionGroups(order: List<String>, isShown: (InlineSubTab) -> Boolean): List<List<InlineSubTab>> {
    val groups = mutableListOf(mutableListOf<InlineSubTab>())
    val done = mutableSetOf(InlineSubTab.CURRENT)
    for (key in order) {
        if (key == SECTION_SEPARATOR) {
            groups.add(mutableListOf())
            continue
        }
        val section = InlineSubTab.entries.find { it.name == key } ?: continue
        if (done.add(section) && isShown(section)) groups.last().add(section)
    }
    return groups.filter { it.isNotEmpty() }
}

/** The rows of Organize Menu: every separator and, once each, the sections. The current weather can be neither moved nor hidden. */
fun organizableItems(order: List<String>): List<String> {
    val sections = (InlineSubTab.entries - InlineSubTab.CURRENT).map { it.name }.toMutableSet()
    return order.filter { it == SECTION_SEPARATOR || sections.remove(it) }
}
