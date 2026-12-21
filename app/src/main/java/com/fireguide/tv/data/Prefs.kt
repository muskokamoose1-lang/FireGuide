package com.fireguide.tv.data

import android.content.Context

/**
 * All user-changeable settings. Update intervals are in hours:
 *  0  = manual only
 * -1  = every time the app opens
 *  n  = when older than n hours (checked on app open and by the background job)
 */
data class Prefs(
    val server: String = "",
    val user: String = "",
    val pass: String = "",
    val player: String = "builtin",        // builtin | vlc
    val streamFormat: String = "ts",       // ts | m3u8
    val playlistEveryHours: Int = 24,
    val epgEveryHours: Int = 24,
    val backgroundUpdates: Boolean = true,
    val epgShiftHours: Int = 0,
    val guideHours: Int = 24,
    val englishOnlyVod: Boolean = true,
    val hideAdultVod: Boolean = true,
    val yearRows: Int = 4,
    val showRatings: Boolean = true,
    val omdbKey: String = "",
    val startTab: Int = 0,                 // 0 Live TV, 1 On Demand
    val lastNode: String = "us",
    val showAdult: Boolean = false,
    val adultPin: String = "",
) {
    val hasAccount: Boolean get() = server.isNotBlank() && user.isNotBlank() && pass.isNotBlank()
}

object PrefsStore {
    private const val FILE = "fireguide_prefs"

    fun load(ctx: Context): Prefs {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val d = Prefs()
        return Prefs(
            server = sp.getString("server", d.server) ?: d.server,
            user = sp.getString("user", d.user) ?: d.user,
            pass = sp.getString("pass", d.pass) ?: d.pass,
            player = sp.getString("player", d.player) ?: d.player,
            streamFormat = sp.getString("streamFormat", d.streamFormat) ?: d.streamFormat,
            playlistEveryHours = sp.getInt("playlistEveryHours", d.playlistEveryHours),
            epgEveryHours = sp.getInt("epgEveryHours", d.epgEveryHours),
            backgroundUpdates = sp.getBoolean("backgroundUpdates", d.backgroundUpdates),
            epgShiftHours = sp.getInt("epgShiftHours", d.epgShiftHours),
            guideHours = sp.getInt("guideHours", d.guideHours),
            englishOnlyVod = sp.getBoolean("englishOnlyVod", d.englishOnlyVod),
            hideAdultVod = sp.getBoolean("hideAdultVod", d.hideAdultVod),
            yearRows = sp.getInt("yearRows", d.yearRows),
            showRatings = sp.getBoolean("showRatings", d.showRatings),
            omdbKey = sp.getString("omdbKey", d.omdbKey) ?: d.omdbKey,
            startTab = sp.getInt("startTab", d.startTab),
            lastNode = sp.getString("lastNode", d.lastNode) ?: d.lastNode,
            showAdult = sp.getBoolean("showAdult", d.showAdult),
            adultPin = sp.getString("adultPin", d.adultPin) ?: d.adultPin,
        )
    }

    fun save(ctx: Context, p: Prefs) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("server", p.server)
            .putString("user", p.user)
            .putString("pass", p.pass)
            .putString("player", p.player)
            .putString("streamFormat", p.streamFormat)
            .putInt("playlistEveryHours", p.playlistEveryHours)
            .putInt("epgEveryHours", p.epgEveryHours)
            .putBoolean("backgroundUpdates", p.backgroundUpdates)
            .putInt("epgShiftHours", p.epgShiftHours)
            .putInt("guideHours", p.guideHours)
            .putBoolean("englishOnlyVod", p.englishOnlyVod)
            .putBoolean("hideAdultVod", p.hideAdultVod)
            .putInt("yearRows", p.yearRows)
            .putBoolean("showRatings", p.showRatings)
            .putString("omdbKey", p.omdbKey)
            .putInt("startTab", p.startTab)
            .putString("lastNode", p.lastNode)
            .putBoolean("showAdult", p.showAdult)
            .putString("adultPin", p.adultPin)
            .apply()
    }
}
