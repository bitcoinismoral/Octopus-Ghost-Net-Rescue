package io.github.bitcoinismoral.octopusrescue

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Screen { TITLE, HOWTO, ABOUT, SHOP, CLEANUP, SUPPORT, PLAYING, PAUSED, LEVEL_DONE, GAME_OVER }

/**
 * All game rules and simulation. Has no Android drawing code: [Renderer] draws it and
 * [GameView] feeds it input.
 */
class Game(val prefs: Prefs) {
    companion object {
        const val DIVER_ACCEL = 900f
        const val DIVER_MAX = 290f
        const val DIVER_CUT = 1f
        const val HELPER_CUT = 0.3f
        const val REACH = 70f
        const val HOLE_TIME = 0.55f
        const val TRAWL_HALF_W = 135f
        const val TRAWL_HALF_H = 80f
        const val TOAST_TIME = 3.8f
        const val FACT_TIME = 11f
        const val MAX_PARTICLES = 700
        const val BAG_REACH = 58f
        const val MAX_BAGS = 26
        const val MILESTONE = 1000
        const val EARLY_REPEL_BONUS = 10
        const val ARMOR_POKE = 0.6f
        const val SPEAR_STAB = 0.55f
        const val RAID_FIRST_LEVEL = 3
        const val WARRIORS_FOR_EXTRA_RAIDS = 3
        const val SHARK_REACH = 95f
        const val STAB_TIME = 0.6f
        const val SHARK_FIRST_LEVEL = 7
        const val SQUID_TIME = 4.5f
        const val SHAKEN_TIME = 15f
        const val BOAT_MSG = "boat"

        /** Seconds a reef should take; every 5 s under it is worth 1 bonus bag. */
        fun parTimeFor(nets: Int): Float = 75f + 30f * nets
    }

    var screen = Screen.TITLE
    var level = 1
        private set
    var world = World(3200f, 7)
        private set
    val diver = Diver(200f, SURFACE_Y + 80f)
    val nets = ArrayList<GhostNet>()
    val octopuses = ArrayList<Octopus>()
    val particles = ArrayList<Particle>()
    val liftBags = ArrayList<LiftBag>()
    val bags = ArrayList<PlasticBag>()
    private var nextBagIn = 6f
    val sharks = ArrayList<Shark>()
    private var sharksToCome = 0
    private var nextSharkIn = 0f
    var sharksDrivenOff = 0
        private set

    /** Seconds since the giant squid arrived, or -1 when it hasn't. */
    var squidTime = -1f
        private set
    var squidX = 0f
        private set
    private var squidWarned = 0
    private var gearCount = 0

    /** Screen flash after a laser hit on the diver. */
    var zapFlash = 0f
        private set
    val boats = ArrayList<Boat>()

    /** The first boat still on the reef, if any (handy for drawing and tests). */
    val boat: Boat? get() = boats.firstOrNull { it.active } ?: boats.firstOrNull()

    private var nextRaidAt = 0f
    private var raidNo = 0

    /** Seconds left to show the big PANDEMONIUM banner. */
    var raidBanner = 0f
        private set
    var raidText = ""
        private set
    var time = 0f
        private set

    private var rng = Random(1)
    private var nextBoatIn = 60f
    private var boatInterval = 60f
    private var holesNeeded = 3
    private var oxygenSeconds = 95f
    private var trawlIds = 0
    private var completeTimer = -1f

    // Input, written by GameView.
    var joyX = 0f
    var joyY = 0f
    var actionHeld = false

    /** What the action button would act on right now: a [GhostNet], a [Boat], or null. */
    var actionTarget: Any? = null
        private set

    var freedThisLevel = 0
        private set
    var lostThisLevel = 0
        private set
    var netsThisLevel = 0
        private set
    var boatsRepelled = 0
        private set
    var bagsThisLevel = 0
        private set
    var bonusBagsThisLevel = 0
        private set
    var timeBonusThisLevel = 0
        private set

    /** Seconds spent on this reef so far (not counting pauses or menus). */
    var levelTime = 0f
        private set
    private var parTime = 0f
    private var bagRespawnsLeft = 0

    /** Bags the fast-clear bonus is worth if the reef were cleared right now. */
    val timeBonusNow: Int get() = kotlin.math.ceil(max(0f, parTime - levelTime) / 5f).toInt()

    /** Time allowed for this reef before the giant squid comes. */
    val maxTime: Float get() = parTime * 2f
    val timeLeft: Float get() = max(0f, maxTime - levelTime)

    /** Brief HUD pulse when a bag is picked up. */
    var bagPulse = 0f
        private set

    var toastText = ""
        private set
    var toastTime = 0f
        private set
    private val toastQueue = ArrayList<Pair<String, String?>>()
    private var toastKey: String? = null
    var fact: Fact? = null
        private set
    var factTime = 0f
        private set
    var levelEndFact: Fact? = null
        private set

    private val shownHints = HashSet<String>()
    private val facts = FactDeck((System.nanoTime() and 0xFFFF).toInt())

    val trappedRemaining: Int get() = octopuses.count { it.state == OctoState.TRAPPED }
    val netsRemaining: Int get() = nets.count { it.alive }
    val helperCount: Int get() = octopuses.count { it.state == OctoState.FREE }
    val holesNeededNow: Int get() = holesNeeded

    // ------------------------------------------------------------------ flow

    fun continueGame() = startLevel(max(1, prefs.level))

    fun newGame() {
        prefs.level = 1
        prefs.save()
        startLevel(1)
    }

    fun nextLevel() = startLevel(level + 1)

    fun pause() {
        if (screen == Screen.PLAYING) {
            screen = Screen.PAUSED
            clearInput()
            prefs.save()
        }
    }

    fun resume() {
        if (screen == Screen.PAUSED) screen = Screen.PLAYING
    }

    fun toTitle() {
        clearInput()
        prefs.save()
        screen = Screen.TITLE
    }

    fun clearInput() {
        joyX = 0f
        joyY = 0f
        actionHeld = false
    }

    fun startLevel(n: Int) {
        level = n
        rng = Random(n * 7919 + 17)
        val width = min(5400f, 2600f + 320f * n)
        world = World(width, n * 31 + 5)
        nets.clear()
        octopuses.clear()
        particles.clear()
        liftBags.clear()
        bags.clear()
        sharks.clear()
        boats.clear()
        raidNo = 0
        raidBanner = 0f
        nextRaidAt = if (n >= RAID_FIRST_LEVEL) max(55f, 80f - 4f * n) else Float.MAX_VALUE
        squidTime = -1f
        squidWarned = 0
        gearCount = 0
        zapFlash = 0f
        sharksDrivenOff = 0
        sharksToCome = if (n >= SHARK_FIRST_LEVEL) min(5, 1 + (n - SHARK_FIRST_LEVEL) / 2) else 0
        nextSharkIn = 20f
        diver.reset(160f, SURFACE_Y + 70f)
        freedThisLevel = 0
        lostThisLevel = 0
        netsThisLevel = 0
        boatsRepelled = 0
        bagsThisLevel = 0
        bonusBagsThisLevel = 0
        timeBonusThisLevel = 0
        levelTime = 0f
        bagRespawnsLeft = 6 + n
        holesNeeded = min(7, 3 + n / 2)
        boatInterval = max(18f, 40f - 3f * n)
        nextBoatIn = if (n == 1) 26f else 16f
        nextBagIn = 6f
        oxygenSeconds = 95f
        completeTimer = -1f
        toastTime = 0f
        toastQueue.clear()
        factTime = 0f
        fact = null
        clearInput()

        val netCount = min(10, 2 + n)
        val trappedCount = min(netCount * 2, min(14, 2 + n))
        val start = 520f
        val end = width - 180f
        val slot = (end - start) / netCount
        for (i in 0 until netCount) {
            val w = 170f + rng.nextFloat() * 130f
            val h = 115f + rng.nextFloat() * 85f
            val cx = start + slot * (i + 0.5f) + (rng.nextFloat() - 0.5f) * slot * 0.4f
            val seabed = rng.nextFloat() < 0.6f
            val cy = if (seabed) {
                world.seabedY(cx) - h / 2f + 14f
            } else {
                val minCy = SURFACE_Y + 130f + h / 2f
                val maxCy = world.seabedY(cx) - h / 2f - 110f
                minCy + rng.nextFloat() * max(0f, maxCy - minCy)
            }
            val net = GhostNet(cx, cy, w, h, seabed, rng)
            if (!seabed) net.driftVx = (if (rng.nextBoolean()) 1f else -1f) * (5f + rng.nextFloat() * 9f)
            nets.add(net)
        }
        val slots = ArrayList<GhostNet>()
        for (net in nets) {
            slots.add(net)
            slots.add(net)
        }
        slots.shuffle(rng)
        for (k in 0 until trappedCount) {
            val net = slots[k]
            val o = Octopus(net.cx, net.cy, rng)
            val side = if (net.trapped.isEmpty()) -1f else 1f
            o.offX = side * net.w * (0.08f + rng.nextFloat() * 0.18f)
            o.offY = (rng.nextFloat() - 0.5f) * net.h * 0.35f
            o.x = net.cx + o.offX
            o.y = net.cy + o.offY
            o.net = net
            net.trapped.add(o)
            octopuses.add(o)
        }
        parTime = parTimeFor(netCount)
        val bagCount = min(40, 10 + 3 * n)
        for (i in 0 until bagCount) spawnBag(250f + rng.nextFloat() * (width - 350f))
        screen = Screen.PLAYING
        toast(
            if (n == 1) "Reef 1: cut away the ghost nets and free the trapped octopuses!"
            else "Reef $n: $netCount ghost nets and $trappedCount trapped octopuses."
        )
    }

