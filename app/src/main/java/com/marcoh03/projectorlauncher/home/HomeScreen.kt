package com.marcoh03.projectorlauncher.home

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.Screen
import com.marcoh03.projectorlauncher.cinema.CinemaActivity
import com.marcoh03.projectorlauncher.cinema.ContinueItem
import com.marcoh03.projectorlauncher.cinema.Discovery
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.data.rememberRemoteImage
import com.marcoh03.projectorlauncher.player.PlayerActivity
import com.marcoh03.projectorlauncher.ui.ActionTile
import com.marcoh03.projectorlauncher.ui.AppCard
import com.marcoh03.projectorlauncher.ui.FocusCard
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RowPadding = PaddingValues(horizontal = 48.dp, vertical = 8.dp)

/** Remembers which tile had the focus, so coming back puts you where you were. */
private var lastFocus = "cinema"

@Composable
fun HomeScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version // redraw when favourites change
    var options by remember { mutableStateOf<AppInfo?>(null) }
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun req(key: String) = requesters.getOrPut(key) { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(50)
        runCatching { req(lastFocus).requestFocus() }.onFailure { runCatching { req("cinema").requestFocus() } }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF16233B), Palette.background, Palette.background)))) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { TopBar(state) }

            state.newDrive?.let { drive ->
                item {
                    Box(Modifier.padding(RowPadding)) {
                        FocusCard(
                            onClick = { state.newDrive = null; state.push(Screen.Files(drive.path)) },
                            modifier = Modifier.fillMaxWidth().focusRequester(req("drive")),
                            color = Palette.usb.copy(alpha = 0.35f), focusedColor = Palette.usb.copy(alpha = 0.6f), scale = 1.02f,
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Usb, null, modifier = Modifier.size(28.dp))
                                Spacer(Modifier.width(14.dp))
                                Text("${drive.name} conectada — pulsa OK para ver sus archivos", fontSize = 17.sp)
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    item { CinemaTile(state, Modifier.focusRequester(req("cinema"))) { lastFocus = "cinema" } }
                    item {
                        val connected = state.inputs.filter { it.connected && it.parentId == null }
                        ActionTile(
                            "HDMI",
                            when {
                                state.inputs.isEmpty() -> "Elegir fuente"
                                connected.size == 1 -> "${connected[0].label} activo"
                                else -> "${state.inputs.count { it.parentId == null }} entradas"
                            },
                            Icons.Default.Cable, Palette.hdmi,
                            onClick = { lastFocus = "hdmi"; state.push(Screen.Inputs) },
                            modifier = Modifier.focusRequester(req("hdmi")),
                        )
                    }
                    item {
                        val usb = state.volumes.filter { it.removable }
                        ActionTile(
                            "USB",
                            usb.firstOrNull()?.name ?: "Sin memoria USB",
                            Icons.Default.Usb, Palette.usb,
                            onClick = {
                                lastFocus = "usb"
                                state.push(Screen.Files(usb.singleOrNull()?.path))
                            },
                            modifier = Modifier.focusRequester(req("usb")),
                        )
                    }
                    item {
                        ActionTile(
                            "Play Store", "Instalar apps", Icons.Default.Shop, Palette.store,
                            onClick = { lastFocus = "store"; openStore(context) },
                            modifier = Modifier.focusRequester(req("store")),
                        )
                    }
                    item {
                        ActionTile(
                            "Duplicar", "Desde el iPhone", Icons.Default.ScreenShare, Palette.mirror,
                            onClick = { lastFocus = "mirror"; state.push(Screen.Mirroring) },
                            modifier = Modifier.focusRequester(req("mirror")),
                        )
                    }
                    item {
                        ActionTile(
                            "Ajustes", "Wi-Fi, imagen…", Icons.Default.Settings, Palette.settings,
                            onClick = { lastFocus = "settings"; state.push(Screen.Settings) },
                            modifier = Modifier.focusRequester(req("settings")),
                        )
                    }
                }
            }

            val watching = state.cinema.continueWatching
            if (state.cinema.online == true && watching.isNotEmpty()) {
                item {
                    Column(Modifier.padding(top = 8.dp)) {
                        SectionTitle("Seguir viendo · Home Cinema", Modifier.padding(start = 48.dp))
                        LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(watching, key = { it.fileId }) { item ->
                                ContinueCard(item) {
                                    context.startActivity(PlayerActivity.cinema(context, state.cinema.url!!, item.fileId, item.position))
                                }
                            }
                        }
                    }
                }
            }

            item {
                val apps = state.homeApps()
                val favorites = state.prefs.favorites
                Column(Modifier.padding(top = 12.dp)) {
                    SectionTitle(if (favorites.isEmpty()) "Apps" else "Mis apps", Modifier.padding(start = 48.dp))
                    LazyRow(contentPadding = RowPadding, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(apps, key = { it.packageName }) { app ->
                            AppCard(
                                app,
                                onClick = { Apps.launch(context, app.packageName) },
                                onLongClick = { options = app },
                                favorite = app.packageName in favorites,
                            )
                        }
                        item {
                            FocusCard(onClick = { lastFocus = "allapps"; state.push(Screen.AllApps) }, modifier = Modifier.width(160.dp).height(90.dp).focusRequester(req("allapps"))) {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Icon(Icons.Default.Apps, null, modifier = Modifier.size(30.dp))
                                    Text("Todas las apps", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Mantén pulsado OK sobre una app para añadirla a Inicio, moverla o desinstalarla.",
                    fontSize = 12.sp, color = Palette.textDim, modifier = Modifier.padding(start = 48.dp, top = 16.dp),
                )
            }
        }
    }

    options?.let { app -> AppOptionsDialog(state, app) { options = null } }
}

@Composable
private fun CinemaTile(state: LauncherState, modifier: Modifier, onFocusSaved: () -> Unit) {
    val context = LocalContext.current
    val c = state.cinema
    ActionTile(
        "Home Cinema",
        when {
            c.url == null -> "Configurar"
            c.online == true -> "Conectado · ${c.name}"
            c.online == false -> "Servidor apagado"
            else -> "Conectando…"
        },
        Icons.Default.Theaters, Palette.cinema,
        onClick = {
            onFocusSaved()
            val url = c.url
            if (url == null) state.push(Screen.CinemaSetup) else context.startActivity(CinemaActivity.intent(context, url))
        },
        onLongClick = { onFocusSaved(); state.push(Screen.CinemaSetup) },
        modifier = modifier,
        width = 150.dp,
    )
}

@Composable
private fun ContinueCard(item: ContinueItem, onClick: () -> Unit) {
    val image = rememberRemoteImage(item.image, 400).value
    Column(Modifier.width(196.dp)) {
        FocusCard(onClick = onClick, modifier = Modifier.width(196.dp).height(110.dp)) {
            Box(Modifier.fillMaxSize()) {
                if (image != null) Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                if (item.duration > 0 && item.position > 0) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.3f)))
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth((item.position / item.duration).toFloat().coerceIn(0f, 1f)).height(4.dp).background(Palette.cinema))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text((if (item.upNext) "Siguiente · " else "") + (item.episode ?: "Película"), fontSize = 12.sp, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TopBar(state: LauncherState) {
    val context = LocalContext.current
    val now by produceState(Date()) {
        while (true) { value = Date(); delay(10_000) }
    }
    val network by produceState<Pair<Boolean, String>>(false to "", state.cinema) {
        while (true) { value = networkLabel(context); delay(30_000) }
    }
    val es = Locale("es")
    Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 48.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(SimpleDateFormat("HH:mm", es).format(now), fontSize = 36.sp, fontWeight = FontWeight.Light)
            Text(SimpleDateFormat("EEEE, d 'de' MMMM", es).format(now).replaceFirstChar { it.titlecase(es) }, fontSize = 15.sp, color = Palette.textDim)
        }
        Icon(if (network.first) Icons.Default.Wifi else Icons.Default.WifiOff, null, tint = if (network.first) Palette.text else Palette.warn, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Text(network.second, fontSize = 14.sp, color = Palette.textDim)
    }
}

private fun networkLabel(context: Context): Pair<Boolean, String> {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false to "Sin red"
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false to "Sin conexión"
    val kind = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Cable"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        else -> "Red"
    }
    val ip = Discovery.localNetwork(context)?.first?.hostAddress
    return true to listOfNotNull(kind, ip).joinToString(" · ")
}

fun openStore(context: Context) {
    val pkg = (listOf(Apps.PLAY_STORE) + Apps.OTHER_STORES).firstOrNull { Apps.isInstalled(context, it) && Apps.launchIntent(context, it) != null }
    if (pkg != null) Apps.launch(context, pkg)
    else Toast.makeText(context, "Este proyector no tiene Play Store ni otra tienda de apps instalada.", Toast.LENGTH_LONG).show()
}
