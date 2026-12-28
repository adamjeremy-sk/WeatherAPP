// The rows of the main page, one for each section under the current weather: what a tap opens and closes, and which one is open.
package com.weatherapp.libre

import android.content.res.ColorStateList
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.weatherapp.libre.databinding.ActivityMainBinding
import com.weatherapp.libre.databinding.ItemSectionRowBinding
import com.weatherapp.theme.ColorPalette

/**
 * [switchTo] is asked for a page, or for [InlineSubTab.CURRENT] when all are to be closed; it calls [show]. The current
 * weather is no section: it is the front page, always there above them.
 */
class MainSections(
    private val activity: AppCompatActivity,
    binding: ActivityMainBinding,
    private val menu: MenuPreferences,
    private val switchTo: (InlineSubTab) -> Unit
) {

    private class Section(val row: ItemSectionRowBinding, val page: View, var fact: SectionFact? = null)

    private val list: LinearLayout = binding.root.findViewById(R.id.layoutSections)
    private val sections: Map<InlineSubTab, Section> =
        PAGES.mapValues { (section, pageId) -> Section(newRow(section), list.findViewById(pageId)) }
    val scroller = SectionScroller(binding.scrollMain)
    val charts = ChartsRow(activity, list, ButtonRole)

    private var open = InlineSubTab.CURRENT
    private var groups: List<List<InlineSubTab>>? = null
    private var palette: ColorPalette? = null

    init {
        arrange()
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            bundleOf(IS_AT_TOP to isOpenPageAtTop())
        }
    }

    private fun newRow(section: InlineSubTab): ItemSectionRowBinding {
        val row = ItemSectionRowBinding.inflate(activity.layoutInflater, list, false)
        row.ivSectionIcon.setImageResource(section.iconRes())
        row.tvSectionName.setText(section.nameRes())
        row.layoutSectionButton.setOnClickListener { if (section == open) close() else openAndScroll(section) }
        ViewCompat.setAccessibilityDelegate(row.layoutSectionButton, ButtonRole)
        return row
    }

    /** Puts the rows and pages in the order of Organize Menu, and hides what is hidden there. An open page that is hidden closes. */
    fun arrange() {
        val flags = menu.getMenuEnabledFlags()
        val shown = sectionGroups(menu.getMenuOrder()) { flags[it] != false }
        if (shown != groups) {
            groups = shown
            list.removeAllViews()
            val beforeCharts = CHARTS_AFTER.firstOrNull { it in shown.flatten() }
            if (beforeCharts == null) charts.addTo(list)
            for ((number, group) in shown.withIndex()) {
                for (section in group) {
                    add(section, isShown = true, startsNewGroup = number > 0 && section == group.first())
                    if (section == beforeCharts) charts.addTo(list)
                }
            }
            // The hidden ones stay in the tree: their lists are found and emptied like the others.
            for (section in sections.keys - shown.flatten().toSet()) add(section, isShown = false, startsNewGroup = false)
        }
        if (open != InlineSubTab.CURRENT && !isShown(open)) close()
    }

    private fun add(section: InlineSubTab, isShown: Boolean, startsNewGroup: Boolean) {
        val (row, page) = sections.getValue(section).let { it.row.root to it.page }
        val gap = if (startsNewGroup) R.dimen.section_group_gap else R.dimen.section_gap
        (row.layoutParams as ViewGroup.MarginLayoutParams).topMargin = activity.resources.getDimensionPixelSize(gap)
        row.visibility = if (isShown) View.VISIBLE else View.GONE
        list.addView(row)
        list.addView(page)
    }

    fun isShown(section: InlineSubTab): Boolean = groups.orEmpty().any { section in it }

    /** The section that is open when the app starts; [InlineSubTab.CURRENT], so none, when it is hidden. */
    fun startSection(): InlineSubTab = menu.getDefaultLaunchSubTab().takeIf(::isShown) ?: InlineSubTab.CURRENT

    /** Opens [section] and closes the one that is open. */
    fun openAndScroll(section: InlineSubTab) {
        if (!isShown(section)) return
        scroller.bringToTop(sections.getValue(section).row.root)
        switchTo(section)
    }

    fun close() {
        scroller.letGo()
        switchTo(InlineSubTab.CURRENT)
    }

    fun goToTop() = scroller.goToTop()

    /** Shows the page of [section] and hides the others. The page is filled by the one who calls. */
    fun show(section: InlineSubTab) {
        open = section
        for ((other, view) in sections) {
            view.page.visibility = if (other == section) View.VISIBLE else View.GONE
            drawRow(other)
        }
    }

    /**
     * [show] for the first page of a new screen. After a turn of the phone the row is at the top again if it was there; a
     * fresh start is at the top of the page, with the current weather, also when a section opens under it.
     */
    fun showAtStart(section: InlineSubTab) {
        val saved = activity.savedStateRegistry.consumeRestoredStateForKey(STATE)
        if (saved?.getBoolean(IS_AT_TOP) == true) sections[section]?.let { scroller.keepAtTop(it.row.root) }
        show(section)
    }

    /** Call before the page is laid out for the new size: a row at the top stays there. */
    fun onTurnOfThePhone() {
        if (isOpenPageAtTop()) scroller.keepAtTop(sections.getValue(open).row.root)
    }

    private fun isOpenPageAtTop(): Boolean = sections[open]?.let { scroller.isAtTop(it.row.root) } == true

    fun setPalette(newPalette: ColorPalette) {
        palette = newPalette
        sections.keys.forEach(::drawRow)
        charts.setPalette(newPalette)
    }

    /** Null takes the fact away; its line stays free, so that nothing moves. */
    fun setFact(section: InlineSubTab, fact: SectionFact?) {
        sections.getValue(section).fact = fact
        drawRow(section)
    }

    private fun drawRow(section: InlineSubTab) {
        val isOpen = section == open
        val (row, fact) = sections.getValue(section).let { it.row to it.fact }
        row.ivSectionArrow.rotation = if (isOpen) 180f else 0f
        row.tvSectionFact.write(fact?.text)
        row.tvSectionFact.visibility = if (fact != null) View.VISIBLE else View.INVISIBLE
        val spoken = listOfNotNull(activity.getString(section.nameRes()), fact?.spoken?.ifEmpty { null }).joinToString(", ")
        ExpandCollapseHelper.setupExpandableAccessibility(row.layoutSectionButton, spoken, isOpen)

        val colours = palette ?: return
        row.cardSection.setCardBackgroundColor(if (isOpen) colours.surfaceCardSecondary else colours.surfaceCard)
        row.cardSection.strokeColor = colours.dividerColor
        row.ivSectionIcon.imageTintList = ColorStateList.valueOf(colours.iconOnCard)
        row.ivSectionArrow.imageTintList = ColorStateList.valueOf(colours.textSecondary)
        row.tvSectionName.setTextColor(colours.textPrimary)
        row.tvSectionFact.setTextColor(colours.textSecondary)
    }

    /** A screen reader calls the row a button. */
    private object ButtonRole : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = Button::class.java.name
        }
    }

    private companion object {
        const val STATE = "main_sections"
        const val IS_AT_TOP = "is_at_top"

        /** The charts go with the first of these that is shown; without them they are on top. */
        val CHARTS_AFTER = listOf(InlineSubTab.SEVEN_DAY, InlineSubTab.HOURLY)

        val PAGES: Map<InlineSubTab, Int> = mapOf(
            InlineSubTab.HOURLY to R.id.layoutInlineHourlyContainer,
            InlineSubTab.SEVEN_DAY to R.id.layoutInlineSevenDayContainer,
            InlineSubTab.NATURAL_LIGHT to R.id.layoutInlineGoldenHourContainer,
            InlineSubTab.DARK_SKY to R.id.layoutInlineDarkSkyContainer,
            InlineSubTab.NIGHT_VISIBILITY to R.id.layoutInlineNightVisibilityContainer,
            InlineSubTab.SOLUNAR to R.id.layoutInlineSolunarContainer,
            InlineSubTab.LUNAR_CALENDAR to R.id.layoutInlineLunarCalendarContainer
        )
    }
}
