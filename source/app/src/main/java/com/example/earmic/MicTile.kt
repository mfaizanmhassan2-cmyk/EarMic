package com.example.earmic

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class MicTile : TileService() {
    companion object {
        var current: MicTile? = null
        fun refresh(c: Context) {
            current?.render()
            try { TileService.requestListeningState(c, ComponentName(c, MicTile::class.java)) } catch (e: Exception) { }
        }
    }

    override fun onStartListening() { current = this; render() }
    override fun onStopListening() { current = null }

    override fun onClick() {
        Mode.set(this, Mode.next(Mode.get(this)))
        render()
    }

    private fun render() {
        val m = Mode.get(this)
        qsTile?.apply {
            label = L.t(this@MicTile, when (m) { Mode.OFF -> "EarMic Off"; Mode.AUTO -> "EarMic Auto"; else -> "EarMic On" })
            subtitle = L.t(this@MicTile, when (m) { Mode.OFF -> "Off"; Mode.AUTO -> "Auto"; else -> "Always on" })
            icon = Icon.createWithResource(this@MicTile, when (m) {
                Mode.OFF -> R.drawable.ic_tile_off
                Mode.AUTO -> R.drawable.ic_tile_auto
                else -> R.drawable.ic_tile_on
            })
            state = if (m == Mode.OFF) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            updateTile()
        }
    }
}
