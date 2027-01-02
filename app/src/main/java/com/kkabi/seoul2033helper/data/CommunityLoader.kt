package com.kkabi.seoul2033helper.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * `assets/community` 폴더의 JSON 로더 — 통합 공략(부록 A/B/C·충돌 기록) 오프라인 자산.
 *
 * 기존 `EventLoader`(assets/events, 사건 스키마 v2)와 완전히 분리되어 있다.
 * 파일 하나가 깨져도 나머지는 로드하고, 문제는 [CommunityData.issues] 에 남긴다.
 * 네트워크·외부 API를 쓰지 않는다.
 */
object CommunityLoader {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun load(files: List<Pair<String, String>>): CommunityData {
        var seore: SeoreFile? = null
        var guidesB: GuideBFile? = null
        var guidesC: GuideCFile? = null
        var conflicts: ConflictFile? = null
        var namuExt: NamuExtFile? = null
        val issues = mutableListOf<String>()

        for ((name, text) in files) {
            val dataset = try {
                val root = json.parseToJsonElement(text).jsonObject
                (root["dataset"] as? JsonPrimitive)?.contentOrNull
            } catch (e: Exception) {
                issues.add("$name: JSON 파싱 실패 (${e.message ?: e.javaClass.simpleName})")
                continue
            }
            try {
                when (dataset) {
                    "seore_encounters" -> {
                        val parsed = json.decodeFromString(SeoreFile.serializer(), text)
                        val dupIds = parsed.encounters.groupBy { it.id }.filter { it.value.size > 1 }.keys
                        if (dupIds.isNotEmpty()) {
                            issues.add("$name: 중복 id ${dupIds.joinToString(", ")}")
                        }
                        val unique = parsed.encounters.distinctBy { it.id }
                        seore = parsed.copy(encounters = unique)
                    }
                    "guides_appendix_b" -> guidesB = json.decodeFromString(GuideBFile.serializer(), text)
                    "guides_appendix_c" -> guidesC = json.decodeFromString(GuideCFile.serializer(), text)
                    "integrated_conflicts" -> conflicts = json.decodeFromString(ConflictFile.serializer(), text)
                    "namu_encounters_ext" -> {
                        val parsed = json.decodeFromString(NamuExtFile.serializer(), text)
                        val dupIds = parsed.encounters.groupBy { it.id }.filter { it.value.size > 1 }.keys
                        if (dupIds.isNotEmpty()) {
                            issues.add("$name: 중복 id ${dupIds.joinToString(", ")}")
                        }
                        val unique = parsed.encounters.distinctBy { it.id }
                        namuExt = parsed.copy(encounters = unique)
                    }
                    else -> issues.add("$name: 알 수 없는 dataset '$dataset'")
                }
            } catch (e: Exception) {
                issues.add("$name: 모델 변환 실패 (${e.message ?: e.javaClass.simpleName})")
            }
        }
        return CommunityData(seore = seore, guidesB = guidesB, guidesC = guidesC, conflicts = conflicts, namuExt = namuExt, issues = issues)
    }
}
