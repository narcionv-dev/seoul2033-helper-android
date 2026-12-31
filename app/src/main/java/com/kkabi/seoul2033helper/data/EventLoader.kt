package com.kkabi.seoul2033helper.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** 한 파일의 단독 검증 결과. `loadable = schemaValid && loaderValid` 는 앱 내부에서 파생한다. */
data class ValidationOutcome(
    val fileName: String,
    val schemaValid: Boolean,
    val loaderValid: Boolean,
    val schemaErrors: List<String>,
    val loaderErrors: List<String>
) {
    val loadable: Boolean get() = schemaValid && loaderValid
}

enum class IssueStage { PARSE, SCHEMA, LOADER }

data class LoadIssue(
    val fileName: String,
    val stage: IssueStage,
    val messages: List<String>
)

data class LoadReport(
    val totalJson: Int,
    val loaded: List<EventFile>,
    val loadedFiles: List<String>,
    val issues: List<LoadIssue>,
    val schemaFailed: Int,
    val loaderFailed: Int,
    val parseFailed: Int
) {
    val loadedCount: Int get() = loaded.size
    val excludedCount: Int get() = totalJson - loaded.size

    /** 사용자에게 보여줄 "검증 실패 수" = 스키마 검증 실패 + JSON 파싱 실패. 로더 규칙 위반은 제외 수에 포함된다. */
    val validationFailedCount: Int get() = schemaFailed + parseFailed
    val lastValidationPassed: Boolean get() = issues.isEmpty()

    companion object {
        val EMPTY = LoadReport(
            totalJson = 0,
            loaded = emptyList(),
            loadedFiles = emptyList(),
            issues = emptyList(),
            schemaFailed = 0,
            loaderFailed = 0,
            parseFailed = 0
        )
    }
}

/**
 * `assets/events` 의 JSON 파일 로더.
 *
 * - 파일 하나가 깨져도 앱 전체가 종료되지 않는다: 정상 파일은 로드하고 잘못된 파일은 격리하며
 *   개발자 진단(진단 화면)에 파일명·오류 종류·메시지를 남긴다.
 * - 판정 분리:
 *   - schemaValid: [EventSchemaValidator] (Draft 2020-12 동등 규칙 + 날짜 format)
 *   - loaderValid: schemaValid 이고 스키마 밖 로더 규칙(사건 안 choice label 중복, 전체 사건 id 중복) 통과
 *   - loadable = schemaValid && loaderValid 파생
 */
object EventLoader {

    private val json = Json { isLenient = false }

    /** 파일 1개를 단독으로 검증한다(전역 id 중복은 여러 파일을 함께 볼 때만 판정). */
    fun validateSingle(fileName: String, jsonText: String): ValidationOutcome {
        val root: JsonElement = try {
            json.parseToJsonElement(jsonText)
        } catch (e: Exception) {
            return ValidationOutcome(
                fileName = fileName,
                schemaValid = false,
                loaderValid = false,
                schemaErrors = listOf("JSON 파싱 실패: ${e.message ?: e.javaClass.simpleName}"),
                loaderErrors = emptyList()
            )
        }
        val schemaErrors = EventSchemaValidator.schemaErrors(root)
        if (schemaErrors.isNotEmpty()) {
            return ValidationOutcome(
                fileName = fileName,
                schemaValid = false,
                loaderValid = false,
                schemaErrors = schemaErrors,
                loaderErrors = listOf("schemaValid=false 이므로 로더 규칙도 통과하지 못합니다")
            )
        }
        val rootObj = root as JsonObject
        val loaderErrors = localLoaderErrors(rootObj)
        return ValidationOutcome(
            fileName = fileName,
            schemaValid = true,
            loaderValid = loaderErrors.isEmpty(),
            schemaErrors = emptyList(),
            loaderErrors = loaderErrors
        )
    }

    /** 여러 파일을 한꺼번에 로드한다(전역 id 중복 검사 포함). */
    fun load(files: List<Pair<String, String>>): LoadReport {
        val loaded = mutableListOf<EventFile>()
        val loadedFiles = mutableListOf<String>()
        val issues = mutableListOf<LoadIssue>()
        val seenIds = mutableMapOf<String, String>()
        var schemaFailed = 0
        var parseFailed = 0
        var loaderFailed = 0

        for ((fileName, text) in files) {
            val root: JsonElement = try {
                json.parseToJsonElement(text)
            } catch (e: Exception) {
                parseFailed++
                issues.add(LoadIssue(fileName, IssueStage.PARSE, listOf("JSON 파싱 실패: ${e.message ?: e.javaClass.simpleName}")))
                continue
            }
            val schemaErrors = EventSchemaValidator.schemaErrors(root)
            if (schemaErrors.isNotEmpty()) {
                schemaFailed++
                issues.add(LoadIssue(fileName, IssueStage.SCHEMA, schemaErrors))
                continue
            }
            val rootObj = root as JsonObject
            val loaderErrors = localLoaderErrors(rootObj).toMutableList()
            val eventFile = try {
                EventParser.parse(rootObj)
            } catch (e: Exception) {
                schemaFailed++
                issues.add(LoadIssue(fileName, IssueStage.SCHEMA, listOf("모델 변환 실패: ${e.message ?: e.javaClass.simpleName}")))
                continue
            }
            val previous = seenIds[eventFile.id]
            if (previous != null) {
                loaderErrors.add("전체 사건에서 id 중복: '${eventFile.id}' (이미 $previous 에서 사용)")
            }
            if (loaderErrors.isNotEmpty()) {
                loaderFailed++
                issues.add(LoadIssue(fileName, IssueStage.LOADER, loaderErrors))
                continue
            }
            seenIds[eventFile.id] = fileName
            loaded.add(eventFile)
            loadedFiles.add(fileName)
        }

        return LoadReport(
            totalJson = files.size,
            loaded = loaded,
            loadedFiles = loadedFiles,
            issues = issues,
            schemaFailed = schemaFailed,
            loaderFailed = loaderFailed,
            parseFailed = parseFailed
        )
    }

    /** 스키마로 표현할 수 없는 로더 규칙: 같은 사건 안에서 choices[].label 중복 금지. */
    fun localLoaderErrors(root: JsonObject): List<String> {
        val errors = mutableListOf<String>()
        val choices = root["choices"] as? JsonArray ?: return errors
        val seen = mutableSetOf<String>()
        val duplicates = linkedSetOf<String>()
        for (choice in choices) {
            val label = ((choice as? JsonObject)?.get("label") as? JsonPrimitive)?.content ?: continue
            if (!seen.add(label)) duplicates.add(label)
        }
        if (duplicates.isNotEmpty()) {
            errors.add("사건 안에서 choices[].label 중복: ${duplicates.sorted().joinToString(", ") { "'$it'" }}")
        }
        return errors
    }
}
