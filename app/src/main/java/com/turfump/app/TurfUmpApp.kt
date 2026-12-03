package com.turfump.app

import android.app.Application
import com.turfump.app.session.MatchSession

class TurfUmpApp : Application() {
    lateinit var session: MatchSession
        private set

    override fun onCreate() {
        super.onCreate()
        session = MatchSession(this)
    }
}
