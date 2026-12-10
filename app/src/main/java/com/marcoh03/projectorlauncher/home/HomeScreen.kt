package com.marcoh03.projectorlauncher.home

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Input
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.SettingsInputHdmi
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.Screen
import com.marcoh03.projectorlauncher.cinema.CinemaActivity
import com.marcoh03.projectorlauncher.cinema.ContinueItem
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.data.rememberAppImage
import com.marcoh03.projectorlauncher.data.rememberRemoteImage
import com.marcoh03.projectorlauncher.device.Projector
import com.marcoh03.projectorlauncher.inputs.Inputs
import com.marcoh03.projectorlauncher.mirroring.Mirroring
import com.marcoh03.projectorlauncher.player.PlayerActivity
import com.marcoh03.projectorlauncher.ui.AppArt
import com.marcoh03.projectorlauncher.ui.CardShape
import com.marcoh03.projectorlauncher.ui.FolderArt
import com.marcoh03.projectorlauncher.ui.GlyphArt
import com.marcoh03.projectorlauncher.ui.LiftTile
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ProgressLine
import com.marcoh03.projectorlauncher.ui.SafeH
import com.marcoh03.projectorlauncher.ui.SafeV
import com.marcoh03.projectorlauncher.ui.TileGap
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val COLUMNS = 5
private val ShelfHeight = 330.dp

/** The tile that had the focus, so coming back from an app or a screen puts you where you were. */
internal var lastFocus = "cinema"

/** Something shown in the Top Shelf: reachable by pressing ▲ from the tile below. */
private sealed interface ShelfItem {
    data class Watch(val item: ContinueItem) : ShelfItem
    data class Chip(val label: String, val icon: ImageVector, val status: Color? = null, val action: () -> Unit) : ShelfItem
}

private data class Shelf(
    val title: String,
    val subtitle: String,
    val color: Color,
    val items: List<ShelfItem> = emptyList(),
    val hero: String? = null,
)

/**
 * The home screen, in the spirit of Apple TV: a Top Shelf that shows what the selected tile offers
 * (Continue Watching for Home Cinema, the inputs for HDMI…), then the built-in functions and the apps,
 * as tiles that lift when selected.
 */
