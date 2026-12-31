package com.kkabi.seoul2033helper

import android.app.Service
import android.view.WindowManager
import com.kkabi.seoul2033helper.floating.OverlayConfig
import com.kkabi.seoul2033helper.floating.OverlaySessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
