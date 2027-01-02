package com.kkabi.seoul2033helper.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kkabi.seoul2033helper.floating.FloatingOverlayService
import com.kkabi.seoul2033helper.floating.OverlayConfig
import com.kkabi.seoul2033helper.storage.AppPrefKeys
import com.kkabi.seoul2033helper.storage.SharedPreferencesStore

sealed interface AppScreen {
    data object Home : AppScreen
    data class Detail(val eventId: String) : AppScreen
    data object Settings : AppScreen
    data object CommunityList : AppScreen
    data class EncounterDetail(val encounterId: String) : AppScreen
    data class NamuEncounterDetail(val encounterId: String) : AppScreen
    data class GuideDetail(val guideId: String) : AppScreen
}

@Composable
fun HelperApp(state: HelperState) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { SharedPreferencesStore(context) }

    var backStack by remember { mutableStateOf(listOf<AppScreen>(AppScreen.Home)) }
    val screen = backStack.last()
    fun navigate(target: AppScreen) {
        backStack = backStack + target
    }
    fun goBack() {
        if (backStack.size > 1) backStack = backStack.dropLast(1)
    }
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var floatingRunning by remember { mutableStateOf(FloatingOverlayService.isRunning) }
    var overlayDeniedNotice by remember { mutableStateOf(false) }
    var pendingOverlayStart by remember { mutableStateOf(false) }
    var notifGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // 결과 코드와 무관하게 ON_RESUME 에서 Settings.canDrawOverlays 를 다시 확인한다.
    }

    fun startFloatingService() {
        // Android 13+ 알림 권한은 사용자가 허용할 수 있는 별도 권한 — 거부해도 플로팅은 동작한다.
        // 거부 후 무한 재요청하지 않도록 요청 사실을 기기에 기록하고 한 번만 자동 요청한다.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
            val asked = prefs.getString(AppPrefKeys.NOTIF_PERMISSION_ASKED) == "true"
            if (!asked) {
                prefs.putString(AppPrefKeys.NOTIF_PERMISSION_ASKED, "true")
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        val intent = Intent(context, FloatingOverlayService::class.java).setAction(OverlayConfig.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
        floatingRunning = true
    }

    fun enableFloating() {
        if (FloatingOverlayService.isRunning) return
        if (!Settings.canDrawOverlays(context)) {
            pendingOverlayStart = true
            overlayDeniedNotice = false
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
            val launched = runCatching { overlaySettingsLauncher.launch(intent) }.isSuccess
            if (!launched) {
                pendingOverlayStart = false
                overlayDeniedNotice = true
            }
            return
        }
        overlayDeniedNotice = false
        startFloatingService()
    }

    fun disableFloating() {
        context.stopService(Intent(context, FloatingOverlayService::class.java))
        floatingRunning = false
    }

    fun requestNotificationPermission() {
        prefs.putString(AppPrefKeys.NOTIF_PERMISSION_ASKED, "true")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        state.load()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = Settings.canDrawOverlays(context)
                hasOverlayPermission = granted
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifGranted = ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
                val running = FloatingOverlayService.isRunning
                if (!granted && running) {
                    // 권한이 사라졌으면 서비스가 켜진 것처럼 표시하지 않고 안전하게 중지한다.
                    context.stopService(Intent(context, FloatingOverlayService::class.java))
                    floatingRunning = false
                } else {
                    floatingRunning = running
                }
                if (pendingOverlayStart) {
                    pendingOverlayStart = false
                    if (granted) {
                        overlayDeniedNotice = false
                        startFloatingService()
                    } else {
                        overlayDeniedNotice = true
                        floatingRunning = false
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val current = screen) {
            AppScreen.Home -> HomeScreen(
                state = state,
                onOpenEvent = { eventId -> navigate(AppScreen.Detail(eventId)) },
                onOpenSettings = { navigate(AppScreen.Settings) },
                onOpenCommunity = { navigate(AppScreen.CommunityList) },
                onOpenEncounter = { encounterId -> navigate(AppScreen.EncounterDetail(encounterId)) },
                onOpenNamuEncounter = { encounterId -> navigate(AppScreen.NamuEncounterDetail(encounterId)) },
                onOpenGuide = { guideId -> navigate(AppScreen.GuideDetail(guideId)) }
            )
            is AppScreen.Detail -> DetailScreen(
                state = state,
                eventId = current.eventId,
                onBack = { goBack() }
            )
            AppScreen.Settings -> SettingsScreen(
                state = state,
                hasOverlayPermission = hasOverlayPermission,
                floatingRunning = floatingRunning,
                overlayDeniedNotice = overlayDeniedNotice,
                notifPermissionGranted = notifGranted,
                onEnableFloating = { enableFloating() },
                onDisableFloating = { disableFloating() },
                onRequestNotificationPermission = { requestNotificationPermission() },
                onBack = { goBack() }
            )
            AppScreen.CommunityList -> CommunityListScreen(
                state = state,
                onOpenEncounter = { encounterId -> navigate(AppScreen.EncounterDetail(encounterId)) },
                onOpenNamuEncounter = { encounterId -> navigate(AppScreen.NamuEncounterDetail(encounterId)) },
                onOpenGuide = { guideId -> navigate(AppScreen.GuideDetail(guideId)) },
                onBack = { goBack() }
            )
            is AppScreen.EncounterDetail -> EncounterDetailScreen(
                state = state,
                encounterId = current.encounterId,
                onBack = { goBack() }
            )
            is AppScreen.NamuEncounterDetail -> NamuEncounterDetailScreen(
                state = state,
                encounterId = current.encounterId,
                onBack = { goBack() }
            )
            is AppScreen.GuideDetail -> GuideDetailScreen(
                state = state,
                guideId = current.guideId,
                onBack = { goBack() }
            )
        }
    }

    BackHandler(enabled = backStack.size > 1) {
        goBack()
    }
}
