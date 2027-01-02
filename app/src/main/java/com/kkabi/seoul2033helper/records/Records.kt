package com.kkabi.seoul2033helper.records

import com.kkabi.seoul2033helper.data.Choice
import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.data.Requirement
import com.kkabi.seoul2033helper.storage.KeyValueStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/** 당시 requires[] 의 ability/gadget/state/title 이름·레벨 스냅샷(스키마 밖 로컬 기록 전용). */
@Serializable
data class RequirementSnapshot(
    val type: String,
    val name: String,
    val level: Int? = null
)

/**
 * 로컬 직접 시도 기록 — 스키마 밖 별도 로컬 저장소에만 둔다(기기에만 저장).
 * 선택지 식별 키는 event.id + choice.label (label 은 사건 안에서 유일).
 * recordId 는 로컬 행을 수정·삭제하기 위한 내부 핸들이다.
 */
@Serializable
data class AttemptRecord(
    val recordId: String,
    val eventId: String,
    val choiceLabel: String,
    val gameVersion: String? = null,
    val requires: List<RequirementSnapshot> = emptyList(),
    val result: String,
    val recordedAt: Long
) {
    val isSuccess: Boolean get() = result == RESULT_SUCCESS
    val choiceKey: String get() = "$eventId::$choiceLabel"

    companion object {
        const val RESULT_SUCCESS = "success"
        const val RESULT_FAILURE = "failure"
    }
}

class RecordStore(private val store: KeyValueStore) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun decode(): List<AttemptRecord> {
        val raw = store.getString(KEY) ?: return emptyList()
        return try {
            json.decodeFromString(ListSerializer(AttemptRecord.serializer()), raw)
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun save(records: List<AttemptRecord>) {
        store.putString(KEY, json.encodeToString(ListSerializer(AttemptRecord.serializer()), records))
    }

    /** 최신 기록순. */
    fun list(): List<AttemptRecord> =
        decode().sortedWith(compareByDescending<AttemptRecord> { it.recordedAt }.thenByDescending { it.recordId })

    fun forChoice(eventId: String, choiceLabel: String): List<AttemptRecord> =
        list().filter { it.eventId == eventId && it.choiceLabel == choiceLabel }

    fun add(
        eventId: String,
        choiceLabel: String,
        gameVersion: String?,
        requires: List<RequirementSnapshot>,
        success: Boolean,
        recordedAt: Long = System.currentTimeMillis(),
        recordId: String = UUID.randomUUID().toString()
    ): AttemptRecord {
        val record = AttemptRecord(
            recordId = recordId,
            eventId = eventId,
            choiceLabel = choiceLabel,
            gameVersion = gameVersion,
            requires = requires,
            result = if (success) AttemptRecord.RESULT_SUCCESS else AttemptRecord.RESULT_FAILURE,
            recordedAt = recordedAt
        )
        save(decode() + record)
        return record
    }

    fun update(updated: AttemptRecord): List<AttemptRecord> {
        val current = decode().map { if (it.recordId == updated.recordId) updated else it }
        save(current)
        return list()
    }

    fun delete(recordId: String): List<AttemptRecord> {
        save(decode().filter { it.recordId != recordId })
        return list()
    }

    private companion object {
        const val KEY = "attempt_records"
    }
}

data class WeightedEstimate(
    val applicable: Boolean,
    val p0: Double?,
    val attempts: Int,
    val successes: Int,
    val failures: Int,
    val weighted: Double?,
    val k: Int,
    val matchedRecordIds: List<String>,
    /** 같은 사건·선택지이지만 버전/조건이 달라 합산하지 않고 분리한 기록 수. */
    val excludedRecordCount: Int,
    val reason: String?
) {
    val hasAttempts: Boolean get() = attempts > 0
    val attemptsRate: Double? get() = if (attempts > 0) successes.toDouble() / attempts else null
}

object EstimateCalculator {
    /** 잠정 기본값 — UI 에서 10 이 잠정 기본값임을 설명하고 조절 가능하게 한다. */
    const val DEFAULT_K = 10
    const val MIN_K = 1
    const val MAX_K = 200

