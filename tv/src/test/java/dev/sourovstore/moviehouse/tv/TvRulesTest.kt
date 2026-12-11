package dev.sourovstore.moviehouse.tv

import dev.sourovstore.moviehouse.data.AppIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TvRulesTest {

    /** gateway/worker.js: APP_UA and appVersion(), copied verbatim. */
    private val appUa = Regex("^MovieHouse-Android/[0-9]")
    private val appVersion = Regex("^MovieHouse-Android/(\\d+)\\.(\\d+)\\.(\\d+)")

    @Test fun tvUserAgentPassesTheLiveGatewayGate() {
        AppIdentity.init("tv", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        val ua = AppIdentity.userAgent
        assertTrue(ua, appUa.containsMatchIn(ua))
        // The recipe version the gateway reads is the shared code's (the phone line), so the TV
        // gets exactly the shelves the phone of the same code gets.
        val m = appVersion.find(ua)!!
        assertEquals(AppIdentity.apiVersionName, m.groupValues.drop(1).joinToString("."))
        assertTrue(ua.endsWith(" TV/" + BuildConfig.VERSION_NAME))
        assertEquals("tv", AppIdentity.extraHeaders()["X-App-Variant"])
    }

    @Test fun memoryTiers() {
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(1024, 192, false))
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(2048, 128, false))
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(4096, 256, true))
        assertEquals(MemoryProfile.Tier.NORMAL, MemoryProfile.classify(2048, 192, false))
        assertEquals(MemoryProfile.Tier.HIGH, MemoryProfile.classify(4096, 256, false))
    }

    @Test fun aOneGigBoxNeverBuffersMoreThan24Mb() {
        val p = MemoryProfile(MemoryProfile.Tier.LOW, 1024, 128, true)
        assertEquals(24 shl 20, p.videoBufferBytes)
        assertTrue(p.imageMemoryBytes <= (128L shl 20) / 5)
        assertFalse(p.heroCrossfade)
    }

    @Test fun installsOnBoxesWithoutLeanbackAndShowsOnBothLaunchers() {
        val m = File("src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains("android.software.leanback\" android:required=\"false\""))
        assertTrue(m.contains("android.hardware.touchscreen\" android:required=\"false\""))
        assertTrue(m.contains("android.intent.category.LEANBACK_LAUNCHER"))
        assertTrue(m.contains("android.intent.category.LAUNCHER"))
        assertTrue(m.contains("android:banner=\"@drawable/tv_banner\""))
    }

    /** Found on the lab TV: a bare HTTP data source cannot open the file:// caption copies. */
    @Test fun captionsAreOpenedThroughDefaultDataSource() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/player/TvPlayback.kt").readText()
        assertTrue(src.contains("DefaultDataSource.Factory(ctx, streamFactory("))
        assertFalse(src.contains("DefaultMediaSourceFactory(streamFactory("))
    }

    /** Found on the lab TV: their search refuses perPage above 20 (HTTP 400 LIMIT_EXCEED). */
    @Test fun searchNeverAsksForMoreThanTheOriginAllows() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/SearchScreen.kt").readText()
        Regex("catalogueSearch\\(([^)]*)\\)").findAll(src).forEach { m ->
            assertTrue(m.value, m.groupValues[1].contains("PER_PAGE_MAX"))
        }
        assertTrue(src.contains("catalogueSearch("))
    }

    /** Lab 2026-10-01: a 480P preference opened the Hindi copy while Original was chosen. */
    @Test fun qualityNeverChangesTheLanguageEdition() {
        val src = listOf(
            dev.sourovstore.moviehouse.data.PlaySource(label = "Hindi", url = "h"),
            dev.sourovstore.moviehouse.data.PlaySource(label = "Original Audio", url = "o"),
            dev.sourovstore.moviehouse.data.PlaySource(label = "Spanish (Latin America) dub", url = "s"),
        )
        assertEquals(listOf("o"), dev.sourovstore.moviehouse.tv.player.editionPool(src, null).map { it.url })
        assertEquals(listOf("o"), dev.sourovstore.moviehouse.tv.player.editionPool(src, "Original").map { it.url })
        assertEquals(listOf("h"), dev.sourovstore.moviehouse.tv.player.editionPool(src, "Hindi").map { it.url })
        // A title with one unlabeled edition keeps every copy.
        val plain = listOf(dev.sourovstore.moviehouse.data.PlaySource(url = "a"), dev.sourovstore.moviehouse.data.PlaySource(url = "b"))
        assertEquals(plain, dev.sourovstore.moviehouse.tv.player.editionPool(plain, null))
        // The page offers the episode history says, not the one a Continue-watching card carried.
        val page = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/DetailScreen.kt").readText()
        assertTrue(page.contains("(lastWatchedEpisode(card, season) ?: startEpisode"))
    }

    /** Lab 2026-10-01: S1E3 had no Subtitles button; the phone also asks sibling editions. */
    @Test fun captionsAreGatheredLikeThePhone() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/player/TvPlayback.kt").readText()
        assertTrue(src.contains("gatherCaptions(first, shaped)"))
        assertTrue(src.contains("tried.size >= 3"))
        assertTrue(src.contains("Api.subtitles(type, subsId, season, episode)"))
    }

    // ---- v1.1 (2026-10-01) ------------------------------------------------------------------

    /** Owner: "Poster গুলো কখনোই কেটে যাবে না". A cover fills its card only when the change is invisible. */
    @Test fun coversAreNeverCropped() {
        val poster = 2f / 3f
        assertTrue(dev.sourovstore.moviehouse.tv.ui.coverFills(1080f / 1609f, poster))   // their 1080x1609 masters
        assertTrue(dev.sourovstore.moviehouse.tv.ui.coverFills(500f / 750f, poster))
        assertFalse(dev.sourovstore.moviehouse.tv.ui.coverFills(16f / 9f, poster))       // a wide cover is drawn whole (Fit)
        assertFalse(dev.sourovstore.moviehouse.tv.ui.coverFills(1f, poster))             // square: drawn whole
        assertFalse(dev.sourovstore.moviehouse.tv.ui.coverFills(0.6f, poster))
        // No poster in any TV page is drawn with ContentScale.Crop any more.
        // One marked exception: a team flag filling its circle (TvTeamFlag,
        // "// not-a-poster") — the phone's TeamFlag crops the same way, and
        // a flag is not a poster.
        File("src/main/java/dev/sourovstore/moviehouse/tv/ui").listFiles()!!.filter { it.name.endsWith(".kt") }.forEach { f ->
            val cropsAPoster = f.readText().lines()
                .filter { !it.contains("not-a-poster") }
                .any { it.contains("ContentScale.Crop") }
            assertFalse(f.name + " crops a picture", cropsAPoster)
        }
    }

    /** Rows hold whole cards: N cards and N-1 gaps fill the row exactly, and one move = one card. */
    @Test fun rowsAreMadeOfWholeCards() {
        val fit = dev.sourovstore.moviehouse.tv.ui.RowFit.of(816.dp, 7)
        assertEquals(816f, (fit.cardW * 7 + fit.gap * 6).value, 0.01f)
        assertEquals(fit.cardW.value * 1.5f, fit.cardH.value, 0.01f)
        val pad = 8f
        val spec = dev.sourovstore.moviehouse.tv.ui.TvScroll.keepInside(pad)
        val w = fit.cardW.value; val g = fit.gap.value
        val container = fit.viewport.value + 2 * pad
        // The 8th card (index 7) is just past the right edge: the row moves by exactly one stride.
        val off = pad + 7 * (w + g)
        assertEquals(w + g, spec.calculateScrollDistance(off, w, container), 0.01f)
        // A card already inside does not move the row.
        assertEquals(0f, spec.calculateScrollDistance(pad + 3 * (w + g), w, container), 0.01f)
        // The card left of the first: back by exactly one stride.
        assertEquals(-(w + g), spec.calculateScrollDistance(pad - (w + g), w, container), 0.01f)
    }

    @Test fun midnightPin() {
        assertTrue(dev.sourovstore.moviehouse.tv.ui.pinValid("1234"))
        assertFalse(dev.sourovstore.moviehouse.tv.ui.pinValid("123"))
        assertFalse(dev.sourovstore.moviehouse.tv.ui.pinValid("12a4"))
        // Stored salted: the same PIN under two salts never looks the same, and the digits never appear.
        val a = TvPrefs.hash("aa", "1234"); val b = TvPrefs.hash("bb", "1234")
        assertNotEquals(a, b)
        assertFalse(a.contains("1234"))
        // Midnight is behind every phone lock AND the PIN: the tab only exists when adultOnHome().
        val store = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/HomeStore.kt").readText()
        assertTrue(store.contains("if (!Settings.adultOnHome()) null"))
        val act = File("src/main/java/dev/sourovstore/moviehouse/tv/TvActivity.kt").readText()
        assertTrue(act.contains("if (TvPrefs.midnightUnlocked) openTab(t) else askPinFor = t"))
    }

    @Test fun storyIsNotJustTheTitle() {
        val t = "The Vvaan: Force of the Forrest [Hindi][CAM][Full movie]"
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.storyText(t, t))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.storyText("The Vvaan: Force of the Forrest", t))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.storyText("  ", t))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.storyText(null, t))
        val real = "In 1980s Secunderabad, a marginalized tribe battles discrimination."
        assertEquals(real, dev.sourovstore.moviehouse.tv.ui.storyText(real, "The Paradise [Telugu][CAM]"))
    }

    @Test fun editionBadges() {
        // The two Punisher cards seen in History on the CI build: one is the Hindi dub.
        assertEquals("HINDI", dev.sourovstore.moviehouse.tv.ui.editionBadge("The Punisher [Hindi]"))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.editionBadge("The Punisher S1-S2"))
        assertEquals("TELUGU", dev.sourovstore.moviehouse.tv.ui.editionBadge("The Paradise [Telugu][CAM]"))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.editionBadge("Mandaadi[CAM]"))
        assertEquals(null, dev.sourovstore.moviehouse.tv.ui.editionBadge(null))
    }

    @Test fun historyCaptions() {
        assertEquals("S1 E3 \u00b7 24m left", dev.sourovstore.moviehouse.tv.ui.historyCaption(1, 3, 600_000, 24 * 60_000L))
        assertEquals("1h 5m left", dev.sourovstore.moviehouse.tv.ui.historyCaption(null, null, 60_000, 65 * 60_000L))
        assertEquals("Watched", dev.sourovstore.moviehouse.tv.ui.historyCaption(null, null, 0, 0))
    }

    @Test fun shelfAndGridKeysAreTheCardAlone() {
        // The fleet Pin crash: an index in the lazy key disposed the focused card's item
        // whenever the list shifted, and focusRestorer then pinned the disposed item.
        // Keys are the card alone now, so duplicates must go first (first one wins).
        val a = dev.sourovstore.moviehouse.data.Card(id = 1, title = "A")
        val aAgain = dev.sourovstore.moviehouse.data.Card(id = 1, title = "A again")
        val b = dev.sourovstore.moviehouse.data.Card(id = 2, type = "tv", title = "B")
        val bMovie = dev.sourovstore.moviehouse.data.Card(id = 2, title = "B the film")
        assertEquals(
            listOf("A", "B", "B the film"),
            dev.sourovstore.moviehouse.tv.ui.distinctCards(listOf(a, b, aAgain, bMovie)).map { it.title },
        )
        assertEquals(emptyList<dev.sourovstore.moviehouse.data.Card>(), dev.sourovstore.moviehouse.tv.ui.distinctCards(emptyList()))
        val common = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/Common.kt").readText()
        assertFalse(common.contains("cardKey(c) + \"#\""))
    }

    @Test fun clipsPlayTheRungTheBoxCanAfford() {
        val v = { r: String -> dev.sourovstore.moviehouse.data.MovieBoxMobile.ClipVariant("u$r", 0, 0, r, 0) }
        val clip = dev.sourovstore.moviehouse.data.MovieBoxMobile.Clip(
            "m", "s", 1, 1, "default", null, 120, listOf(v("1080"), v("720"), v("480"), v("360")),
        )
        assertEquals("u720", dev.sourovstore.moviehouse.tv.ui.clipUrlFor(clip, 720))
        assertEquals("u1080", dev.sourovstore.moviehouse.tv.ui.clipUrlFor(clip, 1080))
        val bare = dev.sourovstore.moviehouse.data.MovieBoxMobile.Clip("m", "s", 1, 1, "default", null, 120)
        assertEquals("default", dev.sourovstore.moviehouse.tv.ui.clipUrlFor(bare, 720))
    }

    /** Owner: never emoji, and never a second MovieHouse logo — the brand mark is the app's own. */
    @Test fun noEmojiAndOnlyTheRealBrandMark() {
        val emoji = Regex("[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{1F000}-\\x{1F2FF}]")
        File("src/main/java").walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.forEach { f ->
            assertFalse(f.name + " contains an emoji", emoji.containsMatchIn(f.readText()))
        }
        val nav = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/Nav.kt").readText()
        assertTrue(nav.contains("painterResource(R.drawable.mh_glyph)"))
        // The glyph and launcher icons are byte-identical to the phone app's.
        listOf("drawable-nodpi/mh_glyph.png", "mipmap-xxxhdpi/ic_launcher.png", "mipmap-xxxhdpi/ic_launcher_foreground.png").forEach { r ->
            assertTrue(r, File("src/main/res/$r").readBytes().contentEquals(File("../app/src/main/res/$r").readBytes()))
        }
    }

    @Test fun bandStoryIsRunningTextAndMusicIsLabelled() {
        assertEquals("Tracklist: 00:00:00 - Apna Bana Le", dev.sourovstore.moviehouse.tv.ui.oneLine("Tracklist:\n00:00:00 - Apna Bana Le\n"))
        val home = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/HomeScreen.kt").readText()
        assertTrue(home.contains("\"Music video\""))
        // No user-facing copy names the upstream source.
        val news = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/NewScreen.kt").readText()
        assertFalse(news.contains("Their music"))
    }

    @Test fun versionIsTheTvLine() {
        val p = File("version.properties").readText()
        assertTrue(p.contains("versionCode=16"))
        assertTrue(p.contains("versionName=1.2.13"))
    }

    /** v1.2: every kind of shelf is shown (v1.1 dropped all but films and series). */
    @Test fun everyCategoryHasItsShelves() {
        val store = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/HomeStore.kt").readText()
        assertFalse(store.contains("TV_TYPES"))
        assertTrue(store.contains("subjectType != 4"))
    }

    /** v1.2: the player opens with Play focused, and a side menu keeps focus until closed. */
    @Test fun playerFocusRules() {
        val p = File("src/main/java/dev/sourovstore/moviehouse/tv/player/PlayerScreen.kt").readText()
        assertFalse(p.contains("LaunchedEffect(Unit) { rootFocus.focusSoon() }"))
        assertTrue(p.contains("onExit = { cancelFocusChange() }"))
        assertTrue(p.contains("canFocus = interactive"))
        assertTrue(p.contains("SeekOverlay("))
    }

    @Test fun likeCounts() {
        assertEquals("950", dev.sourovstore.moviehouse.tv.ui.likeCount(950))
        assertEquals("1.2K", dev.sourovstore.moviehouse.tv.ui.likeCount(1_234))
        assertEquals("2K", dev.sourovstore.moviehouse.tv.ui.likeCount(2_000))
        assertEquals("12K", dev.sourovstore.moviehouse.tv.ui.likeCount(12_345))
        assertEquals("1.3M", dev.sourovstore.moviehouse.tv.ui.likeCount(1_300_000))
    }

    @Test fun pictureModes() {
        assertEquals(listOf("Fit", "Fill", "Stretch"), TvPrefs.PICTURES)
    }

    @Test fun subtitleButtonNamesStayShort() {
        assertEquals("English", dev.sourovstore.moviehouse.tv.player.shortTrack("English", "en"))
        assertEquals("English", dev.sourovstore.moviehouse.tv.player.shortTrack("Hey.Sinamika.2022.720p.WEBRip.x264.AAC-[YTS.MX]", "en"))
        assertEquals("On", dev.sourovstore.moviehouse.tv.player.shortTrack("Hey.Sinamika.2022.720p.WEBRip.x264.AAC-[YTS.MX]", ""))
        assertEquals("On", dev.sourovstore.moviehouse.tv.player.shortTrack("", "und"))
        assertEquals("French", dev.sourovstore.moviehouse.tv.player.shortTrack("", "fr"))
        assertEquals("English", dev.sourovstore.moviehouse.tv.player.shortTrack("Some.Movie.2022.1080p.WEB", "english"))
    }

    /** Search keyboard (v1.2): a-z then 1-9,0, six across; spaces and deletes behave. */
    @Test fun searchKeyboardRules() {
        val k = dev.sourovstore.moviehouse.tv.ui.SearchKeys
        assertEquals(36, k.LETTERS.size)
        assertEquals("abcdef", k.LETTERS.take(6).joinToString(""))
        assertEquals("567890", k.LETTERS.takeLast(6).joinToString(""))
        assertEquals("", k.space(""))
        assertEquals("ab ", k.space("ab"))
        assertEquals("ab ", k.space("ab "))
        assertEquals("a", k.delete("ab"))
        assertEquals("", k.delete(""))
        assertEquals(80, k.type("x".repeat(80), 'y').length)
        assertEquals('k', k.charOf('K'.code))
        assertEquals('7', k.charOf('7'.code))
        assertEquals(' ', k.charOf(' '.code))
        assertEquals(null, k.charOf(0))
        assertEquals(null, k.charOf('\n'.code))
        assertEquals("spider", k.shown("spider"))
        assertEquals(24, k.shown("a".repeat(40)).length)
        assertTrue(k.shown("a".repeat(40)).startsWith("\u2026"))
        val sug = listOf("hindi", "xxx sex videos hindi", "Sex anime hindi", "romantic movies hindi")
        assertEquals(listOf("romantic movies hindi"), k.suggestionsFor(sug, "hindi", adultOk = false))
        assertEquals(3, k.suggestionsFor(sug, "hindi", adultOk = true).size)
        // v1.2.1: up to eight, trimmed, no repeats (any case), never the typed words themselves.
        val many = (1..12).map { "spider $it" } + listOf("Spider 1", " spider ", "")
        val out = k.suggestionsFor(many, "spider", adultOk = false)
        assertEquals(k.SUGGESTIONS, out.size)
        assertEquals(out.map { it.lowercase() }.distinct(), out.map { it.lowercase() })
        assertTrue(out.none { it.isBlank() || it.equals("spider", true) })
        // One title in several spellings shows once, in its properly written form.
        val dup = listOf("spider-man brand new day", "Spider-Man: Brand New Day", "Spider", "spider man", "Spider-Man")
        assertEquals(listOf("Spider-Man: Brand New Day", "Spider-Man"), k.suggestionsFor(dup, "spider", adultOk = false))
    }

    @Test fun tvProfilesUseTheSharedStoreAndKidsHidesAdult() {
        // TV parity (2026-12-11): the profile store starts before Settings,
        // so the active profile decides the data scope from the first frame;
        // Main is the default, so a TV that never switches runs as released.
        val app = File("src/main/java/dev/sourovstore/moviehouse/tv/TvApp.kt").readText()
        assertTrue(app.indexOf("ProfileStore.init(this)") in 0 until app.indexOf("Settings.init(this)"))
        val pane = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/TvProfiles.kt").readText()
        // The phone's entry rules, on the shared store: PIN before a locked
        // or Private profile, Private activation, Guest wiping on exit.
        assertTrue(pane.contains("ProfileStore.needsPin(profile)"))
        assertTrue(pane.contains("ProfileStore.verifyPin(profile.id, pin)"))
        assertTrue(pane.contains("ProfileStore.activatePrivate(pin)"))
        assertTrue(pane.contains("MyList.wipeProfile(scope)"))
        assertTrue(pane.contains("Settings.wipeProfileHistory(scope)"))
        assertTrue(pane.contains("Settings.loadProfilePrefs()"))
        // Kids forces Family Mode on in the rules the catalogue obeys, not
        // only in the phone's screens.
        val settings = File("../core/src/main/java/dev/sourovstore/moviehouse/data/Settings.kt").readText()
        assertTrue(settings.contains("fun blocked(adult: Boolean) = familyModeEffective && adult"))
        assertTrue(settings.contains("fun adultOnHome(): Boolean = !familyModeEffective"))
        assertTrue(settings.contains("familyModeEffective && (adult || mature || unrated)"))
    }

    @Test fun tvProfilesCanBeCreatedEditedAndDeletedUnderThePhoneRules() {
        // TV profile manage (2026-12-11): create/rename/recolour/delete and
        // PIN changes on the shared store, under the phone's rules.
        val pane = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/TvProfiles.kt").readText()
        // Creation is offered only under the same five-custom limit, and a
        // refused creation is said plainly instead of closing silently.
        assertTrue(pane.contains("if (ProfileStore.canCreateCustom())"))
        assertTrue(pane.contains("val created = ProfileStore.createCustom(name, colour, \"person\")"))
        assertTrue(pane.contains("if (created == null)"))
        // Editing goes through the store's update; only a deletable
        // (custom) profile is ever offered Delete, and deleting wipes its
        // scoped list and history on this TV.
        assertTrue(pane.contains("ProfileStore.update(profile.id, name, colour, null)"))
        assertTrue(pane.contains("onDelete = if (profile.deletable)"))
        assertTrue(pane.contains("val deleted = ProfileStore.delete(profile.id)"))
        // PIN changes prove the account password first (Netflix's rule):
        // both the set-PIN route and clearing a PIN sit behind the gate,
        // and the gate checks the password with the account itself.
        assertTrue(pane.indexOf("passwordGate = {") in 0 until pane.indexOf("setPinFor = profile"))
        assertTrue(pane.indexOf("passwordGate = {") in 0 until pane.indexOf("ProfileStore.clearPin(profile.id)"))
        assertTrue(pane.contains("Account.passwordLogin(mail, password)"))
        assertTrue(pane.contains("ProfileStore.setPin(profile.id, pin)"))
        // Private keeps one PIN route: an unactivated Private profile is
        // not offered the editor's set-PIN (activation sets its first PIN),
        // and its PIN can never be removed from the editor.
        assertTrue(pane.contains("profile.kind == ProfileKind.PRIVATE && !ProfileStore.privateActivated"))
        assertTrue(pane.contains("profile.locked && profile.kind != ProfileKind.PRIVATE"))
    }

    @Test fun tvDailyLimitIsSetAndKeptUnderThePhoneRules() {
        // TV daily watch limit (2026-12-11): setting it and enforcing it
        // land together, on the shared store, under the phone's rules.
        val pane = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/TvProfiles.kt").readText()
        val limit = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/TvDailyLimit.kt").readText()
        val activity = File("src/main/java/dev/sourovstore/moviehouse/tv/TvActivity.kt").readText()
        // The editor offers the phone's choices and saves through the store;
        // a new profile's limit is set on creation.
        assertTrue(limit.contains("listOf(0, 30, 60, 120, 180)"))
        assertTrue(pane.contains("DailyLimitChoices.forEach"))
        assertTrue(pane.contains("if (limit > 0) ProfileStore.setDailyLimit(created.id, limit)"))
        // Changing an existing limit proves the account password first,
        // like a PIN change: the gate opens before the limit is written.
        assertTrue(pane.contains("if (limit != profile.dailyLimitMinutes)"))
        assertTrue(
            pane.indexOf("if (limit != profile.dailyLimitMinutes)") in
                0 until pane.indexOf("ProfileStore.setDailyLimit(profile.id, limit)"),
        )
        // Enforcement: minutes count only while a player actually plays,
        // the limit pauses playback behind the overlay, and Settings is
        // exempt so switching profile is never fought by the overlay.
        assertTrue(activity.contains("if (profile.dailyLimitMinutes > 0 && TvDailyLimit.playing)"))
        assertTrue(activity.contains("ProfileStore.addWatchSeconds(profile.id, 30)"))
        assertTrue(activity.contains("TvDailyLimit.pauseForLimit()"))
        assertTrue(activity.contains("TvDailyLimitOverlay(onSwitchProfile = {"))
        assertTrue(activity.contains("TvProfilesDoor.openProfiles = true"))
        // All three TV players report playing and honour the pause signal,
        // remembering the count they opened with.
        for (player in listOf(
            "src/main/java/dev/sourovstore/moviehouse/tv/player/PlayerScreen.kt",
            "src/main/java/dev/sourovstore/moviehouse/tv/player/TvLiveScreen.kt",
            "src/main/java/dev/sourovstore/moviehouse/tv/ui/ClipsScreen.kt",
        )) {
            val text = File(player).readText()
            assertTrue(player, text.contains("TvDailyLimit.playing ="))
            assertTrue(player, text.contains("val limitSignalAtOpen = remember { TvDailyLimit.pauseSignal }"))
            assertTrue(player, text.contains("TvDailyLimit.pauseSignal > limitSignalAtOpen"))
        }
        // The overlay's button lands on Settings > Profiles, and Back
        // cannot dismiss the overlay.
        val settings = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/SettingsScreen.kt").readText()
        assertTrue(settings.contains("if (TvProfilesDoor.openProfiles) Pane.PROFILES else Pane.ACCOUNT"))
        assertTrue(activity.contains("switching profile is the only way on"))
    }
}