    // ------------------------------------------------------------------ update

    fun update(dt: Float) {
        time += dt
        updateMessages(dt)
        if (screen != Screen.PLAYING && screen != Screen.PAUSED) {
            updateParticles(dt)
            return
        }
        if (screen != Screen.PLAYING) return
        if (zapFlash > 0f) zapFlash -= dt
        if (raidBanner > 0f) raidBanner -= dt
        if (squidTime >= 0f) {
            updateSquid(dt)
            updateParticles(dt)
            return
        }
        levelTime += dt
        updateDiver(dt)
        updateNets(dt)
        updateBags(dt)
        updateBoats(dt)
        updateSharks(dt)
        updateOctopuses(dt)
        updateParticles(dt)
        updateDiscovery()
        checkComplete(dt)
        checkTimeLimit()
    }

    private fun updateMessages(dt: Float) {
        if (toastTime > 0f) toastTime -= dt
        if (toastTime <= 0f && toastQueue.isNotEmpty()) {
            val next = toastQueue.removeAt(0)
            toastText = next.first
            toastKey = next.second
            toastTime = TOAST_TIME
        }
        if (factTime > 0f) factTime -= dt
        if (bagPulse > 0f) bagPulse -= dt
    }

    /**
     * Shows a message. Messages with the same [key] describe the same changing thing (like a boat's
     * hull damage): a newer one replaces an older one straight away instead of waiting in line.
     */
    fun toast(msg: String, key: String? = null) {
        if (key != null) {
            toastQueue.removeAll { it.second == key }
            if (toastTime > 0f && toastKey == key) {
                toastText = msg
                toastTime = TOAST_TIME
                return
            }
        }
        if (toastTime > 0f && toastText == msg) return
        if (toastQueue.any { it.first == msg }) return
        if (toastTime <= 0f) {
            toastText = msg
            toastKey = key
            toastTime = TOAST_TIME
        } else {
            if (toastQueue.size >= 3) toastQueue.removeAt(0)
            toastQueue.add(Pair(msg, key))
            // Shorten the current message so the queue keeps moving.
            if (toastTime > 1.6f) toastTime = 1.6f
        }
    }

    private fun hint(key: String, msg: String) {
        if (shownHints.add(key)) toast(msg)
    }

    private fun showFact() {
        fact = facts.next()
        factTime = FACT_TIME
    }

    // ------------------------------------------------------------------ diver

    private fun updateDiver(dt: Float) {
        val d = diver
        if (d.oxygen <= 0f && !d.surfacing) {
            d.surfacing = true
            toast("Out of air! Swimming up to breathe...")
        }
        var ax = joyX * DIVER_ACCEL
        var ay = joyY * DIVER_ACCEL
        if (d.surfacing) {
            ax = 0f
            ay = -DIVER_ACCEL * 0.9f
        }
        d.vx += ax * dt
        d.vy += ay * dt
        val damp = exp(-2.4f * dt)
        d.vx *= damp
        d.vy *= damp
        val sp = sqrt(d.vx * d.vx + d.vy * d.vy)
        if (sp > DIVER_MAX) {
            d.vx *= DIVER_MAX / sp
            d.vy *= DIVER_MAX / sp
        }
        d.x += d.vx * dt
        d.y += d.vy * dt
        if (d.x < 40f) { d.x = 40f; d.vx = 0f }
        if (d.x > world.width - 40f) { d.x = world.width - 40f; d.vx = 0f }
        val top = SURFACE_Y + 16f
        if (d.y < top) { d.y = top; if (d.vy < 0f) d.vy = 0f }
        val bottom = world.seabedY(d.x) - 24f
        if (d.y > bottom) { d.y = bottom; if (d.vy > 0f) d.vy = 0f }
        if (abs(d.vx) > 15f) d.facing = if (d.vx > 0f) 1f else -1f
        d.kick += dt * (2.5f + sp / 45f)
        val targetTilt = clamp(atan2(d.vy, abs(d.vx) + 40f), -0.7f, 0.7f)
        d.tilt = lerp(d.tilt, targetTilt, min(1f, dt * 6f))

        val atSurface = d.y < SURFACE_Y + 45f
        if (atSurface) {
            d.oxygen = min(1f, d.oxygen + 0.4f * dt)
        } else {
            d.oxygen = max(0f, d.oxygen - dt / oxygenSeconds)
            if (d.oxygen < 0.25f) hint("air", "Low on air! Swim up to the surface to breathe.")
        }
        if (d.surfacing && d.oxygen >= 0.75f) d.surfacing = false

        if (!atSurface) {
            d.bubbleTimer -= dt
            if (d.bubbleTimer <= 0f) {
                d.bubbleTimer = 1.3f + rng.nextFloat()
                val n = 3 + rng.nextInt(3)
                for (i in 0 until n) {
                    spawnBubble(d.x + d.facing * 44f, d.y + 4f - i * 6f, 3f + rng.nextFloat() * 4f)
                }
            }
        }

        val target = findActionTarget()
        actionTarget = target
        d.acting = actionHeld && !d.surfacing && target != null
        if (d.acting) {
            d.actPhase += dt * 14f
            when (target) {
                is GhostNet -> {
                    d.facing = if (target.cx >= d.x) 1f else -1f
                    val cutter = Shop.cutter(prefs.cutter)
                    cutNet(target, DIVER_CUT * cutter.mult * dt, d.x + d.facing * 75f, d.y + 10f)
                    toolSparks(d.x + d.facing * 80f, d.y + 10f, cutter.fx, dt)
                }
                is Boat -> pokeHull(target, dt)
                is Shark -> stabShark(target, dt)
            }
        }
    }

    private fun findActionTarget(): Any? {
        val d = diver
        for (s in sharks) {
            if (s.state != SharkState.FLEE && dist(d.x, d.y, s.x, s.y) < SHARK_REACH + 60f * s.size) return s
        }
        if (d.y < SURFACE_Y + 110f) {
            val b = boats.filter { it.active && abs(d.x - it.x) < Boat.HULL_HALF - 10f }.minByOrNull { abs(d.x - it.x) }
            if (b != null) return b
        }
        var best: GhostNet? = null
        var bestD = REACH
        for (n in nets) {
            if (!n.alive) continue
            val dd = n.distanceTo(d.x, d.y)
            if (dd < bestD) {
                bestD = dd
                best = n
            }
        }
        return best
    }

