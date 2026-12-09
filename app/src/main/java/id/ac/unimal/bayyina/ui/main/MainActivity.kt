package id.ac.unimal.bayyina.ui.main

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import id.ac.unimal.bayyina.R
import id.ac.unimal.bayyina.container
import id.ac.unimal.bayyina.databinding.ActivityMainBinding
import id.ac.unimal.bayyina.ui.auth.LoginActivity
import id.ac.unimal.bayyina.ui.collection.CollectionFragment
import id.ac.unimal.bayyina.ui.hadith.BooksFragment
import id.ac.unimal.bayyina.ui.home.HomeFragment
import id.ac.unimal.bayyina.ui.profile.ProfileFragment
import id.ac.unimal.bayyina.ui.quran.SurahListFragment

/** Layar utama dengan BottomNavigationView: Beranda, Al-Qur'an, Hadits, Koleksi, Akun. */
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            binding.bottomNav.selectedItemId = R.id.nav_home
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!container.auth.isLoggedIn) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        binding.bottomNav.setOnItemReselectedListener { /* tetap di tab yang sama */ }
        onBackPressedDispatcher.addCallback(this, backToHome)

        if (savedInstanceState == null) {
            val start = intent.getIntExtra(EXTRA_TAB, R.id.nav_home)
            if (start == R.id.nav_home) showTab(start) else binding.bottomNav.selectedItemId = start
        }
        // Setelah rotasi, BottomNavigationView memulihkan tab terpilih sendiri.
        binding.bottomNav.post { backToHome.isEnabled = binding.bottomNav.selectedItemId != R.id.nav_home }
    }

    private fun showTab(id: Int) {
        backToHome.isEnabled = id != R.id.nav_home
        val tag = "tab_$id"
        if (supportFragmentManager.findFragmentByTag(tag) != null) return
        val fragment: Fragment = when (id) {
            R.id.nav_quran -> SurahListFragment()
            R.id.nav_hadith -> BooksFragment()
            R.id.nav_collection -> CollectionFragment()
            R.id.nav_profile -> ProfileFragment()
            else -> HomeFragment()
        }
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(R.id.fragment_container, fragment, tag)
        }
    }

    companion object {
        const val EXTRA_TAB = "tab"
    }
}
