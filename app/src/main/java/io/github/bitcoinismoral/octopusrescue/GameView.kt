package io.github.bitcoinismoral.octopusrescue

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import kotlin.math.min
import kotlin.math.sqrt

/** The single game view: runs the loop from onDraw, routes touch and key input, and draws menus. */
@SuppressLint("ViewConstructor")
class GameView(context: Context, private val game: Game, private val onExit: () -> Unit) : View(context) {
    private val renderer = Renderer()
    private val controls = Controls()
    private val buttons = ArrayList<UiButton>()
    private val pauseRect = RectF()
    private var last = 0L
    private var infoReturn = Screen.TITLE

    private var joyId = -1
    private var actId = -1
    private val keys = HashSet<Int>()
    private var keyboardDriving = false

    var running = true

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        keepScreenOn = true
    }

    fun resetClock() {
        last = 0L
    }

    // ------------------------------------------------------------------ loop

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.nanoTime()
        val dt = if (last == 0L) 0.016f else clamp((now - last) / 1e9f, 0f, 0.05f)
        last = now
        applyKeys()
        game.update(dt)

        val w = width
        val h = height
        val u = h / 100f
        buttons.clear()
        when (game.screen) {
            Screen.PLAYING -> {
                renderer.drawGame(canvas, game, w, h)
                renderer.drawHud(canvas, game, w, h, controls)
                renderer.pauseRect(w, h, pauseRect)
            }
            Screen.PAUSED -> {
                renderer.drawGame(canvas, game, w, h)
                renderer.drawDim(canvas, w, h, 170)
                renderer.drawText(canvas, "Paused", w / 2f, 30f * u, 8f * u, Renderer.WHITE, Paint.Align.CENTER, true)
                stackButtons(
                    w, 40f * u, u,
                    Triple("Resume", true) { game.resume() },
                    Triple("How to play", false) { openInfo(Screen.HOWTO) },
                    Triple("Quit to menu", false) { game.toTitle() }
                )
            }
            Screen.LEVEL_DONE -> {
                renderer.drawGame(canvas, game, w, h)
                renderer.drawDim(canvas, w, h, 150)
                drawLevelDone(canvas, w, h, u)
            }
            Screen.TITLE -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawTitle(canvas, w, h, u)
            }
            Screen.HOWTO -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawInfo(canvas, w, h, u, "How to play", HOW_TO)
            }
            Screen.ABOUT -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawInfo(canvas, w, h, u, "About", ABOUT)
            }
        }
        for (b in buttons) renderer.drawButton(canvas, b, u)
        if (running) postInvalidateOnAnimation()
    }

    // ------------------------------------------------------------------ menus

    private fun stackButtons(w: Int, top: Float, u: Float, vararg items: Triple<String, Boolean, () -> Unit>) {
        val bw = 50f * u
        val bh = 10f * u
        var y = top
        for ((label, primary, action) in items) {
            buttons.add(UiButton(label, RectF(w / 2f - bw / 2f, y, w / 2f + bw / 2f, y + bh), primary, action))
            y += bh + 2.5f * u
        }
    }

    private fun drawTitle(c: Canvas, w: Int, h: Int, u: Float) {
        renderer.drawText(c, "Octopus Ghost Net Rescue", w / 2f, 20f * u, 8.5f * u, 0xFFFFD2B0.toInt(), Paint.Align.CENTER, true)
        renderer.drawText(
            c, "Cut away lost fishing nets. Free the octopuses. They'll help you back.",
            w / 2f, 28f * u, 3.6f * u, Renderer.WHITE, Paint.Align.CENTER, true
        )
        val p = game.prefs
        if (p.totalNets > 0 || p.totalFreed > 0) {
            renderer.drawText(
                c, "So far you've removed ${p.totalNets} ghost nets and freed ${p.totalFreed} octopuses.",
                w / 2f, 34f * u, 3f * u, 0xFFBFE6F5.toInt(), Paint.Align.CENTER, true
            )
        }
        val items = ArrayList<Triple<String, Boolean, () -> Unit>>()
        if (p.level <= 1) {
            items.add(Triple("Dive in", true) { game.continueGame() })
        } else {
            items.add(Triple("Continue: Reef ${p.level}", true) { game.continueGame() })
            items.add(Triple("Start over", false) { game.newGame() })
        }
        items.add(Triple("How to play", false) { openInfo(Screen.HOWTO) })
        items.add(Triple("About", false) { openInfo(Screen.ABOUT) })
        stackButtons(w, 40f * u, u, *items.toTypedArray())
    }

    private fun openInfo(screen: Screen) {
        infoReturn = if (game.screen == Screen.PAUSED) Screen.PAUSED else Screen.TITLE
        game.screen = screen
    }

    private fun closeInfo() {
        game.screen = infoReturn
    }

    private fun drawInfo(c: Canvas, w: Int, h: Int, u: Float, title: String, body: String) {
        val panelW = min(w - 8f * u, 150f * u)
        val r = RectF(w / 2f - panelW / 2f, 4f * u, w / 2f + panelW / 2f, h - 4f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, title, w / 2f, r.top + 9f * u, 6f * u, 0xFFFFD2B0.toInt(), Paint.Align.CENTER, false)
        // Shrink text until it fits above the Back button.
        val maxW = panelW - 10f * u
        val avail = r.bottom - 16f * u - (r.top + 12f * u)
        var size = 3.6f * u
        while (size > 2.2f * u && renderer.lineCount(body, maxW, size) * size * 1.3f > avail) size *= 0.93f
        renderer.drawParagraph(c, body, r.left + 5f * u, r.top + 12f * u, maxW, size, Renderer.WHITE, Paint.Align.LEFT)
        val bw = 34f * u
        buttons.add(UiButton("Back", RectF(w / 2f - bw / 2f, r.bottom - 13f * u, w / 2f + bw / 2f, r.bottom - 3f * u), true) { closeInfo() })
    }

    private fun drawLevelDone(c: Canvas, w: Int, h: Int, u: Float) {
        val panelW = min(w - 8f * u, 130f * u)
        val r = RectF(w / 2f - panelW / 2f, 5f * u, w / 2f + panelW / 2f, h - 5f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, "Reef ${game.level} is clear!", w / 2f, r.top + 10f * u, 6.5f * u, 0xFFFFD2B0.toInt(), Paint.Align.CENTER, false)
        var y = r.top + 19f * u
        val lines = listOf(
            "Ghost nets removed: ${game.netsThisLevel}",
            "Octopuses freed: ${game.freedThisLevel}",
            "Octopuses lost to trawls: ${game.lostThisLevel}",
            "Boats driven off: ${game.boatsRepelled}"
        )
        for (l in lines) {
            renderer.drawText(c, l, w / 2f, y, 3.8f * u, Renderer.WHITE, Paint.Align.CENTER, false)
            y += 5.2f * u
        }
        val f = game.levelEndFact
        if (f != null) {
            val octo = f.kind == FactKind.OCTOPUS
            renderer.drawText(
                c, if (octo) "OCTOPUS FACT" else "GHOST NET FACT", w / 2f, y + 2f * u, 2.8f * u,
                if (octo) Renderer.ACCENT else Renderer.BLUE_ACCENT, Paint.Align.CENTER, false
            )
            renderer.drawParagraph(c, f.text, w / 2f, y + 2.5f * u, panelW - 14f * u, 3.4f * u, 0xFFDDEEFF.toInt(), Paint.Align.CENTER)
        }
        val bw = 40f * u
        val bh = 10f * u
        val by = r.bottom - bh - 3f * u
        buttons.add(UiButton("Next reef", RectF(w / 2f + 1.5f * u, by, w / 2f + 1.5f * u + bw, by + bh), true) { game.nextLevel() })
        buttons.add(UiButton("Menu", RectF(w / 2f - 1.5f * u - bw, by, w / 2f - 1.5f * u, by + bh), false) { game.toTitle() })
    }

    // ------------------------------------------------------------------ input

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (game.screen == Screen.PLAYING) {
            handlePlayTouch(event)
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val x = event.x
            val y = event.y
            for (b in buttons.toList()) {
                if (b.contains(x, y)) {
                    b.action()
                    resetControls()
                    break
                }
            }
        }
        return true
    }

    private fun handlePlayTouch(e: MotionEvent) {
        val u = height / 100f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                val id = e.getPointerId(i)
                val x = e.getX(i)
                val y = e.getY(i)
                if (pauseRect.contains(x, y)) {
                    game.pause()
                    resetControls()
                    return
                }
                if (x < width * 0.5f) {
                    if (joyId == -1) {
                        joyId = id
                        controls.joyActive = true
                        controls.baseX = x
                        controls.baseY = y
                        controls.knobX = x
                        controls.knobY = y
                        updateJoy(u)
                    }
                } else if (actId == -1) {
                    actId = id
                    game.actionHeld = true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) {
                    if (e.getPointerId(i) == joyId) {
                        controls.knobX = e.getX(i)
                        controls.knobY = e.getY(i)
                        updateJoy(u)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                if (id == joyId) {
                    joyId = -1
                    controls.joyActive = false
                    game.joyX = 0f
                    game.joyY = 0f
                }
                if (id == actId) {
                    actId = -1
                    game.actionHeld = false
                }
            }
            MotionEvent.ACTION_CANCEL -> resetControls()
        }
    }

    private fun updateJoy(u: Float) {
        val r = 11f * u
        var dx = controls.knobX - controls.baseX
        var dy = controls.knobY - controls.baseY
        val len = sqrt(dx * dx + dy * dy)
        if (len > r) {
            // Floating joystick: the base follows the thumb.
            controls.baseX = controls.knobX - dx / len * r
            controls.baseY = controls.knobY - dy / len * r
            dx = dx / len * r
            dy = dy / len * r
        }
        val mag = min(1f, len / r)
        if (mag < 0.12f) {
            game.joyX = 0f
            game.joyY = 0f
        } else {
            game.joyX = dx / r
            game.joyY = dy / r
        }
    }

    private fun resetControls() {
        joyId = -1
        actId = -1
        controls.joyActive = false
        game.clearInput()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyDown(keyCode, event)
        if (keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_BUTTON_START || keyCode == KeyEvent.KEYCODE_P) {
            if (game.screen == Screen.PLAYING) game.pause() else if (game.screen == Screen.PAUSED) game.resume()
            return true
        }
        if (game.screen != Screen.PLAYING && (keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_BUTTON_A ||
                keyCode == KeyEvent.KEYCODE_DPAD_CENTER)
        ) {
            buttons.firstOrNull { it.primary }?.action?.invoke()
            return true
        }
        keys.add(keyCode)
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyUp(keyCode, event)
        keys.remove(keyCode)
        return true
    }

    private fun applyKeys() {
        if (game.screen != Screen.PLAYING) {
            keys.clear()
            keyboardDriving = false
            return
        }
        fun down(vararg codes: Int) = codes.any { keys.contains(it) }
        val left = down(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A)
        val right = down(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D)
        val up = down(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W)
        val dn = down(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S)
        val act = down(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)
        val anyKey = left || right || up || dn || act
        if (anyKey) {
            keyboardDriving = true
            if (joyId == -1) {
                var x = (if (right) 1f else 0f) - (if (left) 1f else 0f)
                var y = (if (dn) 1f else 0f) - (if (up) 1f else 0f)
                val len = sqrt(x * x + y * y)
                if (len > 1f) {
                    x /= len
                    y /= len
                }
                game.joyX = x
                game.joyY = y
            }
            if (actId == -1) game.actionHeld = act
        } else if (keyboardDriving) {
            keyboardDriving = false
            if (joyId == -1) {
                game.joyX = 0f
                game.joyY = 0f
            }
            if (actId == -1) game.actionHeld = false
        }
    }

    /** Handles the system back action. Returns false when the app should close. */
    fun onBack(): Boolean {
        when (game.screen) {
            Screen.PLAYING -> {
                game.pause()
                resetControls()
            }
            Screen.PAUSED -> game.resume()
            Screen.HOWTO, Screen.ABOUT -> closeInfo()
            Screen.LEVEL_DONE -> game.toTitle()
            Screen.TITLE -> {
                onExit()
                return false
            }
        }
        return true
    }

    private companion object {
        val HOW_TO = """
            Swim: touch and drag anywhere on the left half of the screen.
            Act: hold anywhere on the right half. Near a net you cut it; under a boat you poke holes in its hull.
            Goal: remove every ghost net and free every trapped octopus to clear the reef. The map at the top shows nets (green) and trapped octopuses you've found (orange).
            Octopus helpers: freed octopuses pick nets apart with their dexterous arms, explore and find trapped octopuses, and camouflage themselves when a boat comes. If a trawl does catch one, it may squirt ink and jet away.
            Boats: fishing boats lower trawl nets and dump old nets overboard. Swim up under the hull and poke holes until it gives up and heads back to port. If you're quick, the crew lets go of any octopuses they caught.
            Air: your air runs down underwater. Swim to the surface to breathe.
            Keyboard and controllers work too: arrows or WASD to swim, Space or A to act.
        """.trimIndent()

        val ABOUT = """
            Octopus Ghost Net Rescue is a free and open-source game (GPL-3.0-or-later). It has no ads, no tracking and no internet access.
            Every year, an estimated 2% of all fishing gear is lost at sea. These "ghost nets" keep trapping animals for decades. The facts in this game come from published research; sources are listed in FACTS.md in the source code.
            In real life, removing ghost nets takes training and teamwork. If you find lost fishing gear, report it to local authorities or a ghost gear removal group rather than cutting it yourself. And please never damage real boats: in reality, better gear, gear marking and recovery programs keep nets out of the sea.
            Source code: github.com/bitcoinismoral/Octopus-Ghost-Net-Rescue
        """.trimIndent()
    }
}
