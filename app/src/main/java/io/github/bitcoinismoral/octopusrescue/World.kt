package io.github.bitcoinismoral.octopusrescue

import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class Rock(val x: Float, val y: Float, val r: Float, val shape: FloatArray, val color: Int)

class Kelp(val x: Float, val height: Float, val phase: Float, val segments: Int)

class Coral(val x: Float, val y: Float, val size: Float, val color: Int, val kind: Int, val branches: FloatArray)

/** Static scenery for one reef: seabed shape, rocks, kelp and coral. */
class World(val width: Float, seed: Int) {
    private val rng = Random(seed)
    private val p1 = rng.nextFloat() * TAU
    private val p2 = rng.nextFloat() * TAU
    private val p3 = rng.nextFloat() * TAU
    val farPhase = rng.nextFloat() * TAU

    val rocks = ArrayList<Rock>()
    val kelps = ArrayList<Kelp>()
    val corals = ArrayList<Coral>()

    fun seabedY(x: Float): Float =
        900f + 32f * sin(x * 0.0042f + p1) + 16f * sin(x * 0.013f + p2) + 6f * sin(x * 0.041f + p3)

    init {
        var x = 140f
        while (x < width - 80f) {
            val r = 30f + rng.nextFloat() * 46f
            val shape = FloatArray(10) { 0.74f + rng.nextFloat() * 0.34f }
            val shade = 78 + rng.nextInt(40)
            rocks.add(Rock(x, seabedY(x) + r * 0.35f, r, shape, argb(255, shade, shade - 6, shade - 16)))
            x += 230f + rng.nextFloat() * 360f
        }
        x = 60f
        while (x < width) {
            kelps.add(Kelp(x, 150f + rng.nextFloat() * 260f, rng.nextFloat() * TAU, 9))
            x += 110f + rng.nextFloat() * 260f
        }
        x = 220f
        val coralColors = intArrayOf(
            0xFFE86A8A.toInt(), 0xFFF29E4C.toInt(), 0xFFB45FD1.toInt(), 0xFFF2D16B.toInt(), 0xFF6FD0C5.toInt()
        )
        while (x < width - 100f) {
            val kind = rng.nextInt(2)
            val branches = FloatArray(6) { (rng.nextFloat() - 0.5f) * 1.6f }
            corals.add(
                Coral(x, seabedY(x) + 6f, 26f + rng.nextFloat() * 30f, coralColors[rng.nextInt(coralColors.size)], kind, branches)
            )
            x += 200f + rng.nextFloat() * 380f
        }
    }

    fun nearestRock(x: Float, maxDist: Float): Rock? {
        var best: Rock? = null
        var bestD = maxDist
        for (r in rocks) {
            val d = abs(r.x - x)
            if (d < bestD) {
                bestD = d
                best = r
            }
        }
        return best
    }
}
