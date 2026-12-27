// Keeps the key facts of the main page true: works them out off the main thread, and only when the place, the day, the forecast or the time makes it necessary.
package com.weatherapp.libre

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * For the main thread. [keyOf] says what a fact depends on apart from the time, [factOf] works it out, [show] gets null for
 * a section without a fact.
 */
class SectionFacts(
    private val scope: CoroutineScope,
    private val keyOf: (InlineSubTab, FactInputs) -> List<Any?>,
    private val factOf: suspend (InlineSubTab, FactInputs) -> SectionFact?,
    private val show: (InlineSubTab, SectionFact?) -> Unit
) {

    private class Known(val key: List<Any?>, val fact: SectionFact?)

    private val known = mutableMapOf<InlineSubTab, Known>()
    private var shownFor: List<Any?> = emptyList()

    private var job: Job? = null

    /** What [job] still has to do, and the minute for which it was begun. */
    private var underWay: Map<InlineSubTab, List<Any?>> = emptyMap()
    private var underWayFor: Instant? = null

    /**
     * Null, a place without a forecast, takes all facts away at once, and so do another place, another day there, other
     * units and the other clock setting; the new ones follow.
     * Gives back the sections whose fact is over by the time alone: an open page of theirs is to be drawn again too.
     */
    fun update(inputs: FactInputs?): Set<InlineSubTab> {
        val showsFor = inputs?.run { listOf(place, zoneId, today, unitSystem, is24Hour) }.orEmpty()
        if (inputs == null || showsFor != shownFor) {
            job?.cancel()
            known.clear()
            SECTIONS.forEach { show(it, null) }
            shownFor = showsFor
        }
        if (inputs == null) return emptySet()

        val keys = SECTIONS.associateWith { keyOf(it, inputs) }
        val over = SECTIONS.filter { known[it]?.fact?.changesAt?.isAfter(inputs.moment) == false }.toSet()
        val wanted = keys.filter { (section, key) -> known[section]?.key != key || section in over }
        // Begun in an earlier minute it may speak of an hour that is over, when the app was frozen meanwhile. What is done stays done
        val isUnderWay = job?.isActive == true && underWayFor == inputs.moment && wanted.all { (section, key) -> underWay[section] == key }
        if (wanted.isNotEmpty() && !isUnderWay) workOut(wanted, inputs)
        return over
    }

    private fun workOut(wanted: Map<InlineSubTab, List<Any?>>, inputs: FactInputs) {
        job?.cancel()
        underWay = wanted
        underWayFor = inputs.moment
        job = scope.launch {
            for ((section, key) in wanted) {
                val fact = withContext(Dispatchers.Default) { factOf(section, inputs) }
                known[section] = Known(key, fact)
                underWay = underWay - section
                show(section, fact)
            }
        }
    }

    private companion object {
        val SECTIONS = InlineSubTab.entries - InlineSubTab.CURRENT
    }
}
