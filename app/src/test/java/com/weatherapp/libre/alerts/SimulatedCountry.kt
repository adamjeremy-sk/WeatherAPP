// The made-up warnings of MeteoGateSimulationTest: sent, replaced and cancelled at random, with what is in force of them at a place.
package com.weatherapp.libre.alerts

import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.square
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.HOUR
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.MINUTE
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.ORANGE
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.RED
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.YELLOW
import kotlin.random.Random

/**
 * Adds its warnings to the service of [rig]. As the live service does, it marks a warning as superseded at the moment it
 * lists the one that follows, wherever that one is. Everything it does is told to [log].
 */
class SimulatedCountry(private val rig: MeteoGateSyncRig, private val random: Random, private val log: (String) -> Unit) {

    /** [areas] has the cities that each area holds; [names] are ids. */
    class Warning(
        val id: String,
        val level: String,
        val isCancel: Boolean,
        val sentMillis: Long,
        val listedMillis: Long,
        val expiresMillis: Long,
        val areas: List<Set<LocationItem>>,
        val isBoxed: Boolean,
        val names: List<String>
    ) {
        /** By the number of each area that was marked as superseded. */
        val marks = HashMap<Int, Mark>()

        /** Its message, and the shape of each area when it has a box only. */
        val files: List<String> get() = listOf("$id.json") + if (isBoxed) areas.indices.map { "$id-$it.geojson" } else emptyList()

        fun holds(place: LocationItem): Boolean = areas.any { place in it }

        fun isMarkedAt(place: LocationItem): Boolean = areas.indices.none { place in areas[it] && it !in marks }

        val isGreen: Boolean get() = level == GREEN
        val severity: Int get() = LEVELS.indexOf(level)
    }

    /** The service's word, at [atMillis], that a warning is over: it lists [follower] at that moment, and may or may not name it. */
    class Mark(val atMillis: Long, val follower: Warning, val namesFollower: Boolean)

    /** Why a warning is over at a place: since when, the warning that shows it, and whether the service marked it. */
    class End(val sinceMillis: Long, val sign: Warning, val isMark: Boolean)

    val warnings = mutableListOf<Warning>()

    operator fun get(id: String): Warning = warnings.first { it.id == id }

    /** Whether [warning] has to be shown at [place]: its area there is not superseded, and no later message there names it. */
    fun isInForce(warning: Warning, place: LocationItem): Boolean =
        !warning.isCancel && !warning.isGreen && warning.expiresMillis > rig.clock && warning.holds(place) && endsOf(warning, place).isEmpty()

    fun endsOf(warning: Warning, place: LocationItem): List<End> {
        val marked = if (!warning.isMarkedAt(place)) emptyList() else
            warning.marks.filterKeys { place in warning.areas[it] }.values.maxByOrNull { it.atMillis }?.let { listOf(End(it.atMillis, it.follower, isMark = true)) }.orEmpty()
        val named = warnings.filter { warning.id in it.names && it.sentMillis > warning.sentMillis && it.holds(place) }
        return marked + named.map { End(it.listedMillis, it, isMark = false) }
    }

    /** What was there before the first sync: warnings up to four days old. */
    fun addFirstOnes() {
        repeat(random.nextInt(1, 6)) { add(sentMillis = rig.clock - random.nextLong(HOUR / 2, 96 * HOUR)) }
    }

    /** One thing that happens at the time of the rig. */
    fun doSomething() {
        val open = warnings.filter { !it.isCancel && it.expiresMillis > rig.clock && it.marks.size < it.areas.size && it.listedMillis <= rig.clock }
        val target = open.randomOrNull(random)
        when (random.nextInt(10)) {
            in 0..2 -> add(names = randomNames())
            in 3..7 -> if (target != null) update(target) else add()
            else -> if (target != null) cancel(target) else add()
        }
    }

    /** Sometimes a message that others may name too: one that the phone never saw, or one that is over. */
    private fun randomNames(): List<String> {
        val over = warnings.filter { !it.isCancel && it.marks.size == it.areas.size }.randomOrNull(random)?.id
        return when (random.nextInt(4)) {
            0 -> listOf("ghost${random.nextInt(2)}")
            1 -> listOfNotNull(over)
            else -> emptyList()
        }
    }

