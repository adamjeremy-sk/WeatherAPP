// Keeps a colour of the palette readable on its background.
package com.weatherapp.libre

import androidx.core.graphics.ColorUtils

/** What the web's accessibility guidelines (WCAG 2.2) ask for text, and for the parts of a control. */
const val TEXT_CONTRAST = 4.5
const val CONTROL_CONTRAST = 3.0

/** [colour], mixed with as little of [strongest] as it takes to have [contrast] on [background]; both are opaque. */
fun readableOn(background: Int, colour: Int, strongest: Int, contrast: Double = TEXT_CONTRAST): Int = (0..STEPS).asSequence()
    .map { ColorUtils.blendARGB(colour, strongest, it / STEPS.toFloat()) }
    .firstOrNull { ColorUtils.calculateContrast(it, background) >= contrast } ?: strongest

private const val STEPS = 20
