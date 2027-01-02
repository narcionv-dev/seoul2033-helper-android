package com.kkabi.seoul2033helper.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kkabi.seoul2033helper.data.ConflictEntry
import com.kkabi.seoul2033helper.data.GuideDoc
import com.kkabi.seoul2033helper.data.SeoreChoice
import com.kkabi.seoul2033helper.data.SeoreEncounter
import com.kkabi.seoul2033helper.search.CommunityHit

private data class DocFilter(val key: String, val label: String)

private val COMMUNITY_FILTERS = listOf(
    DocFilter("basic", "기본 114"),
    DocFilter("conditional", "조건부 50"),
    DocFilter("expansion", "확장팩 116"),
    DocFilter("special", "스토리·위기·하드·레벨·기간 51"),
    DocFilter("jamsil", "잠실 칼리파 5"),
    DocFilter("guide_b", "부록 B 보완 공략"),
    DocFilter("guide_c", "부록 C 디시 글 13"),
    DocFilter("namu_ext", "나무위키 확장팩·기본(new)")
)

@Composable
fun CommunityListScreen(
    state: HelperState,
    onOpenEncounter: (String) -> Unit,
    onOpenNamuEncounter: (String) -> Unit,
    onOpenGuide: (String) -> Unit,
    onBack: () -> Unit
) {
    var filter by remember { mutableStateOf("basic") }
    var namuPack by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val trimmed = query.trim()
    val namuFilterLabel = "나무위키 신규 ${state.community.namuEncounters.size}"
    val hits: List<CommunityHit> = if (trimmed.isNotEmpty()) {
        state.communityIndex.search(trimmed, limit = 80)
    } else {
        when (filter) {
            "guide_b" -> state.community.encountersB.map { CommunityHit(guide = it) }
            "guide_c" -> state.community.postsC.map { CommunityHit(guide = it) }
            "namu_ext" -> state.communityIndex.namuEncountersForPack(namuPack).map { CommunityHit(namu = it) }
            else -> state.communityIndex.encountersForDoc(filter).map { CommunityHit(encounter = it) }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Text(
                text = "커뮤니티 공략 자료",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "부록 A 서울 통신망(seore.org) 인카운터 ${state.communityIndex.encounterCount}건 · " +
                "부록 B 보완 공략 ${state.community.encountersB.size}개 문서 · " +
                "부록 C 디시 공략 ${state.community.postsC.size}개 글 · " +
                "충돌 기록 ${state.communityIndex.conflictCount}건 · " +
                "나무위키 확장팩·기본 신규 ${state.communityIndex.namuEncounterCount}건(인게임 미대조 위키 요약)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "커뮤니티 위키·유저 공략 · 게임 화면 대조 미실시 · 확률 숫자는 추정하지 않고 원문 표기만 보존",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("커뮤니티 자료 검색 (제목·본문·키워드)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {})
        )
        Spacer(Modifier.height(4.dp))

        if (trimmed.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (f in COMMUNITY_FILTERS) {
                    val label = if (f.key == "namu_ext") namuFilterLabel else f.label
                    if (f.key == filter) {
                        TextButton(onClick = { filter = f.key }) {
                            Text("● $label", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        TextButton(onClick = { filter = f.key }) { Text(label) }
                    }
                }
            }
            if (filter == "namu_ext" && trimmed.isEmpty()) {
                val packs = state.community.namuPacks
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = { namuPack = null }) {
                        Text(
                            text = if (namuPack == null) "● 전체 ${state.community.namuEncounters.size}" else "전체 ${state.community.namuEncounters.size}",
                            fontWeight = if (namuPack == null) FontWeight.Bold else FontWeight.Normal,
                            color = if (namuPack == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    for (p in packs) {
                        val selected = namuPack == p.key
                        TextButton(onClick = { namuPack = p.key }) {
                            Text(
                                text = (if (selected) "● " else "") + "${p.label} ${p.encounterCount}",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (state.community.issues.isNotEmpty()) {
            Text(
                text = "파일 읽기 문제: ${state.community.issues.joinToString(" / ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (trimmed.isNotEmpty() && hits.isEmpty()) {
            Text(
                text = "검색 결과가 없습니다: \"$trimmed\"",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (trimmed.isNotEmpty()) {
                item(key = "search_header") {
                    Text(
                        text = "검색 결과 ${hits.size}건 (부록 A·B·C·충돌 기록·나무위키 확장팩)",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
            items(hits, key = { "${it.encounter?.id ?: it.guide?.id ?: it.conflict?.id ?: it.namu?.id}" }) { hit ->
                val enc = hit.encounter
                val doc = hit.guide
                val conflict = hit.conflict
                val namu = hit.namu
                CommunityHitCard(
                    hit = hit,
                    onClick = {
                        when {
                            enc != null -> onOpenEncounter(enc.id)
                            doc != null -> onOpenGuide(doc.id)
                            namu != null -> onOpenNamuEncounter(namu.id)
                            conflict != null -> conflict.values.firstOrNull()?.ref?.let { onOpenGuide(it) }
                        }
                    }
                )
            }
            val excludedPosts = state.community.guidesC?.excluded.orEmpty()
            if (trimmed.isEmpty() && filter == "guide_c" && excludedPosts.isNotEmpty()) {
                item(key = "excluded_note") {
                    Card(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("제외된 글 (미확인)", style = MaterialTheme.typography.titleSmall)
                            for (ex in excludedPosts) {
                                Text(
                                    text = "· 글 ${ex.postNo} ${ex.title} — ${ex.reason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EncounterDetailScreen(
    state: HelperState,
    encounterId: String,
    onBack: () -> Unit
) {
    val encounter = state.communityIndex.encounter(encounterId)
    if (encounter == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Text("커뮤니티 인카운터를 찾을 수 없습니다: $encounterId", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onBack) { Text("← 목록") }
        Text(
            text = "부록 A · ${encounter.docLabel}" + if (encounter.section.isNotBlank()) " · ${encounter.section}" else "",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(encounter.title, style = MaterialTheme.typography.headlineSmall)
        if (encounter.titleRaw != encounter.title && encounter.titleRaw.isNotBlank()) {
            Text(
                text = "원문 제목: ${encounter.titleRaw}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "출처: ${encounter.source.url} (확인일 ${encounter.source.checkedAt})",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = encounter.source.nature,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "성격: 커뮤니티 위키 원문 정리라 최신 패치·게임 화면과 다를 수 있음. 확률 숫자는 추정하지 않음.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (encounter.relatedNamuIds.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("병렬 출처 — 나무위키 실데이터와 같은 제목", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = encounter.crossSourceNote ?: "기존 46건은 덮어쓰지 않고 별도로 유지합니다.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    for (rid in encounter.relatedNamuIds) {
                        val namu = state.loadReport.loaded.firstOrNull { it.id == rid }
                        Text(
                            text = "· ${namu?.event?.title ?: "(제목 미상)"} — $rid",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("확률 구분", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("① 게임 표시값(displayed): 미확인 (null)", style = MaterialTheme.typography.bodyMedium)
                Text("② 가이드 확정값(guide): 미확인 (null)", style = MaterialTheme.typography.bodyMedium)
                Text("③ 실측(measured): 미확인 (null)", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "확률 상태: ${encounter.chance.status}" +
                        (encounter.chance.guideNote?.let { " · 참고: $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (encounter.chance.numericMentions.isNotEmpty()) {
                    Text("위키 원문의 숫자 확률 문장 (추정·확정 아님, 원문 그대로)", style = MaterialTheme.typography.labelMedium)
                    for (m in encounter.chance.numericMentions) {
                        Text("· $m", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("요약 (원문 발췌)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(encounter.summary, style = MaterialTheme.typography.bodyMedium)
                if (encounter.bodyStatus == "empty_in_source") {
                    Text(
                        "※ 원문 위키에 내용이 없는 항목입니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (encounter.subheadings.isNotEmpty()) {
            Text(
                text = "하위 항목: ${encounter.subheadings.joinToString(" / ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "선택지·조건·결과 (위키 원문 불릿 ${encounter.choices.size}개)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "위키 불릿을 기계적으로 정리한 항목입니다. 각 항목의 원문(raw)과 전체 원문 본문을 아래에 함께 보존합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (encounter.choices.isEmpty()) {
                    Text("불릿으로 된 선택지가 없는 항목입니다. 아래 원문 본문을 참고하세요.", style = MaterialTheme.typography.bodySmall)
                }
                for (choice in encounter.choices) {
                    ChoiceBlock(choice)
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("원문 본문 (seore.org 위키 원문 그대로)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (encounter.rawBody.isBlank()) "(원문 본문 없음)" else encounter.rawBody,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        Text(
            text = "※ 자동 추천·자동 조작 없음. 이 자료는 수동 참고용이며 게임 화면 대조는 하지 않았습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun NamuEncounterDetailScreen(
    state: HelperState,
    encounterId: String,
    onBack: () -> Unit
) {
    val encounter = state.communityIndex.namuEncounter(encounterId)
    if (encounter == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Text("나무위키 인카운터를 찾을 수 없습니다: $encounterId", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onBack) { Text("← 목록") }
        Text(
            text = if (encounter.sourceDocument == "basic") {
                "나무위키 · 기본 인카운터 · 최근 추가 절(7. 쥐 떼)"
            } else {
                "나무위키 확장팩 · ${encounter.packLabel}"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(encounter.title, style = MaterialTheme.typography.headlineSmall)
        if (encounter.titleRaw.isNotBlank() && encounter.titleRaw != encounter.title) {
            Text(
                text = "소제목 원문: ${encounter.titleRaw}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "출처: ${encounter.source.url} (확인일 ${encounter.source.checkedAt}) · 문서 최근 수정 ${encounter.source.docLastModified}",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = encounter.source.nature,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "자료 구분: ${encounter.source.sourceType} — 인게임 미대조 위키 요약(원문 전문 아님, 200자 안팎 요약)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("확률 (위키 원문 표기)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("원문 확률: ${encounter.chance.raw}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (encounter.chance.percents.isNotEmpty()) {
                    Text(
                        text = "원문 퍼센트 숫자: ${encounter.chance.percents.joinToString(", ") { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }}%",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text("① 게임 표시값(displayed): 미확인 (null)", style = MaterialTheme.typography.bodySmall)
                Text("② 가이드 확정값(guide): 미확인 (null)", style = MaterialTheme.typography.bodySmall)
                Text("③ 실측(measured): 미확인 (null)", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "확률 상태: ${encounter.chance.status}" + (encounter.chance.note?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("요약 본문 (원문 '- 내용:' 그대로)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(encounter.summary, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("원문 블록 (정리 문서에 실린 그대로)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(encounter.rawBody, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (encounter.relatedNamuIds.isNotEmpty()) {
            Text(
                text = "관련 기존 나무위키 실데이터: ${encounter.relatedNamuIds.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Text(
            text = "※ 자동 추천·자동 조작 없음. 이 자료는 수동 참고용 위키 요약이며 게임 화면 대조는 하지 않았습니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ChoiceBlock(choice: SeoreChoice) {
    val indent = ((choice.depth - 1).coerceIn(0, 2)) * 12
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent.dp, top = 4.dp)
    ) {
        Text(
            text = (if (choice.depth > 1) "↳ " else "· ") + choice.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        if (choice.requirements.isNotEmpty()) {
            Text(
                text = "요구 조건(원문 괄호 표기): ${choice.requirements.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        if (choice.result.isNotBlank()) {
            Text("결과: ${choice.result}", style = MaterialTheme.typography.bodySmall)
        }
        if (choice.detail.isNotBlank()) {
            Text("설명: ${choice.detail}", style = MaterialTheme.typography.bodySmall)
        }
        if (choice.raw.isNotBlank() && choice.raw != choice.label) {
            Text(
                text = "원문 불릿: ${choice.raw}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun GuideDetailScreen(
    state: HelperState,
    guideId: String,
    onBack: () -> Unit
) {
    val guide = state.communityIndex.guide(guideId)
    if (guide == null) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("← 목록") }
            Text("공략 문서를 찾을 수 없습니다: $guideId", style = MaterialTheme.typography.bodyLarge)
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onBack) { Text("← 목록") }
        Text(
            text = if (guide.appendix == "C") "부록 C · 디시인사이드 공략 글 ${guide.postNo ?: ""}" else "부록 B · 보완 공략",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(guide.title, style = MaterialTheme.typography.headlineSmall)
        if (!guide.meta.isNullOrBlank()) {
            Text(guide.meta, style = MaterialTheme.typography.bodySmall)
        }
        if (!guide.url.isNullOrBlank()) {
            Text("출처: ${guide.url}", style = MaterialTheme.typography.bodySmall)
        }
        Text(guide.nature, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (guide.status == "미확인") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("미확인 — 본문 없음", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Text(guide.statusNote ?: "이미지 글(스크린샷)이라 본문 텍스트를 옮기지 못했습니다.", style = MaterialTheme.typography.bodySmall)
                    Text("억지로 내용을 채우지 않고 미확인으로 둡니다.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        if (!guide.uncertainty.isNullOrBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("불확실성·주의", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(guide.uncertainty, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        val conflicts = state.communityIndex.conflictsForGuide(guide.id)
        for (conflict in conflicts) {
            ConflictCard(conflict)
        }

        if (guide.sections.isNotEmpty()) {
            for (section in guide.sections) {
                if (section.heading.isNotBlank()) {
                    Text(
                        text = section.heading,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (section.items.isNotEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (item in section.items) {
                                Text("· ${item.text}", style = MaterialTheme.typography.bodySmall)
                                if (item.sources.isNotEmpty()) {
                                    Text(
                                        text = "   출처: ${item.sources.joinToString(" ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (guide.rawMarkdown.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text("원문 그대로 (마크다운)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(guide.rawMarkdown, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (guide.sources.isNotEmpty()) {
            Text(
                text = "참고 출처 링크: ${guide.sources.joinToString(" ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ConflictCard(conflict: ConflictEntry) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "충돌 기록 — 양쪽 모두 보존",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error
            )
            Text(conflict.topic, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            for (v in conflict.values) {
                Text("· ${v.sourceLabel}", style = MaterialTheme.typography.labelMedium)
                Text("   값: ${v.value}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                if (v.quote.isNotBlank()) {
                    Text("   원문: ${v.quote}", style = MaterialTheme.typography.bodySmall)
                }
                if (v.sources.isNotEmpty()) {
                    Text(
                        text = "   출처: ${v.sources.joinToString(" ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (conflict.note.isNotBlank()) {
                Text(conflict.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
