package com.kkabi.seoul2033helper.floating

import android.app.Service
import android.view.WindowManager

/**
 * 수동 플로팅 참고창의 순수 설정·규칙(단위 테스트 대상).
 * - 기본값 OFF, 재부팅/프로세스 재시작 뒤 자동 시작하지 않는다(START_NOT_STICKY, BOOT 리시버 없음).
 * - 창 플래그: 기본 FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL(카드 영역 안에서만 입력).
 *   검색 입력이 실제 키보드 입력을 필요로 할 때만 FLAG_NOT_FOCUSABLE 를 잠시 해제한다.
 * - Back 은 오버레이 창이 실제로 포커스를 가진 동안에만 소비한다.
 */
object OverlayConfig {
    const val PREFS_NAME = "floating_overlay"
    const val KEY_POS_X = "bubble_x"
    const val KEY_POS_Y = "bubble_y"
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
        bottomInset: Int
    ): Pair<Int, Int> {
        val safeWidth = viewWidth.coerceAtLeast(0)
        val safeHeight = viewHeight.coerceAtLeast(0)
        val maxX = (screenWidth - safeWidth).coerceAtLeast(0)
        val minY = topInset.coerceAtLeast(0)
        val maxY = (screenHeight - bottomInset - safeHeight).coerceAtLeast(minY)
        return x.coerceIn(0, maxX) to y.coerceIn(minY, maxY)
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
