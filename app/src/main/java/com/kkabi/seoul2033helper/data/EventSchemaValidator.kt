package com.kkabi.seoul2033helper.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/**
 * `schema/event.schema.json` (JSON Schema Draft 2020-12)과 동등한 규칙을 Kotlin으로 검증한다.
 *
 * 앱 런타임에는 Draft 2020-12 전용 검증 라이브러리를 넣지 않는다(오프라인·무네트워크·APK 경량 유지).
 * 대신 이 검증기가 스키마의 속성/필수/추가금지/enum/const/pattern/범위/oneOf/allOf 교차 규칙과
 * 날짜 `format: date`(존재하지 않는 날짜 2026-02-31 거부)를 동일하게 적용하고,
 * `scripts/validate_fixtures.py` 가 같은 18개 픽스처를 Python `Draft202012Validator + FormatChecker`로
 * 반복 실행해 대조한다.
 *
 * 이 검증기가 판정하는 `schemaValid` 와 별개로, 스키마로 표현할 수 없는 로더 규칙
 * (사건 내 choices[].label 중복, 전체 사건 id 중복)은 [EventLoader] 가 `loaderValid` 로 판정한다.
 */
object EventSchemaValidator {

    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9_-]{1,63}$")
    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private val ROOT_KEYS = setOf("schemaVersion", "id", "event", "choices")
    private val EVENT_KEYS = setOf("title", "keywords", "source", "version", "checked_at")
    private val CHOICE_KEYS = setOf("label", "requires", "selectable", "chance", "outcome", "sources", "checked_at")
    private val REQUIRE_KEYS = setOf("type", "name", "level")
    private val ANY_OF_KEYS = setOf("anyOf", "note")

    /** requires[].type 허용값 — schema/event.schema.json 의 enum 과 같은 순서를 유지한다. */
    private val REQUIREMENT_TYPES = listOf("ability", "gadget", "state", "title")
    private val CHANCE_KEYS = setOf("displayed", "guide", "measured", "status", "note", "curve")
    private val CHANCE_REQUIRED_KEYS = setOf("displayed", "guide", "measured", "status", "note")
    private val MEASURED_KEYS = setOf("rate", "samples")
    private val CURVE_KEYS = setOf("stat", "a", "b", "note")
    private val CURVE_REQUIRED_KEYS = setOf("stat", "a", "b")
    private val OUTCOME_KEYS = setOf("success", "failure", "one_time", "next")
    private val OUTCOME_REQUIRED_KEYS = setOf("success", "failure", "one_time")
    private val NEXT_KEYS = setOf("success", "failure")
    private val SUCCESS_KEYS = setOf("text", "gain")
    private val FAILURE_KEYS = setOf("text", "loss")
    private val SOURCE_OBJECT_KEYS = setOf("url", "checked_at", "version")

    fun schemaErrors(root: JsonElement): List<String> {
        val errors = mutableListOf<String>()
        val obj = root as? JsonObject
        if (obj == null) {
            errors.add("최상위는 JSON 객체여야 합니다")
            return errors
        }
        checkObjectKeys(obj, ROOT_KEYS, ROOT_KEYS, "root", errors)

        obj["schemaVersion"]?.let { el ->
            val number = asNumber(el)
            if (number == null || number != 1.0) errors.add("schemaVersion 은 1 이어야 합니다 (schemaVersion != 1 거부)")
        }
        obj["id"]?.let { el ->
            val s = asString(el)
            if (s == null) {
                errors.add("id: 문자열이어야 합니다")
            } else if (!ID_REGEX.matches(s)) {
                errors.add("id: 형식이 잘못되었습니다(^[a-z0-9][a-z0-9_-]{1,63}$): $s")
            }
        }
        obj["event"]?.let { validateEvent(it, errors) }
        obj["choices"]?.let { validateChoices(it, errors) }
        return errors
    }

    private fun validateEvent(el: JsonElement, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("event: 객체여야 합니다")
            return
        }
        checkObjectKeys(obj, EVENT_KEYS, EVENT_KEYS, "event", errors)
        obj["title"]?.let { item ->
            val s = asString(item)
            if (s == null || s.isEmpty()) errors.add("event.title: 1자 이상의 문자열이어야 합니다")
        }
        obj["keywords"]?.let { item ->
            val arr = item as? JsonArray
            if (arr == null) {
                errors.add("event.keywords: 배열이어야 합니다")
            } else {
                if (arr.isEmpty()) errors.add("event.keywords: 1개 이상이어야 합니다")
                arr.forEachIndexed { index, keyword ->
                    val s = asString(keyword)
                    if (s == null || s.isEmpty()) errors.add("event.keywords[$index]: 1자 이상의 문자열이어야 합니다")
                }
            }
        }
        obj["source"]?.let { item ->
            val s = asString(item)
            if (s == null || s.isEmpty()) errors.add("event.source: 1자 이상의 문자열이어야 합니다")
        }
        obj["version"]?.let { item ->
            if (!isJsonNull(item) && asString(item) == null) errors.add("event.version: 문자열 또는 null 이어야 합니다")
        }
        obj["checked_at"]?.let { checkDate(it, "event.checked_at", errors) }
    }

    private fun validateChoices(el: JsonElement, errors: MutableList<String>) {
        val arr = el as? JsonArray
        if (arr == null) {
            errors.add("choices: 배열이어야 합니다")
            return
        }
        if (arr.isEmpty()) errors.add("choices: 1개 이상이어야 합니다")
        arr.forEachIndexed { index, choice -> validateChoice(choice, "choices[$index]", errors) }
    }

    private fun validateChoice(el: JsonElement, path: String, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("$path: 객체여야 합니다")
            return
        }
        checkObjectKeys(obj, CHOICE_KEYS, CHOICE_KEYS, path, errors)
        obj["label"]?.let { item ->
            val s = asString(item)
            if (s == null || s.isEmpty()) errors.add("$path.label: 1자 이상의 문자열이어야 합니다")
        }
        obj["requires"]?.let { item ->
            val arr = item as? JsonArray
            if (arr == null) {
                errors.add("$path.requires: 배열이어야 합니다")
            } else {
                arr.forEachIndexed { index, req -> validateRequirement(req, "$path.requires[$index]", errors) }
            }
        }
        obj["selectable"]?.let { item ->
            val s = asString(item)
            if (s == null || s !in setOf("green", "red", "unknown")) {
                errors.add("$path.selectable: green|red|unknown 중 하나여야 합니다")
            }
        }
        obj["chance"]?.let { validateChance(it, "$path.chance", errors) }
        obj["outcome"]?.let { validateOutcome(it, "$path.outcome", errors) }
        obj["sources"]?.let { validateSources(it, "$path.sources", errors) }
        obj["checked_at"]?.let { checkDate(it, "$path.checked_at", errors) }
    }

    private fun validateRequirement(el: JsonElement, path: String, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("$path: 객체여야 합니다")
            return
        }
        if (obj.containsKey("anyOf")) {
            // OR 조건(2027-01-02 배치 3) — 대안 2개 이상, 안에 anyOf 중첩 금지.
            checkObjectKeys(obj, setOf("anyOf"), ANY_OF_KEYS, path, errors)
            val arr = obj["anyOf"] as? JsonArray
            if (arr == null) {
                errors.add("$path.anyOf: 배열이어야 합니다")
            } else {
                if (arr.size < 2) errors.add("$path.anyOf: 2개 이상이어야 합니다")
                arr.forEachIndexed { index, item ->
                    val inner = item as? JsonObject
                    if (inner == null) {
                        errors.add("$path.anyOf[$index]: 객체여야 합니다")
                    } else if (inner.containsKey("anyOf")) {
                        errors.add("$path.anyOf[$index]: anyOf 안에는 anyOf 를 넣을 수 없습니다")
                    } else {
                        validateSingleRequirement(inner, "$path.anyOf[$index]", errors)
                    }
                }
            }
            obj["note"]?.let { item ->
                if (!isJsonNull(item) && asString(item) == null) errors.add("$path.note: 문자열 또는 null 이어야 합니다")
            }
            return
        }
        validateSingleRequirement(obj, path, errors)
    }

    private fun validateSingleRequirement(obj: JsonObject, path: String, errors: MutableList<String>) {
        checkObjectKeys(obj, setOf("type", "name"), REQUIRE_KEYS, path, errors)
        obj["type"]?.let { item ->
            val s = asString(item)
            if (s == null || s !in REQUIREMENT_TYPES) errors.add("$path.type: ${REQUIREMENT_TYPES.joinToString("|")} 중 하나여야 합니다")
        }
        obj["name"]?.let { item ->
            val s = asString(item)
            if (s == null || s.isEmpty()) errors.add("$path.name: 1자 이상의 문자열이어야 합니다")
        }
        if (obj.containsKey("level")) {
            val item = obj["level"]
            if (!isJsonNull(item)) {
                val n = asInteger(item)
                if (n == null || n < 1) errors.add("$path.level: null 또는 1 이상의 정수여야 합니다")
            }
        }
    }

    private fun validateChance(el: JsonElement, path: String, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("$path: 객체여야 합니다")
            return
        }
        checkObjectKeys(obj, CHANCE_REQUIRED_KEYS, CHANCE_KEYS, path, errors)
        obj["displayed"]?.let { validatePercent(it, "$path.displayed", errors) }
        obj["guide"]?.let { validatePercent(it, "$path.guide", errors) }

        var measuredRate: Double? = null
        var samples: Long? = null
        obj["measured"]?.let { item ->
            val m = item as? JsonObject
            if (m == null) {
                errors.add("$path.measured: 객체여야 합니다")
            } else {
                checkObjectKeys(m, MEASURED_KEYS, MEASURED_KEYS, "$path.measured", errors)
                m["rate"]?.let { validatePercent(it, "$path.measured.rate", errors) }
                m["samples"]?.let { s ->
                    val n = asInteger(s)
                    if (n == null || n < 0) {
                        errors.add("$path.measured.samples: 0 이상의 정수여야 합니다")
                    } else {
                        samples = n
                    }
                }
                measuredRate = if (isJsonNull(m["rate"])) null else asNumber(m["rate"])
            }
        }

        var status: String? = null
        obj["status"]?.let { item ->
            val s = asString(item)
            if (s == null || s !in setOf("확인", "미확인")) {
                errors.add("$path.status: 확인|미확인이어야 합니다")
            } else {
                status = s
            }
        }
        obj["note"]?.let { item ->
            if (!isJsonNull(item) && asString(item) == null) errors.add("$path.note: 문자열 또는 null 이어야 합니다")
        }
        // 선택 필드 chance.curve — 있을 때만 방어 검증한다(기존 데이터에는 없다).
        obj["curve"]?.let { validateChanceCurve(it, "$path.curve", errors) }

        val displayed = if (isJsonNull(obj["displayed"])) null else asNumber(obj["displayed"])
        val guide = if (isJsonNull(obj["guide"])) null else asNumber(obj["guide"])
        val measuredRateVal: Double? = measuredRate
        val samplesVal: Long? = samples
        val statusVal: String? = status
        val anyNumber = displayed != null || guide != null || measuredRateVal != null

        // allOf 교차 규칙 (양방향)
        if (samplesVal != null && samplesVal == 0L && measuredRateVal != null) {
            errors.add("$path: measured.samples 가 0이면 rate 는 null 이어야 합니다")
        }
        if (measuredRateVal != null && (samplesVal == null || samplesVal < 1L)) {
            errors.add("$path: rate 가 숫자이면 samples 는 1 이상이어야 합니다")
        }
        if (statusVal == "확인" && !anyNumber) {
            errors.add("$path: status 가 확인이면 displayed·guide·measured.rate 중 하나는 숫자여야 합니다")
        }
        if (statusVal == "미확인" && anyNumber) {
            errors.add("$path: status 가 미확인이면 displayed·guide·measured.rate 는 모두 null 이어야 합니다")
        }
    }

    /** `chance.curve` 선택 필드 — 객체, 필수 stat·a·b, 추가 필드 금지, a·b 는 유한한 숫자. */
    private fun validateChanceCurve(el: JsonElement, path: String, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("$path: 객체여야 합니다")
            return
        }
        checkObjectKeys(obj, CURVE_REQUIRED_KEYS, CURVE_KEYS, path, errors)
        obj["stat"]?.let { item ->
            val s = asString(item)
            if (s == null || s.isEmpty()) errors.add("$path.stat: 1자 이상의 문자열이어야 합니다")
        }
        for (key in listOf("a", "b")) {
            obj[key]?.let { item ->
                val n = asNumber(item)
                if (n == null || !n.isFinite()) {
                    errors.add("$path.$key: 유한한 숫자여야 합니다")
                }
            }
        }
        obj["note"]?.let { item ->
            if (asString(item) == null) errors.add("$path.note: 문자열이어야 합니다")
        }
    }

    private fun validatePercent(el: JsonElement, path: String, errors: MutableList<String>) {
        if (isJsonNull(el)) return
        val n = asNumber(el)
        if (n == null) {
            errors.add("$path: 숫자(0~100) 또는 null 이어야 합니다")
        } else if (n < 0.0 || n > 100.0) {
            errors.add("$path: 0~100 범위를 벗어났습니다: $n")
        }
    }

    private fun validateOutcome(el: JsonElement, path: String, errors: MutableList<String>) {
        val obj = el as? JsonObject
        if (obj == null) {
            errors.add("$path: 객체여야 합니다")
            return
        }
        checkObjectKeys(obj, OUTCOME_REQUIRED_KEYS, OUTCOME_KEYS, path, errors)
        obj["success"]?.let { item ->
            val s = item as? JsonObject
            if (s == null) {
                errors.add("$path.success: 객체여야 합니다")
            } else {
                checkObjectKeys(s, SUCCESS_KEYS, SUCCESS_KEYS, "$path.success", errors)
                s["text"]?.let { t -> if (asString(t) == null) errors.add("$path.success.text: 문자열이어야 합니다") }
                s["gain"]?.let { g -> validateStringArray(g, "$path.success.gain", errors) }
            }
        }
        obj["failure"]?.let { item ->
            val f = item as? JsonObject
            if (f == null) {
                errors.add("$path.failure: 객체여야 합니다")
            } else {
                checkObjectKeys(f, FAILURE_KEYS, FAILURE_KEYS, "$path.failure", errors)
                f["text"]?.let { t -> if (asString(t) == null) errors.add("$path.failure.text: 문자열이어야 합니다") }
                f["loss"]?.let { l -> validateStringArray(l, "$path.failure.loss", errors) }
            }
        }
        obj["one_time"]?.let { item ->
            if (asBoolean(item) == null) errors.add("$path.one_time: boolean 이어야 합니다")
        }
        obj["next"]?.let { item ->
            val n = item as? JsonObject
            if (n == null) {
                errors.add("$path.next: 객체여야 합니다")
            } else {
                checkObjectKeys(n, emptySet(), NEXT_KEYS, "$path.next", errors)
                for (side in NEXT_KEYS) {
                    n[side]?.let { v ->
                        if (v !is JsonNull && asString(v) == null) {
                            errors.add("$path.next.$side: 문자열 또는 null 이어야 합니다")
                        }
                    }
                }
            }
        }
    }

    private fun validateStringArray(el: JsonElement, path: String, errors: MutableList<String>) {
        val arr = el as? JsonArray
        if (arr == null) {
            errors.add("$path: 배열이어야 합니다")
            return
        }
        arr.forEachIndexed { index, item ->
            if (asString(item) == null) errors.add("$path[$index]: 문자열이어야 합니다")
        }
    }

    private fun validateSources(el: JsonElement, path: String, errors: MutableList<String>) {
        val arr = el as? JsonArray
        if (arr == null) {
            errors.add("$path: 배열이어야 합니다")
            return
        }
        if (arr.isEmpty()) errors.add("$path: 1개 이상이어야 합니다")
        arr.forEachIndexed { index, item ->
            val itemPath = "$path[$index]"
            when (item) {
                is JsonPrimitive -> {
                    if (!item.isString || item.content.isEmpty()) {
                        errors.add("$itemPath: 1자 이상의 출처 문자열 또는 출처 객체여야 합니다")
                    }
                }
                is JsonObject -> {
                    checkObjectKeys(item, setOf("url"), SOURCE_OBJECT_KEYS, itemPath, errors)
                    item["url"]?.let { u ->
                        val s = asString(u)
                        if (s == null || s.isEmpty()) errors.add("$itemPath.url: 1자 이상의 문자열이어야 합니다")
                    }
                    item["checked_at"]?.let { checkDate(it, "$itemPath.checked_at", errors) }
                    item["version"]?.let { v ->
                        if (!isJsonNull(v) && asString(v) == null) errors.add("$itemPath.version: 문자열 또는 null 이어야 합니다")
                    }
                }
                else -> errors.add("$itemPath: 출처 문자열 또는 출처 객체여야 합니다")
            }
        }
    }

    private fun checkObjectKeys(
        obj: JsonObject,
        required: Set<String>,
        allowed: Set<String>,
        path: String,
        errors: MutableList<String>
    ) {
        for (key in required) {
            if (!obj.containsKey(key)) errors.add("$path: 필수 필드 누락: $key")
        }
        for (key in obj.keys) {
            if (key !in allowed) errors.add("$path: 허용되지 않은 추가 필드: $key")
        }
    }

    private fun checkDate(el: JsonElement, path: String, errors: MutableList<String>) {
        val s = asString(el)
        if (s == null) {
            errors.add("$path: 날짜 문자열(YYYY-MM-DD)이어야 합니다")
            return
        }
        if (!isValidDate(s)) errors.add("$path: 존재하지 않거나 형식이 잘못된 날짜입니다: $s")
    }

    /** 날짜 format(date) 검증 — 2026-02-31 같은 존재하지 않는 날짜를 거부한다. */
    fun isValidDate(value: String): Boolean {
        if (!DATE_REGEX.matches(value)) return false
        return try {
            LocalDate.parse(value)
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun isJsonNull(el: JsonElement?): Boolean = el == null || el is JsonNull

    private fun asString(el: JsonElement?): String? {
        val p = el as? JsonPrimitive ?: return null
        return if (p.isString) p.content else null
    }

    private fun asNumber(el: JsonElement?): Double? {
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.content.toDoubleOrNull()
    }

    private fun asInteger(el: JsonElement?): Long? {
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        p.content.toLongOrNull()?.let { return it }
        val d = p.content.toDoubleOrNull() ?: return null
        if (!d.isFinite()) return null
        if (d != Math.floor(d)) return null
        if (Math.abs(d) > 9.007199254740992E15) return null
        return d.toLong()
    }

    private fun asBoolean(el: JsonElement?): Boolean? {
        val p = el as? JsonPrimitive ?: return null
        if (p.isString) return null
        return when (p.content) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }
}

/** 검증을 통과한 JSON 트리를 [EventFile] 모델로 옮긴다. */
object EventParser {

    fun parse(root: JsonObject): EventFile {
        val eventObj = root["event"] as JsonObject
        val info = EventInfo(
            title = eventObj.str("title"),
            keywords = (eventObj["keywords"] as JsonArray).map { (it as JsonPrimitive).content },
            source = eventObj.str("source"),
            version = eventObj.optString("version"),
            checkedAt = eventObj.str("checked_at")
        )
        val choices = (root["choices"] as JsonArray).map { parseChoice(it as JsonObject) }
        val versionNumber = (root["schemaVersion"] as JsonPrimitive).content.toDouble().toInt()
        return EventFile(
            schemaVersion = versionNumber,
            id = root.str("id"),
            event = info,
            choices = choices
        )
    }

    private fun parseChoice(obj: JsonObject): Choice {
        val requires = (obj["requires"] as JsonArray).map { parseRequirement(it) }
        val chanceObj = obj["chance"] as JsonObject
        val measuredObj = chanceObj["measured"] as JsonObject
        val curve = (chanceObj["curve"] as? JsonObject)?.let { curveObj ->
            ChanceCurve(
                stat = curveObj.str("stat"),
                a = (curveObj["a"] as JsonPrimitive).content.toDouble(),
                b = (curveObj["b"] as JsonPrimitive).content.toDouble(),
                note = curveObj.optString("note")
            )
        }
        val chance = Chance(
            displayed = chanceObj.optDouble("displayed"),
            guide = chanceObj.optDouble("guide"),
            measured = Measured(
                rate = measuredObj.optDouble("rate"),
                samples = (measuredObj["samples"] as JsonPrimitive).content.toDouble().toInt()
            ),
            status = chanceObj.str("status"),
            note = chanceObj.optString("note"),
            curve = curve
        )
        val outcomeObj = obj["outcome"] as JsonObject
        val successObj = outcomeObj["success"] as JsonObject
        val failureObj = outcomeObj["failure"] as JsonObject
        val outcome = Outcome(
            success = OutcomeSide(
                text = successObj.str("text"),
                items = (successObj["gain"] as JsonArray).map { (it as JsonPrimitive).content }
            ),
            failure = OutcomeSide(
                text = failureObj.str("text"),
                items = (failureObj["loss"] as JsonArray).map { (it as JsonPrimitive).content }
            ),
            oneTime = (outcomeObj["one_time"] as JsonPrimitive).content.toBoolean(),
            nextSuccess = (outcomeObj["next"] as? JsonObject)?.optString("success"),
            nextFailure = (outcomeObj["next"] as? JsonObject)?.optString("failure")
        )
        val sources = (obj["sources"] as JsonArray).map { item ->
            when (item) {
                is JsonPrimitive -> SourceRef(url = item.content)
                is JsonObject -> SourceRef(
                    url = item.str("url"),
                    checkedAt = item.optString("checked_at"),
                    version = item.optString("version")
                )
                else -> SourceRef(url = item.toString())
            }
        }
        return Choice(
            label = obj.str("label"),
            requires = requires,
            selectable = obj.str("selectable"),
            chance = chance,
            outcome = outcome,
            sources = sources,
            checkedAt = obj.str("checked_at")
        )
    }

    /** requires[] 한 항목 — 단일 조건(type·name·level) 또는 OR 조건(anyOf + note, 2027-01-02 배치 3). */
    private fun parseRequirement(item: JsonElement): Requirement {
        val r = item as JsonObject
        val anyOfArr = r["anyOf"] as? JsonArray
        if (anyOfArr != null) {
            return Requirement(
                type = "",
                name = "",
                level = null,
                anyOf = anyOfArr.map { parseRequirement(it) },
                note = r.optString("note")
            )
        }
        return Requirement(
            type = r.str("type"),
            name = r.str("name"),
            level = r.optInt("level")
        )
    }

    private fun JsonObject.str(key: String): String = (this[key] as JsonPrimitive).content

    private fun JsonObject.optString(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as JsonPrimitive).content
    }

    private fun JsonObject.optDouble(key: String): Double? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as JsonPrimitive).content.toDoubleOrNull()
    }

    private fun JsonObject.optInt(key: String): Int? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as JsonPrimitive).content.toDoubleOrNull()?.toInt()
    }
}
