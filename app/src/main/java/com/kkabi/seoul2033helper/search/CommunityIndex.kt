package com.kkabi.seoul2033helper.search

import com.kkabi.seoul2033helper.data.CommunityData
import com.kkabi.seoul2033helper.data.ConflictEntry
import com.kkabi.seoul2033helper.data.GuideDoc
import com.kkabi.seoul2033helper.data.NamuEncounter
import com.kkabi.seoul2033helper.data.SeoreEncounter

/** 통합 공략(부록 A/B/C·충돌 기록) 검색 결과의 일치 영역. */
enum class CommunityField { TITLE, SECTION, KEYWORD, SUMMARY, CHOICE, BODY, META, CONFLICT }

/**
 * 통합 공략 오프라인 검색 인덱스.
 * - 부록 A 인카운터: 제목·문서/구역·키워드·요약·선택지·원문 본문
 * - 부록 B/C 가이드 문서: 제목·메타(글번호 등)·원문 본문
 * - 충돌 기록: 주제·키워드·양쪽 값/메모
 * 검색어 토큰이 모두 어느 한 영역이라도 포함되면 일치로 본다(기존 [SearchIndex] 와 같은 부분 일치 방식).
 */
class CommunityIndex(private val data: CommunityData = CommunityData.EMPTY) {

    private class IndexedEncounter(
        val e: SeoreEncounter,
        val titleNorm: String,
        val sectionNorm: String,
        val keywordNorms: List<String>,
        val summaryNorm: String,
        val choiceNorm: String,
        val bodyNorm: String
    )

    private class IndexedGuide(
        val g: GuideDoc,
        val titleNorm: String,
        val metaNorm: String,
        val bodyNorm: String
    )

    private class IndexedConflict(
        val c: ConflictEntry,
        val topicNorm: String,
        val keywordNorms: List<String>,
        val textNorm: String
    )

    private class IndexedNamu(
        val e: NamuEncounter,
        val titleNorm: String,
        val packNorm: String,
        val keywordNorms: List<String>,
        val summaryNorm: String,
        val bodyNorm: String
    )

    private val encounterEntries: List<IndexedEncounter> = data.encounters.map { e ->
        IndexedEncounter(
            e = e,
            titleNorm = TextNormalizer.normalize(e.title),
            sectionNorm = TextNormalizer.normalize(e.docLabel + " " + e.section + " " + e.subheadings.joinToString(" ")),
            keywordNorms = e.keywords.map { TextNormalizer.normalize(it) }.filter { it.isNotEmpty() },
            summaryNorm = TextNormalizer.normalize(e.summary),
            choiceNorm = TextNormalizer.normalize(
                e.choices.joinToString(" ") { listOf(it.label, it.result, it.detail, it.requirements.joinToString(" ")).joinToString(" ") }
            ),
            bodyNorm = TextNormalizer.normalize(e.rawBody)
        )
    }

    private val guideEntries: List<IndexedGuide> = data.guideDocs.map { g ->
        IndexedGuide(
            g = g,
            titleNorm = TextNormalizer.normalize(g.title),
            metaNorm = TextNormalizer.normalize(
                listOfNotNull(g.meta, g.postNo, g.date, g.author, g.statusNote, g.nature).joinToString(" ")
            ),
            bodyNorm = TextNormalizer.normalize(g.rawMarkdown + " " + g.uncertainty.orEmpty())
        )
    }

    private val conflictEntries: List<IndexedConflict> = data.conflictEntries.map { c ->
        IndexedConflict(
            c = c,
            topicNorm = TextNormalizer.normalize(c.topic),
            keywordNorms = c.keywords.map { TextNormalizer.normalize(it) }.filter { it.isNotEmpty() },
            textNorm = TextNormalizer.normalize(
                c.note + " " + c.values.joinToString(" ") { listOf(it.sourceLabel, it.value, it.quote).joinToString(" ") }
            )
        )
    }

    private val encounterById: Map<String, SeoreEncounter> = data.encounters.associateBy { it.id }
    private val guideById: Map<String, GuideDoc> = data.guideDocs.associateBy { it.id }
    private val namuById: Map<String, NamuEncounter> = data.namuEncounters.associateBy { it.id }

    private val namuEntries: List<IndexedNamu> = data.namuEncounters.map { e ->
        IndexedNamu(
            e = e,
            titleNorm = TextNormalizer.normalize(e.title),
            packNorm = TextNormalizer.normalize(e.packLabel + " " + e.packLabelRaw + " " + e.titleRaw),
            keywordNorms = e.keywords.map { TextNormalizer.normalize(it) }.filter { it.isNotEmpty() },
            summaryNorm = TextNormalizer.normalize(e.summary),
            bodyNorm = TextNormalizer.normalize(e.rawBody + " " + e.source.docLastModified)
        )
    }