    fun sanitizeK(k: Int): Int = k.coerceIn(MIN_K, MAX_K)

    /** 현재 선택지의 requires[] 를 기록용 스냅샷으로 만든다(정렬 포함). */
    fun snapshotOf(choice: Choice): List<RequirementSnapshot> =
        canonical(choice.requires.map { snapshotOf(it) })

    /** OR 조건(anyOf)은 type "anyOf" 하나로 묶어 대안 이름을 ' 또는 ' 로 이어 기록한다(2027-01-02 배치 3). */
    private fun snapshotOf(req: Requirement): RequirementSnapshot =
        if (req.isAnyOf) {
            RequirementSnapshot("anyOf", req.anyOf.joinToString(" 또는 ") { "${it.typeLabel} ${it.name}${it.level?.let { l -> " Lv.$l" } ?: ""}" })
        } else {
            RequirementSnapshot(req.type, req.name, req.level)
        }

    fun canonical(reqs: List<RequirementSnapshot>): List<RequirementSnapshot> =
        reqs.sortedWith(compareBy({ it.type }, { it.name }, { it.level ?: 0 }))

    /** 정확히 같은 requires[] (type·name·level 모두, 순서 무관) 인지 비교한다. */
    fun sameRequires(a: List<RequirementSnapshot>, b: List<RequirementSnapshot>): Boolean =
        canonical(a) == canonical(b)

    /**
     * 가중 추정: weighted = (k × p0 + successes) / (k + attempts)
     * - p0 = guide / 100 (숫자 guide 가 있을 때만; displayed 로 대체하지 않는다)
     * - attempts/successes 는 event.id + choice.label + 정확히 같은 게임 버전 + 정확히 같은 requires[] 그룹에서만 집계
     * - guide 가 없으면 가중 추정 숫자를 표시하지 않는다(applicable=false)
     * - 시도 0회이면 weighted = p0 (기준값만; 실측률 없음)
     */
    fun estimate(
        event: EventFile,
        choice: Choice,
        records: List<AttemptRecord>,
        k: Int = DEFAULT_K
    ): WeightedEstimate {
        val safeK = sanitizeK(k)
        val choiceRecords = records.filter { it.eventId == event.id && it.choiceLabel == choice.label }
        val guide = choice.chance.guide
        if (guide == null) {
            return WeightedEstimate(
                applicable = false,
                p0 = null,
                attempts = 0,
                successes = 0,
                failures = 0,
                weighted = null,
                k = safeK,
                matchedRecordIds = emptyList(),
                excludedRecordCount = choiceRecords.size,
                reason = "공략 기준(guide) 숫자가 없어 가중 추정을 표시하지 않습니다"
            )
        }
        val p0 = guide / 100.0
        val version = event.event.version
        val expectedRequires = snapshotOf(choice)
        val matched = choiceRecords.filter { record ->
            version != null &&
                record.gameVersion == version &&
                sameRequires(record.requires, expectedRequires)
        }
        val successes = matched.count { it.result == AttemptRecord.RESULT_SUCCESS }
        val attempts = matched.size
        val weighted = (safeK * p0 + successes) / (safeK + attempts)
        return WeightedEstimate(
            applicable = true,
            p0 = p0,
            attempts = attempts,
            successes = successes,
            failures = attempts - successes,
            weighted = weighted,
            k = safeK,
            matchedRecordIds = matched.map { it.recordId },
            excludedRecordCount = choiceRecords.size - matched.size,
            reason = null
        )
    }
}

/** 퍼센트 표시 문자열(소수 한 자리까지, 정수면 정수로). 입력은 0~100 백분율. */
fun formatPercent(percent: Double): String {
    val rounded = Math.round(percent * 10.0) / 10.0
    return if (rounded == Math.floor(rounded)) {
        "${rounded.toInt()}%"
    } else {
        "${rounded}%"
    }
}

fun formatPercentOrNone(percent: Double?): String = percent?.let { formatPercent(it) } ?: "없음"
