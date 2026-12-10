package com.osstudio.tahir.service

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.osstudio.tahir.MainActivity
import com.osstudio.tahir.model.BuildStatus
import com.osstudio.tahir.model.OrbSize
import com.osstudio.tahir.model.OrbStyle
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

object OsOrbStateBridge {
    @Volatile var projectName: String = "No Active Project"
    @Volatile var buildStatus: BuildStatus = BuildStatus.IDLE
    @Volatile var progressDetail: String = "Ready to build your next Android app"
    @Volatile var lastApkName: String = ""
    @Volatile var lastApkPath: String = ""
    @Volatile var buildStartedAtMs: Long = 0L
    @Volatile var isOrbRunning: Boolean = false
    @Volatile var orbStyle: OrbStyle = OrbStyle.CUTE_GHOST
    @Volatile var orbSize: OrbSize = OrbSize.MEDIUM
    @Volatile var lastAlertStatus: BuildStatus = BuildStatus.IDLE

    fun update(
        project: String? = null,
        status: BuildStatus? = null,
        detail: String? = null,
        apkName: String? = null,
        apkPath: String? = null
    ) {
        if (project != null) projectName = project
        if (status != null) {
            if (status == BuildStatus.PUSHING && buildStatus == BuildStatus.IDLE) {
                buildStartedAtMs = System.currentTimeMillis()
            } else if (status == BuildStatus.IDLE) {
                buildStartedAtMs = 0L
            }
            buildStatus = status
        }
        if (detail != null) progressDetail = detail
        if (apkName != null) lastApkName = apkName
        if (apkPath != null) lastApkPath = apkPath
    }
}

class OsFloatingOrbService : Service() {

    private lateinit var windowManager: WindowManager
    private var orbView: Os3DCuteOrbView? = null
    private var dismissZoneView: TextView? = null
    private var statusCardView: LinearLayout? = null
    private lateinit var orbParams: WindowManager.LayoutParams
    private val mainHandler = Handler(Looper.getMainLooper())
    private var refreshRunnable: Runnable? = null

