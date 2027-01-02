package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.data.CommunityLoader
import com.kkabi.seoul2033helper.search.CommunityIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 통합 공략(2027-01-02) 오프라인 자산 검증 — 부록 A/B/C·충돌 기록.
 * 기존 나무위키 46건(assets/events)은 별도로 그대로 유지되는지도 함께 확인한다.
 */
class CommunityDataTest {

    private val data = TestData.communityData()
    private val index = CommunityIndex(data)

    @Test
    fun communityFilesLoadCleanlyWithoutIssues() {
        val files = TestData.communityFiles()
        assertEquals(4, files.size)
        assertTrue("로더 문제가 없어야 합니다: ${data.issues}", data.issues.isEmpty())
        assertTrue(data.loaded)
        assertNotNull(data.seore)
        assertNotNull(data.guidesB)
        assertNotNull(data.guidesC)
        assertNotNull(data.conflicts)
    }

    @Test
    fun appendixAHas336EncountersWithDocumentCounts() {
        val encounters = data.encounters
        assertEquals(336, encounters.size)
        assertEquals(336, encounters.map { it.id }.toSet().size)
        val counts = encounters.groupingBy { it.doc }.eachCount()
        assertEquals(mapOf("basic" to 114, "special" to 51, "conditional" to 50, "expansion" to 116, "jamsil" to 5), counts)
        assertEquals(114, data.seore!!.documents.first { it.key == "basic" }.count)
        assertEquals(5, data.seore!!.documents.first { it.key == "jamsil" }.count)
        val idRegex = Regex("^[a-z0-9][a-z0-9_-]{1,63}$")
        for (e in encounters) {
            assertTrue("id 형식: ${e.id}", idRegex.matches(e.id))
            assertTrue("제목 없음: ${e.id}", e.title.isNotBlank())
            assertTrue("원문 본문 없음: ${e.id}", e.rawBody.isNotBlank())
            assertTrue("요약 없음: ${e.id}", e.summary.isNotBlank())
            assertTrue("키워드 없음: ${e.id}", e.keywords.isNotEmpty())
            assertTrue("출처 호스트가 seore.org 가 아님: ${e.source.url}", e.source.url.contains("seore.org"))
            assertEquals("2027-01-02", e.source.checkedAt)
            assertTrue("원문 줄 raw 가 rawBody 에 없음: ${e.id}", e.choices.all { e.rawBody.contains(it.raw) })
            // 위키 항목 제목(anchor 표기 제외)은 336건 안에 중복이 있어도 id·문서 구분으로 구분된다.
            assertTrue(e.doc in setOf("basic", "special", "conditional", "expansion", "jamsil"))
        }
        // 같은 제목 '배달' 2건은 서로 다른 id·문서로 병렬 보존된다.
        val deliveries = encounters.filter { it.title == "배달" }
        assertEquals(2, deliveries.size)
        assertEquals(2, deliveries.map { it.id }.toSet().size)
        assertTrue(deliveries.map { it.doc }.toSet().size == 2)
    }

    @Test
    fun appendixAChanceIsUnconfirmedAndNumericMentionsAreSeparated() {
        var numericCount = 0
        for (e in data.encounters) {
            val ch = e.chance
            assertNull("displayed 는 null 이어야 함: ${e.id}", ch.displayed)
            assertNull("guide 는 null 이어야 함: ${e.id}", ch.guide)
            assertNull("measured 는 null 이어야 함: ${e.id}", ch.measured)
            assertEquals("미확인", ch.status)
            if (ch.numericMentions.isNotEmpty()) {
                numericCount++
                assertNotNull("숫자 언급이 있으면 guideNote 가 있어야 함: ${e.id}", ch.guideNote)
                val displayLines = e.rawBody.lines().map { line ->
                    line.replace("**", "").replace("~~", "").replace("`", "").replace(Regex("\\s+"), " ").trim()
                }.toSet()
                for (mention in ch.numericMentions) {
                    assertTrue("숫자 문장에 % 없음: ${e.id}", Regex("\\d+(?:\\.\\d+)?\\s*%").containsMatchIn(mention))
                    assertTrue("숫자 문장이 원문 줄에 없음: ${e.id} -> $mention", mention in displayLines)
                }
            } else {
                assertNull(ch.guideNote)
            }
        }
        assertEquals("원문에 숫자 확률이 적힌 항목 수", 42, numericCount)
    }

