package com.kkabi.seoul2033helper.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kkabi.seoul2033helper.data.Choice
import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.data.Requirement
import com.kkabi.seoul2033helper.records.AttemptRecord
import com.kkabi.seoul2033helper.records.EstimateCalculator
import com.kkabi.seoul2033helper.records.RequirementSnapshot
import com.kkabi.seoul2033helper.records.WeightedEstimate
import com.kkabi.seoul2033helper.records.formatPercent
import com.kkabi.seoul2033helper.records.formatPercentOrNone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailScreen(
    state: HelperState,
    eventId: String,
    onBack: () -> Unit
) {
    val event = state.loadReport.loaded.firstOrNull { it.id == eventId }
    if (event == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Text("사건을 찾을 수 없습니다: $eventId", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    val isFavorite = eventId in state.favoriteIds
    var deleteTarget by remember { mutableStateOf<AttemptRecord?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Spacer(Modifier.height(0.dp))
            Text(
                text = if (isFavorite) "★ 즐겨찾기 해제" else "☆ 즐겨찾기",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable { state.toggleFavorite(eventId) }
            )
        }

        Text(event.event.title, style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "게임 버전: ${event.event.version ?: "미상"} · 확인일: ${event.event.checkedAt}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "출처: ${event.event.source}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = "키워드: ${event.event.keywords.joinToString(", ")}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "※ 이 앱은 선택을 자동 추천하지 않습니다. 확률은 참고용이며 최종 판단은 사용자에게 있습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 가중 추정 k 조절 (잠정 기본 10)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("가중 추정 k (잠정 기본값 10)", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { state.updateK(state.k - 1) }) { Text("−") }
                    Text(
                        text = "  k = ${state.k}  ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(onClick = { state.updateK(state.k + 1) }) { Text("+") }
                    TextButton(onClick = { state.updateK(EstimateCalculator.DEFAULT_K) }) { Text("기본 10") }
                }
                Text(
                    text = "weighted = (k × p0 + 성공) / (k + 시도), p0 = guide / 100. " +
                        "10은 잠정 기본값이며 위 −/+ 로 바꿀 수 있습니다. k 가 클수록 공략 기준에 가깝게, " +
                        "작을수록 직접 기록에 가깝게 반영됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        for (choice in event.choices) {
            ChoiceCard(
                event = event,
                choice = choice,
                records = state.records,
                k = state.k,
                onAddAttempt = { success -> state.addAttempt(event, choice, success) },
                onToggleResult = { record -> state.toggleAttemptResult(record) },
                onDeleteRequest = { record -> deleteTarget = record }
            )
        }

        Spacer(Modifier.height(16.dp))
    }

    val target = deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("기록 삭제") },
            text = {
                Text(
                    "이 직접 시도 기록(‘${target.choiceLabel}’, " +
                        "${if (target.isSuccess) "성공" else "실패"} · ${formatTimestamp(target.recordedAt)})을 삭제할까요?"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    state.deleteAttempt(target.recordId)
                    deleteTarget = null
                }) { Text("삭제") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("취소") }
            }
        )
    }
}

/** @Composable 함수 밖에서 쓰는 최소 터치 영역 클릭 확장은 foundation.clickable 을 그대로 쓴다. */

