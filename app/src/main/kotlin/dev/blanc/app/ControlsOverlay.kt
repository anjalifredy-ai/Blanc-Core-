package dev.blanc.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import org.lwjgl.glfw.CallbackBridge
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * On-screen controls drawn over the game surface:
 * - left: joystick (W/A/S/D)
 * - right: Jump / Sneak / Inventory buttons, hotbar scroll, Pause, F3 (debug screen with FPS)
 * - anywhere else: touch-look. While the game grabs the mouse: drag = look, tap = right click
 *   (place/use), long press = hold left click (mine/attack). In menus: finger = cursor, tap = click.
 *
 * Input is sent to libpojavexec through [CallbackBridge]. Nothing is sent until the game is running.
 */
class ControlsOverlay(context: Context) : View(context) {

    private class Btn(val label: String, val key: Int, val scroll: Int = 0) {
        var cx = 0f
        var cy = 0f
        var r = 0f
        var down = false
    }

    private val jump = Btn("JUMP", KEY_SPACE)
    private val sneak = Btn("SNEAK", KEY_LSHIFT)
    private val inv = Btn("INV", KEY_E)
    private val pause = Btn("ESC", KEY_ESCAPE)
    private val f3 = Btn("F3", KEY_F3)
    private val prev = Btn("<", 0, scroll = 1)
    private val next = Btn(">", 0, scroll = -1)
    private val buttons = listOf(jump, sneak, inv, pause, f3, prev, next)

    private var joyX = 0f
    private var joyY = 0f
    private var joyR = 0f
    private var joyDx = 0f
    private var joyDy = 0f
    private var joyPointer = -1
    private val joyKeys = BooleanArray(4) // W A S D

    private var lookPointer = -1
    private var lookLastX = 0f
    private var lookLastY = 0f
    private var lookStartX = 0f
    private var lookStartY = 0f
    private var lookStartTime = 0L
    private var lookMoved = false
    private var holdingLeft = false

    /** Game window pixels per screen pixel (1 = native; below 1 when the render resolution is reduced). */
    @Volatile
    var cursorScale = 1f

    private var cursorX = 0f
    private var cursorY = 0f

