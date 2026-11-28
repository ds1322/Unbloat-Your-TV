package dev.sks.tvlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.TransitionDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar
import java.util.Collections

class HomeActivity : Activity() {
    private lateinit var home: View
    private lateinit var row: LinearLayout
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var backdrop: ImageView
    private lateinit var status: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var appsPanel: View
    private lateinit var appsTitle: TextView
    private lateinit var appsSubtitle: TextView
    private lateinit var appsGrid: GridLayout
    private var favs = mutableListOf<Tile>()
    private var picking = false
    private var currentBackdrop: Drawable? = null
    private val backdrops = HashMap<String, Drawable>()
    private val ease = DecelerateInterpolator()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.data?.schemeSpecificPart == packageName) return
            backdrops.clear()
            showFavourites(focus = row.indexOfChild(row.focusedChild))
            if (appsPanel.visibility == View.VISIBLE) showApps(picking)
        }
    }

    private val net by lazy { getSystemService(ConnectivityManager::class.java) }
    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(n: Network, caps: NetworkCapabilities) = setStatus(caps)
        override fun onLost(n: Network) = setStatus(null)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        home = findViewById(R.id.home)
        row = findViewById(R.id.favourites)
        title = findViewById(R.id.title)
        subtitle = findViewById(R.id.subtitle)
        backdrop = findViewById(R.id.backdrop)
        status = findViewById(R.id.status)
        statusIcon = findViewById(R.id.status_icon)
        appsPanel = findViewById(R.id.apps_panel)
        appsTitle = findViewById(R.id.apps_title)
        appsSubtitle = findViewById(R.id.apps_subtitle)
        appsGrid = findViewById(R.id.apps_grid)

        dock(R.id.all_apps, R.string.all_apps, R.string.all_apps_hint) { showApps(pick = false) }
        dock(R.id.inputs, R.string.inputs, R.string.inputs_hint) { chooseInput() }
        dock(R.id.settings, R.string.settings, R.string.settings_hint) {
            Tiles.start(this, Intent(Settings.ACTION_SETTINGS))
        }

        registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        showFavourites()
    }

    override fun onStart() {
        super.onStart()
        setStatus(null)
        net.registerDefaultNetworkCallback(netCallback, Handler(mainLooper))
    }

    override fun onResume() {
        super.onResume()
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        findViewById<TextView>(R.id.greeting).setText(
            when (h) {
                in 5..11 -> R.string.morning
                in 12..16 -> R.string.afternoon
                in 17..21 -> R.string.evening
                else -> R.string.night
            }
        )
    }

    override fun onStop() {
        net.unregisterNetworkCallback(netCallback)
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (appsPanel.visibility == View.VISIBLE) hideApps() else row.getChildAt(0)?.requestFocus()
    }

    @Deprecated("Home screen has nowhere to go back to.")
    override fun onBackPressed() {
        if (appsPanel.visibility == View.VISIBLE) hideApps()
    }

    private fun setStatus(caps: NetworkCapabilities?) {
        val name = when {
            caps == null -> null
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> getString(R.string.wifi)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> getString(R.string.ethernet)
            else -> getString(R.string.online)
        }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        status.text = when {
            name == null -> getString(R.string.offline)
            online -> name
            else -> getString(R.string.no_internet, name)
        }
        statusIcon.setColorFilter(getColor(if (online) R.color.text else R.color.warn))
    }

    // Favourites row

    private fun showFavourites(focus: Int = 0) {
        favs = Tiles.favourites(this).toMutableList()
        renderFavourites(focus)
    }

    // focus < 0: leave focus wherever it is (e.g. on the dock).
    private fun renderFavourites(focus: Int) {
        row.removeAllViews()
        val w = dp(TILE_W)
        val views = favs.mapIndexed { i, t ->
            tileView(t, ::focusTile, onClick = { Tiles.open(this, t.id) }, onLongClick = { editFavourite(i) })
        }.toMutableList()
        if (favs.size < Tiles.MAX_FAVS) {
            val add = Tile("add", getString(R.string.add), getString(R.string.add_hint), getDrawable(R.drawable.ic_add)!!, false)
            views += tileView(add, ::focusTile, onClick = { showApps(pick = true) })
        }
        views.forEachIndexed { i, v ->
            row.addView(v, LinearLayout.LayoutParams(w, w * 9 / 16).apply { if (i > 0) marginStart = dp(GAP) })
        }
        if (focus >= 0) row.getChildAt(focus.coerceAtMost(row.childCount - 1))?.requestFocus()
    }

    private fun focusTile(t: Tile) {
        title.text = t.label
        subtitle.text = t.subtitle
        setBackdrop(t)
    }

    private fun editFavourite(i: Int) {
        val options = arrayOf(getString(R.string.move_left), getString(R.string.move_right), getString(R.string.remove))
        dialog().setTitle(favs[i].label).setItems(options) { _, which ->
            var focus = i
            when (which) {
                0 -> if (i > 0) Collections.swap(favs, i, --focus)
                1 -> if (i < favs.lastIndex) Collections.swap(favs, i, ++focus)
                2 -> favs.removeAt(i)
            }
            Tiles.saveFavourites(this, favs.map { it.id })
            renderFavourites(focus)
        }.show()
    }

    // All apps panel; pick = choosing something to pin

    private fun showApps(pick: Boolean) {
        picking = pick
        appsTitle.setText(if (pick) R.string.add_to_home else R.string.all_apps)
        appsSubtitle.text = ""
        appsGrid.removeAllViews()
        val pinned = favs.map { it.id }.toSet()
        val inputs = if (pick) Tiles.inputs(this).map { it.name }.distinct().mapNotNull { Tiles.input(this, it) } else emptyList()
        val w = (resources.displayMetrics.widthPixels - dp(56 * 2) - dp(GAP) * appsGrid.columnCount) / appsGrid.columnCount
        (inputs + Tiles.apps(this)).filter { !pick || it.id !in pinned }.forEach { t ->
            val v = tileView(t, { appsSubtitle.text = it.label; setBackdrop(it) },
                onClick = { if (pick) addFavourite(t) else Tiles.open(this, t.id) },
                onLongClick = if (pick) null else ({ appMenu(t) }))
            appsGrid.addView(v, GridLayout.LayoutParams().apply {
                width = w; height = w * 9 / 16
                setMargins(0, 0, dp(GAP), dp(GAP))
            })
        }
        home.visibility = View.GONE
        appsPanel.visibility = View.VISIBLE
        appsGrid.getChildAt(0)?.requestFocus()
    }

    private fun hideApps() {
        appsPanel.visibility = View.GONE
        appsGrid.removeAllViews()
        home.visibility = View.VISIBLE
        row.getChildAt(0)?.requestFocus()
    }

    private fun addFavourite(t: Tile) {
        favs += t
        Tiles.saveFavourites(this, favs.map { it.id })
        hideApps()
        renderFavourites(favs.lastIndex)
    }

    private fun appMenu(t: Tile) {
        val canAdd = favs.size < Tiles.MAX_FAVS && favs.none { it.id == t.id }
        val options = listOfNotNull(getString(R.string.add_to_home).takeIf { canAdd }, getString(R.string.app_info))
        dialog().setTitle(t.label).setItems(options.toTypedArray()) { _, which ->
            if (canAdd && which == 0) addFavourite(t)
            else Tiles.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", t.id, null)))
        }.show()
    }

    // One entry per port; a CEC device name (e.g. PlayStation 5) replaces the bare port.
    private fun chooseInput() {
        val inputs = Tiles.inputs(this).groupBy { it.port }.map { (port, list) ->
            list.lastOrNull { it.name != port }?.let { "$port  ·  ${it.name}" to it.name } ?: (port to port)
        }
        if (inputs.isEmpty()) {
            Toast.makeText(this, R.string.no_inputs, Toast.LENGTH_SHORT).show()
            return
        }
        dialog().setTitle(R.string.inputs).setItems(inputs.map { it.first }.toTypedArray()) { _, which ->
            Tiles.open(this, "input:" + inputs[which].second)
        }.show()
    }

    // Ambient backdrop

    private fun setBackdrop(t: Tile) {
        val next = backdrops.getOrPut(t.id) { glow(vivid(t)) }
        if (next === currentBackdrop) return
        val from = currentBackdrop ?: ColorDrawable(getColor(R.color.bg))
        currentBackdrop = next
        backdrop.setImageDrawable(TransitionDrawable(arrayOf(from, next)).apply {
            isCrossFadeEnabled = true
            startTransition(400)
        })
    }

    private fun glow(colour: Int) = GradientDrawable().apply {
        gradientType = GradientDrawable.RADIAL_GRADIENT
        colors = intArrayOf(colour, getColor(R.color.bg))
        setGradientCenter(0.85f, 0.05f)
        gradientRadius = resources.displayMetrics.widthPixels * 0.85f
    }

    // Most saturated-and-bright pixel of the art, capped so the glow never washes out the text.
    private fun vivid(t: Tile): Int {
        val bmp = Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888)
        val d = t.art.constantState?.newDrawable(resources)?.mutate() ?: t.art
        d.setBounds(0, 0, 24, 14)
        d.draw(Canvas(bmp))
        val hsv = FloatArray(3)
        var best = FloatArray(3)
        var bestScore = -1f
        for (x in 0 until 24) for (y in 0 until 14) {
            val px = bmp.getPixel(x, y)
            if (Color.alpha(px) < 128) continue
            Color.colorToHSV(px, hsv)
            val score = hsv[1] * hsv[2]
            if (score > bestScore) { bestScore = score; best = hsv.copyOf() }
        }
        bmp.recycle()
        if (bestScore < 0.15f) return 0xFF3A3F4B.toInt()
        best[1] = best[1].coerceAtMost(0.9f)
        best[2] = best[2].coerceAtMost(0.7f)
        return Color.HSVToColor(best)
    }

    // Views

    private fun tileView(
        t: Tile, onFocus: (Tile) -> Unit, onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    ) = ImageView(this).apply {
        setImageDrawable(t.art)
        scaleType = if (t.crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        if (!t.crop) dp(22).let { setPadding(it, it, it, it) }
        setBackgroundResource(R.drawable.tile_shape)
        foreground = getDrawable(R.drawable.tile_ring)
        clipToOutline = true
        alpha = DIM
        isFocusable = true
        contentDescription = t.label
        setOnClickListener { onClick() }
        onLongClick?.let { setOnKeyListener(holdOk(it)) }
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            pop(v, focused, 1.15f, DIM)
            if (focused) onFocus(t)
        }
    }

    private fun dock(id: Int, name: Int, hint: Int, onClick: () -> Unit) = findViewById<View>(id).apply {
        alpha = DIM
        setOnClickListener { onClick() }
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            pop(v, focused, 1.1f, DIM)
            if (focused) {
                title.setText(name)
                subtitle.setText(hint)
            }
        }
    }

    private fun pop(v: View, focused: Boolean, scale: Float, dim: Float) {
        val s = if (focused) scale else 1f
        v.animate().scaleX(s).scaleY(s).alpha(if (focused) 1f else dim)
            .setDuration(200).setInterpolator(ease).withLayer().start()
    }

    // Hold OK = repeated key-downs; fire once and swallow the key-up so it doesn't also click.
    private fun holdOk(cb: () -> Unit): View.OnKeyListener {
        var held = false
        return View.OnKeyListener { v, code, e ->
            if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return@OnKeyListener false
            when {
                e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 -> { held = false; false }
                e.action == KeyEvent.ACTION_DOWN -> {
                    if (!held) { held = true; v.isPressed = false; cb() }
                    true
                }
                else -> held
            }
        }
    }

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val TILE_W = 192
        const val GAP = 22
        const val DIM = 0.65f
    }
}
