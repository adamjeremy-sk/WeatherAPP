// What a part of the charts tells of its requests, so that a bar can show how many of them are done.
package com.weatherapp.libre.charts

/** The steps of one part. A backup, a second try and the next station are no steps. */
interface Steps {
    /** So many requests go out, or none. It returns when all parts that were asked together have said it: all steps are known before the first answer. */
    suspend fun plan(count: Int)

    /** One of them is answered, or has failed for good. */
    fun done()

    /** For a part that is made of several: one more that plans for itself. */
    fun another(): Steps
}

object NoSteps : Steps {
    override suspend fun plan(count: Int) = Unit
    override fun done() = Unit
    override fun another() = this
}
