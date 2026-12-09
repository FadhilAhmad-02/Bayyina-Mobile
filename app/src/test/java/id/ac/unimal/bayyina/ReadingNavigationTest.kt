package id.ac.unimal.bayyina

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.Bundle
import android.app.AlertDialog
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Spinner
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.*
import org.mockito.Mockito.*
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Local API fixtures: these tests never call the user's backend. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h851dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadingNavigationTest {
    private fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
    private fun text(a: MainActivity, label: String) = views(a.window.decorView).filterIsInstance<TextView>().firstOrNull { it.text.toString() == label }
    private fun named(a: MainActivity, label: String) = views(a.window.decorView).first { it.contentDescription?.toString() == label }
    private fun calls(api: ApiClient, path: String) = mockingDetails(api).invocations.filter { it.method.name == "call" && it.arguments[0] == path }
    private fun set(a: MainActivity, key: String, value: Any) { MainActivity::class.java.getDeclaredField(key).apply { isAccessible = true }.set(a, value) }
    private fun show(a: MainActivity, page: String) { set(a, "page", page); MainActivity::class.java.getDeclaredMethod("render").apply { isAccessible = true }.invoke(a) }
    private fun await(a: MainActivity, label: String) {
        repeat(250) { shadowOf(Looper.getMainLooper()).idle(); if (text(a, label) != null) return; Thread.sleep(20) }
        fail("Missing screen text: $label")
    }
    private fun fixture(a: MainActivity, guest: Boolean = false): ApiClient {
        a.getPreferences(Context.MODE_PRIVATE).edit().clear().commit()
        val session = mock(SessionStore::class.java)
        val token = java.util.concurrent.atomic.AtomicReference(if (guest) "" else "test-token")
        `when`(session.token).thenAnswer { token.get() }
        doAnswer { call -> token.set(call.arguments[0] as String); null }.`when`(session).token = anyString()
        doAnswer { token.set(""); null }.`when`(session).clear()
        `when`(session.baseUrl).thenReturn("local://bayyina")
        val api = mock(ApiClient::class.java)
        `when`(api.call(anyString(), anyString(), nullable(JSONObject::class.java), anyString(), anyString())).thenAnswer { call ->
            when (val path = call.arguments[0] as String) {
                "login", "register" -> JSONObject("""{"data":{"token":"new-token","user":{"id":42,"name":"Sahabat Bayyina","email":"fixture@example.com"}}}""")
                "surahs/1/ayahs/1/audio" -> JSONObject("""{"data":{"url":"https://example.com/1.mp3"}}""")
                "surahs" -> resource("surahs.json")
                "surahs/1" -> resource("surah-1.json")
                "books" -> JSONObject("""{"data":[{"id":"bukhari","name":"Bukhari","available":6638}]}""")
                "playlists" -> JSONObject("""{"data":[]}""")
                else -> if (path.startsWith("prayers?")) JSONObject("""{"data":{"date":{"readable":"27 Nov 2026"},"timings":{"Dhuhr":"12:24"}}}""") else error("Unexpected API request $path")
            }
        }
        set(a, "session", session); set(a, "api", api); set(a, "user", if (guest) JSONObject() else JSONObject("""{"id":42,"name":"Sahabat Bayyina","email":"fixture@example.com"}"""))
        return api
    }
    private fun resource(name: String) = JSONObject(javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader().use { it.readText() })
    private fun screenshot(a: MainActivity, name: String) {
        val view = a.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
        val width = (393 * a.resources.displayMetrics.density).toInt(); val height = (800 * a.resources.displayMetrics.density).toInt()
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)); view.layout(0,0,width,height)
        val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888); view.draw(Canvas(bitmap))
        val dir=File("build/reports/ui").apply { mkdirs() }; File(dir,"$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }; bitmap.recycle()
    }
    @Test fun searchReaderActionsAndLastOpenedSurahStayConnected() {
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") }); val a=controller.get(); fixture(a)
        try {
            show(a,"home"); await(a,"12:24"); screenshot(a,"01-beranda")
            named(a,"Qur’an").performClick(); await(a,"Al-Faatiha"); screenshot(a,"02-alquran")
            val search=views(a.window.decorView).filterIsInstance<EditText>().single(); search.setText("2")
            assertNull(text(a,"Al-Faatiha")); assertNotNull(text(a,"Al-Baqara"))
            search.setText("not-found"); assertNotNull(text(a,"Surah tidak ditemukan."))
            search.setText("1"); (text(a,"Al-Faatiha")!!.parent.parent as View).performClick(); await(a,"Bacaan & audio")
            assertTrue(named(a,"Qur’an").isSelected); assertNotNull(named(a,"Dengarkan Surah 1:1")); screenshot(a,"03-baca-ayat")
            named(a,"Bagikan Surah 1:1").performClick()
            val chooser = shadowOf(a).nextStartedActivity
            assertEquals(android.content.Intent.ACTION_CHOOSER, chooser.action)
            @Suppress("DEPRECATION") val shared = chooser.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)
            assertTrue(shared!!.getStringExtra(android.content.Intent.EXTRA_TEXT)!!.contains("Surah 1:1"))
            named(a,"Tambah Surah 1:1 ke playlist").performClick()
            repeat(30) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
            assertNotNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog())
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().dismiss()
            named(a,"Beranda").performClick(); await(a,"Al-Faatiha")
            named(a,"Terakhir").performClick(); await(a,"Bacaan & audio"); assertNotNull(text(a,"Al-Faatiha"))
            named(a,"Hadits").performClick(); await(a,"Bukhari"); screenshot(a,"04-hadits")
        } finally { controller.pause().stop().destroy() }
    }
    @Test fun guestCanReadAndShareButAudioRequiresAccount() {
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") }); val a=controller.get(); val api=fixture(a, guest=true)
        try {
            show(a,"surah:1"); await(a,"Bacaan & audio")
            assertNotNull(text(a,"Al-Faatiha"))
            named(a,"Dengarkan Surah 1:1").performClick()
            val dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            assertTrue(dialog.isShowing)
            assertTrue(calls(api, "surahs/1/ayahs/1/audio").isEmpty())
            assertNull(MainActivity::class.java.getDeclaredField("audioPlayer").apply { isAccessible=true }.get(a))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(text(a,"Bacaan & audio"))
            named(a,"Bagikan Surah 1:1").performClick()
            assertEquals(android.content.Intent.ACTION_CHOOSER, shadowOf(a).nextStartedActivity.action)
            named(a,"Simpan bookmark").performClick()
            assertTrue(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().isShowing)
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().dismiss()
            assertTrue(calls(api, "bookmarks").isEmpty())
            named(a,"Dengarkan Surah 1:1").performClick()
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull(text(a,"Assalamu’alaikum")); a.onBackPressed(); await(a,"Bacaan & audio")
            val saved = Bundle(); controller.saveInstanceState(saved); assertNull(saved.getString("authReturnPage"))
        } finally { controller.pause().stop().destroy() }
    }
    @Test fun loginAndRegistrationReturnToGuestSurahThenUnlockAudio() {
        for (register in listOf(false, true)) {
            val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") }); val a=controller.get(); val api=fixture(a, guest=true)
            try {
                show(a,"surah:1"); await(a,"Bacaan & audio"); named(a,"Dengarkan Surah 1:1").performClick()
                val dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
                dialog.getButton(if(register) AlertDialog.BUTTON_NEUTRAL else AlertDialog.BUTTON_POSITIVE).performClick()
                shadowOf(Looper.getMainLooper()).idle()
                val saved=Bundle(); controller.saveInstanceState(saved)
                assertEquals("surah:1", saved.getString("authReturnPage"))
                val fields=views(a.window.decorView).filterIsInstance<EditText>()
                fields.forEach { edit -> edit.setText(when(edit.hint.toString()) { "Email" -> "fixture@example.com"; "Nama lengkap" -> "Sahabat Bayyina"; else -> "Password123!" }) }
                text(a,if(register) "Daftar" else "Masuk")!!.performClick(); await(a,"Bacaan & audio")
                assertNotNull(text(a,"Al-Faatiha")); assertTrue(named(a,"Qur’an").isSelected)
                named(a,"Dengarkan Surah 1:1").performClick()
                repeat(30) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
                val audioCall = calls(api, "surahs/1/ayahs/1/audio").single()
                assertEquals("GET", audioCall.arguments[1]); assertEquals("new-token", audioCall.arguments[4])
            } finally { controller.pause().stop().destroy() }
        }
    }
    @Test fun slowPrayerSummaryDoesNotBlockOpeningQuran() {
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") }); val a=controller.get(); val api=fixture(a)
        val started=java.util.concurrent.CountDownLatch(1); val release=java.util.concurrent.CountDownLatch(1)
        doAnswer {
            started.countDown()
            val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(10)
            while (release.count > 0 && System.nanoTime() < deadline) {
                try { release.await(100, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { }
            }
            JSONObject("""{"data":{}}""")
        }.`when`(api).call(startsWith("prayers?"), anyString(), nullable(JSONObject::class.java), anyString(), anyString())
        try {
            show(a,"home"); assertTrue(started.await(2, java.util.concurrent.TimeUnit.SECONDS))
            named(a,"Qur’an").performClick(); await(a,"Al-Faatiha")
            assertNotNull(text(a,"Al-Baqara")); assertTrue(named(a,"Qur’an").isSelected)
        } finally { release.countDown(); controller.pause().stop().destroy() }
    }
    @Test fun audioPickerValidatesRangeAndOffersAllSurahs() {
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") })
        val a=controller.get(); fixture(a)
        try {
            show(a,"audio:1"); await(a,"Putar pilihan")
            val pickers=views(a.window.decorView).filterIsInstance<Spinner>()
            assertEquals(4,pickers.size)
            assertEquals(resource("surahs.json").getJSONArray("data").length(),pickers[0].count)
            assertEquals(7,pickers[2].count)
            pickers[1].setSelection(1); shadowOf(Looper.getMainLooper()).idle()
            pickers[2].setSelection(5); pickers[3].setSelection(2); shadowOf(Looper.getMainLooper()).idle()
            text(a,"Putar pilihan")!!.performClick()
            assertNotNull(text(a,"Ayat akhir harus sama atau lebih besar dari ayat awal."))
            assertNull(MainActivity::class.java.getDeclaredField("audioPlayer").apply { isAccessible=true }.get(a))
            pickers[0].setSelection(1); shadowOf(Looper.getMainLooper()).idle()
            assertEquals(286,pickers[2].count); assertEquals(285,pickers[3].selectedItemPosition)
            screenshot(a,"05-pilihan-audio")
        } finally { controller.pause().stop().destroy() }
    }
    @Test fun chosenRangeReachesPlayerPanelAndBackgroundPausesIt() {
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(60_000,0) }
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") })
        val a=controller.get(); val api=fixture(a)
        val directory=File(a.cacheDir,"quran-audio").apply { mkdirs() }
        for (verse in 3..4) {
            File(directory,"alafasy-1-$verse.mp3").writeBytes("ID3".toByteArray()+ByteArray(256))
            doReturn(JSONObject("""{"data":{"url":"https://example.com/$verse.mp3"}}"""))
                .`when`(api).call(startsWith("surahs/1/ayahs/$verse/audio"),anyString(),nullable(JSONObject::class.java),anyString(),anyString())
        }
        try {
            show(a,"audio:1"); await(a,"Putar pilihan")
            val pickers=views(a.window.decorView).filterIsInstance<Spinner>()
            pickers[1].setSelection(1); shadowOf(Looper.getMainLooper()).idle()
            pickers[2].setSelection(2); pickers[3].setSelection(3); shadowOf(Looper.getMainLooper()).idle()
            text(a,"Putar pilihan")!!.performClick()
            await(a,"Memutar Al-Faatiha · ayat 3\n1 dari 2 ayat")
            assertTrue(calls(api,"surahs/1/ayahs/1/audio").isEmpty())
            screenshot(a,"06-panel-audio")
            text(a,"Jeda")!!.performClick(); assertNotNull(text(a,"Lanjut"))
            text(a,"Lanjut")!!.performClick(); assertNotNull(text(a,"Jeda"))
            named(a,"Ayat berikutnya").performClick(); await(a,"Memutar Al-Faatiha · ayat 4\n2 dari 2 ayat")
            assertFalse(named(a,"Ayat berikutnya").isEnabled)
            controller.pause().stop(); assertNotNull(text(a,"Lanjut"))
            controller.start().resume(); text(a,"Lanjut")!!.performClick(); assertNotNull(text(a,"Jeda"))
            text(a,"Stop")!!.performClick()
            assertEquals(View.GONE,(MainActivity::class.java.getDeclaredField("audioPanel").apply {isAccessible=true}.get(a) as View).visibility)
        } finally { controller.pause().stop().destroy() }
    }
    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun loginStillHasAccessibleActionsOnSmallDisplay() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") }); val a=controller.get()
        try {
            assertNotNull(text(a,"Masuk")); text(a,"Belum punya akun? Daftar")!!.performClick()
            assertNotNull(text(a,"Buat akun Bayyina")); assertNotNull(text(a,"Daftar"))
            val root=a.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            root.measure(View.MeasureSpec.makeMeasureSpec(640,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(1280,View.MeasureSpec.EXACTLY)); root.layout(0,0,640,1280)
            val submit=text(a,"Daftar")!!
            assertTrue(submit.width > 0 && submit.width <= 640)
            assertTrue(submit.height >= (48*a.resources.displayMetrics.density).toInt())
        } finally { controller.pause().stop().destroy() }
    }
    @Test fun verseButtonTogglesPauseAndResumeAndPrayerPageLoadsLhokseumawe() {
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(60_000,0) }
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page","login") })
        val a=controller.get(); val api=fixture(a)
        val directory=File(a.cacheDir,"quran-audio").apply {mkdirs()}
        File(directory,"alafasy-1-1.mp3").writeBytes("ID3".toByteArray()+ByteArray(256))
        try {
            show(a,"surah:1"); await(a,"Bacaan & audio")
            assertNotNull(text(a,"Tambah surah ke playlist"))
            named(a,"Dengarkan Surah 1:1").performClick()
            await(a,"Memutar Surah 1 · ayat 1")
            named(a,"Jeda Surah 1:1").performClick()
            assertNotNull(named(a,"Dengarkan Surah 1:1"))
            named(a,"Dengarkan Surah 1:1").performClick()
            assertNotNull(named(a,"Jeda Surah 1:1"))
            show(a,"prayers"); await(a,"27 Nov 2026")
            assertTrue(calls(api,"prayers?city=Lhokseumawe").isNotEmpty())
            assertFalse(views(a.window.decorView).filterIsInstance<EditText>().single().isEnabled)
        } finally {controller.pause().stop().destroy()}
    }
}
