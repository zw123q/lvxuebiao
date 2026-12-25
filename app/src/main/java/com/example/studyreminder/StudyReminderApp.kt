package com.example.studyreminder

import android.app.Application

class StudyReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ThemeManager.applySaved(this)
        NotificationHelper.ensureChannel(this)
        TaskRepository(this).ensureSeeded()
    }
}
