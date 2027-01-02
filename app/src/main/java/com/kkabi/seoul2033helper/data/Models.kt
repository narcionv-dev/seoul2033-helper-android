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
    val level: Int?,
    /** OR 조건(anyOf)일 때 대안 목록. 비어 있으면 단일 조건(type·name)이다. 2027-01-02 배치 3 추가. */
    val anyOf: List<Requirement> = emptyList(),
    /** anyOf 원문 표현 보존 메모(예: '원문: 화염병 or 화염방사기'). 없으면 null. */
    val note: String? = null
) {
    val isAnyOf: Boolean get() = anyOf.isNotEmpty()

    val typeLabel: String get() = when (type) {
        "ability" -> "능력"
        "gadget" -> "가젯"
        "state" -> "상태"
        "title" -> "칭호"
        else -> type
    }

    /** 화면 표시용 한 줄. 단일이면 '능력 교섭 Lv.2', anyOf 면 '가젯 화염병 또는 가젯 화염 방사기'. */
    val displayText: String
        get() = if (isAnyOf) {
            anyOf.joinToString(" 또는 ") { it.displayText }
        } else {
            val lv = level?.let { " Lv.$it" } ?: ""
            "$typeLabel $name$lv"
        }
}

data class Measured(
    val rate: Double?,
    val samples: Int
)

/**
 * 능력치 보정 확률 곡선(선택 필드, 2027-01-02 추가).
 * 레벨 L 에서의 성공 확률(%) = clamp((L + a) / (L + b), 0..1) × 100.
 * 예: a=0.9, b=4.5 → L0 20.0%, L1 34.5%, L3 52.0%, L5 62.1%, L10 75.2%.
 */
data class ChanceCurve(
    val stat: String,
    val a: Double,
    val b: Double,
    val note: String? = null
) {
    /** 레벨 [level] 에서의 성공 확률(%). 분모(L + b)가 0 이하거나 유한하지 않으면 0.0. */
    fun probabilityPercent(level: Int): Double {
        val denom = level + b
        if (!denom.isFinite() || denom <= 0.0) return 0.0
        val ratio = (level + a) / denom
        if (ratio.isNaN()) return 0.0
        return ratio.coerceIn(0.0, 1.0) * 100.0
    }

    /** 화면 표시용 확률 — 항상 소수 한 자리(예: 20.0%, 75.2%). */
    fun probabilityText(level: Int): String = formatCurvePercent(probabilityPercent(level))

    /** 식 요약 — 예: (L + 0.9) / (L + 4.5). */
    val formulaText: String
        get() = "(L + ${formatCurveCoefficient(a)}) / (L + ${formatCurveCoefficient(b)})"

    /** 오버레이 한 줄 요약 — 예: 교섭 곡선 (L0 20.0% ~ L10 75.2%). */
    val overlaySummary: String
        get() = "$stat 곡선 (L0 ${probabilityText(0)} ~ L10 ${probabilityText(10)})"
}

/** 확률 곡선 백분율 표시 — 항상 소수 한 자리. */
fun formatCurvePercent(percent: Double): String =
    String.format(java.util.Locale.US, "%.1f%%", percent)

private fun formatCurveCoefficient(value: Double): String =
    if (value.isFinite() && value == Math.rint(value) && Math.abs(value) < 1e15) {
        value.toLong().toString()
    } else {
        value.toString()
    }

data class Chance(
    val displayed: Double?,
    val guide: Double?,
    val measured: Measured,
    val status: String,
    val note: String?,
    /** 선택적 확률 곡선. 기존 데이터에는 없으므로(하위 호환) 기본 null. */
    val curve: ChanceCurve? = null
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