    val encounterCount: Int get() = encounterEntries.size
    val guideCount: Int get() = guideEntries.size
    val conflictCount: Int get() = conflictEntries.size
    val namuEncounterCount: Int get() = namuEntries.size
    val loaded: Boolean get() = data.loaded

    fun encounter(id: String): SeoreEncounter? = encounterById[id]
    fun guide(id: String): GuideDoc? = guideById[id]
    fun namuEncounter(id: String): NamuEncounter? = namuById[id]

    fun encountersForDoc(doc: String?): List<SeoreEncounter> =
        if (doc == null) data.encounters else data.encounters.filter { it.doc == doc }

    fun namuEncountersForPack(pack: String?): List<NamuEncounter> =
        if (pack == null) data.namuEncounters else data.namuEncounters.filter { it.pack == pack }

    fun guidesForAppendix(appendix: String): List<GuideDoc> =
        data.guideDocs.filter { it.appendix.equals(appendix, ignoreCase = true) }

    fun conflictsForGuide(guideId: String): List<ConflictEntry> =
        data.conflictEntries.filter { c -> c.values.any { it.ref == guideId } }

    fun search(query: String, limit: Int = 30): List<CommunityHit> {
        val tokens = TextNormalizer.tokens(query)
        if (tokens.isEmpty()) return emptyList()
        val normalizedQuery = tokens.joinToString(" ")
        val scored = mutableListOf<Pair<Int, CommunityHit>>()

        for (entry in encounterEntries) {
            val fields = linkedSetOf<CommunityField>()
            var allMatched = true
            for (token in tokens) {
                var matched = false
                if (entry.titleNorm.contains(token)) {
                    fields.add(CommunityField.TITLE); matched = true
                }
                if (entry.keywordNorms.any { it.contains(token) }) {
                    fields.add(CommunityField.KEYWORD); matched = true
                }
                if (entry.sectionNorm.contains(token)) {
                    fields.add(CommunityField.SECTION); matched = true
                }
                if (entry.summaryNorm.contains(token)) {
                    fields.add(CommunityField.SUMMARY); matched = true
                }
                if (entry.choiceNorm.contains(token)) {
                    fields.add(CommunityField.CHOICE); matched = true
                }
                if (entry.bodyNorm.contains(token)) {
                    fields.add(CommunityField.BODY); matched = true
                }
                if (!matched) {
                    allMatched = false
                    break
                }
            }
            if (!allMatched) continue
            val exact = entry.titleNorm == normalizedQuery || entry.keywordNorms.any { it == normalizedQuery }
            var score = 0
            if (exact) score += 100
            if (CommunityField.TITLE in fields) score += 20
            if (CommunityField.KEYWORD in fields) score += 8
            if (CommunityField.CHOICE in fields) score += 3
            if (CommunityField.SECTION in fields) score += 3
            if (CommunityField.SUMMARY in fields) score += 2
            if (CommunityField.BODY in fields) score += 1
            scored.add(score to CommunityHit(
                encounter = entry.e,
                matchedFields = fields,
                exact = exact,
                snippet = entry.e.summary.take(160)
            ))
        }

        for (entry in guideEntries) {
            val fields = linkedSetOf<CommunityField>()
            var allMatched = true
            for (token in tokens) {
                var matched = false
                if (entry.titleNorm.contains(token)) {
                    fields.add(CommunityField.TITLE); matched = true
                }
                if (entry.metaNorm.contains(token)) {
                    fields.add(CommunityField.META); matched = true
                }
                if (entry.bodyNorm.contains(token)) {
                    fields.add(CommunityField.BODY); matched = true
                }
                if (!matched) {
                    allMatched = false
                    break
                }
            }
            if (!allMatched) continue
            val exact = entry.titleNorm == normalizedQuery
            var score = 0
            if (exact) score += 100
            if (CommunityField.TITLE in fields) score += 20
            if (CommunityField.META in fields) score += 3
            if (CommunityField.BODY in fields) score += 1
            scored.add(score to CommunityHit(
                guide = entry.g,
                matchedFields = fields,
                exact = exact,
                snippet = guideSnippet(entry.g)
            ))
        }

        for (entry in namuEntries) {
            val fields = linkedSetOf<CommunityField>()
            var allMatched = true
            for (token in tokens) {
                var matched = false
                if (entry.titleNorm.contains(token)) {
                    fields.add(CommunityField.TITLE); matched = true
                }
                if (entry.keywordNorms.any { it.contains(token) }) {
                    fields.add(CommunityField.KEYWORD); matched = true
                }
                if (entry.packNorm.contains(token)) {
                    fields.add(CommunityField.SECTION); matched = true
                }
                if (entry.summaryNorm.contains(token)) {
                    fields.add(CommunityField.SUMMARY); matched = true
                }
                if (entry.bodyNorm.contains(token)) {
                    fields.add(CommunityField.BODY); matched = true
                }
                if (!matched) {
                    allMatched = false
                    break
                }
            }
            if (!allMatched) continue
            val exact = entry.titleNorm == normalizedQuery || entry.keywordNorms.any { it == normalizedQuery }
            var score = 0
            if (exact) score += 100
            if (CommunityField.TITLE in fields) score += 20
            if (CommunityField.KEYWORD in fields) score += 8
            if (CommunityField.SECTION in fields) score += 3
            if (CommunityField.SUMMARY in fields) score += 2
            if (CommunityField.BODY in fields) score += 1
            scored.add(score to CommunityHit(
                namu = entry.e,
                matchedFields = fields,
                exact = exact,
                snippet = entry.e.summary.take(160)
            ))
        }

        for (entry in conflictEntries) {
            val fields = linkedSetOf<CommunityField>()
            var allMatched = true
            for (token in tokens) {
                var matched = false
                if (entry.topicNorm.contains(token)) {
                    fields.add(CommunityField.TITLE); matched = true
                }
                if (entry.keywordNorms.any { it.contains(token) }) {
                    fields.add(CommunityField.KEYWORD); matched = true
                }
                if (entry.textNorm.contains(token)) {
                    fields.add(CommunityField.CONFLICT); matched = true
                }
                if (!matched) {
                    allMatched = false
                    break
                }
            }
            if (!allMatched) continue
            val exact = entry.topicNorm == normalizedQuery
            var score = 10
            if (exact) score += 100
            if (CommunityField.TITLE in fields) score += 20
            if (CommunityField.KEYWORD in fields) score += 8
            if (CommunityField.CONFLICT in fields) score += 2
            scored.add(score to CommunityHit(
                conflict = entry.c,
                matchedFields = fields,
                exact = exact,
                snippet = entry.c.note.take(160)
            ))
        }

        return scored
            .sortedWith(compareByDescending<Pair<Int, CommunityHit>> { it.first }.thenBy { it.second.title })
            .take(limit)
            .map { it.second }
    }

