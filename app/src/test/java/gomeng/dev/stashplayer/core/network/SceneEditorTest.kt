package gomeng.dev.stashplayer.core.network

import gomeng.dev.stashplayer.feature.management.canSaveEditor
import gomeng.dev.stashplayer.feature.management.mergeEditorTags
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SceneEditorTest {

    private val profile = StashServerProfile(
        name = "Test",
        baseUrl = "http://192.168.1.10:9999",
    )

    @Test
    fun mergeEditorTags_trimsSplitsDeduplicatesCaseInsensitively() {
        val merged = mergeEditorTags(
            tags = listOf("Action", "4K"),
            pending = " action, Drama , , 4k , Sci-Fi ",
        )
        assertEquals(listOf("Action", "4K", "Drama", "Sci-Fi"), merged)
        assertTrue(canSaveEditor("Title", saving = false))
        assertFalse(canSaveEditor("   ", saving = false))
        assertFalse(canSaveEditor("Title", saving = true))
    }

    @Test
    fun save_sendsOnlyChangedFieldsAndResolvesAliasOrCreatesMissingTags() = runBlocking {
        val requests = mutableListOf<Pair<String, Map<String, Any?>>>()
        val sceneJson = """
            {
              "data": {
                "findScene": {
                  "id": "42",
                  "title": "Old Title",
                  "details": "Old Details",
                  "tags": [{"id": "1", "name": "Existing"}],
                  "files": [{"basename": "clip.mp4", "width": 1920, "height": 1080, "duration": 120.0}]
                }
              }
            }
        """.trimIndent()
        val tagsJson = """
            {
              "data": {
                "findTags": {
                  "count": 2,
                  "tags": [
                    {"id": "1", "name": "Existing", "aliases": []},
                    {"id": "2", "name": "Cinema", "aliases": ["Film"]}
                  ]
                }
              }
            }
        """.trimIndent()
        val createTagJson = """{"data": {"tagCreate": {"id": "3", "name": "BrandNew"}}}"""
        val updatedJson = """
            {
              "data": {
                "sceneUpdate": {
                  "id": "42",
                  "title": "New Title",
                  "details": "Old Details",
                  "tags": [
                    {"id": "1", "name": "Existing"},
                    {"id": "2", "name": "Cinema"},
                    {"id": "3", "name": "BrandNew"}
                  ],
                  "files": [{"basename": "clip.mp4", "width": 1920, "height": 1080, "duration": 120.0}]
                }
              }
            }
        """.trimIndent()

        val editor = SceneEditorRequests(profile) { query, variables ->
            requests += query to variables
            when {
                "FindSceneEditor" in query -> sceneJson
                "FindEditorTags" in query -> tagsJson
                "tagCreate" in query -> createTagJson
                "UpdateSceneEditor" in query -> updatedJson
                else -> error("Unexpected query: $query")
            }
        }

        val loaded = editor.read("42")
        assertEquals("Old Title", loaded.title)
        assertEquals("clip.mp4", loaded.fileName)

        val saved = editor.save(
            original = loaded,
            title = "New Title",
            details = "Old Details",
            tagNames = listOf("Existing", "film", "BrandNew"),
        )
        assertEquals("New Title", saved.title)
        assertEquals(listOf("1", "2", "3"), saved.tags.map { it.id })

        val updateInput = requests.last().second["input"] as Map<*, *>
        assertEquals("42", updateInput["id"])
        assertEquals("New Title", updateInput["title"])
        assertFalse(updateInput.containsKey("details"))
        assertEquals(listOf("1", "2", "3"), updateInput["tag_ids"])
    }

    @Test
    fun save_throwsConflictWhenServerChangedTargetField() = runBlocking {
        var readCount = 0
        val editor = SceneEditorRequests(profile) { query, _ ->
            if ("FindSceneEditor" in query) {
                readCount += 1
                val serverTitle = if (readCount == 1) "Original" else "EditedElsewhere"
                """{"data":{"findScene":{"id":"42","title":"$serverTitle","details":"","tags":[],"files":[]}}}"""
            } else {
                error("Should not write on conflict")
            }
        }

        val loaded = editor.read("42")
        try {
            editor.save(loaded, title = "My Edit", details = "", tagNames = emptyList())
            fail("Expected StashSceneEditConflictException")
        } catch (_: StashSceneEditConflictException) {
            // expected
        }
    }
}
