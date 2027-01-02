package com.kkabi.seoul2033helper.floating

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kkabi.seoul2033helper.MainActivity
import com.kkabi.seoul2033helper.R
import com.kkabi.seoul2033helper.data.Chance
import com.kkabi.seoul2033helper.data.Choice
import com.kkabi.seoul2033helper.data.CommunityData
import com.kkabi.seoul2033helper.data.CommunityRepository
import com.kkabi.seoul2033helper.data.ConflictEntry
import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.data.EventRepository
import com.kkabi.seoul2033helper.data.GuideDoc
import com.kkabi.seoul2033helper.data.NamuEncounter
import com.kkabi.seoul2033helper.data.Requirement
import com.kkabi.seoul2033helper.data.SeoreEncounter
import com.kkabi.seoul2033helper.records.EstimateCalculator
import com.kkabi.seoul2033helper.records.RecordStore
import com.kkabi.seoul2033helper.records.WeightedEstimate
import com.kkabi.seoul2033helper.records.formatPercent
import com.kkabi.seoul2033helper.records.formatPercentOrNone
import com.kkabi.seoul2033helper.search.CommunityHit
import com.kkabi.seoul2033helper.search.CommunityIndex
import com.kkabi.seoul2033helper.search.SearchIndex
import com.kkabi.seoul2033helper.storage.AppPrefKeys
import com.kkabi.seoul2033helper.storage.SharedPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 수동 플로팅 참고창 (v4 필수 4가지).
 * 1) 드래그 가능한 버블 2) 미니 사건 검색 3) 선택지 요약(필요 조건·확률 구분·결과 요약·출처) 4) 닫기(알림바 중지 액션 포함)
 *
 * 안전 규칙:
 * - 게임 화면을 읽거나 분석하지 않는다(OCR·MediaProjection·AccessibilityService 없음). 자동 클릭·자동 입력 없음.
 * - 권한은 SYSTEM_ALERT_WINDOW 단독 + Android 14+ specialUse 포그라운드 서비스 최소 구성.
 * - 기본값 OFF. 앱/기기 재시작 뒤 자동 시작 없음(START_NOT_STICKY, BOOT 리시버 없음, enabled 상태 저장 없음).
 * - 창의 실제 bounds 는 버블 또는 카드 크기에만 둔다(전체화면 투명 오버레이·scrim 없음).
 * - 기본 FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL, 검색 입력 시에만 잠시 포커스 해제 후 즉시 복원.
 * - 종료/권한 회수 시 WindowManager.removeViewImmediate 로 안전 해제(중복 add/remove·Window leak 방지).
 */
