package dev.sks.tvlauncher

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Collections

class HomeActivity : Activity() {
    private lateinit var home: View
    private lateinit var row: LinearLayout
    private lateinit var label: TextView
    private lateinit var status: TextView
    private lateinit var appsPanel: View
    private lateinit var appsTitle: TextView
    private lateinit var appsGrid: GridLayout
    private var favs = mutableListOf<App>()
    private var picking = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            showFavourites()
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
        label = findViewById(R.id.label)
        status = findViewById(R.id.status)
        appsPanel = findViewById(R.id.apps_panel)
        appsTitle = findViewById(R.id.apps_title)
        appsGrid = findViewById(R.id.apps_grid)

        findViewById<View>(R.id.all_apps).setOnClickListener { showApps(pick = false) }
        findViewById<View>(R.id.inputs).setOnClickListener { chooseInput() }
        findViewById<View>(R.id.settings).setOnClickListener { Apps.start(this, Intent(Settings.ACTION_SETTINGS)) }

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
        status.setTextColor(getColor(if (online) R.color.text_dim else R.color.warn))
    }

    // Favourites row

    private fun showFavourites(focus: Int = 0) {
        favs = Apps.favourites(this).toMutableList()
        renderFavourites(focus)
    }

    private fun renderFavourites(focus: Int) {
        row.removeAllViews()
        val w = tileWidth(Apps.MAX_FAVS, horizontalPadding = 64)
        val tiles = favs.mapIndexed { i, app ->
            tile(app.banner ?: app.icon, app.banner != null, app.label, { label.text = it },
                onClick = { Apps.launch(this, app.pkg) }, onLongClick = { editFavourite(i) })
        }.toMutableList()
        if (favs.size < Apps.MAX_FAVS) {
            tiles += tile(getDrawable(R.drawable.ic_add)!!, false, getString(R.string.add), { label.text = it },
                onClick = { showApps(pick = true) })
        }
        tiles.forEachIndexed { i, t ->
            row.addView(t, LinearLayout.LayoutParams(w, w * 9 / 16).apply { if (i > 0) marginStart = dp(GAP) })
        }
        row.getChildAt(focus.coerceIn(0, row.childCount - 1))?.requestFocus()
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
            Apps.saveFavourites(this, favs.map { it.pkg })
            renderFavourites(focus)
        }.show()
    }

    // All apps panel; pick = choosing an app to pin

    private fun showApps(pick: Boolean) {
        picking = pick
        val title = getString(if (pick) R.string.add_to_home else R.string.all_apps)
        appsTitle.text = title
        appsGrid.removeAllViews()
        val cols = appsGrid.columnCount
        val w = tileWidth(cols, horizontalPadding = 64)
        Apps.all(this)
            .filter { !pick || favs.none { f -> f.pkg == it.pkg } }
            .forEach { app ->
                val t = tile(app.banner ?: app.icon, app.banner != null, app.label, { appsTitle.text = "$title · $it" },
                    onClick = { if (pick) addFavourite(app) else Apps.launch(this, app.pkg) },
                    onLongClick = if (pick) null else ({ appMenu(app) }))
                appsGrid.addView(t, GridLayout.LayoutParams().apply {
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

    private fun addFavourite(app: App) {
        favs += app
        Apps.saveFavourites(this, favs.map { it.pkg })
        hideApps()
        renderFavourites(favs.lastIndex)
    }

    private fun appMenu(app: App) {
        val canAdd = favs.size < Apps.MAX_FAVS && favs.none { it.pkg == app.pkg }
        val options = listOfNotNull(getString(R.string.add_to_home).takeIf { canAdd }, getString(R.string.app_info))
        dialog().setTitle(app.label).setItems(options.toTypedArray()) { _, which ->
            if (canAdd && which == 0) addFavourite(app)
            else Apps.start(this, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.pkg, null)))
        }.show()
    }

    private fun chooseInput() {
        val inputs = Apps.hdmiInputs(this)
        if (inputs.isEmpty()) {
            Toast.makeText(this, R.string.no_inputs, Toast.LENGTH_SHORT).show()
            return
        }
        dialog().setTitle(R.string.inputs).setItems(inputs.map { it.first }.toTypedArray()) { _, which ->
            Apps.openInput(this, inputs[which].second)
        }.show()
    }

    // Views

    private fun tile(
        image: Drawable, crop: Boolean, name: String, onFocus: (String) -> Unit,
        onClick: () -> Unit, onLongClick: (() -> Unit)? = null,
    ) = ImageView(this).apply {
        setImageDrawable(image)
        scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
        setBackgroundResource(R.drawable.tile_bg)
        (if (crop) dp(5) else dp(24)).let { setPadding(it, it, it, it) }
        isFocusable = true
        contentDescription = name
        setOnClickListener { onClick() }
        // Hold OK = repeated key-downs; fire once and swallow the key-up so it doesn't also click.
        onLongClick?.let { cb ->
            var held = false
            setOnKeyListener { v, code, e ->
                if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return@setOnKeyListener false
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
        onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
            val s = if (focused) 1.08f else 1f
            v.animate().scaleX(s).scaleY(s).setDuration(150).withLayer().start()
            if (focused) onFocus(name)
        }
    }

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun tileWidth(slots: Int, horizontalPadding: Int) =
        minOf(dp(260), (resources.displayMetrics.widthPixels - dp(horizontalPadding * 2) - dp(GAP) * slots) / slots)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private companion object {
        const val GAP = 24
    }
}
