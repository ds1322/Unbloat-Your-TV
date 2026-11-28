package dev.sks.tvlauncher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.widget.Toast

/** A home/grid tile: an app (id = package) or an HDMI input (id = "input:<name>", port = "HDMI 3"). */
class Tile(
    val id: String, val label: String, val subtitle: String, val art: Drawable, val crop: Boolean,
    val icon: Drawable = art, val port: String? = null,
)

/** An HDMI input; CEC devices (e.g. "PlayStation 5") sit behind a physical port ("HDMI 3"). */
class Input(val name: String, val port: String, val info: TvInputInfo)

object Tiles {
    const val MAX_FAVS = 8
    const val PS5 = "PlayStation 5"
    private const val INPUT = "input:"
    private val DEFAULT_FAVS = listOf(
        "com.google.android.youtube.tv",
        "com.amazon.amazonvideo.livingroom",
        "com.netflix.ninja",
        "com.spotify.tv.android",
        "in.startv.hotstar",
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE)

    // Apps

    private fun launchIntent(ctx: Context, pkg: String): Intent? =
        ctx.packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: ctx.packageManager.getLaunchIntentForPackage(pkg)

    fun app(ctx: Context, pkg: String): Tile? {
        val pm = ctx.packageManager
        val intent = launchIntent(ctx, pkg) ?: return null
        val info = pm.resolveActivity(intent, 0)?.activityInfo ?: return null
        val banner = pm.getActivityBanner(intent)
        val icon = pm.getActivityIcon(intent)
        return Tile(pkg, info.loadLabel(pm).toString(), ctx.getString(R.string.hint_app),
            banner ?: icon, banner != null, icon)
    }

    fun apps(ctx: Context): List<Tile> {
        val seen = HashSet<String>()
        return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .map { it.activityInfo.packageName }
            .filter { it != ctx.packageName && seen.add(it) }
            .mapNotNull { app(ctx, it) }
            .sortedBy { it.label.lowercase() }
    }

    // HDMI inputs

    fun inputs(ctx: Context): List<Input> {
        val list = ctx.getSystemService(TvInputManager::class.java)?.tvInputList.orEmpty()
            .filter { it.type == TvInputInfo.TYPE_HDMI && !it.isHidden(ctx) }
        val byId = list.associateBy { it.id }
        fun name(i: TvInputInfo) = (i.loadCustomLabel(ctx) ?: i.loadLabel(ctx)).toString()
        return list.map { i -> Input(name(i), i.parentId?.let(byId::get)?.let(::name) ?: name(i), i) }
            .sortedWith(compareBy({ it.port }, { it.info.parentId != null }))
    }

    /** Resolves by name; falls back to the port a CEC device was last seen on (it vanishes when unplugged). */
    private fun findInput(ctx: Context, name: String, inputs: List<Input>): Input? {
        val found = inputs.firstOrNull { it.name == name }
        if (found != null && found.port != name) prefs(ctx).edit().putString("port:$name", found.port).apply()
        return found ?: prefs(ctx).getString("port:$name", null)?.let { p -> inputs.firstOrNull { it.name == p } }
    }

    fun input(ctx: Context, name: String, inputs: List<Input> = inputs(ctx)): Tile? {
        val target = findInput(ctx, name, inputs) ?: return null
        val short = shortName(name)
        val (a, b) = inputColours(name)
        return Tile(INPUT + name, short, ctx.getString(R.string.hint_input, target.port),
            inputArt(ctx, short, target.port, a, b), true, ctx.getDrawable(R.drawable.ic_gamepad)!!, target.port)
    }

    /** Most saturated-and-bright pixel of the art, capped so a glow never washes out text. */
    fun vivid(ctx: Context, t: Tile): Int {
        val bmp = Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888)
        val d = t.art.constantState?.newDrawable(ctx.resources)?.mutate() ?: t.art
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
        if (bestScore < 0.15f) return 0xFF7FE3FF.toInt()
        best[1] = best[1].coerceAtMost(0.9f)
        best[2] = best[2].coerceIn(0.55f, 0.85f)
        return Color.HSVToColor(best)
    }

    private fun shortName(name: String) =
        Regex("""PlayStation\s*(\d)""").find(name)?.let { "PS${it.groupValues[1]}" } ?: name

    private fun inputColours(name: String) = when {
        name.contains("PlayStation", true) -> 0xFF00205B.toInt() to 0xFF0070D1.toInt()
        name.contains("Xbox", true) -> 0xFF0B3D0B.toInt() to 0xFF107C10.toInt()
        else -> 0xFF22252E.toInt() to 0xFF4A5163.toInt()
    }

    private fun inputArt(ctx: Context, title: String, port: String, a: Int, b: Int): Drawable {
        val w = 480f
        val h = 270f
        val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, h, w, 0f, a, b, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = RadialGradient(w * 0.85f, h * 0.05f, h, 0x66FFFFFF, 0, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)
        p.shader = null
        p.color = Color.WHITE
        p.typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        p.letterSpacing = 0.04f
        p.textAlign = Paint.Align.CENTER
        p.textSize = 128f
        while (p.measureText(title) > w - 72 && p.textSize > 40) p.textSize -= 4
        c.drawText(title, w / 2, h / 2 - (p.descent() + p.ascent()) / 2, p)
        p.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        p.letterSpacing = 0.12f
        p.textAlign = Paint.Align.LEFT
        p.textSize = 24f
        p.alpha = 200
        c.drawText(port.uppercase(), 28f, h - 26f, p)
        return BitmapDrawable(ctx.resources, bmp)
    }

    // Favourites

    fun favourites(ctx: Context): List<Tile> {
        val saved = prefs(ctx).getString("favs.v2", null)
        val ids = saved?.split(',')?.filter { it.isNotBlank() } ?: DEFAULT_FAVS
        val inputs by lazy { inputs(ctx) }
        return ids.mapNotNull { if (it.startsWith(INPUT)) input(ctx, it.removePrefix(INPUT), inputs) else app(ctx, it) }
            .take(MAX_FAVS)
    }

    fun saveFavourites(ctx: Context, ids: List<String>) =
        prefs(ctx).edit().putString("favs.v2", ids.joinToString(",")).apply()

    // Opening

    fun open(ctx: Context, id: String) {
        if (!id.startsWith(INPUT)) {
            start(ctx, launchIntent(ctx, id))
            return
        }
        val target = findInput(ctx, id.removePrefix(INPUT), inputs(ctx))
        start(ctx, target?.let { Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(it.info.id)) })
    }

    fun start(ctx: Context, intent: Intent?): Boolean = try {
        ctx.startActivity(intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: throw ActivityNotFoundException())
        true
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        false
    }
}
