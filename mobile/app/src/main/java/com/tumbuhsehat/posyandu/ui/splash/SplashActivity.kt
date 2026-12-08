package com.tumbuhsehat.posyandu.ui.splash

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivitySplashBinding
import com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity
import com.tumbuhsehat.posyandu.ui.login.LoginActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        startSubtleAnimation()
        evaluateSessionAndNavigate()
    }

    private fun startSubtleAnimation() {
        binding.layoutLogoContainer.alpha = 0f
        binding.layoutLogoContainer.scaleX = 0.92f
        binding.layoutLogoContainer.scaleY = 0.92f

        binding.layoutLogoContainer.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(1200)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .start()
    }

    private fun evaluateSessionAndNavigate() {
        lifecycleScope.launch {
            delay(1200)
            val session = SessionManager(this@SplashActivity)
            if (session.isLoggedIn && !session.token.isNullOrBlank()) {
                startActivity(Intent(this@SplashActivity, DashboardActivity::class.java))
            } else {
                startActivity(Intent(this@SplashActivity, LoginActivity::class.java))
            }
            finish()
        }
    }
}