    @Test
    fun appendixAChoicesKeepRawBullets() {
        val totalChoices = data.encounters.sumOf { it.choices.size }
        assertEquals(1543, totalChoices)
        val sample = data.encounters.first { it.title == "자물쇠로 잠긴 사물함" }
        val labels = sample.choices.map { it.label }
        assertTrue(labels.contains("해제한다"))
        assertTrue(labels.contains("총으로 쏴서 연다"))
        val unlock = sample.choices.first { it.label == "해제한다" }
        assertEquals(listOf("자물쇠 따기"), unlock.requirements)
        val emptySourceEntries = data.encounters.count { it.bodyStatus == "empty_in_source" }
        assertEquals(28, emptySourceEntries)
        assertTrue(data.encounters.filter { it.bodyStatus == "empty_in_source" }.all { it.summary == "(위키에 내용 없음)" })
    }

    @Test
    fun appendixBHasSixDocsWithSourcesAndUncertainty() {
        val docs = data.encountersB
        assertEquals(6, docs.size)
        assertEquals(6, docs.map { it.id }.toSet().size)
        assertTrue(docs.all { it.appendix == "B" })
        assertTrue(docs.all { it.rawMarkdown.isNotBlank() })
        assertTrue(docs.all { !it.uncertainty.isNullOrBlank() })
        val topicDocs = docs.filter { it.id != "guide_b_1" }
        assertEquals(5, topicDocs.size)
        for (d in topicDocs) {
            assertTrue("출처 URL 없음: ${d.id}", d.sources.isNotEmpty())
            val urlsInRaw = Regex("\\[출처:\\s*(https?://[^\\]]+)\\]").findAll(d.rawMarkdown).map { it.groupValues[1] }.toSet()
            assertTrue("추출한 출처가 모두 sources 에 포함돼야 함: ${d.id}", d.sources.toSet().containsAll(urlsInRaw))
        }
        val bounty = docs.first { it.title.contains("프린세슘") }
        val compact = bounty.rawMarkdown.replace(" ", "")
        assertTrue("무술 63 보존", compact.contains("무술63"))
        assertTrue("무술 65 보존", compact.contains("무술65"))
        assertTrue(docs.any { it.title.startsWith("확률·조건부") && it.rawMarkdown.contains("수유동 탐사") })
    }

    @Test
    fun appendixCHasThirteenPostsWithUnconfirmedImagePostsAndExcludedPost() {
        val posts = data.postsC
        assertEquals(13, posts.size)
        assertEquals(13, posts.map { it.id }.toSet().size)
        val unconfirmed = posts.filter { it.status == "미확인" }
        assertEquals(setOf("88815", "88203"), unconfirmed.map { it.postNo }.toSet())
        for (p in unconfirmed) {
            assertTrue("미확인 글은 본문 섹션이 비어 있어야 함", p.sections.isEmpty())
            assertTrue("미확인 글은 상태 메모가 있어야 함", !p.statusNote.isNullOrBlank())
            assertTrue(p.url!!.startsWith("https://gall.dcinside.com/"))
        }
        val okPosts = posts.filter { it.status == "ok" }
        assertEquals(11, okPosts.size)
        assertTrue(okPosts.all { it.rawMarkdown.isNotBlank() && it.sources.isNotEmpty() && it.url!!.startsWith("https://gall.dcinside.com/") })
        assertTrue(data.guidesC!!.excluded.any { it.postNo == "69918" })
        assertTrue(data.guidesC!!.uncertainty.isNotEmpty())
        val suyu = posts.first { it.postNo == "73405" }
        assertTrue(suyu.rawMarkdown.contains("수유동 탐사"))
        assertTrue(suyu.rawMarkdown.contains("어느 쪽이 최신인지는 미확인"))
        val casino = posts.first { it.postNo == "84004" }
        assertTrue(casino.rawMarkdown.contains("RTP"))
    }

    @Test
    fun conflictsKeepBothSidesWithExistingRefs() {
        val conflicts = data.conflictEntries
        assertEquals(3, conflicts.size)
        val allIds = data.guideDocs.map { it.id }.toSet()
        for (c in conflicts) {
            assertTrue("양쪽 값 2개 이상: ${c.id}", c.values.size >= 2)
            assertTrue(c.values.all { it.ref in allIds })
            assertTrue(c.values.all { it.value.isNotBlank() && it.quote.isNotBlank() })
        }
        val bounty = conflicts.first { it.id == "conflict_princesseum_bounty_hunter_martial" }
        val bountyValues = bounty.values.joinToString(" ") { it.value }
        assertTrue(bountyValues.contains("63"))
        assertTrue(bountyValues.contains("65"))
        assertTrue(bounty.note.contains("양쪽"))
        val suyu = conflicts.first { it.id == "conflict_suyudong_exploration_acquisition" }
        assertEquals(setOf("guide_b_6", "guide_c_73405"), suyu.values.map { it.ref }.toSet())
        assertTrue(suyu.values.any { it.value.contains("1%") })
        assertTrue(suyu.values.any { it.value.contains("자물쇠따기") })
        // 충돌 참조 문서 찾기
        assertEquals(1, index.conflictsForGuide("guide_c_73405").size)
    }

