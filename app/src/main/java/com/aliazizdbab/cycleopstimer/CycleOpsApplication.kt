package com.aliazizdbab.cycleopstimer

import android.app.Application
import com.aliazizdbab.cycleopstimer.data.AppPreferencesRepository
import com.aliazizdbab.cycleopstimer.data.SessionHistoryRepository
import com.aliazizdbab.cycleopstimer.service.TimerAlertManager
import com.aliazizdbab.cycleopstimer.service.TimerServiceController
import com.aliazizdbab.cycleopstimer.update.GitHubUpdateManager

class CycleOpsApplication : Application() {

    lateinit var repository: AppPreferencesRepository
        private set

    lateinit var historyRepository: SessionHistoryRepository
        private set

    lateinit var alertManager: TimerAlertManager
        private set

    lateinit var timerController: TimerServiceController
        private set

    lateinit var updateManager: GitHubUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        repository = AppPreferencesRepository(this)
        historyRepository = SessionHistoryRepository(this)
        alertManager = TimerAlertManager(this)
        timerController = TimerServiceController(this, repository)
        updateManager = GitHubUpdateManager(this)
    }
}
