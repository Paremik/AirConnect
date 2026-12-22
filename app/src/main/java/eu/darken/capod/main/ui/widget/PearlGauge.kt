package eu.darken.capod.main.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.appcompat.content.res.AppCompatResources

internal val WidgetRenderState.gaugeColor: Int?
    get() = when (WidgetTheme.matchPreset(theme)) {
        WidgetTheme.Preset.AMOLED, WidgetTheme.Preset.ICE -> resolvedIconColor
        else -> null
    }

// RemoteViews can display a small bitmap without waking the app to animate it.
internal fun gauge(context: Context, icon: Int, percent: Float, color: Int) =
    createBitmap(120,120).also { bitmap ->
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
            this.color = color
            alpha = 52
        }
        canvas.drawCircle(60f,60f,54f,paint)
        if (percent > 0f && percent <= 1f) {
            paint.color = if (percent <= .15f) 0xFFFF896F.toInt() else color
            canvas.drawArc(6f,6f,114f,114f,-90f,360f*percent,false,paint)
        }
        AppCompatResources.getDrawable(context, icon)?.mutate()?.apply {
            setBounds(26,26,94,94)
            setTint(color)
            draw(canvas)
        }
    }
