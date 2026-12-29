// Counts the requests that the views of the charts wait for: how many there are and how many are done.
package com.weatherapp.libre.charts.screen

import com.weatherapp.libre.charts.Steps
import kotlinx.coroutines.CompletableDeferred

/** [done] of [total] requests are answered or have failed for good. */
data class StepCount(val done: Int, val total: Int)

/** Told from any thread. [onChange]: a count may be another one. */
class LoadingSteps(private val onChange: () -> Unit) {

    private class Step(val owner: Any, var isDone: Boolean = false)

    private val steps = mutableListOf<Step>()

    /** What [owners] wait for, null when nothing of theirs is on its way. */
    fun of(owners: Set<Any>): StepCount? = synchronized(steps) {
        val own = steps.filter { it.owner in owners }
        if (own.all { it.isDone }) null else StepCount(own.count { it.isDone }, own.size)
    }

    private fun add(new: List<Step>) {
        synchronized(steps) { steps += new }
        onChange()
    }

    private fun done(owner: Any) {
        synchronized(steps) { steps.firstOrNull { it.owner == owner && !it.isDone }?.isDone = true }
        onChange()
    }

    /** What was on its way for [owner] is no longer. */
    private fun end(owner: Any) {
        val hadOpen = synchronized(steps) { steps.removeAll { it.owner == owner && !it.isDone } }
        if (hadOpen) onChange()
    }

    /** What is over for [owners] is forgotten when nothing of theirs is on its way: with the next request a new count begins. */
    fun beginFor(owners: Set<Any>) = synchronized(steps) {
        if (steps.none { it.owner in owners && !it.isDone }) steps.removeAll { it.owner in owners }
    }

    /** Parts that are asked together: none makes a request before all have said how many they make, and the count has them all at once. */
    inner class Round(owners: List<Any>) {
        private var toPlan = 0
        private val new = mutableListOf<Step>()
        private val all = CompletableDeferred<Unit>()
        private val parts = owners.associateWith { StepsOf(it) }

        fun of(owner: Any): StepsOf = parts.getValue(owner)

        suspend fun awaitPlanned() = all.await()

        private fun expect() = synchronized(new) { toPlan++ }

        private fun planned(owner: Any, count: Int) {
            val isLast = synchronized(new) {
                repeat(count) { new += Step(owner) }
                --toPlan == 0
            }
            if (!isLast) return
            add(new)
            all.complete(Unit)
        }

        inner class StepsOf(private val owner: Any) : Steps {
            private var hasPlanned = false
            private val others = mutableListOf<StepsOf>()

            init {
                expect()
            }

            override suspend fun plan(count: Int) {
                if (!hasPlanned) planned(owner, count)
                hasPlanned = true
                all.await()
            }

            override fun done() = done(owner)

            override fun another() = StepsOf(owner).also { others += it }

            /** The part is over, however it ended. */
            fun end() {
                if (!hasPlanned) planned(owner, 0)
                hasPlanned = true
                others.forEach { it.end() }
                end(owner)
            }
        }
    }
}
