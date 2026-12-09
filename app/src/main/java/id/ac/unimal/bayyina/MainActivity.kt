package id.ac.unimal.bayyina

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.concurrent.Executors

/** Native Android screens. Content and profiles are stored on the device. */
class MainActivity : Activity() {
    private lateinit var session: SessionStore
    private lateinit var api: ApiClient
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private val worker = Executors.newSingleThreadExecutor()
    private val homeWorker = Executors.newSingleThreadExecutor()
    private var homeSummary: java.util.concurrent.Future<*>? = null
    private var page = "home"
    private var authReturnPage: String? = null
    private val history = mutableListOf<String>()
    private var generation = 0
    private var busy = false
    private var user = JSONObject()
    private var audioPlayer: QuranAudioPlayer? = null
    private val audioFiles by lazy { AudioFileStore(java.io.File(cacheDir, "quran-audio")) }
    private val verseButtons = mutableMapOf<Pair<Int, Int>, ImageButton>()
    private var chosenPlayButton: Button? = null
    private var chosenKey: (() -> Triple<Int, Int, Int>)? = null
    private var activeKey: Triple<Int, Int, Int>? = null
    private var fullPlayButton: Button? = null
    private var playingVerse: Pair<Int, Int>? = null
    private var audioToken = ""
    private var audioPanel: LinearLayout? = null
    private var audioLabel: TextView? = null
    private var audioToggle: Button? = null
    private var audioPrevious: Button? = null
    private var audioNext: Button? = null
    private var engine: EmotionEngine? = null
    private var emotionOutput: TextView? = null
    private var photoPreview: ImageView? = null
    private var emotionReady = false
    private var lastEmotion: String? = null
    private val green = Color.rgb(35, 117, 99)
    private val ink = Color.rgb(20, 47, 40)
    private val muted = Color.rgb(101, 116, 108)
    private val paper = Color.rgb(248, 250, 247)
    private val mint = Color.rgb(234, 244, 237)
    private val gold = Color.rgb(185, 144, 83)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        session = SessionStore(this)
        api = ApiClient(session)
        page = savedInstanceState?.getString("page") ?: if (session.token.isEmpty()) "surahs" else "home"
        authReturnPage = savedInstanceState?.getString("authReturnPage")
        savedInstanceState?.getStringArrayList("history")?.let { history.addAll(it) }
        user = runCatching { JSONObject(savedInstanceState?.getString("user") ?: "{}") }.getOrDefault(JSONObject())
        render()
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("authReturnPage", authReturnPage)
        outState.putString("page", page)
        outState.putStringArrayList("history", ArrayList(history))
        outState.putString("user", user.toString())
        super.onSaveInstanceState(outState)
    }
    override fun onStop() { audioPlayer?.pause(); super.onStop() }
    override fun onDestroy() { audioPlayer?.close(); engine?.destroy(); homeSummary?.cancel(true); homeWorker.shutdownNow(); worker.shutdownNow(); super.onDestroy() }
    @Deprecated("Compatible with API 26 back navigation")
    override fun onBackPressed() {
        if (page in listOf("login", "register") && authReturnPage != null) {
            val destination = history.lastOrNull { it.startsWith("surah") } ?: authReturnPage?.takeIf { it.startsWith("surah") } ?: "surahs"
            authReturnPage = null; go(destination, true); return
        }
        if (history.isNotEmpty()) { page = history.removeAt(history.lastIndex); render() }
        else if (page != (if (session.token.isEmpty()) "surahs" else "home")) go(if (session.token.isEmpty()) "surahs" else "home", true)
        else super.onBackPressed()
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun json(vararg pairs: Pair<String, Any?>) = JSONObject().also { j -> pairs.forEach { j.put(it.first, it.second) } }
    private fun objects(a: JSONArray): List<JSONObject> = (0 until a.length()).map { a.getJSONObject(it) }
    private fun shape(color: Int, radius: Int = 18) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun text(value: String, size: Float = 16f, color: Int = ink, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        setLineSpacing(dp(3).toFloat(), 1f)
        setPadding(0, dp(4), 0, dp(4))
    }
    private fun addText(parent: LinearLayout, value: String, size: Float = 16f, color: Int = ink, bold: Boolean = false): TextView = text(value, size, color, bold).also { parent.addView(it) }
    private fun button(parent: LinearLayout, title: String, primary: Boolean = false, action: () -> Unit): Button {
        return Button(this).apply {
            text = title; isAllCaps = false; textSize = 14f; stateListAnimator = null
            setTextColor(if (primary) Color.WHITE else green)
            background = ripple(if (primary) green else mint, 16)
            minHeight = dp(52); setPadding(dp(12), dp(5), dp(12), dp(5))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9); bottomMargin = dp(3) }
            setOnClickListener { action() }; parent.addView(this)
        }
    }
    private fun ripple(color: Int, radius: Int = 16): Drawable = RippleDrawable(ColorStateList.valueOf(Color.argb(35, 90, 145, 120)), shape(color, radius), shape(Color.WHITE, radius))
    private fun iconAction(parent: LinearLayout, icon: String, label: String, color: Int = green, action: () -> Unit): ImageButton {
        return ImageButton(this).apply {
            setImageDrawable(BayyinaIcon(icon, color)); contentDescription = label; tooltipText = label
            background = ripple(Color.TRANSPARENT, 24); setPadding(dp(13), dp(13), dp(13), dp(13))
            setOnClickListener { action() }; parent.addView(this, LinearLayout.LayoutParams(dp(48), dp(48)))
        }
    }
    private fun section(title: String) { addText(content, title, 18f, ink, true).setPadding(0, dp(12), 0, dp(14)) }
    private fun divider(parent: LinearLayout) { parent.addView(View(this).apply { setBackgroundColor(Color.rgb(231, 236, 232)) }, LinearLayout.LayoutParams(-1, dp(1))) }
    private fun scenicCard(eyebrow: String, title: String, subtitle: String, action: (() -> Unit)? = null): LinearLayout {
        val frame = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(green, Color.rgb(112, 171, 139))).apply { cornerRadius = dp(22).toFloat() }
            clipToOutline = true
            if (action != null) { isFocusable = true; foreground = ripple(Color.TRANSPARENT, 22); setOnClickListener { action() } }
        }
        frame.addView(View(this).apply { background = MosqueScene() }, FrameLayout.LayoutParams(dp(130), dp(150), Gravity.BOTTOM or Gravity.END))
        val c = column().apply { setPadding(dp(20), dp(20), dp(20), dp(20)) }
        addText(c, eyebrow, 10f, Color.rgb(222, 241, 226), true).apply { letterSpacing = 0.08f }
        addText(c, title, 26f, Color.WHITE, true).apply { setPadding(0, dp(10), dp(85), dp(10)) }
        addText(c, subtitle, 12f, Color.WHITE).apply { setPadding(0, dp(4), dp(85), dp(4)) }
        frame.addView(c, FrameLayout.LayoutParams(-1, -2)); content.addView(frame, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })
        return c
    }
    private fun readingKey(key: String) = "reading.${session.baseUrl}.${user.optString("id", user.optString("email", "guest"))}.$key"
    private fun resumeReading() { val number = getPreferences(MODE_PRIVATE).getInt(readingKey("number"), 0); go(if (number in 1..114) "surah:$number" else "surahs") }
    private fun lastReadCard() {
        val prefs = getPreferences(MODE_PRIVATE); val number = prefs.getInt(readingKey("number"), 0)
        val c = card(color = mint) { }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val label = column()
        addText(label, if (number > 0) "LANJUTKAN MEMBACA" else "MULAI PERJALANANMU", 10f, green, true).letterSpacing = 0.06f
        addText(label, if (number > 0) prefs.getString(readingKey("name"), "Al-Qur’an")!! else "Satu ayat untuk hari ini", 18f, green, true)
        addText(label, if (number > 0) "Surah $number · Terakhir dibuka  →" else "Buka Al-Qur’an  →", 12f, muted)
        row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(ImageView(this).apply { setImageDrawable(BayyinaIcon("quran", gold)) }, LinearLayout.LayoutParams(dp(46), dp(46)))
        c.addView(row); c.background = ripple(mint, 18); c.isFocusable = true; c.setOnClickListener { resumeReading() }
    }
    private fun compactRow(parent: LinearLayout, icon: String, title: String, subtitle: String, action: () -> Unit) {
        card(parent) { c ->
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(ImageView(this).apply { setImageDrawable(BayyinaIcon(icon, green)); background = shape(mint, 14); setPadding(dp(12), dp(12), dp(12), dp(12)) }, LinearLayout.LayoutParams(dp(48), dp(48)))
            val label = column().apply { setPadding(dp(14), 0, dp(8), 0) }
            addText(label, title, 16f, ink, true); addText(label, subtitle, 12f, muted)
            row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(ImageView(this).apply { setImageDrawable(BayyinaIcon("next", green)) }, LinearLayout.LayoutParams(dp(18), dp(18)))
            c.addView(row); c.background = ripple(Color.WHITE, 18); c.isFocusable = true; c.setOnClickListener { action() }
        }
    }
    private fun bottomNavigation() {
        val nav = LinearLayout(this).apply { setPadding(dp(8), dp(6), dp(8), dp(6)); setBackgroundColor(green) }
        val current = when (page.substringBefore(':')) { "surah", "surahs", "audio" -> "surahs"; "book", "books" -> "books"; "bookmarks", "playlist", "playlists", "collections" -> "collections"; else -> page.substringBefore(':') }
        val entries = if (session.token.isEmpty()) listOf(Triple("surahs", "Qur’an", "quran"), Triple("login", "Masuk", "person"))
            else listOf(Triple("home", "Beranda", "home"), Triple("surahs", "Qur’an", "quran"), Triple("books", "Hadits", "book"), Triple("collections", "Koleksi", "collection"), Triple("profile", "Akun", "person"))
        entries.forEach { (target, label, icon) ->
            val selected = current == target
            val item = column().apply {
                gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(4)); background = ripple(if (selected) Color.argb(35, 255, 255, 255) else Color.TRANSPARENT, 14)
                contentDescription = label; isSelected = selected; isFocusable = true; setOnClickListener { go(target, true) }
            }
            val tint = if (selected) Color.WHITE else Color.rgb(202, 226, 213)
            item.addView(ImageView(this).apply { setImageDrawable(BayyinaIcon(icon, tint)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(dp(23), dp(23)))
            item.addView(text(label, 10f, tint, selected).apply { gravity = Gravity.CENTER; setPadding(0, dp(5), 0, 0) })
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2))
    }
    private fun field(parent: LinearLayout, label: String, password: Boolean = false, initial: String = "", multiline: Boolean = false): EditText {
        addText(parent, label, 13f, muted, true)
        return EditText(this).apply {
            hint = label; setText(initial); textSize = 16f; setTextColor(ink); setHintTextColor(muted)
            setPadding(dp(14), dp(12), dp(14), dp(12)); background = shape(Color.WHITE, 14).apply { setStroke(dp(1), Color.rgb(222, 231, 224)) }
            inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else if (multiline) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE else InputType.TYPE_CLASS_TEXT
            if (!multiline) setSingleLine(true) else { minLines = 3; gravity = Gravity.TOP }
            parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        }
    }
    private fun card(parent: LinearLayout = content, color: Int = Color.WHITE, build: (LinearLayout) -> Unit): LinearLayout {
        val c = column().apply { background = shape(color); setPadding(dp(18), dp(16), dp(18), dp(16)) }
        parent.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        build(c); return c
    }
    private fun arabic(parent: LinearLayout, value: String) {
        addText(parent, value, 27f).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL; gravity = Gravity.START; textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(10).toFloat(), 1.25f); setTextIsSelectable(true)
        }
    }
    private fun note(message: String) { status.text = message; status.setTextColor(muted); status.visibility = if (message.isBlank()) View.GONE else View.VISIBLE }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun confirm(title: String, action: () -> Unit) {
        AlertDialog.Builder(this).setMessage(title).setNegativeButton("Batal", null).setPositiveButton("Ya") { _, _ -> action() }.show()
    }
    private fun publicPage(destination: String) = destination.substringBefore(':') in listOf("surahs", "surah", "login", "register", "settings")
    private fun requireAccount(reason: String, destination: String = page): Boolean {
        if (session.token.isNotEmpty()) return true
        AlertDialog.Builder(this).setTitle("Masuk atau daftar")
            .setMessage("Untuk $reason, masuk atau buat akun terlebih dahulu. Kamu tetap bisa membaca Al-Qur’an tanpa akun.")
            .setPositiveButton("Masuk") { _, _ -> authReturnPage = destination; go("login") }
            .setNeutralButton("Daftar") { _, _ -> authReturnPage = destination; go("register") }
            .setNegativeButton("Lanjut membaca", null).show()
        return false
    }
    private fun go(destination: String, reset: Boolean = false) {
        if (!publicPage(destination) && !requireAccount("menggunakan fitur ini", destination)) return
        if (authReturnPage == null && destination in listOf("login", "register") && page.startsWith("surah")) authReturnPage = page
        if (reset) history.clear() else if (page != destination) history.add(page)
        page = destination; render()
    }
    private fun buttonsEnabled(v: View, enabled: Boolean) {
        if (v is Button || v is ImageButton) v.isEnabled = enabled
        if (v is ViewGroup) for (i in 0 until v.childCount) buttonsEnabled(v.getChildAt(i), enabled)
    }
    private fun request(path: String, method: String = "GET", data: JSONObject? = null, success: (JSONObject) -> Unit) {
        if (busy) return
        busy = true; note("Memuat…"); buttonsEnabled(content, false)
        val id = generation
        val requestBase = session.baseUrl
        val requestToken = session.token
        worker.execute {
            val result = runCatching { api.call(path, method, data, requestBase, requestToken) }
            runOnUiThread {
                if (isDestroyed || id != generation) return@runOnUiThread
                busy = false; buttonsEnabled(content, true); note("")
                result.onSuccess { response ->
                    try { success(response) } catch (_: Exception) { showError("Data aplikasi tidak dapat dibaca. Coba buka kembali aplikasi.") }
                }.onFailure { e ->
                    if (e is ApiError && e.status == 401) { authReturnPage = page; session.clear(); user = JSONObject(); go("login", true); showError("Sesi berakhir. Silakan masuk kembali.") }
                    else showError(if (e is ApiError || e is IllegalArgumentException) e.message ?: "Permintaan gagal." else "Data gagal diproses. Pastikan penyimpanan HP masih tersedia, lalu coba lagi.")
                }
            }
        }
    }
    private fun showError(message: String) {
        status.text = message; status.visibility = View.VISIBLE; status.setTextColor(Color.rgb(160, 52, 44))
        AlertDialog.Builder(this).setTitle("Belum berhasil").setMessage(message).setPositiveButton("OK", null).show()
    }

    private fun render() {
        if (session.token.isEmpty() && !publicPage(page)) page = "surahs"
        generation++; busy = false; homeSummary?.cancel(true); homeSummary = null; stopAudio(); engine?.destroy(); engine = null; emotionReady = false
        verseButtons.clear(); fullPlayButton = null; chosenPlayButton = null; chosenKey = null
        root = column().apply { setBackgroundColor(paper) }
        root.setOnApplyWindowInsetsListener { v, insets ->
            v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom); insets
        }
        val isAuth = page in listOf("login", "register")
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(6), dp(16), dp(6))
            setBackgroundColor(if (isAuth || page == "home") paper else green)
        }
        val headerColor = if (isAuth || page == "home") green else Color.WHITE
        if (history.isNotEmpty() || page !in listOf("home", "login", "surahs")) {
            iconAction(header, "back", "Kembali", headerColor) { onBackPressed() }
        }
        val titles = mapOf("surahs" to "Al-Qur’an", "surah" to "Baca Al-Qur’an", "audio" to "Audio Al-Qur’an", "books" to "Hadits", "book" to "Baca hadits", "collections" to "Koleksi", "profile" to "Akun", "prayers" to "Jadwal salat", "emotion" to "Ruang refleksi", "quiz" to "Find The Ayat")
        header.addView(text(if (isAuth || page == "home") "bayyina" else titles[page.substringBefore(':')] ?: "Bayyina", if (isAuth || page == "home") 27f else 18f, headerColor, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (isAuth) {
            header.addView(text("Pengaturan", 12f, muted).apply {
                gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(8), 0, dp(4), 0)
                background = ripple(Color.TRANSPARENT); setOnClickListener { go("settings") }
            })
        } else iconAction(header, "settings", "Pengaturan", headerColor) { go("settings") }
        root.addView(header, LinearLayout.LayoutParams(-1, -2))
        status = text("", 13f, muted).apply { visibility = View.GONE; setPadding(dp(20), dp(8), dp(20), dp(8)); setBackgroundColor(mint); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        root.addView(status)
        content = column().apply { setPadding(dp(20), dp(20), dp(20), dp(24)) }
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        buildAudioPanel()
        if (!isAuth) bottomNavigation()
        setContentView(root); root.requestApplyInsets()
        when (page.substringBefore(':')) {
            "login" -> auth(false)
            "register" -> auth(true)
            "settings" -> settings()
            "home" -> home()
            "surahs" -> surahs()
            "surah" -> surah(page.substringAfter(':').toIntOrNull() ?: 1)
            "audio" -> audioPicker(page.substringAfter(':', "1").toIntOrNull() ?: 1)
            "books" -> books()
            "book" -> { val p = page.split(':'); hadiths(p[1], p.getOrNull(2)?.toIntOrNull() ?: 1) }
            "collections" -> collections()
            "bookmarks" -> bookmarks()
            "playlists" -> playlists()
            "playlist" -> playlist(page.substringAfter(':').toInt())
            "quiz" -> quiz()
            "prayers" -> prayers()
            "emotion" -> emotion()
            "profile" -> profile()
        }
    }

    private fun auth(register: Boolean) {
        scenicCard("SELAMAT DATANG DI BAYYINA", "Dekat dengan ayat.\nTenang setiap hari.", "Ruang untuk membaca dan merawat hati.")
        addText(content, if (register) "Buat akun Bayyina" else "Assalamu’alaikum", 25f, ink, true)
        addText(content, if (register) "Buat profil lokal untuk menyimpan bacaan di HP ini." else "Masuk ke profil yang dibuat di HP ini. Tidak tersinkron ke web.", 14f, muted).apply { setPadding(0, dp(4), 0, dp(20)) }
        val name = if (register) field(content, "Nama lengkap") else null
        val email = field(content, "Email").apply { inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS }
        val pass = field(content, "Password", true)
        val repeat = if (register) field(content, "Ulangi password", true) else null
        button(content, if (register) "Daftar" else "Masuk", true) {
            if (email.text.isBlank() || pass.text.isBlank() || (register && name!!.text.isBlank())) { toast("Lengkapi data terlebih dahulu."); return@button }
            if (register && (pass.text.length < 8 || pass.text.toString() != repeat!!.text.toString())) { toast("Password minimal 8 karakter dan harus sama."); return@button }
            val body = json("email" to email.text.toString().trim(), "password" to pass.text.toString())
            if (register) { body.put("name", name!!.text.toString().trim()); body.put("password_confirmation", repeat!!.text.toString()) }
            request(if (register) "register" else "login", "POST", body) { j ->
                val d = j.getJSONObject("data"); session.token = d.getString("token"); user = d.getJSONObject("user")
                val destination = authReturnPage ?: "home"; authReturnPage = null; go(destination, true)
            }
        }
        button(content, if (register) "Sudah punya akun? Masuk" else "Belum punya akun? Daftar") { go(if (register) "login" else "register", true) }
        button(content, "Baca Al-Qur’an tanpa masuk") {
            val destination = authReturnPage?.takeIf { it.startsWith("surah") } ?: "surahs"
            authReturnPage = null; go(destination, true)
        }
    }
    private fun settings() {
        addText(content, "Penyimpanan aplikasi", 25f, ink, true)
        addText(content, "Bayyina berjalan langsung di HP. Tidak perlu server laptop atau pengaturan alamat API.", 15f, muted)
        card { c ->
            addText(c, "Tersimpan di perangkat", 20f, green, true)
            addText(c, "Al-Qur’an, terjemahan, hadis, profil, bookmark, playlist, dan poin kuis tersedia secara lokal.")
            addText(c, "Audio dan jadwal salat memerlukan internet. Audio dapat diputar setelah masuk ke profil lokal.")
        }
        addText(content, "Profil hanya berlaku di HP ini. Data profil dan koleksi dapat hilang jika data aplikasi dihapus atau aplikasi dicopot. Akun versi web tidak terhubung ke versi ini.", 14f, muted)
    }
    private fun home() {
        val greeting = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val welcome = column()
        addText(welcome, "Assalamu’alaikum,", 14f, muted)
        addText(welcome, user.optString("name", "Sahabat Bayyina").substringBefore(' '), 25f, ink, true)
        greeting.addView(welcome, LinearLayout.LayoutParams(0, -2, 1f))
        iconAction(greeting, "person", "Buka akun") { go("profile", true) }.apply { background = ripple(mint, 24) }
        content.addView(greeting)
        addText(content, SimpleDateFormat("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID")).format(Date()), 12f, muted).apply { setPadding(0, dp(6), 0, dp(18)) }
        val city = "Lhokseumawe"
        val prayerCard = scenicCard("JADWAL SALAT · $city", "Waktu untuk\nmenenangkan hati.", "Lihat waktu salat di kotamu  →") { go("prayers") }
        val prayerTitle = prayerCard.getChildAt(1) as TextView
        val prayerCaption = prayerCard.getChildAt(2) as TextView
        section("Temani harimu")
        card { c ->
            val entries = listOf(Triple("history", "Terakhir", "resume"), Triple("quran", "Al-Qur’an", "surahs"), Triple("book", "Hadits", "books"), Triple("clock", "Salat", "prayers"), Triple("bookmark", "Bookmark", "bookmarks"), Triple("collection", "Playlist", "playlists"), Triple("heart", "Refleksi", "emotion"), Triple("quiz", "Kuis ayat", "quiz"))
            entries.chunked(4).forEach { group ->
                val row = LinearLayout(this)
                group.forEach { (icon, title, target) ->
                    val item = column().apply {
                        gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)); background = ripple(Color.TRANSPARENT, 14)
                        contentDescription = title; isFocusable = true
                        setOnClickListener { if (target == "resume") resumeReading() else go(target) }
                    }
                    item.addView(ImageView(this).apply { setImageDrawable(BayyinaIcon(icon, green)); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, LinearLayout.LayoutParams(dp(25), dp(25)))
                    item.addView(text(title, 11f, ink).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }, LinearLayout.LayoutParams(-1, -2))
                    row.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
                }
                c.addView(row)
            }
        }
        section("Bacaanmu")
        lastReadCard()
        feature("Ruang refleksi", "Kenali ekspresimu, temukan bacaan yang menemani.", "emotion")
        feature("Koleksi pribadi", "Ayat dan hadits pilihan, dekat saat dibutuhkan.", "collections")
        if (user.length() == 0) request("me") { user = it.getJSONObject("data"); render() }
        else {
            // A failed optional home summary must not block navigation or show a modal.
            val id = generation; val base = session.baseUrl; val token = session.token
            homeSummary = homeWorker.submit {
                val result = runCatching { api.call("prayers?city=${URLEncoder.encode(city, "UTF-8")}", base = base, authToken = token) }
                runOnUiThread {
                    if (isDestroyed || id != generation) return@runOnUiThread
                    result.onSuccess { response ->
                        val data = response.optJSONObject("data") ?: return@onSuccess
                        val times = data.optJSONObject("timings") ?: return@onSuccess
                        prayerTitle.text = times.optString("Dhuhr", "—").substringBefore(' ')
                        prayerTitle.textSize = 38f
                        prayerCaption.text = "Zuhur · ${data.optJSONObject("date")?.optString("readable") ?: ""}\nLihat semua waktu salat  →"
                    }
                }
            }
        }
    }
    private fun feature(title: String, subtitle: String, target: String) {
        val icon = when (target) { "emotion" -> "heart"; "bookmarks" -> "bookmark"; "playlists", "collections" -> "collection"; else -> "quran" }
        compactRow(content, icon, title, subtitle) { go(target) }
    }
    private fun surahs() {
        val tabs = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        tabs.addView(text("Surah", 13f, Color.WHITE, true).apply { background = shape(green, 18); setPadding(dp(22), dp(10), dp(22), dp(10)) })
        tabs.addView(text("Bookmark", 13f, green).apply { minHeight = dp(48); gravity = Gravity.CENTER; setPadding(dp(24), 0, dp(16), 0); background = ripple(Color.TRANSPARENT); setOnClickListener { go("bookmarks") } })
        content.addView(tabs)
        section("Terakhir dibuka")
        lastReadCard()
        if (session.token.isEmpty()) addText(content, "Baca tanpa akun. Masuk untuk mendengarkan audio atau menyimpan bacaan.", 12f, muted).setPadding(0, 0, 0, dp(12))
        button(content, "Putar audio · pilih surah & ayat") { go("audio:1") }
        val search = field(content, "Cari nama atau nomor surah")
        val rows = column(); content.addView(rows)
        request("surahs") { j ->
            val data = objects(j.getJSONArray("data"))
            fun fill(q: String) {
                rows.removeAllViews()
                val found = data.filter { q.isBlank() || it.optString("english_name").contains(q, true) || it.optString("name").contains(q) || it.optString("number") == q }
                if (found.isEmpty()) addText(rows, if (data.isEmpty()) "Data Al-Qur’an tidak ditemukan dalam aplikasi." else "Surah tidak ditemukan.", 15f, muted)
                found.forEach { surah ->
                    val number = surah.getInt("number")
                    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(13), 0, dp(13)); background = ripple(Color.TRANSPARENT, 8); isFocusable = true; setOnClickListener { go("surah:$number") } }
                    row.addView(text(number.toString(), 12f, green, true).apply { gravity = Gravity.CENTER; background = BayyinaIcon("diamond", gold) }, LinearLayout.LayoutParams(dp(40), dp(40)))
                    val label = column().apply { setPadding(dp(13), 0, dp(8), 0) }
                    addText(label, surah.getString("english_name"), 16f, ink, true)
                    addText(label, "${surah.getInt("number_of_ayahs")} ayat", 12f, muted)
                    row.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
                    row.addView(text(surah.getString("name"), 22f, green).apply { maxWidth = dp(112); textDirection = View.TEXT_DIRECTION_RTL; gravity = Gravity.END })
                    rows.addView(row, LinearLayout.LayoutParams(-1, -2))
                    divider(rows)
                }
            }
            fill(search.text.toString())
            search.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { fill(s.toString().trim()) }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
    }
    private fun surah(number: Int) {
        request("surahs/$number") { j ->
            val d = j.getJSONObject("data"); val s = d.getJSONObject("surah"); val ayahs = objects(d.getJSONArray("ayahs"))
            val prefs = getPreferences(MODE_PRIVATE)
            prefs.edit().putInt(readingKey("number"), number).putString(readingKey("name"), s.getString("english_name")).putString(readingKey("arabic"), s.getString("name")).apply()
            card(color = green) { c ->
                addText(c, s.getString("english_name"), 27f, Color.WHITE, true).gravity = Gravity.CENTER
                addText(c, "${s.getInt("number_of_ayahs")} AYAT · TERJEMAHAN INDONESIA", 11f, Color.rgb(214, 237, 222)).gravity = Gravity.CENTER
                addText(c, s.getString("name"), 35f, Color.WHITE).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL; setPadding(0, dp(15), 0, dp(12)) }
                c.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(green, Color.rgb(117, 173, 144))).apply { cornerRadius = dp(22).toFloat() }
            }
            val controls = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            controls.addView(text("Bacaan & audio", 13f, muted), LinearLayout.LayoutParams(0, -2, 1f))
            iconAction(controls, "bookmark", "Simpan bookmark") { if (!requireAccount("menyimpan bookmark")) return@iconAction; request("bookmarks", "POST", json("number" to number)) { toast("Surah disimpan.") } }
            iconAction(controls, "stop", "Hentikan audio") { stopAudio(); note("Audio dihentikan.") }
            content.addView(controls)
            button(content, "Tambah surah ke playlist") { choosePlaylist("surah", "Surah $number", "") }
            fullPlayButton = button(content, "Putar surah penuh", true) {
                if (playingVerse?.first == number && audioPlayer?.state in listOf(AudioState.PLAYING, AudioState.LOADING)) audioPlayer?.pause()
                else if (playingVerse?.first == number && audioPlayer?.state == AudioState.PAUSED) audioPlayer?.resume()
                else startAudio(number, 1, s.getInt("number_of_ayahs"), s.getString("english_name"))
            }
            button(content, "Pilih surah & ayat") { go("audio:$number") }
            if (ayahs.isEmpty()) addText(content, "Data ayat tidak ditemukan dalam aplikasi.")
            ayahs.forEachIndexed { index, a -> card(color = if (index % 2 == 0) mint else Color.WHITE) { c ->
                val ref = "Surah $number:${a.getInt("number_in_surah")}"
                val translation = if (a.isNull("text_indo")) "Terjemahan belum tersedia." else a.optString("text_indo")
                val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                actions.addView(text("${a.getInt("number_in_surah")}", 13f, green, true), LinearLayout.LayoutParams(0, -2, 1f))
                iconAction(actions, "share", "Bagikan $ref") { share("$ref\n${a.getString("text_arab")}\n\n$translation") }
                if (a.optBoolean("audio_available", !a.isNull("audio") && a.optString("audio").isNotBlank())) {
                    val key = number to a.getInt("number_in_surah")
                    verseButtons[key] = iconAction(actions, "play", "Dengarkan $ref") {
                        if (playingVerse == key && audioPlayer?.state in listOf(AudioState.PLAYING, AudioState.LOADING)) audioPlayer?.pause()
                        else if (playingVerse == key && audioPlayer?.state == AudioState.PAUSED) audioPlayer?.resume()
                        else playAyah(key.first, key.second)
                    }
                }
                iconAction(actions, "bookmark", "Tambah $ref ke playlist") { choosePlaylist("ayat", ref, a.getString("text_arab") + "\n\n" + translation) }
                c.addView(actions)
                arabic(c, a.getString("text_arab"))
                addText(c, translation, 15f, muted).apply { setPadding(0, dp(14), 0, dp(6)); setTextIsSelectable(true) }
            } }
        }
    }
    private fun playAyah(surah: Int, ayah: Int) {
        startAudio(surah, ayah, ayah, "Surah $surah")
    }
    private fun startAudio(surah: Int, first: Int, last: Int, name: String) {
        if (!requireAccount("mendengarkan audio Al-Qur’an")) return
        if (first < 1 || last < first || last > 286) { toast("Periksa kembali ayat awal dan akhir."); return }
        activeKey = Triple(surah, first, last)
        audioToken = session.token
        if (audioPlayer == null) audioPlayer = QuranAudioPlayer(this, load = { audioFile(it) },
        cancelLoad = { audioFiles.cancel() }, authorized = { audioToken.isNotEmpty() && session.token == audioToken }, changed = { playback ->
            refreshChoiceButton()
            fullPlayButton?.text = when (playback.state) { AudioState.PLAYING, AudioState.LOADING -> "Jeda audio"; AudioState.PAUSED -> "Lanjutkan audio"; else -> "Putar surah penuh" }
            playingVerse = playback.track?.let { it.surah to it.ayah }
            verseButtons.forEach { (key, view) ->
                val active = key == playingVerse && playback.state in listOf(AudioState.PLAYING, AudioState.LOADING)
                view.setImageDrawable(BayyinaIcon(if (active) "pause" else "play", green))
                view.contentDescription = if (active) "Jeda Surah ${key.first}:${key.second}" else "Dengarkan Surah ${key.first}:${key.second}"
                view.tooltipText = view.contentDescription
            }
            audioPanel?.visibility = if (playback.state == AudioState.IDLE) View.GONE else View.VISIBLE
            audioLabel?.text = playback.message + if (playback.count > 1) "\n${playback.index + 1} dari ${playback.count} ayat" else ""
            audioToggle?.text = when (playback.state) { AudioState.ERROR -> "Coba lagi"; AudioState.PAUSED -> "Lanjut"; else -> "Jeda" }
            audioToggle?.isEnabled = playback.state in listOf(AudioState.PLAYING, AudioState.LOADING, AudioState.PAUSED, AudioState.ERROR)
            audioPrevious?.isEnabled = playback.index > 0
            audioNext?.isEnabled = playback.index < playback.count - 1
            if (playback.state in listOf(AudioState.PLAYING, AudioState.LOADING)) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }, invalidFile = { audioFiles.invalidate(it) }, prefetch = { audioFile(it) })
        if ((getSystemService(AUDIO_SERVICE) as AudioManager).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) toast("Volume media masih nol. Naikkan dengan tombol volume HP.")
        audioPlayer!!.start((first..last).map { QuranTrack(surah, it, name) })
    }
    private fun audioFile(track: QuranTrack): java.io.File {
        val data = api.call("surahs/${track.surah}/ayahs/${track.ayah}/audio", "GET", null, session.baseUrl, audioToken).getJSONObject("data")
        return audioFiles.load(track, listOf(data.getString("url"), data.optString("fallback_url")).filter { it.isNotBlank() })
    }
    private fun refreshChoiceButton() {
        chosenPlayButton?.text = if (chosenKey?.invoke() == activeKey) when (audioPlayer?.state) {
            AudioState.PLAYING, AudioState.LOADING -> "Jeda pilihan"
            AudioState.PAUSED -> "Lanjutkan pilihan"
            else -> "Putar pilihan"
        } else "Putar pilihan"
    }
    private fun stopAudio() { audioPlayer?.stop() }
    private fun buildAudioPanel() {
        val panel = column().apply { visibility = View.GONE; setPadding(dp(12), dp(8), dp(12), dp(8)); setBackgroundColor(mint) }
        audioPanel = panel
        audioLabel = addText(panel, "", 13f, ink, true).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        val row = LinearLayout(this)
        fun control(label: String, action: () -> Unit) = Button(this).apply {
            text = label; textSize = 12f; isAllCaps = false; minWidth = 0; minimumWidth = 0
            setPadding(dp(2), 0, dp(2), 0); setTextColor(green); background = ripple(Color.WHITE, 12)
            row.addView(this, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(4) })
            setOnClickListener { action() }
        }
        audioPrevious = control("Sebelum") { audioPlayer?.previous() }.apply { contentDescription = "Ayat sebelumnya" }
        audioToggle = control("Jeda") { if (audioPlayer?.state in listOf(AudioState.PAUSED, AudioState.ERROR)) audioPlayer?.resume() else audioPlayer?.pause() }
        audioNext = control("Berikut") { audioPlayer?.next() }.apply { contentDescription = "Ayat berikutnya" }
        control("Stop") { stopAudio() }
        panel.addView(row); root.addView(panel)
    }
    private fun audioPicker(initialSurah: Int) {
        addText(content, "Dengarkan Al-Qur’an", 24f, ink, true)
        addText(content, "Mishary Rashid Alafasy · perlu internet. Gunakan volume media pada HP. Audio dijeda saat aplikasi ditinggalkan; tekan Lanjut saat kembali.", 14f, muted)
        request("surahs") { response ->
            val list = objects(response.getJSONArray("data"))
            if (list.isEmpty()) { addText(content, "Daftar surah tidak tersedia."); return@request }
            fun selector(label: String, values: List<String>): Spinner {
                val caption = addText(content, label, 14f, ink, true).apply { id = View.generateViewId() }
                return Spinner(this).apply {
                    id = View.generateViewId(); caption.labelFor = id; contentDescription = label
                    minimumHeight = dp(52); background = shape(mint, 12)
                    adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, values)
                    content.addView(this, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(12) })
                }
            }
            val surah = selector("Surah yang diputar", list.map { "${it.getInt("number")}. ${it.getString("english_name")}" })
            val mode = selector("Pilihan pemutaran", listOf("Surah penuh (awal sampai akhir)", "Rentang ayat", "Satu ayat"))
            val first = selector("Ayat awal", listOf("1"))
            val last = selector("Ayat akhir", listOf("1"))
            val summary = addText(content, "", 14f, green)
            fun describe() {
                val s = list[surah.selectedItemPosition.coerceAtLeast(0)]
                val count = s.getInt("number_of_ayahs")
                first.isEnabled = mode.selectedItemPosition != 0
                last.isEnabled = mode.selectedItemPosition == 1
                val start = if (mode.selectedItemPosition == 0) 1 else first.selectedItemPosition + 1
                val end = when (mode.selectedItemPosition) { 0 -> count; 2 -> start; else -> last.selectedItemPosition + 1 }
                refreshChoiceButton()
                summary.text = if (start <= end) "${s.getString("english_name")} · ayat $start–$end\nDiputar berurutan, berhenti setelah ayat $end." else "Ayat akhir harus sama atau lebih besar dari ayat awal."
            }
            val describeListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, position: Int, id: Long) { describe() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            fun fillAyahs() {
                val count = list[surah.selectedItemPosition.coerceAtLeast(0)].getInt("number_of_ayahs")
                val values = (1..count).map { "Ayat $it" }
                first.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, values)
                last.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, values)
                first.setSelection(0); last.setSelection(count - 1); describe()
            }
            surah.setSelection(list.indexOfFirst { it.getInt("number") == initialSurah }.coerceAtLeast(0))
            surah.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, position: Int, id: Long) { fillAyahs() }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
            mode.onItemSelectedListener = describeListener; first.onItemSelectedListener = describeListener; last.onItemSelectedListener = describeListener
            fillAyahs()
            chosenKey = {
                val n = list[surah.selectedItemPosition].getInt("number")
                val a = if (mode.selectedItemPosition == 0) 1 else first.selectedItemPosition + 1
                val b = when (mode.selectedItemPosition) { 0 -> list[surah.selectedItemPosition].getInt("number_of_ayahs"); 2 -> a; else -> last.selectedItemPosition + 1 }
                Triple(n, a, b)
            }
            chosenPlayButton = button(content, "Putar pilihan", true) {
                val s = list[surah.selectedItemPosition]
                val start = if (mode.selectedItemPosition == 0) 1 else first.selectedItemPosition + 1
                val end = when (mode.selectedItemPosition) { 0 -> s.getInt("number_of_ayahs"); 2 -> start; else -> last.selectedItemPosition + 1 }
                if (start > end) { summary.text = "Ayat akhir harus sama atau lebih besar dari ayat awal."; return@button }
                if (activeKey == chosenKey?.invoke() && audioPlayer?.state in listOf(AudioState.PLAYING, AudioState.LOADING)) audioPlayer?.pause()
                else if (activeKey == chosenKey?.invoke() && audioPlayer?.state == AudioState.PAUSED) audioPlayer?.resume()
                else startAudio(s.getInt("number"), start, end, s.getString("english_name"))
            }
        }
    }
    private fun share(value: String) {
        startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, value) }, "Bagikan bacaan"))
    }
    private fun books() {
        scenicCard("HADITS PILIHAN", "Belajar dari\nsabda Nabi.", "Pilih kitab untuk mulai membaca.")
        section("Koleksi kitab")
        request("books") { j ->
            val books = objects(j.getJSONArray("data"))
            if (books.isEmpty()) addText(content, "Kitab belum tersedia.")
            books.forEach { b -> compactRow(content, "book", b.getString("name"), "${b.optInt("available")} hadits") { go("book:${b.getString("id")}:1") } }
        }
    }
    private fun hadiths(book: String, index: Int) {
        request("books/$book?page=$index") { j ->
            val d = j.getJSONObject("data"); addText(content, d.optString("name", book), 27f, ink, true)
            addText(content, "Halaman $index", 14f, muted)
            objects(d.optJSONArray("hadiths") ?: JSONArray()).forEach { h -> card { c ->
                val ref = "$book:${h.getInt("number")}"
                addText(c, "HADITS ${h.getInt("number")}", 12f, green, true)
                arabic(c, h.optString("arab")); addText(c, h.optString("id")).setTextIsSelectable(true)
                val actions = LinearLayout(this).apply { gravity = Gravity.END }
                button(c, "Tambah hadis ke playlist") { choosePlaylist("hadist", ref, h.optString("arab") + "\n\n" + h.optString("id")) }
                iconAction(actions, "share", "Bagikan $ref") { share("$ref\n${h.optString("arab")}\n\n${h.optString("id")}") }
                c.addView(actions)
            } }
            if (index > 1) button(content, "Halaman sebelumnya") { page = "book:$book:${index-1}"; render() }
            if (d.optBoolean("has_more")) button(content, "Halaman berikutnya", true) { page = "book:$book:${index+1}"; render() }
        }
    }
    private fun collections() {
        addText(content, "Koleksimu", 28f, ink, true)
        addText(content, "Bacaan pilihan yang tersimpan di akun Bayyina.", 15f, muted)
        feature("Bookmark", "Kembali ke surah yang sudah kamu tandai.", "bookmarks")
        feature("Playlist", "Kelompokkan ayat dan hadits sesuai keinginanmu.", "playlists")
    }
    private fun bookmarks() {
        addText(content, "Bookmark", 28f, ink, true)
        request("bookmarks") { j ->
            val data = objects(j.getJSONArray("data"))
            if (data.isEmpty()) card { c -> addText(c, "Belum ada bookmark.", 19f, green, true); button(c, "Pilih surah") { go("surahs") } }
            data.forEach { b -> card { c ->
                addText(c, b.getString("surah_name"), 21f, green, true)
                arabic(c, b.optString("text_arab"))
                val number = b.optString("url").substringAfterLast('/').substringBefore('?').toIntOrNull()
                button(c, "Buka surah") { if (number != null) go("surah:$number") else go("surahs") }
                button(c, "Hapus bookmark") { confirm("Hapus bookmark ini?") { request("bookmarks/${b.getInt("id")}", "DELETE") { render() } } }
            } }
        }
    }
    private fun newPlaylist(after: () -> Unit) {
        val form = column().apply { setPadding(dp(20), dp(10), dp(20), dp(10)) }
        val name = field(form, "Nama playlist"); val description = field(form, "Deskripsi")
        val dialog = AlertDialog.Builder(this).setTitle("Playlist baru").setView(form).setNegativeButton("Batal", null).setPositiveButton("Simpan", null).create()
        dialog.setOnShowListener { dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            if (name.text.isBlank()) { name.error = "Isi nama playlist"; return@setOnClickListener }
            dialog.dismiss(); request("playlists", "POST", json("name_playlist" to name.text.toString().trim(), "deskripsi" to description.text.toString())) { after() }
        } }; dialog.show()
    }
    private fun playlists() {
        addText(content, "Playlist", 28f, ink, true)
        button(content, "+ Buat playlist", true) { newPlaylist { render() } }
        request("playlists") { j ->
            val list = objects(j.getJSONArray("data"))
            if (list.isEmpty()) addText(content, "Belum ada playlist. Buat satu, lalu tambahkan ayat atau hadits dari halaman bacaan.", 15f, muted)
            list.forEach { p -> card { c ->
                addText(c, p.getString("name_playlist"), 21f, green, true)
                addText(c, p.optString("deskripsi"), 14f, muted); addText(c, "${p.optInt("items_count")} bacaan", 13f, muted)
                button(c, "Buka playlist") { go("playlist:${p.getInt("playlist_id")}") }
            } }
        }
    }
    private fun choosePlaylist(type: String, ref: String, value: String) {
        if (!requireAccount("menyimpan bacaan ke playlist")) return
        request("playlists") { j ->
            val list = objects(j.getJSONArray("data"))
            if (list.isEmpty()) { newPlaylist { choosePlaylist(type, ref, value) }; return@request }
            AlertDialog.Builder(this).setTitle("Simpan ke playlist").setItems(list.map { it.getString("name_playlist") }.toTypedArray()) { _, i ->
                request("playlists/${list[i].getInt("playlist_id")}/items", "POST", json("type" to type, "reference" to ref, "content" to value)) { toast("Bacaan disimpan.") }
            }.setNeutralButton("Playlist baru") { _, _ -> newPlaylist { choosePlaylist(type, ref, value) } }.setNegativeButton("Batal", null).show()
        }
    }
    private fun playlist(id: Int) {
        request("playlists/$id") { j ->
            val p = j.getJSONObject("data"); addText(content, p.getString("name_playlist"), 27f, ink, true)
            addText(content, p.optString("deskripsi"), 15f, muted)
            val items = objects(p.getJSONArray("items"))
            if (items.isEmpty()) addText(content, "Playlist masih kosong. Tambahkan dari halaman Al-Qur’an atau Hadits.")
            items.forEach { item -> card { c ->
                addText(c, item.optString("reference"), 17f, green, true)
                addText(c, item.optString("content"), 18f).setTextIsSelectable(true)
                if (item.optString("type") == "surah") button(c, "Buka surah") { go("surah:${item.getString("reference").substringAfter("Surah ")}") }
                button(c, "Bagikan") { share(item.optString("reference") + "\n" + item.optString("content")) }
                button(c, "Hapus dari playlist") { confirm("Hapus bacaan ini?") { request("playlists/$id/items/${item.getInt("id")}", "DELETE") { render() } } }
            } }
            button(content, "Hapus playlist") { confirm("Hapus playlist beserta isinya?") { request("playlists/$id", "DELETE") { go("playlists", true) } } }
        }
    }
    private fun quiz() {
        addText(content, "Find The Ayat", 28f, ink, true)
        addText(content, "Dari surah dan ayat manakah bacaan berikut?", 15f, muted)
        request("quiz") { j ->
            val q = j.getJSONObject("data"); val points = addText(content, "${q.getInt("points")} poin", 18f, green, true)
            card { c -> arabic(c, q.getString("arab")) }
            val answers = column(); content.addView(answers)
            objects(q.getJSONArray("choices")).forEach { choice ->
                button(answers, choice.getString("label")) {
                    request("quiz/answer", "POST", json("quiz_id" to q.getString("id"), "choice_id" to choice.getInt("id"))) { result ->
                        val d = result.getJSONObject("data"); buttonsEnabled(answers, false)
                        points.text = getString(R.string.points_count, d.getInt("points"))
                        addText(content, if (d.getBoolean("correct")) "Benar! +5 poin." else "Belum tepat. Jawabannya ${d.getString("answer")}. Poin berkurang 1, minimal 0.", 18f, green, true)
                        button(content, "Soal berikutnya", true) { render() }
                    }
                }
            }
        }
    }
    private fun prayers() {
        addText(content, "Jadwal salat", 28f, ink, true)
        addText(content, "Lhokseumawe, Aceh · waktu Indonesia barat (WIB).", 14f, muted)
        val city = field(content, "Kota", initial = "Lhokseumawe").apply { isEnabled = false }
        val result = column()
        val refresh = button(content, "Perbarui jadwal", true) {
            val value = city.text.toString().trim()
            if (value.isEmpty()) { toast("Isi nama kota."); return@button }
            getPreferences(MODE_PRIVATE).edit().putString("city", value).apply()
            request("prayers?city=${URLEncoder.encode(value, "UTF-8")}") { j ->
                result.removeAllViews(); val d = j.getJSONObject("data")
                addText(result, d.optJSONObject("date")?.optString("readable") ?: "Hari ini", 20f, green, true)
                addText(result, d.optJSONObject("meta")?.optString("timezone") ?: "", 13f, muted)
                val t = d.getJSONObject("timings")
                listOf("Fajr" to "Subuh", "Sunrise" to "Terbit", "Dhuhr" to "Zuhur", "Asr" to "Asar", "Maghrib" to "Magrib", "Isha" to "Isya").forEach { (key, label) ->
                    card(result) { c -> addText(c, "$label     ${t.optString(key)}", 21f, green, true) }
                }
                addText(result, "Sumber: AlAdhan, metode Kementerian Agama RI (20).", 12f, muted)
            }
        }; content.addView(result); refresh.performClick()
    }
    private fun profile() {
        addText(content, "Akunmu", 28f, ink, true)
        request("me") { j ->
            user = j.getJSONObject("data")
            val avatar = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageResource(R.drawable.ic_bayyina) }
            content.addView(avatar, LinearLayout.LayoutParams(dp(96), dp(96)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = dp(14) })
            val photo = user.optString("photo_url", "")
            if (photo.isNotBlank() && java.io.File(photo).parentFile == filesDir) {
                val id = generation
                worker.execute {
                    val bitmap = BitmapFactory.decodeFile(photo)
                    runOnUiThread { if (id == generation && !isDestroyed && bitmap != null) avatar.setImageBitmap(bitmap) }
                }
            }
            card(color = mint) { c -> addText(c, user.getString("name"), 25f, green, true); addText(c, user.getString("email")); addText(c, "${user.optInt("points")} poin kuis", 14f, muted) }
            val name = field(content, "Nama", initial = user.getString("name"))
            button(content, "Simpan nama", true) { request("me", "PUT", json("name" to name.text.toString().trim())) { user = it.getJSONObject("data"); toast("Nama diperbarui."); render() } }
            button(content, "Ganti foto profil") { chooseImage(102) }
            if (!user.isNull("profile_photo") && user.optString("profile_photo").isNotBlank()) addText(content, "Foto profil tersimpan di akunmu.", 13f, muted)
            button(content, "Keluar") { confirm("Keluar dari akun Bayyina?") { request("logout", "POST", JSONObject()) { session.clear(); user = JSONObject(); authReturnPage = null; go("surahs", true) } } }
        }
    }
    private fun chooseImage(code: Int) {
        try { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, code) }
        catch (_: Exception) { toast("Pemilih foto tidak tersedia.") }
    }
    private fun emotion() {
        addText(content, "Ruang refleksi", 28f, ink, true)
        addText(content, "Ambil foto wajah yang jelas. Model memperkirakan ekspresi pada foto; hasilnya belum tentu menggambarkan perasaanmu.", 15f, muted)
        photoPreview = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = shape(mint) }
        content.addView(photoPreview, LinearLayout.LayoutParams(-1, dp(210)).apply { bottomMargin = dp(14) })
        emotionOutput = addText(content, "Menyiapkan model…", 17f, green, true)
        button(content, "Ambil foto", true) {
            if (!emotionReady) { toast("Tunggu model siap."); return@button }
            try { startActivityForResult(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 100) }
            catch (_: Exception) { toast("Kamera tidak tersedia. Gunakan Pilih foto.") }
        }
        button(content, "Pilih foto") { if (emotionReady) chooseImage(101) else toast("Tunggu model siap.") }
        button(content, "Rekomendasi bacaan") {
            val value = lastEmotion
            if (value == null) { toast("Ambil atau pilih foto terlebih dahulu."); return@button }
            request("recommendation", "POST", json("emotion" to value)) { j ->
                AlertDialog.Builder(this).setTitle("Bacaan untuk refleksi").setMessage(j.optString("recommendation", "Belum tersedia.") + "\n\nPilihan bacaan berdasarkan pemetaan tema. Teks diambil dari database Al-Qur’an.").setPositiveButton("Tutup", null).show()
            }
        }
        addText(content, "Foto, analisis ekspresi, dan rekomendasi bacaan diproses di perangkat tanpa dikirim ke server.", 13f, muted)
        lastEmotion = null
        val id = generation
        engine = EmotionEngine(this, { ready, message ->
            if (id == generation && !isDestroyed) { emotionReady = ready; emotionOutput?.text = message }
        }, { label ->
            if (id == generation && !isDestroyed) {
                lastEmotion = label; emotionReady = true
                val names = mapOf("anger" to "marah", "contempt" to "meremehkan", "disgust" to "jijik", "fear" to "takut", "happy" to "senang", "neutral" to "netral", "sad" to "sedih", "surprise" to "terkejut")
                emotionOutput?.text = getString(R.string.expression_result, names[label] ?: label)
            }
        })
        content.addView(engine!!.view, LinearLayout.LayoutParams(1, 1))
    }
    @Deprecated("Compatible with native Activity camera result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        try {
            val bitmap = if (requestCode == 100) data?.extras?.get("data") as? Bitmap else {
                val uri = data?.data ?: return
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val opts = BitmapFactory.Options().apply { inSampleSize = 1; while (bounds.outWidth / inSampleSize > 1000 || bounds.outHeight / inSampleSize > 1000) inSampleSize *= 2 }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            } ?: return
            if (requestCode == 102) {
                val out = ByteArrayOutputStream(); bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                request("me/photo", "POST", json("image" to android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP))) { toast("Foto profil diperbarui."); render() }
            } else if (page == "emotion") {
                photoPreview?.setImageBitmap(bitmap); lastEmotion = null; emotionReady = false
                emotionOutput?.setText(R.string.analyzing_photo); engine?.predict(bitmap)
            }
        } catch (_: Exception) { toast("Foto tidak dapat dibaca. Coba foto lain.") }
    }
}

