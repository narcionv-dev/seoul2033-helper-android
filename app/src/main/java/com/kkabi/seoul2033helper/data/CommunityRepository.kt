package com.kkabi.seoul2033helper.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** `assets/community` 의 통합 공략 JSON을 읽어 [CommunityLoader] 로 적재한다. 로컬 자산만 사용한다. */
class CommunityRepository(private val context: Context) {

    suspend fun loadFromAssets(): CommunityData = withContext(Dispatchers.IO) {
        val names: List<String> = try {
            context.assets.list("community")?.filter { it.endsWith(".json") }?.sorted() ?: emptyList()
        } catch (e: IOException) {
            emptyList()
        }
        val files = names.map { name ->
            val text = try {
                context.assets.open("community/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: IOException) {
                ""
            }
            name to text
        }
        CommunityLoader.load(files)
    }
}
