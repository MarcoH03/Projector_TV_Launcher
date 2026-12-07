package com.marcoh03.projectorlauncher.cinema

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.ui.Inter
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.RowShape
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import com.marcoh03.projectorlauncher.ui.SectionTitle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Connect the launcher to the Home Cinema server running on the laptop. */
@Composable
fun CinemaSetupScreen(state: LauncherState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    state.prefs.version
    var searching by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<FoundServer>?>(null) }
    var typed by remember { mutableStateOf(state.prefs.cinemaUrl?.removePrefix("http://")?.removeSuffix(":${CinemaApi.PORT}") ?: "") }
    var message by remember { mutableStateOf<String?>(null) }
    var fieldFocused by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }

    fun use(url: String) {
        scope.launch {
            message = "Probando $url…"
            val ok = runCatching { CinemaApi.isCinemaStatus(CinemaApi(url).status(4000)) }.getOrDefault(false)
            if (ok) {
                state.prefs.cinemaUrl = CinemaApi.normalize(url)
                message = "Conectado a ${CinemaApi.normalize(url)}"
                state.refreshCinema()
                state.pop()
            } else {
                message = "No responde ningún Home Cinema en ${CinemaApi.normalize(url)}. ¿Está el servidor abierto en el portátil?"
            }
        }
    }

    fun search() {
        searching = true
        message = null
        scope.launch {
            found = Discovery.find(context)
            searching = false
            if (found!!.size == 1) use(found!![0].url)
        }
    }

    val current = state.prefs.cinemaUrl
    ScreenScaffold("Home Cinema", current?.let { "Servidor: $it" } ?: "Conecta el proyector al servidor de tu portátil", Icons.Default.Movie, Palette.cinema) {
        LazyColumn(contentPadding = ListPadding) {
            if (current != null) {
                item {
                    ListRow("Abrir Home Cinema", { context.startActivity(CinemaActivity.intent(context, current)) }, Modifier.focusRequester(first),
                        subtitle = when (state.cinema.online) { true -> "Conectado · ${state.cinema.name}"; false -> "El servidor no responde ahora"; null -> "Comprobando…" },
                        icon = Icons.Default.PlayArrow, status = when (state.cinema.online) { true -> Palette.ok; false -> Palette.warn; null -> null })
                }
            }
            item {
                ListRow(if (searching) "Buscando en la red…" else "Buscar el servidor en la red", { if (!searching) search() },
                    if (current == null) Modifier.focusRequester(first) else Modifier,
                    subtitle = "Busca en tu Wi-Fi un ordenador con Home Cinema abierto (puerto ${CinemaApi.PORT})", icon = Icons.Default.Search)
            }
            found?.let { list ->
                if (list.isEmpty()) item { Notice("No se encontró ningún servidor", "Abre \"Start Home Cinema\" en el portátil, comprueba que esté en la misma Wi-Fi y busca otra vez. También puedes escribir su dirección abajo.") }
                items(list.size) { i ->
                    ListRow(list[i].name, { use(list[i].url) }, subtitle = list[i].url, icon = Icons.Default.Dns, status = Palette.ok)
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                SectionTitle("O escribe la dirección")
                Text("La ves en Home Cinema → Settings → Open on Your Other Devices (por ejemplo 192.168.1.20).", fontSize = 16.sp, color = Palette.textDim, lineHeight = 22.sp)
                Spacer(Modifier.height(8.dp))
                Row {
                    BasicTextField(
                        value = typed,
                        onValueChange = { typed = it.trim() },
                        singleLine = true,
                        textStyle = TextStyle(color = if (fieldFocused) Palette.focusText else Palette.text, fontSize = 20.sp, fontFamily = Inter),
                        cursorBrush = SolidColor(if (fieldFocused) Palette.focusText else Palette.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (typed.isNotBlank()) use(typed) }),
                        decorationBox = { field ->
                            Box {
                                if (typed.isEmpty()) Text("192.168.1.20", fontSize = 20.sp, color = (if (fieldFocused) Palette.focusText else Palette.text).copy(alpha = 0.4f))
                                field()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                            .onFocusChanged { fieldFocused = it.isFocused }
                            .background(if (fieldFocused) Palette.focusBg else Palette.surface, RowShape)
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                ListRow("Conectar a esta dirección", { if (typed.isNotBlank()) use(typed) }, icon = Icons.Default.Check)
            }
            message?.let { item { Spacer(Modifier.height(8.dp)); Text(it, fontSize = 15.sp, color = Palette.warn, modifier = Modifier.fillMaxWidth()) } }
            if (current != null) {
                item {
                    Spacer(Modifier.height(16.dp))
                    ListRow("Olvidar este servidor", { state.prefs.cinemaUrl = null; scope.launch { state.refreshCinema() } }, icon = Icons.Default.Delete)
                }
            }
        }
    }
}
