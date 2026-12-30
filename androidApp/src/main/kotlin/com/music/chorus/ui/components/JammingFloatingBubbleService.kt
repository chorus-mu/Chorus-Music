@file:Suppress("IGNORED_RETURN_VALUE", "RETURN_VALUE_NOT_USED", "UNUSED_RESULT")

package pushkar.chorus.music.ui.components

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.music.chorus.sync.ChorusSyncManager
import pushkar.chorus.music.MainActivity
import kotlin.math.hypot

/**
 * Background-only Android Bubbles / Google Messages-style floating chat bubble.
 * - Never displayed while Chorus is in the foreground (stopped automatically on resume).
 * - Single seamless circular avatar (no outer ring) + bottom-right miniature "C" badge + unread dot.
 * - Tap -> moves to top-right slot and opens a compact floating window (272dp x 196dp) with zero fade.
 * - Drag down -> reveals bottom-center "X" dismiss target; drop on "X" to dismiss, else snap to edge.
 */
class JammingFloatingBubbleService : Service() {
    companion object {
        private const val EXTRA_ROOM_NAME = "room_name"
        private const val EXTRA_LAST_SENDER = "last_sender"
        private const val EXTRA_LAST_MESSAGE = "last_message"
        private const val EXTRA_UNREAD = "unread"
        private const val EXTRA_PRIMARY = "primary_color"
        private const val EXTRA_SECONDARY = "secondary_color"
        private const val EXTRA_SURFACE = "surface_color"

        fun showOrUpdate(
            context: Context,
            roomName: String,
            lastSender: String,
            lastMessage: String,
            unreadCount: Int,
            primaryColor: Int = Color.parseColor("#7C4DFF"),
            secondaryColor: Int = Color.parseColor("#00BCD4"),
            surfaceColor: Int = Color.parseColor("#1C1F2E"),
        ) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, JammingFloatingBubbleService::class.java).apply {
                putExtra(EXTRA_ROOM_NAME, roomName)
                putExtra(EXTRA_LAST_SENDER, lastSender)
                putExtra(EXTRA_LAST_MESSAGE, lastMessage)
                putExtra(EXTRA_UNREAD, unreadCount)
                putExtra(EXTRA_PRIMARY, primaryColor)
                putExtra(EXTRA_SECONDARY, secondaryColor)
                putExtra(EXTRA_SURFACE, surfaceColor)
            }
            runCatching { context.startService(intent) }
        }

        fun dismiss(context: Context) {
            runCatching { context.stopService(Intent(context, JammingFloatingBubbleService::class.java)) }
        }
    }

    private lateinit var wm: WindowManager
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var dismissView: View? = null
    private var cardView: View? = null

    private var roomName: String = "Jam Room"
    private var lastSender: String = ""
    private var lastMessage: String = ""
    private var unreadCount: Int = 1
    private var primaryColor: Int = Color.parseColor("#7C4DFF")
    private var secondaryColor: Int = Color.parseColor("#00BCD4")
    private var surfaceColor: Int = Color.parseColor("#1C1F2E")
    private var isExpanded = false
    private var savedBubbleX = 0
    private var savedBubbleY = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        intent?.let {
            roomName = it.getStringExtra(EXTRA_ROOM_NAME)?.takeIf { s -> s.isNotBlank() } ?: roomName
            lastSender = it.getStringExtra(EXTRA_LAST_SENDER) ?: lastSender
            lastMessage = it.getStringExtra(EXTRA_LAST_MESSAGE) ?: lastMessage
            unreadCount = it.getIntExtra(EXTRA_UNREAD, unreadCount).coerceAtLeast(1)
            primaryColor = it.getIntExtra(EXTRA_PRIMARY, primaryColor)
            secondaryColor = it.getIntExtra(EXTRA_SECONDARY, secondaryColor)
            surfaceColor = it.getIntExtra(EXTRA_SURFACE, surfaceColor)
        }
        if (bubbleView == null) {
            createOverlay()
        } else {
            refreshContent()
        }
        return START_NOT_STICKY
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "JM"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0][0]}${parts[1][0]}".uppercase()
        }
    }

    private fun createOverlay() {
        val metrics = resources.displayMetrics
        val sizePx = dp(52)

        // 1. Bottom-center X dismiss target (hidden until dragging)
        val dismissText = TextView(this).apply {
            text = "✕"
            setTextColor(Color.WHITE)
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(190, 20, 22, 30))
                setStroke(dp(2), Color.argb(160, 255, 255, 255))
            }
            scaleX = 0f
            scaleY = 0f
        }
        val dismissParams = WindowManager.LayoutParams(
            dp(52),
            dp(52),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(42)
        }
        dismissView = dismissText
        runCatching { wm.addView(dismissText, dismissParams) }

        // 2. Single seamless circular avatar bubble (no outer ring) + mini "C" badge + unread dot
        val container = FrameLayout(this)
        val avatar = TextView(this).apply {
            tag = "avatar"
            text = initials(roomName)
            setTextColor(Color.WHITE)
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            elevation = dp(8).toFloat()
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(primaryColor, secondaryColor),
            ).apply { shape = GradientDrawable.OVAL }
        }
        container.addView(avatar, FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER))

        val badge = TextView(this).apply {
            text = "C"
            setTextColor(Color.WHITE)
            textSize = 9f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#0F121A"))
                setStroke(dp(1), Color.argb(90, 255, 255, 255))
            }
        }
        container.addView(badge, FrameLayout.LayoutParams(dp(16), dp(16), Gravity.BOTTOM or Gravity.END))

        val dot = View(this).apply {
            tag = "dot"
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#38BDF8"))
                setStroke(dp(2), Color.parseColor("#11131A"))
            }
        }
        container.addView(dot, FrameLayout.LayoutParams(dp(12), dp(12), Gravity.TOP or Gravity.START))

        val params = WindowManager.LayoutParams(
            sizePx + dp(4),
            sizePx + dp(4),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - sizePx - dp(10)
            y = (metrics.heightPixels / 2) - (sizePx / 2)
        }
        bubbleParams = params
        bubbleView = container

        var startX = 0f
        var startY = 0f
        var origX = 0
        var origY = 0
        var moved = false

        container.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = ev.rawX
                    startY = ev.rawY
                    origX = params.x
                    origY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (isExpanded) return@setOnTouchListener true
                    val dx = ev.rawX - startX
                    val dy = ev.rawY - startY
                    if (!moved && hypot(dx.toDouble(), dy.toDouble()) > dp(6)) {
                        moved = true
                        dismissView?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(160)?.start()
                    }
                    if (moved) {
                        params.x = (origX + dx.toInt()).coerceIn(0, metrics.widthPixels - params.width)
                        params.y = (origY + dy.toInt()).coerceIn(dp(28), metrics.heightPixels - params.height)
                        runCatching { wm.updateViewLayout(container, params) }
                        val nearDismiss = isOverDismiss(params.x + params.width / 2f, params.y + params.height / 2f)
                        dismissView?.animate()?.scaleX(if (nearDismiss) 1.2f else 1f)?.scaleY(if (nearDismiss) 1.2f else 1f)?.setDuration(100)?.start()
                        (dismissView?.background as? GradientDrawable)?.setColor(
                            if (nearDismiss) Color.argb(235, 239, 68, 68) else Color.argb(190, 20, 22, 30),
                        )
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    dismissView?.animate()?.scaleX(0f)?.scaleY(0f)?.setDuration(140)?.start()
                    if (!moved) {
                        toggleExpanded()
                    } else if (isOverDismiss(params.x + params.width / 2f, params.y + params.height / 2f)) {
                        stopSelf()
                    } else {
                        val centerX = params.x + params.width / 2
                        params.x = if (centerX > metrics.widthPixels / 2) metrics.widthPixels - params.width - dp(6) else dp(6)
                        runCatching { wm.updateViewLayout(container, params) }
                    }
                    true
                }
                else -> false
            }
        }
        runCatching { wm.addView(container, params) }
    }

    private fun isOverDismiss(cx: Float, cy: Float): Boolean {
        val metrics = resources.displayMetrics
        val targetX = metrics.widthPixels / 2f
        val targetY = metrics.heightPixels - dp(68).toFloat()
        return hypot((cx - targetX).toDouble(), (cy - targetY).toDouble()) < dp(56)
    }

    private fun toggleExpanded() {
        val params = bubbleParams ?: return
        val bv = bubbleView ?: return
        val metrics = resources.displayMetrics
        if (!isExpanded) {
            isExpanded = true
            savedBubbleX = params.x
            savedBubbleY = params.y
            params.x = metrics.widthPixels - params.width - dp(12)
            params.y = dp(48)
            runCatching { wm.updateViewLayout(bv, params) }
            bv.findViewWithTag<View>("dot")?.visibility = View.GONE
            showCompactCard()
        } else {
            collapseCard()
        }
    }

    private fun showCompactCard() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            elevation = dp(12).toFloat()
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(surfaceColor)
                setStroke(dp(1), Color.argb(45, 255, 255, 255))
            }
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = roomName
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val openBtn = TextView(this).apply {
            text = "Open"
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.argb(40, 255, 255, 255))
            }
            setOnClickListener {
                val launch = Intent(this@JammingFloatingBubbleService, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra("open_jamming", true)
                }
                startActivity(launch)
                stopSelf()
            }
        }
        header.addView(title)
        header.addView(openBtn)
        root.addView(header)

        val msgView = TextView(this).apply {
            tag = "msg"
            text = if (lastSender.isNotBlank()) "$lastSender: $lastMessage" else lastMessage.ifBlank { "Live room chat" }
            setTextColor(Color.argb(230, 255, 255, 255))
            textSize = 13f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.argb(28, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = dp(8)
                bottomMargin = dp(8)
            }
        }
        root.addView(msgView)

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val input = EditText(this).apply {
            hint = "Message…"
            setHintTextColor(Color.argb(120, 255, 255, 255))
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(999).toFloat()
                setColor(Color.argb(30, 255, 255, 255))
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val send = TextView(this).apply {
            text = "↑"
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(primaryColor)
            }
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginStart = dp(6) }
            setOnClickListener {
                val txt = input.text?.toString()?.trim().orEmpty()
                if (txt.isNotEmpty()) {
                    ChorusSyncManager.lt.sendChat(txt)
                    input.setText("")
                    collapseCard()
                }
            }
        }
        inputRow.addView(input)
        inputRow.addView(send)
        root.addView(inputRow)

        val cardParams = WindowManager.LayoutParams(
            dp(272),
            dp(196),
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = dp(12)
            y = dp(108)
        }
        root.setOnTouchListener { _, ev ->
            if (ev.action == MotionEvent.ACTION_OUTSIDE) {
                collapseCard()
                true
            } else {
                false
            }
        }

        // Zero-fade elastic spring reveal from the top-right bubble
        root.pivotX = dp(248).toFloat()
        root.pivotY = 0f
        root.scaleX = 0.08f
        root.scaleY = 0.08f
        cardView = root
        runCatching { wm.addView(root, cardParams) }
        root.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(1.0f)).start()
    }

    private fun collapseCard() {
        isExpanded = false
        cardView?.let { cv ->
            runCatching { wm.removeView(cv) }
            cardView = null
        }
        val params = bubbleParams ?: return
        val bv = bubbleView ?: return
        params.x = savedBubbleX
        params.y = savedBubbleY
        runCatching { wm.updateViewLayout(bv, params) }
    }

    private fun refreshContent() {
        bubbleView?.findViewWithTag<TextView>("avatar")?.text = initials(roomName)
        if (!isExpanded) {
            bubbleView?.findViewWithTag<View>("dot")?.visibility = if (unreadCount > 0) View.VISIBLE else View.GONE
        }
        cardView?.findViewWithTag<TextView>("msg")?.text =
            if (lastSender.isNotBlank()) "$lastSender: $lastMessage" else lastMessage.ifBlank { "Live room chat" }
    }

    override fun onDestroy() {
        cardView?.let { runCatching { wm.removeView(it) } }
        bubbleView?.let { runCatching { wm.removeView(it) } }
        dismissView?.let { runCatching { wm.removeView(it) } }
        cardView = null
        bubbleView = null
        dismissView = null
        super.onDestroy()
    }
}
