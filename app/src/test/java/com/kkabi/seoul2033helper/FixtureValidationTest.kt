package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.data.EventLoader
import com.kkabi.seoul2033helper.data.EventParser
import com.kkabi.seoul2033helper.data.EventSchemaValidator
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.URI

/**
 * ZIP 원본 픽스처 18개를 expected.json 과 대조한다.
 * (Python `Draft202012Validator + FormatChecker` 스크립트 scripts/validate_fixtures.py 와 같은 기준)
 * 18번째 `valid_chance_curve.json` 은 2027-01-02 추가한 선택 필드 `chance.curve` 검증용이다.
 */
class FixtureValidationTest {

    private val json = Json { ignoreUnknownKeys = false }

    @Test
    fun fixtureCountIs18AndExpectedHasOnlyTwoKeys() {
        val names = TestData.fixtureNames()
        assertEquals(18, names.size)
        val expected = json.parseToJsonElement(File(TestData.fixturesDir, "expected.json").readText()).jsonObject
        assertEquals(names.toSet(), expected.keys)
        for ((name, value) in expected) {
            val obj = value.jsonObject
            assertEquals("expected.json 키는 schemaValid, loaderValid 두 개만 유지해야 합니다: $name", setOf("schemaValid", "loaderValid"), obj.keys)
        }
    }

    @Test
    fun all18FixturesMatchExpected() {
        val expected = json.parseToJsonElement(File(TestData.fixturesDir, "expected.json").readText()).jsonObject
        var schemaValidCount = 0
        var loaderValidCount = 0
        var loadableCount = 0
        for (name in TestData.fixtureNames()) {
            val outcome = EventLoader.validateSingle(name, TestData.fixtureText(name))
            val exp = expected[name]!!.jsonObject
            val expSchema = (exp["schemaValid"] as JsonPrimitive).content.toBoolean()
            val expLoader = (exp["loaderValid"] as JsonPrimitive).content.toBoolean()
            assertEquals("$name schemaValid", expSchema, outcome.schemaValid)
            assertEquals("$name loaderValid", expLoader, outcome.loaderValid)
            assertEquals("loadable == schemaValid && loaderValid ($name)", outcome.schemaValid && outcome.loaderValid, outcome.loadable)
            if (outcome.schemaValid) schemaValidCount++
            if (outcome.loaderValid) loaderValidCount++
            if (outcome.loadable) loadableCount++
        }
        assertEquals(6, schemaValidCount)   // valid 5 + invalid_duplicate_label(schema 통과)
        assertEquals(5, loaderValidCount)   // valid 5
        assertEquals(5, loadableCount)      // loadable 5
    }

    @Test
    fun duplicateLabelIsSchemaValidButLoaderInvalid() {
        val outcome = EventLoader.validateSingle("invalid_duplicate_label.json", TestData.fixtureText("invalid_duplicate_label.json"))
        assertTrue(outcome.schemaValid)
        assertFalse(outcome.loaderValid)
        assertFalse(outcome.loadable)
        assertTrue(outcome.loaderErrors.joinToString(" ").contains("label"))
    }

    @Test
    fun invalidDateIsRejected() {
        assertFalse(EventSchemaValidator.isValidDate("2026-02-31"))
        assertFalse(EventSchemaValidator.isValidDate("2026-13-01"))
        assertFalse(EventSchemaValidator.isValidDate("2026-2-1"))
        assertTrue(EventSchemaValidator.isValidDate("2026-12-30"))
        assertTrue(EventSchemaValidator.isValidDate("2024-02-29"))

        val text = TestData.fixtureText("valid_full.json").replaceFirst("2026-12-30", "2026-02-31")
        val outcome = EventLoader.validateSingle("bad_date.json", text)
        assertFalse(outcome.schemaValid)
        assertFalse(outcome.loaderValid)
        assertTrue(outcome.schemaErrors.joinToString(" ").contains("2026-02-31"))
    }

    @Test
    fun schemaVersionMustBe1() {
        val obj = json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject
        val modified = JsonObject(obj + ("schemaVersion" to JsonPrimitive(2)))
        val errors = EventSchemaValidator.schemaErrors(modified)
        assertTrue(errors.joinToString(" ").contains("schemaVersion"))
        val outcome = EventLoader.validateSingle("v2.json", modified.toString())
        assertFalse(outcome.schemaValid)
    }

