package dev.sks.tvlauncher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min

class HomeActivity : Activity() {
    private lateinit var row: LinearLayout
    private lateinit var label: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        row = findViewById(R.id.favourites)
        label = findViewById(R.id.label)
        showFavourites()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        row.getChildAt(0)?.requestFocus()
    }

    @Deprecated("Home screen has nowhere to go back to.")
    override fun onBackPressed() = Unit

    private fun showFavourites() {
        row.removeAllViews()
        val gap = dp(24)
        val slots = Apps.MAX_FAVS
        val tileW = min(dp(260), (resources.displayMetrics.widthPixels - dp(128) - gap * (slots - 1)) / slots)
        Apps.favourites(this).forEachIndexed { i, app ->
            row.addView(tile(app), LinearLayout.LayoutParams(tileW, tileW * 9 / 16).apply {
                if (i > 0) marginStart = gap
            })
        }
        row.getChildAt(0)?.requestFocus()
    }

    private fun tile(app: App) = ImageView(this).apply {
        setImageDrawable(app.banner ?: app.icon)
        scaleType = if (app.banner != null) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.tile_bg)
        dp(5).let { setPadding(it, it, it, it) }
        isFocusable = true
        contentDescription = app.label
        setOnClickListener { Apps.launch(this@HomeActivity, app.pkg) }
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            val s = if (focused) 1.08f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(150).withLayer().start()
            if (focused) label.text = app.label
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
