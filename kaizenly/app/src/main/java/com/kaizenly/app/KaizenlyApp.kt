package com.kaizenly.app

import android.app.Application
import com.kaizenly.app.engine.AllowedPackages
import com.kaizenly.app.engine.LockManager
import com.kaizenly.app.engine.RoutineScheduler

class KaizenlyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        LockManager.init(this)
        AllowedPackages.refresh(this)
        try {
            RoutineScheduler.rescheduleAll(this)
        } catch (_: Throwable) {
        }
    }
}
