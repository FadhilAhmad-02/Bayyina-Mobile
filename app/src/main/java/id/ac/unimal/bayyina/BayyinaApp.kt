package id.ac.unimal.bayyina

import android.app.Application
import android.content.Context
import id.ac.unimal.bayyina.data.content.ContentRepository
import id.ac.unimal.bayyina.data.local.AppDatabase
import id.ac.unimal.bayyina.data.prayer.PrayerReminder
import id.ac.unimal.bayyina.data.prayer.PrayerRepository
import id.ac.unimal.bayyina.data.repository.AuthRepository
import id.ac.unimal.bayyina.data.repository.CollectionRepository
import id.ac.unimal.bayyina.util.AppPreferences

/** Service locator sederhana: satu instance repository untuk seluruh aplikasi. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val auth by lazy { AuthRepository() }
    val content by lazy { ContentRepository(appContext) }
    val database by lazy { AppDatabase.create(appContext) }
    val collection by lazy { CollectionRepository(database, auth) }
    val prayer by lazy { PrayerRepository(appContext) }
    val preferences by lazy { AppPreferences(appContext) }
}

class BayyinaApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.preferences.applyTheme()
        PrayerReminder.createChannel(this)
    }
}

val Context.container: AppContainer get() = (applicationContext as BayyinaApp).container