    // ------------------------------------------------------------------ nets

    private fun cutNet(net: GhostNet, amount: Float, fx: Float, fy: Float) {
        if (!net.alive) return
        net.hp -= amount
        net.shake = 1f
        if (rng.nextFloat() < 0.2f && particles.size < MAX_PARTICLES) {
            particles.add(
                Particle(
                    fx + (rng.nextFloat() - 0.5f) * 20f, fy + (rng.nextFloat() - 0.5f) * 20f,
                    (rng.nextFloat() - 0.5f) * 40f, -15f - rng.nextFloat() * 25f,
                    1.2f, 1.2f, 4f, 0xFF9CC7B5.toInt(), PType.FIBER
                )
            )
        }
        if (net.hp <= 0f && !net.cleared) {
            net.cleared = true
            onNetCleared(net)
        }
    }

    private fun onNetCleared(net: GhostNet) {
        netsThisLevel++
        prefs.totalNets++
        liftBags.add(LiftBag(net.cx, net.cy, min(net.w, net.h) * 0.3f))
        var freed = 0
        for (o in net.trapped) {
            if (o.state == OctoState.TRAPPED) {
                freeOctopus(o)
                freed++
            }
        }
        net.trapped.clear()
        for (o in octopuses) {
            if (o.net === net && o.state == OctoState.FREE) {
                o.net = null
                o.task = OctoTask.NONE
                o.working = false
                o.think = 0f
            }
        }
        if (freed > 0) {
            showFact()
            hint("helper", "Octopus freed! It will help you: octopuses are brilliant at picking things apart.")
        } else {
            hint("liftbag", "Net removed! A lift bag floats it to the surface so it can be recycled.")
        }
    }

    private fun freeOctopus(o: Octopus) {
        o.state = OctoState.FREE
        o.discovered = true
        o.net = null
        o.task = OctoTask.NONE
        o.think = 1.5f
        o.vx = (rng.nextFloat() - 0.5f) * 240f
        o.vy = -150f
        o.jetting = 0.6f
        freedThisLevel++
        prefs.totalFreed++
        for (i in 0 until 8) spawnBubble(o.x + (rng.nextFloat() - 0.5f) * 30f, o.y, 3f + rng.nextFloat() * 5f)
        // Upgrades: 1 in 5 freed octopuses get armor, 1 in 3 get a satchel (armor wins if both).
        gearCount++
        if (prefs.hasUpgrade("scissors") && gearCount % 7 == 5) {
            o.gear = Gear.SCISSORS
            o.plated = prefs.hasUpgrade("scissorarmor")
            hint("scissors", "This octopus has scissors in every arm! It cuts nets twice as fast as other octopuses.")
        } else if (prefs.hasUpgrade("armor") && gearCount % 5 == 3) {
            o.gear = Gear.ARMOR
            o.jets = prefs.hasUpgrade("jets")
            hint("armor", "A warrior octopus! Armored and armed with a spear, it attacks boats and hunts sharks.")
        } else if (prefs.hasUpgrade("satchel") && gearCount % 3 == 1) {
            o.gear = Gear.SATCHEL
            o.plated = prefs.hasUpgrade("satchelarmor")
            hint("satchel", "This octopus has a satchel! It will gather plastic bags for you.")
        }
    }

    private fun updateNets(dt: Float) {
        for (n in nets) {
            n.shake = max(0f, n.shake - dt * 3f)
            if (n.sinking) {
                n.cy += 60f * dt
                if (n.cy >= n.sinkTargetY) {
                    n.cy = n.sinkTargetY
                    n.sinking = false
                }
            } else if (!n.onSeabed) {
                n.cx += n.driftVx * dt
                if ((n.cx < n.w / 2f + 60f && n.driftVx < 0f) || (n.cx > world.width - n.w / 2f - 60f && n.driftVx > 0f)) {
                    n.driftVx = -n.driftVx
                }
            }
            for (o in n.trapped) {
                o.x = n.cx + o.offX + sin(time * 7f + o.armPhase) * 2f
                o.y = n.cy + o.offY
            }
        }
        nets.removeAll { it.cleared }
    }

    // ------------------------------------------------------------------ octopuses

    private fun boatAlert(): Boolean {
        return boats.any { it.active }
    }

    private fun updateOctopuses(dt: Float) {
        val alert = boatAlert()
        for (o in octopuses) {
            o.inkCooldown -= dt
            if (o.shaken > 0f) o.shaken -= dt
            o.jetCooldown -= dt
            o.jetting -= dt
            when (o.state) {
                OctoState.TRAPPED -> o.camo = 0f
                OctoState.FREE -> updateFreeOctopus(o, dt, alert)
                OctoState.CAUGHT -> {
                    val tr = o.trawl
                    if (tr != null) {
                        o.x = tr.x + o.offX + sin(time * 6f + o.armPhase) * 3f
                        o.y = tr.y + o.offY
                    }
                    o.camo = approach(o.camo, 0f, dt)
                }
                OctoState.LOST -> {}
            }
        }
        octopuses.removeAll { it.state == OctoState.LOST }
    }