@Composable
private fun ChoiceCard(
    event: EventFile,
    choice: Choice,
    records: List<AttemptRecord>,
    k: Int,
    onAddAttempt: (Boolean) -> Unit,
    onToggleResult: (AttemptRecord) -> Unit,
    onDeleteRequest: (AttemptRecord) -> Unit
) {
    val estimate = EstimateCalculator.estimate(event, choice, records, k)
    val choiceRecords = records.filter { it.eventId == event.id && it.choiceLabel == choice.label }
    // 확률 곡선 레벨 스텝퍼 상태(0..10, 기본 0). 곡선이 없는 선택지는 렌더링하지 않는다.
    var curveLevel by remember(event.id, choice.label) { mutableStateOf(CURVE_MIN_LEVEL) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 1. 선택지 문구
            Text(text = choice.label, style = MaterialTheme.typography.titleMedium)

            // 2. 필요 조건(능력·가젯·상태·칭호) 및 레벨
            Text(
                text = "필요 조건: ${requirementText(choice.requires)}",
                style = MaterialTheme.typography.bodyMedium
            )

            // 3. selectable 상태 (색상만으로 전달하지 않고 텍스트 상태를 함께 표시)
            val selectableColor = when (choice.selectable) {
                "green" -> Color(0xFF1B7F3B)
                "red" -> Color(0xFFB3261E)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = "선택 가능 상태: ${choice.selectableText}" + if (choice.outcome.oneTime) " · 1회성" else "",
                style = MaterialTheme.typography.bodyMedium,
                color = selectableColor,
                fontWeight = FontWeight.Bold
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 4. 확률별 분리 정보 — 절대 혼합/덮어쓰기 하지 않는다
            Text("확률 구분", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "① 게임 표시값(displayed): ${formatPercentOrNone(choice.chance.displayed)}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "② 공략 기준(guide): ${formatPercentOrNone(choice.chance.guide)}" +
                    (choice.chance.guide?.let { " · p0 = guide/100 = ${formatP0(it / 100.0)}" } ?: ""),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "   (공략 기준은 확정 진실·실측이 아니며 출처·확인일·게임 버전이 확인된 값입니다)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val measured = choice.chance.measured
            Text(
                text = "③ 기준 실측(measured, 스키마 값): " + if (measured.rate != null) {
                    "${formatPercent(measured.rate)} (표본 ${measured.samples}회)"
                } else {
                    "없음 (표본 ${measured.samples}회)"
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "④ 내 직접 기록(로컬 전용): " + localRecordText(estimate)
                    + if (estimate.excludedRecordCount > 0) {
                        " · 다른 게임 버전/조건 기록 ${estimate.excludedRecordCount}건은 합산하지 않고 분리"
                    } else "",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "⑤ 가중 추정: " + weightedShortText(estimate),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = weightedDetailText(estimate),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "확률 상태: ${choice.chance.status}" +
                    (choice.chance.note?.takeIf { it.isNotBlank() }?.let { " · 참고: $it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 4-1. 능력치 보정 확률 곡선(선택 필드) — 있을 때만 표시한다.
            val curve = choice.chance.curve
            if (curve != null) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("능력치 보정 확률 곡선", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    text = "${curve.stat} Lv.$curveLevel → ${curve.probabilityText(curveLevel)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { if (curveLevel > CURVE_MIN_LEVEL) curveLevel-- },
                        enabled = curveLevel > CURVE_MIN_LEVEL
                    ) { Text("−") }
                    Text(
                        text = "  Lv.$curveLevel  ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = { if (curveLevel < CURVE_MAX_LEVEL) curveLevel++ },
                        enabled = curveLevel < CURVE_MAX_LEVEL
                    ) { Text("+") }
                    TextButton(onClick = { curveLevel = CURVE_MIN_LEVEL }) { Text("Lv.0") }
                }
                Text(
                    text = "식: ${curve.formulaText} × 100% · Lv.$CURVE_MIN_LEVEL~$CURVE_MAX_LEVEL 범위, 0~100% 로 제한",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!curve.note.isNullOrBlank()) {
                    Text(
                        text = "곡선 메모: ${curve.note}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 5. 성공 보상/결과
            Text("성공 결과", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(choice.outcome.success.text.ifBlank { "(문구 없음)" }, style = MaterialTheme.typography.bodyMedium)
            if (choice.outcome.success.items.isNotEmpty()) {
                Text(
                    "보상: ${choice.outcome.success.items.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // 6. 실패 손실/결과
            Text("실패 결과", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(choice.outcome.failure.text.ifBlank { "(문구 없음)" }, style = MaterialTheme.typography.bodyMedium)
            if (choice.outcome.failure.items.isNotEmpty()) {
                Text(
                    "손실: ${choice.outcome.failure.items.joinToString(", ")}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            // 6-1. 다음 루트 (확인된 것만)
            if (!choice.outcome.nextSuccess.isNullOrBlank() || !choice.outcome.nextFailure.isNullOrBlank()) {
                Text("다음 루트", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (!choice.outcome.nextSuccess.isNullOrBlank()) {
                    Text("성공 후: ${choice.outcome.nextSuccess}", style = MaterialTheme.typography.bodyMedium)
                }
                if (!choice.outcome.nextFailure.isNullOrBlank()) {
                    Text("실패 후: ${choice.outcome.nextFailure}", style = MaterialTheme.typography.bodyMedium)
                }
            }

            // 7. 출처
            Text("출처", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            for (source in choice.sources) {
                val suffix = buildString {
                    if (!source.checkedAt.isNullOrBlank()) append(" (확인일 ${source.checkedAt})")
                    if (!source.version.isNullOrBlank()) append(" (버전 ${source.version})")
                }
                Text(
                    text = "· ${source.url}$suffix",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // 8. 확인일/게임 버전
            Text(
                text = "확인일 ${choice.checkedAt} · 게임 버전 ${event.event.version ?: "미상"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // 내 직접 시도 기록 (로컬 전용, 생성·확인·수정·삭제)
            Text("내 직접 시도 기록", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "스키마 밖 기기 저장소에만 저장됩니다. 선택지 키 = ${event.id} + ${choice.label} · " +
                    "게임 버전 ${event.event.version ?: "미상"} · 필요 조건 스냅샷 ${snapshotText(EstimateCalculator.snapshotOf(choice))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onAddAttempt(true) }) { Text("성공 기록 +") }
                Button(onClick = { onAddAttempt(false) }) { Text("실패 기록 +") }
            }
            if (choiceRecords.isEmpty()) {
                Text(
                    text = "이 선택지의 기록이 없습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                for (record in choiceRecords) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${if (record.isSuccess) "성공" else "실패"} · ${formatTimestamp(record.recordedAt)}\n" +
                                "버전 ${record.gameVersion ?: "미상"} · 조건 ${snapshotText(record.requires)}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { onToggleResult(record) }) { Text("결과 변경") }
                        TextButton(onClick = { onDeleteRequest(record) }) { Text("삭제") }
                    }
                }
            }
        }
    }
}

private const val CURVE_MIN_LEVEL = 0
private const val CURVE_MAX_LEVEL = 10

private fun requirementText(requires: List<Requirement>): String {
    if (requires.isEmpty()) return "없음"
    // 단일 조건과 OR 조건(anyOf) 모두 Requirement.displayText 가 표시 문구를 만든다.
    return requires.joinToString(", ") { req -> req.displayText }
}

private fun snapshotText(snapshot: List<RequirementSnapshot>): String {
    if (snapshot.isEmpty()) return "없음"
    return snapshot.joinToString(", ") { req ->
        val typeLabel = when (req.type) {
            "ability" -> "능력"
            "gadget" -> "가젯"
            "state" -> "상태"
            "title" -> "칭호"
            "anyOf" -> "택1"
            else -> req.type
        }
        val level = req.level?.let { " Lv.$it" } ?: ""
        "$typeLabel ${req.name}$level"
    }
}

private fun formatP0(p0: Double): String {
    val rounded = Math.round(p0 * 1000.0) / 1000.0
    return rounded.toString()
}

private fun localRecordText(estimate: WeightedEstimate): String {
    if (estimate.attempts == 0) return "성공 0 / 시도 0 (표본 없음)"
    val rate = estimate.attemptsRate ?: 0.0
    return "성공 ${estimate.successes} / 시도 ${estimate.attempts} (${formatPercent(rate * 100.0)} · 표본 ${estimate.attempts}회)"
}

private fun weightedShortText(estimate: WeightedEstimate): String {
    if (!estimate.applicable) return "표시하지 않음 (${estimate.reason ?: "공략 기준 없음"})"
    if (!estimate.hasAttempts) {
        return "공략 기준 기반 가중 추정 · 직접 기록 0회 (p0 = ${formatP0(estimate.p0 ?: 0.0)}, k = ${estimate.k})"
    }
    return "${formatPercent((estimate.weighted ?: 0.0) * 100.0)} (k = ${estimate.k}, 기록 ${estimate.attempts}회)"
}

private fun weightedDetailText(estimate: WeightedEstimate): String {
    if (!estimate.applicable) {
        return "guide 숫자가 없으면 가중 추정 숫자를 표시하지 않습니다. displayed 만으로 weighted estimate 를 계산하지 않습니다."
    }
    val p0Percent = formatPercent((estimate.p0 ?: 0.0) * 100.0)
    if (!estimate.hasAttempts) {
        return "공식: (k×p0 + 성공)/(k + 시도), p0 = guide/100 = ${formatP0(estimate.p0 ?: 0.0)} (공략 기준 $p0Percent). " +
            "직접 기록이 없어 실측률 없이 기준값만 표시합니다. k=${estimate.k}(잠정 기본 10)."
    }
    val weightedPercent = formatPercent((estimate.weighted ?: 0.0) * 100.0)
    return "공식: (k×p0 + 성공)/(k + 시도) = (${estimate.k}×${formatP0(estimate.p0 ?: 0.0)} + ${estimate.successes})/" +
        "(${estimate.k} + ${estimate.attempts}) = ${formatP0(estimate.weighted ?: 0.0)} → $weightedPercent. " +
        "공략 기준 $p0Percent · 직접 기록 ${estimate.successes}/${estimate.attempts} · k=${estimate.k}(잠정 기본 10). " +
        "이 값은 정답이나 실측 확률이 아닌 참고용 가중 추정입니다."
}

private fun formatTimestamp(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(millis))
