package dev.sourovstore.moviehouse.search

import dev.sourovstore.moviehouse.data.Card
import org.junit.Assert.assertEquals
import org.junit.Test

/** LibMerge: each work once across MovieBox and the MovieHouse Library; another language is another thing to watch. */
class LibMergeTest {
    private fun mb(title: String, year: String?, lang: String?, type: String = "movie") =
        Card(id = -1, type = type, title = title, year = year, source = "moviebox", mbId = "s" + title.hashCode(), mbLang = lang)
    private fun lib(title: String, year: String?, lang: String?, type: String = "movie", id: Int = 2_000_000_001) =
        Card(id = id, type = type, title = title, year = year, source = "lib", mbLang = lang, corner = lang)

    @Test fun aLibraryOnlyTitleIsKept() {
        val l = lib("Nilar Baba", "2011", "Bengali")
        assertEquals(listOf(l), LibMerge.keep(listOf(l), listOf(mb("Oppenheimer", "2023", "en"))))
    }

    @Test fun theSameWorkInALanguageMovieBoxCoversIsDropped() {
        val l = lib("The Man from Toronto", "2022", "Hindi-English")
        val m = listOf(mb("The Man from Toronto", "2022", "en"), mb("The Man from Toronto [Hindi]", "2022", "hi"))
        assertEquals(emptyList<Card>(), LibMerge.keep(listOf(l), m))
    }

    @Test fun aBengaliDubIsKeptBesideTheOriginal() {
        val l = lib("The Man from Toronto", "2022", "Bengali")
        val m = listOf(mb("The Man from Toronto", "2022", "en"))
        assertEquals(listOf(l), LibMerge.keep(listOf(l), m))
    }

    @Test fun aLanguageMovieBoxLacksIsKept() {
        val l = lib("Pushpa 2", "2024", "Hindi")
        assertEquals(listOf(l), LibMerge.keep(listOf(l), listOf(mb("Pushpa 2", "2024", "te"))))
    }

    @Test fun anUnlabelledMovieBoxCopyIsTheOriginal() {
        val hindi = lib("Jawan", "2023", "Hindi")
        val bangla = lib("Jawan", "2023", "Bangla Dubbed", id = 2_000_000_002)
        val m = listOf(mb("Jawan", "2023", null))
        assertEquals(listOf(bangla), LibMerge.keep(listOf(hindi, bangla), m))
    }

    @Test fun yearsApartOrAnotherKindAreDifferentWorks() {
        val l = lib("Dune", "1984", "English")
        assertEquals(listOf(l), LibMerge.keep(listOf(l), listOf(mb("Dune", "2021", "en"))))
        val s = lib("Dune", "2021", "English", type = "tv")
        assertEquals(listOf(s), LibMerge.keep(listOf(s), listOf(mb("Dune", "2021", "en"))))
    }

    @Test fun aComingSoonMovieBoxRowNeverHidesAPlayableLibraryCopy() {
        val l = lib("Gopal Bhar", "2015", "Bengali", type = "tv")
        val m = listOf(mb("Gopal bhar", "2015", "bn", type = "tv").copy(comingSoon = true))
        assertEquals(listOf(l), LibMerge.keep(listOf(l), m))
    }

    @Test fun theOtherNameMatchesToo() {
        // "Nilar Baba" is MovieBox's "Deiva Thirumagal [Bengali]" (checked live 2026-10-12)
        val l = lib("Nilar Baba", "2011", "Bengali Dubbed").copy(aka = "Deiva Thirumagal")
        val m = listOf(mb("Deiva Thirumagal", "2011", "ta"), mb("Deiva Thirumagal [Bengali]", "2011", "ta"))
        assertEquals(emptyList<Card>(), LibMerge.keep(listOf(l), m))
        // typed as "nilar baba", MovieBox finds nothing of that name, so the Library copy is the answer
        assertEquals(listOf(l), LibMerge.keep(listOf(l), listOf(mb("Nilambari", "2011", "ta"))))
    }

    @Test fun aLibraryCopyThatNamesNoLanguageIsTreatedAsTheSame() {
        val l = lib("Dune", "2021", null)
        assertEquals(emptyList<Card>(), LibMerge.keep(listOf(l), listOf(mb("Dune", "2021", "en"))))
    }
}
