package dev.sks.tvlauncher

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class HomeActivity : Activity() {
    class Action(val icon: Int, val text: CharSequence, val run: () -> Unit)

    var favs: List<Tile> = emptyList(); private set
    var ps5: Tile? = null; private set
    var netKind: String? = null; private set
    var online = false; private set

    private lateinit var ui: HomeUi
    private lateinit var themeRoot: FrameLayout
    private lateinit var appsPanel: View
    private lateinit var appsTitle: TextView
    private lateinit var appsSubtitle: TextView
    private lateinit var appsGrid: GridLayout
    private lateinit var menuLayer: View
    private lateinit var menuCard: LinearLayout
    private lateinit var menuTitle: TextView
    private var menuRestore: View? = null
    private var picking = false
    private val colours = HashMap<String, Int>()
    private val prefs by lazy { getSharedPreferences("home", Context.MODE_PRIVATE) }
    private val look get() = prefs.getString("look", LOOK_HOLO)!!

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.data?.schemeSpecificPart == packageName) return
            colours.clear()
            refresh(-1)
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
        themeRoot = findViewById(R.id.theme_root)
        appsPanel = findViewById(R.id.apps_panel)
        appsTitle = findViewById(R.id.apps_title)
        appsSubtitle = findViewById(R.id.apps_subtitle)
        appsGrid = findViewById(R.id.apps_grid)
        menuLayer = findViewById(R.id.menu_layer)
        menuCard = findViewById(R.id.menu_card)
        menuTitle = findViewById(R.id.menu_title)

        ui = if (look == LOOK_GLASS) GlassUi(this, themeRoot) else HoloUi(this, themeRoot)
        registerReceiver(packageReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        })
        refresh(0)
    }

    override fun onStart() {
        super.onStart()
        setStatus(null)
        net.registerDefaultNetworkCallback(netCallback, Handler(mainLooper))
        if (appsPanel.visibility != View.VISIBLE) ui.start()
    }

    override fun onResume() {
        super.onResume()
        ui.resume()
    }

    override fun onStop() {
        net.unregisterNetworkCallback(netCallback)
        ui.stop()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(packageReceiver)
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (menuLayer.visibility == View.VISIBLE) closeMenu()
        if (appsPanel.visibility == View.VISIBLE) hideApps()
        ui.focusHome()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) ui.poke()
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Home screen has nowhere to go back to.")
    override fun onBackPressed() {
        when {
            menuLayer.visibility == View.VISIBLE -> closeMenu()
            appsPanel.visibility == View.VISIBLE -> hideApps()
        }
    }

    // Remote Search key: hand off to Google's global (voice) search, as the stock launcher did.
    override fun onSearchRequested(): Boolean {
        startSearch(null, false, null, true)
        return true
    }

    private fun refresh(focus: Int) {
        favs = Tiles.favourites(this)
        ps5 = Tiles.input(this, Tiles.PS5)
        ui.render(focus)
    }

    // Network

    private fun setStatus(caps: NetworkCapabilities?) {
        netKind = when {
            caps == null -> null
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> getString(R.string.wifi)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> getString(R.string.ethernet)
            else -> getString(R.string.online)
        }
        online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        ui.network()
    }

    fun netShort(): String = when {
        netKind == null -> getString(R.string.offline)
        online -> getString(R.string.connected, netKind)
        else -> getString(R.string.no_internet, netKind)
    }

    // Actions shared by both looks

    fun colour(t: Tile) = colours.getOrPut(t.id) { Tiles.vivid(this, t) }

    fun addTile() = Tile(ADD, getString(R.string.add), getString(R.string.add_hint), getDrawable(R.drawable.ic_add)!!, false)

    fun open(t: Tile) {
        if (t.id == ADD) showApps(pick = true) else Tiles.open(this, t.id)
    }

    fun openPs5() {
        ps5?.let(::open) ?: Toast.makeText(this, R.string.ps5_missing, Toast.LENGTH_SHORT).show()
    }

    fun openWifi() {
        val wifi = Intent(Settings.ACTION_WIFI_SETTINGS)
        Tiles.start(this, if (wifi.resolveActivity(packageManager) != null) wifi else Intent(Settings.ACTION_SETTINGS))
    }

    fun settingsMenu(anchor: View) {
        fun lookItem(key: String, name: Int) = Action(if (look == key) R.drawable.ic_check else R.drawable.ic_palette, getString(name)) {
            if (look != key) {
                prefs.edit().putString("look", key).apply()
                recreate()
            }
        }
        showMenu(anchor, getString(R.string.settings), listOf(
            Action(R.drawable.ic_settings, getString(R.string.tv_settings)) { Tiles.start(this, Intent(Settings.ACTION_SETTINGS)) },
            lookItem(LOOK_HOLO, R.string.look_holo),
            lookItem(LOOK_GLASS, R.string.look_glass),
        ))
    }

    fun favouriteMenu(anchor: View, i: Int, restore: View) {
        val ids = favs.map { it.id }.toMutableList()
        fun save(focus: Int) {
            Tiles.saveFavourites(this, ids)
            refresh(focus)
        }
        showMenu(anchor, favs[i].label, listOfNotNull(
            Action(R.drawable.ic_left, getString(R.string.move_left)) { ids.add(i - 1, ids.removeAt(i)); save(i - 1) }.takeIf { i > 0 },
            Action(R.drawable.ic_right, getString(R.string.move_right)) { ids.add(i + 1, ids.removeAt(i)); save(i + 1) }.takeIf { i < ids.lastIndex },
            Action(R.drawable.ic_remove, getString(R.string.remove_from_home)) { ids.removeAt(i); save(i) },
            appInfo(favs[i]),
        ), restore)
    }

    private fun appInfo(t: Tile) = Action(R.drawable.ic_info, getString(R.string.app_info)) {
        Tiles.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", t.id, null)))
    }.takeIf { !t.id.startsWith("input:") }

    // All apps panel; pick = choosing something to pin

    fun showApps(pick: Boolean) {
        picking = pick
        appsTitle.setText(if (pick) R.string.add_to_home else R.string.all_apps)
        appsSubtitle.text = ""
        appsGrid.removeAllViews()
        val pinned = favs.map { it.id }.toSet()
        val inputs = if (!pick) emptyList() else Tiles.inputs(this).map { it.name }.distinct()
            .filter { it != Tiles.PS5 }.mapNotNull { Tiles.input(this, it) }
        val cols = appsGrid.columnCount
        val w = (resources.displayMetrics.widthPixels - dp(56 * 2) - dp(GAP) * cols) / cols
        (inputs + Tiles.apps(this)).filter { !pick || it.id !in pinned }.forEach { t ->
            appsGrid.addView(gridTile(t, pick), GridLayout.LayoutParams().apply {
                width = w; height = w * 9 / 16
                setMargins(0, 0, dp(GAP), dp(GAP))
            })
        }
        ui.stop()
        themeRoot.visibility = View.GONE
        appsPanel.visibility = View.VISIBLE
        appsGrid.getChildAt(0)?.requestFocus()
    }

    private fun hideApps() {
        appsPanel.visibility = View.GONE
        appsGrid.removeAllViews()
        themeRoot.visibility = View.VISIBLE
        ui.start()
        ui.focusHome()
    }

    private fun addFavourite(t: Tile) {
        Tiles.saveFavourites(this, favs.map { it.id } + t.id)
        val at = favs.size
        hideApps()
        refresh(at)
    }

    private fun appMenu(anchor: View, t: Tile) {
        val canAdd = favs.size < Tiles.MAX_FAVS && favs.none { it.id == t.id }
        showMenu(anchor, t.label, listOfNotNull(
            Action(R.drawable.ic_pin, getString(R.string.add_to_home)) { addFavourite(t) }.takeIf { canAdd },
            appInfo(t),
        ))
    }

    private fun gridTile(t: Tile, pick: Boolean) = ImageView(this).apply {
        setImageDrawable(t.art)
        scaleType = if (t.crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        if (!t.crop) dp(22).let { setPadding(it, it, it, it) }
        setBackgroundResource(R.drawable.tile_shape)
        foreground = getDrawable(R.drawable.tile_ring)
        clipToOutline = true
        alpha = 0.65f
        isFocusable = true
        contentDescription = t.label
        setOnClickListener { if (pick) addFavourite(t) else open(t) }
        if (!pick) setOnKeyListener(holdOk { appMenu(this, t) })
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            val s = if (focused) 1.12f else 1f
            v.animate().scaleX(s).scaleY(s).alpha(if (focused) 1f else 0.65f).setDuration(200).setInterpolator(ease).withLayer().start()
            if (focused) appsSubtitle.text = t.label
        }
    }

    // Hold-OK card menu; focus is trapped inside while open.

    fun showMenu(anchor: View, heading: String, actions: List<Action>, restore: View = anchor) {
        menuRestore = restore
        menuTitle.text = heading
        while (menuCard.childCount > 1) menuCard.removeViewAt(1)
        val items = actions.map { a ->
            layoutInflater.inflate(R.layout.menu_item, menuCard, false).apply {
                id = View.generateViewId()
                findViewById<ImageView>(R.id.icon).setImageResource(a.icon)
                findViewById<TextView>(R.id.text).text = a.text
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
        menuRestore?.requestFocus()
        menuRestore = null
    }

    companion object {
        const val ADD = "add"
        const val LOOK_HOLO = "holo"
        const val LOOK_GLASS = "glass"
        private const val GAP = 22
    }
}
