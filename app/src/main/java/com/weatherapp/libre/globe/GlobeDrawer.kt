// Draws the pictures of the globe one after the other on a thread of their own, so that the main thread only shows the newest finished one.
package com.weatherapp.libre.globe

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** What a picture shows. Two that are the same give the same picture. */
internal class GlobeScene {
    var painter: GlobePainter? = null
    val view = GlobeOrientation()
    var place: EarthPoint? = null
    var name = ""
    var letterSize = 0f
    var epochMillis = 0L

    /** On the way to another place: fewer pixels for the ground, as it does not stand still for the eye. */
    var isMoving = false

    fun copyFrom(other: GlobeScene) {
        painter = other.painter
        view.copyFrom(other.view)
        place = other.place
        name = other.name
        letterSize = other.letterSize
        epochMillis = other.epochMillis
        isMoving = other.isMoving
    }

    fun isSameAs(other: GlobeScene): Boolean =
        painter === other.painter && epochMillis == other.epochMillis && isMoving == other.isMoving && view.isSameAs(other.view) &&
            place == other.place && name == other.name && letterSize == other.letterSize
}

/** A square picture of the globe with all that belongs to it. */
internal class GlobePicture(val side: Int) {
    val bitmap: Bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    var place: EarthPoint? = null
}

/**
 * For the main thread; only [run] is on the other one. There are two pictures: one is [shown], in the other the next one is made.
 * A picture that the view has drawn belongs to the screen until the view has drawn the one after it, so nobody sees a half made
 * one, and none is made that would not be seen. [onNew] is told of each. While it works it allocates nothing.
 * It begins with the picture of another globe, or with none; that one is only shown and never drawn on.
 */
internal class GlobeDrawer(var shown: GlobePicture?, private val onNew: () -> Unit) : Runnable {

    /** Not held back while a layout is due: that would cost each picture a frame when the texts change with the globe. */
    private val main = Handler.createAsync(Looper.getMainLooper())
    private val handOver = Runnable { finish() }
    private var ofAnother = shown

    var isClosed = false
        private set

    /** What the newest picture shows, or the one that is made now. */
    private val asked = GlobeScene()
    private var tracks: SkyTracks? = null

    /** The one that the view drew last. */
    private var onScreen: GlobePicture? = null

    /** Free to be drawn on; while [isBusy] it belongs to the other thread. */
    private var spare: GlobePicture? = null

    var isBusy = false
        private set

    /** Whether the view shows [scene], and not one before it. */
    fun hasDrawn(scene: GlobeScene): Boolean = !isBusy && shown === onScreen && asked.isSameAs(scene)

    /** Begins the picture of [scene] if it is a new one and there is room for it. If not, ask again after [drawn] or [onNew]. */
    fun ask(scene: GlobeScene, tracks: SkyTracks) {
        if (isClosed || isBusy || shown !== onScreen || asked.isSameAs(scene)) return
        asked.copyFrom(scene)
        this.tracks = tracks
        isBusy = true
        GlobeThread.execute(this)
    }

    override fun run() {
        val painter = asked.painter!!
        val picture = spare?.takeIf { it.side == painter.side } ?: GlobePicture(painter.side).also { spare = it }
        picture.place = asked.place
        painter.setPlace(asked.place!!, asked.name, asked.letterSize)
        picture.bitmap.eraseColor(0)
        painter.draw(picture.canvas, asked.view, tracks!!, asked.epochMillis, asked.isMoving)
        picture.bitmap.prepareToDraw() // on its way to the graphics chip before the frame that needs it
        main.post(handOver)
    }

    private fun finish() {
        isBusy = false
        if (isClosed) return
        shown = spare
        spare = null
        onNew()
    }

    /** The view has drawn [shown]. */
    fun drawn() {
        if (onScreen === shown) return
        spare = onScreen.takeIf { it !== ofAnother }
        if (onScreen === ofAnother) ofAnother = null
        onScreen = shown
    }

    /** Nothing more comes, also not the picture that is made now. */
    fun close() {
        isClosed = true
    }
}

/** The one thread for all that belongs to painters: a painter is never used twice at a time. It ends when it has had nothing to do for a while. */
internal object GlobeThread {
    private val executor = ThreadPoolExecutor(1, 1, 10, TimeUnit.SECONDS, LinkedBlockingQueue()) { Thread(it, "globe") }.apply { allowCoreThreadTimeOut(true) }
    val dispatcher = executor.asCoroutineDispatcher()

    /** How much it was given to do since the app started. */
    val taskCount: Long get() = executor.taskCount

    fun execute(work: Runnable) = executor.execute(work)
}

/**
 * The last picture outlives its screen, some 4 MB: one that Android builds again shows it at once. The old screen may stay in the window
 * until the new one is drawn, so the new globe does not wait for the end of the old one. For the main thread.
 */
internal object LastGlobe {
    private var picture: GlobePicture? = null
    private var drawer: GlobeDrawer? = null

    /** The drawer of a globe that comes, with the last picture if it shows [place], or any if that is not known yet. The one before it ends. */
    fun follow(place: EarthPoint?, onNew: () -> Unit): GlobeDrawer {
        drawer?.let(::leave)
        val last = picture?.takeIf { place == null || it.place == place }
        picture = null
        return GlobeDrawer(last, onNew).also { drawer = it }
    }

    fun leave(drawer: GlobeDrawer) {
        drawer.close()
        if (drawer !== this.drawer) return
        picture = drawer.shown
        this.drawer = null
    }

    fun forget() {
        picture = null
        drawer = null
    }
}
