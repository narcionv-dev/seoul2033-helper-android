package com.kkabi.seoul2033helper.data

/**
 * 서울 2033 사건 데이터 모델 — schema v2(JSON schemaVersion = 1) 확정본 그대로.
 * 기존 필드명·타입·의미를 바꾸거나 임의의 저장 필드를 추가하지 않는다.
 */
data class EventFile(
    val schemaVersion: Int,
    val id: String,
    val event: EventInfo,
    val choices: List<Choice>
)

data class EventInfo(
    val title: String,
    val keywords: List<String>,
    val source: String,
    val version: String?,
    val checkedAt: String
)

data class Requirement(
    val type: String,
    val name: String,
    val level: Int?
) {
    val typeLabel: String get() = when (type) {
        "ability" -> "능력"
        "gadget" -> "가젯"
        "state" -> "상태"
        "title" -> "칭호"
        else -> type
    }
}

data class Measured(
    val rate: Double?,
    val samples: Int
)

data class Chance(
    val displayed: Double?,
    val guide: Double?,
    val measured: Measured,
    val status: String,
    val note: String?
)

data class OutcomeSide(
    val text: String,
    val items: List<String>
)

data class Outcome(
    val success: OutcomeSide,
    val failure: OutcomeSide,
    val oneTime: Boolean,
    /** 성공/실패 뒤 다음 루트(후속 단계·사건·종료). 출처에서 확인된 것만, 없으면 null. */
    val nextSuccess: String? = null,
    val nextFailure: String? = null
)

data class SourceRef(
    val url: String,
    val checkedAt: String? = null,
    val version: String? = null
)

data class Choice(
    val label: String,
    val requires: List<Requirement>,
    val selectable: String,
    val chance: Chance,
    val outcome: Outcome,
    val sources: List<SourceRef>,
    val checkedAt: String
) {
    /** 색상만으로 상태를 전달하지 않는다 — 텍스트 상태를 함께 보여준다. */
    val selectableText: String get() = when (selectable) {
        "green" -> "[가능]"
        "red" -> "[불리]"
        else -> "[확인 불가]"
    }
}
