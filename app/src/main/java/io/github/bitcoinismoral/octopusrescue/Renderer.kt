package io.github.bitcoinismoral.octopusrescue

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Touch-control state shared between [GameView] (input) and [Renderer] (drawing). */
class Controls {
    var joyActive = false
    var baseX = 0f
    var baseY = 0f
    var knobX = 0f
    var knobY = 0f
}

class UiButton(val label: String, val rect: RectF, val primary: Boolean, val action: () -> Unit) {
    fun contains(x: Float, y: Float): Boolean = rect.contains(x, y)
}

/** Draws everything with plain Canvas calls. No image assets are used. */
class Renderer {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = WHITE
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val path = Path()
    private val rect = RectF()

    private var cachedW = -1
    private var cachedH = -1
    private var skyShader: Shader? = null
    private var waterShader: Shader? = null
    private var sandShader: Shader? = null

    var scale = 1f
        private set
    var camX = 0f
        private set
    var viewW = 0f
        private set
    private var camInit = false

    private val demoRng = Random(3)
    private val demoOcto = Octopus(0f, 0f, demoRng).apply { state = OctoState.FREE }
    private val demoNet = GhostNet(0f, 0f, 240f, 170f, true, demoRng).apply { hp = maxHp * 0.85f }

    companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val SUIT = 0xFF1D2B36.toInt()
        const val SUIT_DARK = 0xFF121B22.toInt()
        const val FIN = 0xFFF2C230.toInt()
        const val NET = 0xFF9CC7B5.toInt()
        const val NET_DIRTY = 0xFF6F8F5E.toInt()
        const val PALE = 0xFFEADBD2.toInt()
        const val ACCENT = 0xFFFF9F68.toInt()
        const val BLUE_ACCENT = 0xFF9FD6FF.toInt()
        const val MIND_ACCENT = 0xFFD7A6FF.toInt()
    }

    // ================================================================== setup

    private fun prepare(w: Int, h: Int) {
        if (w == cachedW && h == cachedH) return
        cachedW = w
        cachedH = h
        scale = h / WORLD_H
        val surf = SURFACE_Y * scale
        skyShader = LinearGradient(0f, 0f, 0f, surf, 0xFFCDEBF7.toInt(), 0xFF83C9E8.toInt(), Shader.TileMode.CLAMP)
        waterShader = LinearGradient(
            0f, surf, 0f, h.toFloat(),
            intArrayOf(0xFF2E93C4.toInt(), 0xFF0F4F82.toInt(), 0xFF06243F.toInt()),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
        )
        sandShader = LinearGradient(0f, 840f, 0f, 1000f, 0xFFC8B386.toInt(), 0xFF7D6B4A.toInt(), Shader.TileMode.CLAMP)
    }

    private fun updateCamera(focusX: Float, worldW: Float, w: Int, snap: Boolean) {
        viewW = w / scale
        val target = if (worldW <= viewW) (worldW - viewW) / 2f else clamp(focusX - viewW / 2f, 0f, worldW - viewW)
        camX = if (snap || !camInit || abs(target - camX) > viewW) target else lerp(camX, target, 0.18f)
        camInit = true
    }

    private fun visible(x: Float, margin: Float): Boolean = x > camX - margin && x < camX + viewW + margin

    // ================================================================== scene

    fun drawGame(c: Canvas, g: Game, w: Int, h: Int) {
        prepare(w, h)
        updateCamera(g.diver.x, g.world.width, w, false)
        val t = g.time
        drawBackdrop(c, g.world, t, w, h)
        c.save()
        c.scale(scale, scale)
        c.translate(-camX, 0f)
        drawSeabed(c, g.world, t)
        for (n in g.nets) {
            if (!visible(n.cx, n.w)) continue
            for (o in n.trapped) drawOctopus(c, o, t)
            drawNet(c, n, t)
        }
        for (o in g.octopuses) if (o.state == OctoState.FREE && visible(o.x, 80f)) drawOctopus(c, o, t)
        for (pb in g.bags) {
            if (!visible(pb.x, 60f)) continue
            val k = if (pb.collected) 1f - clamp(pb.pickTime / 0.25f, 0f, 1f) else 1f
            drawBagShape(c, pb.x, pb.y, pb.size * k, pb.tint, sin(t * 1.6f + pb.phase), true)
        }
        val b = g.boat
        val tr = b?.trawl
        if (b != null && tr != null) drawTrawl(c, b, tr, t)
        drawSurface(c, t)
        if (b != null && visible(b.x, 260f)) drawBoat(c, b)
        drawDiver(c, g)
        for (lb in g.liftBags) if (visible(lb.x, 80f)) drawLiftBag(c, lb, t)
        drawParticles(c, g)
        c.restore()
    }

    fun drawTitleBackdrop(c: Canvas, g: Game, w: Int, h: Int) {
        prepare(w, h)
        val world = g.world
        val t = g.time
        val vw = w / scale
        val span = max(1f, world.width - vw)
        val focus = vw / 2f + (sin(t * 0.03f) * 0.5f + 0.5f) * span
        updateCamera(focus, world.width, w, true)
        drawBackdrop(c, world, t, w, h)
        c.save()
        c.scale(scale, scale)
        c.translate(-camX, 0f)
        drawSeabed(c, world, t)
        demoNet.cx = camX + viewW * 0.22f
        demoNet.cy = world.seabedY(demoNet.cx) - demoNet.h / 2f + 14f
        drawNet(c, demoNet, t)
        val o = demoOcto
        val px = o.x
        val py = o.y
        o.x = camX + viewW * 0.74f + sin(t * 0.35f) * 90f
        o.y = 640f + sin(t * 0.6f) * 60f
        o.vx = (o.x - px) * 60f
        o.vy = (o.y - py) * 60f
        if (abs(o.vx) > 3f) o.facing = if (o.vx > 0f) 1f else -1f
        o.jetting = if (sin(t * 1.3f) > 0.55f) 0.3f else 0f
        if (o.jetting > 0f) {
            o.vx *= 6f
            o.vy *= 6f
        }
        drawOctopus(c, o, t)
        drawSurface(c, t)
        drawParticles(c, g)
        c.restore()
        fill.color = 0x55041628
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
    }

    private fun drawBackdrop(c: Canvas, world: World, t: Float, w: Int, h: Int) {
        val surf = SURFACE_Y * scale
        val wf = w.toFloat()
        val hf = h.toFloat()
        fill.shader = skyShader
        c.drawRect(0f, 0f, wf, surf, fill)
        fill.shader = waterShader
        c.drawRect(0f, surf, wf, hf, fill)
        fill.shader = null

        // Sunbeams
        fill.color = 0x10FFFFFF
        val period = wf + 600f * scale
        for (i in 0 until 6) {
            var base = (i * 520f * scale - camX * scale * 0.35f) % period
            if (base < 0f) base += period
            base -= 300f * scale
            val sway = sin(t * 0.3f + i) * 40f * scale
            path.reset()
            path.moveTo(base, surf)
            path.lineTo(base + 70f * scale, surf)
            path.lineTo(base + 260f * scale + sway, hf * 0.85f)
            path.lineTo(base + 120f * scale + sway, hf * 0.85f)
            path.close()
            c.drawPath(path, fill)
        }

        // Distant reef silhouettes (parallax)
        drawFarLayer(c, world, w, h, 0.45f, 760f, 0x5A0A2C4A)
        drawFarLayer(c, world, w, h, 0.7f, 830f, 0x700B2640)
    }

    private fun drawFarLayer(c: Canvas, world: World, w: Int, h: Int, par: Float, baseY: Float, color: Int) {
        path.reset()
        path.moveTo(0f, h.toFloat())
        var sx = 0f
        while (sx <= w + 24f) {
            val wx = camX * par + sx / scale
            val wy = baseY + 45f * sin(wx * 0.005f + world.farPhase + par * 3f) + 25f * sin(wx * 0.016f + par)
            path.lineTo(sx, wy * scale)
            sx += 24f
        }
        path.lineTo(w.toFloat(), h.toFloat())
        path.close()
        fill.color = color
        c.drawPath(path, fill)
    }

    private fun drawSeabed(c: Canvas, world: World, t: Float) {
        // Kelp behind everything else on the seabed.
        for (k in world.kelps) if (visible(k.x, 60f)) drawKelp(c, world, k, t)

        val x0 = camX - 20f
        val x1 = camX + viewW + 20f
        path.reset()
        path.moveTo(x0, WORLD_H + 10f)
        var x = x0
        while (x <= x1) {
            path.lineTo(x, world.seabedY(x))
            x += 16f
        }
        path.lineTo(x1, world.seabedY(x1))
        path.lineTo(x1, WORLD_H + 10f)
        path.close()
        fill.shader = sandShader
        c.drawPath(path, fill)
        fill.shader = null

        // Pebbles and shells
        val k0 = floor(x0 / 47f).toInt()
        val k1 = floor(x1 / 47f).toInt()
        for (k in k0..k1) {
            val px = k * 47f + hash01(k) * 40f
            val py = world.seabedY(px) + 8f + hash01(k + 999) * 70f
            val r = 2f + hash01(k + 77) * 5f
            fill.color = if (hash01(k + 5) < 0.2f) 0xFFEFE3C8.toInt() else 0xFF8E7B57.toInt()
            rect.set(px - r * 1.4f, py - r, px + r * 1.4f, py + r)
            c.drawOval(rect, fill)
        }

        for (r in world.rocks) if (visible(r.x, r.r + 20f)) drawRock(c, r)
        for (co in world.corals) if (visible(co.x, 60f)) drawCoral(c, co, t)
    }

    private fun drawKelp(c: Canvas, world: World, k: Kelp, t: Float) {
        var px = k.x
        var py = world.seabedY(k.x) + 10f
        var ang = -PI_F / 2f
        val seg = k.height / k.segments
        for (i in 0 until k.segments) {
            ang += sin(t * 0.9f + k.phase + i * 0.45f) * 0.05f * (i.toFloat() / k.segments) - (ang + PI_F / 2f) * 0.1f
            val nx = px + cos(ang) * seg
            val ny = py + sin(ang) * seg
            stroke.color = 0xFF2E7D4F.toInt()
            stroke.strokeWidth = 9f - i * 0.5f
            c.drawLine(px, py, nx, ny, stroke)
            if (i % 2 == 1) {
                val side = if (i % 4 == 1) 1f else -1f
                fill.color = 0xFF3E9A60.toInt()
                rect.set(nx + side * 2f, ny - 5f, nx + side * 22f, ny + 5f)
                if (side < 0f) rect.set(nx - 22f, ny - 5f, nx - 2f, ny + 5f)
                c.drawOval(rect, fill)
            }
            px = nx
            py = ny
        }
    }

    private fun drawRock(c: Canvas, r: Rock) {
        path.reset()
        val n = r.shape.size
        for (i in 0 until n) {
            val a = i.toFloat() / n * TAU
            val rr = r.r * r.shape[i]
            val px = r.x + cos(a) * rr
            val py = r.y + sin(a) * rr * 0.8f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fill.color = r.color
        c.drawPath(path, fill)
        fill.color = withAlpha(lerpColor(r.color, WHITE, 0.25f), 120)
        rect.set(r.x - r.r * 0.5f, r.y - r.r * 0.75f, r.x + r.r * 0.2f, r.y - r.r * 0.45f)
        c.drawOval(rect, fill)
        stroke.color = withAlpha(darker(r.color, 0.4f), 160)
        stroke.strokeWidth = 2.5f
        c.drawPath(path, stroke)
    }

    private fun drawCoral(c: Canvas, co: Coral, t: Float) {
        if (co.kind == 0) {
            stroke.color = co.color
            for (i in co.branches.indices) {
                val a = -PI_F / 2f + co.branches[i] + sin(t * 0.7f + i) * 0.03f
                val len = co.size * (0.7f + 0.3f * ((i % 3) / 2f))
                val ex = co.x + cos(a) * len
                val ey = co.y + sin(a) * len
                stroke.strokeWidth = 6f
                c.drawLine(co.x, co.y, ex, ey, stroke)
                val mx = co.x + cos(a) * len * 0.6f
                val my = co.y + sin(a) * len * 0.6f
                stroke.strokeWidth = 4f
                c.drawLine(mx, my, mx + cos(a - 0.6f) * len * 0.35f, my + sin(a - 0.6f) * len * 0.35f, stroke)
                c.drawLine(mx, my, mx + cos(a + 0.6f) * len * 0.35f, my + sin(a + 0.6f) * len * 0.35f, stroke)
            }
        } else {
            fill.color = co.color
            rect.set(co.x - co.size, co.y - co.size * 0.8f, co.x + co.size, co.y + co.size * 0.5f)
            c.drawOval(rect, fill)
            stroke.color = darker(co.color, 0.3f)
            stroke.strokeWidth = 2f
            for (i in 0 until 3) {
                val yy = co.y - co.size * (0.55f - i * 0.2f)
                c.drawLine(co.x - co.size * 0.6f, yy, co.x + co.size * 0.6f, yy + sin(t + i) * 2f, stroke)
            }
        }
    }

    private fun drawSurface(c: Canvas, t: Float) {
        val x0 = camX - 20f
        val x1 = camX + viewW + 20f
        fill.color = 0x22FFFFFF
        c.drawRect(x0, SURFACE_Y, x1, SURFACE_Y + 10f, fill)
        path.reset()
        var x = x0
        path.moveTo(x, SURFACE_Y + sin(x * 0.02f + t * 1.6f) * 3f)
        while (x <= x1) {
            x += 20f
            path.lineTo(x, SURFACE_Y + sin(x * 0.02f + t * 1.6f) * 3f)
        }
        stroke.color = 0xB0FFFFFF.toInt()
        stroke.strokeWidth = 3f
        c.drawPath(path, stroke)
    }

    // ================================================================== nets

    private fun drawNet(c: Canvas, n: GhostNet, t: Float) {
        n.computeNodes(t)
        val frac = n.frac
        val cols = n.cols
        val rows = n.rows
        stroke.strokeWidth = 2.6f
        for (j in 0 until rows) {
            for (i in 0 until cols - 1) {
                if (n.hEdge[j * (cols - 1) + i] >= frac) continue
                val a = j * cols + i
                stroke.color = if (n.algae[a]) NET_DIRTY else NET
                c.drawLine(n.nx[a], n.ny[a], n.nx[a + 1], n.ny[a + 1], stroke)
            }
        }
        for (j in 0 until rows - 1) {
            for (i in 0 until cols) {
                if (n.vEdge[j * cols + i] >= frac) continue
                val a = j * cols + i
                stroke.color = if (n.algae[a]) NET_DIRTY else NET
                c.drawLine(n.nx[a], n.ny[a], n.nx[a + cols], n.ny[a + cols], stroke)
            }
        }
        // Head rope with floats
        stroke.color = 0xFFD8D1B8.toInt()
        stroke.strokeWidth = 4f
        for (i in 0 until cols - 1) c.drawLine(n.nx[i], n.ny[i], n.nx[i + 1], n.ny[i + 1], stroke)
        fill.color = 0xFFE8743B.toInt()
        var i = 0
        while (i < cols) {
            c.drawCircle(n.nx[i], n.ny[i], 6.5f, fill)
            i += 2
        }
    }

    private fun drawTrawl(c: Canvas, b: Boat, tr: Trawl, t: Float) {
        val bob = sin(b.bob * 1.6f) * 3f + b.sinkOffset
        val topX = b.x - b.dir * 160f
        val topY = SURFACE_Y - 110f + bob
        val hw = Game.TRAWL_HALF_W
        val hh = Game.TRAWL_HALF_H
        for (o in tr.caught) drawOctopus(c, o, t)
        stroke.color = 0xFF2E2E2E.toInt()
        stroke.strokeWidth = 2.5f
        c.drawLine(topX, topY, tr.x - hw, tr.y - hh, stroke)
        c.drawLine(topX, topY, tr.x + hw, tr.y - hh, stroke)
        // Funnel-shaped mesh
        stroke.color = 0xCC7FA08A.toInt()
        stroke.strokeWidth = 2.2f
        val wob = sin(t * 2f) * 4f
        for (u in 0..6) {
            val f = u / 6f
            val xTop = tr.x - hw + f * hw * 2f
            val xBot = tr.x - hw * 0.5f + f * hw + wob
            c.drawLine(xTop, tr.y - hh, xBot, tr.y + hh, stroke)
        }
        for (v in 0..5) {
            val f = v / 5f
            val y = tr.y - hh + f * hh * 2f
            val half = lerp(hw, hw * 0.5f, f)
            c.drawLine(tr.x - half + wob * f, y, tr.x + half + wob * f, y, stroke)
        }
        fill.color = 0xFF3A3A3A.toInt()
        c.drawRect(tr.x - hw - 10f, tr.y - hh - 12f, tr.x - hw + 6f, tr.y - hh + 12f, fill)
        c.drawRect(tr.x + hw - 6f, tr.y - hh - 12f, tr.x + hw + 10f, tr.y - hh + 12f, fill)
    }

    // ================================================================== creatures

    fun drawOctopus(c: Canvas, o: Octopus, t: Float) {
        val s = o.size
        val stressed = o.state == OctoState.TRAPPED || o.state == OctoState.CAUGHT
        var body = if (stressed) lerpColor(o.color, PALE, 0.45f) else o.color
        body = lerpColor(body, o.camoColor, o.camo * 0.9f)
        val alpha = (255f - o.camo * 95f).toInt()
        val jet = o.jetting > 0f
        val sp = sqrt(o.vx * o.vx + o.vy * o.vy)
        val targetAngle = if (jet && sp > 40f) atan2(o.vy, o.vx) + PI_F / 2f else 0f
        var diff = targetAngle - o.bodyAngle
        while (diff > PI_F) diff -= TAU
        while (diff < -PI_F) diff += TAU
        o.bodyAngle += diff * 0.2f

        c.save()
        c.translate(o.x, o.y)
        c.rotate(deg(o.bodyAngle))

        // Arms
        val armColor = withAlpha(darker(body, 0.12f), alpha)
        stroke.color = armColor
        val speed = when {
            stressed -> 9f
            o.working -> 6f
            else -> 2.2f
        }
        for (a in 0 until 8) {
            var ang = if (jet) PI_F / 2f + (a - 3.5f) * 0.07f else PI_F * (0.08f + 0.84f * a / 7f)
            var px = (a - 3.5f) * s * 0.07f
            var py = s * 0.15f
            val curl = if (a < 4) -1f else 1f
            for (k in 0 until 6) {
                val segLen = s * (if (jet) 0.31f else 0.25f) * (1f - k * 0.07f)
                ang += sin(t * speed * 0.6f + o.armPhase + a * 1.3f + k * 0.7f) * (if (jet) 0.07f else 0.22f)
                if (!jet && k > 2) ang += curl * 0.1f
                val nx = px + cos(ang) * segLen
                val ny = py + sin(ang) * segLen
                stroke.strokeWidth = s * 0.2f * (1f - k / 7f) + 1.2f
                c.drawLine(px, py, nx, ny, stroke)
                px = nx
                py = ny
            }
        }

        // Mantle and head
        fill.color = withAlpha(body, alpha)
        rect.set(-s * 0.48f, -s * 1.15f, s * 0.48f, s * 0.05f)
        c.drawOval(rect, fill)
        rect.set(-s * 0.42f, -s * 0.4f, s * 0.42f, s * 0.3f)
        c.drawOval(rect, fill)

        // Spots
        fill.color = withAlpha(darker(body, 0.25f), (alpha * 0.6f).toInt())
        c.drawCircle(-s * 0.15f, -s * 0.75f, s * 0.07f, fill)
        c.drawCircle(s * 0.18f, -s * 0.55f, s * 0.06f, fill)
        c.drawCircle(s * 0.02f, -s * 0.95f, s * 0.05f, fill)

        // Camouflage mottling and raised papillae
        if (o.camo > 0.25f) {
            val ma = (o.camo * 150f).toInt()
            fill.color = withAlpha(darker(o.camoColor, 0.35f), ma)
            c.drawCircle(-s * 0.25f, -s * 0.45f, s * 0.12f, fill)
            c.drawCircle(s * 0.2f, -s * 0.85f, s * 0.1f, fill)
            c.drawCircle(s * 0.28f, -s * 0.2f, s * 0.08f, fill)
            fill.color = withAlpha(lerpColor(o.camoColor, WHITE, 0.3f), ma)
            c.drawCircle(-s * 0.05f, -s * 0.65f, s * 0.08f, fill)
            fill.color = withAlpha(body, alpha)
            for (p in 0 until 5) {
                val pa = -PI_F * (0.15f + 0.7f * p / 4f)
                c.drawCircle(cos(pa) * s * 0.47f, -s * 0.55f + sin(pa) * s * 0.58f, s * 0.07f * o.camo, fill)
            }
        }
        c.restore()

        // Eyes: positions rotate with the body, but the slit pupils stay level with the horizon.
        val cosA = cos(o.bodyAngle)
        val sinA = sin(o.bodyAngle)
        for (e in 0..1) {
            val lx = (if (e == 0) -0.17f else 0.17f) * s + o.facing * 0.05f * s
            val ly = -0.12f * s
            val ex = o.x + lx * cosA - ly * sinA
            val ey = o.y + lx * sinA + ly * cosA
            fill.color = withAlpha(0xFFF4EBD0.toInt(), alpha)
            c.drawCircle(ex, ey, s * 0.11f, fill)
            fill.color = withAlpha(0xFF151515.toInt(), alpha)
            val pw = if (stressed) s * 0.06f else s * 0.08f
            rect.set(ex - pw + o.facing * s * 0.02f, ey - s * 0.025f, ex + pw + o.facing * s * 0.02f, ey + s * 0.025f)
            c.drawRect(rect, fill)
        }
    }

    private fun drawDiver(c: Canvas, g: Game) {
        val d = g.diver
        c.save()
        c.translate(d.x, d.y)
        c.scale(d.facing, 1f)
        c.rotate(deg(d.tilt))
        drawDiverFigure(c, g.prefs.suit, g.prefs.cutter, g.prefs.harpoon, d.kick, d.acting, d.actPhase, g.actionTarget is Boat, g.time)
        c.restore()
    }

    /** Diver in the shop: [pose] 0 = idle with cutter, 1 = cutting, 2 = poking with harpoon. */
    fun drawDiverPreview(c: Canvas, x: Float, y: Float, s: Float, suit: String, cutter: String, harpoon: String, pose: Int, t: Float) {
        c.save()
        c.translate(x, y)
        c.scale(s, s)
        drawDiverFigure(c, suit, cutter, harpoon, t * 0.8f, pose != 0, t * 10f, pose == 2, t)
        c.restore()
    }

    /** Draws the diver facing right with the arm at the origin of the current transform. */
    private fun drawDiverFigure(
        c: Canvas, suitId: String, cutterId: String, harpoonId: String,
        kick: Float, acting: Boolean, actPhase: Float, poking: Boolean, t: Float
    ) {
        val sk = Shop.suit(suitId)
        val k = sin(kick * 2.2f)
        // Far leg and fin
        stroke.color = sk.suitDark
        stroke.strokeWidth = 10f
        c.drawLine(-28f, -1f, -60f, -3f - k * 7f, stroke)
        drawFin(c, -60f, -3f - k * 7f, -k, darker(sk.fin, 0.25f))
        // Tank
        fill.color = sk.tank
        rect.set(-32f, -25f, 10f, -9f)
        c.drawRoundRect(rect, 8f, 8f, fill)
        fill.color = 0xFF8A8A8A.toInt()
        c.drawRect(10f, -21f, 16f, -14f, fill)
        // Body
        stroke.color = sk.suit
        stroke.strokeWidth = 22f
        c.drawLine(-30f, 0f, 18f, 0f, stroke)
        when (sk.pattern) {
            1 -> for (i in 0 until 6) {
                val a = (140 + 100 * sin(t * 3f + i * 0.9f)).toInt()
                fill.color = withAlpha(sk.stripe, a)
                c.drawCircle(-26f + i * 8.5f, -3f + (i % 2) * 5f, 2.4f, fill)
            }
            2 -> {
                fill.color = sk.suitDark
                c.drawCircle(-22f, -4f, 3.4f, fill)
                c.drawCircle(-9f, 3f, 2.8f, fill)
                c.drawCircle(5f, -5f, 3.1f, fill)
                c.drawCircle(-15f, 6f, 2.3f, fill)
                c.drawCircle(12f, 4f, 2.5f, fill)
            }
            3 -> for (i in 0 until 5) {
                val a = (110 + 140 * max(0f, sin(t * 4f + i * 1.7f))).toInt()
                fill.color = withAlpha(0xFFFFF6CC.toInt(), a)
                c.drawCircle(-24f + i * 10f, -5f + (i % 3) * 4f, 1.8f, fill)
            }
        }
        stroke.color = sk.stripe
        stroke.strokeWidth = 3f
        c.drawLine(-26f, 6f, 14f, 6f, stroke)
        // Near leg and fin
        stroke.color = sk.suit
        stroke.strokeWidth = 11f
        c.drawLine(-28f, 3f, -60f, 5f + k * 7f, stroke)
        drawFin(c, -60f, 5f + k * 7f, k, sk.fin)
        // Hose
        stroke.color = 0xFF333333.toInt()
        stroke.strokeWidth = 3f
        path.reset()
        path.moveTo(14f, -17f)
        path.quadTo(40f, -26f, 44f, 6f)
        c.drawPath(path, stroke)
        // Head, mask, regulator
        fill.color = sk.suitDark
        c.drawCircle(32f, -2f, 12.5f, fill)
        fill.color = 0xFFBEE9F5.toInt()
        rect.set(34f, -10f, 48f, 2f)
        c.drawRoundRect(rect, 4f, 4f, fill)
        stroke.color = sk.fin
        stroke.strokeWidth = 3f
        c.drawRoundRect(rect, 4f, 4f, stroke)
        fill.color = 0xFF777777.toInt()
        c.drawCircle(44f, 7f, 4f, fill)
        // Arm and tool
        stroke.color = sk.suit
        stroke.strokeWidth = 7f
        if (acting && poking) {
            val jab = sin(actPhase) * 5f
            c.drawLine(12f, 2f, 26f, -24f + jab, stroke)
            c.save()
            c.translate(26f, -24f + jab)
            c.rotate(-90f)
            drawHarpoonShape(c, harpoonId, 30f, t)
            c.restore()
        } else if (acting) {
            val saw = sin(actPhase) * 5f
            c.drawLine(12f, 2f, 44f, 12f + saw, stroke)
            c.save()
            c.translate(44f, 12f + saw)
            c.rotate(-8f)
            drawCutterShape(c, cutterId, 22f, t)
            c.restore()
        } else {
            c.drawLine(12f, 3f, 32f, 13f, stroke)
            c.save()
            c.translate(32f, 13f)
            c.rotate(35f)
            drawCutterShape(c, cutterId, 17f, t)
            c.restore()
        }
    }

    /** Shop icon for a tool, centered at (x, y), about [size] long. */
    fun drawToolIcon(c: Canvas, cat: ShopCategory, id: String, x: Float, y: Float, size: Float, t: Float) {
        c.save()
        c.translate(x - size * 0.4f, y + size * 0.15f)
        c.rotate(-25f)
        val sc = size / 30f
        c.scale(sc, sc)
        if (cat == ShopCategory.HARPOON) drawHarpoonShape(c, id, 26f, t) else drawCutterShape(c, id, 26f, t)
        c.restore()
    }

    /** Cutter pointing along +x from the hand at the origin; [l] is the blade length. */
    private fun drawCutterShape(c: Canvas, id: String, l: Float, t: Float) {
        when (id) {
            "shears" -> {
                stroke.color = 0xFFCFD6DB.toInt()
                stroke.strokeWidth = l * 0.12f
                c.drawLine(-l * 0.15f, -l * 0.12f, l, l * 0.05f, stroke)
                c.drawLine(-l * 0.15f, l * 0.12f, l, -l * 0.05f, stroke)
                stroke.color = 0xFFFF7A3D.toInt()
                stroke.strokeWidth = l * 0.09f
                c.drawCircle(-l * 0.3f, -l * 0.17f, l * 0.13f, stroke)
                c.drawCircle(-l * 0.3f, l * 0.17f, l * 0.13f, stroke)
                fill.color = 0xFF555555.toInt()
                c.drawCircle(l * 0.25f, 0f, l * 0.05f, fill)
            }
            "coral" -> {
                fill.color = 0xFF2EC4B6.toInt()
                c.drawRect(-l * 0.35f, -l * 0.08f, 0f, l * 0.08f, fill)
                path.reset()
                path.moveTo(0f, -l * 0.12f)
                path.lineTo(l * 0.3f, -l * 0.2f)
                path.lineTo(l * 0.45f, -l * 0.08f)
                path.lineTo(l * 0.7f, -l * 0.18f)
                path.lineTo(l * 1.05f, 0f)
                path.lineTo(l * 0.7f, l * 0.12f)
                path.lineTo(l * 0.4f, l * 0.06f)
                path.lineTo(l * 0.2f, l * 0.14f)
                path.lineTo(0f, l * 0.1f)
                path.close()
                fill.color = 0xFFFF6F91.toInt()
                c.drawPath(path, fill)
                stroke.color = 0xFFFFC2D1.toInt()
                stroke.strokeWidth = l * 0.04f
                c.drawLine(l * 0.05f, -l * 0.01f, l * 0.9f, 0f, stroke)
            }
            "ink" -> {
                stroke.color = withAlpha(0xFFC77DFF.toInt(), (90 + 60 * sin(t * 4f)).toInt())
                stroke.strokeWidth = l * 0.32f
                c.drawLine(l * 0.05f, 0f, l * 1.15f, 0f, stroke)
                fill.color = 0xFF2B1140.toInt()
                rect.set(0f, -l * 0.08f, l * 1.15f, l * 0.08f)
                c.drawRoundRect(rect, l * 0.08f, l * 0.08f, fill)
                stroke.color = 0xFFE0AAFF.toInt()
                stroke.strokeWidth = l * 0.04f
                c.drawLine(l * 0.05f, 0f, l * 1.1f, 0f, stroke)
                fill.color = 0xFF111111.toInt()
                c.drawRect(-l * 0.35f, -l * 0.09f, 0f, l * 0.09f, fill)
                fill.color = 0xFF7B2CBF.toInt()
                c.drawRect(-l * 0.04f, -l * 0.2f, l * 0.04f, l * 0.2f, fill)
            }
            "kraken" -> {
                fill.color = 0xFF5A189A.toInt()
                c.drawRect(-l * 0.4f, -l * 0.08f, 0f, l * 0.08f, fill)
                stroke.color = 0xFFB5179E.toInt()
                stroke.strokeWidth = l * 0.05f
                c.drawCircle(-l * 0.48f, l * 0.12f, l * 0.11f, stroke)
                c.drawCircle(-l * 0.48f, l * 0.12f, l * 0.05f, stroke)
                fill.color = 0xFFF8C7E8.toInt()
                for (i in 0 until 3) c.drawCircle(-l * 0.32f + i * l * 0.1f, 0f, l * 0.03f, fill)
                path.reset()
                path.moveTo(0f, -l * 0.1f)
                path.quadTo(l * 0.6f, -l * 0.38f, l * 1.12f, -l * 0.16f)
                path.quadTo(l * 0.6f, -l * 0.04f, 0f, l * 0.1f)
                path.close()
                fill.color = 0xFF2EC4B6.toInt()
                c.drawPath(path, fill)
                stroke.color = 0xFFB8F2E6.toInt()
                stroke.strokeWidth = l * 0.035f
                c.drawPath(path, stroke)
            }
            else -> {
                fill.color = 0xFF222222.toInt()
                c.drawRect(-l * 0.35f, -l * 0.09f, 0f, l * 0.09f, fill)
                path.reset()
                path.moveTo(0f, -l * 0.12f)
                path.lineTo(l, -l * 0.02f)
                path.lineTo(l * 0.75f, l * 0.12f)
                path.lineTo(0f, l * 0.12f)
                path.close()
                fill.color = 0xFFCFD6DB.toInt()
                c.drawPath(path, fill)
            }
        }
    }

    /** Harpoon pointing along +x from the hand at the origin. */
    @Suppress("UNUSED_PARAMETER")
    private fun drawHarpoonShape(c: Canvas, id: String, l: Float, t: Float) {
        when (id) {
            "barbed" -> {
                stroke.color = 0xFF8D99AE.toInt()
                stroke.strokeWidth = l * 0.08f
                c.drawLine(-l * 0.3f, 0f, l, 0f, stroke)
                fill.color = 0xFFCFD6DB.toInt()
                path.reset()
                path.moveTo(l, -l * 0.1f)
                path.lineTo(l * 1.28f, 0f)
                path.lineTo(l, l * 0.1f)
                path.close()
                c.drawPath(path, fill)
                stroke.color = 0xFFCFD6DB.toInt()
                stroke.strokeWidth = l * 0.05f
                c.drawLine(l * 1.02f, -l * 0.09f, l * 0.84f, -l * 0.2f, stroke)
                c.drawLine(l * 1.02f, l * 0.09f, l * 0.84f, l * 0.2f, stroke)
            }
            "narwhal" -> {
                path.reset()
                path.moveTo(-l * 0.3f, -l * 0.1f)
                path.lineTo(l * 1.25f, 0f)
                path.lineTo(-l * 0.3f, l * 0.1f)
                path.close()
                fill.color = 0xFFF3EBD3.toInt()
                c.drawPath(path, fill)
                stroke.color = 0xFFB9A77C.toInt()
                stroke.strokeWidth = l * 0.03f
                for (i in 0 until 7) {
                    val x = -l * 0.22f + i * l * 0.2f
                    val half = l * 0.1f * (1f - (x + l * 0.3f) / (l * 1.55f))
                    c.drawLine(x, -half, x + l * 0.08f, half, stroke)
                }
            }
            "trident" -> {
                stroke.color = 0xFFE0B03C.toInt()
                stroke.strokeWidth = l * 0.08f
                c.drawLine(-l * 0.3f, 0f, l * 0.8f, 0f, stroke)
                stroke.strokeWidth = l * 0.06f
                c.drawLine(l * 0.8f, -l * 0.22f, l * 0.8f, l * 0.22f, stroke)
                c.drawLine(l * 0.8f, -l * 0.22f, l * 1.12f, -l * 0.22f, stroke)
                c.drawLine(l * 0.8f, 0f, l * 1.25f, 0f, stroke)
                c.drawLine(l * 0.8f, l * 0.22f, l * 1.12f, l * 0.22f, stroke)
                fill.color = 0xFFFFE08A.toInt()
                c.drawCircle(l * 1.14f, -l * 0.22f, l * 0.04f, fill)
                c.drawCircle(l * 1.27f, 0f, l * 0.04f, fill)
                c.drawCircle(l * 1.14f, l * 0.22f, l * 0.04f, fill)
            }
            else -> {
                stroke.color = 0xFFCFD6DB.toInt()
                stroke.strokeWidth = l * 0.08f
                c.drawLine(-l * 0.3f, 0f, l, 0f, stroke)
                fill.color = 0xFFCFD6DB.toInt()
                path.reset()
                path.moveTo(l, -l * 0.07f)
                path.lineTo(l * 1.2f, 0f)
                path.lineTo(l, l * 0.07f)
                path.close()
                c.drawPath(path, fill)
            }
        }
    }

    /** A floating plastic bag (also used as the currency icon). */
    fun drawBagShape(c: Canvas, x: Float, y: Float, s: Float, tint: Int, sway: Float, halo: Boolean) {
        if (s <= 0.5f) return
        c.save()
        c.translate(x, y)
        c.rotate(sway * 12f)
        if (halo) {
            fill.color = 0x1EFFFFFF
            c.drawCircle(0f, s * 0.2f, s * 1.15f, fill)
        }
        path.reset()
        path.moveTo(-s * 0.55f, -s * 0.35f)
        path.quadTo(-s * 0.78f, s * 0.4f, -s * 0.45f + sway * s * 0.1f, s * 0.95f)
        path.quadTo(0f, s * 0.75f + sway * s * 0.15f, s * 0.45f + sway * s * 0.1f, s * 0.95f)
        path.quadTo(s * 0.78f, s * 0.4f, s * 0.55f, -s * 0.35f)
        path.close()
        fill.color = withAlpha(tint, 150)
        c.drawPath(path, fill)
        stroke.color = withAlpha(WHITE, 200)
        stroke.strokeWidth = max(1.2f, s * 0.07f)
        c.drawPath(path, stroke)
        path.reset()
        path.moveTo(-s * 0.5f, -s * 0.33f)
        path.quadTo(-s * 0.36f, -s * 0.98f, -s * 0.14f, -s * 0.33f)
        c.drawPath(path, stroke)
        path.reset()
        path.moveTo(s * 0.14f, -s * 0.33f)
        path.quadTo(s * 0.36f, -s * 0.98f, s * 0.5f, -s * 0.33f)
        c.drawPath(path, stroke)
        stroke.color = withAlpha(WHITE, 110)
        stroke.strokeWidth = max(1f, s * 0.045f)
        c.drawLine(-s * 0.2f, -s * 0.1f, -s * 0.05f, s * 0.6f, stroke)
        c.drawLine(s * 0.22f, 0f, s * 0.1f, s * 0.55f, stroke)
        c.restore()
    }

    private fun drawFin(c: Canvas, x: Float, y: Float, k: Float, color: Int) {
        fill.color = color
        path.reset()
        path.moveTo(x + 4f, y - 5f)
        path.lineTo(x - 34f, y - 11f + k * 6f)
        path.lineTo(x - 34f, y + 11f + k * 6f)
        path.lineTo(x + 4f, y + 5f)
        path.close()
        c.drawPath(path, fill)
    }

    private fun drawBoat(c: Canvas, b: Boat) {
        val bob = sin(b.bob * 1.6f) * 3f + b.sinkOffset
        c.save()
        c.translate(b.x, SURFACE_Y + bob)
        c.rotate(deg(b.tilt))
        c.scale(b.dir, 1f)
        // A-frame for the trawl at the stern
        stroke.color = 0xFFE07B28.toInt()
        stroke.strokeWidth = 6f
        c.drawLine(-172f, -34f, -160f, -110f, stroke)
        c.drawLine(-145f, -34f, -160f, -110f, stroke)
        // Mast
        stroke.color = 0xFF4A4A4A.toInt()
        stroke.strokeWidth = 5f
        c.drawLine(95f, -34f, 95f, -150f, stroke)
        c.drawLine(95f, -130f, 140f, -70f, stroke)
        // Cabin
        fill.color = 0xFFE9E4DA.toInt()
        c.drawRect(-40f, -96f, 72f, -34f, fill)
        fill.color = 0xFF9B3B32.toInt()
        c.drawRect(-46f, -104f, 78f, -94f, fill)
        fill.color = 0xFF2F4A5C.toInt()
        for (i in 0 until 3) c.drawRect(-28f + i * 34f, -84f, -8f + i * 34f, -64f, fill)
        // Hull
        path.reset()
        path.moveTo(-178f, -34f)
        path.lineTo(150f, -34f)
        path.lineTo(196f, -50f)
        path.lineTo(152f, 38f)
        path.lineTo(-150f, 46f)
        path.lineTo(-180f, 10f)
        path.close()
        fill.color = 0xFF7E2A2A.toInt()
        c.drawPath(path, fill)
        fill.color = 0xFFEDE6D8.toInt()
        c.drawRect(-178f, -34f, 160f, -26f, fill)
        // Waterline paint
        stroke.color = 0xFF3B1414.toInt()
        stroke.strokeWidth = 4f
        c.drawLine(-178f, 4f, 172f, 4f, stroke)
        // Holes the diver has poked
        for (off in b.holes) {
            fill.color = 0xFF140909.toInt()
            c.drawCircle(off, 24f, 7f, fill)
            stroke.color = 0xFFB0A090.toInt()
            stroke.strokeWidth = 2f
            c.drawCircle(off, 24f, 8f, stroke)
        }
        c.restore()
    }

    private fun drawLiftBag(c: Canvas, lb: LiftBag, t: Float) {
        val s = lb.size
        val alpha = (255f * clamp(1f - lb.floatTime / 3f, 0f, 1f)).toInt()
        val bundleY = lb.y + s * 1.4f
        stroke.color = withAlpha(0xFF555555.toInt(), alpha)
        stroke.strokeWidth = 2f
        c.drawLine(lb.x, lb.y, lb.x, bundleY - s * 0.6f, stroke)
        // Bundled-up net: a ball of netting with a simple square mesh
        val r = s * 0.62f
        val wob = sin(t * 1.5f + lb.x) * r * 0.05f
        fill.color = withAlpha(NET_DIRTY, alpha)
        c.drawCircle(lb.x, bundleY, r, fill)
        stroke.color = withAlpha(NET, alpha)
        stroke.strokeWidth = 2f
        for (k in -2..2) {
            val off = k * r * 0.38f
            val half = sqrt(max(0f, r * r - off * off))
            c.drawLine(lb.x - half, bundleY + off + wob, lb.x + half, bundleY + off - wob, stroke)
            c.drawLine(lb.x + off + wob, bundleY - half, lb.x + off - wob, bundleY + half, stroke)
        }
        c.drawCircle(lb.x, bundleY, r, stroke)
        // Yellow lift bag
        fill.color = withAlpha(0xFFF5C518.toInt(), alpha)
        rect.set(lb.x - s * 0.55f, lb.y - s * 1.5f, lb.x + s * 0.55f, lb.y + s * 0.1f)
        c.drawOval(rect, fill)
        fill.color = withAlpha(0x55FFFFFF, alpha)
        rect.set(lb.x - s * 0.35f, lb.y - s * 1.35f, lb.x - s * 0.05f, lb.y - s * 0.7f)
        c.drawOval(rect, fill)
    }

    private fun drawParticles(c: Canvas, g: Game) {
        for (p in g.particles) {
            if (!visible(p.x, 40f)) continue
            val f = clamp(p.life / p.maxLife, 0f, 1f)
            when (p.type) {
                PType.BUBBLE -> {
                    stroke.color = withAlpha(WHITE, (170 * min(1f, f * 3f)).toInt())
                    stroke.strokeWidth = 1.6f
                    c.drawCircle(p.x, p.y, p.size, stroke)
                    fill.color = withAlpha(WHITE, (120 * f).toInt())
                    c.drawCircle(p.x - p.size * 0.3f, p.y - p.size * 0.3f, p.size * 0.25f, fill)
                }
                PType.INK -> {
                    fill.color = withAlpha(p.color, (200 * f).toInt())
                    c.drawCircle(p.x, p.y, p.size, fill)
                }
                PType.FIBER -> {
                    stroke.color = withAlpha(p.color, (220 * f).toInt())
                    stroke.strokeWidth = 2f
                    c.drawLine(p.x - p.size, p.y, p.x + p.size, p.y + 2f, stroke)
                }
            }
        }
    }

    // ================================================================== HUD

    fun pauseRect(w: Int, h: Int, out: RectF) {
        val u = h / 100f
        out.set(w - 11f * u, 2f * u, w - 2f * u, 11f * u)
    }

    fun drawHud(c: Canvas, g: Game, w: Int, h: Int, ctl: Controls) {
        val u = h / 100f
        val wf = w.toFloat()
        text.setShadowLayer(0.4f * u, 0f, 0.2f * u, 0xAA000000.toInt())

        // Air
        val ox = g.diver.oxygen
        text.textAlign = Paint.Align.LEFT
        text.textSize = 3.4f * u
        text.color = WHITE
        c.drawText("AIR", 2.5f * u, 5.6f * u, text)
        rect.set(10f * u, 2.6f * u, 40f * u, 5.8f * u)
        fill.color = 0x77000000
        c.drawRoundRect(rect, 1.6f * u, 1.6f * u, fill)
        var barColor = when {
            ox > 0.5f -> 0xFF5BD38A.toInt()
            ox > 0.25f -> 0xFFF2C94C.toInt()
            else -> 0xFFE5534B.toInt()
        }
        if (ox < 0.25f && sin(g.time * 10f) > 0f) barColor = withAlpha(barColor, 120)
        rect.set(10.4f * u, 3f * u, 10.4f * u + 29.2f * u * ox, 5.4f * u)
        fill.color = barColor
        c.drawRoundRect(rect, 1.2f * u, 1.2f * u, fill)

        // Plastic bag counter
        val pulse = 1f + clamp(g.bagPulse / 0.4f, 0f, 1f) * 0.35f
        drawBagShape(c, 4.4f * u, 14.4f * u, 2.4f * u * pulse, 0xFFF2F2F2.toInt(), 0f, false)
        text.textSize = 3.2f * u
        text.color = WHITE
        c.drawText("${g.prefs.bags} bags", 7.8f * u, 16.2f * u, text)

        text.textSize = 3f * u
        c.drawText(
            "Reef ${g.level}   Nets ${g.netsRemaining}   Trapped ${g.trappedRemaining}   Helpers ${g.helperCount}   Fast-clear bonus ${g.timeBonusNow}",
            2.5f * u, 10.6f * u, text
        )

        drawMinimap(c, g, w, h)

        // Pause button
        pauseRect(w, h, rect)
        fill.color = 0x66000000
        c.drawRoundRect(rect, 2f * u, 2f * u, fill)
        fill.color = WHITE
        val cx = rect.centerX()
        val cy = rect.centerY()
        c.drawRect(cx - 2.2f * u, cy - 2.6f * u, cx - 0.8f * u, cy + 2.6f * u, fill)
        c.drawRect(cx + 0.8f * u, cy - 2.6f * u, cx + 2.2f * u, cy + 2.6f * u, fill)

        // Off-screen boat indicator
        val b = g.boat
        if (b != null && (b.state == BoatState.ARRIVING || b.state == BoatState.WAITING || b.state == BoatState.TRAWLING)) {
            val sx = (b.x - camX) * scale
            if (sx < 0f || sx > wf) {
                val left = sx < 0f
                val ax = if (left) 2.5f * u else wf - 2.5f * u
                val ay = 16f * u
                fill.color = if (sin(g.time * 8f) > 0f) 0xFFE5534B.toInt() else 0xFFFF8A80.toInt()
                path.reset()
                path.moveTo(ax, ay)
                path.lineTo(ax + (if (left) 3.5f else -3.5f) * u, ay - 2.5f * u)
                path.lineTo(ax + (if (left) 3.5f else -3.5f) * u, ay + 2.5f * u)
                path.close()
                c.drawPath(path, fill)
                text.textAlign = if (left) Paint.Align.LEFT else Paint.Align.RIGHT
                text.textSize = 3f * u
                text.color = 0xFFFFB4AE.toInt()
                c.drawText("BOAT", ax + (if (left) 4.5f else -4.5f) * u, ay + 1.1f * u, text)
                text.color = WHITE
            }
        }

        drawToast(c, g, w, h)
        drawControls(c, g, w, h, ctl)
        drawFact(c, g, w, h)
        text.clearShadowLayer()
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawMinimap(c: Canvas, g: Game, w: Int, h: Int) {
        val u = h / 100f
        val mw = min(w * 0.34f, 62f * u)
        val mh = 6.5f * u
        val mx = (w - mw) / 2f
        val my = 2f * u
        rect.set(mx, my, mx + mw, my + mh)
        fill.color = 0x99051A2E.toInt()
        c.drawRoundRect(rect, 1.2f * u, 1.2f * u, fill)
        val ww = g.world.width
        fun mapX(x: Float) = mx + clamp(x / ww, 0f, 1f) * mw
        fun mapY(y: Float) = my + clamp(y / WORLD_H, 0f, 1f) * mh
        stroke.color = 0x66FFFFFF
        stroke.strokeWidth = 0.25f * u
        c.drawLine(mx, mapY(SURFACE_Y), mx + mw, mapY(SURFACE_Y), stroke)
        stroke.color = 0x88FFFFFF.toInt()
        rect.set(mapX(camX), my + 0.2f * u, mapX(camX + viewW), my + mh - 0.2f * u)
        c.drawRoundRect(rect, 0.6f * u, 0.6f * u, stroke)
        fill.color = 0xFF8FD3B0.toInt()
        for (n in g.nets) {
            if (!n.alive) continue
            val hw = max(0.6f * u, n.w / ww * mw / 2f)
            rect.set(mapX(n.cx) - hw, mapY(n.cy) - 0.6f * u, mapX(n.cx) + hw, mapY(n.cy) + 0.6f * u)
            c.drawRect(rect, fill)
        }
        for (o in g.octopuses) {
            when {
                o.state == OctoState.TRAPPED && o.discovered -> {
                    fill.color = 0xFFFF9F43.toInt()
                    c.drawCircle(mapX(o.x), mapY(o.y), (0.7f + 0.25f * sin(g.time * 6f)) * u, fill)
                }
                o.state == OctoState.FREE -> {
                    fill.color = 0xFFFF7AA8.toInt()
                    c.drawCircle(mapX(o.x), mapY(o.y), 0.45f * u, fill)
                }
                o.state == OctoState.CAUGHT -> {
                    fill.color = 0xFFE5534B.toInt()
                    c.drawCircle(mapX(o.x), mapY(o.y), 0.6f * u, fill)
                }
                else -> {}
            }
        }
        val b = g.boat
        if (b != null) {
            fill.color = 0xFFE5534B.toInt()
            val bx = mapX(b.x)
            rect.set(bx - 1.2f * u, my + 0.3f * u, bx + 1.2f * u, mapY(SURFACE_Y) + 0.3f * u)
            c.drawRect(rect, fill)
        }
        fill.color = WHITE
        c.drawCircle(mapX(g.diver.x), mapY(g.diver.y), 0.75f * u, fill)
    }

    fun drawToast(c: Canvas, g: Game, w: Int, h: Int) {
        if (g.toastTime <= 0f || g.toastText.isEmpty()) return
        val u = h / 100f
        val a = clamp(min(g.toastTime, Game.TOAST_TIME - g.toastTime) / 0.25f, 0f, 1f)
        text.textSize = 3.4f * u
        val lines = wrap(g.toastText, w * 0.62f)
        var maxLine = 0f
        for (l in lines) maxLine = max(maxLine, text.measureText(l))
        val lh = 4.3f * u
        val top = 13f * u
        rect.set(w / 2f - maxLine / 2f - 2.5f * u, top, w / 2f + maxLine / 2f + 2.5f * u, top + lines.size * lh + 1.8f * u)
        fill.color = withAlpha(0xFF04182B.toInt(), (170 * a).toInt())
        c.drawRoundRect(rect, 2f * u, 2f * u, fill)
        text.textAlign = Paint.Align.CENTER
        text.color = withAlpha(WHITE, (255 * a).toInt())
        for ((i, l) in lines.withIndex()) c.drawText(l, w / 2f, top + (i + 1) * lh - 0.2f * u, text)
        text.color = WHITE
    }

    private fun drawFact(c: Canvas, g: Game, w: Int, h: Int) {
        val f = g.fact ?: return
        if (g.factTime <= 0f) return
        val u = h / 100f
        val a = clamp(min(g.factTime, Game.FACT_TIME - g.factTime) / 0.5f, 0f, 1f)
        // A compact banner between the two thumb controls; on narrow screens it sits above them.
        var maxW = min(w - 78f * u, 150f * u)
        var bottom = h - 2f * u
        if (maxW < 75f * u) {
            maxW = w - 8f * u
            bottom = h - 31f * u
        }
        var size = 3.3f * u
        text.textSize = size
        var lines = wrap(f.text, maxW - 4f * u)
        var tries = 0
        while (lines.size > 2 && tries < 4) {
            size *= 0.92f
            text.textSize = size
            lines = wrap(f.text, maxW - 4f * u)
            tries++
        }
        var maxLine = 0f
        for (l in lines) maxLine = max(maxLine, text.measureText(l))
        val headerSize = 2.1f * u
        val lh = size * 1.2f
        val boxH = 1f * u + headerSize + 0.4f * u + lines.size * lh + 0.9f * u
        val boxW = min(maxW, maxLine + 4f * u)
        rect.set(w / 2f - boxW / 2f, bottom - boxH, w / 2f + boxW / 2f, bottom)
        fill.color = withAlpha(0xFF04182B.toInt(), (150 * a).toInt())
        c.drawRoundRect(rect, 1.6f * u, 1.6f * u, fill)
        text.textAlign = Paint.Align.CENTER
        text.textSize = headerSize
        text.color = withAlpha(factColor(f.kind), (255 * a).toInt())
        val top = rect.top
        c.drawText(f.kind.label, w / 2f, top + 1f * u + headerSize * 0.85f, text)
        text.textSize = size
        text.color = withAlpha(WHITE, (255 * a).toInt())
        var y = top + 1f * u + headerSize + 0.4f * u
        for (l in lines) {
            y += lh
            c.drawText(l, w / 2f, y - lh * 0.22f, text)
        }
        text.color = WHITE
    }

    fun factColor(kind: FactKind): Int = when (kind) {
        FactKind.OCTOPUS -> ACCENT
        FactKind.MIND -> MIND_ACCENT
        FactKind.GHOST_GEAR -> BLUE_ACCENT
    }

    private fun drawControls(c: Canvas, g: Game, w: Int, h: Int, ctl: Controls) {
        val u = h / 100f
        // Joystick
        val bx = if (ctl.joyActive) ctl.baseX else 17f * u
        val by = if (ctl.joyActive) ctl.baseY else h - 17f * u
        val kx = if (ctl.joyActive) ctl.knobX else bx
        val ky = if (ctl.joyActive) ctl.knobY else by
        fill.color = if (ctl.joyActive) 0x33FFFFFF else 0x1FFFFFFF
        c.drawCircle(bx, by, 11f * u, fill)
        stroke.color = if (ctl.joyActive) 0x77FFFFFF else 0x44FFFFFF
        stroke.strokeWidth = 0.4f * u
        c.drawCircle(bx, by, 11f * u, stroke)
        fill.color = if (ctl.joyActive) 0xAAFFFFFF.toInt() else 0x55FFFFFF
        c.drawCircle(kx, ky, 5f * u, fill)
        if (!ctl.joyActive) {
            text.textAlign = Paint.Align.CENTER
            text.textSize = 2.6f * u
            text.color = 0x99FFFFFF.toInt()
            c.drawText("SWIM", bx, by + 1f * u, text)
            text.color = WHITE
        }

        // Action button
        val ax = w - 17f * u
        val ay = h - 17f * u
        val r = 10f * u
        val target = g.actionTarget
        val (col, label) = when (target) {
            is GhostNet -> Pair(0xFF2FA36B.toInt(), "CUT")
            is Boat -> Pair(0xFFD9534F.toInt(), "POKE")
            else -> Pair(0xFF5D6B75.toInt(), "")
        }
        val pressed = g.actionHeld && target != null
        fill.color = withAlpha(col, if (target == null) 90 else if (pressed) 240 else 190)
        c.drawCircle(ax, ay, if (pressed) r * 0.94f else r, fill)
        stroke.color = 0x88FFFFFF.toInt()
        stroke.strokeWidth = 0.4f * u
        c.drawCircle(ax, ay, r, stroke)
        // Progress ring
        val progress = when (target) {
            is GhostNet -> target.frac
            is Boat -> target.holes.size.toFloat() / target.holesNeeded
            else -> -1f
        }
        if (progress >= 0f) {
            stroke.color = 0xEEFFFFFF.toInt()
            stroke.strokeWidth = 0.9f * u
            rect.set(ax - r - 1.4f * u, ay - r - 1.4f * u, ax + r + 1.4f * u, ay + r + 1.4f * u)
            c.drawArc(rect, -90f, 360f * progress, false, stroke)
        }
        text.textAlign = Paint.Align.CENTER
        if (label.isNotEmpty()) {
            text.textSize = 3.8f * u
            c.drawText(label, ax, ay + 1.3f * u, text)
            if (target is Boat) {
                text.textSize = 2.4f * u
                c.drawText("${target.holes.size}/${target.holesNeeded}", ax, ay + 4.6f * u, text)
            }
        } else {
            text.textSize = 2.6f * u
            text.color = 0x99FFFFFF.toInt()
            c.drawText("ACTION", ax, ay + 1f * u, text)
            text.color = WHITE
        }
    }

    // ================================================================== menus

    fun drawDim(c: Canvas, w: Int, h: Int, alpha: Int) {
        fill.color = withAlpha(0xFF020D18.toInt(), alpha)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
    }

    fun drawPanel(c: Canvas, r: RectF, u: Float) {
        fill.color = 0xE6061F36.toInt()
        c.drawRoundRect(r, 3f * u, 3f * u, fill)
        stroke.color = 0x5539A0D0
        stroke.strokeWidth = 0.4f * u
        c.drawRoundRect(r, 3f * u, 3f * u, stroke)
    }

    fun drawCard(c: Canvas, r: RectF, u: Float, equipped: Boolean, available: Boolean) {
        fill.color = if (available) 0xCC123552.toInt() else 0x99101C28.toInt()
        c.drawRoundRect(r, 2f * u, 2f * u, fill)
        stroke.color = if (equipped) 0xFFFF8A4C.toInt() else 0x5539A0D0
        stroke.strokeWidth = (if (equipped) 0.6f else 0.3f) * u
        c.drawRoundRect(r, 2f * u, 2f * u, stroke)
    }

    fun drawProgress(c: Canvas, r: RectF, f: Float, u: Float) {
        fill.color = 0x66000000
        c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, fill)
        val inner = RectF(r.left, r.top, r.left + r.width() * clamp(f, 0f, 1f), r.bottom)
        if (inner.right - inner.left > r.height()) {
            fill.color = 0xFF5BD38A.toInt()
            c.drawRoundRect(inner, r.height() / 2f, r.height() / 2f, fill)
        }
        stroke.color = 0x55FFFFFF
        stroke.strokeWidth = 0.3f * u
        c.drawRoundRect(r, r.height() / 2f, r.height() / 2f, stroke)
    }

    fun drawButton(c: Canvas, b: UiButton, u: Float) {
        fill.color = if (b.primary) 0xFFFF8A4C.toInt() else 0xCC1B4566.toInt()
        c.drawRoundRect(b.rect, 2.5f * u, 2.5f * u, fill)
        text.clearShadowLayer()
        text.textAlign = Paint.Align.CENTER
        text.textSize = 4.2f * u
        text.color = if (b.primary) 0xFF2A1205.toInt() else WHITE
        c.drawText(b.label, b.rect.centerX(), b.rect.centerY() + 1.5f * u, text)
        text.color = WHITE
    }

    fun drawText(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align, shadow: Boolean) {
        text.textSize = size
        text.color = color
        text.textAlign = align
        if (shadow) text.setShadowLayer(size * 0.08f, 0f, size * 0.05f, 0xCC000000.toInt()) else text.clearShadowLayer()
        c.drawText(s, x, y, text)
        text.clearShadowLayer()
        text.color = WHITE
    }

    /** Draws wrapped paragraphs and returns the y coordinate after the last line. */
    fun drawParagraph(c: Canvas, s: String, x: Float, y: Float, maxW: Float, size: Float, color: Int, align: Paint.Align): Float {
        text.textSize = size
        text.color = color
        text.textAlign = align
        text.clearShadowLayer()
        var yy = y
        for (l in wrap(s, maxW)) {
            yy += size * 1.3f
            c.drawText(l, x, yy, text)
        }
        text.color = WHITE
        return yy
    }

    fun measure(s: String, size: Float): Float {
        text.textSize = size
        return text.measureText(s)
    }

    fun lineCount(s: String, maxW: Float, size: Float): Int {
        text.textSize = size
        return wrap(s, maxW).size
    }

    private fun wrap(s: String, maxW: Float): List<String> {
        val out = ArrayList<String>()
        for (para in s.split('\n')) {
            val words = para.split(' ')
            var line = StringBuilder()
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (text.measureText(candidate) <= maxW || line.isEmpty()) {
                    line = StringBuilder(candidate)
                } else {
                    out.add(line.toString())
                    line = StringBuilder(word)
                }
            }
            out.add(line.toString())
        }
        return out
    }
}
