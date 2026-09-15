package uz.mindprotocol

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {
    private val delayMs = 1200L
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 13, 21)
        window.navigationBarColor = Color.rgb(9, 13, 21)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(9, 13, 21))
            setPadding(32, 32, 32, 32)
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.toa_logo)
            contentDescription = "TOA"
            alpha = 0f
            scaleX = 0.82f
            scaleY = 0.82f
            layoutParams = LinearLayout.LayoutParams(128, 128).apply { bottomMargin = 24 }
        }
        val company = TextView(this).apply {
            text = "TOA"
            textSize = 30f
            letterSpacing = 0.22f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            alpha = 0f
        }
        val product = TextView(this).apply {
            text = "MIND Protocol"
            textSize = 16f
            letterSpacing = 0.08f
            setTextColor(Color.rgb(165, 175, 195))
            gravity = Gravity.CENTER
            alpha = 0f
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { topMargin = 8 }
        }
        root.addView(logo)
        root.addView(company)
        root.addView(product)
        setContentView(root)
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420).start()
        company.animate().alpha(1f).setDuration(500).setStartDelay(120).start()
        product.animate().alpha(1f).setDuration(500).setStartDelay(220).start()
        handler.postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        }, delayMs)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
