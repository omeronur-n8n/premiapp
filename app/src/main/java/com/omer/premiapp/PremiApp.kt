package com.omer.premiapp

import android.app.Application

class PremiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Fx.init(this)
        Reminders.createChannel(this)
        Repo.init(this)
        Reminders.scheduleDailyCheck(this)
        Reminders.rescheduleAll(this)
    }
}