    private var titleTv: TextView? = null
    private var badgeTv: TextView? = null
    private var detailTv: TextView? = null
    private var progressBar: ProgressBar? = null
    private var installBtn: TextView? = null
    private var stylePillTv: TextView? = null
    private var sizePillTv: TextView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        OsOrbStateBridge.isOrbRunning = true
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        attach3DCuteOrb()
        startLiveRefreshLoop()
    }

    private fun overlayType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun startForegroundNotification() {
        val channelId = "os_forge_orb_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "OS Studio Orb", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("OS Studio Orb Active")
            .setContentText("Tap floating 3D orb to view live build progress & install APK")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
        startForeground(7001, notification)
    }

    private fun attach3DCuteOrb() {
        val sizePx = dp(OsOrbStateBridge.orbSize.dpSize)
        orbParams = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(180)
        }

        val view = Os3DCuteOrbView(this)
        var initialX = 0
        var initialY = 0
        var downX = 0f
        var downY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            val screenW = resources.displayMetrics.widthPixels
            val screenH = resources.displayMetrics.heightPixels
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = orbParams.x
                    initialY = orbParams.y
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        if (!moved) showDismissZone()
                        moved = true
                    }
                    orbParams.x = (initialX + dx).coerceIn(0, screenW - orbParams.width)
                    orbParams.y = (initialY + dy).coerceIn(dp(24), screenH - orbParams.height - dp(20))
                    runCatching { windowManager.updateViewLayout(view, orbParams) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    hideDismissZone()
                    if (!moved) {
                        toggleStatusCard()
                    } else {
                        // Drag-to-dismiss if dropped near bottom center X zone
                        val centerX = orbParams.x + orbParams.width / 2
                        val bottomDist = screenH - (orbParams.y + orbParams.height)
                        if (bottomDist < dp(110) && abs(centerX - screenW / 2) < dp(90)) {
                            stopSelf()
                        } else {
                            // Smooth Edge Auto-Snap to nearest screen side!
                            val targetX = if (centerX < screenW / 2) dp(8) else screenW - orbParams.width - dp(8)
                            ValueAnimator.ofInt(orbParams.x, targetX).apply {
                                duration = 260L
                                interpolator = DecelerateInterpolator()
                                addUpdateListener { anim ->
                                    orbParams.x = anim.animatedValue as Int
                                    runCatching { windowManager.updateViewLayout(view, orbParams) }
                                }
                                start()
                            }
                        }
                    }
                    true
                }
                else -> false
            }
        }

        orbView = view
        runCatching { windowManager.addView(view, orbParams) }
    }

    private fun applyOrbSize() {
        val v = orbView ?: return
        val px = dp(OsOrbStateBridge.orbSize.dpSize)
        orbParams.width = px
        orbParams.height = px
        runCatching { windowManager.updateViewLayout(v, orbParams) }
    }

    private fun showDismissZone() {
        if (dismissZoneView != null) return
        val size = dp(58)
        val params = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(36)
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#CCF43F5E"))
            setStroke(dp(2), Color.WHITE)
        }
        val tv = TextView(this).apply {
            text = "X"
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.CENTER
            setTypeface(typeface, Typeface.BOLD)
            background = bg
        }
        dismissZoneView = tv
        runCatching { windowManager.addView(tv, params) }
    }

    private fun hideDismissZone() {
        dismissZoneView?.let { runCatching { windowManager.removeView(it) } }
        dismissZoneView = null
    }

    private fun pillDrawable(fillHex: String, strokeHex: String? = null, radiusDp: Int = 12): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
        }
    }

    private fun toggleStatusCard() {
        if (statusCardView != null) {
            removeStatusCard()
            return
        }

        val params = WindowManager.LayoutParams(
            dp(310),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }

        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#F50B111E"))
            cornerRadius = dp(22).toFloat()
            setStroke(dp(2), Color.parseColor("#06B6D4"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerTv = TextView(this).apply {
            text = "OS FORGE 3D MONITOR"
            setTextColor(Color.parseColor("#06B6D4"))
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeX = TextView(this).apply {
            text = "X"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener { removeStatusCard() }
        }
        headerRow.addView(headerTv)
        headerRow.addView(closeX)

        val title = TextView(this).apply {
            setTextColor(Color.parseColor("#F8FAFC"))
            textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(6), 0, dp(2))
        }
        val badge = TextView(this).apply {
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(6))
        }
        val detail = TextView(this).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 12f
            setPadding(0, 0, 0, dp(8))
        }
        val pBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8)).apply {
                bottomMargin = dp(10)
            }
        }

        // Direct 1-Tap Install APK button (visible when APK ready!)
        val directInstall = TextView(this).apply {
            text = "Install Ready APK"
            setTextColor(Color.parseColor("#041118"))
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = pillDrawable("#10B981", null, 12)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
            setOnClickListener {
                val apkFile = File(OsOrbStateBridge.lastApkPath)
                if (apkFile.exists()) {
                    removeStatusCard()
                    runCatching {
                        val uri = FileProvider.getUriForFile(this@OsFloatingOrbService, "${packageName}.fileprovider", apkFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        startActivity(intent)
                    }
                }
            }
        }

        // 3D Orb Style & Size Switcher Pills
        val controlsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
        val stylePill = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            gravity = Gravity.CENTER
            background = pillDrawable("#141F33", "#8B5CF6", 10)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener {
                val all = OrbStyle.entries
                OsOrbStateBridge.orbStyle = all[(all.indexOf(OsOrbStateBridge.orbStyle) + 1) % all.size]
                orbView?.invalidate()
                updateCardTexts()
            }
        }
        val sizePill = TextView(this).apply {
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 11f
            gravity = Gravity.CENTER
            background = pillDrawable("#141F33", "#06B6D4", 10)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                val all = OrbSize.entries
                OsOrbStateBridge.orbSize = all[(all.indexOf(OsOrbStateBridge.orbSize) + 1) % all.size]
                applyOrbSize()
                updateCardTexts()
            }
        }
        controlsRow.addView(stylePill)
        controlsRow.addView(sizePill)

        // Bottom Rounded Action Buttons
        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val hideBtn = TextView(this).apply {
            text = "Hide Orb"
            setTextColor(Color.parseColor("#F43F5E"))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = pillDrawable("#1F1220", "#F43F5E", 12)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }
            setOnClickListener { stopSelf() }
        }
        val openBtn = TextView(this).apply {
            text = "Open Studio"
            setTextColor(Color.parseColor("#041118"))
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = pillDrawable("#06B6D4", null, 12)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.3f)
            setOnClickListener {
                removeStatusCard()
                startActivity(Intent(this@OsFloatingOrbService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                })
            }
        }
        btnRow.addView(hideBtn)
        btnRow.addView(openBtn)

        titleTv = title
        badgeTv = badge
        detailTv = detail
        progressBar = pBar
        installBtn = directInstall
        stylePillTv = stylePill
        sizePillTv = sizePill

        card.addView(headerRow)
        card.addView(title)
        card.addView(badge)
        card.addView(detail)
        card.addView(pBar)
        card.addView(directInstall)
        card.addView(controlsRow)
        card.addView(btnRow)

        statusCardView = card
        updateCardTexts()
        runCatching { windowManager.addView(card, params) }
    }

    private fun updateCardTexts() {
        val status = OsOrbStateBridge.buildStatus
        val elapsedStr = if (OsOrbStateBridge.buildStartedAtMs > 0L && status != BuildStatus.IDLE && status != BuildStatus.SUCCESS && status != BuildStatus.FAILED) {
            val sec = ((System.currentTimeMillis() - OsOrbStateBridge.buildStartedAtMs) / 1000L).coerceAtLeast(0)
            " (${sec / 60}m ${sec % 60}s)"
        } else ""

        titleTv?.text = OsOrbStateBridge.projectName
        badgeTv?.text = "Status: ${status.label}$elapsedStr"
        badgeTv?.setTextColor(
            when (status) {
                BuildStatus.SUCCESS -> Color.parseColor("#10B981")
                BuildStatus.FAILED -> Color.parseColor("#F43F5E")
                BuildStatus.IDLE -> Color.parseColor("#94A3B8")
                else -> Color.parseColor("#06B6D4")
            }
        )
        detailTv?.text = OsOrbStateBridge.progressDetail
        progressBar?.progress = when (status) {
            BuildStatus.IDLE -> 0
            BuildStatus.PUSHING -> 30
            BuildStatus.BUILDING -> 68
            BuildStatus.DOWNLOADING -> 92
            BuildStatus.SUCCESS -> 100
            BuildStatus.FAILED -> 100
        }

        val apkExists = OsOrbStateBridge.lastApkPath.isNotBlank() && File(OsOrbStateBridge.lastApkPath).exists()
        installBtn?.visibility = if (apkExists) View.VISIBLE else View.GONE
        installBtn?.text = "Install ${OsOrbStateBridge.lastApkName.take(24)}"
        stylePillTv?.text = "3D: ${OsOrbStateBridge.orbStyle.label}"
        sizePillTv?.text = "Size: ${OsOrbStateBridge.orbSize.label}"
    }

    private fun triggerBuildAlertIfChanged() {
        val cur = OsOrbStateBridge.buildStatus
        if (cur != OsOrbStateBridge.lastAlertStatus && (cur == BuildStatus.SUCCESS || cur == BuildStatus.FAILED)) {
            OsOrbStateBridge.lastAlertStatus = cur
            runCatching {
                @Suppress("DEPRECATION")
                val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib?.vibrate(VibrationEffect.createOneShot(180, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vib?.vibrate(180)
                }
            }
        } else if (cur == BuildStatus.PUSHING) {
            OsOrbStateBridge.lastAlertStatus = cur
        }
    }

    private fun removeStatusCard() {
        statusCardView?.let { runCatching { windowManager.removeView(it) } }
        statusCardView = null
        titleTv = null
        badgeTv = null
        detailTv = null
        progressBar = null
        installBtn = null
        stylePillTv = null
        sizePillTv = null
    }

    private fun startLiveRefreshLoop() {
        val r = object : Runnable {
            override fun run() {
                triggerBuildAlertIfChanged()
                if (statusCardView != null) updateCardTexts()
                mainHandler.postDelayed(this, 1000L)
            }
        }
        refreshRunnable = r
        mainHandler.post(r)
    }

    override fun onDestroy() {
        OsOrbStateBridge.isOrbRunning = false
        refreshRunnable?.let { mainHandler.removeCallbacks(it) }
        hideDismissZone()
        removeStatusCard()
        orbView?.let {
            it.stopAnim()
            runCatching { windowManager.removeView(it) }
        }
        orbView = null
        super.onDestroy()
    }
}

