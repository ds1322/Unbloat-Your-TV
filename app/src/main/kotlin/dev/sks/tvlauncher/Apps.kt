package dev.sks.tvlauncher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.media.tv.TvContract
import android.media.tv.TvInputInfo
import android.media.tv.TvInputManager
import android.widget.Toast

class App(val pkg: String, val label: String, val banner: Drawable?, val icon: Drawable)

object Apps {
    const val MAX_FAVS = 6
    private val DEFAULT_FAVS = listOf(
        "com.google.android.youtube.tv",
        "com.amazon.amazonvideo.livingroom",
        "com.netflix.ninja",
        "com.spotify.tv.android",
        "in.startv.hotstar",
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("home", Context.MODE_PRIVATE)

    private fun launchIntent(ctx: Context, pkg: String): Intent? =
        ctx.packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: ctx.packageManager.getLaunchIntentForPackage(pkg)

    fun load(ctx: Context, pkg: String): App? {
        val pm = ctx.packageManager
        val intent = launchIntent(ctx, pkg) ?: return null
        val info = pm.resolveActivity(intent, 0)?.activityInfo ?: return null
        return App(pkg, info.loadLabel(pm).toString(), pm.getActivityBanner(intent), pm.getActivityIcon(intent))
    }

    fun all(ctx: Context): List<App> {
        val seen = HashSet<String>()
        return listOf(Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER)
            .flatMap { ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(it), 0) }
            .map { it.activityInfo.packageName }
            .filter { it != ctx.packageName && seen.add(it) }
            .mapNotNull { load(ctx, it) }
            .sortedBy { it.label.lowercase() }
    }

    fun favourites(ctx: Context): List<App> {
        val saved = prefs(ctx).getString("favs", null)
        val pkgs = saved?.split(',')?.filter { it.isNotBlank() } ?: DEFAULT_FAVS
        return pkgs.mapNotNull { load(ctx, it) }.take(MAX_FAVS)
    }

    fun saveFavourites(ctx: Context, pkgs: List<String>) =
        prefs(ctx).edit().putString("favs", pkgs.joinToString(",")).apply()

    fun launch(ctx: Context, pkg: String) = start(ctx, launchIntent(ctx, pkg))

    fun start(ctx: Context, intent: Intent?) {
        try {
            ctx.startActivity(intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        }
    }

    // Physical HDMI ports only; CEC devices behind a port have a parentId.
    fun hdmiInputs(ctx: Context): List<Pair<String, TvInputInfo>> {
        val tim = ctx.getSystemService(TvInputManager::class.java) ?: return emptyList()
        return tim.tvInputList
            .filter { it.type == TvInputInfo.TYPE_HDMI && it.parentId == null && !it.isHidden(ctx) }
            .map { (it.loadCustomLabel(ctx) ?: it.loadLabel(ctx)).toString() to it }
            .sortedBy { it.first }
    }

    fun openInput(ctx: Context, input: TvInputInfo) =
        start(ctx, Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(input.id)))
}
