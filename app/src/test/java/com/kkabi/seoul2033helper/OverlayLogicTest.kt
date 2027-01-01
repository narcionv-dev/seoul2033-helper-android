package com.kkabi.seoul2033helper

import android.app.Service
import android.view.WindowManager
import com.kkabi.seoul2033helper.floating.OverlayConfig
import com.kkabi.seoul2033helper.floating.OverlaySessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class OverlayLogicTest {

    // ---------------------------------------------------------------- 상태 기계

    @Test
    fun defaultStateIsOffAndWindowIsNotFocusable() {
        val state = OverlaySessionState()
        assertFalse(state.running)
        assertFalse(state.expanded)
        assertFalse(state.inputFocused)
        val flags = state.windowFlags()
        assertEquals(OverlayConfig.BASE_FLAGS, flags)
        assertTrue("기본 플래그에는 FLAG_NOT_FOCUSABLE 이 있어야 합니다", flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
        assertTrue("기본 플래그에는 FLAG_NOT_TOUCH_MODAL 이 있어야 합니다", flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0)
        // 전체화면·터치투과 우회 플래그 없음
        assertTrue(flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0)
        assertEquals(Service.START_NOT_STICKY, OverlayConfig.START_MODE)
    }

    @Test
    fun permissionDeniedNeverStartsAndDuplicatesAreIgnored() {
        val state = OverlaySessionState()
        assertFalse(state.tryStart(hasPermission = false))
        assertFalse(state.running)
        // 카드 조작도 동작하지 않음
        assertFalse(state.toggleCard())
        assertFalse(state.requestInputFocus())

        assertTrue(state.tryStart(hasPermission = true))
        assertTrue(state.running)
        // 중복 시작 방지
        assertFalse(state.tryStart(hasPermission = true))
        assertEquals(1, if (state.running) 1 else 0)
    }

    @Test
    fun focusFlagsTransitionOnSearchEntryAndExit() {
        val state = OverlaySessionState()
        state.tryStart(hasPermission = true)
        assertTrue(state.toggleCard())
        assertFalse("카드만 펼쳐진 기본 상태는 포커스 없음", state.inputFocused)

        assertTrue(state.requestInputFocus())
        val focusedFlags = state.windowFlags()
        assertEquals(OverlayConfig.FOCUSED_FLAGS, focusedFlags)
        assertEquals("포커스 중에는 FLAG_NOT_FOCUSABLE 해제", 0, focusedFlags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        assertTrue(focusedFlags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL != 0)

        state.releaseInputFocus()
        assertEquals("포커스 해제 시 즉시 기본 플래그 복원", OverlayConfig.BASE_FLAGS, state.windowFlags())
        assertTrue(state.windowFlags() and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE != 0)
    }

    @Test
    fun collapseAndCloseRestoreBaseFlags() {
        val state = OverlaySessionState()
        state.tryStart(hasPermission = true)
        state.toggleCard()
        state.requestInputFocus()
        assertTrue(state.onBack()) // 포커스 중 Back 소비 -> 포커스만 해제
        assertFalse(state.inputFocused)
        assertTrue(state.expanded) // 카드는 유지
        assertEquals(OverlayConfig.BASE_FLAGS, state.windowFlags())

        // 포커스가 없을 때 Back 은 소비하지 않는다(게임의 Back 유지)
        assertFalse(state.onBack())

        // 접기: 포커스·펼침 모두 해제
        state.requestInputFocus()
        state.collapse()
        assertFalse(state.expanded)
        assertFalse(state.inputFocused)
        assertEquals(OverlayConfig.BASE_FLAGS, state.windowFlags())
        // 접힌 상태에서는 입력 포커스 요청 불가
        assertFalse(state.requestInputFocus())
    }

    @Test
    fun backIsConsumedOnlyWhileOverlayHasFocus() {
        val state = OverlaySessionState()
        assertFalse(OverlayConfig.backConsumedByOverlay(state.inputFocused))
        state.tryStart(hasPermission = true)
        state.toggleCard()
        assertFalse(OverlayConfig.backConsumedByOverlay(state.inputFocused))
        assertFalse(state.onBack())
        state.requestInputFocus()
        assertTrue(OverlayConfig.backConsumedByOverlay(state.inputFocused))
        assertTrue(state.onBack())
        assertFalse(OverlayConfig.backConsumedByOverlay(state.inputFocused))
    }

    @Test
    fun permissionLostOrStopCleansState() {
        val state = OverlaySessionState()
        state.tryStart(hasPermission = true)
        state.toggleCard()
        state.requestInputFocus()
        assertFalse(state.onPermissionLost(hasPermission = true))
        assertTrue(state.running)

        assertTrue(state.onPermissionLost(hasPermission = false))
        assertFalse(state.running)
        assertFalse(state.expanded)
        assertFalse(state.inputFocused)
        assertEquals(OverlayConfig.BASE_FLAGS, state.windowFlags())

        state.tryStart(hasPermission = true)
        state.toggleCard()
        state.stop()
        assertFalse(state.running)
        assertFalse(state.toggleCard())
        assertEquals(OverlayConfig.BASE_FLAGS, state.windowFlags())
    }

    // ---------------------------------------------------------------- 위치 보정

    @Test
    fun clampPositionKeepsBubbleInsideScreenBounds() {
        // 화면 밖으로 완전히 사라지지 않는다
        val (negX, negY) = OverlayConfig.clampPosition(-500, -500, 100, 100, 1080, 1920, topInset = 80, bottomInset = 40)
        assertEquals(0, negX)
        assertEquals(80, negY)

        val (maxX, maxY) = OverlayConfig.clampPosition(5000, 5000, 100, 100, 1080, 1920, topInset = 80, bottomInset = 40)
        assertEquals(980, maxX)
        assertEquals(1920 - 40 - 100, maxY)

        // 화면보다 큰 뷰는 0/최소값으로 보정
        val (bigX, bigY) = OverlayConfig.clampPosition(50, 50, 2000, 3000, 1080, 1920, topInset = 80, bottomInset = 40)
        assertEquals(0, bigX)
        assertEquals(80, bigY)

        // 안쪽 좌표는 그대로
        val (sameX, sameY) = OverlayConfig.clampPosition(200, 300, 100, 100, 1080, 1920, topInset = 80, bottomInset = 40)
        assertEquals(200, sameX)
        assertEquals(300, sameY)
    }

    // ---------------------------------------------------------------- 비율 저장·복원

    @Test
    fun bubblePositionIsSavedAsRatioOfUsableAreaAndRestoredProportionally() {
        val size = 150
        val top = 80
        val bottom = 60
        // 세로 화면 1080x1920, 사용 가능 영역 x [0, 930], y [80, 1710]
        val (rx, ry) = OverlayConfig.positionToRatio(
            x = 540, y = 900, viewWidth = size, viewHeight = size,
            screenWidth = 1080, screenHeight = 1920, topInset = top, bottomInset = bottom
        )
        assertEquals(540f / 930f, rx, 1e-6f)
        assertEquals((900 - 80).toFloat() / (1710 - 80).toFloat(), ry, 1e-6f)
        assertTrue(OverlayConfig.isValidRatio(rx))
        assertTrue(OverlayConfig.isValidRatio(ry))

        // 가로 화면 1920x1080 으로 회전: 같은 비율이 새 사용 가능 영역에 비례해 복원된다
        val restored = OverlayConfig.ratioToPosition(
            rx, ry, size, size, screenWidth = 1920, screenHeight = 1080, topInset = top, bottomInset = bottom
        )
        assertTrue(restored != null)
        val (x2, y2) = restored!!
        // 사용 가능 영역 x [0, 1770], y [80, 870]
        assertEquals(1770f * rx, x2.toFloat(), 1.5f)
        assertEquals(80f + 790f * ry, y2.toFloat(), 1.5f)
        assertTrue(x2 in 0..(1920 - size))
        assertTrue(y2 in top..(1080 - bottom - size))

        // 복원 후 다시 비율을 계산해도 원래 비율과 같다(왕복 보존)
        val (rx2, ry2) = OverlayConfig.positionToRatio(
            x2, y2, size, size, 1920, 1080, top, bottom
        )
        assertEquals(rx, rx2, 0.002f)
        assertEquals(ry, ry2, 0.002f)
    }

    @Test
    fun rotationClampsExtremeRatiosInsideNewBoundsAndSystemInsets() {
        val size = 150
        val top = 90
        val bottom = 70
        // 세로 화면 오른쪽 아래 끝(비율 1,1)
        val (maxX, maxY) = OverlayConfig.ratioToPosition(
            1f, 1f, size, size, 1080, 1920, top, bottom
        )!!
        assertEquals(1080 - size, maxX)
        assertEquals(1920 - bottom - size, maxY)

        // 작은 가로 화면(800x400, 큰 인셋)으로 바뀌어도 경계/인셋 안으로 clamp
        val (lx, ly) = OverlayConfig.ratioToPosition(
            1f, 1f, size, size, 800, 400, topInset = 60, bottomInset = 50
        )!!
        assertEquals(800 - size, lx)
        assertEquals(400 - 50 - size, ly)
        assertTrue(ly >= 60)

        // 화면이 뷰보다 작아도 예외 없이 안전한 좌표를 돌려준다
        val (sx, sy) = OverlayConfig.ratioToPosition(
            0.5f, 0.5f, size, size, 100, 100, topInset = 80, bottomInset = 40
        )!!
        assertEquals(0, sx)
        assertEquals(80, sy)

        // 왼쪽 위 끝(비율 0,0)은 상태바 인셋 아래에서 시작한다
        val (ox, oy) = OverlayConfig.ratioToPosition(0f, 0f, size, size, 1080, 1920, top, bottom)!!
        assertEquals(0, ox)
        assertEquals(top, oy)
    }

    @Test
    fun missingOrInvalidSavedRatioFallsBackToClampedDefaultPosition() {
        val size = 150
        val sw = 1080
        val sh = 1920
        val top = 80
        val bottom = 60
        val defaultX = 24
        val defaultY = 480

        // 레거시 px 키만 남아 비율 값이 없는 경우(null) -> 기본 위치
        assertEquals(
            defaultX to defaultY,
            OverlayConfig.restorePosition(null, null, size, size, sw, sh, top, bottom, defaultX, defaultY)
        )
        // NaN / 무한대 / 0..1 범위 밖 -> 기본 위치
        assertEquals(defaultX to defaultY, OverlayConfig.restorePosition(Float.NaN, 0.5f, size, size, sw, sh, top, bottom, defaultX, defaultY))
        assertEquals(defaultX to defaultY, OverlayConfig.restorePosition(0.5f, Float.NaN, size, size, sw, sh, top, bottom, defaultX, defaultY))
        assertEquals(defaultX to defaultY, OverlayConfig.restorePosition(Float.POSITIVE_INFINITY, 0.5f, size, size, sw, sh, top, bottom, defaultX, defaultY))
        assertEquals(defaultX to defaultY, OverlayConfig.restorePosition(-0.01f, 0.5f, size, size, sw, sh, top, bottom, defaultX, defaultY))
        assertEquals(defaultX to defaultY, OverlayConfig.restorePosition(0.5f, 1.5f, size, size, sw, sh, top, bottom, defaultX, defaultY))

        // 잘못된 비율은 null 을 돌려준다
        assertNull(OverlayConfig.ratioToPosition(Float.NaN, 0.5f, size, size, sw, sh, top, bottom))
        assertNull(OverlayConfig.ratioToPosition(null, 0.5f, size, size, sw, sh, top, bottom))
        assertNull(OverlayConfig.ratioToPosition(1.2f, 0.5f, size, size, sw, sh, top, bottom))

        // 기본 위치 자체가 화면 밖이거나 인셋 안이어도 clamp 된 안전 좌표로 폴백
        val (fx, fy) = OverlayConfig.restorePosition(null, null, size, size, sw, sh, top, bottom, 99999, 99999)
        assertEquals(sw - size, fx)
        assertEquals(sh - bottom - size, fy)
        val (nx, ny) = OverlayConfig.restorePosition(null, null, size, size, sw, sh, top, bottom, -500, -500)
        assertEquals(0, nx)
        assertEquals(top, ny)
    }

    @Test
    fun ratioSaveClampsOutOfBoundsPositionsAndHandlesZeroSpan() {
        // 화면 밖 좌표는 clamp 후 비율로 저장된다
        val (rx, ry) = OverlayConfig.positionToRatio(-500, 99999, 150, 150, 1080, 1920, 80, 60)
        assertEquals(0f, rx, 0f)
        assertEquals(1f, ry, 0f)
        // 뷰가 화면보다 커서 여유 폭/높이가 0이면 NaN 없이 0f
        val (zx, zy) = OverlayConfig.positionToRatio(10, 10, 3000, 3000, 1080, 1920, 80, 60)
        assertEquals(0f, zx, 0f)
        assertEquals(0f, zy, 0f)

        assertTrue(OverlayConfig.isValidRatio(0f))
        assertTrue(OverlayConfig.isValidRatio(0.5f))
        assertTrue(OverlayConfig.isValidRatio(1f))
        assertFalse(OverlayConfig.isValidRatio(null))
        assertFalse(OverlayConfig.isValidRatio(Float.NaN))
        assertFalse(OverlayConfig.isValidRatio(Float.POSITIVE_INFINITY))
        assertFalse(OverlayConfig.isValidRatio(Float.NEGATIVE_INFINITY))
        assertFalse(OverlayConfig.isValidRatio(-0.01f))
        assertFalse(OverlayConfig.isValidRatio(1.01f))
    }

    // ---------------------------------------------------------------- IME 인셋 카드 이동

    @Test
    fun cardYForImeKeepsPositionWithZeroImeAndMovesCardAboveKeyboard() {
        // 키보드 없음: 경계 안의 원래 y 유지
        assertEquals(400, OverlayConfig.cardYForIme(400, 420, 1920, 0, 80, 60))
        // 일반 키보드(800px): 카드 아래가 키보드 위(여백 8px 포함)에 오도록 위로 이동
        assertEquals(692, OverlayConfig.cardYForIme(900, 420, 1920, 800, 80, 60, extraMargin = 8))
        // 이미 키보드 위쪽에 있는 카드는 그대로
        assertEquals(200, OverlayConfig.cardYForIme(200, 420, 1920, 800, 80, 60, extraMargin = 8))
        // 키보드가 내려가면(ime=0) 원래 기준 위치로 돌아간다
        assertEquals(900, OverlayConfig.cardYForIme(900, 420, 1920, 0, 80, 60, extraMargin = 8))
        // 과도하게 큰 키보드: topInset 아래로 clamp 되어 카드가 화면 위쪽에 붙는다
        assertEquals(80, OverlayConfig.cardYForIme(900, 420, 1920, 5000, 80, 60, extraMargin = 8))
        // 카드가 화면보다 큰 경우도 topInset 으로 안전하게 clamp
        assertEquals(80, OverlayConfig.cardYForIme(400, 420, 300, 200, 80, 60, extraMargin = 8))
        // 음수 IME/여백은 0으로 취급
        assertEquals(400, OverlayConfig.cardYForIme(400, 420, 1920, -100, 80, 60, extraMargin = -8))
        // desiredY 가 topInset 보다 위여도 topInset 아래로 clamp
        assertEquals(80, OverlayConfig.cardYForIme(0, 420, 1920, 0, 80, 60))
    }

    @Test
    fun usableAreaExcludesLeftRightCutoutInsets() {
        // 가로 화면 좌우 컷아웃: minX/maxX 가 컷아웃 안쪽으로 들어온다
        val area = OverlayConfig.usableArea(150, 150, 2400, 1080, 0, 60, leftInset = 100, rightInset = 80)
        assertEquals(100, area.minX)
        assertEquals(2400 - 80 - 150, area.maxX)
        val (cx, _) = OverlayConfig.clampPosition(
            0, 100, 150, 150, 2400, 1080, 0, 60, leftInset = 100, rightInset = 80
        )
        assertEquals(100, cx)
        val (rx, _) = OverlayConfig.positionToRatio(
            100, 100, 150, 150, 2400, 1080, 0, 60, leftInset = 100, rightInset = 80
        )
        assertEquals(0f, rx, 0f)
        // 컷아웃이 화면보다 커도 minX 아래로 내려가지 않는다
        val squeezed = OverlayConfig.usableArea(150, 150, 300, 1080, 0, 60, leftInset = 200, rightInset = 200)
        assertEquals(200, squeezed.minX)
        assertEquals(200, squeezed.maxX)
    }

    @Test
    fun cardSizeShrinksForLandscapeAndIme() {
        // 세로 큰 화면: 최대 높이 유지
        assertEquals(1102, OverlayConfig.cardHeightFor(2400, 80, 60, 0, 1102, 630, extraMargin = 63))
        // 가로 화면(높이 1080): 화면 안에 들어오게 축소
        assertEquals(1080 - 0 - 60 - 63, OverlayConfig.cardHeightFor(1080, 0, 60, 0, 1102, 630, extraMargin = 63))
        // 키보드 표시 중: 키보드 위 공간만큼 축소, 최소 높이 아래로는 안 내려감
        assertEquals(2400 - 80 - 1400 - 63, OverlayConfig.cardHeightFor(2400, 80, 60, 1400, 1102, 630, extraMargin = 63))
        assertEquals(630, OverlayConfig.cardHeightFor(1080, 0, 60, 900, 1102, 630, extraMargin = 63))
        // 너비: 좌우 컷아웃 제외
        assertEquals(2400 - 100 - 80 - 42, OverlayConfig.cardWidthFor(2400, 100, 80, 3000, 630, extraMargin = 42))
        assertEquals(840, OverlayConfig.cardWidthFor(2400, 100, 80, 840, 630, extraMargin = 42))
    }

    @Test
    fun imeHeightFromVisibleFrameFallback() {
        // 키보드 없음: 내비게이션 인셋만큼만 줄어든 경우 0
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(2400, 2340, 60))
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(2400, 2400, 60))
        // 키보드 표시: 줄어든 높이에서 내비게이션 인셋을 뺀 나머지가 IME 높이
        assertEquals(840, OverlayConfig.imeHeightFromVisibleFrame(2400, 1500, 60))
        // 비정상 입력은 0
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(0, 0, 60))
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(2400, 0, 60))
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(2400, 3000, 60))
        // 음수 인셋은 0으로 취급
        assertEquals(900, OverlayConfig.imeHeightFromVisibleFrame(2400, 1500, -60))
    }

    @Test
    fun imeHeightFromVisibleFrameTreatsTallNavigationBarAsZeroWithoutKeyboard() {
        // 밀도 3배 기기: 내비게이션 바 48dp = 144px (기존 고정 dp(16) = 48px 보다 큼)
        val density = 3
        val navBar = 48 * density
        val screenHeight = 2400
        val keyboard = 900
        // 키보드 없음: 보이는 영역이 내비바 높이만큼만 줄어들면 IME 높이는 0 이어야 한다
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(screenHeight, screenHeight - navBar, navBar))
        // 제스처 내비게이션 바(24dp = 72px)처럼 dp(16) 보다 큰 경우도 키보드 없음 → 0
        val gestureNav = 24 * density
        assertEquals(0, OverlayConfig.imeHeightFromVisibleFrame(screenHeight, screenHeight - gestureNav, gestureNav))
        // 키보드 있음: 축소분에서 내비바 높이를 제외한 키보드 높이만 돌려준다(내비바 중복 가산 없음)
        assertEquals(
            keyboard,
            OverlayConfig.imeHeightFromVisibleFrame(screenHeight, screenHeight - navBar - keyboard, navBar)
        )
        // 가로 화면처럼 화면 높이가 작을 때도 같은 규칙이 유지된다
        val landscapeHeight = 1080
        val landscapeKeyboard = 450
        assertEquals(
            landscapeKeyboard,
            OverlayConfig.imeHeightFromVisibleFrame(
                landscapeHeight, landscapeHeight - navBar - landscapeKeyboard, navBar
            )
        )
    }

    // ---------------------------------------------------------------- Manifest 정적 검증

    private fun parseManifest(): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        return factory.newDocumentBuilder().parse(TestData.manifestFile)
    }

    private fun androidAttr(el: Element, localName: String): String =
        el.getAttributeNS("http://schemas.android.com/apk/res/android", localName)

    @Test
    fun manifestHasNoForbiddenPermissionsOrComponents() {
        val doc = parseManifest()
        val activePermissions = mutableSetOf<String>()
        val removedPermissions = mutableSetOf<String>()
        val permissionNodes = doc.getElementsByTagName("uses-permission")
        for (i in 0 until permissionNodes.length) {
            val el = permissionNodes.item(i) as Element
            val name = androidAttr(el, "name")
            val node = el.getAttributeNS("http://schemas.android.com/tools", "node")
            if (node == "remove") removedPermissions.add(name) else activePermissions.add(name)
        }
        assertEquals(
            setOf(
                "android.permission.SYSTEM_ALERT_WINDOW",
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
                "android.permission.POST_NOTIFICATIONS"
            ),
            activePermissions
        )
        // 실제 부여되는 권한 중 금지 계열 없음
        for (p in activePermissions) {
            assertFalse("네트워크 권한 금지: $p", p.contains("INTERNET") || p.contains("NETWORK"))
            assertFalse("접근성 권한 금지: $p", p.uppercase().contains("ACCESSIBILITY"))
            assertFalse("화면 캡처 권한 금지: $p", p.uppercase().contains("MEDIA_PROJECTION"))
            assertFalse("카메라/마이크/위치/저장소 금지: $p", p.contains("CAMERA") || p.contains("RECORD_AUDIO") || p.contains("LOCATION") || p.contains("STORAGE"))
        }
        // INTERNET 등은 병합 시 제거 지시(tools:node=remove)로만 등장해야 한다
        assertTrue(removedPermissions.contains("android.permission.INTERNET"))

        val services = doc.getElementsByTagName("service")
        assertEquals("플로팅 서비스 1개만 선언", 1, services.length)
        val service = services.item(0) as Element
        assertEquals("false", androidAttr(service, "exported"))
        assertTrue(androidAttr(service, "foregroundServiceType").split("|").contains("specialUse"))
        assertFalse(androidAttr(service, "name").contains("AccessibilityService"))
        assertFalse(androidAttr(service, "name").contains("MediaProjection"))

        var hasSpecialUseProperty = false
        val children = service.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node is Element && node.tagName == "property") {
                if (androidAttr(node, "name") == "android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" &&
                    androidAttr(node, "value").isNotBlank()
                ) {
                    hasSpecialUseProperty = true
                }
            }
        }
        assertTrue("PROPERTY_SPECIAL_USE_FGS_SUBTYPE 선언이 있어야 합니다", hasSpecialUseProperty)

        assertEquals("부팅·자동 시작 리시버 금지", 0, doc.getElementsByTagName("receiver").length)
        val actions = doc.getElementsByTagName("action")
        for (i in 0 until actions.length) {
            val name = androidAttr(actions.item(i) as Element, "name")
            assertFalse("BOOT_COMPLETED 로 자동 시작 금지", name.contains("BOOT_COMPLETED"))
        }
        val activities = doc.getElementsByTagName("activity")
        assertEquals(1, activities.length)
        assertEquals("true", androidAttr(activities.item(0) as Element, "exported"))
    }

    // ---------------------------------------------------------------- 소스 정적 검증

    private fun mainSourceFiles(): List<File> {
        val dir = File(TestData.root, "app/src/main/java")
        return dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun sourcesUseNoAccessibilityCaptureOrNetworkApis() {
        val files = mainSourceFiles()
        assertTrue(files.isNotEmpty())
        for (file in files) {
            val text = file.readText()
            assertFalse("${file.name}: 접근성 서비스 import 금지", text.contains("import android.accessibilityservice"))
            assertFalse("${file.name}: MediaProjection import 금지", text.contains("import android.media.projection"))
            assertFalse("${file.name}: 화면 캡처 클래스 금지", text.contains("createScreenCaptureIntent"))
            assertFalse("${file.name}: 네트워크 코드 금지", text.contains("HttpURLConnection") || text.contains("java.net.") || text.contains("import okhttp"))
            assertFalse("${file.name}: 부팅 리시버 금지", text.contains("BOOT_COMPLETED"))
        }
    }

    @Test
    fun floatingServiceBannersOnlyBubbleOrCardBoundsAndUsesSafeRemoval() {
        val serviceFile = File(TestData.root, "app/src/main/java/com/kkabi/seoul2033helper/floating/FloatingOverlayService.kt")
        val text = serviceFile.readText()
        // TYPE_APPLICATION_OVERLAY 사용, 전체화면/투명 우회 플래그 없음
        assertTrue(text.contains("TYPE_APPLICATION_OVERLAY"))
        assertFalse(text.contains("FLAG_LAYOUT_NO_LIMITS"))
        assertFalse(text.contains("FLAG_FULLSCREEN"))
        assertFalse(text.contains("FLAG_NOT_TOUCHABLE"))
        assertFalse("WindowManager.LayoutParams 에 MATCH_PARENT 크기를 주지 않는다", text.contains("WindowManager.LayoutParams.MATCH_PARENT"))
        // 버블(56dp)과 카드(고정폭·고정높이)는 작은 bounds 로만 생성
        assertTrue(text.contains("newOverlayParams(size, size)"))
        assertTrue(text.contains("newOverlayParams(cardWidth, cardHeight)"))
        // 안전 해제: removeViewImmediate
        assertTrue(text.contains("removeViewImmediate"))
        // 알림바 중지 액션 + 닫기
        assertTrue(text.contains("OverlayConfig.ACTION_STOP"))
        assertTrue(text.contains("addAction(0, \"중지\""))
        // START_NOT_STICKY + 중복 시작 방지
        assertTrue(text.contains("OverlayConfig.START_MODE"))
        assertTrue(text.contains("state.tryStart(true)"))
        // 포커스 플래그 전환
        assertTrue(text.contains("state.windowFlags()"))
    }

    @Test
    fun floatingServiceStoresRatioPositionHandlesImeInsetsAndUsesClearLabels() {
        val serviceFile = File(TestData.root, "app/src/main/java/com/kkabi/seoul2033helper/floating/FloatingOverlayService.kt")
        val text = serviceFile.readText()
        // 위치는 비율 키로만 Float 저장, 절대 px 키/불리언(enabled) 저장 없음
        assertTrue(text.contains("OverlayConfig.KEY_POS_X_RATIO"))
        assertTrue(text.contains("OverlayConfig.KEY_POS_Y_RATIO"))
        assertTrue(text.contains("putFloat(OverlayConfig.KEY_POS_X_RATIO"))
        assertTrue(text.contains("putFloat(OverlayConfig.KEY_POS_Y_RATIO"))
        assertFalse("절대 px 위치를 저장하지 않는다", text.contains("putInt("))
        assertFalse("자동 시작 상태(enabled)를 저장하지 않는다", text.contains("putBoolean("))
        // 회전/해상도 변경 시 비율로 다시 배치
        assertTrue(text.contains("OverlayConfig.ratioToPosition("))
        // IME 인셋 처리: 리스너 + WindowInsetsControllerCompat + ime() 타입
        assertTrue(text.contains("ViewCompat.setOnApplyWindowInsetsListener"))
        assertTrue(text.contains("WindowInsetsCompat.Type.ime()"))
        assertTrue(text.contains("WindowInsetsControllerCompat"))
        assertTrue(text.contains("applyImeInset("))
        // 카드 헤더 라벨: 카드 닫기(버블로) / 전체 끄기 구분
        assertTrue(text.contains("text = \"버블로\""))
        assertTrue(text.contains("카드 닫기(버블로)"))
        assertTrue(text.contains("text = \"전체 끄기\""))
        assertTrue(text.contains("contentDescription = \"전체 끄기 — 플로팅 참고창 서비스 중지 및 모든 창 제거\""))
    }

    @Test
    fun api26to29VisibleFrameFallbackResyncsOnGlobalLayoutWithChangeGuard() {
        val serviceFile = File(TestData.root, "app/src/main/java/com/kkabi/seoul2033helper/floating/FloatingOverlayService.kt")
        val text = serviceFile.readText()
        // 키보드 자체 숨김 버튼(⌄)으로 닫힌 경우를 잡기 위한 레이아웃 변화 리스너
        assertTrue(text.contains("ViewTreeObserver.OnGlobalLayoutListener"))
        assertTrue(text.contains("addOnGlobalLayoutListener"))
        assertTrue(text.contains("removeOnGlobalLayoutListener"))
        // 계산값이 현재 적용 중인 높이와 다를 때만 applyImeInset 호출(무한 레이아웃 루프 방지)
        assertTrue(
            Regex("""if\s*\(\s*imeHeight\s*!=\s*imeHeightPx\s*\)\s*applyImeInset\(imeHeight\)""").containsMatchIn(text)
        )
        // API 30+ 는 IME 인셋을 그대로 쓰므로 API 26~29 에서만 리스너를 단다
        val attachBody = text.substringAfter("private fun attachImeLayoutListener(")
            .substringBefore("private fun detachImeLayoutListener()")
        assertTrue(attachBody.contains("Build.VERSION.SDK_INT >= Build.VERSION_CODES.R"))
        assertTrue("attachImeLayoutListener 에서 리스너 등록", attachBody.contains("observer.addOnGlobalLayoutListener(listener)"))
        val detachBody = text.substringAfter("private fun detachImeLayoutListener()")
            .substringBefore("private fun visibleFrameImeHeight(")
        assertTrue("detachImeLayoutListener 에서 리스너 해제", detachBody.contains("observer.removeOnGlobalLayoutListener(listener)"))
        // 리스너 해제 지점: 카드 제거(hideCard)·포커스 해제(releaseSearchFocus)·서비스 종료(stopOverlay/onDestroy)
        val showBody = text.substringAfter("private fun showCard()").substringBefore("private fun applyImeInset(")
        assertTrue("showCard 에서 리스너 등록", showBody.contains("attachImeLayoutListener(card)"))
        val hideBody = text.substringAfter("private fun hideCard()").substringBefore("private fun removeWindowSafe(")
        assertTrue("hideCard 에서 리스너 해제", hideBody.contains("detachImeLayoutListener()"))
        val releaseBody = text.substringAfter("private fun releaseSearchFocus()").substringBefore("private fun hideKeyboard()")
        assertTrue("releaseSearchFocus 에서 리스너 해제", releaseBody.contains("detachImeLayoutListener()"))
        val stopBody = text.substringAfter("private fun stopOverlay()").substringBefore("override fun onDestroy()")
        assertTrue("stopOverlay 에서 리스너 해제", stopBody.contains("detachImeLayoutListener()"))
        val destroyBody = text.substringAfter("override fun onDestroy()").substringBefore("companion object")
        assertTrue("onDestroy 에서 리스너 해제", destroyBody.contains("detachImeLayoutListener()"))
    }
}
