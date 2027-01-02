package io.github.bitcoinismoral.octopusrescue

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class Diver(var x: Float, var y: Float) {
    var vx = 0f
    var vy = 0f
    var facing = 1f
    var oxygen = 1f
    var kick = 0f
    var tilt = 0f
    var surfacing = false
    var acting = false
    var actPhase = 0f
    var bubbleTimer = 0f

    fun reset(nx: Float, ny: Float) {
        x = nx; y = ny; vx = 0f; vy = 0f; facing = 1f; oxygen = 1f
        tilt = 0f; surfacing = false; acting = false; bubbleTimer = 0f
    }
}

/**
 * A lost or abandoned ("ghost") fishing net. It is drawn as a sagging mesh; as it is cut,
 * mesh strands disappear until the whole net is cleared.
 */
class GhostNet(var cx: Float, var cy: Float, val w: Float, val h: Float, var onSeabed: Boolean, rng: Random) {
    val cols = max(5, (w / 26f).toInt())
    val rows = max(4, (h / 26f).toInt())
    private val jx = FloatArray(cols * rows) { (rng.nextFloat() - 0.5f) * 11f }
    private val jy = FloatArray(cols * rows) { (rng.nextFloat() - 0.5f) * 11f }

    /** Each strand disappears once the net's remaining fraction drops below its threshold. */
    val hEdge = FloatArray((cols - 1) * rows) { rng.nextFloat() * 1.1f }
    val vEdge = FloatArray(cols * (rows - 1)) { rng.nextFloat() * 1.1f }
    val algae = BooleanArray(cols * rows) { rng.nextFloat() < 0.18f }

    val nx = FloatArray(cols * rows)
    val ny = FloatArray(cols * rows)

    val maxHp = 3f + w * h / 6500f
    var hp = maxHp
    val phase = rng.nextFloat() * TAU
    var driftVx = 0f
    var sinking = false
    var sinkTargetY = cy
    var shake = 0f
    var cleared = false
    val trapped = ArrayList<Octopus>()

    val alive: Boolean get() = hp > 0f
    val frac: Float get() = clamp(hp / maxHp, 0f, 1f)

    fun computeNodes(t: Float) {
        val sh = sin(t * 55f) * shake * 3f
        for (j in 0 until rows) {
            val anchor = if (onSeabed && !sinking) 1f - j.toFloat() / (rows - 1) else 1f
            for (i in 0 until cols) {
                val k = j * cols + i
                nx[k] = cx - w / 2f + i * w / (cols - 1) + jx[k] +
                    sin(t * 1.1f + phase + j * 0.55f + i * 0.2f) * 9f * anchor + sh
                ny[k] = cy - h / 2f + j * h / (rows - 1) + jy[k] +
                    sin(t * 0.9f + phase + i * 0.4f) * 5f * anchor
            }
        }
    }

    /** Distance from a point to the net's bounding box (0 if inside). */
    fun distanceTo(px: Float, py: Float): Float {
        val dx = max(abs(px - cx) - w / 2f, 0f)
        val dy = max(abs(py - cy) - h / 2f, 0f)
        return sqrt(dx * dx + dy * dy)
    }
}

enum class OctoState { TRAPPED, FREE, CAUGHT, LOST }

enum class OctoTask { NONE, WORK, SCOUT, HIDE, COLLECT, FIGHT, HUNT }

/** Shop upgrades some freed octopuses carry. */
enum class Gear { NONE, SATCHEL, ARMOR, SCISSORS }

class Octopus(var x: Float, var y: Float, rng: Random) {
    var state = OctoState.TRAPPED
    var task = OctoTask.NONE
    var vx = 0f
    var vy = 0f
    var facing = if (rng.nextBoolean()) 1f else -1f
    val size = 34f + rng.nextFloat() * 12f
    val color = PALETTE[rng.nextInt(PALETTE.size)]
    var camo = 0f
    var camoColor = SAND
    val armPhase = rng.nextFloat() * TAU
    var tx = x
    var ty = y
    var net: GhostNet? = null
    var trawl: Trawl? = null
    var offX = 0f
    var offY = 0f
    var think = 0f
    var jetCooldown = 0f
    var jetting = 0f
    var working = false
    var settled = false
    var discovered = false
    var inkCooldown = 0f
    var lastTrawlChecked = -1
    var trawlExposure = 0f

