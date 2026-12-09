package id.ac.unimal.bayyina

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.GZIPInputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class ApiError(val status: Int, message: String) : Exception(message)

/** Local profiles are private to this installation, not online accounts. */
class SessionStore(context: Context) {
    val context: Context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("local_session_v1", Context.MODE_PRIVATE)
    var baseUrl: String
        get() = "local://bayyina"
        set(@Suppress("UNUSED_PARAMETER") value) {}
    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(value) { prefs.edit().putString("token", value).commit() }
    fun clear() { token = "" }
}

/** Keeps the screen contract while resolving data locally. Only prayer times use HTTP. */
class ApiClient(private val session: SessionStore) {
    companion object { private val lock = Any(); fun validBase(value: String) = value == "local://bayyina" }
    private val context = session.context
    private val content: SQLiteDatabase by lazy {
        val file = File(context.filesDir, "content-v1.sqlite")
        if (!file.exists()) {
            val temp = File(context.filesDir, "content-v1.tmp")
            GZIPInputStream(context.assets.open("content/content.sqlite.bin")).use { input -> temp.outputStream().use { input.copyTo(it) } }
            check(temp.renameTo(file)) { "Tidak dapat menyiapkan bacaan di perangkat." }
        }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
    }
    private val db: SQLiteDatabase by lazy {
        context.openOrCreateDatabase("profiles-v1.sqlite", Context.MODE_PRIVATE, null).apply {
            execSQL("CREATE TABLE IF NOT EXISTS profiles(id INTEGER PRIMARY KEY AUTOINCREMENT,email TEXT UNIQUE NOT NULL,name TEXT NOT NULL,salt TEXT NOT NULL,password TEXT NOT NULL,token TEXT,points INTEGER NOT NULL DEFAULT 0)")
            execSQL("CREATE TABLE IF NOT EXISTS entries(id INTEGER PRIMARY KEY AUTOINCREMENT,owner INTEGER NOT NULL,kind TEXT NOT NULL,parent INTEGER NOT NULL DEFAULT 0,json TEXT NOT NULL)")
            execSQL("CREATE INDEX IF NOT EXISTS owner_entries ON entries(owner,kind,parent)")
        }
    }
    private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().apply { pairs.forEach { put(it.first, it.second) } }
    private fun ok(data: Any = JSONObject()) = obj("data" to data)
    private fun fail(message: String, code: Int = 422): Nothing = throw ApiError(code, message)
    private fun rows(database: SQLiteDatabase, sql: String, vararg args: String): JSONArray = JSONArray().apply {
        database.rawQuery(sql, args).use { c -> while (c.moveToNext()) put(JSONObject(c.getString(0))) }
    }
    private fun one(database: SQLiteDatabase, sql: String, vararg args: String): JSONObject = rows(database, sql, *args).optJSONObject(0) ?: fail("Data tidak ditemukan.", 404)
    private fun surah(number: Int) = one(content, "SELECT json FROM surahs WHERE number=?", number.toString())
    private fun ayah(s: Int, a: Int) = one(content, "SELECT json FROM ayahs WHERE surah=? AND number=?", s.toString(), a.toString())
    private fun profile(id: Long): JSONObject {
        db.rawQuery("SELECT id,name,email,points FROM profiles WHERE id=?", arrayOf(id.toString())).use { c ->
            if (!c.moveToFirst()) fail("Profil tidak ditemukan.", 401)
            val photo = File(context.filesDir, "profile-$id.jpg")
            return obj("id" to c.getLong(0), "name" to c.getString(1), "email" to c.getString(2), "points" to c.getInt(3), "photo_url" to if (photo.exists()) photo.path else "", "profile_photo" to if (photo.exists()) photo.name else "")
        }
    }
    private fun owner(token: String): Long {
        if (token.isEmpty() || token != session.token) fail("Masuk ke profil lokal terlebih dahulu.", 401)
        db.rawQuery("SELECT id FROM profiles WHERE token=?", arrayOf(token)).use { if (it.moveToFirst()) return it.getLong(0) }
        fail("Sesi telah berakhir. Silakan masuk lagi.", 401)
    }
    private fun hash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, 120000, 256)
        return try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    private fun encoded(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun entries(uid: Long, kind: String, parent: Long = 0) = rows(db, "SELECT json FROM entries WHERE owner=? AND kind=? AND parent=? ORDER BY id", uid.toString(), kind, parent.toString())
    private fun entry(uid: Long, kind: String, id: Long) = one(db, "SELECT json FROM entries WHERE owner=? AND kind=? AND id=?", uid.toString(), kind, id.toString())
    private fun insert(uid: Long, kind: String, value: JSONObject, parent: Long = 0): JSONObject {
        val values = ContentValues().apply { put("owner", uid); put("kind", kind); put("parent", parent); put("json", value.toString()) }
        val id = db.insertOrThrow("entries", null, values)
        value.put("id", id); if (kind == "playlist") value.put("playlist_id", id)
        db.execSQL("UPDATE entries SET json=? WHERE id=?", arrayOf(value.toString(), id))
        return value
    }
    private fun remove(uid: Long, kind: String, id: Long) { entry(uid, kind, id); db.delete("entries", "owner=? AND kind=? AND id=?", arrayOf(uid.toString(), kind, id.toString())) }

    @Suppress("UNUSED_PARAMETER")
    fun call(path: String, method: String = "GET", body: JSONObject? = null, base: String = session.baseUrl, authToken: String = session.token): JSONObject {
        // Network requests never hold the local database lock.
        if (path.startsWith("prayers?")) return prayers(path)
        return synchronized(lock) { local(path, method, body ?: JSONObject(), authToken) }
    }
    private fun local(path: String, method: String, b: JSONObject, token: String): JSONObject {
        val p = path.substringBefore('?').split('/')
        if (path == "health") return ok(obj("mode" to "local"))
        if (path == "register" || path == "login") {
            val email = b.optString("email").trim().lowercase(java.util.Locale.ROOT)
            val password = b.optString("password")
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) fail("Alamat email tidak valid.")
            var uid: Long
            if (path == "register") {
                val name = b.optString("name").trim()
                if (name.isBlank() || name.length > 100) fail("Nama harus diisi, maksimal 100 karakter.")
                if (password.length < 8 || password.length > 256 || password != b.optString("password_confirmation")) fail("Password minimal 8 karakter dan harus sama.")
                db.rawQuery("SELECT id FROM profiles WHERE email=?", arrayOf(email)).use { if (it.moveToFirst()) fail("Email sudah dipakai oleh profil di perangkat ini.") }
                val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                uid = db.insertOrThrow("profiles", null, ContentValues().apply { put("name", name); put("email", email); put("salt", encoded(salt)); put("password", encoded(hash(password, salt))) })
            } else {
                if (password.length > 256) fail("Email atau password salah.")
                db.rawQuery("SELECT id,salt,password FROM profiles WHERE email=?", arrayOf(email)).use { c ->
                    if (!c.moveToFirst() || !MessageDigest.isEqual(hash(password, Base64.decode(c.getString(1), Base64.NO_WRAP)), Base64.decode(c.getString(2), Base64.NO_WRAP))) fail("Email atau password salah.")
                    uid = c.getLong(0)
                }
            }
            val newToken = UUID.randomUUID().toString()
            db.execSQL("UPDATE profiles SET token=? WHERE id=?", arrayOf(newToken, uid))
            session.token = newToken
            return ok(obj("token" to newToken, "user" to profile(uid)))
        }
        if (path == "surahs") return ok(rows(content, "SELECT json FROM surahs ORDER BY number"))
        if (p[0] == "surahs") {
            val s = p.getOrNull(1)?.toIntOrNull() ?: fail("Surah tidak valid.")
            if (p.size == 5 && p[2] == "ayahs" && p[4] == "audio") {
                owner(token)
                val a = p[3].toIntOrNull() ?: fail("Nomor ayat tidak valid.")
                val verse = ayah(s, a)
                val fallback = String.format(java.util.Locale.ROOT, "https://everyayah.com/data/Alafasy_128kbps/%03d%03d.mp3", s, a)
                return ok(obj("url" to verse.getString("audio"), "fallback_url" to fallback))
            }
            val verses = rows(content, "SELECT json FROM ayahs WHERE surah=? ORDER BY number", s.toString())
            for (i in 0 until verses.length()) verses.getJSONObject(i).apply { put("audio_available", optString("audio").startsWith("https://")); remove("audio") }
            return ok(obj("surah" to surah(s), "ayahs" to verses, "audio_requires_login" to true))
        }
        if (p[0] == "books") {
            if (p.size == 1) return ok(rows(content, "SELECT json FROM books ORDER BY id"))
            val book = one(content, "SELECT json FROM books WHERE id=?", p[1])
            val page = path.substringAfter("page=", "1").toIntOrNull()?.coerceIn(1, 10000) ?: 1
            val verses = rows(content, "SELECT json FROM hadiths WHERE book=? ORDER BY number LIMIT 20 OFFSET ?", p[1], ((page - 1) * 20).toString())
            return ok(book.put("hadiths", verses).put("has_more", page * 20 < book.getInt("available")))
        }
        val uid = owner(token)
        when (p[0]) {
            "logout" -> { db.execSQL("UPDATE profiles SET token=NULL WHERE id=?", arrayOf(uid)); session.clear(); return ok() }
            "me" -> {
                if (p.getOrNull(1) == "photo") {
                    val raw = b.optString("image"); if (raw.length > 2800000) fail("Foto terlalu besar, maksimal 2 MB.")
                    val bytes = runCatching { Base64.decode(raw, Base64.DEFAULT) }.getOrElse { fail("Foto tidak valid.") }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (opts.outWidth !in 1..2000 || opts.outHeight !in 1..2000) fail("Ukuran foto tidak valid.")
                    val file = File(context.filesDir, "profile-$uid.jpg"); val temp = File(context.filesDir, "profile-$uid.tmp")
                    temp.writeBytes(bytes); if (!temp.renameTo(file)) fail("Foto gagal disimpan.")
                } else if (method == "PUT") {
                    val name = b.optString("name").trim(); if (name.isEmpty() || name.length > 100) fail("Nama harus diisi, maksimal 100 karakter.")
                    db.execSQL("UPDATE profiles SET name=? WHERE id=?", arrayOf(name, uid))
                }
                return ok(profile(uid))
            }
            "bookmarks" -> {
                if (method == "DELETE") { remove(uid, "bookmark", p[1].toLong()); return ok() }
                if (method == "POST") {
                    val s = surah(b.optInt("number")); val url = "surahs/${s.getInt("number")}"
                    val existing = entries(uid, "bookmark")
                    for (i in 0 until existing.length()) if (existing.getJSONObject(i).optString("url") == url) return ok(existing.getJSONObject(i))
                    return ok(insert(uid, "bookmark", obj("surah_name" to s.getString("english_name"), "text_arab" to s.getString("name"), "url" to url)))
                }
                return ok(entries(uid, "bookmark"))
            }
            "playlists" -> {
                if (p.size == 1) {
                    if (method == "POST") {
                        val name = b.optString("name_playlist").trim(); if (name.isEmpty() || name.length > 100 || b.optString("deskripsi").length > 1000) fail("Isi nama playlist (maksimal 100 karakter) dan deskripsi maksimal 1.000 karakter.")
                        return ok(insert(uid, "playlist", obj("name_playlist" to name, "deskripsi" to b.optString("deskripsi"))))
                    }
                    val list = entries(uid, "playlist"); for (i in 0 until list.length()) list.getJSONObject(i).apply { put("items_count", entries(uid, "item", getLong("id")).length()) }
                    return ok(list)
                }
                val id = p[1].toLong(); val playlist = entry(uid, "playlist", id)
                if (p.size >= 3) {
                    if (method == "DELETE") {
                        val itemId = p[3].toLong()
                        val items = entries(uid, "item", id)
                        if ((0 until items.length()).none { items.getJSONObject(it).getLong("id") == itemId }) fail("Bacaan tidak ditemukan.", 404)
                        remove(uid, "item", itemId); return ok()
                    }
                    val type = b.optString("type"); val ref = b.optString("reference")
                    val value = reading(type, ref)
                    val items = entries(uid, "item", id)
                    for (i in 0 until items.length()) items.getJSONObject(i).let { if (it.optString("type") == type && it.optString("reference") == ref) return ok(it) }
                    return ok(insert(uid, "item", obj("type" to type, "reference" to ref), id).put("content", value))
                }
                if (method == "DELETE") {
                    db.beginTransaction(); try { remove(uid, "playlist", id); db.delete("entries", "owner=? AND kind='item' AND parent=?", arrayOf(uid.toString(), id.toString())); db.setTransactionSuccessful() } finally { db.endTransaction() }; return ok()
                }
                val items = entries(uid, "item", id)
                for (i in 0 until items.length()) items.getJSONObject(i).apply { put("content", reading(getString("type"), getString("reference"))) }
                return ok(playlist.put("items", items))
            }
            "quiz" -> {
                if (p.size == 1) {
                    db.delete("entries", "owner=? AND kind='quiz'", arrayOf(uid.toString()))
                    val options = JSONArray()
                    val locations = mutableListOf<Pair<Int, Int>>()
                    content.rawQuery("SELECT surah,number,json FROM ayahs ORDER BY RANDOM() LIMIT 4", null).use { c ->
                        while (c.moveToNext()) { locations.add(c.getInt(0) to c.getInt(1)); options.put(JSONObject(c.getString(2))) }
                    }
                    val choices = JSONArray(); val refs = mutableListOf<String>()
                    for (i in 0..3) {
                        val a = options.getJSONObject(i)
                        val global = a.getInt("number_ayahs")
                        val location = locations[i]
                        val label = "${surah(location.first).getString("english_name")} : ${location.second}"
                        choices.put(obj("id" to global, "label" to label)); refs.add(label)
                    }
                    val correct = SecureRandom().nextInt(4); val a = options.getJSONObject(correct)
                    val pending = insert(uid, "quiz", obj("answer" to a.getInt("number_ayahs"), "label" to refs[correct], "choices" to choices))
                    return ok(obj("id" to pending.getLong("id").toString(), "arab" to a.getString("text_arab"), "choices" to choices, "points" to profile(uid).getInt("points")))
                }
                val id = b.optString("quiz_id").toLongOrNull() ?: fail("Soal tidak valid.")
                val q = entry(uid, "quiz", id); val choice = b.optInt("choice_id", -1)
                val choices = q.getJSONArray("choices"); if ((0 until choices.length()).none { choices.getJSONObject(it).getInt("id") == choice }) fail("Pilih jawaban yang tersedia.")
                val correct = choice == q.getInt("answer")
                db.beginTransaction(); try { remove(uid, "quiz", id); db.execSQL("UPDATE profiles SET points=MAX(0,points+?) WHERE id=?", arrayOf(if (correct) 5 else -1, uid)); db.setTransactionSuccessful() } finally { db.endTransaction() }
                return ok(obj("correct" to correct, "answer" to q.getString("label"), "points" to profile(uid).getInt("points")))
            }
            "recommendation" -> {
                val refs = mapOf("anger" to (3 to 134), "contempt" to (49 to 11), "disgust" to (41 to 34), "fear" to (3 to 173), "happy" to (14 to 7), "neutral" to (13 to 28), "sad" to (94 to 5), "surprise" to (3 to 190))
                val ref = refs[b.optString("emotion")] ?: fail("Ekspresi tidak dikenal.")
                return obj("recommendation" to ("${surah(ref.first).getString("english_name")} ${ref.second}\n\n" + reading("ayat", "Surah ${ref.first}:${ref.second}")))
            }
        }
        fail("Fitur tidak ditemukan.", 404)
    }
    private fun reading(type: String, ref: String): String {
        if (type == "surah") {
            val number = ref.removePrefix("Surah ").toIntOrNull() ?: fail("Surah tidak valid.")
            val data = surah(number)
            return data.getString("english_name") + " · " + data.getInt("number_of_ayahs") + " ayat"
        }
        if (type == "ayat") {
            val match = Regex("Surah (\\d+):(\\d+)").matchEntire(ref) ?: fail("Referensi ayat tidak valid.")
            val a = ayah(match.groupValues[1].toInt(), match.groupValues[2].toInt()); return a.getString("text_arab") + "\n\n" + a.getString("text_indo")
        }
        if (type == "hadist") {
            val parts = ref.split(':'); if (parts.size != 2) fail("Referensi hadis tidak valid.")
            val a = one(content, "SELECT json FROM hadiths WHERE book=? AND number=?", parts[0], parts[1]); return a.getString("arab") + "\n\n" + a.getString("id")
        }
        fail("Jenis bacaan tidak valid.")
    }
    private fun prayers(path: String): JSONObject {
        val city = "Lhokseumawe"
        val date = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Jakarta")).format(java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy"))
        if (city.isEmpty() || city.length > 100) fail("Nama kota tidak valid.")
        val connection = URL("https://api.aladhan.com/v1/timingsByCity/$date?city=${URLEncoder.encode(city, "UTF-8")}&country=Indonesia&method=20&timezonestring=Asia%2FJakarta").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12000; connection.readTimeout = 15000; connection.instanceFollowRedirects = false
            if (connection.responseCode != 200) fail("Jadwal salat belum tersedia. Periksa nama kota dan coba lagi.", 503)
            val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            if (response.optInt("code") != 200) fail("Jadwal salat belum tersedia.", 503)
            return ok(response.getJSONObject("data"))
        } catch (e: ApiError) { throw e } catch (_: Exception) { fail("Jadwal salat membutuhkan internet. Periksa koneksi lalu coba lagi.", 503) }
        finally { connection.disconnect() }
    }
}