    @Test
    fun stateAndTitleRequirementTypesAreAccepted() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject
        val choices = root["choices"]!! as JsonArray
        val firstChoice = choices[0].jsonObject
        // 2027-01-02 배치 2: requires.type 에 state(상태)·title(칭호) 를 추가했다.
        for (type in listOf("state", "title")) {
            val req = JsonObject(mapOf("type" to JsonPrimitive(type), "name" to JsonPrimitive("미쳐버림")))
            val withReq = JsonObject(firstChoice + ("requires" to JsonArray(listOf(req))))
            val modified = JsonObject(root + ("choices" to JsonArray(listOf(withReq))))
            assertTrue(
                "$type 타입이 허용돼야 합니다: ${EventSchemaValidator.schemaErrors(modified)}",
                EventSchemaValidator.schemaErrors(modified).isEmpty()
            )
        }
        val unknown = JsonObject(mapOf("type" to JsonPrimitive("trait"), "name" to JsonPrimitive("미쳐버림")))
        val bad = JsonObject(firstChoice + ("requires" to JsonArray(listOf(unknown))))
        assertTrue(EventSchemaValidator.schemaErrors(JsonObject(root + ("choices" to JsonArray(listOf(bad))))).isNotEmpty())
    }

    @Test
    fun anyOfRequirementIsAcceptedAndValidated() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject
        val choices = root["choices"]!! as JsonArray
        val firstChoice = choices[0].jsonObject
        // 2027-01-02 배치 3: requires[] 에 OR 조건 anyOf(대안 2개 이상 + note)를 추가했다.
        val alt1 = JsonObject(mapOf("type" to JsonPrimitive("gadget"), "name" to JsonPrimitive("화염병")))
        val alt2 = JsonObject(mapOf("type" to JsonPrimitive("gadget"), "name" to JsonPrimitive("화염 방사기")))
        val anyOf = JsonObject(
            mapOf(
                "anyOf" to JsonArray(listOf(alt1, alt2)),
                "note" to JsonPrimitive("원문: 화염병 or 화염방사기")
            )
        )
        fun withRequires(req: JsonObject): JsonObject =
            JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(firstChoice + ("requires" to JsonArray(listOf(req))))))))

        assertTrue(
            "anyOf 조건이 허용돼야 합니다: ${EventSchemaValidator.schemaErrors(withRequires(anyOf))}",
            EventSchemaValidator.schemaErrors(withRequires(anyOf)).isEmpty()
        )
        // 대안이 1개면 거부
        val single = JsonObject(mapOf("anyOf" to JsonArray(listOf(alt1))))
        assertTrue(EventSchemaValidator.schemaErrors(withRequires(single)).isNotEmpty())
        // anyOf 와 type·name 을 같이 쓰면 거부
        val mixed = JsonObject(
            mapOf(
                "anyOf" to JsonArray(listOf(alt1, alt2)),
                "type" to JsonPrimitive("gadget"),
                "name" to JsonPrimitive("화염병")
            )
        )
        assertTrue(EventSchemaValidator.schemaErrors(withRequires(mixed)).isNotEmpty())
        // anyOf 안 대안의 타입이 잘못되면 거부
        val badAlt = JsonObject(
            mapOf("anyOf" to JsonArray(listOf(alt1, JsonObject(mapOf("type" to JsonPrimitive("trait"), "name" to JsonPrimitive("x"))))))
        )
        assertTrue(EventSchemaValidator.schemaErrors(withRequires(badAlt)).isNotEmpty())
        // 파서: anyOf 항목을 Requirement.anyOf 로 읽고 displayText 가 '또는' 으로 잇는다
        val parsed = EventParser.parse(withRequires(anyOf))
        val req = parsed.choices[0].requires[0]
        assertTrue(req.isAnyOf)
        assertEquals(2, req.anyOf.size)
        assertEquals("가젯 화염병 또는 가젯 화염 방사기", req.displayText)
        assertEquals("원문: 화염병 or 화염방사기", req.note)
    }

    @Test
    fun extraFieldAtAnyLevelIsRejected() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject
        val withRootExtra = JsonObject(root + ("extraField" to JsonPrimitive("x")))
        assertTrue(EventSchemaValidator.schemaErrors(withRootExtra).joinToString(" ").contains("추가 필드"))

        val eventObj = root["event"]!!.jsonObject
        val withEventExtra = JsonObject(
            root + ("event" to JsonObject(eventObj + ("unknown" to JsonPrimitive(1))))
        )
        assertTrue(EventSchemaValidator.schemaErrors(withEventExtra).isNotEmpty())

        val choices = root["choices"]!! as JsonArray
        val firstChoice = choices[0].jsonObject
        val chance = firstChoice["chance"]!!.jsonObject
        val withChanceExtra = JsonObject(
            root + ("choices" to JsonArray(listOf(JsonObject(firstChoice + ("chance" to JsonObject(chance + ("extra" to JsonPrimitive(true))))))))
        )
        assertTrue(EventSchemaValidator.schemaErrors(withChanceExtra).isNotEmpty())
    }

    @Test
    fun missingRequiredFieldIsRejected() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject
        val missingChoices = JsonObject(root - "choices")
        assertTrue(EventSchemaValidator.schemaErrors(missingChoices).joinToString(" ").contains("choices"))
        val eventObj = root["event"]!!.jsonObject
        val missingTitle = JsonObject(root + ("event" to JsonObject(eventObj - "title")))
        assertTrue(EventSchemaValidator.schemaErrors(missingTitle).joinToString(" ").contains("title"))
    }

    @Test
    fun numericGuideIsPercentAndDisplayedIsPreservedSeparately() {
        val event = EventParser.parse(json.parseToJsonElement(TestData.fixtureText("valid_full.json")).jsonObject)
        val chance = event.choices[0].chance
        assertEquals(80.0, chance.displayed!!, 0.0)
        assertEquals(75.0, chance.guide!!, 0.0)
        assertEquals(60.0, chance.measured.rate!!, 0.0)
        assertEquals(5, chance.measured.samples)
        // p0 환산은 guide / 100 (0~1)
        assertEquals(0.75, chance.guide!! / 100.0, 0.0)
    }

    @Test
    fun samplesZeroRequiresNullRateAndNumericRateRequiresSamples() {
        val valid = TestData.fixtureText("valid_guide_only.json")
        assertTrue(EventLoader.validateSingle("valid_guide_only.json", valid).schemaValid)

        val root = json.parseToJsonElement(valid).jsonObject
        val choices = root["choices"]!! as JsonArray
        val c = choices[0].jsonObject
        val chance = c["chance"]!!.jsonObject
        val measured = chance["measured"]!!.jsonObject

        // samples=0 인데 rate 숫자 -> schema invalid
        val badMeasured = JsonObject(measured + ("rate" to JsonPrimitive(30)))
        val badChance = JsonObject(chance + ("measured" to badMeasured))
        val bad = JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(c + ("chance" to badChance))))))
        assertTrue(EventLoader.validateSingle("samples0_rate30.json", bad.toString()).schemaValid.not())

        // rate 숫자인데 samples=0 -> schema invalid
        val badMeasured2 = JsonObject(measured + ("rate" to JsonPrimitive(30)) + ("samples" to JsonPrimitive(0)))
        val badChance2 = JsonObject(chance + ("measured" to badMeasured2))
        val bad2 = JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(c + ("chance" to badChance2))))))
        assertTrue(EventLoader.validateSingle("rate30_samples0.json", bad2.toString()).schemaValid.not())
    }

    @Test
    fun statusAndNumbersBidirectionalRules() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_unknown_chance.json")).jsonObject
        val choices = root["choices"]!! as JsonArray
        val c = choices[0].jsonObject
        val chance = c["chance"]!!.jsonObject

        // status=미확인 인데 displayed 숫자 -> invalid
        val unknownWithNumber = JsonObject(chance + ("displayed" to JsonPrimitive(10)))
        val invalid1 = JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(c + ("chance" to unknownWithNumber))))))
        assertTrue(EventSchemaValidator.schemaErrors(invalid1).isNotEmpty())

        // status=확인 인데 셋 다 null -> invalid
        val confirmNoNumber = JsonObject(chance + ("status" to JsonPrimitive("확인")))
        val invalid2 = JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(c + ("chance" to confirmNoNumber))))))
        assertTrue(EventSchemaValidator.schemaErrors(invalid2).isNotEmpty())

        // status=확인 + guide 숫자 -> valid
        val confirmWithGuide = JsonObject(chance + ("status" to JsonPrimitive("확인")) + ("guide" to JsonPrimitive(40)))
        val valid = JsonObject(root + ("choices" to JsonArray(listOf(JsonObject(c + ("chance" to confirmWithGuide))))))
        assertTrue(EventSchemaValidator.schemaErrors(valid).isEmpty())
    }

    @Test
    fun invalidFixturesEachHaveSchemaOrLoaderErrors() {
        for (name in TestData.fixtureNames().filter { it.startsWith("invalid_") }) {
            val outcome = EventLoader.validateSingle(name, TestData.fixtureText(name))
            val expected = json.parseToJsonElement(File(TestData.fixturesDir, "expected.json").readText()).jsonObject[name]!!.jsonObject
            val expSchema = (expected["schemaValid"] as JsonPrimitive).content.toBoolean()
            val expLoader = (expected["loaderValid"] as JsonPrimitive).content.toBoolean()
            if (!expSchema) {
                assertTrue("$name 은 schema 오류가 있어야 합니다", outcome.schemaErrors.isNotEmpty())
            }
            if (!expLoader) {
                assertFalse("$name 은 loaderValid=false 여야 합니다", outcome.loaderValid)
            }
        }
    }

    @Test
    fun oneBrokenFileDoesNotStopOthersAndDuplicateIdAndLabelAreIsolated() {
        val validA = TestData.fixtureText("valid_full.json")
        val validMulti = TestData.fixtureText("valid_multi_choice.json")
        val validGuide = TestData.fixtureText("valid_guide_only.json")
        val duplicateLabel = TestData.fixtureText("invalid_duplicate_label.json")
        val badId = TestData.fixtureText("invalid_bad_id.json")
        // valid_full 과 같은 id(sample_event_slug)를 가진 두 번째 파일 (전역 id 중복)
        val duplicateId = validA.replaceFirst("\"샘플 선택지 A\"", "\"샘플 선택지 A2\"")

        val assets = TestData.assetFiles()
        val files = buildList {
            addAll(assets)
            add("valid_a.json" to validA)
            add("broken.json" to "{ not valid json")
            add("bad_id.json" to badId)
            add("dup_label.json" to duplicateLabel)
            add("dup_id.json" to duplicateId)
            // valid_full id 와 겹치지 않는 정상 파일 하나 더
            add("valid_guide_unique.json" to validGuide.replaceFirst("sample_event_slug", "sample_event_unique_guide"))
            add("valid_multi_unique.json" to validMulti.replaceFirst("sample_event_slug", "sample_event_unique_multi"))
        }
        val report = EventLoader.load(files)

        assertEquals(files.size, report.totalJson)
        // 실제 자산 전체 + valid_a 1 + unique 2 가 정상 로드된다
        assertEquals(assets.size + 3, report.loadedCount)
        assertEquals(4, report.excludedCount) // broken, bad_id, dup_label, dup_id
        assertEquals(1, report.parseFailed)
        assertEquals(1, report.schemaFailed)
        assertEquals(2, report.loaderFailed)
        assertEquals(2, report.validationFailedCount)
        assertFalse(report.lastValidationPassed)

        val dupIdIssue = report.issues.first { it.fileName == "dup_id.json" }
        assertTrue(dupIdIssue.messages.joinToString(" ").contains("id 중복"))
        val dupLabelIssue = report.issues.first { it.fileName == "dup_label.json" }
        assertTrue(dupLabelIssue.messages.joinToString(" ").contains("label"))
        assertTrue(report.loaded.any { it.id == "sample_event_slug" })
        assertTrue(report.loadedFiles.contains("valid_a.json"))
        assertFalse(report.loadedFiles.contains("dup_id.json"))
    }

    @Test
    fun shippedRealAssetsLoadCleanlyWithDistinctIds() {
        val report = TestData.assetReport()
        val files = TestData.assetFiles()
        assertEquals(files.size, report.totalJson)
        assertEquals(files.size, report.loadedCount)
        assertEquals(0, report.excludedCount)
        assertEquals(0, report.validationFailedCount)
        assertTrue(report.lastValidationPassed)
        assertEquals(files.size, report.loaded.map { it.id }.toSet().size)
        for (event in report.loaded) {
            assertEquals(1, event.schemaVersion)
            assertFalse(event.event.title.contains("샘플"))
            assertFalse(event.event.source.contains("샘플 데이터"))
            val sourceHost = runCatching { URI(event.event.source).host }.getOrNull()
            // 출처 호스트: 나무위키(namu.wiki) + seore.org(서울 통신망 인카운터 원문). 새 출처를 쓰려면 여기에 추가한다.
            assertTrue(
                "출처는 namu.wiki 또는 seore.org 호스트여야 합니다: ${event.event.source}",
                sourceHost == "namu.wiki" || sourceHost == "www.namu.wiki" ||
                    sourceHost == "seore.org" || sourceHost == "www.seore.org"
            )
            // 확인일은 배치마다 다르므로 날짜 형식만 본다(특정 날짜에 고정하면 다음 배치에서 깨진다).
            assertTrue(EventSchemaValidator.isValidDate(event.event.checkedAt))
            assertTrue(event.choices.all { it.sources.isNotEmpty() })
        }
    }

    @Test
    fun testOnlySampleEventsStillLoadCleanly() {
        val report = TestData.sampleReport()
        assertEquals(3, report.totalJson)
        assertEquals(3, report.loadedCount)
        assertEquals(0, report.excludedCount)
        assertTrue(report.lastValidationPassed)
        assertEquals(3, report.loaded.map { it.id }.toSet().size)
    }

    @Test
    fun parserIgnoresNothingAndKeepsAllFields() {
        val root = json.parseToJsonElement(TestData.fixtureText("valid_multi_choice.json")).jsonObject
        val event = EventParser.parse(root)
        assertTrue(event.choices.size >= 2)
        assertTrue(event.choices.all { it.sources.isNotEmpty() })
        assertTrue(event.event.keywords.isNotEmpty())
    }
}
