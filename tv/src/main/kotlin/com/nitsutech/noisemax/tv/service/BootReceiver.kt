package com.nitsutech.noisemax.tv.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nitsutech.noisemax.tv.storage.TvPreferencesStore

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON") {
            val settings = TvPreferencesStore(context).loadSettings()
            if (settings.serviceEnabled) {
                NoiseMaxService.start(context)
            }
        }
    }
}
