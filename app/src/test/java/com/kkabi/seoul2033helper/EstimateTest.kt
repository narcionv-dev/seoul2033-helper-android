package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.records.AttemptRecord
import com.kkabi.seoul2033helper.records.EstimateCalculator
import com.kkabi.seoul2033helper.records.RecordStore
import com.kkabi.seoul2033helper.records.RequirementSnapshot
import com.kkabi.seoul2033helper.storage.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EstimateTest {

    private val guideEvent = TestData.sampleEvent("sample_guide_event")
    private val guideChoice = guideEvent.choices[0] // guide 60, displayed 80, measured 50/10, version 샘플-v1
    private val displayedOnlyEvent = TestData.sampleEvent("sample_displayed_only")
    private val displayedOnlyChoice = displayedOnlyEvent.choices[0] // displayed 45, guide null
    private val unknownEvent = TestData.sampleEvent("sample_unknown_chance")
    private val unknownChoice = unknownEvent.choices[0]

    private fun record(
        success: Boolean,
        version: String? = guideEvent.event.version,
        requires: List<RequirementSnapshot> = EstimateCalculator.snapshotOf(guideChoice),
        eventId: String = guideEvent.id,
        label: String = guideChoice.label,
        id: String = "r-${System.nanoTime()}-${Math.random()}"
    ): AttemptRecord = AttemptRecord(
        recordId = id,
        eventId = eventId,
        choiceLabel = label,
        gameVersion = version,
        requires = requires,
        result = if (success) AttemptRecord.RESULT_SUCCESS else AttemptRecord.RESULT_FAILURE,
        recordedAt = 1_000L
    )

    @Test
    fun displayedOnlyChoicesHaveNoWeightedEstimate() {
        val est = EstimateCalculator.estimate(displayedOnlyEvent, displayedOnlyChoice, emptyList())
        assertFalse(est.applicable)
        assertNull(est.p0)
        assertNull(est.weighted)
        assertFalse(est.hasAttempts)
        assertNull(est.attemptsRate)
    }

    @Test
    fun unknownChanceAlsoHasNoWeightedEstimate() {
        val est = EstimateCalculator.estimate(unknownEvent, unknownChoice, emptyList())
        assertFalse(est.applicable)
        assertNull(est.weighted)
    }

    @Test
    fun guideToP0ConversionDividesBy100() {
        val est = EstimateCalculator.estimate(guideEvent, guideChoice, emptyList())
        assertTrue(est.applicable)
        assertEquals(0.6, est.p0!!, 1e-9)
        assertEquals(10, est.k)
    }

    @Test
    fun zeroAttemptsShowsOnlyBaselineAndNoMeasuredRate() {
        val est = EstimateCalculator.estimate(guideEvent, guideChoice, emptyList())
        assertEquals(0, est.attempts)
        assertEquals(0, est.successes)
        assertFalse(est.hasAttempts)
        assertNull(est.attemptsRate)
        assertEquals(0.6, est.weighted!!, 1e-9) // weighted = p0
    }

    @Test
    fun formulaUsesSameConditionAndVersionGroupOnly() {
        val records = listOf(
            record(true), record(true), record(true),
            record(false), record(false),
            // 다른 게임 버전 -> 합산 금지
            record(true, version = "다른-버전"),
            // 다른 requires (레벨 다름) -> 합산 금지
            record(true, requires = listOf(RequirementSnapshot("ability", "체력", 4), RequirementSnapshot("gadget", "손전등", null))),
            // 다른 선택지 -> 합산 금지
            record(true, label = "돌아간다")
        )
        val est = EstimateCalculator.estimate(guideEvent, guideChoice, records)
        assertEquals(5, est.attempts)
        assertEquals(3, est.successes)
        assertEquals(2, est.failures)
        assertEquals(3.0 / 5.0, est.attemptsRate!!, 1e-9)
        // (10 × 0.6 + 3) / (10 + 5) = 9 / 15 = 0.6
        assertEquals(0.6, est.weighted!!, 1e-9)
        // 같은 사건·선택지지만 버전/조건이 달라 분리된 기록 2건
        assertEquals(2, est.excludedRecordCount)
    }

    @Test
    fun failuresCanLowerWeightedBelowGuide() {
        val records = List(5) { record(false) }
        val est = EstimateCalculator.estimate(guideEvent, guideChoice, records)
        assertEquals(5, est.attempts)
        assertEquals(0, est.successes)
        // (10 × 0.6 + 0) / (10 + 5) = 0.4 < 0.6
        assertEquals(0.4, est.weighted!!, 1e-9)
        assertTrue(est.weighted!! < est.p0!!)
    }

    @Test
    fun successesRaiseAndFailuresLowerAroundGuide() {
        val successHeavy = EstimateCalculator.estimate(guideEvent, guideChoice, List(5) { record(true) })
        // (10 × 0.6 + 5) / 15 = 11/15
        assertEquals(11.0 / 15.0, successHeavy.weighted!!, 1e-9)
        assertTrue(successHeavy.weighted!! > successHeavy.p0!!)

        val failureHeavy = EstimateCalculator.estimate(guideEvent, guideChoice, List(5) { record(false) })
        assertTrue(failureHeavy.weighted!! < failureHeavy.p0!!)
    }

    @Test
    fun changingKRecalculates() {
        val records = List(5) { record(false) }
        val lowK = EstimateCalculator.estimate(guideEvent, guideChoice, records, k = 10)
        val highK = EstimateCalculator.estimate(guideEvent, guideChoice, records, k = 100)
        assertEquals(0.4, lowK.weighted!!, 1e-9)
        assertEquals(60.0 / 105.0, highK.weighted!!, 1e-9)
        assertTrue(highK.weighted!! > lowK.weighted!!)
        assertEquals(100, highK.k)
        assertTrue(EstimateCalculator.estimate(guideEvent, guideChoice, records, k = 0).k >= EstimateCalculator.MIN_K)
    }

    @Test
    fun unknownEventVersionCannotBeConfirmedSoRecordsAreExcluded() {
        val noVersionEvent = guideEvent.copy(event = guideEvent.event.copy(version = null))
        val est = EstimateCalculator.estimate(noVersionEvent, guideChoice, listOf(record(true)))
        assertEquals(0, est.attempts)
        assertEquals(1, est.excludedRecordCount)
        assertEquals(0.6, est.weighted!!, 1e-9)
    }

    @Test
    fun requiresComparisonIsOrderInsensitiveButLevelSensitive() {
        val a = listOf(RequirementSnapshot("ability", "체력", 3), RequirementSnapshot("gadget", "손전등", null))
        val b = listOf(RequirementSnapshot("gadget", "손전등", null), RequirementSnapshot("ability", "체력", 3))
        val c = listOf(RequirementSnapshot("ability", "체력", 2), RequirementSnapshot("gadget", "손전등", null))
        assertTrue(EstimateCalculator.sameRequires(a, b))
        assertFalse(EstimateCalculator.sameRequires(a, c))
    }

    @Test
    fun recordStoreCrudAndLocalEditChangesEstimate() {
        val kv = InMemoryKeyValueStore()
        val store = RecordStore(kv)
        val snapshot = EstimateCalculator.snapshotOf(guideChoice)
        val r1 = store.add(guideEvent.id, guideChoice.label, guideEvent.event.version, snapshot, success = true, recordedAt = 100L)
        val r2 = store.add(guideEvent.id, guideChoice.label, guideEvent.event.version, snapshot, success = false, recordedAt = 200L)

        assertEquals("${guideEvent.id}::${guideChoice.label}", r1.choiceKey)
        assertEquals(listOf(r2.recordId, r1.recordId), store.list().map { it.recordId }) // 최신순
        assertEquals(2, store.forChoice(guideEvent.id, guideChoice.label).size)
        assertEquals(0, store.forChoice(guideEvent.id, "다른 선택지").size)

        // 기기 저장소에서 복원
        val reloaded = RecordStore(kv)
        assertEquals(2, reloaded.list().size)

        // 수정: r1 성공 -> 실패로 변경
        val updated = r1.copy(result = AttemptRecord.RESULT_FAILURE)
        val afterUpdate = reloaded.update(updated)
        assertTrue(afterUpdate.first { it.recordId == r1.recordId }.result == AttemptRecord.RESULT_FAILURE)

        // 수정 결과가 추정에 반영: 성공 0 / 시도 2
        val est = EstimateCalculator.estimate(guideEvent, guideChoice, afterUpdate)
        assertEquals(2, est.attempts)
        assertEquals(0, est.successes)
        val expected = (10 * 0.6 + 0) / 12
        assertEquals(expected, est.weighted!!, 1e-9)

        // 삭제
        val afterDelete = reloaded.delete(r2.recordId)
        assertEquals(1, afterDelete.size)
        assertEquals(r1.recordId, afterDelete[0].recordId)
        assertEquals(1, RecordStore(kv).list().size)
    }
}
