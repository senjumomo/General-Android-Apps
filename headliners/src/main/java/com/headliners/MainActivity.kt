package com.headliners

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import com.headliners.audio.Sound
import com.headliners.game.Who
import com.headliners.ui.GameView

class MainActivity : Activity() {
    private val sound = Sound()
    private lateinit var game: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = GameView(this, sound)
        game.onRename = ::rename
        setContentView(game)
        if (Build.VERSION.SDK_INT >= 28) game.setOnApplyWindowInsetsListener { _, i -> game.cutout = i.displayCutout?.let { maxOf(it.safeInsetLeft, it.safeInsetRight).toFloat() } ?: 0f; i }
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(0) { if (!game.back()) finish() }
    }

    private fun rename(w: Who) {
        val box = EditText(this).apply { setText(game.nameOf(w)); setSingleLine(); selectAll(); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; filters = arrayOf(InputFilter.LengthFilter(12)) }
        AlertDialog.Builder(this).setTitle("Name this fighter").setView(box)
            .setPositiveButton("Save") { _, _ -> game.setName(w, box.text.toString()) }.setNegativeButton("Cancel", null)
            .setOnDismissListener { immerse() }.show()
    }

    @Deprecated("Still how back arrives before Android 13")
    override fun onBackPressed() { if (!game.back()) finish() }

    @Suppress("DEPRECATION")
    private fun immerse() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) immerse() }
    override fun onResume() { super.onResume(); sound.start() }
    override fun onPause() { game.suspendGame(); sound.stop(); super.onPause() }
}