    private val btnPointers = HashMap<Int, Btn>()
    private val handler = Handler(Looper.getMainLooper())
    private val longPress = Runnable {
        if (lookPointer != -1 && !lookMoved && CallbackBridge.grabbing) {
            holdingLeft = true
            CallbackBridge.sendMouseButton(MOUSE_LEFT, true)
        }
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 255, 255, 255) }
    private val pressed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(140, 255, 255, 255) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(160, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }

    /** Set by the game thread once the JVM is about to start; touches are ignored before that. */
    @Volatile
    var gameControlsActive = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val u = min(w, h).toFloat()
        joyR = u * 0.16f
        joyX = w * 0.04f + joyR * 1.4f
        joyY = h - joyR * 1.8f
        val r = u * 0.085f
        text.textSize = r * 0.55f
        jump.apply { cx = w - r * 1.6f; cy = h - r * 3.6f; this.r = r }
        sneak.apply { cx = w - r * 1.6f; cy = h - r * 1.5f; this.r = r }
        inv.apply { cx = w - r * 4.0f; cy = h - r * 1.5f; this.r = r }
        pause.apply { cx = w * 0.5f; cy = r * 1.2f; this.r = r * 0.8f }
        f3.apply { cx = w * 0.5f - r * 2.2f; cy = r * 1.2f; this.r = r * 0.8f }
        prev.apply { cx = w - r * 4.0f; cy = r * 1.2f; this.r = r * 0.8f }
        next.apply { cx = w - r * 1.6f; cy = r * 1.2f; this.r = r * 0.8f }
        cursorX = w / 2f
        cursorY = h / 2f
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawCircle(joyX, joyY, joyR, fill)
        canvas.drawCircle(joyX, joyY, joyR, stroke)
        canvas.drawCircle(joyX + joyDx * joyR * 0.6f, joyY + joyDy * joyR * 0.6f, joyR * 0.4f, pressed)
        for (b in buttons) {
            canvas.drawCircle(b.cx, b.cy, b.r, if (b.down) pressed else fill)
            canvas.drawCircle(b.cx, b.cy, b.r, stroke)
            canvas.drawText(b.label, b.cx, b.cy + text.textSize * 0.35f, text)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (!gameControlsActive) return true
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                pointerDown(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) pointerMove(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                val i = e.actionIndex
                pointerUp(e.getPointerId(i), e.getX(i), e.getY(i))
            }
        }
        invalidate()
        return true
    }

    private fun pointerDown(id: Int, x: Float, y: Float) {
        val b = buttons.firstOrNull { hypot(x - it.cx, y - it.cy) <= it.r * 1.25f }
        if (b != null) {
            btnPointers[id] = b
            b.down = true
            if (b.scroll != 0) CallbackBridge.sendScroll(0.0, b.scroll.toDouble())
            else CallbackBridge.sendKey(b.key, 0, true, 0)
            return
        }
        if (joyPointer == -1 && hypot(x - joyX, y - joyY) <= joyR * 1.6f) {
            joyPointer = id
            updateJoystick(x, y)
            return
        }
        if (lookPointer == -1) {
            lookPointer = id
            lookLastX = x
            lookLastY = y
            lookStartX = x
            lookStartY = y
            lookStartTime = System.currentTimeMillis()
            lookMoved = false
            if (!CallbackBridge.grabbing) {
                cursorX = x * cursorScale
                cursorY = y * cursorScale
                CallbackBridge.sendCursorPos(cursorX, cursorY)
            }
            handler.postDelayed(longPress, LONG_PRESS_MS)
        }
    }

    private fun pointerMove(id: Int, x: Float, y: Float) {
        when (id) {
            joyPointer -> updateJoystick(x, y)
            lookPointer -> {
                if (hypot(x - lookStartX, y - lookStartY) > TAP_SLOP) lookMoved = true
                if (CallbackBridge.grabbing) {
                    cursorX += (x - lookLastX) * LOOK_SENSITIVITY
                    cursorY += (y - lookLastY) * LOOK_SENSITIVITY
                } else {
                    cursorX = x * cursorScale
                    cursorY = y * cursorScale
                }
                lookLastX = x
                lookLastY = y
                if (lookMoved || !CallbackBridge.grabbing) CallbackBridge.sendCursorPos(cursorX, cursorY)
            }
        }
    }

    private fun pointerUp(id: Int, x: Float, y: Float) {
        val b = btnPointers.remove(id)
        if (b != null) {
            b.down = false
            if (b.scroll == 0) CallbackBridge.sendKey(b.key, 0, false, 0)
            return
        }
        if (id == joyPointer) {
            joyPointer = -1
            joyDx = 0f
            joyDy = 0f
            applyJoystickKeys()
            return
        }
        if (id == lookPointer) {
            lookPointer = -1
            handler.removeCallbacks(longPress)
            if (holdingLeft) {
                holdingLeft = false
                CallbackBridge.sendMouseButton(MOUSE_LEFT, false)
            } else if (!lookMoved && System.currentTimeMillis() - lookStartTime < LONG_PRESS_MS) {
                // Tap: right click while playing (place/use), left click in menus.
                val button = if (CallbackBridge.grabbing) MOUSE_RIGHT else MOUSE_LEFT
                CallbackBridge.sendMouseButton(button, true)
                CallbackBridge.sendMouseButton(button, false)
            }
        }
    }

    private fun updateJoystick(x: Float, y: Float) {
        var dx = (x - joyX) / joyR
        var dy = (y - joyY) / joyR
        val len = hypot(dx, dy)
        if (len > 1f) {
            dx /= len
            dy /= len
        }
        joyDx = dx
        joyDy = dy
        applyJoystickKeys()
    }

    private fun applyJoystickKeys() {
        val want = booleanArrayOf(
            joyDy < -DEADZONE, // W
            joyDx < -DEADZONE, // A
            joyDy > DEADZONE, // S
            joyDx > DEADZONE, // D
        )
        val keys = intArrayOf(KEY_W, KEY_A, KEY_S, KEY_D)
        for (i in 0 until 4) {
            if (want[i] != joyKeys[i]) {
                joyKeys[i] = want[i]
                CallbackBridge.sendKey(keys[i], 0, want[i], 0)
            }
        }
    }

    companion object {
        const val KEY_W = 87
        const val KEY_A = 65
        const val KEY_S = 83
        const val KEY_D = 68
        const val KEY_E = 69
        const val KEY_SPACE = 32
        const val KEY_ESCAPE = 256
        const val KEY_F3 = 292
        const val KEY_LSHIFT = 340
        const val MOUSE_LEFT = 0
        const val MOUSE_RIGHT = 1
        private const val LONG_PRESS_MS = 350L
        private const val TAP_SLOP = 14f
        private const val LOOK_SENSITIVITY = 1.0f
        private const val DEADZONE = 0.3f

        @Suppress("unused")
        private fun unused(a: Float) = abs(a)
    }
}
