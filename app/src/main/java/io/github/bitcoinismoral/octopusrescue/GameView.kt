package io.github.bitcoinismoral.octopusrescue

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import java.util.Locale
import kotlin.math.min
import kotlin.math.sqrt

/** The single game view: runs the loop from onDraw, routes touch and key input, and draws menus. */
@SuppressLint("ViewConstructor")
class GameView(
    context: Context,
    private val game: Game,
    private val onExit: () -> Unit,
    /** Opens the player's email app; returns false if there is none. */
    private val onEmail: (to: String, subject: String, body: String) -> Boolean,
    /** Copies text to the clipboard. */
    private val onCopy: (label: String, text: String) -> Unit,
    /** Opens a payment URI (bitcoin:, lightning:, monero:) in a wallet app; returns false if none. */
    private val onOpenUri: (uri: String) -> Boolean
) : View(context) {
    private val renderer = Renderer()
    private val controls = Controls()
    private val buttons = ArrayList<UiButton>()
    private val pauseRect = RectF()
    private var last = 0L
    private var infoReturn = Screen.TITLE
    private var shopTab = ShopCategory.SUIT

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
                    Triple("Shop", false) { openInfo(Screen.SHOP) },
                    Triple("How to play", false) { openInfo(Screen.HOWTO) },
                    Triple("Quit to menu", false) { game.toTitle() }
                )
            }
            Screen.LEVEL_DONE -> {
                renderer.drawGame(canvas, game, w, h)
                renderer.drawDim(canvas, w, h, 150)
                drawLevelDone(canvas, w, h, u)
            }
            Screen.GAME_OVER -> {
                renderer.drawGame(canvas, game, w, h)
                renderer.drawDim(canvas, w, h, 200)
                drawGameOver(canvas, w, h, u)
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
            Screen.SHOP -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawShop(canvas, w, h, u)
            }
            Screen.CLEANUP -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawCleanup(canvas, w, h, u)
            }
            Screen.SUPPORT -> {
                renderer.drawTitleBackdrop(canvas, game, w, h)
                drawSupport(canvas, w, h, u)
            }
        }
        for (b in buttons) if (b.label.isNotEmpty()) renderer.drawButton(canvas, b, u)
        if (game.screen != Screen.PLAYING) renderer.drawToast(canvas, game, w, h)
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
        }
        items.add(Triple("Shop (${p.bags} bags)", false) { openInfo(Screen.SHOP) })
        items.add(Triple("Real-world cleanup", false) { openInfo(Screen.CLEANUP) })
        items.add(Triple("How to play", false) { openInfo(Screen.HOWTO) })
        items.add(Triple("Support the cleanup", false) { openInfo(Screen.SUPPORT) })
        items.add(Triple("About", false) { openInfo(Screen.ABOUT) })
        if (p.level > 1) items.add(Triple("Start over", false) { game.newGame() })
        gridButtons(w, 40f * u, u, items)
    }

    private fun gridButtons(w: Int, top: Float, u: Float, items: List<Triple<String, Boolean, () -> Unit>>) {
        val bw = 50f * u
        val bh = 10f * u
        val gap = 2.5f * u
        for ((i, item) in items.withIndex()) {
            val col = i % 2
            val row = i / 2
            val x = w / 2f + (if (col == 0) -bw - gap / 2f else gap / 2f)
            val y = top + row * (bh + gap)
            buttons.add(UiButton(item.first, RectF(x, y, x + bw, y + bh), item.second, item.third))
        }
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
        var y = r.top + 17f * u
        val lines = listOf(
            "Ghost nets removed: ${game.netsThisLevel}",
            "Octopuses freed: ${game.freedThisLevel}",
            "Octopuses lost to trawls: ${game.lostThisLevel}",
            "Boats driven off: ${game.boatsRepelled}" + (if (game.sharksDrivenOff > 0) "   Sharks driven off: ${game.sharksDrivenOff}" else ""),
            "Plastic bags collected: ${game.bagsThisLevel}",
            "Fast-clear bonus: +${game.timeBonusThisLevel} bags" +
                (if (game.bonusBagsThisLevel > 0) "   Boat bonus: +${game.bonusBagsThisLevel} bags" else "")
        )
        for (l in lines) {
            renderer.drawText(c, l, w / 2f, y, 3.8f * u, Renderer.WHITE, Paint.Align.CENTER, false)
            y += 4.6f * u
        }
        val f = game.levelEndFact
        if (f != null) {
            renderer.drawText(
                c, f.kind.label, w / 2f, y + 2f * u, 2.8f * u,
                renderer.factColor(f.kind), Paint.Align.CENTER, false
            )
            renderer.drawParagraph(c, f.text, w / 2f, y + 2.5f * u, panelW - 14f * u, 3.4f * u, 0xFFDDEEFF.toInt(), Paint.Align.CENTER)
        }
        val bw = 34f * u
        val bh = 10f * u
        val by = r.bottom - bh - 3f * u
        buttons.add(UiButton("Menu", RectF(w / 2f - bw * 1.5f - 2f * u, by, w / 2f - bw * 0.5f - 2f * u, by + bh), false) { game.toTitle() })
        buttons.add(UiButton("Shop", RectF(w / 2f - bw * 0.5f, by, w / 2f + bw * 0.5f, by + bh), false) {
            infoReturn = Screen.TITLE
            game.screen = Screen.SHOP
        })
        buttons.add(UiButton("Next reef", RectF(w / 2f + bw * 0.5f + 2f * u, by, w / 2f + bw * 1.5f + 2f * u, by + bh), true) { game.nextLevel() })
    }

    private fun drawGameOver(c: Canvas, w: Int, h: Int, u: Float) {
        val panelW = min(w - 8f * u, 130f * u)
        val r = RectF(w / 2f - panelW / 2f, 8f * u, w / 2f + panelW / 2f, h - 8f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, "The giant squid got you!", w / 2f, r.top + 11f * u, 6.5f * u, 0xFFFF8A80.toInt(), Paint.Align.CENTER, false)
        var y = r.top + 20f * u
        val lines = listOf(
            "You ran out of time on Reef ${game.level}.",
            "Ghost nets left: ${game.netsRemaining}    Octopuses still trapped: ${game.trappedRemaining}",
            "You keep every bag you collected. Try the reef again!"
        )
        for (l in lines) {
            renderer.drawText(c, l, w / 2f, y, 3.6f * u, Renderer.WHITE, Paint.Align.CENTER, false)
            y += 5f * u
        }
        renderer.drawParagraph(
            c, "Real giant squid live in the deep sea and have the biggest eyes in the animal kingdom, about the size of a dinner plate. They're not known to attack divers!",
            w / 2f, y, panelW - 16f * u, 3f * u, 0xFFBFE6F5.toInt(), Paint.Align.CENTER
        )
        val bw = 40f * u
        val bh = 10f * u
        val by = r.bottom - bh - 3f * u
        buttons.add(UiButton("Menu", RectF(w / 2f - 1.5f * u - bw, by, w / 2f - 1.5f * u, by + bh), false) { game.toTitle() })
        buttons.add(UiButton("Retry reef", RectF(w / 2f + 1.5f * u, by, w / 2f + 1.5f * u + bw, by + bh), true) { game.retryLevel() })
    }

    // ------------------------------------------------------------------ shop

    private fun drawShop(c: Canvas, w: Int, h: Int, u: Float) {
        val p = game.prefs
        val t = game.time
        val r = RectF(3f * u, 3f * u, w - 3f * u, h - 3f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, "Shop", r.left + 5f * u, r.top + 8.5f * u, 6f * u, 0xFFFFD2B0.toInt(), Paint.Align.LEFT, false)
        renderer.drawText(c, "${p.bags} plastic bags", r.right - 5f * u, r.top + 8f * u, 3.8f * u, Renderer.WHITE, Paint.Align.RIGHT, false)
        renderer.drawBagShape(
            c, r.right - 8f * u - renderer.measure("${p.bags} plastic bags", 3.8f * u), r.top + 6f * u,
            2.6f * u, 0xFFF2F2F2.toInt(), 0f, false
        )

        // Tabs
        val cats = ShopCategory.values()
        val tabW = min(30f * u, (r.width() - 40f * u) / cats.size - 2f * u)
        for ((i, cat) in cats.withIndex()) {
            val x = r.left + 5f * u + i * (tabW + 2f * u)
            buttons.add(UiButton(cat.title, RectF(x, r.top + 11.5f * u, x + tabW, r.top + 19.5f * u), cat == shopTab) { shopTab = cat })
        }

        // Preview of the equipped diver
        val previewW = min(56f * u, w * 0.3f)
        val px = r.left + previewW * 0.58f
        val py = r.top + (r.height() + 20f * u) / 2f
        val pose = when (shopTab) {
            ShopCategory.SUIT, ShopCategory.UPGRADE -> 0
            ShopCategory.CUTTER -> 1
            ShopCategory.HARPOON -> 2
        }
        if (shopTab == ShopCategory.UPGRADE) {
            renderer.drawOctopusPreview(c, px - previewW * 0.26f, py - 12f * u, 8.5f * u, Gear.SATCHEL, t)
            renderer.drawOctopusPreview(c, px + previewW * 0.2f, py - 8f * u, 8.5f * u, Gear.ARMOR, t, jets = p.hasUpgrade("jets"))
            renderer.drawOctopusPreview(c, px - previewW * 0.08f, py + 10f * u, 8.5f * u, Gear.SCISSORS, t)
        } else {
            renderer.drawDiverPreview(c, px, py, previewW / 175f, p.suit, p.cutter, p.harpoon, pose, t)
        }
        val stat = when (shopTab) {
            ShopCategory.SUIT -> Shop.suit(p.suit).name
            ShopCategory.CUTTER -> String.format(Locale.US, "Cuts nets x%.2f", Shop.cutter(p.cutter).mult)
            ShopCategory.HARPOON -> String.format(Locale.US, "Pokes hulls and stabs sharks x%.2f", Shop.harpoon(p.harpoon).mult)
            ShopCategory.UPGRADE -> "Upgrades last forever"
        }
        renderer.drawText(c, stat, px, r.bottom - 6f * u, 3f * u, 0xFFBFE6F5.toInt(), Paint.Align.CENTER, false)

        // Item cards
        data class Item(val id: String, val name: String, val price: Int, val mult: Float)
        val items = when (shopTab) {
            ShopCategory.SUIT -> Shop.suits.map { Item(it.id, it.name, it.price, 0f) }
            ShopCategory.CUTTER -> Shop.cutters.map { Item(it.id, it.name, it.price, it.mult) }
            ShopCategory.HARPOON -> Shop.harpoons.map { Item(it.id, it.name, it.price, it.mult) }
            ShopCategory.UPGRADE -> Shop.upgrades.map { Item(it.id, it.name, it.price, 0f) }
        }
        val x0 = r.left + previewW + 4f * u
        val x1 = r.right - 4f * u
        val y0 = r.top + 23f * u
        val y1 = r.bottom - 4f * u
        val upgrades = shopTab == ShopCategory.UPGRADE
        val cols = if (upgrades) 1 else if ((x1 - x0) / 3f > 34f * u) 3 else 2
        val rows = (items.size + cols - 1) / cols
        val gap = 2f * u
        val cardW = (x1 - x0 - (cols - 1) * gap) / cols
        val cardH = min(24f * u, (y1 - y0 - (rows - 1) * gap) / rows)
        for ((i, item) in items.withIndex()) {
            val cx = x0 + (i % cols) * (cardW + gap)
            val cy = y0 + (i / cols) * (cardH + gap)
            val rect = RectF(cx, cy, cx + cardW, cy + cardH)
            val owned = p.owns(shopTab, item.id)
            val equipped = if (upgrades) owned else p.equipped(shopTab) == item.id
            val req = if (upgrades) Shop.upgrade(item.id).requires else null
            val locked = !owned && req != null && !p.hasUpgrade(req)
            renderer.drawCard(c, rect, u, equipped, owned || (!locked && p.bags >= item.price))
            val iconY = cy + cardH * 0.36f
            if (upgrades) {
                val gear = when (item.id) {
                    "armor", "jets" -> Gear.ARMOR
                    "scissors", "scissorarmor" -> Gear.SCISSORS
                    else -> Gear.SATCHEL
                }
                val plated = item.id.endsWith("armor") && item.id != "armor"
                renderer.drawOctopusPreview(c, cx + cardH * 0.55f, cy + cardH * 0.55f, cardH * 0.24f, gear, t, plated, item.id == "jets")
                renderer.drawParagraph(
                    c, Shop.upgrade(item.id).blurb, cx + cardH * 1.15f, cy + 4.6f * u, cardW - cardH * 1.15f - 3f * u,
                    2.4f * u, 0xFFDDEEFF.toInt(), Paint.Align.LEFT
                )
            } else if (shopTab == ShopCategory.SUIT) {
                renderer.drawDiverPreview(c, cx + cardW * 0.55f, iconY, min(cardW * 0.6f / 160f, cardH * 0.4f / 60f), item.id, p.cutter, p.harpoon, 0, t)
            } else {
                renderer.drawToolIcon(c, shopTab, item.id, cx + cardW / 2f, iconY, min(cardW * 0.5f, cardH * 1.1f), t)
            }
            val nameX = if (upgrades) cx + cardH * 1.15f else cx + 2f * u
            val labelY = if (upgrades) cy + 3.9f * u else cy + cardH - 2.2f * u
            renderer.drawText(c, item.name, nameX, labelY, 2.8f * u, Renderer.WHITE, Paint.Align.LEFT, false)
            val status = when {
                upgrades && owned -> "Active"
                locked -> "Needs ${Shop.upgrade(req ?: "").name}"
                equipped -> "Equipped"
                owned -> "Owned"
                else -> "${item.price}"
            }
            val statusColor = when {
                equipped -> 0xFFFFB37A.toInt()
                owned -> 0xFFBFE6F5.toInt()
                locked -> 0xFFB0B8C0.toInt()
                p.bags >= item.price -> 0xFF8FE3A8.toInt()
                else -> 0xFFB0B8C0.toInt()
            }
            renderer.drawText(c, status, cx + cardW - 2f * u, labelY, 2.8f * u, statusColor, Paint.Align.RIGHT, false)
            if (!owned && !locked) {
                renderer.drawBagShape(
                    c, cx + cardW - 3.8f * u - renderer.measure(status, 2.8f * u), labelY - 1.4f * u,
                    1.7f * u, 0xFFF2F2F2.toInt(), 0f, false
                )
            }
            if (item.mult > 0f) {
                renderer.drawText(c, String.format(Locale.US, "x%.2f", item.mult), cx + 2f * u, cy + 4f * u, 2.4f * u, 0xFFBFE6F5.toInt(), Paint.Align.LEFT, false)
            }
            val cat = shopTab
            buttons.add(UiButton("", rect, false) { game.toast(game.buyOrEquip(cat, item.id)) })
        }

        val bw = 22f * u
        buttons.add(UiButton("Back", RectF(r.right - bw - 4f * u, r.top + 11.5f * u, r.right - 4f * u, r.top + 19.5f * u), false) { closeInfo() })
    }

    // ------------------------------------------------------------------ real-world cleanup pledge

    private fun claimCode(milestone: Int): String {
        val raw = "${game.prefs.installId}:$milestone:${game.prefs.lifetimeBags}"
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(4).joinToString("") { "%02X".format(it) }
    }

    private fun drawCleanup(c: Canvas, w: Int, h: Int, u: Float) {
        val p = game.prefs
        val panelW = min(w - 8f * u, 150f * u)
        val r = RectF(w / 2f - panelW / 2f, 4f * u, w / 2f + panelW / 2f, h - 4f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, "Real-world cleanup", w / 2f, r.top + 9f * u, 6f * u, 0xFFFFD2B0.toInt(), Paint.Align.CENTER, false)
        var y = renderer.drawParagraph(c, PLEDGE, r.left + 5f * u, r.top + 12f * u, panelW - 10f * u, 3.2f * u, Renderer.WHITE, Paint.Align.LEFT)

        // Progress toward the next milestone
        val claimable = game.canClaimMilestone
        val into = if (claimable) Game.MILESTONE else p.lifetimeBags % Game.MILESTONE
        y += 3f * u
        val bar = RectF(r.left + 5f * u, y, r.right - 5f * u, y + 3.4f * u)
        renderer.drawProgress(c, bar, into / Game.MILESTONE.toFloat(), u)
        y += 8f * u
        renderer.drawText(
            c, "Lifetime bags: ${p.lifetimeBags}    Cleanups claimed: ${p.claimedMilestones}",
            w / 2f, y, 3.2f * u, 0xFFBFE6F5.toInt(), Paint.Align.CENTER, false
        )
        y += 3f * u

        val bw = 60f * u
        val by = r.bottom - 13f * u
        if (claimable) {
            val milestone = p.claimedMilestones + 1
            buttons.add(UiButton("Email my ${Game.MILESTONE} bags", RectF(w / 2f - bw / 2f, by - 12f * u, w / 2f + bw / 2f, by - 2f * u), true) {
                val code = claimCode(milestone)
                val body = "Hi! I collected ${p.lifetimeBags} plastic bags in Octopus Ghost Net Rescue " +
                    "(cleanup milestone #$milestone).\n\n" +
                    "Claim code: $code\n" +
                    "Ghost nets removed: ${p.totalNets}\n" +
                    "Octopuses freed: ${p.totalFreed}\n\n" +
                    "Sent from the game's Real-world cleanup screen."
                if (onEmail(CLEANUP_EMAIL, "Octopus Ghost Net Rescue: ${Game.MILESTONE} bags collected!", body)) {
                    game.markMilestoneClaimed()
                    game.toast("Thank you! Send the email from your mail app to claim your real-world cleanup.")
                } else {
                    game.toast("No email app found. Email $CLEANUP_EMAIL with your claim code: $code")
                }
            })
        } else {
            renderer.drawText(
                c, "${Game.MILESTONE - into} more bags until your next real-world cleanup",
                w / 2f, by - 5f * u, 3.6f * u, 0xFF8FE3A8.toInt(), Paint.Align.CENTER, false
            )
        }
        val backW = 34f * u
        buttons.add(UiButton("Back", RectF(w / 2f - backW / 2f, r.bottom - 13f * u, w / 2f + backW / 2f, r.bottom - 3f * u), false) { closeInfo() })
    }

    // ------------------------------------------------------------------ donations

    private fun drawSupport(c: Canvas, w: Int, h: Int, u: Float) {
        val panelW = min(w - 8f * u, 160f * u)
        val r = RectF(w / 2f - panelW / 2f, 4f * u, w / 2f + panelW / 2f, h - 4f * u)
        renderer.drawPanel(c, r, u)
        renderer.drawText(c, "Support the cleanup", w / 2f, r.top + 9f * u, 6f * u, 0xFFFFD2B0.toInt(), Paint.Align.CENTER, false)
        var y = renderer.drawParagraph(c, SUPPORT_TEXT, r.left + 5f * u, r.top + 11f * u, panelW - 10f * u, 3.1f * u, Renderer.WHITE, Paint.Align.LEFT)
        y += 3f * u
        val rowH = 14f * u
        for (d in DONATIONS) {
            val shown = if (d.address.length > 44) d.address.take(16) + "..." + d.address.takeLast(16) else d.address
            renderer.drawText(c, d.label, r.left + 5f * u, y + 4f * u, 3.6f * u, 0xFFFFB37A.toInt(), Paint.Align.LEFT, false)
            renderer.drawText(c, shown, r.left + 5f * u, y + 9f * u, 2.9f * u, 0xFFDDEEFF.toInt(), Paint.Align.LEFT, false)
            val bh = 8f * u
            val walletW = 24f * u
            val copyW = 17f * u
            val by = y + (rowH - bh) / 2f - 1f * u
            val wx = r.right - 5f * u - walletW
            val cx = wx - 2f * u - copyW
            buttons.add(UiButton("Copy", RectF(cx, by, cx + copyW, by + bh), false) {
                onCopy(d.label, d.address)
                game.toast("${d.label} address copied.")
            })
            buttons.add(UiButton("Wallet", RectF(wx, by, wx + walletW, by + bh), true) {
                if (!onOpenUri(d.uri)) game.toast("No ${d.label} wallet app found. Use Copy instead.")
            })
            y += rowH
        }
        val backW = 34f * u
        buttons.add(UiButton("Back", RectF(w / 2f - backW / 2f, r.bottom - 12f * u, w / 2f + backW / 2f, r.bottom - 3f * u), false) { closeInfo() })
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
            // The base stays anchored where the thumb first touched; the knob just stops at the rim.
            dx = dx / len * r
            dy = dy / len * r
            controls.knobX = controls.baseX + dx
            controls.knobY = controls.baseY + dy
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
            Screen.HOWTO, Screen.ABOUT, Screen.SHOP, Screen.CLEANUP, Screen.SUPPORT -> closeInfo()
            Screen.LEVEL_DONE, Screen.GAME_OVER -> game.toTitle()
            Screen.TITLE -> {
                onExit()
                return false
            }
        }
        return true
    }

    private companion object {
        const val CLEANUP_EMAIL = "Bitcoinismoral@protonmail.com"

        class Donation(val label: String, val address: String, val uri: String)

        val DONATIONS = listOf(
            Donation(
                "Bitcoin", "bc1qdgl9ujs8cktj2k63af4msqtsmfkfev8hkqnhkp",
                "bitcoin:bc1qdgl9ujs8cktj2k63af4msqtsmfkfev8hkqnhkp"
            ),
            Donation(
                "Lightning", "exquisiteabundance648229@getalby.com",
                "lightning:exquisiteabundance648229@getalby.com"
            ),
            Donation(
                "Monero",
                "8Bggp4fSrRACnoDeX4kAZKNb281geid56NXJr1j5pL9udD1C8X79SyGBKQyoBQUBc98qpEJnczzF4F3jLuRb16wFMR5ZnNj",
                "monero:8Bggp4fSrRACnoDeX4kAZKNb281geid56NXJr1j5pL9udD1C8X79SyGBKQyoBQUBc98qpEJnczzF4F3jLuRb16wFMR5ZnNj"
            )
        )

        const val SUPPORT_TEXT = "This game is free, with no ads and no tracking. If you'd like to help, donations support the " +
            "developer's time making it and the gas money for trips to the beach to pick up real trash. Completely optional: " +
            "the whole game stays free either way."

        val PLEDGE = """
            Every 1,000 plastic bags you collect in the game (lifetime total; spending bags in the shop doesn't count against you), you can email your result to the developer. For each one, the developer has personally pledged to go to a beach and collect one real bag of trash.
            Sending opens your own email app, so the developer will see your email address. Nothing is sent unless you press send. This is a volunteer pledge by the developer, not an app store promise.
        """.trimIndent()

        val HOW_TO = """
            Swim: touch and drag anywhere on the left half of the screen.
            Act: hold anywhere on the right half. Near a net you cut it; under a boat you poke holes in its hull.
            Goal: remove every ghost net and free every trapped octopus to clear the reef. The map at the top shows nets (green) and trapped octopuses you've found (orange).
            Octopus helpers: freed octopuses pick nets apart with their dexterous arms, explore and find trapped octopuses, and camouflage themselves when a boat comes. If a trawl does catch one, it may squirt ink and jet away.
            Raids: from Reef 3, several boats sometimes arrive at once (and, from Reef 7, several sharks too): once per reef, twice from Reef 8. From Reef 10, if at least 3 warrior octopuses are ready to fight back, extra raids can come.
            Boats: fishing boats lower trawl nets and dump old nets overboard. Swim up under the hull and poke holes until it gives up and heads back to port. Stop it before the trawl goes down, or before it catches anyone, for bonus bags. If it does catch octopuses, poking it makes the crew let go, but those octopuses are too shaken to help for a while.
            Be quick: clear the reef fast for a fast-clear bonus (shown at the top). Only a limited number of new bags drift in, so there's no point lingering. Each reef also has a time limit: if it runs out, a giant squid rises from the deep and eats you (and any boat). You can retry the reef.
            Sharks: from Reef 7, sharks with lasers on their heads circle you and slowly close in. They only fire when something gets close, so hold the action button near one to stab it with your harpoon. Two jabs and it swims away for good. Camouflaged octopuses are hard for sharks to spot.
            Upgrades (shop): Octopus Satchels let 1 in 3 octopuses you free collect plastic bags for you. Octopus Armor turns 1 in 5 freed octopuses into spear-carrying warriors: they attack boats, hunt sharks, and lasers bounce off. Scissor Octopuses give 1 in 7 freed octopuses scissors in every arm, so they cut nets twice as fast as other octopuses. Satchel Armor and Scissor Armor protect those octopuses from trawls and lasers, so they keep working instead of hiding. Warrior Jets make warriors swim twice as fast.
            Air: your air runs down underwater. Swim to the surface to breathe.
            Plastic bags: swim into floating bags to collect them. Spend them in the shop on new suits, cutters and harpoons. Every 1,000 bags you collect can turn into a real beach cleanup (see Real-world cleanup).
            Keyboard and controllers work too: arrows or WASD to swim, Space or A to act.
        """.trimIndent()

        val ABOUT = """
            Octopus Ghost Net Rescue is a free and open-source game (GPL-3.0-or-later). It has no ads, no tracking and no internet access.
            Every year, an estimated 2% of all fishing gear is lost at sea. These "ghost nets" keep trapping animals for decades. The facts in this game come from published research; sources are listed in FACTS.md in the source code.
            In real life, removing ghost nets takes training and teamwork. If you find lost fishing gear, report it to local authorities or a ghost gear removal group rather than cutting it yourself. And please never damage real boats: in reality, better gear, gear marking and recovery programs keep nets out of the sea.
            Want to help? "Support the cleanup" on the main menu has Bitcoin, Lightning and Monero donation addresses.
            Source code: github.com/bitcoinismoral/Octopus-Ghost-Net-Rescue
        """.trimIndent()
    }
}
