package id.ac.unimal.bayyina

import android.content.Context
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class LocalDataTest {
    private lateinit var session: SessionStore
    private lateinit var api: ApiClient
    private fun obj(vararg pairs: Pair<String, Any>) = JSONObject().apply { pairs.forEach { put(it.first, it.second) } }
    @Before fun setup() {
        val c = RuntimeEnvironment.getApplication()
        c.deleteDatabase("profiles-v1.sqlite")
        c.getSharedPreferences("local_session_v1", Context.MODE_PRIVATE).edit().clear().commit()
        session = SessionStore(c); api = ApiClient(session)
    }
    private fun register(email: String = "local@example.com") = api.call("register", "POST", obj("email" to email, "name" to "Fadhil", "password" to "local12345", "password_confirmation" to "local12345")).getJSONObject("data")
    private fun error(code: Int, action: () -> Unit) {
        try { action(); fail("Expected ApiError $code") } catch (e: ApiError) { assertEquals(code, e.status) }
    }
    @Test fun bundledReadingWorksWithoutSessionAndHidesAudio() {
        assertEquals(114, api.call("surahs").getJSONArray("data").length())
        var total = 0
        for (s in 1..114) {
            val verses = api.call("surahs/$s").getJSONObject("data").getJSONArray("ayahs")
            total += verses.length()
            assertFalse(verses.getJSONObject(0).has("audio"))
            assertTrue(verses.getJSONObject(0).getBoolean("audio_available"))
        }
        assertEquals(6236, total)
        val books = api.call("books").getJSONArray("data")
        assertEquals(9, books.length())
        var hadiths = 0
        for (i in 0 until books.length()) {
            val book = books.getJSONObject(i); hadiths += book.getInt("available")
            val first = api.call("books/${book.getString("id")}?page=1").getJSONObject("data")
            assertEquals(20, first.getJSONArray("hadiths").length())
            assertTrue(first.getBoolean("has_more"))
        }
        assertEquals(38102, hadiths)
        error(401) { api.call("surahs/1/ayahs/1/audio") }
    }
    @Test fun profilePersistsAndAudioRequiresAnActiveLocalSession() {
        register()
        val oldToken = session.token
        assertTrue(api.call("surahs/1/ayahs/1/audio").getJSONObject("data").getString("url").startsWith("https://"))
        val recreated = ApiClient(SessionStore(RuntimeEnvironment.getApplication()))
        assertEquals("Fadhil", recreated.call("me").getJSONObject("data").getString("name"))
        api.call("me", "PUT", obj("name" to "Fadhil Ahmad"))
        assertEquals("Fadhil Ahmad", recreated.call("me").getJSONObject("data").getString("name"))
        api.call("logout", "POST")
        error(401) { api.call("me", authToken = oldToken) }
        error(422) { api.call("login", "POST", obj("email" to "local@example.com", "password" to "wrong")) }
        api.call("login", "POST", obj("email" to "local@example.com", "password" to "local12345"))
        assertNotEquals(oldToken, session.token)
        error(422) { register() }
    }
    @Test fun audioSourcesUseCorrectGlobalAndSurahAyahNumbers() {
        register()
        val verse = api.call("surahs/2/ayahs/255/audio").getJSONObject("data")
        assertTrue(verse.getString("url").endsWith("/262.mp3"))
        assertEquals("https://everyayah.com/data/Alafasy_128kbps/002255.mp3", verse.getString("fallback_url"))
        val last = api.call("surahs/114/ayahs/6/audio").getJSONObject("data")
        assertTrue(last.getString("url").endsWith("/6236.mp3"))
        assertTrue(last.getString("fallback_url").endsWith("/114006.mp3"))
        error(404) { api.call("surahs/1/ayahs/8/audio") }
        api.call("logout", "POST")
        error(401) { api.call("surahs/2/ayahs/255/audio") }
    }
    @Test fun collectionsAreDeduplicatedAndIsolatedBetweenProfiles() {
        register()
        api.call("bookmarks", "POST", obj("number" to 1)); api.call("bookmarks", "POST", obj("number" to 1))
        assertEquals(1, api.call("bookmarks").getJSONArray("data").length())
        val id = api.call("playlists", "POST", obj("name_playlist" to "Favorit")).getJSONObject("data").getInt("playlist_id")
        repeat(2) { api.call("playlists/$id/items", "POST", obj("type" to "ayat", "reference" to "Surah 1:1")) }
        api.call("playlists/$id/items", "POST", obj("type" to "hadist", "reference" to "bukhari:1"))
        val items = api.call("playlists/$id").getJSONObject("data").getJSONArray("items")
        assertEquals(2, items.length()); assertTrue(items.getJSONObject(0).getString("content").isNotBlank())
        register("second@example.com")
        assertEquals(0, api.call("bookmarks").getJSONArray("data").length())
        error(404) { api.call("playlists/$id", "DELETE") }
        api.call("login", "POST", obj("email" to "local@example.com", "password" to "local12345"))
        api.call("playlists/$id/items/${items.getJSONObject(0).getInt("id")}", "DELETE")
        assertEquals(1, api.call("playlists/$id").getJSONObject("data").getJSONArray("items").length())
        api.call("playlists/$id", "DELETE")
        assertEquals(0, api.call("playlists").getJSONArray("data").length())
    }
    @Test fun quizCanOnlyBeAnsweredOnceAndRecommendationsWorkOffline() {
        register()
        val q = api.call("quiz").getJSONObject("data")
        assertEquals(4, q.getJSONArray("choices").length())
        assertFalse(q.has("answer"))
        error(422) { api.call("quiz/answer", "POST", obj("quiz_id" to q.getString("id"), "choice_id" to -1)) }
        val answer = obj("quiz_id" to q.getString("id"), "choice_id" to q.getJSONArray("choices").getJSONObject(0).getInt("id"))
        val result = api.call("quiz/answer", "POST", answer).getJSONObject("data")
        assertEquals(if (result.getBoolean("correct")) 5 else 0, result.getInt("points"))
        error(404) { api.call("quiz/answer", "POST", answer) }
        assertEquals(result.getInt("points"), api.call("me").getJSONObject("data").getInt("points"))
        for (emotion in listOf("anger", "contempt", "disgust", "fear", "happy", "neutral", "sad", "surprise")) {
            assertTrue(api.call("recommendation", "POST", obj("emotion" to emotion)).getString("recommendation").length > 30)
        }
    }
    @Test fun wholeSurahCanBeSavedWithoutCopyingAllVerses() {
        register()
        val id=api.call("playlists", "POST", obj("name_playlist" to "Surah favorit")).getJSONObject("data").getInt("playlist_id")
        repeat(2) { api.call("playlists/$id/items", "POST", obj("type" to "surah", "reference" to "Surah 1")) }
        val items=api.call("playlists/$id").getJSONObject("data").getJSONArray("items")
        assertEquals(1,items.length()); assertEquals("surah",items.getJSONObject(0).getString("type"))
        assertTrue(items.getJSONObject(0).getString("content").contains("7 ayat"))
    }
}