@Composable
fun HomeScreen(state: LauncherState) {
    val context = LocalContext.current
    state.prefs.version // redraw when favourites change
    var owner by remember { mutableStateOf(lastFocus) }
    var options by remember { mutableStateOf<AppInfo?>(null) }
    val listState = rememberLazyListState()
    val requesters = remember { HashMap<String, FocusRequester>() }
    fun req(key: String) = requesters.getOrPut(key) { FocusRequester() }
    fun focusOn(key: String) { owner = key; lastFocus = key }

    LaunchedEffect(state.homeTick) {
        // The remote's Home button: back to the top, first tile.
        if (state.homeTick > 0) { listState.scrollToItem(0); lastFocus = "cinema" }
        delay(60)
        runCatching { req(lastFocus).requestFocus() }.onFailure { runCatching { req("cinema").requestFocus() } }
    }

    val apps = state.homeApps()
    val shelf = shelfFor(context, state, owner, apps)
    val glow by animateColorAsState(shelf.color, tween(500), label = "glow")

    Box(Modifier.fillMaxSize().background(Palette.background)) {
        // Background: the hero picture of the shelf, or a soft glow in the colour of the selected tile.
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(glow.copy(alpha = 0.38f), Color.Transparent), center = Offset(220f, 120f), radius = 1100f)))
        AnimatedContent(shelf.hero, transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(600)) }, label = "hero") { url ->
            if (url != null) HeroImage(url)
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 60.dp)) {
            item { TopShelf(shelf, downTo = req(owner)) }

            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = SafeH), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    Shortcut("cinema", "Home Cinema", Icons.Default.Movie, Palette.cinema, ::req, ::focusOn,
                        onLongClick = { state.push(Screen.CinemaSetup) }) {
                        val url = state.cinema.url
                        if (url == null) state.push(Screen.CinemaSetup) else context.startActivity(CinemaActivity.intent(context, url))
                    }
                    Shortcut("hdmi", "HDMI", Icons.Default.SettingsInputHdmi, Palette.hdmi, ::req, ::focusOn) { state.push(Screen.Inputs) }
                    Shortcut("usb", "USB", Icons.Default.Usb, Palette.usb, ::req, ::focusOn) {
                        state.push(Screen.Files(state.volumes.filter { it.removable }.singleOrNull()?.path))
                    }
                    Shortcut("mirror", "Duplicar", Icons.Default.ScreenShare, Palette.mirror, ::req, ::focusOn) { state.push(Screen.Mirroring) }
                    Shortcut("settings", "Ajustes", Icons.Default.Settings, Palette.settings, ::req, ::focusOn) { state.push(Screen.Settings) }
                }
            }

            // The apps, then the "all apps" folder in the last place, like a folder on Apple TV.
            val rows = (apps.map<AppInfo, AppInfo?> { it } + null).chunked(COLUMNS)
            items(rows.size) { r ->
                Row(Modifier.fillMaxWidth().padding(start = SafeH, end = SafeH, top = if (r == 0) 30.dp else 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                    for (app in rows[r]) {
                        if (app == null) {
                            LiftTile(
                                onClick = { lastFocus = "allapps"; state.push(Screen.AllApps) }, label = "Todas las apps",
                                onFocus = { focusOn("allapps") }, modifier = Modifier.focusRequester(req("allapps")),
                            ) { FolderArt(state.apps) }
                            continue
                        }
                        val key = "app:${app.packageName}"
                        LiftTile(
                            onClick = { Apps.launch(context, app.packageName) },
                            onLongClick = { options = app },
                            label = app.label,
                            onFocus = { focusOn(key) },
                            modifier = Modifier.focusRequester(req(key)).onPreviewKeyEvent { e ->
                                // The remote's Menu button opens the app's options too.
                                if (e.type == KeyEventType.KeyUp && e.key == Key.Menu) { options = app; true } else false
                            },
                        ) { AppArt(app) }
                    }
                }
            }

        }
    }

    options?.let { app -> AppOptionsDialog(state, app) { options = null } }
}

@Composable
private fun Shortcut(
    key: String, label: String, icon: ImageVector, color: Color,
    req: (String) -> FocusRequester, focusOn: (String) -> Unit,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit,
) {
    LiftTile(
        onClick = { lastFocus = key; onClick() }, onLongClick = onLongClick, label = label,
        onFocus = { focusOn(key) }, modifier = Modifier.focusRequester(req(key)),
    ) { GlyphArt(icon, color) }
}

