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
