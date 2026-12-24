// Plays random alerts of the U.S. National Weather Service and random failures on a phone, and checks after every sync that it shows what it must.
package com.weatherapp.libre.alerts

import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.NEWARK
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import kotlin.random.Random

/**
 * The rules, checked after every sync:
 * - in force: after an answer, the phone shows the last message of every event in force at the place, and nothing else.
 * - kept: after a failure it shows what it showed, without what has reached the end that the phone knew.
 * - quiet: advisories and statements have no notification; every other alert that is shown has one, and there is no other.
 * - silence: an event that was announced makes no second sound, unless it is more severe now, has come to the highest damage threat or was an
 *   advisory in between.
 * - sound: an event that was never announced makes one sound when it is shown.
 *
 * Accepted limits, played here ([Run.mayRepeat]). Each is an event in force that the phone had to let go; it sounds once more when it is shown again:
 * - An event without an end and a code reaches the time of its message, or one is extended just before its end, and the sync after that fails.
 *   Until a sync is answered it is not shown. Without the failure it comes back in that sync, silently.
 * - The cache was cleared, and the sync after it fails, or gets an empty answer by mistake: with nothing held, an empty answer is believed.
 * - The cache was cleared after such an end had passed and before the next sync: what has expired does not count as known.
 * - The first sync after notifications were allowed again announces every warning (MissedNotifications).
 *
 * And one the other way: a Tornado Warning that rises to the highest damage threat a second time, after the threat had fallen, or right after the
 * cache was cleared, does not sound for it: its severity is the highest anyway ([Told]).
 *
 * Not played: two empty answers in a row by mistake, which are believed and end every warning; an alert that cannot be read, which has tests of its
 * own; a warning that names the watch it replaces, right after the cache was cleared: it is taken for an update and stays silent, as only the ids of
 * what was cleared are known. No recorded warning names its watch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NwsSyncRig.RecordingNotificationManager::class])
class NwsSimulationTest {

    @Test
    fun everySyncShowsWhatItMust() {
        val broken = SEEDS.mapNotNull { seed -> Run(seed).run { play()?.let { it to history.joinToString("\n") } } }
        if (broken.isEmpty()) return
        val kinds = broken.groupBy { it.first.substringBefore(':') }
        fail(
            "${broken.size} of ${SEEDS.count()} runs. " + kinds.map { "${it.key} ${it.value.size}" } + "\n" +
                kinds.values.flatMap { it.take(SHOWN) }.joinToString("\n\n") { (what, history) -> "$what\n$history" }
        )
    }

    /** A recorded alert that the made-up ones are like. [severity] goes from 1 to 4; an [isLoud] one is announced. */
    private enum class Kind(
        val file: String,
        val index: Int,
        val severity: Int,
        val isLoud: Boolean,
        val hasEnd: Boolean = true,
        val hasCode: Boolean = true,
        val event: String? = null,
        val threat: String? = null
    ) {
        SURF("point_guam", 1, 1, false),
        ADVISORY("message_expired_event_goes_on", 0, 2, false),
        STATEMENT("no_vtec", 0, 2, false, hasEnd = false, hasCode = false),
        GALE("several_references", 0, 2, true),
        STORM("point_duluth", 0, 3, true),
        FLOOD("no_end", 0, 3, true, hasEnd = false),
        BLIZZARD("extreme", 0, 4, true),
        WATCH("point_valdosta", 2, 3, true),
        FREEZE("point_valdosta", 1, 3, true),
        TORNADO("tornado_whole_life", 0, 4, true),
        STORM_CELL("storm_with_shape", 1, 3, true),
        MISSING_PERSON("emergency_without_code", 0, 4, false, hasEnd = false, hasCode = false),

        // Recorded messages with a word that no recording has (NwsRecordings.message).
        WORST_TORNADO("tornado_whole_life", 0, 4, true, threat = "CATASTROPHIC"),
        WORST_STORM_CELL("storm_with_shape", 1, 4, true, threat = "DESTRUCTIVE"),
        CIVIL_EMERGENCY("emergency_without_code", 0, 4, true, hasEnd = false, hasCode = false, event = "Civil Emergency Message"),
        EVACUATION("emergency_without_code", 0, 4, true, hasEnd = false, hasCode = false, event = "Evacuation Immediate");

        val isWorst: Boolean get() = threat != null
    }

    /** [action] is that of its code, null for the recorded one. */
    private class Message(val id: String, val kind: Kind, val sent: Long, val expires: Long, val ends: Long?, val follows: List<Message>, val action: String? = null)

    /** Something that happens at a place; [goneAt] is when the service ended it, and [end] the message that says so, if there is one. */
    private class Event(val place: LocationItem, first: Message) {
        val messages = mutableListOf(first)
        var goneAt: Long? = null
        var end: Message? = null
        val last: Message get() = messages.last()
        fun isInForce(at: Long): Boolean = goneAt == null && last.ends.let { it == null || it > at }
    }

    /** What the phone shows: a message of an event, until the minute that the phone knows as its end. */
    private class Shown(val event: Event, val message: Message, val until: Long?)

    /** What the user knows of an event: the severity it was last shown with, and whether it has had the highest damage threat since it was first told. */
    private class Told(val severity: Int, val wasWorst: Boolean)

    private enum class Answer { TRUE, EMPTY, NONE, STATUS, NONSENSE }

    private class Run(private val seed: Int) {
        val history = mutableListOf<String>()
        private val random = Random(seed)
        private val tabs = listOf(listOf(DULUTH), listOf(DULUTH, DULUTH), listOf(DULUTH, NEWARK), listOf(DULUTH, NEWARK, DULUTH)).random(random)
        private val places = tabs.distinct()
        private val phone = NwsSyncRig(tabs)
        private val events = mutableListOf<Event>()
        private var now = 0L
        private var messageCount = 0
        private var starts = 1

        private var shown = places.associateWith { emptyList<Shown>() }

        /** Every event that was announced; one that is quiet now is not in it. */
        private val told = mutableMapOf<Event, Told>()
        private val mayRepeat = mutableSetOf<Event>()
        private var isAllowed = true
        private var isMissed = false

        fun play(): String? {
            repeat(random.nextInt(3)) { issue() }
            repeat(SYNCS) { number ->
                if (number > 0) letPass(if (random.nextInt(6) == 0) random.nextLong(60, 8 * 60) else 15L)
                if (random.nextInt(12) == 0) startPhone()
                if (random.nextInt(10) == 0) switchNotifications()
                val isCleared = random.nextInt(10) == 0
                sync(isCleared)?.let { return "$it (seed $seed, at $now min)" }
            }
            return null
        }

        private fun letPass(minutes: Long) {
            val end = now + minutes
            for (at in List(random.nextInt(4)) { random.nextLong(now + 1, end + 1) }.sorted()) {
                now = at
                doSomething()
            }
            now = end
            phone.pass(minutes)
        }

        private fun startPhone() {
            history += "  the phone restarts"
            phone.startPhone(++starts)
        }

        private fun switchNotifications() {
            isAllowed = !isAllowed
            history += "  notifications ${if (isAllowed) "allowed" else "forbidden"}"
            phone.allowNotifications(isAllowed)
        }

        // The service

        private fun inForce(place: LocationItem? = null) = events.filter { (place == null || it.place == place) && it.isInForce(now) }

        private fun doSomething() {
            val event = inForce().randomOrNull(random)
            when (random.nextInt(8)) {
                0, 1 -> issue()
                2, 3 -> if (event != null) update(event)
                4 -> inForce().filter { it.last.ends != null && it.last.action != "EXP" }.randomOrNull(random)?.let(::announceTheEnd)
                5, 6 -> if (event != null) end(event)
                else -> inForce().filter { it.last.kind == Kind.WATCH }.randomOrNull(random)?.let { watch ->
                    end(watch, "UPG")
                    issue(Kind.FREEZE, watch.place)
                }
            }
        }

        private fun newMessage(kind: Kind, follows: List<Message> = emptyList(), action: String? = null): Message {
            val ends = if (kind.hasEnd) now + random.nextLong(5, 500) else null
            // The message can be replaced before or after the event ends.
            return Message("m${++messageCount}", kind, now, now + random.nextLong(5, 400), ends, follows, action)
        }

        private fun issue(kind: Kind = Kind.entries.filter { it != Kind.FREEZE }.random(random), place: LocationItem = places.random(random)) {
            if (inForce(place).size > 3) return
            val event = Event(place, newMessage(kind)).also { events += it }
            history += "  $now ${place.name}: ${describe(event.last)}"
        }

        private fun describe(message: Message) =
            "${message.id} ${message.kind}, replaced by ${message.expires}, ends ${message.ends}" + if (message.follows.isEmpty()) "" else ", follows ${message.follows.map { it.id }}"

        private fun update(event: Event) {
            val kinds = Kind.entries.filter { it != Kind.WATCH && it != Kind.FREEZE && it.hasEnd == event.last.kind.hasEnd }
            val worst = mapOf(Kind.TORNADO to Kind.WORST_TORNADO, Kind.STORM_CELL to Kind.WORST_STORM_CELL)[event.last.kind]
            val kind = when {
                worst != null && random.nextInt(3) == 0 -> worst
                event.last.kind == Kind.WATCH || random.nextBoolean() -> event.last.kind
                else -> kinds.random(random)
            }
            event.messages += newMessage(kind, event.messages.toList())
            history += "  $now ${event.place.name}: ${describe(event.last)}"
        }

        /** The office says that [event] will run out: at its end, or some minutes from now. It is in force until then. */
        private fun announceTheEnd(event: Event) {
            val old = event.last
            val ends = if (random.nextBoolean()) old.ends!! else minOf(old.ends!!, now + 10)
            event.messages += Message("m${++messageCount}", old.kind, now, ends + 2, ends, event.messages.toList(), "EXP")
            history += "  $now ${event.place.name}: will run out, ${describe(event.last)}"
        }

        private fun end(event: Event, action: String = listOf("CAN", "UPG").random(random)) {
            event.goneAt = now
            if (event.last.kind.hasCode && random.nextBoolean()) event.end = newMessage(event.last.kind, event.messages.toList(), action)
            history += "  $now ${event.place.name}: ${event.last.id} is over" + (event.end?.let { ", listed as $action by ${it.id}" } ?: "")
        }

        /** What the service lists for [place]: also ends for half an hour, and an event that has ended by itself until its message is replaced. */
        private fun listing(place: LocationItem): String {
            val here = events.filter { it.place == place }
            val current = here.filter { it.isInForce(now) || (it.goneAt == null && it.last.expires > now) }.map { it.last }
            val ends = here.mapNotNull { it.end }.filter { it.sent > now - 30 }
            val test = if (random.nextInt(10) == 0) NwsRecordings.alerts("test_message") else emptyList()
            return NwsRecordings.answerWith(((current + ends).map(::jsonOf) + test).shuffled(random))
        }

        private fun jsonOf(message: Message): JsonObject {
            val (current, expired) = message.follows.partition { it.expires > message.sent }
            return NwsRecordings.message(
                message.kind.file, message.kind.index, message.id, sent = phone.time(message.sent), expires = phone.time(message.expires),
                ends = message.ends?.let { phone.time(it) }, follows = current.map { it.id }, followsExpired = expired.map { it.id }, action = message.action,
                event = message.kind.event, threat = message.kind.threat
            )
        }

        // The phone

        /** The answers to the requests for a place in this sync, in turn: never two empty ones by mistake one after the other. */
        private fun randomAnswers(): List<Answer> {
            if (random.nextInt(3) > 0) return List(ANSWERS) { Answer.TRUE }
            val answers = mutableListOf<Answer>()
            while (answers.size < ANSWERS) {
                val next = if (random.nextBoolean()) Answer.TRUE else Answer.entries.random(random)
                if (next != Answer.EMPTY || answers.lastOrNull() != Answer.EMPTY) answers += next
            }
            return answers
        }

        /** The true answer for a place, an empty one that is believed, or null when no request led to an answer. [failures] counts the tabs that failed. */
        private class Outcome(val isTrue: Boolean?, val failures: Int, val attempts: Int)

        private fun outcomeOf(place: LocationItem, answers: List<Answer>, isTrulyEmpty: Boolean, holdsSomething: Boolean): Outcome {
            val queue = ArrayDeque(answers)
            var failures = 0
            val tabsHere = tabs.count { it == place }
            repeat(tabsHere) {
                var answer = queue.removeFirst()
                if (holdsSomething && (answer == Answer.EMPTY || (answer == Answer.TRUE && isTrulyEmpty))) answer = queue.removeFirst()
                if (answer == Answer.TRUE || answer == Answer.EMPTY) return Outcome(answer == Answer.TRUE, failures, failures + 1)
                failures++
            }
            return Outcome(null, failures, failures)
        }

        private fun sync(isCleared: Boolean): String? {
            val known = if (isCleared) phone.clearCache() else emptyMap()
            if (isCleared) {
                mayRepeat += shown.values.flatten().filter { it.until != null && it.until <= now }.map { it.event }
                // Of what is known then, the severity counts and no more.
                for (event in told.keys.toList()) {
                    val message = shown.values.flatten().firstOrNull { it.event == event }?.message ?: continue
                    told[event] = Told(message.kind.severity, wasWorst = message.kind.isWorst)
                }
                shown = places.associateWith { emptyList() }
            }
            val answers = places.associateWith { randomAnswers() }
            val listings = places.associateWith { listing(it) }
            val queues = answers.mapValues { ArrayDeque(it.value) }
            phone.answer = { place ->
                when (queues.getValue(place).removeFirst()) {
                    Answer.TRUE -> listings.getValue(place)
                    Answer.EMPTY -> NOTHING
                    Answer.NONE -> throw IOException("no connection")
                    Answer.STATUS -> throw HttpStatusException(listOf(400, 403, 404, 500, 503).random(random))
                    Answer.NONSENSE -> "<html>Down for maintenance</html>"
                }
            }
            val held = places.associateWith { place -> shown.getValue(place).filter { it.until == null || it.until > now } }
            val outcomes = places.associateWith { outcomeOf(it, answers.getValue(it), listings[it] == NOTHING, held.getValue(it).isNotEmpty()) }
            shown = places.associateWith { place ->
                when (outcomes.getValue(place).isTrue) {
                    null -> held.getValue(place)
                    false -> emptyList()
                    true -> inForce(place).map { Shown(it, it.last, untilWhen(it.last)) }
                }
            }
            phone.sync(known)
            history += "sync $now${if (isCleared) " after a clear" else ""}, ${answers.map { "${it.key.name} ${it.value}" }} -> ${places.joinToString(" | ") { phone.state(it) }}"
            if (!isAllowed) isMissed = true
            return check(isCleared, isEveryFetchFailed = outcomes.values.sumOf { it.failures } == outcomes.values.sumOf { it.attempts })
        }

        /** [event] is known now as [kind]. After a gap it counts as a new one, which knows nothing of a threat before it. */
        private fun hear(event: Event, kind: Kind) {
            told[event] = Told(kind.severity, kind.isWorst || (told[event]?.wasWorst == true && event !in mayRepeat))
            mayRepeat -= event
        }

        /** What the phone knows as the end of [message] when it is listed now: none when the code says so, or when the message's own time has passed. */
        private fun untilWhen(message: Message): Long? = message.ends ?: message.expires.takeIf { !message.kind.hasCode && it > now }

        private fun check(isCleared: Boolean, isEveryFetchFailed: Boolean): String? {
            val isAnnouncing = isAllowed && isMissed
            var notifications = 0
            for (place in places) {
                val expected = shown.getValue(place).associateBy { it.message.id }
                val alerts = phone.shownAt(place)
                if (alerts.map { it.id }.toSet() != expected.keys || alerts.size != expected.size) {
                    return "shown: ${alerts.map { it.id }} instead of ${expected.keys} in ${place.name}"
                }
                for (alert in alerts) {
                    val event = expected.getValue(alert.id).event
                    val kind = expected.getValue(alert.id).message.kind
                    val sounds = phone.postsOf(alert, place).count { it }
                    if (phone.notificationOf(alert, place) != null) notifications++
                    if (!kind.isLoud) {
                        if (sounds > 0 || phone.notificationOf(alert, place) != null) return "quiet: ${alert.id} in ${place.name}"
                        told -= event
                        mayRepeat -= event
                        continue
                    }
                    if (!isAllowed) {
                        if (sounds > 0) return "forbidden: ${alert.id} in ${place.name}"
                        hear(event, kind)
                        continue
                    }
                    if (phone.notificationOf(alert, place) == null) return "no notification: ${alert.id} in ${place.name}"
                    val before = told[event]
                    val isRiseToWorst = before != null && kind.isWorst && !before.wasWorst && !isCleared
                    val isNews = isAnnouncing || before == null || kind.severity > before.severity || isRiseToWorst
                    if (isNews && sounds != 1) return "sound: $sounds for ${alert.id} in ${place.name}"
                    if (!isNews && sounds > (if (event in mayRepeat) 1 else 0)) return "silence: $sounds sounds for ${alert.id} in ${place.name}"
                    hear(event, kind)
                }
            }
            if (isAllowed && phone.notificationCount() != notifications) return "stray notifications: ${phone.notificationCount()} instead of $notifications"
            if (isAnnouncing && !(isEveryFetchFailed && notifications == 0)) isMissed = false
            val shownEvents = shown.values.flatten().map { it.event }.toSet()
            mayRepeat += told.keys - shownEvents
            return null
        }
    }

    private companion object {
        // 3000 seeds from 1 on were played for gate R6.6. 41 finds a rise of a Tornado Warning to the highest damage threat that makes no sound.
        val SEEDS = (1..12) + 41
        const val SYNCS = 30
        const val SHOWN = 4

        /** More than the requests for a place in one sync: two tabs, twice each. */
        const val ANSWERS = 5
        val NOTHING = NwsRecordings.answerWith(emptyList())
    }
}
