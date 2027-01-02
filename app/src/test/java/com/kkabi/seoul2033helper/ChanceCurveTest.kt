package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.data.ChanceCurve
import com.kkabi.seoul2033helper.data.EventLoader
import com.kkabi.seoul2033helper.data.EventParser
import com.kkabi.seoul2033helper.data.EventSchemaValidator
import com.kkabi.seoul2033helper.data.formatCurvePercent
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 선택 필드 `chance.curve`(능력치 보정 확률 곡선, 2027-01-02) 단위 테스트.
 * 계산식: 확률(%) = clamp((L + a) / (L + b), 0..1) × 100, 분모(L + b) <= 0 이면 0.
 */
class ChanceCurveTest {

    private val json = Json { ignoreUnknownKeys = false }

    private fun curveJson(text: String): JsonElement = json.parseToJsonElement(text)

    /** 기존 fixture 의 chance 에 curve(와 선택적으로 status)를 덧붙인 루트 객체. */
    private fun rootWithChance(
        baseFixture: String,
        curve: JsonElement? = null,
        status: String? = null
    ): JsonObject {
        val root = json.parseToJsonElement(TestData.fixtureText(baseFixture)).jsonObject
        val choices = root["choices"] as JsonArray
        val choice = choices[0].jsonObject
        var chance = choice["chance"]!!.jsonObject
        if (curve != null) chance = JsonObject(chance + ("curve" to curve))
        if (status != null) chance = JsonObject(chance + ("status" to JsonPrimitive(status)))
        val modifiedChoice = JsonObject(choice + ("chance" to chance))
        return JsonObject(root + ("choices" to JsonArray(listOf(modifiedChoice))))
    }

    // ---------------------------------------------------------------- 계산식

    @Test
    fun exampleCurveValuesMatchBrief() {
        val curve = ChanceCurve(stat = "교섭", a = 0.9, b = 4.5)
        // (L + 0.9) / (L + 4.5)
        assertEquals(20.0, curve.probabilityPercent(0), 1e-9)          // 0.9 / 4.5
        assertEquals(190.0 / 5.5, curve.probabilityPercent(1), 1e-9)    // 34.5454...
        assertEquals(52.0, curve.probabilityPercent(3), 1e-9)          // 3.9 / 7.5
        assertEquals(590.0 / 9.5, curve.probabilityPercent(5), 1e-9)    // 62.1052...
        assertEquals(1090.0 / 14.5, curve.probabilityPercent(10), 1e-9) // 75.1724...

        // 화면 표시(소수 한 자리)
        assertEquals("20.0%", curve.probabilityText(0))
        assertEquals("34.5%", curve.probabilityText(1))
        assertEquals("52.0%", curve.probabilityText(3))
        assertEquals("62.1%", curve.probabilityText(5))
        assertEquals("75.2%", curve.probabilityText(10))
        assertEquals("75.2%", formatCurvePercent(curve.probabilityPercent(10)))
    }

    @Test
    fun zeroCoefficientAtLevelZeroGivesZero() {
        val curve = ChanceCurve(stat = "교섭", a = 0.0, b = 4.0)
        assertEquals(0.0, curve.probabilityPercent(0), 0.0)
        assertEquals("0.0%", curve.probabilityText(0))
        // L10 = 10 / 14 = 71.4285...
        assertEquals(1000.0 / 14.0, curve.probabilityPercent(10), 1e-9)
        assertEquals("71.4%", curve.probabilityText(10))
    }

    @Test
    fun denominatorZeroOrNegativeIsGuarded() {
        // L + b == 0 → 0.0
        assertEquals(0.0, ChanceCurve("교섭", 0.9, -4.5).probabilityPercent(0), 0.0)
        assertEquals(0.0, ChanceCurve("교섭", 0.9, -4.0).probabilityPercent(4), 0.0)
        // L + b < 0 → 0.0
        assertEquals(0.0, ChanceCurve("교섭", 0.9, -5.0).probabilityPercent(4), 0.0)
        assertEquals(0.0, ChanceCurve("교섭", 5.0, -2.0).probabilityPercent(0), 0.0)
        // b == 0, L == 0 도 분모 0 → 0.0
        assertEquals(0.0, ChanceCurve("교섭", 1.0, 0.0).probabilityPercent(0), 0.0)
        // 음수 레벨도 분모가 0 이하이면 0.0
        assertEquals(0.0, ChanceCurve("교섭", 0.9, 4.5).probabilityPercent(-4), 0.0)
        assertEquals(0.0, ChanceCurve("교섭", 0.9, 4.5).probabilityPercent(-5), 0.0)
    }