    /** Seconds left hiding after being released from a trawl (too stressed to help). */
    var shaken = 0f
    var gear = Gear.NONE
    var satchelBags = 0
    var targetBag: PlasticBag? = null
    var hullOffset = 0f
    var targetBoat: Boat? = null
    /** Armor plates on a scissor or satchel octopus (bought separately): it keeps working through boats and sharks. */
    var plated = false
    /** Propulsion jets on a warrior octopus: it swims twice as fast. */
    var jets = false
    val armored: Boolean get() = gear == Gear.ARMOR || plated
    var targetShark: Shark? = null
    var bodyAngle = 0f

    companion object {
        val PALETTE = intArrayOf(
            0xFFD9573B.toInt(), 0xFFC2453F.toInt(), 0xFFB5583A.toInt(), 0xFFCF6A4C.toInt(), 0xFF9E3D52.toInt()
        )
        const val SAND = 0xFFC8B386.toInt()
    }
}

enum class BoatState { ARRIVING, WAITING, TRAWLING, LEAVING, FLEEING }

enum class TrawlState { LOWERING, SWEEPING, RAISING }

class Trawl(var x: Float, var y: Float, val id: Int) {
    var state = TrawlState.LOWERING
    var timer = 0f
    val caught = ArrayList<Octopus>()
}

class Boat(var x: Float, val dir: Float, var targetX: Float, val holesNeeded: Int) {
    /** The octopus the crew's fish finder has locked onto, if any. */
    var quarry: Octopus? = null
    var state = BoatState.ARRIVING
    var timer = 0f
    val holes = ArrayList<Float>()
    var holeProgress = 0f
    var tilt = 0f
    var sinkOffset = 0f
    var bob = 0f
    var trawl: Trawl? = null
    var gone = false

    /** True while the boat is fishing (or on its way to) and can be attacked. */
    val active: Boolean get() = state == BoatState.ARRIVING || state == BoatState.WAITING || state == BoatState.TRAWLING

    fun sternX(): Float = x - dir * 160f

    companion object {
        const val HULL_HALF = 175f
    }
}

enum class PType { BUBBLE, INK, FIBER, SPARK }

class Particle(
    var x: Float, var y: Float, var vx: Float, var vy: Float,
    var life: Float, val maxLife: Float, var size: Float, val color: Int, val type: PType
)

/** Divers attach lift bags to hauled-out nets so they float to the surface for collection. */
class LiftBag(var x: Float, var y: Float, val size: Float) {
    var floatTime = 0f
}

/** A floating plastic bag. Collect them to spend in the shop. */
class PlasticBag(var x: Float, var y: Float, rng: Random) {
    var vx = (rng.nextFloat() - 0.5f) * 18f
    val phase = rng.nextFloat() * TAU
    val size = 26f + rng.nextFloat() * 8f
    val tint = if (rng.nextFloat() < 0.25f) 0xFFBFD9FF.toInt() else 0xFFF2F2F2.toInt()
    var collected = false
    var pickTime = 0f

    /** The octopus carrying this bag away, or null for the diver. */
    var collector: Octopus? = null
}

enum class SharkState { STALK, CHARGE, RETREAT, FLEE }

/**
 * A shark wearing a laser on its head. It circles the diver, slowly closing in, and only strikes
 * when something gets close. Two harpoon jabs send it away for good.
 */
class Shark(var x: Float, var y: Float, rng: Random) {
    var vx = 0f
    var vy = 0f
    var facing = 1f
    var state = SharkState.STALK
    var stalkDist = 520f
    var orbit = rng.nextFloat() * TAU
    val orbitDir = if (rng.nextBoolean()) 1f else -1f
    var charge = 0f
    var cooldown = 3f
    var timer = 0f
    var tail = rng.nextFloat() * TAU
    var victim: Any? = null
    var beamTime = 0f
    var beamX = 0f
    var beamY = 0f
    var hitProgress = 0f
    var hits = 0
    val hitsNeeded = 2
    var flinch = 0f
    var gone = false
    val size = 1f + rng.nextFloat() * 0.2f

    fun headX(): Float = x + facing * 95f * size
}
