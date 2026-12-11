package com.asa.alarm

import android.app.Application
import com.asa.alarm.data.AlarmRepository
import com.asa.alarm.data.RepoHolder

class AsaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RepoHolder.repo = AlarmRepository(this)
    }
}
