package io.github.bitcoinismoral.octopusrescue

import kotlin.math.sqrt

/** World height in world units. The camera always shows the full height. */
const val WORLD_H = 1000f

/** Y coordinate of the sea surface in world units (sky is above it). */
const val SURFACE_Y = 150f

const val PI_F = 3.1415927f
const val TAU = 6.2831855f

fun clamp(v: Float, lo: Float, hi: Float): Float = if (v < lo) lo else if (v > hi) hi else v

fun clampI(v: Int, lo: Int, hi: Int): Int = if (v < lo) lo else if (v > hi) hi else v

fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun approach(v: Float, target: Float, delta: Float): Float =
    if (v < target) minOf(v + delta, target) else maxOf(v - delta, target)

fun dist(x1: Float, y1: Float, x2: Float, y2: Float): Float {
    val dx = x2 - x1
    val dy = y2 - y1
    return sqrt(dx * dx + dy * dy)
}

fun deg(rad: Float): Float = rad * 57.29578f

fun argb(a: Int, r: Int, g: Int, b: Int): Int =
    (clampI(a, 0, 255) shl 24) or (clampI(r, 0, 255) shl 16) or (clampI(g, 0, 255) shl 8) or clampI(b, 0, 255)

fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (clampI(alpha, 0, 255) shl 24)

fun lerpColor(c1: Int, c2: Int, t: Float): Int {
    val tt = clamp(t, 0f, 1f)
    fun ch(c: Int, shift: Int) = ((c ushr shift) and 0xFF).toFloat()
    return argb(
        lerp(ch(c1, 24), ch(c2, 24), tt).toInt(),
        lerp(ch(c1, 16), ch(c2, 16), tt).toInt(),
        lerp(ch(c1, 8), ch(c2, 8), tt).toInt(),
        lerp(ch(c1, 0), ch(c2, 0), tt).toInt()
    )
}

fun darker(color: Int, f: Float): Int = lerpColor(color, color and 0xFF000000.toInt(), f)

/** Cheap deterministic hash in [0, 1) used for scenery details. */
fun hash01(k: Int): Float {
    var x = k * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65536f
}
