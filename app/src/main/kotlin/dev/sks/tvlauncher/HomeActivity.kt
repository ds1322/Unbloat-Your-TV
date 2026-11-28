package dev.sks.tvlauncher

import android.app.Activity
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
    private class Action(val icon: Int, val text: Int, val run: () -> Unit)

    private lateinit var home: View
    private lateinit var row: LinearLayout
    private lateinit var title: TextView
    private lateinit var subtitle: TextView
    private lateinit var backdrop: ImageView
    private lateinit var ps5: ImageView
    private lateinit var wifi: ImageView
    private lateinit var appsPanel: View
    private lateinit var appsTitle: TextView
    private lateinit var appsSubtitle: TextView
    private lateinit var appsGrid: GridLayout
    private lateinit var menuLayer: View
    private lateinit var menuCard: LinearLayout
    private lateinit var menuTitle: TextView
    private var menuAnchor: View? = null
    private var favs = mutableListOf<Tile>()
    private var ps5Tile: Tile? = null
    private var picking = false
    private var netText = ""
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
        ps5 = findViewById(R.id.ps5)
        wifi = findViewById(R.id.wifi)
        appsPanel = findViewById(R.id.apps_panel)
        appsTitle = findViewById(R.id.apps_title)
        appsSubtitle = findViewById(R.id.apps_subtitle)
        appsGrid = findViewById(R.id.apps_grid)
        menuLayer = findViewById(R.id.menu_layer)
        menuCard = findViewById(R.id.menu_card)
        menuTitle = findViewById(R.id.menu_title)

        button(findViewById(R.id.all_apps), { hero(getString(R.string.all_apps), getString(R.string.all_apps_hint)) }) {
            showApps(pick = false)
        }
        button(ps5, { ps5Tile?.let { hero(it.label, it.subtitle); glow("ps5") { PS_BLUE } } }) {
            ps5Tile?.let { Tiles.open(this, it.id) } ?: Toast.makeText(this, R.string.ps5_missing, Toast.LENGTH_SHORT).show()
        }
        button(wifi, { hero(getString(R.string.wifi), netText) }) {
            val wifiSettings = Intent(Settings.ACTION_WIFI_SETTINGS)
            Tiles.start(this, if (wifiSettings.resolveActivity(packageManager) != null) wifiSettings else Intent(Settings.ACTION_SETTINGS))
        }
        button(findViewById(R.id.settings), { hero(getString(R.string.settings), getString(R.string.settings_hint)) }) {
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
        if (menuLayer.visibility == View.VISIBLE) closeMenu()
        if (appsPanel.visibility == View.VISIBLE) hideApps() else row.getChildAt(0)?.requestFocus()
    }

    @Deprecated("Home screen has nowhere to go back to.")
    override fun onBackPressed() {
        when {
            menuLayer.visibility == View.VISIBLE -> closeMenu()
            appsPanel.visibility == View.VISIBLE -> hideApps()
        }
    }

    private fun setStatus(caps: NetworkCapabilities?) {
        val name = when {
            caps == null -> null
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> getString(R.string.wifi)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> getString(R.string.ethernet)
            else -> getString(R.string.online)
        }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        netText = when {
            name == null -> getString(R.string.offline)
            online -> getString(R.string.connected, name)
            else -> getString(R.string.no_internet, name)
        }
        wifi.setImageResource(if (online) R.drawable.ic_wifi else R.drawable.ic_wifi_off)
        if (wifi.isFocused) subtitle.text = netText
    }

    private fun hero(t: CharSequence, sub: CharSequence) {
        title.text = t
        subtitle.text = sub
    }

    // Favourites row

    private fun showFavourites(focus: Int = 0) {
        favs = Tiles.favourites(this).toMutableList()
        ps5Tile = Tiles.input(this, Tiles.PS5)
        ps5.visibility = if (ps5Tile != null) View.VISIBLE else View.GONE
        renderFavourites(focus)
    }

    // focus < 0: leave focus wherever it is (e.g. on the dock).
    private fun renderFavourites(focus: Int) {
        row.removeAllViews()
        val w = dp(TILE_W)
        val views = favs.mapIndexed { i, t ->
            tileView(t, ::focusTile, onClick = { Tiles.open(this, t.id) }, onHold = { v -> favouriteMenu(v, i) })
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
        hero(t.label, t.subtitle)
        glow(t.id) { vivid(t) }
    }

    private fun favouriteMenu(anchor: View, i: Int) {
        val t = favs[i]
        fun save(focus: Int) {
            Tiles.saveFavourites(this, favs.map { it.id })
            renderFavourites(focus)
        }
        showMenu(anchor, t.label, listOfNotNull(
            Action(R.drawable.ic_left, R.string.move_left) { Collections.swap(favs, i, i - 1); save(i - 1) }.takeIf { i > 0 },
            Action(R.drawable.ic_right, R.string.move_right) { Collections.swap(favs, i, i + 1); save(i + 1) }.takeIf { i < favs.lastIndex },
            Action(R.drawable.ic_remove, R.string.remove_from_home) { favs.removeAt(i); save(i) },
            appInfo(t),
        ))
    }

    private fun appInfo(t: Tile) = Action(R.drawable.ic_info, R.string.app_info) {
        Tiles.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", t.id, null)))
    }.takeIf { !t.id.startsWith("input:") }

    // All apps panel; pick = choosing something to pin

    private fun showApps(pick: Boolean) {
        picking = pick
        appsTitle.setText(if (pick) R.string.add_to_home else R.string.all_apps)
        appsSubtitle.text = ""
        appsGrid.removeAllViews()
        val pinned = favs.map { it.id }.toSet()
        val inputs = if (!pick) emptyList() else Tiles.inputs(this).map { it.name }.distinct()
            .filter { it != Tiles.PS5 }.mapNotNull { Tiles.input(this, it) }
        val w = (resources.displayMetrics.widthPixels - dp(56 * 2) - dp(GAP) * appsGrid.columnCount) / appsGrid.columnCount
        (inputs + Tiles.apps(this)).filter { !pick || it.id !in pinned }.forEach { t ->
            val v = tileView(t, { appsSubtitle.text = it.label; glow(it.id) { vivid(it) } },
                onClick = { if (pick) addFavourite(t) else Tiles.open(this, t.id) },
                onHold = if (pick) null else ({ v -> appMenu(v, t) }))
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

    private fun appMenu(anchor: View, t: Tile) {
        val canAdd = favs.size < Tiles.MAX_FAVS && favs.none { it.id == t.id }
        showMenu(anchor, t.label, listOfNotNull(
            Action(R.drawable.ic_pin, R.string.add_to_home) { addFavourite(t) }.takeIf { canAdd },
            appInfo(t),
        ))
    }

    // Hold-OK menu

    private fun showMenu(anchor: View, heading: String, actions: List<Action>) {
        menuAnchor = anchor
        menuTitle.text = heading
        while (menuCard.childCount > 1) menuCard.removeViewAt(1)
        val items = actions.map { a ->
            layoutInflater.inflate(R.layout.menu_item, menuCard, false).apply {
                id = View.generateViewId()
                findViewById<ImageView>(R.id.icon).setImageResource(a.icon)
                findViewById<TextView>(R.id.text).setText(a.text)
                setOnClickListener { closeMenu(); a.run() }
                menuCard.addView(this)
            }
        }
        items.forEach { it.nextFocusLeftId = it.id; it.nextFocusRightId = it.id }
        items.first().nextFocusUpId = items.first().id
        items.last().nextFocusDownId = items.last().id

        menuLayer.visibility = View.VISIBLE
        menuCard.measure(View.MeasureSpec.makeMeasureSpec(resources.getDimensionPixelSize(R.dimen.menu_w), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.UNSPECIFIED)
        val loc = IntArray(2).also(anchor::getLocationInWindow)
        val maxX = resources.displayMetrics.widthPixels - menuCard.measuredWidth - dp(24)
        val above = loc[1] - menuCard.measuredHeight - dp(24)
        val fitsAbove = above > dp(24)
        menuCard.x = loc[0].coerceIn(dp(24), maxX).toFloat()
        menuCard.y = (if (fitsAbove) above else loc[1] + (anchor.height * anchor.scaleY).toInt() + dp(24)).toFloat()
        menuCard.pivotX = 0f
        menuCard.pivotY = if (fitsAbove) menuCard.measuredHeight.toFloat() else 0f
        menuCard.alpha = 0f
        menuCard.scaleX = 0.92f
        menuCard.scaleY = 0.92f
        menuCard.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(ease).start()
        menuLayer.alpha = 0f
        menuLayer.animate().alpha(1f).setDuration(180).start()
        items.first().requestFocus()
    }

    private fun closeMenu() {
        menuLayer.visibility = View.GONE
        menuAnchor?.requestFocus()
        menuAnchor = null
    }

    // Ambient glow

    private fun glow(key: String, colour: () -> Int) {
        val next = backdrops.getOrPut(key) {
            GradientDrawable().apply {
                gradientType = GradientDrawable.RADIAL_GRADIENT
                colors = intArrayOf(colour(), getColor(R.color.bg))
                setGradientCenter(0.85f, 0.05f)
                gradientRadius = resources.displayMetrics.widthPixels * 0.85f
            }
        }
        if (next === currentBackdrop) return
        val from = currentBackdrop ?: ColorDrawable(getColor(R.color.bg))
        currentBackdrop = next
        backdrop.setImageDrawable(TransitionDrawable(arrayOf(from, next)).apply {
            isCrossFadeEnabled = true
            startTransition(400)
        })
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
        if (bestScore < 0.15f) return NEUTRAL
        best[1] = best[1].coerceAtMost(0.9f)
        best[2] = best[2].coerceAtMost(0.7f)
        return Color.HSVToColor(best)
    }

    // Views

    private fun tileView(
        t: Tile, onFocus: (Tile) -> Unit, onClick: () -> Unit, onHold: ((View) -> Unit)? = null,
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
        onHold?.let { cb -> setOnKeyListener(holdOk { cb(this) }) }
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            pop(v, focused, 1.15f)
            if (focused) onFocus(t)
        }
    }

    private fun button(v: View, onFocus: () -> Unit, onClick: () -> Unit) {
        v.alpha = DIM
        v.setOnClickListener { onClick() }
        v.onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
            pop(v, focused, 1.1f)
            if (focused) {
                glow("neutral") { NEUTRAL }
                onFocus()
            }
        }
    }

    private fun pop(v: View, focused: Boolean, scale: Float) {
        val s = if (focused) scale else 1f
        v.animate().scaleX(s).scaleY(s).alpha(if (focused) 1f else DIM)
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

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val TILE_W = 192
        const val GAP = 22
        const val DIM = 0.65f
        const val NEUTRAL = 0xFF3A3F4B.toInt()
        const val PS_BLUE = 0xFF0058B0.toInt()
    }
}