    private fun guideSnippet(g: GuideDoc): String {
        if (g.status == "미확인") return (g.statusNote ?: "미확인(본문 없음)").take(160)
        val firstItem = g.sections.asSequence().flatMap { it.items.asSequence() }.map { it.text }.firstOrNull { it.isNotBlank() }
        if (!firstItem.isNullOrBlank()) return firstItem.take(160)
        val firstLine = g.rawMarkdown.lineSequence().map { it.trim() }.firstOrNull { it.isNotBlank() && !it.startsWith("#") && it != "---" }
        return (firstLine ?: g.title).replace("**", "").replace("~~", "").take(160)
    }
}

/** 통합 공략 검색 결과 1건 — 부록 A 인카운터 / 부록 B·C 문서 / 충돌 기록 / 나무위키 확장팩 신규 인카운터 중 하나. */
data class CommunityHit(
    val encounter: SeoreEncounter? = null,
    val guide: GuideDoc? = null,
    val conflict: ConflictEntry? = null,
    val namu: NamuEncounter? = null,
    val matchedFields: Set<CommunityField> = emptySet(),
    val exact: Boolean = false,
    val snippet: String = ""
) {
    val key: String get() = encounter?.id ?: guide?.id ?: conflict?.id ?: namu?.id ?: ""
    val title: String get() = encounter?.title ?: guide?.title ?: conflict?.topic ?: namu?.title ?: ""
    val badge: String
        get() {
            val e = encounter
            val g = guide
            val n = namu
            return when {
                e != null -> buildString {
                    append("부록 A · ")
                    append(e.docLabel)
                    if (e.section.isNotBlank()) append(" · ").append(e.section)
                }
                g != null -> if (g.appendix == "C") {
                    "부록 C · 디시 글 ${g.postNo ?: "?"}" + if (g.status == "미확인") " · 미확인(이미지 글)" else ""
                } else {
                    "부록 B · 보완 공략"
                }
                n != null -> if (n.sourceDocument == "basic") {
                    "나무위키 · 기본 인카운터 · 최근 추가 절(7. 쥐 떼)"
                } else {
                    "나무위키 확장팩 · ${n.packLabel}"
                }
                conflict != null -> "충돌 기록 · 양쪽 값 보존"
                else -> ""
            }
        }
}
