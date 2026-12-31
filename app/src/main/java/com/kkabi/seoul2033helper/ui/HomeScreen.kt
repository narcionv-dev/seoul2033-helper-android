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
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.kkabi.seoul2033helper.search.MatchField
import com.kkabi.seoul2033helper.search.SearchHit

@Composable
fun HomeScreen(
    state: HelperState,
    onOpenEvent: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val hits = state.searchIndex.search(state.query, state.favoriteIds, state.favoritesOnly)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "서울 2033 참고 도구",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenSettings) { Text("진단·설정") }
        }
        Text(
            text = "선택 결과 참고용 · 자동 추천·자동 조작 없음 · 오프라인 로컬 데이터",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("사건명·키워드·선택지 검색") },
            singleLine = true,
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    Text(
                        text = "지우기",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { state.query = "" }
                            .padding(8.dp)
                    )
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { state.submitSearch(state.query) })
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = state.favoritesOnly,
                onCheckedChange = { state.favoritesOnly = it }
            )
            Text(
                text = "즐겨찾기만 보기 (${state.favoriteIds.size})",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.clickable { state.favoritesOnly = !state.favoritesOnly }
            )
        }

        if (state.query.isBlank() && state.recentSearches.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "최근 검색",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { state.clearRecent() }) { Text("전체 지우기") }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                for (recent in state.recentSearches) {
                    TextButton(onClick = { state.query = recent }) { Text(recent) }
                }
            }
        }

        if (state.loadReport.issues.isNotEmpty()) {
            Text(
                text = "일부 데이터 파일이 제외되었습니다. 진단·설정에서 내용을 확인하세요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(4.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                !state.loaded -> item {
                    Text("데이터를 불러오는 중…", style = MaterialTheme.typography.bodyMedium)
                }
                state.query.isNotBlank() && hits.isEmpty() -> item {
                    Text(
                        "검색 결과가 없습니다: \"${state.query.trim()}\"",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                hits.isEmpty() && state.favoritesOnly -> item {
                    Text("즐겨찾기한 사건이 없습니다.", style = MaterialTheme.typography.bodyMedium)
                }
                hits.isEmpty() -> item {
                    Text("등록된 사건이 없습니다.", style = MaterialTheme.typography.bodyMedium)
                }
                else -> items(hits, key = { it.event.id }) { hit ->
                    EventCard(
                        hit = hit,
                        isFavorite = hit.event.id in state.favoriteIds,
                        onToggleFavorite = { state.toggleFavorite(hit.event.id) },
                        onClick = {
                            state.submitSearch(state.query)
                            onOpenEvent(hit.event.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun EventCard(
    hit: SearchHit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val event = hit.event
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = event.event.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "게임 버전 ${event.event.version ?: "미상"} · 확인일 ${event.event.checkedAt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onToggleFavorite) {
                    Text(
                        text = if (isFavorite) "★" else "☆",
                        style = MaterialTheme.typography.titleLarge,
                        color = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = "키워드: ${event.event.keywords.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall
            )
            if (hit.matchedLabels.isNotEmpty()) {
                Text(
                    text = "일치 선택지: ${hit.matchedLabels.joinToString(" / ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (hit.exact) {
                Text(
                    text = "정확 일치",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (MatchField.KEYWORD in hit.matchedFields && hit.matchedLabels.isEmpty()) {
                Text(
                    text = "키워드 일치",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "출처: ${event.event.source}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
