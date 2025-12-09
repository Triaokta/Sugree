package com.dicoding.sugree

import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.dicoding.sugree.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val fragments = mutableMapOf<Int, Fragment>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Performance optimizations
        window.apply {
            setFlags(
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            )
            setBackgroundDrawable(null)
        }

        // Initialize fragments
        if (savedInstanceState == null) {
            fragments[R.id.navigation_home] = HomeFragment()
            fragments[R.id.navigation_profile] = ProfileFragment()
            fragments[R.id.navigation_history] = RiwayatFragment()

            supportFragmentManager.beginTransaction()
                .setReorderingAllowed(true)
                .add(R.id.fragment_container, fragments[R.id.navigation_home]!!)
                .commitNowAllowingStateLoss()
        }

        // Setup navigation
        binding.bottomNavigation.setOnItemSelectedListener { item ->
            fragments[item.itemId]?.let { fragment ->
                supportFragmentManager.beginTransaction()
                    .setReorderingAllowed(true)
                    .replace(R.id.fragment_container, fragment)
                    .commitNowAllowingStateLoss()
                true
            } ?: false
        }
    }

    override fun onDestroy() {
        fragments.clear()
        super.onDestroy()
    }
}