    private fun updateFreeOctopus(o: Octopus, dt: Float, boatAlert: Boolean) {
        // Octopuses sense the boat's vibrations and hide; when it's gone they go back to work.
        // One that was just released from a trawl stays hidden until it calms down.
        // Warrior octopuses (armor + spear) don't hide: they attack boats first, then hunt sharks.
        if (o.gear == Gear.ARMOR && o.shaken <= 0f) {
            val tb = o.targetBoat
            val ts = o.targetShark
            if (tb == null || !tb.active) o.targetBoat = boats.filter { it.active }.minByOrNull { abs(it.x - o.x) }
            if (ts == null || ts.state == SharkState.FLEE || ts.gone) {
                o.targetShark = sharks.filter { it.state != SharkState.FLEE && dist(it.x, it.y, o.x, o.y) < 1100f }
                    .minByOrNull { dist(it.x, it.y, o.x, o.y) }
            }
            when {
                o.targetBoat != null -> if (o.task != OctoTask.FIGHT) {
                    o.task = OctoTask.FIGHT
                    o.settled = false
                    o.net = null
                    o.hullOffset = (rng.nextFloat() - 0.5f) * 220f
                    hint("armorfight", "Your warrior octopus is spearing the boat's hull!")
                }
                o.targetShark != null -> if (o.task != OctoTask.HUNT) {
                    o.task = OctoTask.HUNT
                    o.settled = false
                    o.net = null
                    hint("hunt", "Your warrior octopus is hunting a laser shark with its spear!")
                }
                o.task == OctoTask.FIGHT || o.task == OctoTask.HUNT -> {
                    o.task = OctoTask.NONE
                    o.think = 0.5f
                }
            }
        } else if (o.task == OctoTask.FIGHT || o.task == OctoTask.HUNT) {
            o.task = OctoTask.NONE
            o.think = 0.5f
        }
        val fighting = o.task == OctoTask.FIGHT || o.task == OctoTask.HUNT
        // Octopuses camouflage when a boat or a shark is near, just as they hide from real predators.
        // Armored octopuses have nothing to fear from trawls or lasers, so they keep working.
        val alert = !fighting && !o.armored && (boatAlert || o.shaken > 0f || sharkNear(o))
        if (alert) {
            if (o.task != OctoTask.HIDE) {
                o.task = OctoTask.HIDE
                o.settled = false
                o.working = false
                o.net = null
                pickHideSpot(o)
            }
        } else if (o.task == OctoTask.HIDE) {
            o.task = OctoTask.NONE
            o.settled = false
            o.think = 0.5f + rng.nextFloat() * 1.5f
        }

        o.think -= dt
        if (o.task != OctoTask.HIDE && !fighting) {
            val tb = o.targetBag
            if (o.task == OctoTask.COLLECT && (tb == null || tb.collected)) {
                o.task = OctoTask.NONE
                o.targetBag = null
            }
            val wn = o.net
            if (o.task == OctoTask.WORK && (wn == null || !wn.alive)) {
                o.task = OctoTask.NONE
                o.net = null
                o.working = false
            }
            if (o.task == OctoTask.NONE || o.think <= 0f) decide(o)
        }

        val d = dist(o.x, o.y, o.tx, o.ty)
        o.working = false
        when (o.task) {
            OctoTask.WORK -> {
                val n = o.net
                if (n != null) {
                    o.tx = n.cx + o.offX
                    o.ty = n.cy + o.offY
                    if (d < 34f) {
                        o.working = true
                        val rate = if (o.gear == Gear.SCISSORS) HELPER_CUT * 2f else HELPER_CUT
                        cutNet(n, rate * dt, o.x, o.y)
                    }
                }
            }
            OctoTask.HIDE -> if (d < 10f) o.settled = true
            OctoTask.COLLECT -> {
                val bag = o.targetBag
                if (bag != null && !bag.collected) {
                    o.tx = bag.x
                    o.ty = bag.y
                    if (d < 45f) collectBag(bag, o)
                }
            }
            OctoTask.FIGHT -> {
                val b = o.targetBoat
                if (b != null) {
                    o.tx = b.x + o.hullOffset
                    o.ty = SURFACE_Y + 52f
                    if (d < 45f) {
                        o.working = true
                        addHullDamage(b, ARMOR_POKE * dt, o.x)
                        if (rng.nextFloat() < dt * 8f) toolSparks(o.x, o.y - o.size * 0.5f, 0xFFBFD6E6.toInt(), 0.05f)
                    }
                }
            }
            OctoTask.HUNT -> {
                val s = o.targetShark
                if (s != null) {
                    o.tx = s.x + (if (o.x < s.x) -60f else 60f)
                    o.ty = s.y
                    if (d < 70f) {
                        o.working = true
                        toolSparks(s.x, s.y, 0xFFBFD6E6.toInt(), dt * 0.6f)
                        hitShark(s, SPEAR_STAB * dt, byDiver = false)
                    }
                }
            }
            OctoTask.SCOUT -> if (d < 30f && o.think > 0.6f) o.think = 0.6f
            OctoTask.NONE -> {}
        }

        val camoTarget = when {
            o.task == OctoTask.HIDE && o.settled -> 1f
            o.task == OctoTask.HIDE -> 0.55f // octopuses can camouflage on the move, too
            else -> 0f
        }
        o.camo = approach(o.camo, camoTarget, dt * (if (camoTarget > o.camo) 2.5f else 0.7f))

        if (o.settled || o.working) {
            val damp = exp(-6f * dt)
            o.vx *= damp
            o.vy *= damp
            if (o.settled) {
                o.x = lerp(o.x, o.tx, min(1f, dt * 4f))
                o.y = lerp(o.y, o.ty, min(1f, dt * 4f))
            }
        } else {
            moveOctopus(o, dt)
        }

        o.x += o.vx * dt
        o.y += o.vy * dt
        o.x = clamp(o.x, 20f, world.width - 20f)
        val minY = if (o.task == OctoTask.FIGHT) SURFACE_Y + 35f else SURFACE_Y + 50f
        o.y = clamp(o.y, minY, world.seabedY(o.x) - o.size * 0.4f)
        if (abs(o.vx) > 12f) o.facing = if (o.vx > 0f) 1f else -1f
    }

    private fun moveOctopus(o: Octopus, dt: Float) {
        // Warrior jets double an octopus's swimming speed.
        val boost = if (o.jets) 2f else 1f
        val dx = o.tx - o.x
        val dy = o.ty - o.y
        val d = max(0.001f, sqrt(dx * dx + dy * dy))
        if (d > 200f || (o.task == OctoTask.HIDE && d > 60f)) {
            // Jet propulsion: a strong squirt from the siphon, then a glide.
            if (o.jetCooldown <= 0f) {
                val sp = (if (o.task == OctoTask.HIDE) 330f else 260f) * boost
                o.vx = dx / d * sp
                o.vy = dy / d * sp
                o.jetCooldown = 0.9f + rng.nextFloat() * 0.4f
                o.jetting = 0.55f
                if (rng.nextFloat() < 0.5f) spawnBubble(o.x, o.y, 2.5f)
                if (o.jets) for (i in 0 until 5) spawnBubble(o.x - o.vx * 0.04f * i, o.y - o.vy * 0.04f * i, 2f + rng.nextFloat() * 3f)
            }
            val damp = exp(-1.8f * dt)
            o.vx *= damp
            o.vy *= damp
        } else {
            // Crawling / gentle swimming.
            val sp = 75f * boost * min(1f, d / 40f)
            val k = min(1f, dt * 3f)
            o.vx = lerp(o.vx, dx / d * sp, k)
            o.vy = lerp(o.vy, dy / d * sp, k)
        }
    }

    private fun pickHideSpot(o: Octopus) {
        val rock = world.nearestRock(o.x, 450f)
        if (rock != null) {
            o.tx = rock.x + (rng.nextFloat() - 0.5f) * rock.r * 0.6f
            o.ty = rock.y - rock.r * 0.72f - o.size * 0.15f
            o.camoColor = rock.color
        } else {
            o.tx = clamp(o.x + (rng.nextFloat() - 0.5f) * 160f, 40f, world.width - 40f)
            o.ty = world.seabedY(o.tx) - o.size * 0.45f
            o.camoColor = Octopus.SAND
        }
    }

    private fun decide(o: Octopus) {
        o.think = 3f + rng.nextFloat() * 3f
        if (o.gear == Gear.SATCHEL && rng.nextFloat() < 0.85f) {
            var nearest: PlasticBag? = null
            var nd = 1000f
            for (bag in bags) {
                if (bag.collected) continue
                if (octopuses.any { it !== o && it.targetBag === bag }) continue
                val dd = dist(o.x, o.y, bag.x, bag.y)
                if (dd < nd) {
                    nd = dd
                    nearest = bag
                }
            }
            if (nearest != null) {
                o.task = OctoTask.COLLECT
                o.targetBag = nearest
                o.net = null
                o.think = 10f
                return
            }
        }
        var best: GhostNet? = null
        var bestScore = 1100f
        for (n in nets) {
            if (!n.alive || n.sinking) continue
            var s = dist(o.x, o.y, n.cx, n.cy)
            if (n.trapped.isNotEmpty()) s *= 0.6f
            var crowd = 0
            for (other in octopuses) if (other !== o && other.net === n && other.state == OctoState.FREE) crowd++
            s += crowd * 140f
            if (s < bestScore) {
                bestScore = s
                best = n
            }
        }
        if (best != null && (o.gear == Gear.SCISSORS || rng.nextFloat() < 0.8f)) {
            if (o.net !== best) {
                o.offX = (rng.nextFloat() - 0.5f) * best.w * 0.7f
                o.offY = (rng.nextFloat() - 0.5f) * best.h * 0.6f
            }
            o.task = OctoTask.WORK
            o.net = best
            o.think = 6f + rng.nextFloat() * 4f
            return
        }
        // Explore. Octopuses are curious and investigate their surroundings.
        o.task = OctoTask.SCOUT
        o.net = null
        var hidden: Octopus? = null
        for (t in octopuses) if (t.state == OctoState.TRAPPED && !t.discovered) { hidden = t; break }
        o.tx = if (hidden != null && rng.nextFloat() < 0.6f) {
            hidden.x + (rng.nextFloat() - 0.5f) * 500f
        } else {
            diver.x + (rng.nextFloat() - 0.5f) * 900f
        }
        o.tx = clamp(o.tx, 60f, world.width - 60f)
        o.ty = lerp(SURFACE_Y + 150f, world.seabedY(o.tx) - 30f, 0.4f + rng.nextFloat() * 0.6f)
    }

