package com.lumifold.wallpaper.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lumifold.wallpaper.model.WallpaperRepository
import com.lumifold.wallpaper.privacy.PrivacyController
import com.lumifold.wallpaper.privacy.PrivacyMode
import com.lumifold.wallpaper.privacy.PrivacyStartResult
import com.lumifold.wallpaper.privacy.PrivacyState
import com.lumifold.wallpaper.ui.MainActivity

/** Quick Settings tile that turns a boolean preference on and off. */
abstract class PreferenceTile : TileService() {

    protected abstract fun read(): Boolean
    protected abstract fun write(enabled: Boolean)
    protected open fun subtitle(enabled: Boolean): String = if (enabled) "On" else "Off"

    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        write(!read())
        refresh()
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val enabled = read()
        tile.state = if (enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = subtitle(enabled)
        tile.updateTile()
    }
}

class FoldEffectTileService : PreferenceTile() {
    override fun read() = WallpaperRepository.isFoldEffectEnabled(this)
    override fun write(enabled: Boolean) = WallpaperRepository.setFoldEffectEnabled(this, enabled)
}

class MotionTileService : PreferenceTile() {
    override fun read() = WallpaperRepository.isDynamicMotionEnabled(this)
    override fun write(enabled: Boolean) = WallpaperRepository.setDynamicMotionEnabled(this, enabled)

    override fun subtitle(enabled: Boolean): String = when {
        !enabled -> "Off"
        MotionPolicy.currentPause(this) == MotionPolicy.Pause.BATTERY_SAVER -> "Paused, saver"
        else -> "On"
    }
}

/**
 * Quick Settings tile for Virtual Privacy Screen. Stopping works directly from the tile; starting
 * opens Lumifold via [startActivityAndCollapse] with a [PendingIntent] because Android 14+ does
 * not exempt TileService clicks for camera foreground service starts.
 */
class PrivacyScreenTileService : TileService() {
    override fun onStartListening() {
        refresh()
    }

    override fun onClick() {
        if (PrivacyController.isActive(this)) {
            PrivacyController.stop(this)
            refresh()
            return
        }
        val mode = WallpaperRepository.getPrivacyMode(this)
        if (mode == PrivacyMode.TILT && PrivacyController.start(this, PrivacyMode.TILT) is PrivacyStartResult.Started) {
            refresh()
            return
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            this,
            4102,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(pending)
        } else {
            startActivity(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val active = PrivacyController.isActive(this)
        val mode = WallpaperRepository.getPrivacyMode(this)
        val snap = PrivacyState.snapshot.value
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.subtitle = when {
            !active -> "Off"
            mode == PrivacyMode.TILT -> "On, Tilt"
            snap.pausedReason != null -> "Paused"
            else -> "On, Camera"
        }
        tile.updateTile()
    }
}