    @Test
    fun ratioIsClampedToZeroToHundred() {
        // 분자가 음수 → 0% 로 자른다
        assertEquals(0.0, ChanceCurve("교섭", -10.0, 4.0).probabilityPercent(0), 0.0)
        // (L + a) / (L + b) > 1 → 100% 로 자른다
        assertEquals(100.0, ChanceCurve("교섭", 100.0, 4.0).probabilityPercent(0), 0.0)
        assertEquals("100.0%", ChanceCurve("교섭", 100.0, 4.0).probabilityText(0))
    }

    @Test
    fun formulaAndOverlaySummaryText() {
        val curve = ChanceCurve("교섭", 0.9, 4.5, note = "가짜 테스트 수치")
        assertEquals("(L + 0.9) / (L + 4.5)", curve.formulaText)
        assertEquals("교섭 곡선 (L0 20.0% ~ L10 75.2%)", curve.overlaySummary)
        assertEquals("(L + 0) / (L + 4)", ChanceCurve("교섭", 0.0, 4.0).formulaText)
        assertEquals("교섭 곡선 (L0 0.0% ~ L10 71.4%)", ChanceCurve("교섭", 0.0, 4.0).overlaySummary)
    }

    // ---------------------------------------------------------------- 스키마/파싱

    @Test
    fun fixtureWithCurveIsValidAndParsed() {
        val outcome = EventLoader.validateSingle("valid_chance_curve.json", TestData.fixtureText("valid_chance_curve.json"))
        assertTrue("valid_chance_curve.json 은 유효해야 합니다: ${outcome.schemaErrors}", outcome.schemaValid)
        assertTrue(outcome.loaderValid)
        assertTrue(outcome.loadable)

        val event = EventParser.parse(json.parseToJsonElement(TestData.fixtureText("valid_chance_curve.json")).jsonObject)
        val curve = event.choices[0].chance.curve
        assertNotNull(curve)
        assertEquals("교섭", curve!!.stat)
        assertEquals(0.9, curve.a, 0.0)
        assertEquals(4.5, curve.b, 0.0)
        assertEquals("가짜 테스트 수치(검증 예시)", curve.note)
        assertEquals("20.0%", curve.probabilityText(0))
        assertEquals("75.2%", curve.probabilityText(10))
        // 기존 확률 필드는 그대로 보존된다
        assertEquals(80.0, event.choices[0].chance.displayed!!, 0.0)
        assertEquals(75.0, event.choices[0].chance.guide!!, 0.0)
    }

    @Test
    fun integerCoefficientsAndCurveWithoutNoteAreAccepted() {
        val curve = curveJson("""{"stat":"관찰력","a":0,"b":4}""")
        val root = rootWithChance("valid_full.json", curve = curve)
        assertTrue(EventSchemaValidator.schemaErrors(root).toString(), EventSchemaValidator.schemaErrors(root).isEmpty())
        val parsed = EventParser.parse(root)
        val parsedCurve = parsed.choices[0].chance.curve!!
        assertEquals("관찰력", parsedCurve.stat)
        assertEquals(0.0, parsedCurve.a, 0.0)
        assertEquals(4.0, parsedCurve.b, 0.0)
        assertNull(parsedCurve.note)
    }

    @Test
    fun existingFixturesWithoutCurveKeepNullCurve() {
        val expected = json.parseToJsonElement(TestData.fixtureText("expected.json")).jsonObject
        var checked = 0
        for (name in TestData.fixtureNames()) {
            val exp = expected[name]!!.jsonObject
            val schemaValid = (exp["schemaValid"] as JsonPrimitive).content.toBoolean()
            if (!schemaValid) continue
            val root = json.parseToJsonElement(TestData.fixtureText(name)).jsonObject
            val event = EventParser.parse(root)
            if (name == "valid_chance_curve.json") {
                assertNotNull(event.choices[0].chance.curve)
            } else {
                assertNull("curve 가 없는 기존 픽스처는 null 이어야 합니다: $name", event.choices[0].chance.curve)
            }
            checked++
        }
        assertEquals(6, checked) // schemaValid 픽스처 6개(valid 5 + invalid_duplicate_label)
    }

