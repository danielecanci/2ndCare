package org.secondcare.launcher

import android.app.Application
import org.secondcare.launcher.core.Graph

class SecondCareApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
