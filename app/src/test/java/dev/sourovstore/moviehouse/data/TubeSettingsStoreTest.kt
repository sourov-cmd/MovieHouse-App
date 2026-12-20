package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MH Tube's own settings, checked directly — in particular the two that
 * landed with background play + PiP (night queue 1): background play is
 * off until the viewer asks for it, picture in picture is on, exactly
 * like MovieHouse's own switches, and both picks survive a re-init.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeSettingsStoreTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        context.getSharedPreferences("mh_tube_settings", Context.MODE_PRIVATE)
            .edit().clear().commit()
        TubeSettingsStore.init(context)
    }

    @Test
    fun `background play is off by default, picture in picture is on`() {
        assertFalse(TubeSettingsStore.backgroundPlay)
        assertTrue(TubeSettingsStore.pictureInPicture)
    }

    @Test
    fun `both picks survive a re-init`() {
        TubeSettingsStore.setBackgroundPlay(true)
        TubeSettingsStore.setPictureInPicture(false)
        TubeSettingsStore.init(context)
        assertTrue(TubeSettingsStore.backgroundPlay)
        assertFalse(TubeSettingsStore.pictureInPicture)
    }

    @Test
    fun `lock screen player is off by default and its pick survives a re-init`() {
        assertFalse(TubeSettingsStore.lockScreenPlayer)
        TubeSettingsStore.setLockScreenPlayer(true)
        TubeSettingsStore.init(context)
        assertTrue(TubeSettingsStore.lockScreenPlayer)
    }

    @Test
    fun `the other defaults stand`() {
        assertEquals(TubeSettingsStore.QUALITY_AUTO, TubeSettingsStore.preferredQuality)
        assertTrue(TubeSettingsStore.autoplayNext)
        assertEquals(1f, TubeSettingsStore.playbackSpeed)
    }

    @Test
    fun `navigation and content defaults are the shape the shell and feed already had`() {
        assertEquals(TubeSettingsStore.NAV_LABELS_ALWAYS, TubeSettingsStore.navLabels)
        assertTrue(TubeSettingsStore.showShortsTab)
        assertTrue(TubeSettingsStore.showMusicTab)
        assertFalse(TubeSettingsStore.hideShortsInFeed)
        assertFalse(TubeSettingsStore.hideLiveInFeed)
        assertFalse(TubeSettingsStore.hideWatchedInFeed)
    }

    @Test
    fun `font and player appearance defaults are what the watch page already did`() {
        assertEquals(TubeSettingsStore.CAPTION_SIZE_MEDIUM, TubeSettingsStore.captionTextSize)
        assertEquals(TubeSettingsStore.CAPTION_WEIGHT_MEDIUM, TubeSettingsStore.captionWeight)
        assertTrue(TubeSettingsStore.captionBackground)
        assertEquals(TubeSettingsStore.CONTROLS_HIDE_DEFAULT, TubeSettingsStore.controlsAutoHide)
        assertEquals(3_200L, TubeSettingsStore.controlsAutoHideMs())
        assertEquals(1f, TubeSettingsStore.captionFontScale())
        assertTrue(TubeSettingsStore.fullscreenLandscape)
    }

    @Test
    fun `font and player appearance picks survive a re-init, bad picks are refused`() {
        TubeSettingsStore.setCaptionTextSize(TubeSettingsStore.CAPTION_SIZE_EXTRA_LARGE)
        TubeSettingsStore.setCaptionWeight(TubeSettingsStore.CAPTION_WEIGHT_BOLD)
        TubeSettingsStore.setCaptionBackground(false)
        TubeSettingsStore.setControlsAutoHide(TubeSettingsStore.CONTROLS_HIDE_NEVER)
        TubeSettingsStore.setFullscreenLandscape(false)
        TubeSettingsStore.setCaptionTextSize("Huge")
        TubeSettingsStore.setControlsAutoHide("Soon")
        TubeSettingsStore.init(context)
        assertEquals(TubeSettingsStore.CAPTION_SIZE_EXTRA_LARGE, TubeSettingsStore.captionTextSize)
        assertEquals(1.45f, TubeSettingsStore.captionFontScale())
        assertEquals(TubeSettingsStore.CAPTION_WEIGHT_BOLD, TubeSettingsStore.captionWeight)
        assertFalse(TubeSettingsStore.captionBackground)
        assertEquals(null, TubeSettingsStore.controlsAutoHideMs())
        assertFalse(TubeSettingsStore.fullscreenLandscape)
    }

    @Test
    fun `crossfade is off by default, its pick survives a re-init, a bad pick is refused`() {
        assertEquals(TubeSettingsStore.CROSSFADE_OFF, TubeSettingsStore.crossfade)
        assertEquals(0L, TubeSettingsStore.crossfadeMs())
        TubeSettingsStore.setCrossfade(TubeSettingsStore.CROSSFADE_5S)
        TubeSettingsStore.setCrossfade("A while")
        TubeSettingsStore.init(context)
        assertEquals(TubeSettingsStore.CROSSFADE_5S, TubeSettingsStore.crossfade)
        assertEquals(5_000L, TubeSettingsStore.crossfadeMs())
    }

    @Test
    fun `crossfade pause is session-only and leaves the pick untouched`() {
        TubeSettingsStore.setCrossfade(TubeSettingsStore.CROSSFADE_5S)
        assertFalse(TubeSettingsStore.crossfadePaused)
        assertEquals(5_000L, TubeSettingsStore.crossfadeActiveMs())
        TubeSettingsStore.toggleCrossfadePause()
        assertTrue(TubeSettingsStore.crossfadePaused)
        assertEquals(0L, TubeSettingsStore.crossfadeActiveMs())
        // The saved pick itself never moves while paused.
        assertEquals(5_000L, TubeSettingsStore.crossfadeMs())
        TubeSettingsStore.toggleCrossfadePause()
        assertFalse(TubeSettingsStore.crossfadePaused)
        assertEquals(5_000L, TubeSettingsStore.crossfadeActiveMs())
    }

    @Test
    fun `animated artwork is off and Wi-Fi only by default, its picks survive a re-init`() {
        assertFalse(TubeSettingsStore.animatedArtwork)
        assertEquals(TubeSettingsStore.ARTWORK_SOURCE_APPLE, TubeSettingsStore.artworkSource)
        assertTrue(TubeSettingsStore.artworkWifiOnly)
        assertEquals(TubeSettingsStore.ARTWORK_QUALITY_AUTO, TubeSettingsStore.artworkQuality)
        TubeSettingsStore.setAnimatedArtwork(true)
        TubeSettingsStore.setArtworkSource(TubeSettingsStore.ARTWORK_SOURCE_BOTH)
        TubeSettingsStore.setArtworkWifiOnly(false)
        TubeSettingsStore.setArtworkQuality(TubeSettingsStore.ARTWORK_QUALITY_HIGH)
        TubeSettingsStore.setArtworkSource("Somewhere else")
        TubeSettingsStore.setArtworkQuality("Enormous")
        TubeSettingsStore.init(context)
        assertTrue(TubeSettingsStore.animatedArtwork)
        assertEquals(TubeSettingsStore.ARTWORK_SOURCE_BOTH, TubeSettingsStore.artworkSource)
        assertFalse(TubeSettingsStore.artworkWifiOnly)
        assertEquals(TubeSettingsStore.ARTWORK_QUALITY_HIGH, TubeSettingsStore.artworkQuality)
    }

    @Test
    fun `navigation and content picks survive a re-init, a bad label pick is refused`() {
        TubeSettingsStore.setNavLabels(TubeSettingsStore.NAV_LABELS_NEVER)
        TubeSettingsStore.setShowShortsTab(false)
        TubeSettingsStore.setShowMusicTab(false)
        TubeSettingsStore.setHideShortsInFeed(true)
        TubeSettingsStore.setHideLiveInFeed(true)
        TubeSettingsStore.setHideWatchedInFeed(true)
        TubeSettingsStore.setNavLabels("Sometimes")
        TubeSettingsStore.init(context)
        assertEquals(TubeSettingsStore.NAV_LABELS_NEVER, TubeSettingsStore.navLabels)
        assertFalse(TubeSettingsStore.showShortsTab)
        assertFalse(TubeSettingsStore.showMusicTab)
        assertTrue(TubeSettingsStore.hideShortsInFeed)
        assertTrue(TubeSettingsStore.hideLiveInFeed)
        assertTrue(TubeSettingsStore.hideWatchedInFeed)
    }
}
