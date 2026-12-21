package com.fireguide.tv.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.fireguide.tv.data.Prefs

object PlayerLauncher {
    const val EXTRA_URL = "url"
    const val EXTRA_TITLE = "title"

    /** Opens VLC when chosen in Settings (and installed); otherwise the built-in player. */
    fun play(ctx: Context, prefs: Prefs, url: String, title: String) {
        if (prefs.player == "vlc") {
            val vlc = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(url), "video/*")
                setPackage("org.videolan.vlc")
                putExtra("title", title)
            }
            try {
                ctx.startActivity(vlc)
                return
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(ctx, "VLC isn't installed, so the built-in player is being used.", Toast.LENGTH_LONG).show()
            }
        }
        ctx.startActivity(
            Intent(ctx, PlayerActivity::class.java)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_TITLE, title),
        )
    }
}
