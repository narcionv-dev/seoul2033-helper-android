package com.kkabi.seoul2033helper.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kkabi.seoul2033helper.data.Choice
import com.kkabi.seoul2033helper.data.CommunityData
import com.kkabi.seoul2033helper.data.CommunityRepository
import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.data.EventRepository
import com.kkabi.seoul2033helper.data.LoadReport
import com.kkabi.seoul2033helper.records.AttemptRecord
import com.kkabi.seoul2033helper.records.EstimateCalculator
import com.kkabi.seoul2033helper.records.RecordStore
import com.kkabi.seoul2033helper.search.CommunityIndex
import com.kkabi.seoul2033helper.search.FavoriteStore
import com.kkabi.seoul2033helper.search.RecentSearchStore
import com.kkabi.seoul2033helper.search.SearchIndex
import com.kkabi.seoul2033helper.storage.AppPrefKeys
import com.kkabi.seoul2033helper.storage.SharedPreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 앱 화면 상태 보관소 — 기기 저장소(SharedPreferences)에만 쓰고 네트워크는 쓰지 않는다. */
class HelperState(private val appContext: Context) {
    private val prefs = SharedPreferencesStore(appContext)
    private val favoriteStore = FavoriteStore(prefs)
    private val recentStore = RecentSearchStore(prefs)
    private val recordStore = RecordStore(prefs)

    var loadReport by mutableStateOf(LoadReport.EMPTY)
        private set
    var searchIndex by mutableStateOf(SearchIndex(emptyList()))
        private set
    var community by mutableStateOf(CommunityData.EMPTY)
        private set
    var communityIndex by mutableStateOf(CommunityIndex(CommunityData.EMPTY))
        private set
    var loaded by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set

    var query by mutableStateOf("")
    var favoritesOnly by mutableStateOf(false)
    var recentSearches by mutableStateOf(recentStore.list())
        private set
    var favoriteIds by mutableStateOf(favoriteStore.ids())
        private set
    var records by mutableStateOf(recordStore.list())
        private set
    var k by mutableStateOf(
        EstimateCalculator.sanitizeK(
            prefs.getString(AppPrefKeys.WEIGHTED_K)?.toIntOrNull() ?: EstimateCalculator.DEFAULT_K
        )
    )
        private set

    suspend fun load() {
        if (loading) return
        loading = true
        try {
            val report = withContext(Dispatchers.IO) { EventRepository(appContext).loadFromAssets() }
            loadReport = report
            searchIndex = SearchIndex(report.loaded)
            // 통합 공략(부록 A/B/C·충돌 기록)은 사건 스키마와 분리된 자산에서 읽는다.
            val communityData = withContext(Dispatchers.IO) { CommunityRepository(appContext).loadFromAssets() }
            community = communityData
            communityIndex = CommunityIndex(communityData)
            loaded = true
        } finally {
            loading = false
        }
    }

    fun submitSearch(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isNotEmpty()) {
            recentSearches = recentStore.add(trimmed)
        }
    }

    fun removeRecent(item: String) {
        recentSearches = recentStore.remove(item)
    }

    fun clearRecent() {
        recentSearches = recentStore.clear()
    }

    fun toggleFavorite(eventId: String) {
        favoriteStore.toggle(eventId)
        favoriteIds = favoriteStore.ids()
    }

    fun updateK(value: Int) {
        val safe = EstimateCalculator.sanitizeK(value)
        k = safe
        prefs.putString(AppPrefKeys.WEIGHTED_K, safe.toString())
    }

    fun addAttempt(event: EventFile, choice: Choice, success: Boolean) {
        recordStore.add(
            eventId = event.id,
            choiceLabel = choice.label,
            gameVersion = event.event.version,
            requires = EstimateCalculator.snapshotOf(choice),
            success = success
        )
        records = recordStore.list()
    }

    fun toggleAttemptResult(record: AttemptRecord) {
        val updated = record.copy(
            result = if (record.result == AttemptRecord.RESULT_SUCCESS) {
                AttemptRecord.RESULT_FAILURE
            } else {
                AttemptRecord.RESULT_SUCCESS
            }
        )
        recordStore.update(updated)
        records = recordStore.list()
    }

    fun deleteAttempt(recordId: String) {
        recordStore.delete(recordId)
        records = recordStore.list()
    }
}
