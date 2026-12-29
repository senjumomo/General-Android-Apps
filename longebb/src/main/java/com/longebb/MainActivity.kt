package com.longebb

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import com.longebb.audio.Sound
import com.longebb.ui.GameView

class MainActivity : Activity() {
    private val sound = Sound()
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = GameView(this, resources.getFont(R.font.londrina_solid), sound)
        setContentView(game)
        if (Build.VERSION.SDK_INT >= 28) game.setOnApplyWindowInsetsListener { _, insets ->
            game.cutout = insets.displayCutout?.let { maxOf(it.safeInsetLeft, it.safeInsetRight).toFloat() } ?: 0f
            insets
        }
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { if (!game.back()) finish() }
    }

    @Deprecated("Still how back arrives before Android 13")
    override fun onBackPressed() { if (!game.back()) finish() }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onResume() { super.onResume(); sound.start() }

    override fun onPause() { game.suspendGame(); sound.stop(); super.onPause() }
}
