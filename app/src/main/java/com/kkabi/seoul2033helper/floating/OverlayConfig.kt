package com.kkabi.seoul2033helper.floating

import android.app.Service
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * 수동 플로팅 참고창의 순수 설정·규칙(단위 테스트 대상).
 * - 기본값 OFF, 재부팅/프로세스 재시작 뒤 자동 시작하지 않는다(START_NOT_STICKY, BOOT 리시버 없음).
 * - 창 플래그: 기본 FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL(카드 영역 안에서만 입력).
 *   검색 입력이 실제 키보드 입력을 필요로 할 때만 FLAG_NOT_FOCUSABLE 를 잠시 해제한다.
 * - Back 은 오버레이 창이 실제로 포커스를 가진 동안에만 소비한다.
 */
object OverlayConfig {
    const val PREFS_NAME = "floating_overlay"

    /** 버블 위치를 사용 가능한 화면 영역 대비 비율(0.0f..1.0f)로 저장하는 키. enabled 상태는 저장하지 않는다. */
    const val KEY_POS_X_RATIO = "bubble_x_ratio"
    const val KEY_POS_Y_RATIO = "bubble_y_ratio"

    /** v4 까지 절대 px 로 저장하던 레거시 키. 더 이상 읽지 않고, 위치 저장 시 정리한다. */
    const val LEGACY_KEY_POS_X = "bubble_x"
    const val LEGACY_KEY_POS_Y = "bubble_y"

    /** 비율 저장값이 없거나 비정상일 때 쓰는 기본 위치(화면 좌상단 기준, 버블 크기 제외). */
    const val DEFAULT_POS_X_DP = 8
    const val DEFAULT_POS_Y_DP = 160
    const val CHANNEL_ID = "floating_overlay"
    const val NOTIFICATION_ID = 2033
    const val ACTION_START = "com.kkabi.seoul2033helper.action.START_OVERLAY"
    const val ACTION_STOP = "com.kkabi.seoul2033helper.action.STOP_OVERLAY"

    /** 재시작 자동 복원 없음 — START_NOT_STICKY. */
    const val START_MODE: Int = Service.START_NOT_STICKY

    /** 기본: 포커스 없음(게임 키 입력을 뺏지 않음) + 터치 모달 아님(카드 바깥 터치는 게임으로 전달). */
    const val BASE_FLAGS: Int = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

    /** 검색 입력 중: 키보드 입력을 받기 위해 FLAG_NOT_FOCUSABLE 만 해제. */
    const val FOCUSED_FLAGS: Int = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

    fun flagsFor(inputFocused: Boolean): Int = if (inputFocused) FOCUSED_FLAGS else BASE_FLAGS

    /** Back 는 오버레이가 실제로 포커스를 가진 동안에만 소비한다(포커스 없으면 게임의 Back 유지). */
    fun backConsumedByOverlay(windowHasFocus: Boolean): Boolean = windowHasFocus

    /** 뷰가 놓일 수 있는 사용 가능 영역(px). 시스템 인셋(상태바·내비게이션/하단 여백)을 제외한다. */
    data class UsableArea(val minX: Int, val maxX: Int, val minY: Int, val maxY: Int)

    fun usableArea(
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        leftInset: Int = 0,
        rightInset: Int = 0
    ): UsableArea {
        val safeWidth = viewWidth.coerceAtLeast(0)
        val safeHeight = viewHeight.coerceAtLeast(0)
        // 가로 화면의 좌우 컷아웃(카메라 홀 등)도 사용 가능 영역에서 제외한다.
        val minX = leftInset.coerceAtLeast(0)
        val maxX = (screenWidth - rightInset.coerceAtLeast(0) - safeWidth).coerceAtLeast(minX)
        val minY = topInset.coerceAtLeast(0)
        val maxY = (screenHeight - bottomInset.coerceAtLeast(0) - safeHeight).coerceAtLeast(minY)
        return UsableArea(minX = minX, maxX = maxX, minY = minY, maxY = maxY)
    }

