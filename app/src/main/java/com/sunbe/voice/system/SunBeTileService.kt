package com.sunbe.voice.system

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sunbe.voice.R
import com.sunbe.voice.SunBeApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SunBeTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val app = applicationContext as SunBeApp
        app.container.appScope.launch(Dispatchers.Main) {
            val current = app.container.repository.getSettings()
            val nextEnabled = !current.listeningEnabled
            app.container.repository.updateSettings { it.copy(listeningEnabled = nextEnabled) }
            if (nextEnabled) {
                ServiceWatchdogWorker.schedule(applicationContext)
                try {
                    VoiceMonitorService.start(applicationContext)
                } catch (_: Exception) {
                }
            } else {
                ServiceWatchdogWorker.cancel(applicationContext)
                VoiceMonitorService.stop(applicationContext)
            }
            refreshTile(nextEnabled)
        }
    }

    private fun refreshTile(forcedState: Boolean? = null) {
        val tile = qsTile ?: return
        val app = applicationContext as SunBeApp
        val active = forcedState ?: app.container.isServiceRunning.value
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                if (active) R.string.widget_status_listening else R.string.widget_status_paused
            )
        }
        tile.updateTile()
    }

    companion object {
        fun requestRefresh(context: Context) {
            try {
                requestListeningState(context, ComponentName(context, SunBeTileService::class.java))
            } catch (_: Exception) {
            }
        }
    }
}