    @Test
    fun shippedAssetsRemainCompatibleWithoutCurve() {
        val files = TestData.assetFiles()
        val report = TestData.assetReport()
        assertEquals(files.size, report.loadedCount)
        assertEquals(238, report.loadedCount)
        assertEquals(0, report.excludedCount)
        assertTrue(report.lastValidationPassed)
        var unknownChanceChoices = 0
        for (event in report.loaded) {
            for (choice in event.choices) {
                assertNull("기존 자산에는 curve 가 없어야 합니다: ${event.id}", choice.chance.curve)
                if (choice.chance.status == "미확인") unknownChanceChoices++
            }
        }
        // 기존 238건의 미확인 선택지 1,638건은 그대로 둔다(임의 값 채우기 없음).
        assertEquals(1638, unknownChanceChoices)
    }

    @Test
    fun curveAloneDoesNotTurnStatusIntoConfirmed() {
        // status=확인 인데 displayed·guide·measured.rate 가 모두 null 이고 curve 만 있으면 여전히 무효.
        val curve = curveJson("""{"stat":"교섭","a":0.9,"b":4.5}""")
        val root = rootWithChance("valid_unknown_chance.json", curve = curve, status = "확인")
        val errors = EventSchemaValidator.schemaErrors(root)
        assertTrue("curve 만으로 status 확인을 만족하면 안 됩니다", errors.isNotEmpty())
        assertTrue(errors.joinToString(" ").contains("확인"))
    }

    @Test
    fun invalidCurveDefinitionsAreRejected() {
        val invalidCurves = listOf(
            "string-curve" to JsonPrimitive("(L+0.9)/(L+4.5)"),
            "missing-stat" to curveJson("""{"a":0.9,"b":4.5}"""),
            "empty-stat" to curveJson("""{"stat":"","a":0.9,"b":4.5}"""),
            "numeric-stat" to curveJson("""{"stat":7,"a":0.9,"b":4.5}"""),
            "missing-a" to curveJson("""{"stat":"교섭","b":4.5}"""),
            "string-a" to curveJson("""{"stat":"교섭","a":"0.9","b":4.5}"""),
            "null-b" to curveJson("""{"stat":"교섭","a":0.9,"b":null}"""),
            "bool-b" to curveJson("""{"stat":"교섭","a":0.9,"b":true}"""),
            "extra-field" to curveJson("""{"stat":"교섭","a":0.9,"b":4.5,"extra":1}"""),
            "numeric-note" to curveJson("""{"stat":"교섭","a":0.9,"b":4.5,"note":5}"""),
            "null-note" to curveJson("""{"stat":"교섭","a":0.9,"b":4.5,"note":null}"""),
            "infinite-a" to JsonObject(
                mapOf(
                    "stat" to JsonPrimitive("교섭"),
                    "a" to JsonPrimitive(Double.POSITIVE_INFINITY),
                    "b" to JsonPrimitive(4.5)
                )
            ),
            "nan-b" to JsonObject(
                mapOf(
                    "stat" to JsonPrimitive("교섭"),
                    "a" to JsonPrimitive(0.9),
                    "b" to JsonPrimitive(Double.NaN)
                )
            )
        )
        for ((label, curve) in invalidCurves) {
            val root = rootWithChance("valid_full.json", curve = curve)
            val errors = EventSchemaValidator.schemaErrors(root)
            assertTrue("[$label] 거부돼야 합니다", errors.isNotEmpty())
            assertTrue("[$label] 오류 메시지에 curve 경로가 있어야 합니다: $errors", errors.joinToString(" ").contains("chance.curve"))
        }
        // 로더 단독 검증도 같은 판정을 내린다
        val badRoot = rootWithChance("valid_full.json", curve = curveJson("""{"stat":"교섭","a":0.9}"""))
        val outcome = EventLoader.validateSingle("bad_curve.json", badRoot.toString())
        assertTrue(outcome.schemaValid.not())
        assertTrue(outcome.schemaErrors.joinToString(" ").contains("chance.curve"))
    }
}