    /**
     * 버블/카드 위치를 화면 안에 완전히 머물도록 보정한다(화면 밖으로 완전히 사라지지 않게).
     * x: [0, screenWidth - viewWidth], y: [topInset, screenHeight - bottomInset - viewHeight].
     */
    fun clampPosition(
        x: Int,
        y: Int,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        leftInset: Int = 0,
        rightInset: Int = 0
    ): Pair<Int, Int> {
        val area = usableArea(viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
        return x.coerceIn(area.minX, area.maxX) to y.coerceIn(area.minY, area.maxY)
    }

    /** 저장된 비율 값이 사용 가능한 값(NaN/무한대/0..1 범위 밖 아님)인지 확인한다. */
    fun isValidRatio(value: Float?): Boolean =
        value != null && !value.isNaN() && !value.isInfinite() && value >= 0f && value <= 1f

    /**
     * 현재 px 위치를 사용 가능 영역 대비 비율(0.0f..1.0f)로 바꾼다.
     * 화면 밖 좌표가 들어오면 먼저 clamp 한 뒤 비율을 계산한다. 영역 폭/높이가 0이면 0f.
     */
    fun positionToRatio(
        x: Int,
        y: Int,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        leftInset: Int = 0,
        rightInset: Int = 0
    ): Pair<Float, Float> {
        val area = usableArea(viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
        val (cx, cy) = clampPosition(x, y, viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
        val spanX = area.maxX - area.minX
        val spanY = area.maxY - area.minY
        val rx = if (spanX > 0) (cx - area.minX).toFloat() / spanX.toFloat() else 0f
        val ry = if (spanY > 0) (cy - area.minY).toFloat() / spanY.toFloat() else 0f
        return rx.coerceIn(0f, 1f) to ry.coerceIn(0f, 1f)
    }

    /**
     * 비율(0.0f..1.0f)을 현재 화면 기준 px 위치로 되돌린다.
     * 값이 null/NaN/무한대/범위 밖이면 null 을 돌려 호출부가 기본 위치로 폴백하게 한다.
     */
    fun ratioToPosition(
        rx: Float?,
        ry: Float?,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        leftInset: Int = 0,
        rightInset: Int = 0
    ): Pair<Int, Int>? {
        if (!isValidRatio(rx) || !isValidRatio(ry)) return null
        val area = usableArea(viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
        val x = area.minX + ((area.maxX - area.minX) * rx!!).roundToInt()
        val y = area.minY + ((area.maxY - area.minY) * ry!!).roundToInt()
        return clampPosition(x, y, viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
    }

    /**
     * 저장값(비율)을 복원한다. 비율이 없거나 비정상이면(레거시 px 키만 남은 경우 포함) 기본 위치를 clamp 해서 돌려준다.
     */
    fun restorePosition(
        rx: Float?,
        ry: Float?,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        defaultX: Int,
        defaultY: Int,
        leftInset: Int = 0,
        rightInset: Int = 0
    ): Pair<Int, Int> {
        return ratioToPosition(rx, ry, viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
            ?: clampPosition(defaultX, defaultY, viewWidth, viewHeight, screenWidth, screenHeight, topInset, bottomInset, leftInset, rightInset)
    }

    /**
     * IME(키보드) 높이를 반영한 카드의 y 좌표.
     * imeHeight 가 0이면 일반 clamp 와 같고, 키보드가 올라오면 카드가 키보드 위로 올라간다.
     * 키보드가 화면보다 과도하게 크면 topInset 아래로 clamp 해 카드를 화면 위쪽에 붙인다.
     */
    fun cardYForIme(
        desiredY: Int,
        cardHeight: Int,
        screenHeight: Int,
        imeHeight: Int,
        topInset: Int,
        bottomInset: Int,
        extraMargin: Int = 0
    ): Int {
        val minY = topInset.coerceAtLeast(0)
        val bottom = maxOf(bottomInset.coerceAtLeast(0), imeHeight.coerceAtLeast(0)) + extraMargin.coerceAtLeast(0)
        val maxY = (screenHeight - bottom - cardHeight.coerceAtLeast(0)).coerceAtLeast(minY)
        return desiredY.coerceIn(minY, maxY)
    }

    /**
     * 현재 화면·IME 상태에서 카드가 쓸 수 있는 높이(px).
     * 회전(가로)이나 키보드 표시 중에는 최대 높이보다 줄여 카드 하단이 화면·키보드 밖으로 나가지 않게 한다.
     * 공간이 최소 높이보다 작으면 최소 높이를 유지한다(검색창·버튼은 보여야 하므로).
     */
    fun cardHeightFor(
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        imeHeight: Int,
        maxCardHeight: Int,
        minCardHeight: Int,
        extraMargin: Int = 0
    ): Int {
        val bottom = maxOf(bottomInset.coerceAtLeast(0), imeHeight.coerceAtLeast(0))
        val available = screenHeight - topInset.coerceAtLeast(0) - bottom - extraMargin.coerceAtLeast(0)
        return minOf(maxCardHeight.coerceAtLeast(0), available)
            .coerceAtLeast(minOf(minCardHeight.coerceAtLeast(0), maxCardHeight.coerceAtLeast(0)))
    }

    /** 좌우 컷아웃을 제외한 카드 너비(px). */
    fun cardWidthFor(
        screenWidth: Int,
        leftInset: Int,
        rightInset: Int,
        maxCardWidth: Int,
        minCardWidth: Int,
        extraMargin: Int = 0
    ): Int {
        val available = screenWidth - leftInset.coerceAtLeast(0) - rightInset.coerceAtLeast(0) -
            extraMargin.coerceAtLeast(0)
        return minOf(maxCardWidth.coerceAtLeast(0), available)
            .coerceAtLeast(minOf(minCardWidth.coerceAtLeast(0), maxCardWidth.coerceAtLeast(0)))
    }

    /**
     * API 26~29 폴백: getWindowVisibleDisplayFrame 의 bottom 으로 IME 높이를 추정한다.
     * bottomInset 은 키보드가 없을 때 보이는 영역 아래로 가려지는 높이(실제 내비게이션 바 높이)다.
     * - 가려진 높이가 bottomInset 이하이면 키보드가 없는 것으로 보고 0을 돌려준다.
     * - 키보드가 떠 있으면 가려진 높이에서 내비게이션 바 높이를 빼서 IME 높이만 돌려준다
     *   (카드 이동·높이 계산이 내비게이션 바를 중복 가산하지 않게).
     */
    fun imeHeightFromVisibleFrame(screenHeight: Int, visibleBottom: Int, bottomInset: Int): Int {
        if (screenHeight <= 0 || visibleBottom <= 0) return 0
        val hidden = (screenHeight - visibleBottom).coerceAtLeast(0)
        val navInset = bottomInset.coerceAtLeast(0)
        return if (hidden <= navInset) 0 else hidden - navInset
    }
}

/**
 * 플로팅 세션의 순수 상태 기계(뷰/윈도우 없이 단위 테스트 가능).
 * enabled 상태는 저장하지 않는다 — 프로세스/서비스가 살아 있는 동안에만 running=true.
 */
class OverlaySessionState {
    var running: Boolean = false
        private set
    var expanded: Boolean = false
        private set
    var inputFocused: Boolean = false
        private set

    /** 권한이 없거나 이미 실행 중이면 시작하지 않는다(중복 시작 방지). */
    fun tryStart(hasPermission: Boolean): Boolean {
        if (!hasPermission) return false
        if (running) return false
        running = true
        expanded = false
        inputFocused = false
        return true
    }

    /** 버블 탭: 카드 접기/펴기. 반환값은 펴짐 여부. */
    fun toggleCard(): Boolean {
        if (!running) return false
        expanded = !expanded
        if (!expanded) inputFocused = false
        return expanded
    }

    fun requestInputFocus(): Boolean {
        if (!running || !expanded) return false
        inputFocused = true
        return true
    }

    fun releaseInputFocus() {
        inputFocused = false
    }

    fun collapse() {
        expanded = false
        inputFocused = false
    }

    /**
     * Back 처리: 포커스가 있을 때만 소비하고 검색 입력 포커스만 해제한다(카드는 유지).
     * 포커스가 없으면 소비하지 않는다 -> 게임의 Back 이 그대로 동작.
     */
    fun onBack(): Boolean {
        if (!running || !inputFocused) return false
        inputFocused = false
        return true
    }

    /** 권한이 사라졌으면 안전하게 정지한다. 반환값은 정지 여부. */
    fun onPermissionLost(hasPermission: Boolean): Boolean {
        if (!hasPermission && running) {
            stop()
            return true
        }
        return false
    }

    fun stop() {
        running = false
        expanded = false
        inputFocused = false
    }

    fun windowFlags(): Int = OverlayConfig.flagsFor(inputFocused)
}
