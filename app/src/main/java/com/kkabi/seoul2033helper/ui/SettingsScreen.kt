package com.kkabi.seoul2033helper.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.seoul2033helper.BuildConfig
import com.kkabi.seoul2033helper.data.IssueStage
import com.kkabi.seoul2033helper.data.LoadReport
import com.kkabi.seoul2033helper.records.EstimateCalculator

@Composable
fun SettingsScreen(
    state: HelperState,
    hasOverlayPermission: Boolean,
    floatingRunning: Boolean,
    overlayDeniedNotice: Boolean,
    notifPermissionGranted: Boolean,
    onEnableFloating: () -> Unit,
    onDisableFloating: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit
) {
    val report = state.loadReport
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 뒤로") }
            Text("진단 · 설정", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        // ------------------------- 앱 정보 -------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("앱 정보", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("앱 버전: ${BuildConfig.VERSION_NAME} (versionCode ${BuildConfig.VERSION_CODE})")
                Text("테스트 빌드 여부: " + if (BuildConfig.DEBUG) "예 — 테스트(debug) 빌드" else "아니오 — release 빌드")
                Text("데이터 schemaVersion: 1 (스키마 v2 확정본 · 필드명·타입·의미 변경 없음)")
                Text(
                    "로컬 JSON 자산만 사용합니다. 로그인·백엔드·외부 API·네트워크 권한이 없습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ------------------------- 데이터 진단 -------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("데이터 진단", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("전체 JSON 수: ${report.totalJson}")
                Text("정상 로드 수: ${report.loadedCount}")
                Text("제외 수: ${report.excludedCount}")
                Text("검증 실패 수: ${report.validationFailedCount}")
                Text(
                    "마지막 데이터 검증 결과: " + if (report.lastValidationPassed) {
                        "통과 — 로드한 모든 파일이 스키마·로더 규칙을 만족했습니다"
                    } else {
                        "일부 파일 제외 — 스키마 실패 ${report.schemaFailed} · 파싱 실패 ${report.parseFailed} · 로더 규칙 실패 ${report.loaderFailed}"
                    }
                )
                Text(
                    "런타임 검증: JSON Schema Draft 2020-12 동등 규칙 + 날짜 format 검증(2026-02-31 거부). " +
                        "Python Draft202012Validator + FormatChecker 반복 검증 스크립트가 같은 픽스처 18개로 대조합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.issues.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text("제외된 파일과 오류", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    for (issue in report.issues) {
                        val stageLabel = when (issue.stage) {
                            IssueStage.PARSE -> "파싱 오류"
                            IssueStage.SCHEMA -> "스키마 검증 실패"
                            IssueStage.LOADER -> "로더 규칙 위반"
                        }
                        Text(
                            text = "· ${issue.fileName} [$stageLabel] ${issue.messages.joinToString(" / ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                if (report.loadedFiles.isNotEmpty()) {
                    Text(
                        "로드된 파일: ${report.loadedFiles.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ------------------------- 가중 추정 k -------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("가중 추정 k", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { state.updateK(state.k - 1) }) { Text("−") }
                    Text(
                        text = "  k = ${state.k}  ",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedButton(onClick = { state.updateK(state.k + 1) }) { Text("+") }
                    TextButton(onClick = { state.updateK(EstimateCalculator.DEFAULT_K) }) { Text("기본 10") }
                }
                Text(
                    "k=10 은 잠정 기본값입니다. weighted = (k×p0 + 성공)/(k + 시도), p0 = guide/100.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ------------------------- 수동 플로팅 참고창 -------------------------
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("수동 플로팅 참고창", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("기본값: OFF (켜더라도 재부팅·프로세스 재시작 뒤 자동으로 켜지지 않습니다)")
                Text("다른 앱 위에 표시 권한: " + if (hasOverlayPermission) "허용됨" else "허용되지 않음")
                Text("실행 상태: " + if (floatingRunning) "켜짐" else "꺼짐")

                if (overlayDeniedNotice) {
                    Text(
                        "권한이 허용되지 않아 플로팅을 켜지 않았습니다. 권한 없이도 일반 화면·분할 화면 모드는 정상 동작합니다.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (floatingRunning) {
                        Button(onClick = onDisableFloating) { Text("플로팅 참고창 끄기") }
                    } else {
                        Button(onClick = onEnableFloating) { Text("플로팅 참고창 켜기") }
                    }
                }

                if (!hasOverlayPermission) {
                    Text(
                        "‘켜기’를 누르면 ‘다른 앱 위에 표시’ 설정 화면으로 이동합니다. 권한을 허용하고 돌아오면 켜집니다. " +
                            "허용하지 않아도 앱은 크래시 없이 일반·분할 화면 모드로 정상 동작합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPermissionGranted) {
                    Text(
                        "알림 권한이 허용되지 않았습니다. 플로팅 참고창 자체는 동작하지만, 플랫폼 제한으로 알림바의 " +
                            "중지 액션이 보이지 않을 수 있습니다. 카드 안의 ‘전체 끄기’ 버튼으로 언제든 끌 수 있습니다. " +
                            "같은 권한을 반복해서 자동 요청하지 않습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = onRequestNotificationPermission) { Text("알림 권한 허용하기") }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "· 버블(33)을 드래그하면 이동하고 위치를 화면 비율로 기기에 저장해 회전·해상도가 바뀌어도 화면 안에 복원합니다. 탭하면 미니 검색 카드를 엽니다.\n" +
                        "· 카드에서 사건·키워드·선택지를 검색하고 선택지 요약(필요 조건·확률 구분·결과 요약·출처)을 봅니다. 검색 입력 시 키보드 높이만큼 카드가 위로 올라갑니다.\n" +
                        "· 카드의 ‘버블로’는 카드만 접어 버블로 돌아가고(오버레이 유지), ‘전체 끄기’ 또는 알림바의 ‘중지’ 액션은 서비스를 완전히 중지합니다.\n" +
                        "· 게임 화면을 읽거나 분석하지 않으며 자동 클릭·자동 입력·OCR·화면 캡처·접근성 서비스를 쓰지 않습니다.\n" +
                        "· 창은 버블/카드 영역에만 존재하고, 기본 상태에서는 게임의 터치와 Back 키를 가로채지 않습니다.\n" +
                        "· Android 12+ 의 untrusted overlay 터치 제한은 존중하며 우회하지 않습니다. 기기·상황에 따라 " +
                        "오버레이 아래 터치가 제한될 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}
