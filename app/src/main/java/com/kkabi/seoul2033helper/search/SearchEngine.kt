package com.kkabi.seoul2033helper.search

import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.storage.KeyValueStore
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 검색용 정규화 문자열을 만든다.
 * 원본 문구는 보존하고, 앞뒤 공백 제거·연속 공백 정리·구두점 제거·가능한 소문자화만 한다.
 * 한글 음절은 Character.isLetterOrDigit 이 true 이므로 손상되지 않는다.
 */
object TextNormalizer {
    fun normalize(text: String): String {
        val out = StringBuilder()
        var pendingSpace = false
        for (ch in text.trim()) {
            when {
                ch.isWhitespace() -> if (out.isNotEmpty()) pendingSpace = true
                ch.isLetterOrDigit() -> {
                    if (pendingSpace) {
                        out.append(' ')
                        pendingSpace = false
                    }
                    out.append(ch.lowercaseChar())
                }
                else -> if (out.isNotEmpty()) pendingSpace = true // 구두점·기호는 공백으로 치환
            }
        }
        return out.toString().trim()
    }

    fun tokens(text: String): List<String> =
        normalize(text).split(' ').filter { it.isNotEmpty() }
}

enum class MatchField { TITLE, KEYWORD, CHOICE_LABEL }

data class SearchHit(
    val event: EventFile,
    val matchedFields: Set<MatchField>,
    val matchedLabels: List<String>,
    val exact: Boolean
)

/**
 * 앱 시작 시 한 번 만드는 검색 인덱스.
 * 검색 대상: 사건명, keywords, 선택지 label (정확/부분 일치).
 * 검색마다 JSON 파일을 다시 읽지 않는다.
 */
class SearchIndex(events: List<EventFile>) {

    private data class Indexed(
        val event: EventFile,
        val titleNorm: String,
        val keywordNorms: List<String>,
        val labelNorms: List<Pair<String, String>>
    )

    private val entries: List<Indexed> = events.map { event ->
        Indexed(
            event = event,
            titleNorm = TextNormalizer.normalize(event.event.title),
            keywordNorms = event.event.keywords.map { TextNormalizer.normalize(it) },
            labelNorms = event.choices.map { it.label to TextNormalizer.normalize(it.label) }
        )
    }

    val size: Int get() = entries.size

    fun search(
        query: String,
        favoriteIds: Set<String> = emptySet(),
        favoritesOnly: Boolean = false
    ): List<SearchHit> {
        val filtered = entries.filter { !favoritesOnly || it.event.id in favoriteIds }
        val tokens = TextNormalizer.tokens(query)
        if (tokens.isEmpty()) {
            return filtered.map { SearchHit(it.event, emptySet(), emptyList(), false) }
        }
        val normalizedQuery = tokens.joinToString(" ")
        val scored = mutableListOf<Pair<Int, SearchHit>>()
        for (entry in filtered) {
            val fields = linkedSetOf<MatchField>()
            val matchedLabels = mutableListOf<String>()
            var allTokensMatched = true
            for (token in tokens) {
                var tokenMatched = false
                if (entry.titleNorm.contains(token)) {
                    fields.add(MatchField.TITLE)
                    tokenMatched = true
                }
                if (entry.keywordNorms.any { it.contains(token) }) {
                    fields.add(MatchField.KEYWORD)
                    tokenMatched = true
                }
                for ((original, normalized) in entry.labelNorms) {
                    if (normalized.contains(token)) {
                        fields.add(MatchField.CHOICE_LABEL)
                        if (original !in matchedLabels) matchedLabels.add(original)
                        tokenMatched = true
                    }
                }
                if (!tokenMatched) {
                    allTokensMatched = false
                    break
                }
            }
            if (!allTokensMatched) continue
            val exact = entry.titleNorm == normalizedQuery ||
                entry.keywordNorms.any { it == normalizedQuery } ||
                entry.labelNorms.any { it.second == normalizedQuery }
            var score = 0
            if (exact) score += 100
            if (MatchField.TITLE in fields) score += 10
            if (MatchField.CHOICE_LABEL in fields) score += 5
            if (MatchField.KEYWORD in fields) score += 1
            scored.add(score to SearchHit(entry.event, fields, matchedLabels, exact))
        }
        return scored
            .sortedWith(compareByDescending<Pair<Int, SearchHit>> { it.first }.thenBy { it.second.event.event.title })
            .map { it.second }
    }
}

/** 최근 검색: 최대 10개, 중복 제거, 최신순 — 기기에만 저장. */
class RecentSearchStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }

    fun list(): List<String> {
        val raw = store.getString(KEY) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(String.serializer()), raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(items: List<String>) {
        store.putString(KEY, json.encodeToString(ListSerializer(String.serializer()), items))
    }

    fun add(rawQuery: String): List<String> {
        val query = rawQuery.trim()
        if (query.isEmpty()) return list()
        val current = list().filter { it != query }
        val updated = (listOf(query) + current).take(MAX)
        save(updated)
        return updated
    }

    fun remove(query: String): List<String> {
        val updated = list().filter { it != query }
        save(updated)
        return updated
    }

    fun clear(): List<String> {
        save(emptyList())
        return emptyList()
    }

    companion object {
        const val MAX = 10
        private const val KEY = "recent_searches"
    }
}

/** 즐겨찾기(사건 id) 토글 — 기기에만 저장. */
class FavoriteStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true }

    fun ids(): Set<String> {
        val raw = store.getString(KEY) ?: return emptySet()
        return try {
            json.decodeFromString(ListSerializer(String.serializer()), raw).toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    fun isFavorite(eventId: String): Boolean = eventId in ids()

    /** 토글 결과(추가되었으면 true)를 돌려준다. */
    fun toggle(eventId: String): Boolean {
        val current = ids().toMutableSet()
        val added = if (eventId in current) {
            current.remove(eventId)
            false
        } else {
            current.add(eventId)
            true
        }
        store.putString(KEY, json.encodeToString(ListSerializer(String.serializer()), current.sorted()))
        return added
    }

    private companion object {
        const val KEY = "favorite_event_ids"
    }
}
