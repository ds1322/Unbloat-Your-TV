package dev.sks.tvlauncher

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max

/** Calm and spatial: big thin clock over drifting colour, glass cards, magnifying dock. */
class GlassUi(private val a: HomeActivity, private val root: FrameLayout) : HomeUi {
    init { a.layoutInflater.inflate(R.layout.glass, root, true) }

    private val scene: FrameLayout = root.findViewById(R.id.glass_scene)
    private val dock: LinearLayout = root.findViewById(R.id.glass_dock)
    private val label: TextView = root.findViewById(R.id.glass_label)
    private val ps5Card: View = root.findViewById(R.id.glass_ps5)
    private val wifiCard: View = root.findViewById(R.id.glass_wifi)
    private val zoom: ImageView = root.findViewById(R.id.glass_zoom)
    private val blob1: ImageView = root.findViewById(R.id.glass_blob1)
    private val accent = Glow(blob1, 0.5f, 0.5f, a.dp(250).toFloat(), 0xA6)
    private val drifts = mutableListOf<ObjectAnimator>()
    private var slots = listOf<View>()
    private var launching = false

    init {
        fun blob(id: Int, colour: Int, alpha: Int) = root.findViewById<ImageView>(id).apply {
            setImageDrawable(radial(colour, alpha))
        }
        blob(R.id.glass_blob2, 0xFF6A2CFF.toInt(), 0x99)
        blob(R.id.glass_blob3, 0xFF00B8FF.toInt(), 0x73)
        blob(R.id.glass_blob4, 0xFFFF2FA0.toInt(), 0x59)
        accent.set(0xFFFF1F3D.toInt(), 0)
        listOf(
            Triple(R.id.glass_blob1, floatArrayOf(190f, 100f, 1.2f), 22_000L),
            Triple(R.id.glass_blob2, floatArrayOf(-210f, 130f, 0.85f), 26_000L),
            Triple(R.id.glass_blob3, floatArrayOf(-190f, -100f, 1.2f), 30_000L),
            Triple(R.id.glass_blob4, floatArrayOf(210f, -130f, 0.85f), 24_000L),
        ).forEach { (id, m, ms) ->
            val b = root.findViewById<View>(id)
            b.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            drifts += ObjectAnimator.ofPropertyValuesHolder(b,
                PropertyValuesHolder.ofFloat(View.TRANSLATION_X, 0f, a.dp(m[0]).toFloat()),
                PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, a.dp(m[1]).toFloat()),
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, m[2]),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, m[2]),
            ).apply {
                duration = ms
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
            }
        }
        root.findViewById<View>(R.id.glass_grain).background = Textures.grain(a)
        scene.cameraDistance = 20000 * a.resources.displayMetrics.density

        card(ps5Card, PS_BLUE, -0.5f) { zoomFrom(ps5Card, orb(PS_BLUE, 0xFF003B8E.toInt()), a.getDrawable(R.drawable.ic_gamepad)) { a.openPs5() } }
        card(wifiCard, TEAL, 0.5f) { a.openWifi() }
    }

    override fun render(focus: Int) {
        dock.removeAllViews()
        val apps = a.favs + listOfNotNull(a.addTile().takeIf { a.favs.size < Tiles.MAX_FAVS })
        val system = listOf(
            Tile(SYS_ALL, a.getString(R.string.all_apps), "", a.getDrawable(R.drawable.ic_grid)!!, false),
            Tile(SYS_SETTINGS, a.getString(R.string.settings), "", a.getDrawable(R.drawable.ic_settings)!!, false),
        )
        slots = apps.mapIndexed { i, t -> slot(t, i) } + separator() + system.map { slot(it, -1) }
        slots.forEach(dock::addView)

        ps5Card.visibility = if (a.ps5 != null) View.VISIBLE else View.GONE
        root.findViewById<TextView>(R.id.glass_ps5_sub).text = a.getString(R.string.ps5_ready, a.ps5?.port ?: "")
        val up = if (a.ps5 != null) R.id.glass_ps5 else R.id.glass_wifi
        slots.forEach { it.nextFocusUpId = up }
        ps5Card.nextFocusDownId = slots.first().id
        wifiCard.nextFocusDownId = slots.first().id
        network()
        if (focus >= 0) slots[focus.coerceIn(0, apps.lastIndex)].requestFocus() else magnify()
    }

    override fun network() {
        root.findViewById<TextView>(R.id.glass_wifi_sub).text = a.netShort()
        root.findViewById<View>(R.id.glass_wifi_orb).isActivated = a.online
        root.findViewById<ImageView>(R.id.glass_wifi_icon).setImageResource(if (a.online) R.drawable.ic_wifi else R.drawable.ic_wifi_off)
    }

    override fun focusHome() {
        slots.firstOrNull()?.requestFocus()
    }

    override fun start() {
        drifts.forEach { if (it.isPaused) it.resume() else if (!it.isStarted) it.start() }
    }

    override fun stop() {
        drifts.forEach { it.pause() }
    }

    override fun resume() {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        root.findViewById<TextView>(R.id.glass_greet).setText(when (h) {
            in 5..11 -> R.string.morning
            in 12..16 -> R.string.afternoon
            in 17..21 -> R.string.evening
            else -> R.string.night
        })
        if (launching) {
            launching = false
            zoom.visibility = View.GONE
        }
    }

    // Dock

    private fun slot(t: Tile, fav: Int): View {
        val system = fav < 0 || t.id == HomeActivity.ADD
        val c = if (system) NEUTRAL else a.colour(t)
        val icon = ImageView(a).apply {
            setImageDrawable(t.icon)
            background = if (system) glassSquare() else GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(shade(c, 1.15f), shade(c, 0.55f))).apply { cornerRadius = a.dp(17).toFloat() }
            clipToOutline = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            if (system) {
                a.dp(19).let { setPadding(it, it, it, it) }
                imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
            pivotX = a.dp(32).toFloat()
            pivotY = a.dp(64).toFloat()
        }
        return FrameLayout(a).apply {
            id = View.generateViewId()
            layoutParams = LinearLayout.LayoutParams(a.dp(SLOT_W), a.dp(64))
            clipChildren = false
            isFocusable = true
            contentDescription = t.label
            addView(icon, FrameLayout.LayoutParams(a.dp(64), a.dp(64), Gravity.CENTER))
            setOnClickListener {
                when (t.id) {
                    SYS_ALL -> a.showApps(pick = false)
                    SYS_SETTINGS -> a.settingsMenu(this)
                    HomeActivity.ADD -> a.open(t)
                    else -> zoomFrom(icon, icon.background.constantState!!.newDrawable().mutate(), t.icon) { a.open(t) }
                }
            }
            if (fav >= 0 && t.id != HomeActivity.ADD) setOnKeyListener(holdOk { a.favouriteMenu(this, fav, this) })
            onFocusChangeListener = View.OnFocusChangeListener { v, focused ->
                if (focused) {
                    showLabel(v, t.label)
                    accent.set(c, 1100)
                    val i = slots.indexOf(v)
                    tilt((i - (slots.size - 1) / 2f) / ((slots.size - 1) / 2f), up = false)
                }
                magnify()
            }
        }
    }

    private fun separator() = View(a).apply {
        setBackgroundColor(0x40FFFFFF)
        layoutParams = LinearLayout.LayoutParams(a.dp(1), a.dp(46)).apply {
            marginStart = a.dp(8); marginEnd = a.dp(8); bottomMargin = a.dp(9)
        }
    }

    // Focused icon 1.4x, neighbours 1.12x; everything returns to 1x when the dock loses focus.
    private fun magnify() {
        val fi = slots.indexOfFirst { it.isFocused }
        slots.forEachIndexed { i, s ->
            val icon = (s as? FrameLayout)?.getChildAt(0) ?: return@forEachIndexed
            val d = if (fi < 0) 9 else abs(i - fi)
            val sc = when (d) { 0 -> 1.4f; 1 -> 1.12f; else -> 1f }
            val ty = when (d) { 0 -> -a.dp(14); 1 -> -a.dp(4); else -> 0 }.toFloat()
            icon.animate().scaleX(sc).scaleY(sc).translationY(ty).setDuration(380).setInterpolator(ease).start()
        }
        if (fi < 0) label.animate().alpha(0f).setDuration(200).start()
    }

    private fun showLabel(slot: View, text: String) {
        label.text = text
        label.post {
            label.translationX = dock.left + slot.left + slot.width / 2f - label.width / 2f
            label.translationY = a.dp(6).toFloat()
            label.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(ease).start()
        }
    }

    // Glass cards and scene tilt

    private fun card(v: View, colour: Int, pos: Float, onClick: () -> Unit) {
        val shine = Shine()
        v.foreground = shine
        v.clipToOutline = true
        v.setOnClickListener { onClick() }
        v.onFocusChangeListener = View.OnFocusChangeListener { _, focused ->
            val s = if (focused) 1.05f else 1f
            v.animate().scaleX(s).scaleY(s).translationY(if (focused) -a.dp(5).toFloat() else 0f)
                .setDuration(420).setInterpolator(ease).start()
            shine.run(focused)
            if (focused) {
                accent.set(colour, 1100)
                tilt(pos, up = true)
            }
        }
    }

    private fun tilt(pos: Float, up: Boolean) {
        scene.animate().rotationY(pos * 2.5f).rotationX(if (up) 1.5f else -1f)
            .setDuration(1100).setInterpolator(ease).start()
    }

    // Launch: the icon's rounded square grows to fill the screen, then the app opens.
    private fun zoomFrom(src: View, bg: Drawable, img: Drawable?, then: () -> Unit) {
        if (launching) return
        launching = true
        val loc = IntArray(2).also(src::getLocationInWindow)
        val origin = IntArray(2).also(root::getLocationInWindow)
        val x0 = loc[0] - origin[0]
        val y0 = loc[1] - origin[1]
        val w0 = (src.width * src.scaleX).toInt()
        val h0 = (src.height * src.scaleY).toInt()
        val r0 = a.dp(17).toFloat()
        (bg as? GradientDrawable)?.cornerRadius = r0
        zoom.background = bg
        zoom.setImageDrawable(img)
        zoom.imageTintList = if (img != null && src !is ImageView) ColorStateList.valueOf(Color.WHITE) else null
        zoom.scaleType = ImageView.ScaleType.FIT_CENTER
        a.dp(12).let { zoom.setPadding(it, it, it, it) }
        zoom.alpha = 1f
        zoom.visibility = View.VISIBLE
        zoom.bringToFront()
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 430
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedValue as Float
                val l = (x0 * (1 - f)).toInt()
                val t = (y0 * (1 - f)).toInt()
                val r = (x0 + w0 + (root.width - x0 - w0) * f).toInt()
                val b = (y0 + h0 + (root.height - y0 - h0) * f).toInt()
                zoom.layout(l, t, r, b)
                (bg as? GradientDrawable)?.cornerRadius = r0 * (1 - f)
            }
            start()
        }
        zoom.postDelayed(then, 380)
    }

    // Drawables

    private fun radial(colour: Int, alpha: Int) = GradientDrawable().apply {
        gradientType = GradientDrawable.RADIAL_GRADIENT
        colors = intArrayOf(withAlpha(colour, alpha), withAlpha(colour, 0))
        gradientRadius = a.dp(250).toFloat()
    }

    private fun glassSquare() = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0x3DFFFFFF, 0x14FFFFFF)).apply {
        cornerRadius = a.dp(17).toFloat()
        setStroke(a.dp(1), 0x40FFFFFF)
    }

    private fun orb(c1: Int, c2: Int) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))

    private fun shade(c: Int, k: Float) = Color.rgb(
        (Color.red(c) * k).toInt().coerceAtMost(255),
        (Color.green(c) * k).toInt().coerceAtMost(255),
        (Color.blue(c) * k).toInt().coerceAtMost(255),
    )

    private companion object {
        const val SYS_ALL = "sys:all"
        const val SYS_SETTINGS = "sys:settings"
        const val SLOT_W = 80
        val PS_BLUE = 0xFF0A84FF.toInt()
        val TEAL = 0xFF38E8C6.toInt()
        val NEUTRAL = 0xFF8C9BB8.toInt()
    }
}
