package id.ac.unimal.bayyina

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35])
class MainActivityTest {
    @Before fun clearSession() {
        RuntimeEnvironment.getApplication().getSharedPreferences("local_session_v1", Context.MODE_PRIVATE).edit().clear().commit()
    }
    private fun find(view: View, label: String): TextView? {
        if (view is TextView && view.text.toString() == label) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) find(view.getChildAt(i), label)?.let { return it }
        return null
    }
    private fun find(activity: Activity, label: String) = find(activity.window.decorView, label)

    @Test fun firstLaunchOpensGuestQuranInsteadOfLogin() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        assertNotNull(find(controller.get(), "Terakhir dibuka"))
        assertNotNull(find(controller.get(), "Cari nama atau nomor surah"))
        assertNull(find(controller.get(), "Assalamu’alaikum"))
        controller.pause().stop().destroy()
    }
    @Test fun loginIsStillAvailableWithoutBackend() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") })
        val activity = controller.get()
        assertNotNull(find(activity, "Assalamu’alaikum"))
        assertNotNull(find(activity, "Masuk"))
        assertNotNull(find(activity, "Pengaturan"))
        controller.pause().stop().destroy()
    }
    @Test fun registerAndBackWorkWithoutNetwork() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") })
        val activity = controller.get()
        find(activity, "Belum punya akun? Daftar")!!.performClick()
        assertNotNull(find(activity, "Buat akun Bayyina"))
        find(activity, "Sudah punya akun? Masuk")!!.performClick()
        assertNotNull(find(activity, "Masuk"))
        controller.pause().stop().destroy()
    }
    @Test fun settingsCanOpenBeforeLoginAndRestoreAfterRecreation() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup(Bundle().apply { putString("page", "login") })
        find(controller.get(), "Pengaturan")!!.performClick()
        assertNotNull(find(controller.get(), "Penyimpanan aplikasi"))
        val state = Bundle()
        controller.saveInstanceState(state).pause().stop().destroy()
        val restored = Robolectric.buildActivity(MainActivity::class.java).setup(state)
        assertNotNull(find(restored.get(), "Tersimpan di perangkat"))
        restored.pause().stop().destroy()
    }
}