    private fun updateDiscovery() {
        for (t in octopuses) {
            if (t.state != OctoState.TRAPPED || t.discovered) continue
            if (dist(t.x, t.y, diver.x, diver.y) < 600f) {
                t.discovered = true
                continue
            }
            for (h in octopuses) {
                if (h.state == OctoState.FREE && dist(t.x, t.y, h.x, h.y) < 380f) {
                    t.discovered = true
                    toast("Your octopus helper found a trapped octopus! It's marked on the map.")
                    break
                }
            }
        }
    }

    // ------------------------------------------------------------------ boats

    /** How many boats may be fishing at once outside of raids. */
    private val maxRegularBoats: Int get() = min(3, 1 + (level - 1) / 4)

    private fun updateBoats(dt: Float) {
        if (!levelObjectivesDone()) {
            if (boats.count { it.active } < maxRegularBoats) {
                nextBoatIn -= dt
                if (nextBoatIn <= 0f) {
                    spawnBoat(0f, holesNeeded, true)
                    nextBoatIn = boatInterval
                }
            }
            if (levelTime >= nextRaidAt) {
                when {
                    // Only so many raids per reef, unless you have the warriors to fight back.
                    raidNo >= raidsAllowed -> nextRaidAt = levelTime + 15f
                    // Let the last raid play out before the next one, so the reef never fills up for good.
                    boats.count { it.active } > 2 -> nextRaidAt = levelTime + 10f
                    else -> raid()
                }
            }
        }
        for (b in boats) updateBoat(b, dt)
        boats.removeAll { it.gone }
    }

    /** Free, calm warrior (armored, spear-carrying) octopuses on this reef. */
    private val warriorCount: Int get() = octopuses.count { it.state == OctoState.FREE && it.gear == Gear.ARMOR && it.shaken <= 0f }

    /**
     * Raids per reef: one on early reefs, two from Reef 8. From Reef 10, if you have at least
     * WARRIORS_FOR_EXTRA_RAIDS warrior octopuses to fight back, more raids can come (one extra per
     * two warriors beyond that, up to 5 in all).
     */
    private val raidsAllowed: Int get() {
        val base = if (level >= 8) 2 else 1
        val w = warriorCount
        if (level < 10 || w < WARRIORS_FOR_EXTRA_RAIDS) return base
        return min(5, base + 1 + (w - WARRIORS_FOR_EXTRA_RAIDS) / 2)
    }

    /**
     * Pandemonium: several boats (and, from reef 7, several sharks) arrive at once. Raids come more
     * often and get bigger the longer a reef goes on.
     */
    private fun raid() {
        raidNo++
        nextRaidAt = levelTime + max(50f, 80f - 5f * raidNo - 1.5f * level)
        val nBoats = min(4, 2 + (level - RAID_FIRST_LEVEL) / 3 + (raidNo - 1) / 2)
        for (i in 0 until nBoats) spawnBoat(i * 420f, max(2, holesNeeded - 1), false)
        var nSharks = 0
        if (level >= SHARK_FIRST_LEVEL) {
            nSharks = min(4, 1 + (level - SHARK_FIRST_LEVEL) / 3 + (raidNo - 1) / 2)
            for (i in 0 until nSharks) spawnShark(quiet = true)
        }
        val sharkWord = if (nSharks == 1) "shark" else "sharks"
        raidText = if (nSharks > 0) "PANDEMONIUM! $nBoats boats and $nSharks $sharkWord!" else "PANDEMONIUM! $nBoats boats incoming!"
        raidBanner = 3.5f
        toast(
            if (nSharks > 0) "A raid! $nBoats fishing boats and $nSharks laser $sharkWord are coming at once!"
            else "A raid! $nBoats fishing boats are coming at once! Poke holes fast.", "raid"
        )
    }

    private fun updateBoat(b: Boat, dt: Float) {
        b.bob += dt
        for (off in b.holes) {
            if (rng.nextFloat() < dt * 6f) spawnBubble(b.x + off * b.dir, SURFACE_Y + 26f, 2.5f + rng.nextFloat() * 3f)
        }
        when (b.state) {
            BoatState.ARRIVING -> {
                val q = b.quarry
                if (q != null && q.state == OctoState.FREE) {
                    // The fish finder follows the octopus to wherever it hides.
                    b.targetX = clamp(q.tx + b.dir * 160f, 300f, world.width - 300f)
                }
                b.x += b.dir * 160f * dt
                if ((b.x - b.targetX) * b.dir >= 0f) {
                    b.state = BoatState.WAITING
                    b.timer = 2f
                }
            }
            BoatState.WAITING -> {
                b.timer -= dt
                if (b.timer <= 0f) {
                    b.trawl = Trawl(b.sternX(), SURFACE_Y + 30f, ++trawlIds)
                    b.state = BoatState.TRAWLING
                    hint("trawl", "The crew is lowering a trawl net! Poke holes in the hull to drive the boat away.")
                }
            }
            BoatState.TRAWLING -> updateTrawl(b, dt)
            BoatState.LEAVING -> {
                b.x += b.dir * 150f * dt
                if (b.x < -500f || b.x > world.width + 500f) b.gone = true
            }
            BoatState.FLEEING -> {
                b.x += b.dir * 170f * dt
                b.tilt = approach(b.tilt, 0.07f, dt * 0.1f)
                b.sinkOffset = approach(b.sinkOffset, 14f, dt * 6f)
                val tr = b.trawl
                if (tr != null) {
                    tr.x = b.sternX()
                    tr.y -= 220f * dt
                    if (tr.y <= SURFACE_Y + 20f) b.trawl = null
                }
                if (b.x < -500f || b.x > world.width + 500f) b.gone = true
            }
        }
    }

    private fun spawnBoat(extraDistance: Float, holes: Int, announce: Boolean) {
        val dir = if (rng.nextBoolean()) 1f else -1f
        val startX = if (dir > 0f) -350f - extraDistance else world.width + 350f + extraDistance
        val free = octopuses.filter { it.state == OctoState.FREE }
        val quarry = if (free.isNotEmpty()) free[rng.nextInt(free.size)] else null
        val aim = quarry?.x ?: (diver.x + (rng.nextFloat() - 0.5f) * 1200f)
        // The trawl hangs behind the stern, so stop the boat ahead of the aim point.
        var target = clamp(aim + dir * 160f, 300f, world.width - 300f)
        // Don't park right on top of another boat.
        for (other in boats) if (other.active && abs(other.targetX - target) < 380f) {
            target = clamp(target + (if (target < world.width / 2f) 420f else -420f), 300f, world.width - 300f)
        }
        val nb = Boat(startX, dir, target, holes)
        nb.quarry = quarry
        boats.add(nb)
        if (announce) toast(
            if (free.isNotEmpty()) "A fishing boat is coming! Your octopus friends feel its engine vibrations and hide."
            else "A fishing boat is coming! Poke holes in its hull to drive it off."
        )
    }

    private fun updateTrawl(b: Boat, dt: Float) {
        val tr = b.trawl ?: return
        tr.x = b.sternX()
        when (tr.state) {
            TrawlState.LOWERING -> {
                tr.y += 110f * dt
                val bottom = world.seabedY(tr.x) - 85f
                if (tr.y >= bottom) {
                    tr.y = bottom
                    tr.state = TrawlState.SWEEPING
                    tr.timer = 9f
                }
                checkCatch(tr, dt)
            }
            TrawlState.SWEEPING -> {
                // The skipper steers the trawl toward the nearest octopus the fish finder can see.
                var chase: Octopus? = null
                var best = 650f
                for (o in octopuses) {
                    if (o.state != OctoState.FREE) continue
                    val dd = abs(o.x - tr.x)
                    if (dd < best) {
                        best = dd
                        chase = o
                    }
                }
                if (chase != null) {
                    b.x += clamp(chase.x - tr.x, -70f * dt, 70f * dt)
                } else {
                    b.x += b.dir * 38f * dt
                }
                tr.x = b.sternX()
                tr.y = world.seabedY(tr.x) - 85f
                tr.timer -= dt
                checkCatch(tr, dt)
                if (tr.timer <= 0f) tr.state = TrawlState.RAISING
            }
            TrawlState.RAISING -> {
                tr.y -= 100f * dt
                if (tr.y <= SURFACE_Y + 30f) haul(b, tr)
            }
        }
    }

