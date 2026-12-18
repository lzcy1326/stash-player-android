package gomeng.dev.stashplayer.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StashServerTasksContractTest {
    @Test
    fun parseServerLibrarySettingsReadsIdentifyDefaultsStashBoxesAndUiScanOverrides() {
        val json = """
            {
              "data": {
                "configuration": {
                  "general": {
                    "createGalleriesFromFolders": true,
                    "stashes": [{"path": "/media/scenes"}],
                    "stashBoxes": [
                      {"name": "StashDB", "endpoint": "https://stashdb.org/graphql"},
                      {"name": "TPDB", "endpoint": "https://theporndb.net/graphql"}
                    ]
                  },
                  "defaults": {
                    "scan": {
                      "rescan": false,
                      "scanGenerateCovers": true,
                      "scanGeneratePreviews": false,
                      "scanGenerateImagePreviews": false,
                      "scanGenerateSprites": false,
                      "scanGeneratePhashes": false,
                      "scanGenerateThumbnails": false,
                      "scanGenerateImagePhashes": false,
                      "scanGenerateClipPreviews": false
                    },
                    "identify": {
                      "sources": [
                        {
                          "source": {"stash_box_endpoint": "https://stashdb.org/graphql"},
                          "options": {
                            "setCoverImage": true,
                            "fieldOptions": [
                              {"field": "tags", "strategy": "MERGE", "createMissing": false}
                            ]
                          }
                        },
                        {
                          "source": {"scraper_id": "builtin_autotag"}
                        }
                      ],
                      "options": {
                        "setCoverImage": true,
                        "setOrganized": false,
                        "performerGenders": ["FEMALE"],
                        "skipMultipleMatches": true,
                        "skipMultipleMatchTag": "Multiple",
                        "skipSingleNamePerformers": true,
                        "fieldOptions": [
                          {"field": "title", "strategy": "OVERWRITE"},
                          {"field": "performers", "strategy": "MERGE", "createMissing": true}
                        ]
                      }
                    }
                  },
                  "ui": {
                    "taskDefaults": {
                      "scan": {
                        "rescan": true,
                        "scanGeneratePhashes": true
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val settings = parseServerLibrarySettingsResponse(json)
        assertTrue(settings.createGalleriesFromFolders)
        assertEquals(listOf("/media/scenes"), settings.libraryPaths)
        assertTrue(settings.scanOptions.rescan)
        assertTrue(settings.scanOptions.scanGeneratePhashes)
        assertTrue(settings.scanOptions.scanGenerateCovers)
        assertEquals(
            listOf(
                StashBoxConfig("StashDB", "https://stashdb.org/graphql"),
                StashBoxConfig("TPDB", "https://theporndb.net/graphql"),
            ),
            settings.stashBoxes,
        )
        val identify = requireNotNull(settings.identifyDefaults)
        assertEquals(2, identify.sources.size)
        assertEquals("https://stashdb.org/graphql", identify.sources[0].source.stashBoxEndpoint)
        assertEquals("builtin_autotag", identify.sources[1].source.scraperId)
        assertEquals(listOf("FEMALE"), identify.options?.performerGenders)
        assertEquals("Multiple", identify.options?.skipMultipleMatchTag)
        assertEquals(2, identify.options?.fieldOptions?.size)
    }

    @Test
    fun parseServerLibrarySettingsHandlesMissingIdentifyDefaults() {
        val json = """
            {
              "data": {
                "configuration": {
                  "general": {
                    "createGalleriesFromFolders": false,
                    "stashes": []
                  },
                  "defaults": {
                    "scan": {
                      "scanGenerateCovers": true
                    }
                  },
                  "ui": null
                }
              }
            }
        """.trimIndent()

        val settings = parseServerLibrarySettingsResponse(json)
        assertFalse(settings.createGalleriesFromFolders)
        assertEquals(emptyList<StashBoxConfig>(), settings.stashBoxes)
        assertNull(settings.identifyDefaults)
    }

    @Test
    fun buildMetadataIdentifyVariablesCoversLibraryPathsSceneIdsAndOmitsNulls() {
        val defaults = StashIdentifyDefaults(
            sources = listOf(
                StashIdentifySource(
                    source = StashIdentifySourceRef(stashBoxEndpoint = "https://stashdb.org/graphql"),
                    options = StashIdentifyOptions(
                        fieldOptions = listOf(StashIdentifyFieldOption("tags", "MERGE", false)),
                        setCoverImage = true,
                    ),
                ),
                StashIdentifySource(
                    source = StashIdentifySourceRef(scraperId = "builtin_autotag"),
                    options = null,
                ),
            ),
            options = StashIdentifyOptions(
                fieldOptions = listOf(StashIdentifyFieldOption("title", "OVERWRITE")),
                setCoverImage = true,
                setOrganized = false,
                includeMalePerformers = false,
                performerGenders = listOf("FEMALE"),
                skipMultipleMatches = true,
                skipMultipleMatchTag = null,
            ),
        )

        val allInput = buildMetadataIdentifyVariables(defaults)["input"] as Map<*, *>
        assertFalse(allInput.containsKey("paths"))
        assertFalse(allInput.containsKey("sceneIDs"))
        val globalOptions = allInput["options"] as Map<*, *>
        assertEquals(listOf("FEMALE"), globalOptions["performerGenders"])
        assertFalse(globalOptions.containsKey("includeMalePerformers"))
        assertFalse(globalOptions.containsKey("skipMultipleMatchTag"))
        val sources = allInput["sources"] as List<*>
        val secondSource = sources[1] as Map<*, *>
        assertFalse(secondSource.containsKey("options"))
        assertEquals(mapOf("scraper_id" to "builtin_autotag"), secondSource["source"])

        val pathsInput = buildMetadataIdentifyVariables(defaults, paths = listOf("/media/new", "/media/new"))["input"] as Map<*, *>
        assertEquals(listOf("/media/new"), pathsInput["paths"])
        assertFalse(pathsInput.containsKey("sceneIDs"))

        val sceneInput = buildMetadataIdentifyVariables(
            defaults,
            paths = listOf("/ignored"),
            sceneIds = listOf("42", " 42 "),
        )["input"] as Map<*, *>
        assertEquals(listOf("42"), sceneInput["sceneIDs"])
        assertFalse(sceneInput.containsKey("paths"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun buildMetadataIdentifyVariablesRejectsEmptySources() {
        buildMetadataIdentifyVariables(StashIdentifyDefaults(sources = emptyList()))
    }

    @Test
    fun parseIdentifyJobStopAndScrapersResponses() {
        assertEquals("job-123", parseMetadataIdentifyResponse("""{"data":{"metadataIdentify":"job-123"}}"""))
        assertTrue(parseStopJobResponse("""{"data":{"stopJob":true}}"""))
        assertFalse(parseStopJobResponse("""{"data":{"stopJob":false}}"""))
        assertTrue(parseStopAllJobsResponse("""{"data":{"stopAllJobs":true}}"""))
        assertEquals(
            listOf(
                StashScraperInfo("s1", "Example Scraper"),
                StashScraperInfo("s2", "s2"),
            ),
            parseListScrapersResponse("""{"data":{"listScrapers":[{"id":"s1","name":"Example Scraper"},{"id":"s2","name":null}]}}"""),
        )
        assertTrue(stopJobMutationForTesting().contains("stopJob(job_id:"))
        assertTrue(serverTaskSettingsQueryForTesting().contains("stashBoxes"))
        assertTrue(serverTaskSettingsQueryForTesting().contains("identify"))
    }

    @Test
    fun resolveIdentifySourceDisplayNameMapsEndpointsIndicesScrapersAndFallbackHosts() {
        val boxes = listOf(StashBoxConfig("StashDB", "https://stashdb.org/graphql"))
        val scrapers = listOf(StashScraperInfo("custom_1", "Community Scraper"))

        assertEquals(
            "StashDB",
            resolveIdentifySourceDisplayName(
                StashIdentifySourceRef(stashBoxEndpoint = "https://stashdb.org/graphql"),
                boxes,
                scrapers,
                "内置自动标签",
            ),
        )
        assertEquals(
            "tpdb.example.org",
            resolveIdentifySourceDisplayName(
                StashIdentifySourceRef(stashBoxEndpoint = "https://tpdb.example.org/graphql"),
                boxes,
                scrapers,
                "内置自动标签",
            ),
        )
        assertEquals(
            "StashDB",
            resolveIdentifySourceDisplayName(
                StashIdentifySourceRef(stashBoxIndex = 0),
                boxes,
                scrapers,
                "内置自动标签",
            ),
        )
        assertEquals(
            "内置自动标签",
            resolveIdentifySourceDisplayName(
                StashIdentifySourceRef(scraperId = "builtin_autotag"),
                boxes,
                scrapers,
                "内置自动标签",
            ),
        )
        assertEquals(
            "Community Scraper",
            resolveIdentifySourceDisplayName(
                StashIdentifySourceRef(scraperId = "custom_1"),
                boxes,
                scrapers,
                "内置自动标签",
            ),
        )
    }

    @Test
    fun parseServerLibrarySettingsUsesStashWebCoverDefaultWhenUiScanOmitsCoversAndAcceptsLowercaseKeys() {
        val omittedCoverJson = """
            {
              "data": {
                "configuration": {
                  "general": {
                    "createGalleriesFromFolders": false,
                    "stashes": [{"path": "/media"}]
                  },
                  "defaults": {
                    "scan": {
                      "scanGenerateCovers": false,
                      "scanGeneratePreviews": false
                    }
                  },
                  "ui": {
                    "taskDefaults": {
                      "scan": {
                        "scanGeneratePreviews": true
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val omittedResult = parseServerLibrarySettingsResponse(omittedCoverJson)
        assertTrue(omittedResult.scanOptions.scanGenerateCovers)
        assertTrue(omittedResult.scanOptions.scanGeneratePreviews)

        val lowercaseJson = """
            {
              "data": {
                "configuration": {
                  "general": {
                    "createGalleriesFromFolders": false,
                    "stashes": []
                  },
                  "defaults": {
                    "scan": {
                      "scanGenerateCovers": false
                    }
                  },
                  "ui": {
                    "taskdefaults": {
                      "scan": {
                        "scangeneratecovers": true,
                        "scangeneratepreviews": true,
                        "scangeneratesprites": true
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val lowercaseResult = parseServerLibrarySettingsResponse(lowercaseJson)
        assertTrue(lowercaseResult.scanOptions.scanGenerateCovers)
        assertTrue(lowercaseResult.scanOptions.scanGeneratePreviews)
        assertTrue(lowercaseResult.scanOptions.scanGenerateSprites)
    }
}
