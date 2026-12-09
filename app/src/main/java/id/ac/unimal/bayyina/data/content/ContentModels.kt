package id.ac.unimal.bayyina.data.content

/** Surah dari database bacaan bawaan aplikasi. */
data class Surah(
    val number: Int,
    val latinName: String,
    val arabicName: String,
    val meaning: String,
    val ayahCount: Int
)

data class Ayah(
    val surah: Int,
    val number: Int,
    val arabic: String,
    val translation: String,
    val audioUrl: String
) {
    /** Referensi yang dipakai di playlist, misalnya "2:255". */
    val reference: String get() = "$surah:$number"
}

data class HadithBook(val id: String, val name: String, val available: Int)

data class Hadith(val book: String, val number: Int, val arabic: String, val translation: String) {
    val reference: String get() = "$book:$number"
}
