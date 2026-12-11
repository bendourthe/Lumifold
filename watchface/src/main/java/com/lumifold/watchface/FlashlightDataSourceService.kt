package com.lumifold.watchface

import android.app.PendingIntent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationRequest

/** A watch face button that shows a flashlight icon and opens the watch's Flashlight app. */
class FlashlightDataSourceService : ComplicationDataSourceService() {

    override fun onComplicationRequest(request: ComplicationRequest, listener: ComplicationRequestListener) {
        listener.onComplicationData(button())
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.MONOCHROMATIC_IMAGE) button() else null

    private fun button(): ComplicationData {
        val launch = packageManager.getLaunchIntentForPackage(FLASHLIGHT_PACKAGE)
        val tap = launch?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_flashlight_source)).build()
        return MonochromaticImageComplicationData.Builder(
            icon, PlainComplicationText.Builder(getString(R.string.wf_flashlight)).build()
        ).setTapAction(tap).build()
    }

    private companion object {
        const val FLASHLIGHT_PACKAGE = "com.google.android.clockwork.flashlight"
    }
}
