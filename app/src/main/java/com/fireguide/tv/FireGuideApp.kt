package com.fireguide.tv

import android.app.Application
import com.fireguide.tv.data.PrefsStore
import com.fireguide.tv.sync.Scheduler

class FireGuideApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Scheduler.schedule(this, PrefsStore.load(this))
    }
}