/** The Top Shelf: the selected tile's title, a line about it, and what it offers. */
@Composable
private fun TopShelf(shelf: Shelf, downTo: FocusRequester) {
    val context = LocalContext.current
    Box(Modifier.fillMaxWidth().height(ShelfHeight).padding(top = SafeV, bottom = 36.dp)) {
        Clock(Modifier.align(Alignment.TopEnd).padding(end = SafeH))
        Column(Modifier.align(Alignment.BottomStart)) {
            AnimatedContent(shelf.title to shelf.subtitle, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) }, label = "shelf") { (title, subtitle) ->
                Column(Modifier.padding(start = SafeH, end = SafeH)) {
                    Text(title, fontSize = 40.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, fontSize = 18.sp, color = Palette.text.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (shelf.items.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                // Runs to the edge of the screen, so it is clear that there is more to the right.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(26.dp), contentPadding = PaddingValues(start = SafeH, end = SafeH)) {
                    items(shelf.items) { item ->
                        val down = Modifier.focusProperties { this.down = downTo }
                        when (item) {
                            is ShelfItem.Watch -> WatchCard(item.item, down) {
                                lastFocus = "cinema"
                                val url = com.marcoh03.projectorlauncher.data.Prefs.get(context).cinemaUrl ?: return@WatchCard
                                context.startActivity(PlayerActivity.cinema(context, url, item.item.fileId, item.item.position))
                            }
                            is ShelfItem.Chip -> ShelfCard(item, down)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchCard(item: ContinueItem, modifier: Modifier, onClick: () -> Unit) {
    val image = rememberRemoteImage(item.image, 360).value
    LiftTile(onClick = onClick, modifier = modifier, width = 220.dp, height = 124.dp, dim = false) {
        if (image != null) Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text((if (item.upNext) "Siguiente · " else "") + (item.episode ?: "Película"), fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.duration > 0 && item.position > 0) {
                Spacer(Modifier.height(6.dp))
                ProgressLine((item.position / item.duration).toFloat(), Color.White, Modifier.fillMaxWidth())
            }
        }
    }
}

/** A quick action in the Top Shelf, like a tile of Apple TV's Control Center: selected, it turns white. */
@Composable
private fun ShelfCard(item: ShelfItem.Chip, modifier: Modifier) {
    Surface(
        onClick = item.action,
        modifier = modifier.size(width = 168.dp, height = 96.dp),
        shape = ClickableSurfaceDefaults.shape(CardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.13f), contentColor = Palette.text,
            focusedContainerColor = Palette.focusBg, focusedContentColor = Palette.focusText,
            pressedContainerColor = Palette.focusBg, pressedContentColor = Palette.focusText,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.14f),
        glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.85f), 26.dp)),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(item.icon, null, tint = LocalContentColor.current, modifier = Modifier.size(26.dp))
                Spacer(Modifier.weight(1f))
                if (item.status != null) Box(Modifier.size(10.dp).background(item.status, RoundedCornerShape(5.dp)))
            }
            Text(item.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Full-width artwork behind the Top Shelf, fading into the background. */
@Composable
private fun HeroImage(url: String) {
    val image = rememberRemoteImage(url, 1280).value ?: return
    Box(Modifier.fillMaxWidth().height(470.dp)) {
        Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Palette.background.copy(alpha = 0.92f), 0.55f to Palette.background.copy(alpha = 0.35f), 1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Palette.background)))
    }
}

@Composable
private fun Clock(modifier: Modifier) {
    val context = LocalContext.current
    val now by produceState(Date()) { while (true) { value = Date(); delay(10_000) } }
    val online by produceState(true) { while (true) { value = isOnline(context); delay(30_000) } }
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(if (online) Icons.Default.Wifi else Icons.Default.WifiOff, null, tint = if (online) Palette.text.copy(alpha = 0.7f) else Palette.warn, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(SimpleDateFormat(pattern, Locale("es")).format(now), fontSize = 24.sp, fontWeight = FontWeight.Light)
    }
}

private fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
    return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}

