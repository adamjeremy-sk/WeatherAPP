// Plays random alerts of the U.S. National Weather Service and random failures on a phone, and checks after every sync that it shows what it must.
package com.weatherapp.libre.alerts

import com.google.gson.JsonObject
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.DULUTH
import com.weatherapp.libre.alerts.NwsSyncRig.Companion.NEWARK
import com.weatherapp.libre.alerts.workers.KnownAlert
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
 * - quiet: advisories and statements have no notification, nor has a warning that the phone first sees in the message that it will run out, unless
 *   it is an emergency; every other alert that is shown has one, and there is no other.
 * - silence: an event that was announced makes no second sound, unless it is more serious now than when it was last shown or was quiet in between.
 *   A tornado or flash flood emergency is more serious than any other warning, also when the same event was one before.
 * - sound: an event that was never announced makes one sound when it is shown.
 * - name: an emergency has its own name, and nothing else has.
 *
 * Accepted limits, played here ([Run.mayRepeat]). Each is an event in force that the phone had to let go; it sounds once more when it is shown again:
 * - An event without an end and a code reaches the time of its message, or one is extended just before its end, and the sync after that fails.
 *   Until a sync is answered it is not shown. Without the failure it comes back in that sync, silently.
 * - The cache was cleared, and the sync after it fails, or gets an empty answer by mistake: with nothing held, an empty answer is believed.
 * - The cache was cleared after such an end had passed and before the next sync: what has expired does not count as known.
 * - The first sync after notifications were allowed again announces every warning (MissedNotifications).
 * - The cache was cleared, and another sync runs before the one that the clear asked for: nothing says to it what the user knows. The same between
 *   two clears.
 * And one that is played as a rule: when the cache was cleared and the message listed then says that the warning will run out, the phone takes it for
 * one that it never announced. Unless it is an emergency, it is in the app only from then on, and it sounds again if it goes on after all.
 *
 * Accepted limits that are not played:
 * - A valid list that lacks a warning by mistake ends it, and it rings again when it is listed again. So does every warning after two empty lists in
 *   a row, such as an hour of them: the second one is believed.
 * - Of two messages at one place that name the same old one, one goes on with its notification; the other one is new and rings.
 * - When a Flash Flood Warning has split like that into an emergency and a part of lower severity, the cache is cleared, and then the other part rises
 *   too, it stays silent when the first part was an emergency at the clear: both name the old message, which is known at the highest severity of
 *   the two.
 * - The process dies between the write of the cache and the notification: the next sync takes what is cached for announced and posts without sound.
 * - A correction that names no earlier message is a new alert, and rings again.
 * - Without an expiry, as for a warning until further notice, the notification has no timeout and the banner no end: a phone without a network
 *   keeps both until a sync is answered.
 * - A warning that names the watch it replaces, right after the cache was cleared, is taken for an update and stays silent, as only the ids of what
 *   was cleared are known. No recorded warning names its watch.
 * An alert that cannot be read has tests of its own.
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

    /** A recorded alert that the made-up ones are like. [level] is its severity, from 1 to 4, or [EMERGENCY]; an [isLoud] one is announced. */
    private enum class Kind(
        val file: String,
        val index: Int,
        val level: Int,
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
        FLASH_FLOOD("storm_with_shape", 3, 3, true),
        MISSING_PERSON("emergency_without_code", 0, 4, false, hasEnd = false, hasCode = false),

        // Recorded messages with a word that no recording has (NwsRecordings.message).
        WORST_TORNADO("tornado_whole_life", 0, 5, true, threat = "CATASTROPHIC"),
        WORST_FLASH_FLOOD("storm_with_shape", 3, 5, true, threat = "CATASTROPHIC"),
        WORST_STORM_CELL("storm_with_shape", 1, 4, true, threat = "DESTRUCTIVE"),
        CIVIL_EMERGENCY("emergency_without_code", 0, 4, true, hasEnd = false, hasCode = false, event = "Civil Emergency Message"),
        EVACUATION("emergency_without_code", 0, 4, true, hasEnd = false, hasCode = false, event = "Evacuation Immediate");

        /** The same event with the highest damage threat, or without it; null when it names no threat. */
        val counterpart: Kind?
            get() = when (this) {
                TORNADO -> WORST_TORNADO
                WORST_TORNADO -> TORNADO
                FLASH_FLOOD -> WORST_FLASH_FLOOD
                WORST_FLASH_FLOOD -> FLASH_FLOOD
                STORM_CELL -> WORST_STORM_CELL
                WORST_STORM_CELL -> STORM_CELL
                else -> null
            }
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

    /** What the phone shows: a message of an event, until the minute that the phone knows as its end; with a notification when it [isLoud]. */
    private class Shown(val event: Event, val message: Message, val until: Long?, val isLoud: Boolean)

    /**
     * What a clear of the cache hands on to the sync that it asks for, until that one has run: [known] for the phone, and [shown], the same for the
     * model. A sync of which every fetch failed runs once more ([isRetry]).
     */
    private class Clear(var known: Map<String, Map<String, KnownAlert>>, val shown: List<Shown>, var isRetry: Boolean = false)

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

        /** The level that every announced event was last shown with; one that is quiet now is not in it. */
        private val told = mutableMapOf<Event, Int>()
        private val mayRepeat = mutableSetOf<Event>()
        private var isAllowed = true
        private var isMissed = false
        private var clear: Clear? = null

        fun play(): String? {
            repeat(random.nextInt(3)) { issue() }
            repeat(SYNCS) { number ->
                if (number > 0) letPass(if (random.nextInt(6) == 0) random.nextLong(60, 8 * 60) else 15L)
                if (random.nextInt(12) == 0) startPhone()
                if (random.nextInt(10) == 0) switchNotifications()
                if (clear == null && random.nextInt(8) == 0) clearCache()
                // The sync of the clear runs now, or after another one: right after it or at a later time.
                val isOfTheClear = clear != null && random.nextBoolean()
                sync(isOfTheClear)?.let { return "$it (seed $seed, at $now min)" }
                if (clear != null && random.nextBoolean()) sync(true)?.let { return "$it (seed $seed, at $now min)" }
            }
            return null
        }

        private fun clearCache() {
            history += "  the cache is cleared"
            val isOver = { it: Shown -> it.until != null && it.until <= now }
            clear = Clear(phone.clearCache(), shown.values.flatten().filter { it.isLoud && !isOver(it) })
            // Until a sync shows it again, and unless that is the one of the clear.
            mayRepeat += told.keys
            shown = places.associateWith { emptyList() }
        }

        private fun letPass(minutes: Long) {
            val end = now + minutes
            for (at in List(random.nextInt(4)) { random.nextLong(now + 1, end + 1) }.sorted()) {
                now = at
                doSomething()
            }
            now = end
            phone.pass(minutes)
            // As the rig does with the stored times.
            clear?.apply { known = known.mapValues { (_, alerts) -> alerts.mapValues { (_, it) -> it.copy(expiresAt = it.expiresAt?.minus(minutes * 60)) } } }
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

        /** Often one that can have the highest damage threat, so that some rise to it, fall, and rise again within a run. */
        private fun randomKind(): Kind {
            val hasThreat = random.nextInt(3) == 0
            return Kind.entries.filter { it != Kind.FREEZE && (it.counterpart != null || !hasThreat) }.random(random)
        }

        private fun issue(kind: Kind = randomKind(), place: LocationItem = places.random(random)) {
            if (inForce(place).size > 3) return
            val event = Event(place, newMessage(kind)).also { events += it }
            history += "  $now ${place.name}: ${describe(event.last)}"
        }

        private fun describe(message: Message) =
            "${message.id} ${message.kind}, replaced by ${message.expires}, ends ${message.ends}" + if (message.follows.isEmpty()) "" else ", follows ${message.follows.map { it.id }}"

        private fun update(event: Event) {
            val kinds = Kind.entries.filter { it != Kind.WATCH && it != Kind.FREEZE && it.hasEnd == event.last.kind.hasEnd }
            val counterpart = event.last.kind.counterpart
            val kind = when {
                counterpart != null && random.nextBoolean() -> counterpart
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

        /** [isOfTheClear]: the one that the [clear] asked for, which gets what the user knew then. */
        private fun sync(isOfTheClear: Boolean): String? {
            val handedOn = if (isOfTheClear) clear else null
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
            val before = shown
            shown = places.associateWith { place ->
                when (outcomes.getValue(place).isTrue) {
                    null -> held.getValue(place)
                    false -> emptyList()
                    true -> inForce(place).map { Shown(it, it.last, untilWhen(it.last), isLoud(it, before.getValue(place))) }
                }
            }
            phone.sync(handedOn?.known.orEmpty())
            history += "sync $now${if (isOfTheClear) " of the clear" else ""}, ${answers.map { "${it.key.name} ${it.value}" }} -> ${places.joinToString(" | ") { phone.state(it) }}"
            if (!isAllowed) isMissed = true
            val isEveryFetchFailed = outcomes.values.sumOf { it.failures } == outcomes.values.sumOf { it.attempts }
            if (handedOn != null) {
                if (isEveryFetchFailed && !handedOn.isRetry) handedOn.isRetry = true else clear = null
            }
            // What the cache held counts more than what was known before the clear, which is there for the rest.
            val heldEvents = before.values.flatten().filter { it.isLoud }.map { it.event }.toSet()
            val knownLevels = handedOn?.shown.orEmpty().filter { (it.until == null || it.until > now) && it.event !in heldEvents }
                .associate { it.event to it.message.kind.level }
            return check(isEveryFetchFailed, knownLevels)
        }

        /**
         * A message that the event will run out is announced no more, unless it is an emergency; it only goes on with a notification that was there
         * [before] this sync.
         */
        private fun isLoud(event: Event, before: List<Shown>): Boolean = event.last.kind.isLoud &&
            (event.last.action != "EXP" || event.last.kind.level == EMERGENCY || before.any { it.event == event && it.isLoud })

        /** The user knows [event] now as [kind]. */
        private fun hear(event: Event, kind: Kind) {
            told[event] = kind.level
            mayRepeat -= event
        }

        /** What the phone knows as the end of [message] when it is listed now: none when the code says so, or when the message's own time has passed. */
        private fun untilWhen(message: Message): Long? = message.ends ?: message.expires.takeIf { !message.kind.hasCode && it > now }

        /** [knownLevels] are those that the sync of a clear compares with, for events that the cache did not hold. */
        private fun check(isEveryFetchFailed: Boolean, knownLevels: Map<Event, Int>): String? {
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
                    if ((alert.eventNative in setOf("TORNADO EMERGENCY", "FLASH FLOOD EMERGENCY")) != (kind.level == EMERGENCY)) {
                        return "name: ${alert.eventNative} for ${alert.id} in ${place.name}"
                    }
                    if (!expected.getValue(alert.id).isLoud) {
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
                    val known = knownLevels[event]
                    val before = known ?: told[event]
                    val isNews = isAnnouncing || before == null || kind.level > before
                    if (isNews && sounds != 1) return "sound: $sounds for ${alert.id} in ${place.name}"
                    if (!isNews && sounds > (if (event in mayRepeat && known == null) 1 else 0)) return "silence: $sounds sounds for ${alert.id} in ${place.name}"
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
        // The seeds from 3301 to 3600 and from 3601 to 4600 were played for gate R6.6, and 3000 before the sync of a clear could come later. 28 finds a
        // rise to an emergency that makes no sound; 3319 and 3346 find one that makes two, in another sync and in that of the clear.
        val SEEDS = (1..12) + 19 + 28 + 3319 + 3346
        /** The level of an emergency. */
        const val EMERGENCY = 5
        const val SYNCS = 30
        const val SHOWN = 4

        /** More than the requests for a place in one sync: two tabs, twice each. */
        const val ANSWERS = 5
        val NOTHING = NwsRecordings.answerWith(emptyList())
    }
}
