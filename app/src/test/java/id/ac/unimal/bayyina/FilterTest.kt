package id.ac.unimal.bayyina

import id.ac.unimal.bayyina.data.content.Surah
import id.ac.unimal.bayyina.data.local.Playlist
import id.ac.unimal.bayyina.data.local.PlaylistWithCount
import id.ac.unimal.bayyina.ui.collection.CollectionViewModel
import id.ac.unimal.bayyina.ui.collection.SortOrder
import id.ac.unimal.bayyina.ui.quran.SurahListViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterTest {
    private val surahs = listOf(
        Surah(1, "Al-Faatiha", "الفاتحة", "The Opening", 7),
        Surah(2, "Al-Baqara", "البقرة", "The Cow", 286),
        Surah(112, "Al-Ikhlaas", "الإخلاص", "Sincerity", 4)
    )

    @Test fun surahSearchIgnoresPunctuationAndMatchesNumberOrMeaning() {
        assertEquals(listOf(1), SurahListViewModel.filter(surahs, "alfaatiha").map { it.number })
        assertEquals(listOf(2), SurahListViewModel.filter(surahs, "2").map { it.number })
        assertEquals(listOf(2), SurahListViewModel.filter(surahs, "cow").map { it.number })
        assertEquals(3, SurahListViewModel.filter(surahs, "  ").size)
        assertTrue(SurahListViewModel.filter(surahs, "yasin").isEmpty())
    }

    private fun playlist(id: Long, name: String, category: String, target: Long, updated: Long) =
        PlaylistWithCount(Playlist(id, "uid", name, "deskripsi $name", category, target, 0L, updated), 0)

    @Test fun playlistFilterByCategoryQueryAndSort() {
        val list = listOf(
            playlist(1, "Juz Amma", "HAFALAN", 300, 10),
            playlist(2, "Kajian Subuh", "KAJIAN", 100, 30),
            playlist(3, "Al-Mulk", "HAFALAN", 200, 20)
        )
        assertEquals(listOf(3L, 1L), CollectionViewModel.filter(list, "", "HAFALAN", SortOrder.UPDATED).map { it.playlist.id })
        assertEquals(listOf(3L, 1L), CollectionViewModel.filter(list, "", "HAFALAN", SortOrder.NAME).map { it.playlist.id })
        assertEquals(listOf(2L, 3L, 1L), CollectionViewModel.filter(list, "", null, SortOrder.TARGET).map { it.playlist.id })
        assertEquals(listOf(2L), CollectionViewModel.filter(list, "subuh", null, SortOrder.UPDATED).map { it.playlist.id })
        assertTrue(CollectionViewModel.filter(list, "subuh", "HAFALAN", SortOrder.UPDATED).isEmpty())
    }
}
