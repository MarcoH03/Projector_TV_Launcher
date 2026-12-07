package com.marcoh03.projectorlauncher.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.ui.AppCard
import com.marcoh03.projectorlauncher.ui.CardShape
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import kotlinx.coroutines.delay

@Composable
fun AllAppsScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version
    var options by remember { mutableStateOf<AppInfo?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(state.apps.isNotEmpty()) { delay(50); runCatching { first.requestFocus() } }
    val favorites = state.prefs.favorites
    ScreenScaffold("Todas las apps", "${state.apps.size} apps · mantén pulsado OK para más opciones") {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(160.dp),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(state.apps, key = { it.packageName }) { app ->
                AppCard(
                    app,
                    onClick = { Apps.launch(context, app.packageName) },
                    onLongClick = { options = app },
                    favorite = app.packageName in favorites,
                    modifier = if (app == state.apps.first()) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
    options?.let { app -> AppOptionsDialog(state, app) { options = null } }
}

/** What you can do with an app: open, pin to the home screen, move, hide, info, uninstall. */
@Composable
fun AppOptionsDialog(state: LauncherState, app: AppInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val favorite = app.packageName in state.prefs.favorites
    val hidden = app.packageName in state.prefs.hiddenApps
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.widthIn(min = 380.dp, max = 460.dp).background(Palette.surface, CardShape).padding(16.dp)) {
            Text(app.label, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
            ListRow("Abrir", { onDismiss(); Apps.launch(context, app.packageName) }, Modifier.focusRequester(first), icon = Icons.AutoMirrored.Filled.OpenInNew)
            ListRow(if (favorite) "Quitar de Inicio" else "Añadir a Inicio", { state.toggleFavorite(app.packageName); onDismiss() }, icon = Icons.Default.Star)
            if (favorite) {
                ListRow("Mover a la izquierda", { state.moveFavorite(app.packageName, -1) }, icon = Icons.AutoMirrored.Filled.ArrowBack)
                ListRow("Mover a la derecha", { state.moveFavorite(app.packageName, 1) }, icon = Icons.AutoMirrored.Filled.ArrowForward)
            } else if (state.prefs.favorites.isEmpty()) {
                ListRow(if (hidden) "Mostrar en Inicio" else "Ocultar de Inicio", { state.toggleHidden(app.packageName); onDismiss() }, icon = Icons.Default.VisibilityOff)
            }
            ListRow("Información de la app", { onDismiss(); Apps.openAppInfo(context, app.packageName) }, icon = Icons.Default.Info)
            ListRow("Desinstalar", { onDismiss(); Apps.uninstall(context, app.packageName) }, icon = Icons.Default.Delete, iconTint = Palette.cinema)
        }
    }
}

/** Pick one installed app (the projector's source app, its settings app…). */
@Composable
fun AppPickerDialog(title: String, apps: List<AppInfo>, onPick: (AppInfo?) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    Dialog(onDismissRequest = { onPick(null) }) {
        Column(Modifier.widthIn(min = 420.dp, max = 520.dp).background(Palette.surface, CardShape).padding(16.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, bottom = 8.dp))
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth()) {
                items(apps.size) { i ->
                    val app = apps[i]
                    ListRow(app.label, { onPick(app) }, if (i == 0) Modifier.focusRequester(first) else Modifier,
                        subtitle = app.packageName, icon = Icons.Default.PushPin)
                }
            }
        }
    }
}