/** What the Top Shelf shows for the selected tile. */
@Composable
private fun shelfFor(context: Context, state: LauncherState, owner: String, apps: List<AppInfo>): Shelf {
    fun open(intentAction: String) = { Apps.start(context, Intent(intentAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Unit }
    return when (owner) {
        "cinema" -> {
            val c = state.cinema
            val watching = if (c.online == true) c.continueWatching else emptyList()
            Shelf(
                "Home Cinema",
                when {
                    c.url == null -> "Pulsa OK para conectar con el servidor de tu portátil"
                    c.online == true && watching.isNotEmpty() -> "Seguir viendo · ${c.name}"
                    c.online == true -> "Conectado a ${c.name}"
                    c.online == false -> "El servidor no responde: abre Home Cinema en el portátil"
                    else -> "Conectando…"
                },
                Palette.cinema,
                watching.map { ShelfItem.Watch(it) },
                hero = watching.firstOrNull()?.image,
            )
        }
        "hdmi" -> {
            val inputs = state.inputs.filter { it.parentId == null }
            val chips = inputs.map { i ->
                ShelfItem.Chip(i.label, Icons.Default.SettingsInputHdmi, if (i.connected) Palette.ok else null) { Inputs.open(context, i) }
            } + listOfNotNull(
                if (Projector.has(context, Projector.SOURCE)) ShelfItem.Chip("Fuentes del proyector", Icons.Default.Input) { Projector.open(context, Projector.SOURCE, "Fuentes") } else null,
            )
            val live = inputs.count { it.connected && it.state != null }
            Shelf("HDMI", when {
                inputs.isEmpty() -> "Pulsa OK para elegir la fuente"
                live > 0 -> "$live con señal · pulsa ▲ para ir directo"
                else -> "Conecta un aparato al HDMI del proyector"
            }, Palette.hdmi, chips)
        }
        "usb" -> {
            val usb = state.volumes.filter { it.removable }
            val chips = usb.map { v -> ShelfItem.Chip(v.name, Icons.Default.Usb) { state.push(Screen.Files(v.path)) } } +
                Projector.FILE_MANAGERS.firstOrNull { Projector.has(context, it) }?.let { pkg ->
                    listOf(ShelfItem.Chip("Gestor de archivos", Icons.Default.Folder) { Projector.open(context, pkg, "Gestor de archivos") })
                }.orEmpty()
            Shelf("USB", if (usb.isEmpty()) "Conecta una memoria USB para ver vídeos, música y fotos" else "Vídeos, música y fotos de tu memoria", Palette.usb, chips)
        }
        "mirror" -> {
            val receivers = Mirroring.receivers(state.apps, state.prefs.mirroringApp).take(4)
            Shelf("Duplicar pantalla", "Ver en el proyector la pantalla del iPhone o de un Android", Palette.mirror,
                receivers.map { a -> ShelfItem.Chip(a.label, Icons.Default.ScreenShare) { Apps.launch(context, a.packageName) } })
        }
        "settings" -> Shelf("Ajustes", "Imagen del proyector, red y el launcher · pulsa ▲ para los accesos rápidos", Palette.settings, listOf(
            ShelfItem.Chip("Imagen", Icons.Default.Palette) { Projector.open(context, Projector.PICTURE, "Ajustes de imagen") },
            ShelfItem.Chip("Trapecio", Icons.Default.Crop) { Projector.open(context, Projector.KEYSTONE, "Trapecio") },
            ShelfItem.Chip("Enfoque", Icons.Default.CenterFocusStrong) { Projector.open(context, Projector.AUTOFOCUS, "Enfoque") },
            ShelfItem.Chip("Estado", Icons.Default.Thermostat) { state.push(Screen.Health) },
            ShelfItem.Chip("Wi-Fi", Icons.Default.Wifi, action = open(Settings.ACTION_WIFI_SETTINGS)),
            ShelfItem.Chip("Bluetooth", Icons.Default.Bluetooth, action = open(Settings.ACTION_BLUETOOTH_SETTINGS)),
            ShelfItem.Chip("Fecha y hora", Icons.Default.Schedule, action = open(Settings.ACTION_DATE_SETTINGS)),
            ShelfItem.Chip("Información", Icons.Default.Info) { state.push(Screen.DeviceInfo) },
        ))
        "allapps" -> Shelf("Todas las apps", "${state.apps.size} apps instaladas · mantén pulsado OK sobre una app para añadirla aquí", Palette.settings)
        else -> {
            val app = apps.firstOrNull { "app:${it.packageName}" == owner } ?: state.apps.firstOrNull { "app:${it.packageName}" == owner }
            val color = app?.let { rememberAppImage(it).value?.color } ?: Palette.settings
            Shelf(app?.label ?: "", if (app?.packageName == Apps.PLAY_STORE) "Instalar apps (desde Cuba puede necesitar VPN)" else "OK para abrir · mantén pulsado para fijar, mover o desinstalar", color)
        }
    }
}

fun openStore(context: Context) {
    val pkg = (listOf(Apps.PLAY_STORE) + Apps.OTHER_STORES).firstOrNull { Apps.isInstalled(context, it) && Apps.launchIntent(context, it) != null }
    if (pkg != null) Apps.launch(context, pkg)
    else Toast.makeText(context, "No hay ninguna tienda de apps instalada", Toast.LENGTH_LONG).show()
}
