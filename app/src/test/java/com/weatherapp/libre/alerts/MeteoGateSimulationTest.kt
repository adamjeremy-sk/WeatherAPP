// Plays random warnings and random failures on a phone with two places, and checks after every sync that it shows what it must.
package com.weatherapp.libre.alerts

import android.app.Notification
import com.weatherapp.libre.LocationItem
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.BERLIN
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.MUNICH
import com.weatherapp.libre.alerts.FakeMeteoGate.Companion.httpError
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.HOUR
import com.weatherapp.libre.alerts.MeteoGateSyncRig.Companion.MINUTE
import com.weatherapp.libre.alerts.SimulatedCountry.Warning
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import kotlin.random.Random

/**
 * The rules, checked after every sync:
 * - expired: nothing is shown after its expiry.
 * - dropped: whatever fails, a warning that was shown and is in force stays.
 * - missing, left: when everything was answered, exactly the warnings in force are shown.
 * - neither: a warning that goes because the service named its follower leaves that one in its place in the same sync, however late it was listed.
 * - sound: a warning makes one sound at a place; none when it alone follows one that is as severe, by the word of the service.
 *
 * Accepted exceptions, each with a limit in time:
 * - A warning listed over 10 minutes after it was sent is asked for once an hour ([Run.isVisible]).
 * - The end of a warning whose follower the phone never sees (green and filtered out, or itself over before the sync) is
 *   learned from the next full listing, within 3 hours ([Run.mayStay]).
 * - So is one whose recheck is not made: at most four windows a sync, none of those due from before in a burst, and those of a
 *   place are lost when a forced full listing fails, or when the request for new warnings fails for both places ([Run.noteWhatFailed]).
 * - A file that failed is asked for again after an hour, and until then the result counts as incomplete ([Run.noteWhatFailed]).
 * - The kept listing is lost, and the process does not have the files of a warning that is over: it stays until it expires,
 *   because to know it again would take the files of every superseded warning around the place ([Run.untracked]).
 * - The kept listing is lost, and the next one lacks the Cancel that is the only sign of an end: the warning comes back until a
 *   complete listing ([Run.mayComeBack]).
 * - As many warnings in one language only as in another only, all after page 1, are not noticed, because that would take reading
 *   both languages in full: [SimulatedCountry] has none that is in German only.
 *
 * More that are not played here; the seeds are those of the reviewer's own simulation:
 * - A green Cancel that comes without a mark on the warning it ends is left out by the level filter where that is in use, so the old
 *   warning stays until its expiry.
 * - The service can mark a warning some minutes before it lists the one that follows. Seen live on 2026-12-23: France superseded its
 *   warnings at 09:00:26Z and the new ones were listed only some minutes later. A sync in between shows none until the next one, 15 minutes later.
 *   When the follower was sent long before it is listed, that can take up to an hour: only the hourly request reaches back that far.
 * - A phone clock more than 20 min fast can switch the immediate request for a follower off, because the end then seems older than the
 *   last request that reached back far. One more than 5 min slow can leave a place blank until the next sync.
 * - The service names a follower per area, `successors` keeps one per warning: a second one that is listed late waits up to an hour
 *   (seed 43195). None of the recordings has such a warning.
 * - A warning over 5 days old with two areas at the place, one of them superseded, is dropped although the other is in force
 *   (seed 41344): a full listing does not reach back that far, so only the superseded area is left.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MeteoGateSimulationTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun everySyncShowsWhatItMust() {
        val broken = mutableListOf<Pair<String, String>>()
        for (seed in SEEDS) {
            val run = Run(seed)
            run.play()?.let { broken += it to run.history.joinToString("\n") }
        }
        if (broken.isEmpty()) return
        val kinds = broken.groupBy { it.first.substringBefore(':') }
        fail(
            "${broken.size} of ${SEEDS.size} runs. " + kinds.map { "${it.key} ${it.value.size}" } + "\n" +
                kinds.values.flatMap { it.take(SHOWN) }.joinToString("\n\n") { (what, history) -> "$what\n$history" }
        )
    }

    private inner class Run(private val seed: Int) {
        val history = mutableListOf<String>()
        private val random = Random(seed)
        private val pageSize = if (random.nextBoolean()) 100 else 4
        private val rig = MeteoGateSyncRig(folder.newFolder(), PLACES, START, pageSize)
        private val country = SimulatedCountry(rig, random) { history += it }

        private var shown = PLACES.associateWith { emptyList<Warning>() }
        private val told = PLACES.associateWith { mutableSetOf<Warning>() }

        private var fullAt = 0L
        private var failedFullAt = 0L
        private var isRecheckDue = false
        private var rechecks = 0
        private var recheckedAt = 0L
        private var recheckLostAt = 0L
        private val missingFiles = mutableMapOf<String, Long>()

        /** The files that the process remembers, since when. */
        private val remembered = mutableMapOf<String, Long>()
        private var isListingLost = false
        /** What was shown when the kept listing was lost, until an answered sync, and those of it that the app cannot know any more. */
        private val lost = mutableSetOf<Warning>()
        private val untracked = mutableSetOf<Warning>()

        /** What went wrong, or null. */
        fun play(): String? {
            country.addFirstOnes()
            var minute = 0L
            repeat(SYNCS) { number ->
                if (number > 0) {
                    val wait = when (random.nextInt(12)) {
                        0 -> random.nextLong(1, 5)
                        1 -> random.nextLong(60, 8 * 60)
                        else -> 15L
                    }
                    for (at in List(random.nextInt(3)) { random.nextLong(1, wait + 1) }.sorted()) {
                        rig.at(minute + at)
                        history += "  ${minute + at} min"
                        country.doSomething()
                    }
                    minute += wait
                    if (random.nextInt(8) == 0) restart()
                    if (random.nextInt(20) == 0) loseFile()
                }
                rig.at(minute)
                sync(minute)?.let { return "$it (seed $seed, at $minute min)" }
            }
            return null
        }

        private fun restart() {
            history += "  the process restarts"
            rig.restartProcess()
            remembered.clear()
        }

        private fun loseFile() {
            history += "  the kept listing is lost"
            rig.loseListings()
            lost += shown.values.flatten()
            fullAt = 0L
            isListingLost = true
        }

        private var failures = 0

        /** Chooses what fails in the next sync. */
        private fun chooseFailures(): String {
            val service = rig.service
            service.fileErrors.clear()
            service.listingError = { null }
            failures = 0
            fun failWhen(isHit: (FakeMeteoGate.ListRequest) -> Boolean, error: () -> Exception) {
                service.listingError = { request -> if (isHit(request)) error().also { failures++ } else null }
            }
            val listing = when (random.nextInt(12)) {
                0 -> "no connection".also { failWhen({ true }) { IOException("no connection") } }
                1 -> "HTTP 429 from some request on".also {
                    var left = random.nextInt(8)
                    failWhen({ left-- <= 0 }) { httpError(429) }
                }
                2, 3 -> "some windows".also {
                    val salt = random.nextInt()
                    failWhen({ Random(it.datetime.hashCode() + salt).nextInt(3) == 0 }) { IOException("timeout") }
                }
                4 -> "later pages".also { failWhen({ it.page > 1 }) { httpError(500) } }
                else -> null
            }
            val files = if (random.nextInt(4) > 0) emptyList() else
                country.warnings.filter { random.nextInt(3) == 0 }.flatMap { it.files }.filter { random.nextBoolean() }
            for (file in files) service.fileErrors[file] = IOException("timeout")
            return listOfNotNull(listing, files.takeIf { it.isNotEmpty() }?.toString()).joinToString().ifEmpty { "nothing" }
        }

        private fun sync(minute: Long): String? {
            val plan = chooseFailures()
            rig.service.forgetRequests()
            rig.removeExpired()
            val before = PLACES.associateWith { place -> shown.getValue(place).filter { it.expiresMillis > rig.clock } }
            val posted = PLACES.associateWith { place -> rig.shownAt(place).mapNotNull { rig.notificationOf(it, place) } }
            untracked += lost.filter { warning ->
                warning.marks.isNotEmpty() && !warning.files.all { file -> remembered[file]?.let { rig.clock - it < 3 * HOUR } ?: false }
            }
            // The tabs of the last minutes share a listing, so this sync may ask for nothing, or only for what one place needs.
            val isShared = rig.clock - rig.keptTime("requestedAtMillis") < 5 * MINUTE
            rig.sync(minute)

            val after = PLACES.associateWith { place -> rig.shownAt(place).map { country[it.id.removePrefix("cap.")] } }
            val sounds = PLACES.associateWith { place ->
                rig.shownAt(place).filter { alert ->
                    val notification = rig.notificationOf(alert, place)
                    notification != null && notification.groupAlertBehavior != Notification.GROUP_ALERT_SUMMARY &&
                        posted.getValue(place).none { it === notification }
                }.map { country[it.id.removePrefix("cap.")] }
            }
            history += "sync $minute, fails: $plan; ${rig.service.listRequests.size} requests -> " + PLACES.joinToString { place ->
                "${place.name} ${after.getValue(place).map { if (it in sounds.getValue(place)) "${it.id} with sound" else it.id }}"
            }
            history += rig.service.listRequests.joinToString(prefix = "      asked: ") { "${(START + minute * MINUTE - it.sentFrom.toEpochMilli()) / MINUTE}..${(START + minute * MINUTE - it.sentTo.toEpochMilli()) / MINUTE} ${it.language.orEmpty()} ${it.level?.take(1).orEmpty()} p${it.page}" }
            val isAnswered = noteWhatFailed() && !isShared
            shown = after
            for (place in PLACES) check(place, before.getValue(place), after.getValue(place), sounds.getValue(place), isAnswered)?.let { return it }
            if (rig.notificationCount() != after.values.sumOf { it.size }) return "notifications: ${rig.notificationCount()}"
            noteWhatIsRemembered(isAnswered)
            return null
        }

        /** Whether the app asked, and got everything it asked for and needs. */
        private fun noteWhatFailed(): Boolean {
            val service = rig.service
            for (file in service.messageRequests + service.shapeRequests) {
                if (file !in service.fileErrors) {
                    missingFiles.remove(file)
                    remembered[file] = rig.clock
                } else {
                    failures++
                    missingFiles[file] = rig.clock
                }
            }
            val requests = service.listRequests
            val first = requests.firstOrNull() ?: return false
            val isFullAtOnce = first.sentTo.epochSecond - first.sentFrom.epochSecond >= 23 * 3600
            val hasFull = requests.any { it.sentTo.epochSecond - it.sentFrom.epochSecond >= 23 * 3600 }
            val isFullDone = rig.keptTime("fullAtMillis") == rig.clock
            // A full listing that only the second place needed tells the first one nothing before the next sync.
            if (isFullDone && isFullAtOnce) fullAt = rig.clock
            if (hasFull && !isFullDone) failedFullAt = rig.clock

            val (inFirstWindow, others) = requests.partition { it.datetime == first.datetime }
            // One that reaches back over an hour looks for a follower; a recheck asks for a few minutes at most.
            val asRecheck = others.count { it.sentTo.epochSecond - it.sentFrom.epochSecond < 3600 }
            rechecks = (if (rig.clock - recheckedAt < 5 * MINUTE) rechecks else 0) + asRecheck
            if (asRecheck > 0) recheckedAt = rig.clock
            val isForcedFullLost = hasFull && !isFullAtOnce && !isFullDone
            val isAskedAgainForTheSecondPlace = !isFullAtOnce && inFirstWindow.count { it.page == 1 && it.level == null && it.language == null } > 1
            val areTooMany = rechecks >= 4
            if (isForcedFullLost || isAskedAgainForTheSecondPlace || areTooMany) recheckLostAt = rig.clock
            if (failures > 0) isRecheckDue = true
            else if (fullAt == rig.clock || (inFirstWindow.size == 1 && !areTooMany)) isRecheckDue = false

            val isLinkGone = missingFiles.any { (_, at) -> rig.clock - at < HOUR }
            return failures == 0 && !isLinkGone && rig.clock - failedFullAt >= 5 * MINUTE
        }

        private fun noteWhatIsRemembered(isAnswered: Boolean) {
            fullAt = rig.keptTime("fullAtMillis")
            if (!isAnswered) return
            lost.clear()
            isListingLost = false
        }

        private fun check(place: LocationItem, before: List<Warning>, after: List<Warning>, sounds: List<Warning>, isAnswered: Boolean): String? {
            val inForce = country.warnings.filter { country.isInForce(it, place) }
            after.firstOrNull { it.expiresMillis <= rig.clock }?.let { return "expired: ${it.id} in ${place.name}" }
            before.firstOrNull { it in inForce && it !in after }?.let { return "dropped: ${it.id} in ${place.name}" }
            if (isAnswered) {
                (before - after.toSet()).mapNotNull { followerByNameOf(it, place) }.firstOrNull { it in inForce && it !in after }
                    ?.let { return "neither: ${it.id} in ${place.name}" }
                inForce.firstOrNull { it !in after && isVisible(it) }?.let { return "missing: ${it.id} in ${place.name}" }
                after.firstOrNull { it !in inForce && !mayStay(it, place) }?.let { return "left: ${it.id} in ${place.name}" }
            }
            if (isAnswered) sounds.firstOrNull { followsSilently(it, place, before - after.toSet()) }?.let { return "sound of a follower: ${it.id} in ${place.name}" }
            sounds.firstOrNull { !told.getValue(place).add(it) && !mayComeBack(it, place) }?.let { return "sound: ${it.id} in ${place.name}" }
            return null
        }

        /** Whether [warning], and no other, took the place of the only one of [gone], as the service said, and is no more severe. */
        private fun followsSilently(warning: Warning, place: LocationItem, gone: List<Warning>): Boolean {
            val old = gone.singleOrNull { it.isMarkedAt(place) } ?: return false
            return old.severity >= warning.severity && old.marks.all { (_, mark) -> mark.follower == warning && mark.namesFollower } &&
                country.warnings.none { it != warning && old.id in it.names }
        }

        /** The one warning that the service named for all of [gone], when no other message ended that at [place]. */
        private fun followerByNameOf(gone: Warning, place: LocationItem): Warning? {
            if (country.endsOf(gone, place).any { !it.isMark }) return null
            return gone.marks.values.map { mark -> mark.follower.takeIf { mark.namesFollower } }.distinct().singleOrNull()
        }

        /** Whether an answered sync has seen [warning]: one that is listed late is asked for once an hour. */
        private fun isVisible(warning: Warning): Boolean =
            fullAt >= warning.listedMillis || warning.listedMillis - warning.sentMillis <= 9 * MINUTE || rig.clock >= warning.listedMillis + HOUR

        /** A Cancel is the only sign that [warning] is over, and it may be what is missing now that the listing is lost. */
        private fun mayComeBack(warning: Warning, place: LocationItem): Boolean =
            isListingLost && country.endsOf(warning, place).let { ends -> ends.isNotEmpty() && ends.none { it.isMark } }

        private fun mayStay(warning: Warning, place: LocationItem): Boolean {
            if (warning in untracked || warning in lost) return true
            return country.endsOf(warning, place).none { end ->
                val isHidden = (end.sign.isGreen && pageSize < 100) || end.sign.expiresMillis <= rig.clock || (!end.isMark && end.sign.isMarkedAt(place))
                val isAskedAgainLater = end.isMark && (isRecheckDue || recheckLostAt >= end.sinceMillis)
                fullAt >= end.sinceMillis || (isVisible(end.sign) && !isHidden && !isAskedAgainLater)
            }
        }
    }

    private companion object {
        // The first six each find a defect that this test was written for: 31001 and 31094 the references of cached copies, 31036,
        // 31037 and 31056 the end that nobody knew after the listing was lost, 31019 the replaced warning that came back
        // and the follower that was listed late.
        val SEEDS = listOf(31001, 31094, 31036, 31037, 31056, 31019, 1, 2)
        const val SYNCS = 24
        const val SHOWN = 6
        val PLACES = listOf(BERLIN, MUNICH)

        // GlobalAlertCache drops expired alerts by the real clock, so everything happens in 2099.
        val START = Instant.parse("2099-01-01T00:00:00Z").toEpochMilli()
    }
}
