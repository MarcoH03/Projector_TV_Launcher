package com.marcoh03.projectorlauncher.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.ui.ActionSheet
import com.marcoh03.projectorlauncher.ui.AppArt
import com.marcoh03.projectorlauncher.ui.LiftTile
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.SafeH
import com.marcoh03.projectorlauncher.ui.SafeV
import com.marcoh03.projectorlauncher.ui.TileW
import kotlinx.coroutines.delay

/** Every installed app, in the same 5-column grid as the home screen (Play Store first). */
@Composable
fun AllAppsScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version
    var options by remember { mutableStateOf<AppInfo?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(state.apps.isNotEmpty()) { delay(50); runCatching { first.requestFocus() } }
    val favorites = state.prefs.favorites
    Column(
        Modifier.fillMaxSize().background(Palette.background)
            .background(Brush.verticalGradient(listOf(Palette.settings.copy(alpha = 0.28f), Color.Transparent), endY = 520f))
            .padding(top = SafeV),
    ) {
        // Like an open folder on Apple TV: its name centred at the top, the apps below.
        Text("Todas las apps", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        Text(
            "${state.apps.size} apps · mantén pulsado OK o pulsa Menú para más opciones",
            fontSize = 16.sp, color = Palette.textDim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.FixedSize(TileW),
            // Room above and below for the 12 % lift of a selected tile.
            contentPadding = PaddingValues(start = SafeH, end = SafeH, top = 34.dp, bottom = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(state.apps, key = { _, app -> app.packageName }) { i, app ->
                LiftTile(
                    onClick = { Apps.launch(context, app.packageName) },
                    onLongClick = { options = app },
                    label = app.label,
                    width = TileW,
                    modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyUp && e.key == Key.Menu) { options = app; true } else false
                    },
                ) {
                    AppArt(app)
                    if (app.packageName in favorites) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(6.dp).size(22.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Star, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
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
    ActionSheet(app.label, app.packageName, onDismiss) {
        ListRow("Abrir", { onDismiss(); Apps.launch(context, app.packageName) }, Modifier.focusRequester(first), icon = Icons.AutoMirrored.Filled.OpenInNew)
        ListRow(
            if (favorite) "Quitar de Inicio" else "Añadir a Inicio", { state.toggleFavorite(app.packageName); onDismiss() },
            icon = if (favorite) Icons.Default.StarBorder else Icons.Default.Star,
        )
        if (favorite) {
            ListRow("Mover a la izquierda", { state.moveFavorite(app.packageName, -1) }, icon = Icons.AutoMirrored.Filled.ArrowBack)
            ListRow("Mover a la derecha", { state.moveFavorite(app.packageName, 1) }, icon = Icons.AutoMirrored.Filled.ArrowForward)
        } else if (state.prefs.favorites.isEmpty()) {
            ListRow(if (hidden) "Mostrar en Inicio" else "Ocultar de Inicio", { state.toggleHidden(app.packageName); onDismiss() }, icon = Icons.Default.VisibilityOff)
        }
        ListRow("Información de la app", { onDismiss(); Apps.openAppInfo(context, app.packageName) }, icon = Icons.Default.Info)
        ListRow("Desinstalar", { onDismiss(); Apps.uninstall(context, app.packageName) }, icon = Icons.Default.Delete, status = Palette.cinema)
    }
}

/** Pick one installed app (the projector's source app, its settings app…). */
@Composable
fun AppPickerDialog(title: String, apps: List<AppInfo>, onPick: (AppInfo?) -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
    ActionSheet(title, "Elige una app instalada", { onPick(null) }) {
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp)) {
            items(apps.size) { i ->
                val app = apps[i]
                ListRow(
                    app.label, { onPick(app) }, if (i == 0) Modifier.focusRequester(first) else Modifier,
                    subtitle = app.packageName,
                    leading = { Box(Modifier.size(width = 48.dp, height = 27.dp)) { AppArt(app) } },
                )
            }
        }
    }
}
