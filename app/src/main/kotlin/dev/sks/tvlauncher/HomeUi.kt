package dev.sks.tvlauncher

/** A home-screen look. Reads [HomeActivity.favs] / [HomeActivity.ps5]; calls back into the activity for actions. */
interface HomeUi {
    /** Rebuild; [focus] = favourite index to focus, or -1 to leave focus where it is. */
    fun render(focus: Int)
    fun network()
    fun focusHome()
    fun start() {}
    fun stop() {}
    fun resume() {}
    fun poke() {}
}
