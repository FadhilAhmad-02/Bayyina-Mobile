package id.ac.unimal.bayyina.data.content

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Membaca Al-Qur'an, terjemahan, dan hadis dari database SQLite bawaan (assets).
 * Database disalin sekali ke penyimpanan internal lalu dibuka hanya-baca.
 * Semua fungsi bersifat blocking: panggil dari Dispatchers.IO.
 */
class ContentRepository(context: Context) {
    private val appContext = context.applicationContext
    private val lock = Any()
    @Volatile private var database: SQLiteDatabase? = null

    private fun db(): SQLiteDatabase = database ?: synchronized(lock) {
        database ?: open().also { database = it }
    }

    private fun open(): SQLiteDatabase {
        val file = File(appContext.filesDir, "content-v1.sqlite")
        if (!file.exists()) {
            val temp = File(appContext.filesDir, "content-v1.tmp")
            GZIPInputStream(appContext.assets.open("content/content.sqlite.bin")).use { input ->
                temp.outputStream().use { input.copyTo(it) }
            }
            check(temp.renameTo(file)) { "Database bacaan gagal disiapkan." }
        }
        return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    private inline fun <T> query(sql: String, args: Array<String>, map: (JSONObject, android.database.Cursor) -> T): List<T> {
        val result = mutableListOf<T>()
        db().rawQuery(sql, args).use { c ->
            while (c.moveToNext()) result.add(map(JSONObject(c.getString(0)), c))
        }
        return result
    }

    private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

    private fun toSurah(j: JSONObject) = Surah(
        number = j.getInt("number"),
        latinName = j.text("english_name"),
        arabicName = j.text("name"),
        meaning = j.text("english_name_translation"),
        ayahCount = j.getInt("number_of_ayahs")
    )

    fun surahs(): List<Surah> = query("SELECT json FROM surahs ORDER BY number", emptyArray()) { j, _ -> toSurah(j) }

    fun surah(number: Int): Surah =
        query("SELECT json FROM surahs WHERE number=?", arrayOf(number.toString())) { j, _ -> toSurah(j) }.firstOrNull()
            ?: throw NoSuchElementException("Surah $number tidak ditemukan.")

    fun ayahs(surah: Int): List<Ayah> =
        query("SELECT json, surah FROM ayahs WHERE surah=? ORDER BY number", arrayOf(surah.toString())) { j, c ->
            toAyah(j, c.getInt(1))
        }

    fun ayah(surah: Int, number: Int): Ayah =
        query("SELECT json, surah FROM ayahs WHERE surah=? AND number=?", arrayOf(surah.toString(), number.toString())) { j, c ->
            toAyah(j, c.getInt(1))
        }.firstOrNull() ?: throw NoSuchElementException("Ayat $surah:$number tidak ditemukan.")

    /** Ayat acak untuk kuis. */
    fun randomAyahs(count: Int): List<Ayah> =
        query("SELECT json, surah FROM ayahs ORDER BY RANDOM() LIMIT ?", arrayOf(count.toString())) { j, c ->
            toAyah(j, c.getInt(1))
        }

    private fun toAyah(j: JSONObject, surah: Int) = Ayah(
        surah = surah,
        number = j.getInt("number_in_surah"),
        arabic = j.text("text_arab").removePrefix("﻿"),
        translation = j.text("text_indo"),
        audioUrl = j.text("audio")
    )

    fun books(): List<HadithBook> = query("SELECT json FROM books ORDER BY id", emptyArray()) { j, _ ->
        HadithBook(j.getString("id"), j.text("name"), j.optInt("available"))
    }

    fun book(id: String): HadithBook =
        query("SELECT json FROM books WHERE id=?", arrayOf(id)) { j, _ -> HadithBook(j.getString("id"), j.text("name"), j.optInt("available")) }
            .firstOrNull() ?: throw NoSuchElementException("Kitab tidak ditemukan.")

    fun hadiths(book: String, page: Int, pageSize: Int = PAGE_SIZE): List<Hadith> =
        query(
            "SELECT json FROM hadiths WHERE book=? ORDER BY number LIMIT ? OFFSET ?",
            arrayOf(book, pageSize.toString(), (page * pageSize).toString())
        ) { j, _ -> Hadith(book, j.getInt("number"), j.text("arab"), j.text("id")) }

    fun hadith(book: String, number: Int): Hadith =
        query("SELECT json FROM hadiths WHERE book=? AND number=?", arrayOf(book, number.toString())) { j, _ ->
            Hadith(book, j.getInt("number"), j.text("arab"), j.text("id"))
        }.firstOrNull() ?: throw NoSuchElementException("Hadis tidak ditemukan.")

    companion object {
        const val PAGE_SIZE = 20
        const val FALLBACK_AUDIO = "https://everyayah.com/data/Alafasy_128kbps/%03d%03d.mp3"
    }
}
