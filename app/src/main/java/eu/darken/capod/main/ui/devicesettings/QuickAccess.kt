package eu.darken.capod.main.ui.devicesettings

import android.app.PendingIntent
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.airconnect.strings.R as AirR
import eu.darken.capod.R
import eu.darken.capod.main.ui.tile.AncTileService
import eu.darken.capod.main.ui.widget.*

private fun pin(context: Context, anc: Boolean): Boolean {
    // The app supports Android 8 (API 26) and newer.
    val manager = AppWidgetManager.getInstance(context)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val provider = if (anc) AncWidgetProvider::class.java else WidgetProvider::class.java
    // The launcher supplies EXTRA_APPWIDGET_ID when the user confirms pinning.
    val flags = PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_CANCEL_CURRENT or
        if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
    val setup = PendingIntent.getActivity(context, if (anc) 321 else 320,
        Intent(context, WidgetConfigurationActivity::class.java), flags)
    return manager.requestPinAppWidget(ComponentName(context,provider), null, setup)
}

@Composable
internal fun QuickAccess() {
    val context = LocalContext.current
    val tileLabel = stringResource(R.string.tile_anc_label)
    var notice by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(modifier = Modifier.fillMaxWidth(),onClick = {
            notice = AirR.string.pearl_manual
            if (Build.VERSION.SDK_INT >= 33) runCatching {
                context.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
                    ComponentName(context, AncTileService::class.java),
                    tileLabel,
                    Icon.createWithResource(context,R.drawable.ic_anc_on),
                    context.mainExecutor,
                ) { code ->
                    if (code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                        code == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
                        notice = AirR.string.pearl_added
                }
            }
        }) { Text(stringResource(AirR.string.pearl_tile)) }
        for (anc in listOf(false,true)) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                notice = if (runCatching { pin(context,anc) }.getOrDefault(false))
                    AirR.string.pearl_setup else AirR.string.pearl_widgets
            }) { Text(stringResource(if (anc) AirR.string.pearl_anc else AirR.string.pearl_battery)) }
        }
        Text(stringResource(if (notice == 0) AirR.string.pearl_hint else notice),
            style = MaterialTheme.typography.bodySmall)
    }
}