/**
 * 3D-Shaded Animated Cute Ghost / 3D Neural Orb / 3D Pastel Jellyfish Floating View
 */
private class Os3DCuteOrbView(context: Context) : View(context) {
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, (Math.PI * 2.0).toFloat()).apply {
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
        start()
    }

    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val pEye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1020") }
    private val pSpark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val pBlush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#88FF7AB6") }

    fun stopAnim() = animator.cancel()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(cx, cy) * 0.82f
        val bobY = sin(phase.toDouble()).toFloat() * (r * 0.08f)
        val status = OsOrbStateBridge.buildStatus

        val auraColor = when (status) {
            BuildStatus.SUCCESS -> Color.parseColor("#10B981")
            BuildStatus.FAILED -> Color.parseColor("#F43F5E")
            BuildStatus.IDLE -> Color.parseColor("#06B6D4")
            else -> Color.parseColor("#8B5CF6")
        }

        // Soft 3D outer glow aura
        pFill.shader = RadialGradient(cx, cy, r * 1.18f, Color.argb(95, Color.red(auraColor), Color.green(auraColor), Color.blue(auraColor)), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r * 1.18f, pFill)

        when (OsOrbStateBridge.orbStyle) {
            OrbStyle.CUTE_GHOST -> draw3DCuteGhost(canvas, cx, cy + bobY, r, auraColor)
            OrbStyle.NEURAL_ORB -> draw3DNeuralOrb(canvas, cx, cy, r, auraColor)
            OrbStyle.PASTEL_JELLYFISH -> draw3DJellyfish(canvas, cx, cy + bobY, r, auraColor)
        }

        // Rotating live build ring when building
        if (status == BuildStatus.PUSHING || status == BuildStatus.BUILDING || status == BuildStatus.DOWNLOADING) {
            pStroke.color = auraColor
            pStroke.strokeWidth = r * 0.10f
            val deg = (phase / (Math.PI * 2.0) * 360.0).toFloat()
            canvas.save()
            canvas.rotate(deg, cx, cy)
            canvas.drawArc(RectF(cx - r * 1.05f, cy - r * 1.05f, cx + r * 1.05f, cy + r * 1.05f), 0f, 220f, false, pStroke)
            canvas.restore()
        }
    }

    private fun draw3DCuteGhost(canvas: Canvas, cx: Float, cy: Float, r: Float, auraColor: Int) {
        val gW = r * 0.78f
        val topY = cy - r * 0.72f
        val botY = cy + r * 0.68f
        val wave = sin((phase * 2f).toDouble()).toFloat() * (r * 0.09f)

        val path = Path().apply {
            moveTo(cx - gW, cy)
            cubicTo(cx - gW, topY - r * 0.15f, cx + gW, topY - r * 0.15f, cx + gW, cy)
            lineTo(cx + gW, botY)
            quadTo(cx + gW * 0.65f, botY + r * 0.18f + wave, cx + gW * 0.32f, botY - r * 0.04f)
            quadTo(cx, botY + r * 0.22f - wave, cx - gW * 0.32f, botY - r * 0.04f)
            quadTo(cx - gW * 0.65f, botY + r * 0.18f + wave, cx - gW, botY)
            close()
        }

        // 3D glossy translucent ghost shading
        pFill.shader = RadialGradient(
            cx - gW * 0.35f, cy - r * 0.35f, r * 1.5f,
            intArrayOf(Color.WHITE, Color.parseColor("#E0F7FF"), Color.argb(230, Color.red(auraColor), Color.green(auraColor), Color.blue(auraColor))),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(path, pFill)

        // Cute blinking 3D eyes with specular sparkle
        val blink = sin((phase * 0.5f).toDouble()).toFloat() > 0.96f
        val eyeY = cy - r * 0.10f
        val eyeDx = gW * 0.34f
        val eyeR = r * 0.15f
        if (blink) {
            pStroke.color = Color.parseColor("#0B1020")
            pStroke.strokeWidth = r * 0.08f
            canvas.drawLine(cx - eyeDx - eyeR, eyeY, cx - eyeDx + eyeR, eyeY, pStroke)
            canvas.drawLine(cx + eyeDx - eyeR, eyeY, cx + eyeDx + eyeR, eyeY, pStroke)
        } else {
            canvas.drawCircle(cx - eyeDx, eyeY, eyeR, pEye)
            canvas.drawCircle(cx + eyeDx, eyeY, eyeR, pEye)
            canvas.drawCircle(cx - eyeDx - eyeR * 0.3f, eyeY - eyeR * 0.3f, eyeR * 0.35f, pSpark)
            canvas.drawCircle(cx + eyeDx - eyeR * 0.3f, eyeY - eyeR * 0.3f, eyeR * 0.35f, pSpark)
        }

        // Cute pink rosy cheeks
        canvas.drawOval(RectF(cx - eyeDx - eyeR * 1.2f, eyeY + eyeR * 0.9f, cx - eyeDx + eyeR * 0.4f, eyeY + eyeR * 1.7f), pBlush)
        canvas.drawOval(RectF(cx + eyeDx - eyeR * 0.4f, eyeY + eyeR * 0.9f, cx + eyeDx + eyeR * 1.2f, eyeY + eyeR * 1.7f), pBlush)

        // Cute tiny smile
        pStroke.color = Color.parseColor("#0B1020")
        pStroke.strokeWidth = r * 0.06f
        canvas.drawArc(RectF(cx - r * 0.14f, eyeY + eyeR * 0.6f, cx + r * 0.14f, eyeY + eyeR * 1.8f), 20f, 140f, false, pStroke)
    }

    private fun draw3DNeuralOrb(canvas: Canvas, cx: Float, cy: Float, r: Float, auraColor: Int) {
        pFill.shader = RadialGradient(
            cx - r * 0.3f, cy - r * 0.3f, r * 1.3f,
            intArrayOf(Color.WHITE, auraColor, Color.parseColor("#1E1B4B")),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, r * 0.84f, pFill)

        pStroke.color = Color.argb(190, 255, 255, 255)
        pStroke.strokeWidth = r * 0.06f
        val deg = (phase / (Math.PI * 2.0) * 360.0).toFloat()
        canvas.save()
        canvas.rotate(deg, cx, cy)
        canvas.drawOval(RectF(cx - r * 0.78f, cy - r * 0.32f, cx + r * 0.78f, cy + r * 0.32f), pStroke)
        canvas.rotate(60f, cx, cy)
        canvas.drawOval(RectF(cx - r * 0.78f, cy - r * 0.32f, cx + r * 0.78f, cy + r * 0.32f), pStroke)
        canvas.restore()
    }

    private fun draw3DJellyfish(canvas: Canvas, cx: Float, cy: Float, r: Float, auraColor: Int) {
        val bellRect = RectF(cx - r * 0.76f, cy - r * 0.75f, cx + r * 0.76f, cy + r * 0.30f)
        pFill.shader = RadialGradient(
            cx - r * 0.25f, cy - r * 0.45f, r * 1.2f,
            intArrayOf(Color.parseColor("#FFF0F8"), Color.parseColor("#F472B6"), auraColor),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawArc(bellRect, 180f, 180f, true, pFill)

        // Flowing translucent tentacles
        pStroke.strokeWidth = r * 0.08f
        pStroke.color = Color.parseColor("#CCF472B6")
        for (i in -2..2) {
            val sx = cx + i * (r * 0.25f)
            val sway = sin((phase + i * 0.7f).toDouble()).toFloat() * (r * 0.16f)
            val tPath = Path().apply {
                moveTo(sx, cy - r * 0.18f)
                quadTo(sx + sway, cy + r * 0.30f, sx - sway * 0.7f, cy + r * 0.75f)
            }
            canvas.drawPath(tPath, pStroke)
        }
        // Cute eyes on bell
        canvas.drawCircle(cx - r * 0.22f, cy - r * 0.32f, r * 0.09f, pEye)
        canvas.drawCircle(cx + r * 0.22f, cy - r * 0.32f, r * 0.09f, pEye)
        canvas.drawCircle(cx - r * 0.25f, cy - r * 0.35f, r * 0.03f, pSpark)
        canvas.drawCircle(cx + r * 0.19f, cy - r * 0.35f, r * 0.03f, pSpark)
    }
}