/** Lightweight vector icons; no font glyph or external image dependency. */
private class BayyinaIcon(private val kind: String, private val tint: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.65f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    override fun draw(canvas: Canvas) {
        val save = canvas.save(); canvas.translate(bounds.left.toFloat(), bounds.top.toFloat()); canvas.scale(bounds.width() / 24f, bounds.height() / 24f); p.color = tint
        fun line(vararg xy: Float) { val path = Path(); path.moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) path.lineTo(xy[i], xy[i+1]); canvas.drawPath(path, p) }
        fun circle(x: Float, y: Float, r: Float) { canvas.drawCircle(x, y, r, p) }
        fun rect(l: Float, t: Float, r: Float, b: Float, radius: Float = 2f) { canvas.drawRoundRect(l, t, r, b, radius, radius, p) }
        when(kind) {
            "back" -> line(15f,5f,8f,12f,15f,19f)
            "next" -> line(9f,5f,16f,12f,9f,19f)
            "pause" -> { line(8f,4f,8f,20f); line(16f,4f,16f,20f) }
            "play" -> line(8f,4f,20f,12f,8f,20f,8f,4f)
            "stop" -> rect(6f,6f,18f,18f,1f)
            "diamond" -> { p.strokeWidth = 0.7f; line(12f,2f,22f,12f,12f,22f,2f,12f,12f,2f) }
            "home" -> { line(3f,11f,12f,3f,21f,11f); line(5f,10f,5f,21f,10f,21f,10f,15f,14f,15f,14f,21f,19f,21f,19f,10f) }
            "quran" -> { line(12f,5f,12f,21f); line(12f,5f,8f,3f,2f,3f,2f,18f,8f,18f,12f,21f,16f,18f,22f,18f,22f,3f,16f,3f,12f,5f); line(5f,7f,8f,7f); line(5f,11f,8f,11f); line(16f,7f,19f,7f); line(16f,11f,19f,11f) }
            "book" -> { rect(5f,3f,20f,21f); line(5f,17f,20f,17f); line(9f,3f,9f,13f); line(12f,7f,16f,7f); line(12f,10f,16f,10f) }
            "bookmark" -> line(6f,3f,18f,3f,18f,21f,12f,17f,6f,21f,6f,3f)
            "collection" -> { rect(3f,7f,21f,21f); line(6f,3f,18f,3f); line(9f,12f,15f,12f); line(12f,9f,12f,15f) }
            "person" -> { circle(12f,7f,4f); val path=Path(); path.moveTo(4f,22f); path.cubicTo(4f,11f,20f,11f,20f,22f); canvas.drawPath(path,p) }
            "clock", "history" -> { if(kind=="clock") circle(12f,12f,9f) else { canvas.drawArc(RectF(3f,3f,21f,21f),220f,315f,false,p); line(2f,3f,2f,9f,8f,9f) }; line(12f,6f,12f,12f,16f,14f) }
            "heart" -> { val path=Path(); path.moveTo(12f,21f); path.cubicTo(-9f,7f,7f,-4f,12f,6f); path.cubicTo(17f,-4f,33f,7f,12f,21f); canvas.drawPath(path,p) }
            "quiz" -> { rect(4f,3f,20f,21f); line(8f,8f,9f,9f,11f,7f); line(14f,8f,17f,8f); line(8f,14f,9f,15f,11f,13f); line(14f,14f,17f,14f) }
            "share" -> { circle(6f,12f,3f); circle(18f,5f,3f); circle(18f,19f,3f); line(9f,10f,15f,6f); line(9f,14f,15f,18f) }
            "settings" -> { circle(12f,12f,4f); circle(12f,12f,8f); for (i in 0..7) { val saved=canvas.save();canvas.rotate(i*45f,12f,12f); line(12f,1f,12f,4f);canvas.restoreToCount(saved) } }
        }
        canvas.restoreToCount(save)
    }
    override fun setAlpha(alpha: Int) { p.alpha = alpha }
    override fun setColorFilter(colorFilter: ColorFilter?) { p.colorFilter = colorFilter }
    @Deprecated("Drawable opacity") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Original decorative mosque illustration, drawn at any screen density. */
