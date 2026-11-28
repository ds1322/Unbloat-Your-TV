package dev.sks.tvlauncher

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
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

    private fun launchIntent(ctx: Context, pkg: String): Intent? =
        ctx.packageManager.getLeanbackLaunchIntentForPackage(pkg)
            ?: ctx.packageManager.getLaunchIntentForPackage(pkg)

    fun load(ctx: Context, pkg: String): App? {
        val pm = ctx.packageManager
        val intent = launchIntent(ctx, pkg) ?: return null
        val info = pm.resolveActivity(intent, 0)?.activityInfo ?: return null
        return App(pkg, info.loadLabel(pm).toString(), pm.getActivityBanner(intent), pm.getActivityIcon(intent))
    }

    fun favourites(ctx: Context): List<App> {
        val saved = ctx.getSharedPreferences("home", Context.MODE_PRIVATE).getString("favs", null)
        val pkgs = saved?.split(',')?.filter { it.isNotBlank() } ?: DEFAULT_FAVS
        return pkgs.mapNotNull { load(ctx, it) }.take(MAX_FAVS)
    }

    fun launch(ctx: Context, pkg: String) {
        val intent = launchIntent(ctx, pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent ?: throw ActivityNotFoundException())
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, R.string.cannot_open, Toast.LENGTH_SHORT).show()
        }
    }
}