    private fun update(old: Warning) {
        val isNamed = random.nextBoolean()
        val names = if (isNamed) listOf(old.id) + if (random.nextInt(4) == 0) old.names else emptyList() else emptyList()
        val followers = mutableListOf(add(names = names, after = old))
        if (isNamed && random.nextInt(4) == 0) followers += add(names = names, after = old)
        val byName = when (random.nextInt(4)) {
            0 -> null
            1 -> "neverListed"
            else -> followers.first().id
        }
        mark(old, old.areas.indices.filter { it !in old.marks && random.nextInt(5) > 0 }, followers.first(), byName)
        // A message that names another is its end wherever both hold, so there the service marks that one too.
        for (named in warnings.filter { it.id in names }) for (follower in followers) {
            mark(named, named.areas.indices.filter { index -> index !in named.marks && named.areas[index].any(follower::holds) }, follower, follower.id)
        }
    }

    private fun cancel(old: Warning) {
        // Some countries name the first message of the chain only: that does not end the one that followed it.
        val names = if (random.nextInt(5) == 0 && old.names.isNotEmpty()) old.names else listOf(old.id)
        val end = add(names = names, after = old, cancelled = old)
        if (old.id in names && random.nextBoolean()) mark(old, old.areas.indices.filter { it !in old.marks }, end, end.id)
    }

    private fun mark(old: Warning, areas: List<Int>, follower: Warning, byName: String?) {
        if (areas.isEmpty()) return
        for (area in areas) {
            old.marks[area] = Mark(rig.clock, follower, namesFollower = byName == follower.id)
            rig.service.supersede(old.id, by = byName, area = area)
        }
        log("    ${old.id} superseded in areas $areas by $byName")
    }

    /** A new warning, listed now; some are listed up to 41 minutes after they were sent. It is sent later than [after]. */
    private fun add(names: List<String> = emptyList(), after: Warning? = null, cancelled: Warning? = null, sentMillis: Long? = null): Warning {
        val delay = when (random.nextInt(8)) {
            0 -> random.nextLong(10 * MINUTE, 41 * MINUTE)
            1 -> random.nextLong(MINUTE, 9 * MINUTE)
            else -> random.nextLong(0, MINUTE)
        }
        val sent = maxOf(sentMillis ?: (rig.clock - delay), (after?.sentMillis ?: 0L) + 1000L).let { it - it % 1000L }
        val warning = Warning(
            id = "w${warnings.size + 1}",
            level = if (cancelled != null) ORANGE else LEVELS.random(random),
            isCancel = cancelled != null,
            sentMillis = sent,
            listedMillis = if (sentMillis != null) sent else rig.clock,
            expiresMillis = cancelled?.let { (warnings.filter { named -> named.id in names } + it).maxOf { over -> over.expiresMillis } } ?: (rig.clock + random.nextLong(HOUR / 2, if (random.nextBoolean()) 6 * HOUR else 30 * HOUR)),
            areas = cancelled?.areas ?: List(if (random.nextInt(4) == 0) 2 else 1) { PLACES.random(random) },
            isBoxed = random.nextInt(3) == 0,
            names = names
        )
        warnings += warning
        val type = listOf(null, MeteoGateSyncRig.WIND, "10; Rain").random(random)
        // Not one in German only: see the exceptions of the test.
        val languages = if (random.nextInt(4) == 0) listOf("en") else listOf("en", "de")
        warning.areas.forEachIndexed { index, places ->
            rig.service.addWarning(
                warning.id, sent, shape = shapeOf(places), box = if (warning.isBoxed) shapeOf(PLACES[0]) else null, area = index, languages = languages,
                level = warning.level, type = type, msgType = if (warning.isCancel) "Cancel" else "Alert", expiresMillis = warning.expiresMillis,
                listedMillis = warning.listedMillis,
                references = names.joinToString(" ") { "sender@test,cap.$it,2026-12-14T19:00:00+00:00" }.ifEmpty { null }
            )
        }
        log(
            "    ${warning.id} ${if (warning.isCancel) "Cancel" else warning.level} at ${warning.areas.map { area -> area.map { it.name } }}, sent " +
                "${(rig.clock - sent) / 1000} s ago, expires in ${(warning.expiresMillis - rig.clock) / MINUTE} min, names $names, $languages" +
                (if (warning.isBoxed) ", boxed" else "") + (type?.let { ", $it" } ?: "")
        )
        return warning
    }

    private fun shapeOf(places: Set<LocationItem>): String = when (places) {
        setOf(BERLIN) -> square(13.0, 52.0, 14.0, 53.0)
        setOf(MUNICH) -> square(11.0, 48.0, 12.0, 49.0)
        PLACES[0] -> square(11.0, 48.0, 14.0, 53.0)
        else -> square(8.0, 47.0, 8.5, 47.5)
    }

    companion object {
        const val GREEN = "1; green; Minor"
        val LEVELS = listOf(GREEN, YELLOW, ORANGE, RED)
        private val PLACES = listOf(setOf(BERLIN, MUNICH), setOf(BERLIN), setOf(BERLIN), setOf(MUNICH), emptySet())
    }
}
