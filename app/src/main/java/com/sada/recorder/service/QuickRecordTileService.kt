package com.sada.recorder.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.sada.recorder.data.RecorderStatus
import com.sada.recorder.state.RecorderStateHolder

class QuickRecordTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        RecorderForegroundService.sendCommand(
            context = this,
            action = RecorderForegroundService.ACTION_TOGGLE,
            fromShortcut = false
        )
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val status = RecorderStateHolder.state.value.status
        when (status) {
            RecorderStatus.RECORDING -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "إيقاف وحفظ"
            }
            RecorderStatus.PAUSED -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = "متوقف مؤقتاً"
            }
            RecorderStatus.IDLE -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = "تسجيل صدى"
            }
        }
        tile.updateTile()
    }
}
