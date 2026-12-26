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

    private fun inputs(place: LocationItem, afterMinutes: Long = 0): FactInputs {
        val zoneId = if (place == montreal) montrealZone else edmontonZone
        val forecast = Gson().fromJson(forecastJson(zoneId, start, 5.5), WeatherResponse::class.java)
        return FactInputs(place, zoneId, forecast, UnitSystem.METRIC, true, start.plusSeconds(afterMinutes * 60))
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

    /** Else a phone that needs longer than a minute, or many redraws, would never get to the end. */
    @Test
    fun workThatIsUnderWayIsNotBegunAgain() {
        gate = CompletableDeferred()
        facts.update(inputs(edmonton))
        idleMainLooperUntil { asked.size == 1 }
        repeat(3) { facts.update(inputs(edmonton, afterMinutes = 1)) }
        gate!!.complete(Unit)
        awaitFactsOf(edmonton)
        assertEquals(sections, asked.toList())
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