    /**
     * Every ~0.8 s an octopus spends inside the moving trawl, it risks being caught.
     * Camouflage lowers the risk a lot, but a trawl dragged right over an octopus can still scoop it up.
     */
    private fun checkCatch(tr: Trawl, dt: Float) {
        for (o in octopuses) {
            if (o.state != OctoState.FREE || o.armored) continue
            val inside = abs(o.x - tr.x) < TRAWL_HALF_W && o.y > tr.y - TRAWL_HALF_H && o.y < tr.y + TRAWL_HALF_H
            if (!inside) {
                o.trawlExposure = 0f
                continue
            }
            if (o.lastTrawlChecked != tr.id) {
                o.lastTrawlChecked = tr.id
                o.trawlExposure = 0.8f // the first pass is checked right away
            }
            o.trawlExposure += dt
            if (o.trawlExposure < 0.8f) continue
            o.trawlExposure = 0f
            val p = when {
                o.camo > 0.85f -> 0.3f
                o.camo > 0.4f -> 0.6f
                else -> 0.9f
            }
            if (rng.nextFloat() < p) {
                if (o.inkCooldown <= 0f && rng.nextFloat() < 0.3f) {
                    inkEscape(o, tr)
                } else {
                    o.state = OctoState.CAUGHT
                    o.trawl = tr
                    o.offX = (rng.nextFloat() - 0.5f) * 140f
                    o.offY = rng.nextFloat() * 50f - 5f
                    o.task = OctoTask.NONE
                    o.net = null
                    o.settled = false
                    o.working = false
                    tr.caught.add(o)
                    toast("An octopus is caught in the trawl! Poke holes in the boat to make the crew let go!")
                }
            } else if (o.camo > 0.4f) {
                hint("camo", "Camouflaged! The trawl passed over a hidden octopus, for now.")
            }
        }
    }

    private fun inkEscape(o: Octopus, tr: Trawl) {
        spawnInk(o.x, o.y)
        val side = if (o.x >= tr.x) 1f else -1f
        o.vx = side * 340f
        o.vy = 50f
        o.jetting = 0.8f
        o.jetCooldown = 1f
        o.inkCooldown = 20f
        o.settled = false
        o.tx = clamp(o.x + side * 260f, 40f, world.width - 40f)
        o.ty = world.seabedY(o.tx) - o.size * 0.45f
        o.camoColor = Octopus.SAND
        hint("ink", "Ink cloud! An octopus squirted ink and jetted out of the trawl's path.")
    }

    private fun haul(b: Boat, tr: Trawl) {
        val lost = tr.caught.size
        for (o in tr.caught) {
            o.state = OctoState.LOST
            o.trawl = null
        }
        tr.caught.clear()
        lostThisLevel += lost
        b.trawl = null
        // The crew dumps an old, damaged net overboard on its way out.
        val cx = clamp(b.sternX(), 200f, world.width - 200f)
        val net = GhostNet(cx, SURFACE_Y + 80f, 160f + rng.nextFloat() * 60f, 110f + rng.nextFloat() * 30f, true, rng)
        net.sinking = true
        net.sinkTargetY = world.seabedY(cx) - net.h / 2f + 14f
        nets.add(net)
        b.state = BoatState.LEAVING
        toast(
            if (lost > 0) "The crew hauled up ${if (lost == 1) "an octopus" else "$lost octopuses"} and dumped an old net overboard."
            else "The boat dumped an old net overboard! Cut it loose."
        )
    }

    private fun pokeHull(b: Boat, dt: Float) {
        diver.facing = if (b.x >= diver.x) 1f else -1f
        val harpoon = Shop.harpoon(prefs.harpoon)
        toolSparks(diver.x + diver.facing * 30f, diver.y - 60f, harpoon.fx, dt)
        addHullDamage(b, dt * harpoon.mult, diver.x)
    }

    /** Diver and armored octopuses share one hole-in-progress; each full one punches a hole at [hx]. */
    private fun addHullDamage(b: Boat, amount: Float, hx: Float) {
        if (b.state == BoatState.FLEEING || b.state == BoatState.LEAVING) return
        b.holeProgress += amount
        if (b.holeProgress < HOLE_TIME) return
        b.holeProgress = 0f
        val off = clamp((hx - b.x) * b.dir, -150f, 150f)
        b.holes.add(off)
        for (i in 0 until 10) spawnBubble(hx + (rng.nextFloat() - 0.5f) * 30f, SURFACE_Y + 30f, 3f + rng.nextFloat() * 4f)
        if (b.holes.size >= b.holesNeeded) {
            repel(b)
        } else {
            toast("Hole ${b.holes.size} of ${b.holesNeeded}! Keep going!", BOAT_MSG)
        }
    }

    private fun repel(b: Boat) {
        b.state = BoatState.FLEEING
        boatsRepelled++
        var released = 0
        val tr = b.trawl
        // Reward stopping the boat early: before the trawl goes down, or before it catches anyone.
        val bonus = when {
            tr == null -> EARLY_REPEL_BONUS
            tr.caught.isEmpty() -> EARLY_REPEL_BONUS / 2
            else -> 0
        }
        if (tr != null) {
            for (o in tr.caught) {
                o.state = OctoState.FREE
                o.trawl = null
                o.task = OctoTask.NONE
                o.settled = false
                o.think = 1f
                // A released octopus is stressed: it hides for a while before it will help again.
                o.shaken = SHAKEN_TIME
                o.vx = (rng.nextFloat() - 0.5f) * 200f
                o.vy = 220f
                o.jetting = 0.7f
                spawnInk(o.x, o.y)
                released++
            }
            tr.caught.clear()
            tr.state = TrawlState.RAISING
        }
        if (bonus > 0) {
            prefs.bags += bonus
            bonusBagsThisLevel += bonus
            bagPulse = 0.4f
        }
        when {
            released > 0 -> {
                showFact()
                toast(
                    "The boat sprang leaks! The crew let go, but the octopuses they caught are too shaken to help for a while.",
                    BOAT_MSG
                )
            }
            tr == null -> toast("You stopped the boat before it could fish! +$bonus bags.", BOAT_MSG)
            else -> toast("The boat sprang leaks before it caught anyone! +$bonus bags.", BOAT_MSG)
        }
    }

    // ------------------------------------------------------------------ particles

    private fun spawnBubble(x: Float, y: Float, size: Float) {
        if (particles.size >= MAX_PARTICLES) return
        val life = 2.5f + rng.nextFloat() * 2f
        particles.add(Particle(x, y, (rng.nextFloat() - 0.5f) * 20f, -40f, life, life, size, 0xFFFFFFFF.toInt(), PType.BUBBLE))
    }

    private fun spawnInk(x: Float, y: Float) {
        for (i in 0 until 16) {
            if (particles.size >= MAX_PARTICLES) return
            val life = 1.8f + rng.nextFloat() * 1.4f
            particles.add(
                Particle(
                    x + (rng.nextFloat() - 0.5f) * 20f, y + (rng.nextFloat() - 0.5f) * 20f,
                    (rng.nextFloat() - 0.5f) * 90f, (rng.nextFloat() - 0.5f) * 90f,
                    life, life, 10f + rng.nextFloat() * 12f, 0xFF1E1128.toInt(), PType.INK
                )
            )
        }
    }

