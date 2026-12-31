package com.kkabi.seoul2033helper.storage

import android.content.Context

/** 기기 저장소 추상화 — 단위 테스트에서는 InMemoryKeyValueStore 를 쓴다. */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

class InMemoryKeyValueStore : KeyValueStore {
    private val map = mutableMapOf<String, String>()
    override fun getString(key: String): String? = map[key]
    override fun putString(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

class SharedPreferencesStore(
    context: Context,
    name: String = "seoul2033_prefs"
) : KeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String) { prefs.edit().putString(key, value).apply() }
    override fun remove(key: String) { prefs.edit().remove(key).apply() }
}

object AppPrefKeys {
    const val WEIGHTED_K = "weighted_k"
    const val NOTIF_PERMISSION_ASKED = "notif_permission_asked"
}
