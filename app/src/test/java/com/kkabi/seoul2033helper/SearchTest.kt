package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.search.FavoriteStore
import com.kkabi.seoul2033helper.search.MatchField
import com.kkabi.seoul2033helper.search.RecentSearchStore
import com.kkabi.seoul2033helper.search.SearchIndex
import com.kkabi.seoul2033helper.search.TextNormalizer
import com.kkabi.seoul2033helper.storage.InMemoryKeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {

    // 검색 단위 테스트는 수치가 고정된 테스트 전용 샘플 3개로 수행한다(실제 자산은 별도 테스트에서 확인).
    private val events = TestData.sampleReport().loaded
    private val index = SearchIndex(events)

    @Test
    fun normalizationKeepsHangulAndStripsPunctuation() {
        assertEquals("병원에 들어간다", TextNormalizer.normalize("  병원에,  들어간다!  "))
        assertEquals("abc def", TextNormalizer.normalize("ABC   def"))
        assertEquals("샘플 데이터", TextNormalizer.normalize("  샘플\t데이터 "))
        assertEquals(listOf("옥상", "문"), TextNormalizer.tokens("옥상, 문!"))
        assertEquals("", TextNormalizer.normalize("   !!!  "))
    }

    @Test
    fun partialMatchOnChoiceLabel() {
        val hits = index.search("병원")
        assertTrue(hits.isNotEmpty())
        val hit = hits.first { it.event.id == "sample_guide_event" }
        assertTrue(MatchField.CHOICE_LABEL in hit.matchedFields)
        assertTrue(hit.matchedLabels.contains("병원에 들어간다"))
        assertFalse(hit.exact)
    }

    @Test
    fun exactMatchOnLabelTitleOrKeyword() {
        val labelExact = index.search("병원에 들어간다").first { it.event.id == "sample_guide_event" }
        assertTrue(labelExact.exact)
        assertTrue(labelExact.matchedLabels.contains("병원에 들어간다"))

        val keywordExact = index.search("미확인 확률").first { it.event.id == "sample_unknown_chance" }
        assertTrue(keywordExact.exact)
        assertTrue(MatchField.KEYWORD in keywordExact.matchedFields)
    }

    @Test
    fun searchesTitleKeywordsAndLabelsWithWhitespaceAndPunctuation() {
        val hits = index.search("  옥상,  문  ")
        assertEquals(1, hits.size)
        assertEquals("sample_displayed_only", hits[0].event.id)
        assertTrue(MatchField.TITLE in hits[0].matchedFields)

        val sampleHits = index.search("샘플")
        assertEquals(3, sampleHits.size)

        val none = index.search("존재하지않는검색어xyz")
        assertTrue(none.isEmpty())
    }

    @Test
    fun emptyQueryListsAllAndFavoriteFilterWorks() {
        val all = index.search("")
        assertEquals(3, all.size)
        assertTrue(all.all { it.matchedFields.isEmpty() && !it.exact })

        val favs = setOf("sample_unknown_chance")
        val onlyFav = index.search("", favoriteIds = favs, favoritesOnly = true)
        assertEquals(1, onlyFav.size)
        assertEquals("sample_unknown_chance", onlyFav[0].event.id)

        val noFavoriteHits = index.search("옥상", favoriteIds = favs, favoritesOnly = true)
        assertTrue(noFavoriteHits.isEmpty())

        val emptyFavFilter = index.search("", favoriteIds = emptySet(), favoritesOnly = true)
        assertTrue(emptyFavFilter.isEmpty())
    }

    @Test
    fun recentSearchesMax10DedupNewestFirstAndPersist() {
        val kv = InMemoryKeyValueStore()
        val store = RecentSearchStore(kv)
        for (i in 1..12) store.add("검색$i")
        val list = store.list()
        assertEquals(10, list.size)
        assertEquals("검색12", list.first())
        assertEquals("검색3", list.last())
        assertFalse(list.contains("검색1"))

        store.add("검색5")
        val moved = store.list()
        assertEquals("검색5", moved.first())
        assertEquals(10, moved.size)
        assertEquals(10, moved.distinct().size)

        store.add("   ")
        assertEquals(moved, store.list())
        store.add("  검색7  ")
        assertEquals("검색7", store.list().first())

        assertEquals(9, store.remove("검색7").size)
        assertTrue(RecentSearchStore(kv).list().none { it == "검색7" }) // 같은 저장소에서 복원

        store.clear()
        assertTrue(store.list().isEmpty())
    }

    @Test
    fun realAssetsAreSearchable() {
        val real = TestData.assetReport().loaded
        assertTrue(real.isNotEmpty())
        val realIndex = SearchIndex(real)
        val hits = realIndex.search("문짝을 뜯어낸다")
        assertTrue(hits.any { it.event.id == "namu_broken_car_mid" })
        assertTrue(hits.first { it.event.id == "namu_broken_car_mid" }.matchedLabels.contains("문짝을 뜯어낸다"))
        assertTrue(realIndex.search("왕씨의 내기").any { it.event.id == "namu_king_wang_bet" })
        assertTrue(real.none { it.event.title.contains("샘플") })
    }

    @Test
    fun favoriteTogglePersists() {
        val kv = InMemoryKeyValueStore()
        val store = FavoriteStore(kv)
        assertTrue(store.ids().isEmpty())
        assertTrue(store.toggle("sample_guide_event"))
        assertTrue(store.isFavorite("sample_guide_event"))
        assertEquals(setOf("sample_guide_event"), FavoriteStore(kv).ids())
        assertFalse(store.toggle("sample_guide_event"))
        assertTrue(store.ids().isEmpty())
    }
}
