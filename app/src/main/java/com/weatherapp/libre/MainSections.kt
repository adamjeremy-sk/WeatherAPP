// The rows of the main page: one for the current weather and one for each section under it, what a tap opens and closes, and which one is open.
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
 * weather is no section: it opens and closes on its own. [onCurrentClosed] is told when it closes.
 */
class MainSections(
    private val activity: AppCompatActivity,
    binding: ActivityMainBinding,
    private val menu: MenuPreferences,
    private val onCurrentClosed: () -> Unit,
    private val switchTo: (InlineSubTab) -> Unit
) {

    /** [factWhenOpen]: what the row says instead of [fact] while its page is open. */
    private class Section(val row: ItemSectionRowBinding, val page: View, var fact: SectionFact? = null, var factWhenOpen: SectionFact? = null)

    private val list: LinearLayout = binding.root.findViewById(R.id.layoutSections)
    private val sections: Map<InlineSubTab, Section> =
        PAGES.mapValues { (section, pageId) -> Section(newRow(section), list.findViewById(pageId)) }
    private val current = Section(binding.rowCurrentWeather, binding.layoutCurrentWeather)
    val scroller = SectionScroller(binding.scrollMain)

    private var isCurrentOpen = true
    private var open = InlineSubTab.CURRENT
    private var groups: List<List<InlineSubTab>>? = null
    private var palette: ColorPalette? = null

    init {
        arrange()
        setUpRow(current.row, InlineSubTab.CURRENT) { if (isCurrentOpen) closeCurrent() else openCurrent() }
        activity.savedStateRegistry.registerSavedStateProvider(STATE) {
            bundleOf(IS_AT_TOP to isOpenPageAtTop(), IS_CURRENT_CLOSED to !isCurrentOpen)
        }
    }

    private fun newRow(section: InlineSubTab): ItemSectionRowBinding {
        val row = ItemSectionRowBinding.inflate(activity.layoutInflater, list, false)
        setUpRow(row, section) { if (section == open) close() else openAndScroll(section) }
        return row
    }

    private fun setUpRow(row: ItemSectionRowBinding, section: InlineSubTab, onTap: () -> Unit) {
        row.ivSectionIcon.setImageResource(section.iconRes())
        row.tvSectionName.setText(section.nameRes())
        row.layoutSectionButton.setOnClickListener { onTap() }
        ViewCompat.setAccessibilityDelegate(row.layoutSectionButton, ButtonRole)
    }

    /** Puts the rows and pages in the order of Organize Menu, and hides what is hidden there. An open page that is hidden closes. */
    fun arrange() {
        val flags = menu.getMenuEnabledFlags()
        val shown = sectionGroups(menu.getMenuOrder()) { flags[it] != false }
        if (shown != groups) {
            groups = shown
            list.removeAllViews()
            for ((number, group) in shown.withIndex()) {
                for (section in group) add(section, isShown = true, startsNewGroup = number > 0 && section == group.first())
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

    fun openCurrent() = setCurrentOpen(true)

    private fun closeCurrent() {
        setCurrentOpen(false)
        onCurrentClosed()
    }

    /** The page stays where it is, so the row stays under the finger: a section that is held at the top is let go. */
    private fun setCurrentOpen(isOpen: Boolean) {
        scroller.letGo()
        isCurrentOpen = isOpen
        showCurrent()
    }

    private fun showCurrent() {
        current.page.visibility = if (isCurrentOpen) View.VISIBLE else View.GONE
        drawRow(InlineSubTab.CURRENT)
    }

    /** Shows the page of [section] and hides the others. The page is filled by the one who calls. */
    fun show(section: InlineSubTab) {
        open = section
        for ((other, view) in sections) {
            view.page.visibility = if (other == section) View.VISIBLE else View.GONE
            drawRow(other)
        }
    }

    /**
     * [show] for the first page of a new screen. After a turn of the phone the row is at the top again if it was there, and
     * the current weather is closed if it was; at a fresh start it is open.
     */
    fun showAtStart(section: InlineSubTab) {
        val saved = activity.savedStateRegistry.consumeRestoredStateForKey(STATE)
        isCurrentOpen = saved?.getBoolean(IS_CURRENT_CLOSED) != true
        showCurrent()
        if (saved?.getBoolean(IS_AT_TOP) == true) sections[section]?.let { scroller.keepAtTop(it.row.root) }
        show(section)
    }

    private fun isOpenPageAtTop(): Boolean = sections[open]?.let { scroller.isAtTop(it.row.root) } == true

    fun setPalette(newPalette: ColorPalette) {
        palette = newPalette
        InlineSubTab.entries.forEach(::drawRow)
    }

    /** Null takes the fact away; its line stays free, so that nothing moves. */
    fun setFact(section: InlineSubTab, fact: SectionFact?) {
        sections.getValue(section).fact = fact
        drawRow(section)
    }

    /** What the row of the current weather says while it is closed, and while it is open. */
    fun setCurrentFacts(whenClosed: SectionFact, whenOpen: SectionFact) {
        current.fact = whenClosed
        current.factWhenOpen = whenOpen
        drawRow(InlineSubTab.CURRENT)
    }

    private fun drawRow(section: InlineSubTab) {
        val isCurrent = section == InlineSubTab.CURRENT
        val isOpen = if (isCurrent) isCurrentOpen else section == open
        val (row, fact) = (if (isCurrent) current else sections.getValue(section)).let { it.row to (it.factWhenOpen?.takeIf { isOpen } ?: it.fact) }
        row.ivSectionArrow.rotation = if (isOpen) 180f else 0f
        row.tvSectionFact.text = fact?.text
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
        const val IS_CURRENT_CLOSED = "is_current_closed"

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
