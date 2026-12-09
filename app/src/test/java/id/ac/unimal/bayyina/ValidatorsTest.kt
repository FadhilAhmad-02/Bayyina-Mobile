package id.ac.unimal.bayyina

import id.ac.unimal.bayyina.util.Validators
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ValidatorsTest {
    @Test fun emailMustBeFilledAndWellFormed() {
        assertEquals(R.string.error_required, Validators.email(" "))
        assertEquals(R.string.error_email_format, Validators.email("fadhil@"))
        assertEquals(R.string.error_email_format, Validators.email("fadhil.mail.com"))
        assertNull(Validators.email("fadhil@unimal.ac.id"))
    }

    @Test fun passwordNeedsEightCharactersAndMatchingConfirmation() {
        assertEquals(R.string.error_required, Validators.password(""))
        assertEquals(R.string.error_password_short, Validators.password("1234567"))
        assertNull(Validators.password("12345678"))
        assertEquals(R.string.error_password_mismatch, Validators.passwordConfirm("12345678", "12345679"))
        assertNull(Validators.passwordConfirm("12345678", "12345678"))
    }

    @Test fun playlistFieldsAreValidated() {
        assertEquals(R.string.error_required, Validators.playlistName(""))
        assertEquals(R.string.error_name_short, Validators.playlistName("ab"))
        assertEquals(R.string.error_too_long, Validators.playlistName("a".repeat(Validators.PLAYLIST_NAME_MAX + 1)))
        assertNull(Validators.playlistName("Hafalan Juz 30"))
        assertEquals(R.string.error_required, Validators.description("   "))
        assertEquals(R.string.error_too_long, Validators.description("x".repeat(Validators.DESCRIPTION_MAX + 1)))
    }

    @Test fun targetDateCannotBeInThePastUnlessUnchanged() {
        val today = 1_765_000_000_000L
        val yesterday = today - 86_400_000L
        assertEquals(R.string.error_date_required, Validators.targetDate(null, today))
        assertEquals(R.string.error_date_past, Validators.targetDate(yesterday, today))
        assertNull(Validators.targetDate(today, today))
        // Saat edit, tanggal lama yang sudah lewat boleh disimpan bila tidak diubah.
        assertNull(Validators.targetDate(yesterday, today, original = yesterday))
    }

    @Test fun ayahRangeMustBeNumericOrderedAndInsideSurah() {
        assertEquals(R.string.error_number, Validators.ayahRange("a", "3", 7))
        assertEquals(R.string.error_ayah_out_of_range, Validators.ayahRange("0", "3", 7))
        assertEquals(R.string.error_ayah_out_of_range, Validators.ayahRange("1", "8", 7))
        assertEquals(R.string.error_ayah_order, Validators.ayahRange("5", "2", 7))
        assertNull(Validators.ayahRange("2", "5", 7))
    }

    @Test fun cityAcceptsLettersOnly() {
        assertEquals(R.string.error_required, Validators.city(""))
        assertEquals(R.string.error_city_format, Validators.city("Kota123"))
        assertNull(Validators.city("Banda Aceh"))
    }
}