    @Test
    fun existingNamu46EventsArePreservedAndParallelSourcesTagged() {
        val report = TestData.assetReport()
        assertEquals(46, report.loadedCount)
        assertTrue(report.issues.isEmpty())
        val namuTitles = report.loaded.associate { it.id to it.event.title }
        assertEquals("약사", namuTitles["namu_pharmacist"])
        assertEquals(46, report.loaded.map { it.id }.toSet().size)
        // 기존 46건은 그대로 assets/events 에 남아 있고, 부록 A 항목에 병렬 출처 id 가 붙는다.
        val pharmacy = data.encounters.first { it.title == "약사" }
        assertTrue(pharmacy.relatedNamuIds.contains("namu_pharmacist"))
        assertTrue(!pharmacy.crossSourceNote.isNullOrBlank())
        val brokenCar = data.encounters.first { it.title == "부서진 차량" }
        assertEquals(setOf("namu_broken_car_early", "namu_broken_car_mid", "namu_broken_car_late"), brokenCar.relatedNamuIds.toSet())
        val allRelated = data.encounters.flatMap { it.relatedNamuIds }
        assertTrue(allRelated.all { it in namuTitles.keys })
        assertEquals(9, data.encounters.count { it.relatedNamuIds.isNotEmpty() })
        assertTrue(data.encounters.all { it.id !in namuTitles.keys })
    }

    @Test
    fun communitySearchFindsAppendixAEncountersGuidesAndConflicts() {
        val encounterHit = index.search("파란 용달 트럭 상인")
        assertTrue(encounterHit.any { it.encounter?.title == "파란 용달 트럭 상인" })
        val chungmu = index.search("충무공의 검")
        assertTrue(chungmu.any { it.encounter?.title?.contains("충무공의 검") == true })
        val guideB = index.search("현상금 사냥꾼")
        assertTrue(guideB.any { it.guide?.id == "guide_b_4" })
        assertTrue(guideB.any { it.conflict?.id == "conflict_princesseum_bounty_hunter_martial" })
        val suyu = index.search("수유동 탐사")
        assertTrue(suyu.any { it.conflict?.id == "conflict_suyudong_exploration_acquisition" })
        assertTrue(suyu.any { it.guide?.id == "guide_c_73405" })
        assertTrue(suyu.any { it.guide?.id == "guide_b_6" })
        val casino = index.search("카지노 로얄")
        assertTrue(casino.any { it.guide?.id == "guide_c_84004" })
        val drop = index.search("드랍이야기")
        assertTrue(drop.any { it.guide?.id == "guide_c_73405" })
        val image = index.search("존재하지 않는 곳")
        assertTrue(image.any { it.guide?.id == "guide_c_88815" && it.guide?.status == "미확인" })
        assertTrue(index.search("존재하지않는검색어xyz").isEmpty())
        assertTrue(index.search("").isEmpty())
    }

    @Test
    fun communityIndexListsByDocumentAndAppendix() {
        assertEquals(114, index.encountersForDoc("basic").size)
        assertEquals(50, index.encountersForDoc("conditional").size)
        assertEquals(116, index.encountersForDoc("expansion").size)
        assertEquals(51, index.encountersForDoc("special").size)
        assertEquals(5, index.encountersForDoc("jamsil").size)
        assertEquals(336, index.encounterCount)
        assertEquals(6, index.guidesForAppendix("B").size)
        assertEquals(13, index.guidesForAppendix("C").size)
        assertEquals(6, index.guideCount - 13)
        assertEquals(3, index.conflictCount)
        assertEquals(336, index.encountersForDoc(null).size)
        assertNotNull(index.encounter("seore_basic_001"))
        assertNotNull(index.guide("guide_c_84004"))
        assertNull(index.guide("no_such_guide"))
    }

    @Test
    fun loaderIsolatesBrokenCommunityFile() {
        val good = TestData.communityFiles().first { it.first == "seore_encounters.json" }
        val data = CommunityLoader.load(
            listOf(
                good,
                "broken.json" to "{ not valid json",
                "unknown.json" to "{\"dataset\":\"something_else\"}"
            )
        )
        assertEquals(2, data.issues.size)
        assertNotNull(data.seore)
        assertEquals(336, data.seore!!.encounters.size)
        assertFalse(data.loaded)
        assertNull(data.guidesB)
    }
}
