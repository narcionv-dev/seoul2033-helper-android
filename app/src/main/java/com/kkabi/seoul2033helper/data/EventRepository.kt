package com.kkabi.seoul2033helper.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** `assets/events` 의 JSON 파일을 읽어 [EventLoader] 로 검증·적재한다. 로컬 자산만 사용하며 네트워크를 쓰지 않는다. */
class EventRepository(private val context: Context) {

    suspend fun loadFromAssets(): LoadReport = withContext(Dispatchers.IO) {
        val names: List<String> = try {
            context.assets.list("events")?.filter { it.endsWith(".json") }?.sorted() ?: emptyList()
        } catch (e: IOException) {
            emptyList()
        }
        val files = names.map { name ->
            val text = try {
                context.assets.open("events/$name").bufferedReader(Charsets.UTF_8).use { it.readText() }
            } catch (e: IOException) {
                // 읽지 못한 파일은 빈 문자열(파싱 실패)로 두어 격리하고 진단에 남긴다.
                ""
            }
            name to text
        }
        EventLoader.load(files)
    }
}