private class MosqueScene : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun draw(c: Canvas) {
        val save=c.save(); c.translate(bounds.left.toFloat(),bounds.top.toFloat()); c.scale(bounds.width()/130f,bounds.height()/150f)
        fun fill(hex:String) { p.color=Color.parseColor(hex); p.style=Paint.Style.FILL }
        fill("#84B49B"); c.drawCircle(107f,80f,73f,p)
        fill("#CFE2D4"); c.drawRect(105f,46f,116f,127f,p); c.drawRect(102f,45f,119f,49f,p)
        fill("#F2EEDC"); c.drawRect(106f,28f,115f,45f,p)
        val spire=Path().apply{moveTo(103f,28f);quadTo(104f,19f,110.5f,14f);quadTo(117f,19f,118f,28f);close()};c.drawPath(spire,p)
        fill("#D7BF87"); c.drawRect(110f,9f,111f,15f,p)
        fill("#E6E8D6");c.drawRect(37f,76f,101f,127f,p)
        fill("#F5F1DF");val dome=Path().apply{moveTo(33f,76f);cubicTo(30f,53f,60f,46f,68f,35f);cubicTo(76f,46f,106f,53f,104f,76f);close()};c.drawPath(dome,p)
        fill("#D6BD83");c.drawRect(67f,27f,69f,37f,p)
        fill("#BACDBD");c.drawRect(81f,80f,103f,127f,p)
        fill("#327763");val door=Path().apply{moveTo(49f,127f);lineTo(49f,101f);quadTo(49f,86f,60f,83f);quadTo(71f,86f,71f,101f);lineTo(71f,127f);close()};c.drawPath(door,p)
        fill("#8BAE9A");c.drawRoundRect(87f,92f,96f,114f,5f,5f,p)
        fill("#EBE9D9");c.drawRect(28f,127f,113f,132f,p)
        fill("#CEDBCB");c.drawRect(20f,132f,120f,137f,p)
        fill("#ADCBB7");c.drawRect(10f,137f,130f,143f,p)
        c.restoreToCount(save)
    }
    override fun setAlpha(alpha:Int) { p.alpha=alpha }
    override fun setColorFilter(colorFilter:ColorFilter?) { p.colorFilter=colorFilter }
    @Deprecated("Drawable opacity") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