class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private val state = OverlaySessionState()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var foregroundStarted = false
    private var recordStore: RecordStore? = null
    private var searchIndex: SearchIndex = SearchIndex(emptyList())
    private var communityIndex: CommunityIndex = CommunityIndex(CommunityData.EMPTY)
    private var events: List<EventFile> = emptyList()
    private var currentQuery: String = ""

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var bubbleAdded = false

    private var cardView: View? = null
    private var cardParams: WindowManager.LayoutParams? = null
    private var cardAdded = false
    private var searchEdit: EditText? = null
    private var resultsContainer: LinearLayout? = null
    private var summaryContainer: LinearLayout? = null

    /** API 26~29 전용 레이아웃 변화 리스너(키보드 자체 숨김 버튼 대응). 중복 등록 방지를 위해 보관한다. */
    private var imeLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var imeLayoutListenerHost: View? = null

    /** 마지막으로 저장/복원된 버블 위치 비율. 회전·해상도 변경 때 이 비율로 다시 배치한다. */
    private var bubbleRatioX: Float = Float.NaN
    private var bubbleRatioY: Float = Float.NaN

    /** 키보드가 없을 때 카드가 있어야 할 기준 y 좌표(px). IME 인셋이 오면 이 값에서 위로 올린다. */
    private var cardBaseY: Int = 0
    /** 현재 적용 중인 IME(키보드) 높이(px). 0이면 표시 안 됨. */
    private var imeHeightPx: Int = 0

    private val dp: (Int) -> Int = { value ->
        (value * resources.displayMetrics.density).toInt()
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return when (intent?.action) {
            OverlayConfig.ACTION_STOP -> {
                stopOverlay()
                OverlayConfig.START_MODE
            }
            else -> handleStart()
        }
    }

    private fun handleStart(): Int {
        // startForegroundService 로 시작됐을 수 있으므로 먼저 포그라운드로 전환한다(5초 규칙 위반 크래시 방지).
        startForegroundCompat()

        if (!Settings.canDrawOverlays(this)) {
            // 권한 미허용/회수: 크래시 없이 조용히 중지. 안내는 앱 화면(설정/진단)이 담당한다.
            stopOverlay()
            return OverlayConfig.START_MODE
        }
        if (isRunning || state.running) {
            // 중복 시작 방지 — 이미 떠 있는 버블/카드를 다시 만들지 않는다.
            return OverlayConfig.START_MODE
        }
        if (!state.tryStart(true)) {
            stopOverlay()
            return OverlayConfig.START_MODE
        }
        isRunning = true
        buildAndShowOverlay()
        return OverlayConfig.START_MODE
    }

    // ---------------------------------------------------------------------
    // 알림 / 포그라운드
    // ---------------------------------------------------------------------

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            OverlayConfig.CHANNEL_ID,
            "플로팅 참고창",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "수동 플로팅 참고창이 켜져 있는 동안 표시되는 알림(중지 액션 포함)"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FloatingOverlayService::class.java).setAction(OverlayConfig.ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, OverlayConfig.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_overlay)
            .setContentTitle("서울 2033 참고창")
            .setContentText("수동 참고창이 켜져 있습니다 · 끄려면 '중지'")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "중지", stopPending)
            .build()
    }

    private fun startForegroundCompat() {
        if (foregroundStarted) return
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, OverlayConfig.NOTIFICATION_ID, buildNotification(), type)
            foregroundStarted = true
        } catch (e: Exception) {
            // 필수 선언 누락·플랫폼 거부 등 — 크래시 대신 안전 종료.
            stopSelf()
        }
    }

    // ---------------------------------------------------------------------
    // 오버레이 구성
    // ---------------------------------------------------------------------

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun bottomInsetHeight(): Int = dp(16)

    /**
     * API 26~29 에서 쓰는 실제 내비게이션 바 높이. 시스템 dimen 을 읽고, 없으면 3버튼 기본값(48dp)으로 둔다.
     * 고정 dp(16) 대신 이 값을 써야 키보드가 없을 때 보이는 영역 축소분을 IME 로 오인하지 않는다.
     */
    private fun navigationBarHeight(): Int {
        return try {
            val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id) else dp(48)
        } catch (e: Exception) {
            dp(48)
        }
    }

    private data class ScreenMetrics(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int,
        val leftInset: Int = 0,
        val rightInset: Int = 0
    )

    /**
     * 현재 디스플레이의 사용 가능 크기와 시스템 인셋(상태바·컷아웃·내비게이션바).
     * API 30+ 는 WindowMetrics 인셋을 쓰고, 실패하거나 하위 버전은 displayMetrics + dimen 으로 폴백한다.
     */
    private fun screenMetrics(): ScreenMetrics {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = windowManager.currentWindowMetrics
                val bounds = wm.bounds
                val insets = wm.windowInsets
                val systemInsets = insets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()
                )
                val navBottom = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars()).bottom
                ScreenMetrics(
                    width = bounds.width(),
                    height = bounds.height(),
                    topInset = maxOf(systemInsets.top, statusBarHeight()),
                    bottomInset = maxOf(bottomInsetHeight(), navBottom),
                    // 가로 화면 좌우 컷아웃(카메라 홀)도 제외한다.
                    leftInset = systemInsets.left,
                    rightInset = systemInsets.right
                )
            } else {
                val metrics = resources.displayMetrics
                val (cutoutLeft, cutoutRight) = legacyCutoutInsets()
                // 내비게이션 바 높이를 실제 값으로 반영한다(제스처 ~24dp, 3버튼 ~48dp).
                // 키보드 없음/있음 판정과 카드 이동이 내비바 높이를 IME 로 오인하거나 중복 가산하지 않게 한다.
                val navBottom = maxOf(bottomInsetHeight(), navigationBarHeight())
                ScreenMetrics(
                    metrics.widthPixels, metrics.heightPixels, statusBarHeight(), navBottom,
                    leftInset = cutoutLeft, rightInset = cutoutRight
                )
            }
        } catch (e: Exception) {
            val metrics = resources.displayMetrics
            ScreenMetrics(
                metrics.widthPixels, metrics.heightPixels, statusBarHeight(),
                maxOf(bottomInsetHeight(), navigationBarHeight())
            )
        }
    }

    /**
     * API 26~29 가로 컷아웃 좌우 인셋. DisplayCutout 은 API 28 부터 있어 28~29 만 읽고,
     * 26~27 은 컷아웃 API 자체가 없어 0으로 둔다(알려진 한계).
     */
    private fun legacyCutoutInsets(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return 0 to 0
        return try {
            @Suppress("DEPRECATION")
            val cutout = windowManager.defaultDisplay?.cutout
            (cutout?.safeInsetLeft ?: 0) to (cutout?.safeInsetRight ?: 0)
        } catch (e: Exception) {
            0 to 0
        }
    }

    private fun newOverlayParams(width: Int, height: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            OverlayConfig.BASE_FLAGS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun buildAndShowOverlay() {
        recordStore = RecordStore(SharedPreferencesStore(applicationContext))
        val prefs = getSharedPreferences(OverlayConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val size = dp(56)
        val metrics = screenMetrics()
        val defaultX = dp(OverlayConfig.DEFAULT_POS_X_DP)
        val defaultY = dp(OverlayConfig.DEFAULT_POS_Y_DP)
        // 위치는 사용 가능 영역 대비 비율로만 저장·복원한다. 레거시 px 키만 있거나 값이 비정상이면 기본 위치로 폴백한다.
        val savedRx = safeGetFloat(prefs, OverlayConfig.KEY_POS_X_RATIO)
        val savedRy = safeGetFloat(prefs, OverlayConfig.KEY_POS_Y_RATIO)
        val (x, y) = OverlayConfig.restorePosition(
            savedRx, savedRy, size, size,
            metrics.width, metrics.height, metrics.topInset, metrics.bottomInset,
            defaultX, defaultY, metrics.leftInset, metrics.rightInset
        )
        val (rx, ry) = OverlayConfig.positionToRatio(
            x, y, size, size,
            metrics.width, metrics.height, metrics.topInset, metrics.bottomInset, metrics.leftInset, metrics.rightInset
        )
        bubbleRatioX = rx
        bubbleRatioY = ry
        val params = newOverlayParams(size, size).apply {
            this.x = x
            this.y = y
        }
        val bubble = buildBubbleView()
        bubbleView = bubble
        bubbleParams = params
        bubbleAdded = addWindowSafe(bubble, params)
        if (!bubbleAdded) {
            stopOverlay()
            return
        }

        scope.launch {
            val (report, communityData) = withContext(Dispatchers.IO) {
                EventRepository(applicationContext).loadFromAssets() to
                    CommunityRepository(applicationContext).loadFromAssets()
            }
            events = report.loaded
            searchIndex = SearchIndex(report.loaded)
            communityIndex = CommunityIndex(communityData)
            if (state.expanded) renderResults(currentQuery)
        }
    }

    private fun addWindowSafe(view: View, params: WindowManager.LayoutParams): Boolean {
        return try {
            windowManager.addView(view, params)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun updateWindowSafe(view: View, params: WindowManager.LayoutParams) {
        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            // 이미 제거된 뷰 등 — 무시
        }
    }

    private fun buildBubbleView(): View {
        val size = dp(56)
        val bubble = TextView(this).apply {
            text = "33"
            setTextColor(0xFFFFFFFF.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFFFF6B35.toInt())
                setStroke(dp(2), 0xFFFFFFFF.toInt())
            }
            elevation = dp(6).toFloat()
            contentDescription = "서울 2033 참고창 버블. 탭하면 카드 열기/접기, 드래그하면 이동"
            minimumWidth = size
            minimumHeight = size
        }
        bubble.setOnTouchListener(BubbleTouchListener())
        return bubble
    }

    private fun screenBoundsFor(view: View): Pair<Int, Int> {
        val width = when {
            view.width > 0 -> view.width
            view.measuredWidth > 0 -> view.measuredWidth
            (view.layoutParams?.width ?: 0) > 0 -> view.layoutParams?.width ?: dp(56)
            else -> dp(56)
        }
        val height = when {
            view.height > 0 -> view.height
            view.measuredHeight > 0 -> view.measuredHeight
            (view.layoutParams?.height ?: 0) > 0 -> view.layoutParams?.height ?: dp(56)
            else -> dp(56)
        }
        return width to height
    }

    private fun clampFor(view: View, x: Int, y: Int): Pair<Int, Int> {
        val metrics = screenMetrics()
        val (vw, vh) = screenBoundsFor(view)
        return OverlayConfig.clampPosition(
            x, y, vw, vh,
            metrics.width, metrics.height,
            metrics.topInset, metrics.bottomInset, metrics.leftInset, metrics.rightInset
        )
    }

    /** SharedPreferences 에서 Float 를 읽는다. 키가 없거나 타입이 다르면 null(폴백). */
    private fun safeGetFloat(prefs: android.content.SharedPreferences, key: String): Float? {
        return try {
            if (!prefs.contains(key)) null else prefs.getFloat(key, Float.NaN).takeUnless { it.isNaN() }
        } catch (e: ClassCastException) {
            null
        }
    }

    private inner class BubbleTouchListener : View.OnTouchListener {
        private var downRawX = 0f
        private var downRawY = 0f
        private var startX = 0
        private var startY = 0
        private var moved = false
        private val touchSlop = ViewConfiguration.get(this@FloatingOverlayService).scaledTouchSlop

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = bubbleParams?.x ?: 0
                    startY = bubbleParams?.y ?: 0
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!moved && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) moved = true
                    if (moved) {
                        val params = bubbleParams ?: return true
                        val (cx, cy) = clampFor(v, (startX + dx).toInt(), (startY + dy).toInt())
                        if (params.x != cx || params.y != cy) {
                            params.x = cx
                            params.y = cy
                            updateWindowSafe(v, params)
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        toggleCard()
                    } else {
                        saveBubblePosition()
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (moved) saveBubblePosition()
                    return true
                }
            }
            return false
        }
    }

    private fun saveBubblePosition() {
        val view = bubbleView ?: return
        val params = bubbleParams ?: return
        val metrics = screenMetrics()
        val (vw, vh) = screenBoundsFor(view)
        val (rx, ry) = OverlayConfig.positionToRatio(
            params.x, params.y, vw, vh,
            metrics.width, metrics.height, metrics.topInset, metrics.bottomInset, metrics.leftInset, metrics.rightInset
        )
        bubbleRatioX = rx
        bubbleRatioY = ry
        getSharedPreferences(OverlayConfig.PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putFloat(OverlayConfig.KEY_POS_X_RATIO, rx)
            .putFloat(OverlayConfig.KEY_POS_Y_RATIO, ry)
            .remove(OverlayConfig.LEGACY_KEY_POS_X)
            .remove(OverlayConfig.LEGACY_KEY_POS_Y)
            .apply()
    }

    // ---------------------------------------------------------------------
    // 카드(미니 검색 + 선택지 요약)
    // ---------------------------------------------------------------------

    private fun toggleCard() {
        val expanded = state.toggleCard()
        if (expanded) {
            showCard()
        } else {
            hideCard()
        }
    }

    private fun showCard() {
        val metrics = screenMetrics()
        val screenW = metrics.width
        val screenH = metrics.height
        val top = metrics.topInset
        val bottom = metrics.bottomInset
        val cardWidth = OverlayConfig.cardWidthFor(
            screenW, metrics.leftInset, metrics.rightInset, dp(320), dp(240), dp(16)
        )
        val cardHeight = OverlayConfig.cardHeightFor(
            screenH, top, bottom, imeHeightPx, dp(420), dp(240), dp(24)
        )

        val card = buildCardView(cardWidth, cardHeight)
        val params = newOverlayParams(cardWidth, cardHeight)
        val bubbleX = bubbleParams?.x ?: dp(8)
        val bubbleY = bubbleParams?.y ?: dp(160)
        val preferredY = if (bubbleY + dp(56) + cardHeight + dp(8) <= screenH - bottom) {
            bubbleY + dp(56) + dp(8)
        } else {
            bubbleY - cardHeight - dp(8)
        }
        val (x, y) = OverlayConfig.clampPosition(
            bubbleX, preferredY, cardWidth, cardHeight, screenW, screenH, top, bottom, metrics.leftInset, metrics.rightInset
        )
        params.x = x
        params.y = y
        cardBaseY = y
        imeHeightPx = 0
        cardView = card
        cardParams = params
        cardAdded = addWindowSafe(card, params)
        if (!cardAdded) {
            state.collapse()
            cardView = null
            cardParams = null
            return
        }
        // API 26~29: 레이아웃(보이는 영역)이 바뀔 때마다 IME 높이를 다시 읽어 키보드 자체 숨김 버튼(⌄)에도 대응한다.
        attachImeLayoutListener(card)
        card.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            // 실제 레이아웃 크기 기준으로 다시 화면 안에 보정하고, 현재 IME 높이를 다시 반영한다.
            val p = cardParams ?: return@addOnLayoutChangeListener
            val m = screenMetrics()
            val (vw, vh) = screenBoundsFor(card)
            val (cx, baseY) = OverlayConfig.clampPosition(
                p.x, cardBaseY, vw, vh, m.width, m.height, m.topInset, m.bottomInset, m.leftInset, m.rightInset
            )
            cardBaseY = baseY
            val cy = OverlayConfig.cardYForIme(
                baseY, vh, m.height, imeHeightPx, m.topInset, m.bottomInset, dp(8)
            )
            if (p.x != cx || p.y != cy) {
                p.x = cx
                p.y = cy
                updateWindowSafe(card, p)
            }
        }
        // IME 인셋: 오버레이 창은 키보드가 창을 자동으로 밀어 주지 않으므로 인셋 높이만큼 카드를 위로 옮긴다.
        ViewCompat.setOnApplyWindowInsetsListener(card) { view, insets ->
            val imeHeight = if (insets.isVisible(WindowInsetsCompat.Type.ime())) {
                insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            } else {
                0
            }
            // API 26~29 에서는 오버레이 창에 IME 인셋이 오지 않을 수 있어 visible frame 으로 폴백한다.
            applyImeInset(if (imeHeight > 0) imeHeight else visibleFrameImeHeight(view))
            insets
        }
        ViewCompat.requestApplyInsets(card)
        renderResults(currentQuery)
    }

    /** 키보드 높이(px)를 반영해 카드의 y 좌표를 옮긴다. 0이면 원래 기준 위치로 되돌린다. */
    private fun applyImeInset(imeHeight: Int) {
        imeHeightPx = imeHeight.coerceAtLeast(0)
        val card = cardView ?: return
        val params = cardParams ?: return
        if (!cardAdded) return
        val m = screenMetrics()
        val (vw, _) = screenBoundsFor(card)
        // 키보드 위 공간에 맞게 카드 높이를 줄이고, 키보드가 내려가면 원래 높이로 되돌린다.
        val targetHeight = OverlayConfig.cardHeightFor(
            m.height, m.topInset, m.bottomInset, imeHeightPx, dp(420), dp(240), dp(24)
        )
        val baseY = OverlayConfig.clampPosition(
            params.x, cardBaseY, vw, targetHeight, m.width, m.height,
            m.topInset, m.bottomInset, m.leftInset, m.rightInset
        ).second
        cardBaseY = baseY
        val targetY = OverlayConfig.cardYForIme(
            baseY, targetHeight, m.height, imeHeightPx, m.topInset, m.bottomInset, dp(8)
        )
        if (params.y != targetY || params.height != targetHeight) {
            params.y = targetY
            params.height = targetHeight
            updateWindowSafe(card, params)
        }
    }

    /**
     * API 26~29 전용: 뷰 트리 레이아웃이 바뀔 때마다 보이는 영역을 다시 읽어 IME 높이를 갱신한다.
     * 검색 포커스가 남은 채 키보드 자체의 숨김 버튼(⌄)만 눌러 키보드를 닫으면 인셋 콜백도
     * 지연 확인(250/700/1500ms)도 지나간 뒤라 카드가 올라간 채 남는다. 레이아웃 변화 때마다
     * visibleFrameImeHeight() 를 다시 계산해 이를 복원하되, 계산값이 현재 적용 중인 imeHeightPx 와
     * 다를 때만 applyImeInset() 을 호출해 레이아웃 무한 루프를 막는다.
     * API 30+ 는 IME 인셋을 그대로 쓰므로 이 리스너를 달지 않는다.
     */
    private fun attachImeLayoutListener(host: View) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return
        if (imeLayoutListener != null) return
        val observer = host.viewTreeObserver
        if (observer == null || !observer.isAlive) return
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            if (!cardAdded || cardView == null) return@OnGlobalLayoutListener
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return@OnGlobalLayoutListener
            // 포커스 중에만 키보드 높이를 추적한다(포커스 해제는 releaseSearchFocus 가 0으로 되돌리고 리스너를 해제).
            if (!state.inputFocused) return@OnGlobalLayoutListener
            val card = cardView ?: return@OnGlobalLayoutListener
            val imeHeight = visibleFrameImeHeight(card)
            if (imeHeight != imeHeightPx) applyImeInset(imeHeight)
        }
        observer.addOnGlobalLayoutListener(listener)
        imeLayoutListener = listener
        imeLayoutListenerHost = host
    }

    /** attachImeLayoutListener 가 등록한 리스너를 해제한다(카드 제거·포커스 해제·서비스 종료 시 누수 방지). */
    private fun detachImeLayoutListener() {
        val listener = imeLayoutListener
        val host = imeLayoutListenerHost
        imeLayoutListener = null
        imeLayoutListenerHost = null
        if (listener == null || host == null) return
        try {
            val observer = host.viewTreeObserver
            if (observer != null && observer.isAlive) {
                observer.removeOnGlobalLayoutListener(listener)
            }
        } catch (e: Exception) {
            // 이미 뷰가 제거된 경우 등 — 무시
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildCardView(width: Int, height: Int): View {
        val root = BackAwareRoot(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(0xFFFFFDF8.toInt())
                setStroke(dp(2), 0xFF1B2A4A.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(width, height)
        }

        // 헤더: 제목 + 카드 닫기(버블로) + 전체 끄기
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "서울 2033 참고"
            setTextColor(0xFF1B2A4A.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val collapseBtn = Button(this).apply {
            text = "버블로"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minimumHeight = 0
            minHeight = 0
            minimumWidth = 0
            minWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            contentDescription = "카드 닫기(버블로) — 카드를 접고 버블로 돌아가기, 오버레이는 유지"
            setOnClickListener {
                releaseSearchFocus()
                if (state.expanded) {
                    state.toggleCard()
                    hideCard()
                }
            }
        }
        header.addView(collapseBtn)
        val closeBtn = Button(this).apply {
            text = "전체 끄기"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            minimumHeight = 0
            minHeight = 0
            minimumWidth = 0
            minWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            contentDescription = "전체 끄기 — 플로팅 참고창 서비스 중지 및 모든 창 제거"
            setOnClickListener { stopOverlay() }
        }
        header.addView(closeBtn)
        root.addView(header)

        // 미니 검색 입력
        val edit = EditText(this).apply {
            hint = "사건·키워드·선택지 검색"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xFF1B1B1F.toInt())
            setHintTextColor(0xFF6B7280.toInt())
            isFocusable = true
            isFocusableInTouchMode = true
            contentDescription = "플로팅 참고창 미니 검색 입력"
        }
        edit.setOnTouchListener { _, event ->
            if (!state.inputFocused) {
                if (event.actionMasked == MotionEvent.ACTION_UP) requestSearchFocus()
                true
            } else {
                false // 포커스를 가진 동안에는 기본 EditText 터치(커서 이동 등)를 그대로 허용
            }
        }
        edit.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && state.inputFocused) releaseSearchFocus()
        }
        edit.setOnEditorActionListener { _, actionId, event ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event?.action == KeyEvent.ACTION_UP)
            if (isDone) {
                releaseSearchFocus()
                true
            } else {
                false
            }
        }
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                currentQuery = s?.toString().orEmpty()
                renderResults(currentQuery)
            }
        })
        searchEdit = edit
        root.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // 스크롤 영역: 결과 / 선택지 요약
        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        content.addView(results)
        content.addView(summary)
        scroll.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        resultsContainer = results
        summaryContainer = summary
        return root
    }

    private inner class BackAwareRoot(context: Context) : LinearLayout(context) {
        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (OverlayConfig.backConsumedByOverlay(state.inputFocused)) {
                    if (state.onBack()) {
                        applyCardFlags()
                        hideKeyboard()
                        applyImeInset(0)
                        searchEdit?.let { edit -> if (edit.hasFocus()) edit.clearFocus() }
                    }
                    return true
                }
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private fun requestSearchFocus() {
        if (!state.requestInputFocus()) return
        applyCardFlags()
        val edit = searchEdit ?: return
        edit.requestFocus()
        edit.post {
            // releaseSearchFocus 에서 해제한 레이아웃 리스너를 다시 단다(이미 달려 있으면 no-op).
            cardView?.let { attachImeLayoutListener(it) }
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            val controller: WindowInsetsControllerCompat? = ViewCompat.getWindowInsetsController(edit)
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.ime())
            }
            // 일부 기기/IME 는 WindowInsetsController 만으로 키보드가 뜨지 않아 기존 요청도 유지한다.
            imm?.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
            ViewCompat.requestApplyInsets(edit)
            // IME 인셋 리스너 콜백이 오지 않는 경우를 대비해 지연 확인을 건다.
            scheduleImeFallbackChecks(edit)
        }
    }

    /**
     * IME 높이 지연 확인을 여러 번 건다. API 26~29 에서는 인셋 콜백이 IME 변화로 오지 않고
     * 오버레이 창도 리사이즈되지 않아, 키보드가 늦게 뜨면 한 번의 확인으로는 중간값·0을 읽을 수 있다.
     * 포커스가 풀리면 syncImeInsetFromRoot 가 스스로 멈추므로 남은 확인은 no-op 이다.
     */
    private fun scheduleImeFallbackChecks(edit: EditText) {
        for (delay in IME_FALLBACK_DELAYS_MS) {
            edit.postDelayed({ syncImeInsetFromRoot(edit) }, delay)
        }
    }

    /** 포커스 후 IME 높이를 rootWindowInsets 에서 읽어 다시 반영한다(리스너 미호출 대비 안전장치). */
    private fun syncImeInsetFromRoot(edit: EditText) {
        if (!cardAdded || cardView == null || !state.inputFocused) return
        try {
            val rootInsets = ViewCompat.getRootWindowInsets(edit) ?: return
            val imeHeight = if (rootInsets.isVisible(WindowInsetsCompat.Type.ime())) {
                rootInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom
            } else {
                0
            }
            applyImeInset(if (imeHeight > 0) imeHeight else visibleFrameImeHeight(edit))
        } catch (e: Exception) {
            // 인셋을 못 읽으면 기존 동작(키보드에 따른 이동 없음) 유지
        }
    }

    /**
     * API 26~29 폴백: 보이는 표시 영역(getWindowVisibleDisplayFrame) 축소분으로 IME 높이를 추정한다.
     * screenMetrics() 의 bottomInset 이 실제 내비게이션 바 높이이므로
     * 키보드가 없으면 0, 키보드가 있으면 내비바 높이를 제외한 IME 높이만 돌려준다.
     * API 30+ 에서는 IME 인셋이 정확하므로 0을 돌려 인셋 값을 그대로 쓰게 한다.
     */
    private fun visibleFrameImeHeight(view: View): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return 0
        return try {
            val frame = android.graphics.Rect()
            view.getWindowVisibleDisplayFrame(frame)
            val m = screenMetrics()
            OverlayConfig.imeHeightFromVisibleFrame(m.height, frame.bottom, m.bottomInset)
        } catch (e: Exception) {
            0
        }
    }

    private fun releaseSearchFocus() {
        val wasFocused = state.inputFocused
        state.releaseInputFocus()
        detachImeLayoutListener()
        hideKeyboard()
        // API 26~29 에서는 키보드를 닫아도 인셋 콜백이 오지 않아 카드가 올라간 채 남을 수 있다.
        // 포커스 해제 시점에 IME 높이를 0으로 되돌려 카드 위치·높이를 복원한다.
        applyImeInset(0)
        val edit = searchEdit
        if (edit != null && edit.hasFocus()) edit.clearFocus()
        if (wasFocused) applyCardFlags()
    }

    private fun hideKeyboard() {
        val edit = searchEdit ?: return
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(edit.windowToken, 0)
        try {
            ViewCompat.getWindowInsetsController(edit)?.hide(WindowInsetsCompat.Type.ime())
        } catch (e: Exception) {
            // 무시
        }
    }

    private fun applyCardFlags() {
        if (!cardAdded) return
        val card = cardView ?: return
        val params = cardParams ?: return
        params.flags = state.windowFlags()
        updateWindowSafe(card, params)
    }

    private fun hideCard() {
        if (state.inputFocused) {
            state.releaseInputFocus()
        }
        detachImeLayoutListener()
        hideKeyboard()
        imeHeightPx = 0
        cardBaseY = 0
        searchEdit?.let { edit -> if (edit.hasFocus()) edit.clearFocus() }
        val card = cardView
        if (card != null && cardAdded) {
            removeWindowSafe(card)
            cardAdded = false
        }
        cardView = null
        cardParams = null
        searchEdit = null
        resultsContainer = null
        summaryContainer = null
    }

    private fun removeWindowSafe(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (e: Exception) {
            // 이미 제거됨 — 중복 호출 안전
        }
    }

    // ---------------------------------------------------------------------
    // 미니 검색 / 선택지 요약 렌더링
    // ---------------------------------------------------------------------

    private fun textView(text: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView {
        return TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }
    }

    private fun addSelectableRow(container: LinearLayout, view: View) {
        container.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun renderResults(query: String) {
        val container = resultsContainer ?: return
        val summary = summaryContainer
        container.removeAllViews()
        summary?.visibility = View.GONE
        container.visibility = View.VISIBLE
        if (summary != null && summary.childCount > 0) {
            // 요약 화면에서 돌아오면 요약 내용을 비워 메모리·시야 정리
            summary.removeAllViews()
        }
        if (events.isEmpty() && communityIndex.encounterCount == 0) {
            addSelectableRow(container, textView("데이터를 불러오는 중입니다…", 13f, 0xFF374151.toInt()))
            return
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            addSelectableRow(container, textView("검색어를 입력하세요. 사건명·키워드·선택지로 찾습니다.", 13f, 0xFF374151.toInt()))
            return
        }
        val hits = searchIndex.search(trimmed).take(5)
        val communityHits = communityIndex.search(trimmed, limit = 5)
        // 사건(나무위키 46건 + seore.org 원문 이식분) + 커뮤니티 공략(부록 A/B/C·충돌 기록)을 합쳐 정확 일치를 우선으로 최대 5건 표시
        val rows = mutableListOf<Pair<Boolean, View>>()
        for (hit in hits) {
            val labels = hit.event.choices.joinToString(" / ") { it.label }
            val row = textView("${hit.event.event.title}\n선택지: $labels", 13f, 0xFF1B2A4A.toInt()).apply {
                setBackgroundColor(0xFFF1F5F9.toInt())
                setPadding(dp(8), dp(8), dp(8), dp(8))
                isClickable = true
                contentDescription = "사건 요약 열기: ${hit.event.event.title}"
                setOnClickListener {
                    releaseSearchFocus()
                    showSummary(hit.event)
                }
            }
            rows.add(hit.exact to row)
        }
        for (hit in communityHits) {
            val label = if (hit.encounter != null) {
                "${hit.encounter.title}\n[${hit.badge}] ${hit.snippet.take(50)}"
            } else if (hit.guide != null) {
                "${hit.guide.title}\n[${hit.badge}] ${hit.snippet.take(50)}"
            } else {
                "${hit.title}\n[${hit.badge}] ${hit.snippet.take(50)}"
            }
            val row = textView(label, 13f, 0xFF1B2A4A.toInt()).apply {
                setBackgroundColor(0xFFEEF2FF.toInt())
                setPadding(dp(8), dp(8), dp(8), dp(8))
                isClickable = true
                contentDescription = "커뮤니티 공략 열기: ${hit.title}"
                setOnClickListener {
                    releaseSearchFocus()
                    showCommunityHit(hit)
                }
            }
            rows.add(hit.exact to row)
        }
        val ordered = rows.sortedByDescending { it.first }.take(5)
        if (ordered.isEmpty()) {
            addSelectableRow(container, textView("검색 결과 없음", 13f, 0xFF374151.toInt()))
            return
        }
        for ((_, view) in ordered) {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4); bottomMargin = dp(4) }
            container.addView(view, lp)
        }
    }

    private fun showSummary(event: EventFile) {
        val container = summaryContainer ?: return
        container.removeAllViews()
        resultsContainer?.visibility = View.GONE
        container.visibility = View.VISIBLE

        addSelectableRow(container, textView(event.event.title, 15f, 0xFF1B2A4A.toInt(), bold = true))
        addSelectableRow(
            container,
            textView(
                "게임 버전: ${event.event.version ?: "미상"} · 확인일 ${event.event.checkedAt}",
                12f, 0xFF374151.toInt()
            )
        )
        addSelectableRow(container, textView("출처: ${event.event.source}", 12f, 0xFF374151.toInt()))

        val records = recordStore?.list() ?: emptyList()
        val k = SharedPreferencesStore(applicationContext)
            .getString(AppPrefKeys.WEIGHTED_K)?.toIntOrNull() ?: EstimateCalculator.DEFAULT_K

        for (choice in event.choices) {
            val block = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(6), dp(6), dp(6), dp(6))
                background = GradientDrawable().apply {
                    cornerRadius = dp(8).toFloat()
                    setColor(0xFFF8FAFC.toInt())
                    setStroke(dp(1), 0xFFCBD5E1.toInt())
                }
            }
            addTextLine(block, choice.label, 14f, 0xFF1B2A4A.toInt(), bold = true)
            addTextLine(block, "상태: ${choice.selectableText} ${if (choice.outcome.oneTime) "· 1회성" else ""}".trim(), 12f, 0xFF374151.toInt())
            addTextLine(block, "필요 조건: ${requirementText(choice.requires)}", 12f, 0xFF374151.toInt())
            addTextLine(block, "확률 구분", 12f, 0xFF374151.toInt(), bold = true)
            addTextLine(block, " · 게임 표시값: ${formatPercentOrNone(choice.chance.displayed)}", 12f, 0xFF374151.toInt())
            addTextLine(block, " · 공략 기준: ${formatPercentOrNone(choice.chance.guide)} (확정 진실 아님)", 12f, 0xFF374151.toInt())
            addTextLine(block, " · 기준 실측(스키마): ${measuredText(choice.chance)}", 12f, 0xFF374151.toInt())
            choice.chance.curve?.let { curve ->
                addTextLine(block, " · ${curve.overlaySummary}", 12f, 0xFF374151.toInt())
            }
            val estimate = EstimateCalculator.estimate(event, choice, records, k)
            addTextLine(block, " · 내 직접 기록: ${localRecordText(estimate)}", 12f, 0xFF374151.toInt())
            addTextLine(block, " · ${weightedText(estimate)}", 12f, 0xFF374151.toInt())
            if (estimate.excludedRecordCount > 0) {
                addTextLine(
                    block,
                    "   (다른 버전/조건 기록 ${estimate.excludedRecordCount}건은 합산하지 않고 분리)",
                    11f, 0xFF374151.toInt()
                )
            }
            if (!choice.chance.note.isNullOrBlank()) {
                addTextLine(block, "참고: ${choice.chance.note}", 11f, 0xFF6B7280.toInt())
            }
            addTextLine(block, "결과 요약", 12f, 0xFF374151.toInt(), bold = true)
            addTextLine(block, " 성공: ${choice.outcome.success.text}", 12f, 0xFF374151.toInt())
            if (choice.outcome.success.items.isNotEmpty()) {
                addTextLine(block, "   보상: ${choice.outcome.success.items.joinToString(", ")}", 12f, 0xFF374151.toInt())
            }
            addTextLine(block, " 실패: ${choice.outcome.failure.text}", 12f, 0xFF374151.toInt())
            if (choice.outcome.failure.items.isNotEmpty()) {
                addTextLine(block, "   손실: ${choice.outcome.failure.items.joinToString(", ")}", 12f, 0xFF374151.toInt())
            }
            if (!choice.outcome.nextSuccess.isNullOrBlank()) {
                addTextLine(block, " 다음 루트(성공 후): ${choice.outcome.nextSuccess}", 12f, 0xFF374151.toInt())
            }
            if (!choice.outcome.nextFailure.isNullOrBlank()) {
                addTextLine(block, " 다음 루트(실패 후): ${choice.outcome.nextFailure}", 12f, 0xFF374151.toInt())
            }
            addTextLine(block, "출처", 12f, 0xFF374151.toInt(), bold = true)
            for (source in choice.sources) {
                val suffix = buildString {
                    if (!source.checkedAt.isNullOrBlank()) append(" (확인일 ${source.checkedAt})")
                    if (!source.version.isNullOrBlank()) append(" (버전 ${source.version})")
                }
                addTextLine(block, " ${source.url}$suffix", 11f, 0xFF374151.toInt())
            }
            addTextLine(block, "확인일 ${choice.checkedAt} · 게임 버전 ${event.event.version ?: "미상"}", 11f, 0xFF6B7280.toInt())
            addSelectableRow(container, block)
        }
        val backRow = textView("← 검색 결과로 돌아가기", 13f, 0xFF1B2A4A.toInt(), bold = true).apply {
            setPadding(dp(6), dp(10), dp(6), dp(6))
            isClickable = true
            setOnClickListener {
                summaryContainer?.removeAllViews()
                summaryContainer?.visibility = View.GONE
                resultsContainer?.visibility = View.VISIBLE
                renderResults(currentQuery)
            }
        }
        addSelectableRow(container, backRow)
    }

    private fun showCommunityHit(hit: CommunityHit) {
        val container = summaryContainer ?: return
        container.removeAllViews()
        resultsContainer?.visibility = View.GONE
        container.visibility = View.VISIBLE
        val enc = hit.encounter
        val doc = hit.guide
        val conflict = hit.conflict
        val namu = hit.namu
        when {
            enc != null -> renderEncounterSummary(container, enc)
            doc != null -> renderGuideSummary(container, doc)
            namu != null -> renderNamuSummary(container, namu)
            conflict != null -> renderConflictSummary(container, conflict)
        }
        val backRow = textView("← 검색 결과로 돌아가기", 13f, 0xFF1B2A4A.toInt(), bold = true).apply {
            setPadding(dp(6), dp(10), dp(6), dp(6))
            isClickable = true
            setOnClickListener {
                summaryContainer?.removeAllViews()
                summaryContainer?.visibility = View.GONE
                resultsContainer?.visibility = View.VISIBLE
                renderResults(currentQuery)
            }
        }
        addSelectableRow(container, backRow)
    }

    private fun renderEncounterSummary(container: LinearLayout, e: SeoreEncounter) {
        addTextLine(container, e.title, 15f, 0xFF1B2A4A.toInt(), bold = true)
        val badge = "[부록 A · ${e.docLabel}" + (if (e.section.isNotBlank()) " · ${e.section}" else "") + "]"
        addTextLine(container, badge, 12f, 0xFF374151.toInt())
        addTextLine(container, "출처: ${e.source.url} (확인일 ${e.source.checkedAt})", 11f, 0xFF374151.toInt())
        addTextLine(container, e.source.nature, 11f, 0xFF6B7280.toInt())
        if (e.relatedNamuIds.isNotEmpty()) {
            addTextLine(
                container,
                "병렬 출처: 같은 제목·취지의 나무위키 실데이터가 별도로 있음(덮어쓰지 않음): ${e.relatedNamuIds.joinToString(", ")}",
                11f, 0xFF6B7280.toInt()
            )
        }
        addTextLine(container, "확률: 표시 미확인 · 가이드 확정 미확인 · 실측 미확인 (추정 안 함)", 12f, 0xFF374151.toInt(), bold = true)
        if (!e.chance.guideNote.isNullOrBlank()) {
            addTextLine(container, e.chance.guideNote, 11f, 0xFF6B7280.toInt())
        }
        for (m in e.chance.numericMentions.take(3)) {
            addTextLine(container, " · 원문 숫자 문장: $m", 11f, 0xFF6B7280.toInt())
        }
        addTextLine(container, "요약: ${e.summary}", 12f, 0xFF374151.toInt())
        if (e.choices.isNotEmpty()) {
            addTextLine(container, "선택지·조건·결과 (원문 불릿 ${e.choices.size}개)", 12f, 0xFF374151.toInt(), bold = true)
            for (c in e.choices) {
                val indent = "  ".repeat((c.depth - 1).coerceIn(0, 2))
                val req = if (c.requirements.isNotEmpty()) " [요구: ${c.requirements.joinToString(", ")}]" else ""
                var line = "$indent· ${c.label}$req"
                if (c.result.isNotBlank()) line += " → ${c.result}"
                addTextLine(container, line, 12f, 0xFF374151.toInt())
                if (c.detail.isNotBlank()) {
                    addTextLine(container, "$indent   ${c.detail}", 11f, 0xFF6B7280.toInt())
                }
            }
        }
        addTextLine(container, "원문 본문", 12f, 0xFF374151.toInt(), bold = true)
        addTextLine(container, if (e.rawBody.isBlank()) "(원문 본문 없음)" else e.rawBody, 11f, 0xFF374151.toInt())
    }

    private fun renderGuideSummary(container: LinearLayout, g: GuideDoc) {
        addTextLine(container, g.title, 15f, 0xFF1B2A4A.toInt(), bold = true)
        val badge = if (g.appendix == "C") "[부록 C · 디시 글 ${g.postNo ?: ""}]" else "[부록 B · 보완 공략]"
        addTextLine(container, badge, 12f, 0xFF374151.toInt())
        if (!g.meta.isNullOrBlank()) addTextLine(container, g.meta, 11f, 0xFF374151.toInt())
        if (!g.url.isNullOrBlank()) addTextLine(container, "출처: ${g.url}", 11f, 0xFF374151.toInt())
        addTextLine(container, g.nature, 11f, 0xFF6B7280.toInt())
        if (g.status == "미확인") {
            addTextLine(
                container,
                "미확인(본문 없음): ${g.statusNote ?: "이미지 글이라 본문 텍스트 없음"}",
                12f, 0xFFB3261E.toInt(), bold = true
            )
        }
        if (!g.uncertainty.isNullOrBlank()) {
            addTextLine(container, "불확실성·주의: ${g.uncertainty}", 11f, 0xFF6B7280.toInt())
        }
        addTextLine(container, "원문 그대로", 12f, 0xFF374151.toInt(), bold = true)
        addTextLine(container, if (g.rawMarkdown.isBlank()) "(본문 없음)" else g.rawMarkdown, 11f, 0xFF374151.toInt())
    }

    private fun renderNamuSummary(container: LinearLayout, e: NamuEncounter) {
        addTextLine(container, e.title, 15f, 0xFF1B2A4A.toInt(), bold = true)
        val badge = if (e.sourceDocument == "basic") {
            "[나무위키 · 기본 인카운터 · 최근 추가 절(7. 쥐 떼)]"
        } else {
            "[나무위키 확장팩 · ${e.packLabel}]"
        }
        addTextLine(container, badge, 12f, 0xFF374151.toInt())
        if (e.titleRaw.isNotBlank() && e.titleRaw != e.title) {
            addTextLine(container, "소제목 원문: ${e.titleRaw}", 11f, 0xFF6B7280.toInt())
        }
        addTextLine(container, "출처: ${e.source.url} (확인일 ${e.source.checkedAt}) · 문서 최근 수정 ${e.source.docLastModified}", 11f, 0xFF374151.toInt())
        addTextLine(container, e.source.nature, 11f, 0xFF6B7280.toInt())
        addTextLine(container, "인게임 미대조 위키 요약(${e.source.sourceType}) — 원문 확률 표기: ${e.chance.raw}", 12f, 0xFF374151.toInt(), bold = true)
        addTextLine(container, "게임 표시값·가이드 확정값·실측은 모두 미확인(null)으로 둠", 11f, 0xFF6B7280.toInt())
        addTextLine(container, "요약: ${e.summary}", 12f, 0xFF374151.toInt())
        addTextLine(container, "원문 블록", 12f, 0xFF374151.toInt(), bold = true)
        addTextLine(container, if (e.rawBody.isBlank()) "(원문 블록 없음)" else e.rawBody, 11f, 0xFF374151.toInt())
    }

    private fun renderConflictSummary(container: LinearLayout, c: ConflictEntry) {
        addTextLine(container, c.topic, 15f, 0xFF1B2A4A.toInt(), bold = true)
        addTextLine(container, "[충돌 기록 · 양쪽 값 보존]", 12f, 0xFFB3261E.toInt(), bold = true)
        for (v in c.values) {
            addTextLine(container, "· ${v.sourceLabel}", 12f, 0xFF374151.toInt(), bold = true)
            addTextLine(container, "   값: ${v.value}", 12f, 0xFF374151.toInt())
            if (v.quote.isNotBlank()) addTextLine(container, "   원문: ${v.quote}", 11f, 0xFF374151.toInt())
        }
        if (c.note.isNotBlank()) addTextLine(container, c.note, 11f, 0xFF6B7280.toInt())
    }

    private fun addTextLine(parent: LinearLayout, text: String, sizeSp: Float, color: Int, bold: Boolean = false) {
        parent.addView(textView(text, sizeSp, color, bold), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun requirementText(requires: List<Requirement>): String {
        if (requires.isEmpty()) return "없음"
        return requires.joinToString(", ") { req -> req.displayText }
    }

    private fun measuredText(chance: Chance): String {
        val rate = chance.measured.rate
        return if (rate != null) "${formatPercent(rate)} (표본 ${chance.measured.samples})" else "없음(표본 ${chance.measured.samples})"
    }

    private fun localRecordText(estimate: WeightedEstimate): String {
        if (estimate.attempts == 0) return "0/0 (표본 없음)"
        val rate = estimate.attemptsRate ?: 0.0
        return "${estimate.successes}/${estimate.attempts} (${formatPercent(rate * 100.0)})"
    }

    private fun weightedText(estimate: WeightedEstimate): String {
        if (!estimate.applicable) {
            return "가중 추정 없음 — ${estimate.reason ?: "공략 기준 없음"}"
        }
        val p0Percent = formatPercent((estimate.p0 ?: 0.0) * 100.0)
        if (!estimate.hasAttempts) {
            return "공략 기준 기반 가중 추정 · 직접 기록 0회 (p0=$p0Percent, k=${estimate.k})"
        }
        val weightedPercent = formatPercent((estimate.weighted ?: 0.0) * 100.0)
        return "가중 추정 $weightedPercent (공략 기준 $p0Percent · 직접 기록 ${estimate.successes}/${estimate.attempts} · k=${estimate.k})"
    }

    // ---------------------------------------------------------------------
    // 수명주기 / 종료
    // ---------------------------------------------------------------------

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val metrics = screenMetrics()
        bubbleView?.let { view ->
            val params = bubbleParams ?: return@let
            val (vw, vh) = screenBoundsFor(view)
            // 저장된 비율을 새 화면 기준으로 다시 계산하고, 새 시스템 인셋·화면 경계 안으로 clamp 한다.
            val (cx, cy) = OverlayConfig.ratioToPosition(
                bubbleRatioX, bubbleRatioY, vw, vh,
                metrics.width, metrics.height, metrics.topInset, metrics.bottomInset, metrics.leftInset, metrics.rightInset
            ) ?: OverlayConfig.clampPosition(
                params.x, params.y, vw, vh,
                metrics.width, metrics.height, metrics.topInset, metrics.bottomInset, metrics.leftInset, metrics.rightInset
            )
            if (params.x != cx || params.y != cy) {
                params.x = cx
                params.y = cy
                updateWindowSafe(view, params)
            }
        }
        cardView?.let { view ->
            val params = cardParams ?: return@let
            // 회전 전 IME 높이는 새 방향에서 유효하지 않다. 0으로 되돌리고 인셋을 다시 요청해 새 값을 받는다.
            imeHeightPx = 0
            // 가로 화면 높이에 맞게 카드 크기를 다시 계산한다(세로 기준 높이가 화면보다 커지는 것 방지).
            val targetWidth = OverlayConfig.cardWidthFor(
                metrics.width, metrics.leftInset, metrics.rightInset, dp(320), dp(240), dp(16)
            )
            val targetHeight = OverlayConfig.cardHeightFor(
                metrics.height, metrics.topInset, metrics.bottomInset, 0, dp(420), dp(240), dp(24)
            )
            val (cx, baseY) = OverlayConfig.clampPosition(
                params.x, cardBaseY, targetWidth, targetHeight,
                metrics.width, metrics.height, metrics.topInset, metrics.bottomInset,
                metrics.leftInset, metrics.rightInset
            )
            cardBaseY = baseY
            val cy = OverlayConfig.cardYForIme(
                baseY, targetHeight, metrics.height, imeHeightPx, metrics.topInset, metrics.bottomInset, dp(8)
            )
            if (params.x != cx || params.y != cy || params.width != targetWidth || params.height != targetHeight) {
                params.x = cx
                params.y = cy
                params.width = targetWidth
                params.height = targetHeight
                updateWindowSafe(view, params)
            }
            ViewCompat.requestApplyInsets(view)
            // API 26~29 에서는 인셋 재요청만으로 IME 높이를 못 받을 수 있어 지연 확인도 다시 건다.
            searchEdit?.let { edit -> scheduleImeFallbackChecks(edit) }
        }
    }

    private fun stopOverlay() {
        state.stop()
        isRunning = false
        detachImeLayoutListener()
        hideKeyboard()
        cardView?.let { view -> if (cardAdded) removeWindowSafe(view) }
        cardAdded = false
        cardView = null
        cardParams = null
        bubbleView?.let { view -> if (bubbleAdded) removeWindowSafe(view) }
        bubbleAdded = false
        bubbleView = null
        bubbleParams = null
        searchEdit = null
        resultsContainer = null
        summaryContainer = null
        if (foregroundStarted) {
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (e: Exception) {
                // 무시
            }
            foregroundStarted = false
        }
        try {
            stopSelf()
        } catch (e: Exception) {
            // 무시
        }
    }

    override fun onDestroy() {
        state.stop()
        isRunning = false
        detachImeLayoutListener()
        cardView?.let { view -> if (cardAdded) removeWindowSafe(view) }
        cardAdded = false
        bubbleView?.let { view -> if (bubbleAdded) removeWindowSafe(view) }
        bubbleAdded = false
        cardView = null
        bubbleView = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        /** 프로세스 안에서만 유지되는 실행 여부(저장하지 않음 — 재시작 뒤 자동 시작 없음). */
        @Volatile
        var isRunning: Boolean = false
            private set

        /** IME 지연 확인 시점(ms). 늦게 뜨는 키보드까지 잡도록 간격을 넓혀 세 번 확인한다. */
        private val IME_FALLBACK_DELAYS_MS = longArrayOf(250L, 700L, 1500L)
    }
}
