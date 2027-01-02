package com.kkabi.seoul2033helper.data

import kotlinx.serialization.Serializable

/**
 * 통합 공략(2027-01-02) 오프라인 자산 모델 — `assets/community` 폴더의 JSON.
 *
 * 기존 사건 스키마(`assets/events` 폴더의 JSON, schema v2)는 손대지 않는다.
 * 부록 A(seore.org 커뮤니티 위키 336건) · 부록 B(보완 공략) · 부록 C(디시인사이드 글 13개) ·
 * 충돌 기록을 각각 별도 데이터셋으로 보관한다.
 *
 * 원칙: displayed/guide/measured 는 모두 null(미확인). 위키 원문에 숫자 확률(%)이 적힌 문장만
 * `numericMentions`/`guideNote` 로 분리한다. 원문 본문(rawBody/rawMarkdown)을 통째로 보존한다.
 */

@Serializable
data class CommunityAttribution(
    val source: String = "",
    val nature: String = "",
    val uncertainty: String = ""
)

@Serializable
data class SeoreDocument(
    val key: String,
    val label: String,
    val count: Int,
    val url: String
)

@Serializable
data class SeoreChance(
    val displayed: Double? = null,
    val guide: Double? = null,
    val measured: Double? = null,
    val status: String = "미확인",
    val guideNote: String? = null,
    val numericMentions: List<String> = emptyList()
)

@Serializable
data class SeoreSource(
    val url: String = "",
    val checkedAt: String = "",
    val nature: String = ""
)

@Serializable
data class SeoreChoice(
    val label: String = "",
    val requirements: List<String> = emptyList(),
    val result: String = "",
    val detail: String = "",
    val depth: Int = 1,
    val raw: String = ""
)

@Serializable
data class SeoreEncounter(
    val id: String,
    val doc: String,
    val docLabel: String,
    val section: String = "",
    val title: String,
    val titleRaw: String = "",
    val summary: String = "",
    val bodyStatus: String = "ok",
    val subheadings: List<String> = emptyList(),
    val rawBody: String = "",
    val choices: List<SeoreChoice> = emptyList(),
    val keywords: List<String> = emptyList(),
    val chance: SeoreChance = SeoreChance(),
    val source: SeoreSource = SeoreSource(),
    val relatedNamuIds: List<String> = emptyList(),
    val crossSourceNote: String? = null
)

@Serializable
data class SeoreFile(
    val schemaVersion: Int = 1,
    val dataset: String = "seore_encounters",
    val title: String = "",
    val appendix: String = "A",
    val collectedAt: String = "",
    val attribution: CommunityAttribution = CommunityAttribution(),
    val chancePolicy: String = "",
    val choiceParse: String = "",
    val documents: List<SeoreDocument> = emptyList(),
    val encounters: List<SeoreEncounter> = emptyList()
)

@Serializable
data class GuideItem(
    val text: String = "",
    val sources: List<String> = emptyList(),
    val raw: String = ""
)

@Serializable
data class GuideSection(
    val heading: String = "",
    val items: List<GuideItem> = emptyList(),
    val rawText: String = ""
)

@Serializable
data class GuideDoc(
    val id: String,
    val appendix: String = "B",
    val title: String,
    val meta: String? = null,
    val status: String = "ok",
    val statusNote: String? = null,
    val postNo: String? = null,
    val date: String? = null,
    val author: String? = null,
    val url: String? = null,
    val nature: String = "",
    val sections: List<GuideSection> = emptyList(),
    val sources: List<String> = emptyList(),
    val uncertainty: String? = null,
    val rawMarkdown: String = "",
    val headingRaw: String? = null
)

@Serializable
data class ExcludedPost(
    val postNo: String = "",
    val title: String = "",
    val url: String = "",
    val reason: String = ""
)

@Serializable
data class GuideBFile(
    val schemaVersion: Int = 1,
    val dataset: String = "guides_appendix_b",
    val title: String = "",
    val appendix: String = "B",
    val collectedAt: String = "",
    val attribution: CommunityAttribution = CommunityAttribution(),
    val documents: List<GuideDoc> = emptyList()
)

@Serializable
data class GuideCFile(
    val schemaVersion: Int = 1,
    val dataset: String = "guides_appendix_c",
    val title: String = "",
    val appendix: String = "C",
    val collectedAt: String = "",
    val attribution: CommunityAttribution = CommunityAttribution(),
    val introMarkdown: String? = null,
    val posts: List<GuideDoc> = emptyList(),
    val excluded: List<ExcludedPost> = emptyList(),
    val uncertainty: List<String> = emptyList()
)

@Serializable
data class ConflictValue(
    val sourceLabel: String = "",
    val value: String = "",
    val quote: String = "",
    val ref: String = "",
    val refTitle: String = "",
    val sources: List<String> = emptyList()
)

@Serializable
data class ConflictEntry(
    val id: String,
    val topic: String,
    val keywords: List<String> = emptyList(),
    val values: List<ConflictValue> = emptyList(),
    val note: String = ""
)

@Serializable
data class ConflictFile(
    val schemaVersion: Int = 1,
    val dataset: String = "integrated_conflicts",
    val title: String = "",
    val collectedAt: String = "",
    val note: String = "",
    val conflicts: List<ConflictEntry> = emptyList()
)

/** 세 데이터셋을 합친 읽기 전용 묶음. 로더가 읽지 못한 파일은 issues 에 남긴다. */
data class CommunityData(
    val seore: SeoreFile? = null,
    val guidesB: GuideBFile? = null,
    val guidesC: GuideCFile? = null,
    val conflicts: ConflictFile? = null,
    val issues: List<String> = emptyList()
) {
    val encounters: List<SeoreEncounter> get() = seore?.encounters.orEmpty()
    val encountersB: List<GuideDoc> get() = guidesB?.documents.orEmpty()
    val postsC: List<GuideDoc> get() = guidesC?.posts.orEmpty()
    val guideDocs: List<GuideDoc> get() = encountersB + postsC
    val conflictEntries: List<ConflictEntry> get() = conflicts?.conflicts.orEmpty()

    val loaded: Boolean get() = seore != null && guidesB != null && guidesC != null

    companion object {
        val EMPTY = CommunityData()
    }
}
