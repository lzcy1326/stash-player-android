package gomeng.dev.stashplayer.core.player

import gomeng.dev.stashplayer.core.network.StashCaptionTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.Locale

class SubtitleTrackSelectionPolicyTest {

    private fun track(
        lang: String,
        type: String = "srt",
        url: String = "file:///cache/track_${lang}_$type.vtt",
    ): StashCaptionTrack = StashCaptionTrack(
        languageCode = lang,
        captionType = type,
        url = url,
    )

    @Test
    fun buildStashCaptionTrackIdUsesIndexLanguageAndTypeVerbatim() {
        val t0 = track(lang = "zh", type = "srt")
        val t1 = track(lang = "00", type = "SRT")
        assertEquals("stash-caption:0:zh:srt", buildStashCaptionTrackId(0, t0))
        assertEquals("stash-caption:2:00:SRT", buildStashCaptionTrackId(2, t1))
    }

    @Test
    fun normalizedMediaLanguageOrNullHandlesUnspecifiedAndCanonicalCodes() {
        assertNull(track("00").normalizedMediaLanguageOrNull())
        assertNull(track(" 00 ").normalizedMediaLanguageOrNull())
        assertNull(track("").normalizedMediaLanguageOrNull())
        assertNull(track("   ").normalizedMediaLanguageOrNull())

        listOf("zh", "ZH", "zh-CN", "zh_Hant", "chi", "zho", "chs", "cht").forEach { code ->
            assertEquals("Expected zh for $code", "zh", track(code).normalizedMediaLanguageOrNull())
        }
        listOf("en", "EN", "en-US", "eng").forEach { code ->
            assertEquals("Expected en for $code", "en", track(code).normalizedMediaLanguageOrNull())
        }
        listOf("ja", "jpn", "jp", "ja-JP").forEach { code ->
            assertEquals("Expected ja for $code", "ja", track(code).normalizedMediaLanguageOrNull())
        }
        listOf("ko", "kor", "kr", "ko-KR").forEach { code ->
            assertEquals("Expected ko for $code", "ko", track(code).normalizedMediaLanguageOrNull())
        }
        listOf("ru", "rus").forEach { code ->
            assertEquals("Expected ru for $code", "ru", track(code).normalizedMediaLanguageOrNull())
        }
        listOf("es", "spa", "es-419").forEach { code ->
            assertEquals("Expected es for $code", "es", track(code).normalizedMediaLanguageOrNull())
        }

        // sc / tc must NOT be mapped to Chinese
        assertEquals("sc", track("sc").normalizedMediaLanguageOrNull())
        assertEquals("tc", track("tc").normalizedMediaLanguageOrNull())
        assertEquals("fr", track("fr-CA").normalizedMediaLanguageOrNull())
    }

    @Test
    fun autoWithChineseLocalePrefersChineseOverOtherTracks() {
        val en = track("en", "vtt")
        val zh = track("zh", "srt")
        val unspecified = track("00", "srt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(en, unspecified, zh),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.SIMPLIFIED_CHINESE,
        )

        assertSame(zh, selected)
    }

    @Test
    fun autoWithEnglishLocaleMatchesEnglishWhenAvailable() {
        val zh = track("zh", "vtt")
        val en = track("eng", "srt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(zh, en),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )

        assertSame(en, selected)
    }

    @Test
    fun autoWithEnglishLocaleFallsBackToChineseWhenEnglishMissing() {
        val ja = track("ja", "vtt")
        val zh = track("zh", "srt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(ja, zh),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )

        assertSame(zh, selected)
    }

    @Test
    fun autoPrefersStandardChineseCodesOverChsAndCht() {
        val chs = track("chs", "vtt")
        val cht = track("cht", "vtt")
        val zho = track("zho", "srt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(chs, cht, zho),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )

        assertSame(zho, selected)
    }

    @Test
    fun autoFallsBackToChsOrChtWhenNoStandardChineseCodeExists() {
        val ja = track("ja", "vtt")
        val chs = track("chs", "srt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(ja, chs),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )

        assertSame(chs, selected)
    }

    @Test
    fun scAndTcAreNotTreatedAsChineseInAutoFallback() {
        val ja = track("ja", "srt")
        val sc = track("sc", "vtt")
        val tc = track("tc", "vtt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(ja, sc, tc),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )

        assertSame(ja, selected)
    }

    @Test
    fun fallsBackToFirstAvailableTrackWhenOnlyUnspecified00Exists() {
        val unspecified = track("00", "srt")

        val selectedAuto = resolvePreferredStashCaptionTrack(
            tracks = listOf(unspecified),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.US,
        )
        val selectedExplicit = resolvePreferredStashCaptionTrack(
            tracks = listOf(unspecified),
            preference = SubtitleLanguagePreference.Chinese,
            locale = Locale.SIMPLIFIED_CHINESE,
        )

        assertSame(unspecified, selectedAuto)
        assertSame(unspecified, selectedExplicit)
    }

    @Test
    fun explicitLanguageFallsBackToFirstAvailableTrackWhenRequestedMissing() {
        val first = track("ja", "srt")
        val chinese = track("zh", "vtt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(first, chinese),
            preference = SubtitleLanguagePreference.English,
            locale = Locale.SIMPLIFIED_CHINESE,
        )

        assertSame(first, selected)
    }

    @Test
    fun explicitLanguageMatchesCanonicalAliasesAndPrefersVttOverSrt() {
        val jpSrt = track("jp", "SRT")
        val jpnVtt = track("jpn", "VTT")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(jpSrt, jpnVtt),
            preference = SubtitleLanguagePreference.Japanese,
            locale = Locale.US,
        )

        assertSame(jpnVtt, selected)
    }

    @Test
    fun prefersVttOverSrtWithinSameLanguageTierCaseInsensitively() {
        val zhSrt = track("zh", "SRT")
        val zhVtt = track("zh", "Vtt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(zhSrt, zhVtt),
            preference = SubtitleLanguagePreference.Auto,
            locale = Locale.SIMPLIFIED_CHINESE,
        )

        assertSame(zhVtt, selected)
    }

    @Test
    fun preservesServerOrderWithinSameLanguageTierAndFormat() {
        val firstZh = track("zh", "srt", url = "file:///cache/first.vtt")
        val secondZh = track("chi", "srt", url = "file:///cache/second.vtt")

        val selected = resolvePreferredStashCaptionTrack(
            tracks = listOf(firstZh, secondZh),
            preference = SubtitleLanguagePreference.Chinese,
            locale = Locale.SIMPLIFIED_CHINESE,
        )

        assertSame(firstZh, selected)
    }

    @Test
    fun returnsNullWhenPreferenceIsOffOrTracksEmpty() {
        val zh = track("zh", "vtt")
        assertNull(
            resolvePreferredStashCaptionTrack(
                tracks = listOf(zh),
                preference = SubtitleLanguagePreference.Off,
                locale = Locale.SIMPLIFIED_CHINESE,
            ),
        )
        assertNull(
            resolvePreferredStashCaptionTrack(
                tracks = emptyList(),
                preference = SubtitleLanguagePreference.Auto,
                locale = Locale.SIMPLIFIED_CHINESE,
            ),
        )
        assertNull(
            resolvePreferredStashCaptionTrack(
                tracks = emptyList(),
                preference = SubtitleLanguagePreference.Chinese,
                locale = Locale.SIMPLIFIED_CHINESE,
            ),
        )
    }
}
