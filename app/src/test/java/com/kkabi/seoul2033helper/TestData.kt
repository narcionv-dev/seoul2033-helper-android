package com.kkabi.seoul2033helper

import com.kkabi.seoul2033helper.data.CommunityData
import com.kkabi.seoul2033helper.data.CommunityLoader
import com.kkabi.seoul2033helper.data.EventFile
import com.kkabi.seoul2033helper.data.EventLoader
import com.kkabi.seoul2033helper.data.LoadReport
import java.io.File

object TestData {
    val root: File by lazy {
        File(System.getProperty("seoul2033.root") ?: ".").absoluteFile
    }

    val fixturesDir: File get() = File(root, "schema/fixtures")
    val schemaFile: File get() = File(root, "schema/event.schema.json")
    val assetsEventsDir: File get() = File(root, "app/src/main/assets/events")
    val assetsCommunityDir: File get() = File(root, "app/src/main/assets/community")
    // 실제 공략 자산과 분리된 테스트 전용 샘플 이벤트(가짜 수치). 가중 추정·검색 단위 테스트가 사용한다.
    val sampleEventsDir: File get() = File(root, "app/src/test/resources/sample-events")
    val manifestFile: File get() = File(root, "app/src/main/AndroidManifest.xml")

    fun fixtureNames(): List<String> =
        fixturesDir.listFiles { f -> f.isFile && f.extension == "json" && f.name != "expected.json" }
            ?.map { it.name }?.sorted() ?: emptyList()

    fun fixtureText(name: String): String = File(fixturesDir, name).readText(Charsets.UTF_8)

    fun assetFiles(): List<Pair<String, String>> {
        val files = assetsEventsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.sortedBy { it.name }.map { it.name to it.readText(Charsets.UTF_8) }
    }

    fun assetReport(): LoadReport = EventLoader.load(assetFiles())

    fun assetEvent(id: String): EventFile =
        assetReport().loaded.firstOrNull { it.id == id }
            ?: error("테스트 자산 이벤트를 찾지 못했습니다: $id")

    fun sampleFiles(): List<Pair<String, String>> {
        val files = sampleEventsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.sortedBy { it.name }.map { it.name to it.readText(Charsets.UTF_8) }
    }

    fun sampleReport(): LoadReport = EventLoader.load(sampleFiles())

    fun sampleEvent(id: String): EventFile =
        sampleReport().loaded.firstOrNull { it.id == id }
            ?: error("테스트 샘플 이벤트를 찾지 못했습니다: $id")

    fun communityFiles(): List<Pair<String, String>> {
        val files = assetsCommunityDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.sortedBy { it.name }.map { it.name to it.readText(Charsets.UTF_8) }
    }

    fun communityData(): CommunityData = CommunityLoader.load(communityFiles())
}