    private fun updateParticles(dt: Float) {
        var i = 0
        while (i < particles.size) {
            val p = particles[i]
            p.life -= dt
            when (p.type) {
                PType.BUBBLE -> {
                    p.vy = approach(p.vy, -70f - p.size * 8f, dt * 120f)
                    p.vx = sin(p.life * 5f + p.size) * 12f
                    if (p.y < SURFACE_Y + 2f) p.life = 0f
                }
                PType.INK -> {
                    val damp = exp(-2f * dt)
                    p.vx *= damp
                    p.vy *= damp
                    p.size += 16f * dt
                }
                PType.SPARK -> {
                    val damp = exp(-3f * dt)
                    p.vx *= damp
                    p.vy *= damp
                    p.size *= exp(-1.2f * dt)
                }
                PType.FIBER -> {
                    val damp = exp(-1.5f * dt)
                    p.vx *= damp
                    p.vy *= damp
                }
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            if (p.life <= 0f) {
                particles[i] = particles[particles.size - 1]
                particles.removeAt(particles.size - 1)
            } else {
                i++
            }
        }
        var j = 0
        while (j < liftBags.size) {
            val lb = liftBags[j]
            if (lb.y > SURFACE_Y + 4f) {
                lb.y -= 85f * dt
            } else {
                lb.y = SURFACE_Y + 4f
                lb.floatTime += dt
            }
            if (lb.floatTime > 3f) liftBags.removeAt(j) else j++
        }
    }

    // ------------------------------------------------------------------ plastic bags

    private fun spawnBag(x: Float) {
        val top = SURFACE_Y + 40f
        val bottom = world.seabedY(x) - 60f
        bags.add(PlasticBag(x, top + rng.nextFloat() * max(10f, bottom - top), rng))
    }

    private fun updateBags(dt: Float) {
        nextBagIn -= dt
        if (nextBagIn <= 0f) {
            nextBagIn = 5f + rng.nextFloat() * 4f
            // A limited number of new bags drift in, so a reef can't be farmed forever.
            if (bagRespawnsLeft > 0 && bags.count { !it.collected } < MAX_BAGS) {
                bagRespawnsLeft--
                spawnBag(60f + rng.nextFloat() * (world.width - 120f))
            }
        }
        val d = diver
        val hx = d.x + d.facing * 25f
        for (b in bags) {
            if (b.collected) {
                b.pickTime += dt
                val c = b.collector
                b.x = lerp(b.x, c?.x ?: d.x, min(1f, dt * 10f))
                b.y = lerp(b.y, c?.y ?: d.y, min(1f, dt * 10f))
                continue
            }
            b.x += (b.vx + sin(time * 0.4f + b.phase) * 10f) * dt
            b.y += sin(time * 0.9f + b.phase) * 9f * dt
            if (b.x < 40f || b.x > world.width - 40f) b.vx = -b.vx
            b.y = clamp(b.y, SURFACE_Y + 30f, world.seabedY(b.x) - 40f)
            if (!d.surfacing && dist(hx, d.y, b.x, b.y) < BAG_REACH) collectBag(b, null)
        }
        bags.removeAll { it.collected && it.pickTime > 0.25f }
    }

    /** A bag picked up by the diver ([by] = null) or by a satchel octopus. Both count toward your total. */
    private fun collectBag(b: PlasticBag, by: Octopus?) {
        if (b.collected) return
        b.collected = true
        b.collector = by
        if (by != null) {
            by.satchelBags++
            by.targetBag = null
            by.task = OctoTask.NONE
            by.think = 0.3f
        }
        bagsThisLevel++
        prefs.bags++
        prefs.lifetimeBags++
        bagPulse = 0.4f
        hint("bag", "Plastic bag collected! Sea turtles can mistake floating bags for jellyfish. Spend bags in the shop.")
        if (prefs.lifetimeBags % MILESTONE == 0) {
            toast("${prefs.lifetimeBags} bags! Open 'Real-world cleanup' from the menu to email your result.")
        }
    }

    /** Sparkle trail from a tool in use, colored by the tool. */
    private fun toolSparks(x: Float, y: Float, color: Int, dt: Float) {
        if (particles.size >= MAX_PARTICLES) return
        if (rng.nextFloat() > dt * 30f) return
        val life = 0.5f + rng.nextFloat() * 0.5f
        val a = rng.nextFloat() * TAU
        val sp = 40f + rng.nextFloat() * 90f
        particles.add(Particle(x, y, kotlin.math.cos(a) * sp, sin(a) * sp, life, life, 3f + rng.nextFloat() * 4f, color, PType.SPARK))
    }

    // ------------------------------------------------------------------ sharks

    private fun sharkNear(o: Octopus): Boolean =
        sharks.any { it.state != SharkState.FLEE && dist(it.x, it.y, o.x, o.y) < 330f }

    private fun spawnShark(quiet: Boolean = false) {
        if (!quiet) {
            sharksToCome--
            nextSharkIn = 22f + rng.nextFloat() * 14f
        }
        val side = if (rng.nextBoolean()) 1f else -1f
        val x = clamp(diver.x + side * 1100f, -200f, world.width + 200f)
        val s = Shark(x, SURFACE_Y + 200f + rng.nextFloat() * 450f, rng)
        s.facing = -side
        sharks.add(s)
        if (shownHints.add("shark")) {
            toast("A shark with a laser on its head is stalking you! If it gets close, stab it with your harpoon.", "shark")
        } else if (!quiet) {
            toast("Another laser shark is circling!", "shark")
        }
    }

    private fun updateSharks(dt: Float) {
        if (sharksToCome > 0 && !levelObjectivesDone()) {
            nextSharkIn -= dt
            if (nextSharkIn <= 0f) spawnShark()
        }
        for (s in sharks) updateShark(s, dt)
        sharks.removeAll { it.gone }
    }

    private fun updateShark(s: Shark, dt: Float) {
        val d = diver
        s.cooldown -= dt
        if (s.beamTime > 0f) s.beamTime -= dt
        if (s.flinch > 0f) s.flinch -= dt
        var tx: Float
        var ty: Float
        var speed: Float
        when (s.state) {
            SharkState.FLEE -> {
                // Swim straight out past the nearest edge of the reef, then it's gone for good.
                val away = if (s.x < world.width / 2f) -1f else 1f
                s.vx = lerp(s.vx, away * 430f, min(1f, dt * 2f))
                s.vy = lerp(s.vy, -20f, min(1f, dt * 2f))
                s.x += s.vx * dt
                s.y += s.vy * dt
                s.facing = away
                s.tail += dt * 14f
                s.y = clamp(s.y, SURFACE_Y + 60f, world.seabedY(s.x) - 50f)
                if (s.x < -700f || s.x > world.width + 700f) s.gone = true
                return
            }
            SharkState.STALK -> {
                // Circle the diver, closing in a little at a time.
                s.stalkDist = max(110f, s.stalkDist - 9f * dt)
                s.orbit += dt * 0.35f * s.orbitDir
                tx = d.x + kotlin.math.cos(s.orbit) * s.stalkDist
                ty = d.y + sin(s.orbit) * s.stalkDist * 0.45f
                speed = 140f
                if (s.cooldown <= 0f) {
                    if (dist(s.x, s.y, d.x, d.y) < 210f && !d.surfacing) {
                        s.state = SharkState.CHARGE
                        s.charge = 0f
                        s.victim = d
                    } else {
                        for (o in octopuses) {
                            if (o.state != OctoState.FREE || o.armored) continue
                            if (o.camo > 0.6f) continue // well-camouflaged octopuses go unnoticed
                            if (dist(s.x, s.y, o.x, o.y) < 190f) {
                                s.state = SharkState.CHARGE
                                s.charge = 0f
                                s.victim = o
                                break
                            }
                        }
                    }
                }
            }
            SharkState.CHARGE -> {
                // The laser powers up for a moment (its lens glows), giving you a chance to react.
                val v = s.victim
                tx = if (v is Octopus) v.x else d.x
                ty = if (v is Octopus) v.y else d.y
                speed = 70f
                s.charge += dt
                if (s.charge >= 1f) fireLaser(s)
            }
            SharkState.RETREAT -> {
                val away = if (s.x >= d.x) 1f else -1f
                tx = d.x + away * 480f
                ty = d.y - 60f
                speed = 220f
                s.timer -= dt
                if (s.timer <= 0f) s.state = SharkState.STALK
            }
        }
        if (s.flinch > 0f) speed *= 0.3f
        val dx = tx - s.x
        val dy = ty - s.y
        val len = max(1f, sqrt(dx * dx + dy * dy))
        s.vx = lerp(s.vx, dx / len * speed, min(1f, dt * 1.8f))
        s.vy = lerp(s.vy, dy / len * speed, min(1f, dt * 1.8f))
        s.x += s.vx * dt
        s.y += s.vy * dt
        s.x = clamp(s.x, -400f, world.width + 400f)
        s.y = clamp(s.y, SURFACE_Y + 60f, world.seabedY(s.x) - 50f)
        if (s.state == SharkState.CHARGE) {
            s.facing = if (tx >= s.x) 1f else -1f
        } else if (abs(s.vx) > 20f) {
            s.facing = if (s.vx > 0f) 1f else -1f
        }
        s.tail += dt * (3f + abs(s.vx) / 50f)
    }

    private fun fireLaser(s: Shark) {
        val v = s.victim
        s.state = SharkState.RETREAT
        s.timer = 2.5f
        s.cooldown = 6f
        s.stalkDist = 450f
        s.beamTime = 0.35f
        val d = diver
        if (v is Octopus) {
            s.beamX = v.x
            s.beamY = v.y
            if (v.state != OctoState.FREE) return
            if (dist(s.x, s.y, v.x, v.y) > 340f || v.camo > 0.85f) {
                s.beamX = v.x + 60f
                return // missed a moving or hidden target
            }
            if (v.inkCooldown <= 0f && rng.nextFloat() < 0.5f) {
                spawnInk(v.x, v.y)
                v.inkCooldown = 20f
                v.vx = (if (v.x >= s.x) 1f else -1f) * 340f
                v.jetting = 0.8f
                v.shaken = max(v.shaken, 6f)
                toast("An octopus squirted ink and escaped the laser shark!", "shark")
            } else {
                v.state = OctoState.LOST
                lostThisLevel++
                toast("A laser shark got one of your octopuses! Stab sharks before they get close.", "shark")
            }
        } else {
            s.beamX = d.x
            s.beamY = d.y
            if (dist(s.x, s.y, d.x, d.y) > 340f) {
                s.beamY = d.y - 70f
                return // you swam out of range in time
            }
            d.oxygen = max(0f, d.oxygen - 0.25f)
            val away = if (d.x >= s.x) 1f else -1f
            d.vx += away * 320f
            d.vy -= 60f
            zapFlash = 0.5f
            toast("Zapped by a laser shark! You lost some air.", "shark")
        }
    }

    private fun stabShark(s: Shark, dt: Float) {
        diver.facing = if (s.x >= diver.x) 1f else -1f
        val harpoon = Shop.harpoon(prefs.harpoon)
        toolSparks(s.x, s.y, harpoon.fx, dt)
        hitShark(s, dt * harpoon.mult, byDiver = true)
    }

    /** Stab progress from the diver's harpoon or a warrior octopus's spear; two full stabs and the shark flees. */
    private fun hitShark(s: Shark, amount: Float, byDiver: Boolean) {
        if (s.state == SharkState.FLEE) return
        s.hitProgress += amount
        if (s.hitProgress < STAB_TIME) return
        s.hitProgress = 0f
        s.hits++
        s.flinch = 0.6f
        if (s.state == SharkState.CHARGE) {
            s.state = SharkState.RETREAT
            s.timer = 1.5f
            s.cooldown = 4f
        }
        for (i in 0 until 8) spawnBubble(s.x + (rng.nextFloat() - 0.5f) * 60f, s.y, 3f + rng.nextFloat() * 4f)
        if (s.hits >= s.hitsNeeded) {
            s.state = SharkState.FLEE
            sharksDrivenOff++
            toast(
                if (byDiver) "The shark has had enough. It's swimming away for good!"
                else "Your warrior octopus drove a shark away for good!", "shark"
            )
        } else if (byDiver) {
            toast("Jab ${s.hits} of ${s.hitsNeeded}! One more and it'll leave.", "shark")
        }
    }

    // ------------------------------------------------------------------ time limit and the giant squid

    private fun checkTimeLimit() {
        if (screen != Screen.PLAYING || levelObjectivesDone()) return
        val left = timeLeft
        if (squidWarned == 0 && left <= 60f) {
            squidWarned = 1
            toast("The water is getting darker... something huge stirs in the deep. One minute left!", "squid")
        } else if (squidWarned == 1 && left <= 20f) {
            squidWarned = 2
            toast("A GIANT SQUID is rising! 20 seconds to clear the reef!", "squid")
        }
        if (left <= 0f) {
            squidTime = 0f
            squidX = clamp(diver.x, 420f, max(420f, world.width - 420f))
            clearInput()
            toast("The giant squid got you!", "squid")
        }
    }

    private fun updateSquid(dt: Float) {
        squidTime += dt
        val d = diver
        // Tentacles wrap the diver from about 1.5 s and drag them down.
        if (squidTime > 1.5f) {
            val k = min(1f, dt * 2.5f)
            d.x = lerp(d.x, squidX, k * 0.5f)
            d.y = lerp(d.y, WORLD_H - 120f, k * 0.35f)
            d.kick += dt * 12f
        }
        if (squidTime > 2f) for (b in boats) {
            b.sinkOffset += 90f * dt
            b.tilt = approach(b.tilt, 0.35f, dt * 0.4f)
        }
        if (squidTime >= SQUID_TIME) {
            screen = Screen.GAME_OVER
            prefs.save()
        }
    }

    fun retryLevel() = startLevel(level)

    // ------------------------------------------------------------------ shop

    /** Buys the item if needed and affordable, then equips it. Returns a message for the player. */
    fun buyOrEquip(cat: ShopCategory, id: String): String {
        val price = Shop.price(cat, id)
        if (cat == ShopCategory.UPGRADE) {
            if (prefs.owns(cat, id)) return "${Shop.upgrade(id).name} is already active."
            val req = Shop.upgrade(id).requires
            if (req != null && !prefs.hasUpgrade(req)) return "Get ${Shop.upgrade(req).name} first."
            if (prefs.bags < price) return "You need ${price - prefs.bags} more plastic bags for that."
            prefs.bags -= price
            prefs.addOwned(cat, id)
            prefs.save()
            return "${Shop.upgrade(id).name} unlocked! It starts with the next octopuses you free."
        }
        if (!prefs.owns(cat, id)) {
            if (prefs.bags < price) return "You need ${price - prefs.bags} more plastic bags for that."
            prefs.bags -= price
            prefs.addOwned(cat, id)
            prefs.equip(cat, id)
            prefs.save()
            return "Bought and equipped!"
        }
        prefs.equip(cat, id)
        prefs.save()
        return "Equipped."
    }

    val milestonesEarned: Int get() = prefs.lifetimeBags / MILESTONE
    val canClaimMilestone: Boolean get() = milestonesEarned > prefs.claimedMilestones

    fun markMilestoneClaimed() {
        if (canClaimMilestone) {
            prefs.claimedMilestones++
            prefs.save()
        }
    }

    // ------------------------------------------------------------------ level end

    private fun levelObjectivesDone(): Boolean =
        nets.none { it.alive } && octopuses.none { it.state == OctoState.TRAPPED || it.state == OctoState.CAUGHT }

    private fun checkComplete(dt: Float) {
        if (levelObjectivesDone() && boats.isEmpty()) {
            if (completeTimer < 0f) completeTimer = 2.2f
            completeTimer -= dt
            if (completeTimer <= 0f) {
                screen = Screen.LEVEL_DONE
                clearInput()
                timeBonusThisLevel = timeBonusNow
                prefs.bags += timeBonusThisLevel
                levelEndFact = facts.next()
                prefs.level = max(prefs.level, level + 1)
                prefs.save()
            }
        } else {
            completeTimer = -1f
        }
    }
}
