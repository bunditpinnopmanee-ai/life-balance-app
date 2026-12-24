package com.lifebalance.app.widget

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Central bridge allowing workers, alarm receivers, and UI actions to trigger
 * a Home Screen Glance Widget refresh safely from any thread.
 */
object LifeBalanceWidgetUpdater {

    fun enqueueUpdate(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            runCatching {
                LifeBalanceWidget.refreshAll(appContext)
            }
        }
    }
}
