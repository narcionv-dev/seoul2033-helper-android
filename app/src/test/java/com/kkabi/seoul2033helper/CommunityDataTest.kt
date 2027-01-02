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
        assertEquals(5, files.size)
        assertTrue("로더 문제가 없어야 합니다: ${data.issues}", data.issues.isEmpty())
        assertTrue(data.loaded)
        assertNotNull(data.seore)
        assertNotNull(data.guidesB)
        assertNotNull(data.guidesC)
        assertNotNull(data.conflicts)
        assertNotNull(data.namuExt)
    }

    @Test
    fun namuExtHasNewUniqueEncountersWithFactsPreserved() {
        val ext = data.namuExt!!
        assertEquals("namu_encounters_ext", ext.dataset)
        assertEquals("namu_wiki_summary", ext.sourceType)
        assertTrue(ext.sourceTypeNote.contains("인게임 화면 대조 미실시"))
        assertEquals(1430, ext.encounters.size)
        assertEquals(1430, ext.encounters.map { it.id }.toSet().size)
        assertEquals(51, ext.packs.size)
        assertEquals(50, ext.packs.count { it.document == "expansion" })
        assertEquals(1, ext.packs.count { it.document == "basic" })
        assertEquals(1430, ext.packs.sumOf { it.encounterCount })
        assertEquals(1423, ext.encounters.count { it.sourceDocument == "expansion" })
        assertEquals(7, ext.encounters.count { it.pack == "basic" })

        val stats = ext.dedupe!!
        assertEquals(1599, stats.totalParsed)
        assertEquals(1592, stats.expansionParsed)
        assertEquals(7, stats.basicParsed)
        assertEquals(92, stats.withinFileDuplicatesRemoved)
        assertEquals(77, stats.existingOverlapRemoved)
        assertEquals(5, stats.existingOverlapNamu)
        assertEquals(72, stats.existingOverlapSeore)
        assertEquals(1507, stats.uniqueAfterWithinFileDedupe)
        assertEquals(1430, stats.includedNewUnique)
        assertEquals(100, stats.numericChanceIncluded)
        assertEquals(1330, stats.unconfirmedChanceIncluded)

        val idRegex = Regex("^[a-z0-9][a-z0-9_-]{1,63}$")
        val packKeys = ext.packs.map { it.key }.toSet()
        val modifiedRegex = Regex("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")
        for (e in ext.encounters) {
            assertTrue("id 형식: ${e.id}", idRegex.matches(e.id))
            assertTrue("pack 키: ${e.id} -> ${e.pack}", e.pack in packKeys)
            assertTrue("소제목 단계: ${e.id}", e.headingLevel in 4..6)
            assertTrue("제목 없음: ${e.id}", e.title.isNotBlank() && e.titleRaw.isNotBlank())
            assertTrue("요약 없음: ${e.id}", e.summary.isNotBlank())
            assertTrue("원문 블록 없음: ${e.id}", e.rawBody.isNotBlank())
            assertTrue("원문 블록과 요약 불일치: ${e.id}", e.rawBody.contains("- 내용: ${e.summary}"))
            assertTrue("원문 블록과 확률 불일치: ${e.id}", e.rawBody.contains("- 확률: ${e.chance.raw}"))
            assertTrue("키워드 없음: ${e.id}", e.keywords.isNotEmpty())
            assertTrue("출처 호스트: ${e.id} -> ${e.source.url}", e.source.url.startsWith("https://namu.wiki/w/"))
            assertEquals("2027-01-02", e.source.checkedAt)
            assertTrue("문서 최근 수정일: ${e.id}", modifiedRegex.matches(e.source.docLastModified))
            assertEquals("namu_wiki_summary", e.source.sourceType)
            assertTrue("인게임 미대조 표기: ${e.id}", e.source.nature.contains("대조 미실시"))
            assertNull("displayed: ${e.id}", e.chance.displayed)
            assertNull("guide: ${e.id}", e.chance.guide)
            assertNull("measured: ${e.id}", e.chance.measured)
            if (e.chance.status == "원문표기") {
                assertTrue("확률 숫자 없음: ${e.id}", e.chance.percents.isNotEmpty())
                assertTrue("확률 % 없음: ${e.id}", e.chance.raw.contains("%"))
            } else {
                assertEquals("미확인", e.chance.status)
                assertEquals("미확인", e.chance.raw)
                assertTrue(e.chance.percents.isEmpty())
            }
        }
        // 대표 표본 — 번호·확장팩명·문서 수정일·확률 원문
        val first = ext.encounters.first { it.id == "namu_ext_exp_0001" }
        assertEquals("내 고양이와 놀아주기", first.title)
        assertEquals("2.1. 내 고양이와 놀아주기", first.titleRaw)
        assertEquals("고양이를 부탁해", first.packLabel)
        assertEquals("2026-12-20 17:50:22", first.source.docLastModified)
        assertEquals("미확인", first.chance.raw)
        val gym = ext.encounters.first { it.id == "namu_ext_exp_0091" }
        assertEquals("체육관", gym.title)
        assertEquals("100%, 50%", gym.chance.raw)
        assertEquals(listOf(100.0, 50.0), gym.chance.percents)
        // 기본 인카운터 「7. 쥐 떼」 최근 추가 절 7건
        val basic = ext.encounters.filter { it.pack == "basic" }
        assertEquals(
            listOf("식량을 갉아먹은 쥐", "쥐 무리", "청소부", "쥐덫 설치", "피리 부는 사나이", "쥐 유인", "번식을 억제할 방법"),
            basic.map { it.title }
        )
        assertEquals("2027-01-01 12:51:38", basic.first().source.docLastModified)
        assertTrue(basic.all { it.source.url.contains("%EA%B8%B0%EB%B3%B8") })
        // 제목만 있는 목록(제외)의 항목은 들어오지 않았다.
        assertTrue(ext.encounters.none { it.title == "고통스러운 신음소리" })
        // 기존 자료(seore 336건·namu 46건)와 제목 정규화 겹침이 없다 — id 집합도 서로 다름
        assertEquals(1430, ext.encounters.count { e -> data.encounters.none { it.id == e.id } })
    }

    @Test
    fun namuExtIsSearchableAndBrowsableByPack() {
        assertEquals(1430, index.namuEncounterCount)
        assertEquals(1430, index.namuEncountersForPack(null).size)
        assertEquals(24, index.namuEncountersForPack("exp_01").size)
        assertEquals(7, index.namuEncountersForPack("basic").size)
        assertNotNull(index.namuEncounter("namu_ext_exp_0001"))
        assertNull(index.namuEncounter("no_such_namu"))

        val titleHit = index.search("내 고양이와 놀아주기")
        assertTrue(titleHit.any { it.namu?.id == "namu_ext_exp_0001" })
        assertTrue(titleHit.first { it.namu?.id == "namu_ext_exp_0001" }.exact)
        assertTrue(titleHit.first { it.namu?.id == "namu_ext_exp_0001" }.badge.contains("나무위키 확장팩"))

        val bodyHit = index.search("황홀한 표정")
        assertTrue(bodyHit.any { it.namu?.id == "namu_ext_basic_005" })
        assertTrue(bodyHit.first { it.namu?.id == "namu_ext_basic_005" }.badge.contains("기본 인카운터"))

        val packHit = index.search("구로혈액공단 체육관")
        assertTrue(packHit.any { it.namu?.title == "체육관" })
        assertTrue(index.search("나무위키신규없는검색어zzz").isEmpty())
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
        // 기존 나무위키 46건은 그대로 남고, 그 외 seore.org 원문 이식분이 더해진다(batch 1 = 50건).
        val namuEvents = report.loaded.filter { it.id.startsWith("namu_") }
        assertEquals(46, namuEvents.size)
        assertTrue(report.loadedCount >= 46)
        assertTrue(report.issues.isEmpty())
        val namuTitles = namuEvents.associate { it.id to it.event.title }
        assertEquals("약사", namuTitles["namu_pharmacist"])
        val eventIds = report.loaded.map { it.id }.toSet()
        assertEquals(report.loadedCount, eventIds.size)
        // 기존 46건은 그대로 assets/events 에 남아 있고, 부록 A 항목에 병렬 출처 id 가 붙는다.
        val pharmacy = data.encounters.first { it.title == "약사" }
        assertTrue(pharmacy.relatedNamuIds.contains("namu_pharmacist"))
        assertTrue(!pharmacy.crossSourceNote.isNullOrBlank())
        val brokenCar = data.encounters.first { it.title == "부서진 차량" }
        assertEquals(setOf("namu_broken_car_early", "namu_broken_car_mid", "namu_broken_car_late"), brokenCar.relatedNamuIds.toSet())
        val allRelated = data.encounters.flatMap { it.relatedNamuIds }
        assertTrue(allRelated.all { it in namuTitles.keys })
        assertEquals(9, data.encounters.count { it.relatedNamuIds.isNotEmpty() })
        assertTrue(data.encounters.all { it.id !in eventIds })
    }

    @Test
    fun seoreImportedEventsKeepUnknownChanceAndSeoreSource() {
        val report = TestData.assetReport()
        val imported = report.loaded.filter { it.id.startsWith("seore_ev_") }
        // 부록 A(seore.org) 원문 이식분 — batch 1 은 50건(이후 배치에서 늘어난다). 원문에 숫자 확률이 있어도 확률 값은 미확인으로 둔다.
        assertTrue("seore 이식분이 50건 이상이어야 합니다: ${imported.size}", imported.size >= 50)
        assertTrue(imported.all { it.event.source.startsWith("https://seore.org/") })
        assertTrue(imported.all { e -> e.choices.all { it.chance.status == "미확인" && it.chance.displayed == null && it.chance.guide == null } })
        assertTrue(imported.all { e -> e.choices.all { it.selectable == "unknown" } })
        assertTrue(imported.all { e -> e.choices.all { it.sources.isNotEmpty() } })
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
