package com.fireguide.tv.player

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.fireguide.tv.data.XtreamApi

/** Built-in full-screen player (Media3 / ExoPlayer). Back closes it. */
class PlayerActivity : ComponentActivity() {
    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView

    @OptIn(UnstableApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val url = intent.getStringExtra(PlayerLauncher.EXTRA_URL)
        if (url.isNullOrBlank()) {
            finish()
            return
        }

        view = PlayerView(this)
        view.setBackgroundColor(0xFF000000.toInt())
        setContentView(view)

        val dataSource = OkHttpDataSource.Factory(XtreamApi.http).setUserAgent("FireGuide/1.0")
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(dataSource))
            .build()
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    this@PlayerActivity,
                    "Couldn't play this one (${error.errorCodeName}). Try the VLC option or a different stream format in Settings.",
                    Toast.LENGTH_LONG,
                ).show()
            }
        })
        view.player = exo
        view.requestFocus()
        exo.setMediaItem(MediaItem.fromUri(url))
        exo.playWhenReady = true
        exo.prepare()
        player = exo
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK && ::view.isInitialized && view.dispatchKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        if (::view.isInitialized) view.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
