// Test rule: opens activities and destroys them after the test; one that is left open stays in the memory of the whole test run.
package com.weatherapp.libre

import android.app.Activity
import org.junit.rules.ExternalResource
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController

class OpenActivities : ExternalResource() {

    private val controllers = mutableListOf<ActivityController<out Activity>>()

    fun <A : Activity> open(activity: Class<A>): A =
        Robolectric.buildActivity(activity).setup().also { controllers.add(it) }.get()

    override fun after() {
        for (controller in controllers) if (!controller.get().isDestroyed) controller.pause().stop().destroy()
        controllers.clear()
    }
}
