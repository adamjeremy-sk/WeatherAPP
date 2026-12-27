// Tests when the key facts are worked out again, given up and taken away, with a source that counts.
package com.weatherapp.libre

import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Collections

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SectionFactsTest {

    private val scope = MainScope()
    private val start = Instant.parse("2026-12-26T18:00:00Z")
    private val shown = mutableMapOf<InlineSubTab, String?>()
    private val asked: MutableList<InlineSubTab> = Collections.synchronizedList(mutableListOf<InlineSubTab>())

    /** The moments for which it was asked. */
    private val askedFor: MutableList<Instant> = Collections.synchronizedList(mutableListOf<Instant>())

    /** While it is set, the source waits for it: a slow phone. */
    @Volatile
    private var gate: CompletableDeferred<Unit>? = null

    /** The one that waits; null is every one. */
    @Volatile
    private var slow: InlineSubTab? = null

    private val facts = SectionFacts(
        scope,
        keyOf = { section, inputs -> listOf(section, inputs.place, inputs.today) },
        factOf = { section, inputs ->
            asked.add(section)
            askedFor.add(inputs.moment)
            if (section == slow || slow == null) gate?.await()
            // Natural Light changes ten minutes after the start, the others never
            val changesAt = if (section == InlineSubTab.NATURAL_LIGHT && inputs.moment < start.plusSeconds(600)) start.plusSeconds(600) else null
            SectionFact("${inputs.place.name} $section", "", changesAt)
        },
        show = { section, fact -> shown[section] = fact?.text }
    )

    private val sections = InlineSubTab.entries - InlineSubTab.CURRENT

    @After
    fun tearDown() = scope.cancel()

    private fun inputs(
        place: LocationItem,
        afterMinutes: Long = 0,
        seconds: Long = 0,
        unitSystem: UnitSystem = UnitSystem.METRIC,
        is24Hour: Boolean = true
    ): FactInputs {
        val zoneId = if (place == montreal) montrealZone else edmontonZone
        val forecast = Gson().fromJson(forecastJson(zoneId, start, 5.5), WeatherResponse::class.java)
        return FactInputs(place, zoneId, forecast, unitSystem, is24Hour, start.plusSeconds(afterMinutes * 60 + seconds))
    }

    private fun awaitFactsOf(place: LocationItem) = idleMainLooperUntil { sections.all { shown[it] == "${place.name} $it" } }

    @Test
    fun aMinuteLaterNothingIsWorkedOutAgainButWhatIsOver() {
        facts.update(inputs(edmonton))
        awaitFactsOf(edmonton)
        assertEquals(sections, asked.toList())

        asked.clear()
        assertEquals(emptySet<InlineSubTab>(), facts.update(inputs(edmonton, afterMinutes = 9)))
        assertEquals("The page is told", setOf(InlineSubTab.NATURAL_LIGHT), facts.update(inputs(edmonton, afterMinutes = 10)))
        idleMainLooperUntil { asked.isNotEmpty() }
        repeat(5) { idleMainLooperUntil { true } }
        assertEquals(listOf(InlineSubTab.NATURAL_LIGHT), asked.toList())
        assertEquals("Only once", emptySet<InlineSubTab>(), facts.update(inputs(edmonton, afterMinutes = 11)))
    }

    /** Else many redraws would never let it get to the end. */
    @Test
    fun workThatIsUnderWayIsNotBegunAgain() {
        gate = CompletableDeferred()
        facts.update(inputs(edmonton))
        idleMainLooperUntil { asked.size == 1 }
        for (seconds in listOf(1L, 30L, 59L)) facts.update(inputs(edmonton, seconds = seconds))
        gate!!.complete(Unit)
        awaitFactsOf(edmonton)
        assertEquals(sections, asked.toList())
    }

    /** The app was frozen in the background, and what it finishes would speak of the hour in which it was begun. */
    @Test
    fun workOfAnEarlierMinuteIsBegunAgainButNotWhatIsDone() {
        gate = CompletableDeferred()
        slow = InlineSubTab.SEVEN_DAY
        facts.update(inputs(edmonton))
        idleMainLooperUntil { InlineSubTab.SEVEN_DAY in asked }
        asked.clear()
        askedFor.clear()
        val later = inputs(edmonton, afterMinutes = 5)
        facts.update(later)
        idleMainLooperUntil { asked.isNotEmpty() }
        gate!!.complete(Unit)
        awaitFactsOf(edmonton)
        assertEquals(sections - InlineSubTab.HOURLY, asked.toList())
        assertEquals(setOf(later.moment), askedFor.toSet())
    }

    /** Of one round some facts are there while others are still worked out. */
    @Test
    fun aFactThatIsOverDoesNotWaitForTheRestOfItsRound() {
        gate = CompletableDeferred()
        slow = InlineSubTab.SOLUNAR
        facts.update(inputs(edmonton))
        idleMainLooperUntil { InlineSubTab.SOLUNAR in asked }
        facts.update(inputs(edmonton, afterMinutes = 10))
        idleMainLooperUntil { asked.count { it == InlineSubTab.NATURAL_LIGHT } == 2 }
        gate!!.complete(Unit)
        awaitFactsOf(edmonton)
    }

    /** Else 41.9°F stands above "17°C", and yesterday's facts stand there in the morning. */
    @Test
    fun anotherDayOtherUnitsAndAnotherClockTakeAllAwayAtOnce() {
        facts.update(inputs(edmonton))
        awaitFactsOf(edmonton)
        val changes = listOf(
            inputs(edmonton, afterMinutes = 24 * 60),
            inputs(edmonton, afterMinutes = 24 * 60, unitSystem = UnitSystem.US_CUSTOMARY),
            inputs(edmonton, afterMinutes = 24 * 60, unitSystem = UnitSystem.US_CUSTOMARY, is24Hour = false)
        )
        for ((number, changed) in changes.withIndex()) {
            facts.update(changed)
            assertTrue("At once, change $number: $shown", sections.all { shown[it] == null })
            awaitFactsOf(edmonton)
        }
    }

    @Test
    fun anotherPlaceTakesAllAwayAtOnceAndNothingOfTheOldOneFollows() {
        facts.update(inputs(edmonton))
        awaitFactsOf(edmonton)
        facts.update(inputs(edmonton, afterMinutes = 24 * 60)) // worked out for the next day at Edmonton...
        val slow = CompletableDeferred<Unit>().also { gate = it }
        facts.update(inputs(montreal)) // ...when the user changes to Montreal
        assertTrue("At once: $shown", sections.all { shown[it] == null })
        facts.update(null)
        slow.complete(Unit)
        repeat(20) { idleMainLooperUntil { true } }
        assertTrue("No forecast: $shown", sections.all { shown[it] == null })

        gate = null
        facts.update(inputs(montreal))
        awaitFactsOf(montreal)
        facts.update(inputs(edmonton))
        awaitFactsOf(edmonton)
    }
}
