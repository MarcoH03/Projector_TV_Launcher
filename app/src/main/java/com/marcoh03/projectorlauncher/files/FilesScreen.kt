package com.marcoh03.projectorlauncher.files

import android.app.Activity
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Usb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.marcoh03.projectorlauncher.LauncherState
import com.marcoh03.projectorlauncher.Screen
import com.marcoh03.projectorlauncher.data.Apps
import com.marcoh03.projectorlauncher.data.FileKind
import com.marcoh03.projectorlauncher.data.FileTypes
import com.marcoh03.projectorlauncher.data.Storage
import com.marcoh03.projectorlauncher.data.rememberLocalImage
import com.marcoh03.projectorlauncher.player.PlayerActivity
import com.marcoh03.projectorlauncher.ui.ListPadding
import com.marcoh03.projectorlauncher.ui.ListRow
import com.marcoh03.projectorlauncher.ui.Notice
import com.marcoh03.projectorlauncher.ui.Palette
import com.marcoh03.projectorlauncher.ui.ScreenScaffold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Drives, then folders and files. Videos and music open in the launcher's player, pictures full screen. */
@Composable
fun FilesScreen(state: LauncherState, path: String?) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(Storage.hasAccess(context)) }
    var noSettingsScreen by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        access = Storage.hasAccess(context)
        reload++
        onPauseOrDispose { }
    }
    val first = remember { FocusRequester() }

    if (!access) {
        LaunchedEffect(Unit) { delay(50); runCatching { first.requestFocus() } }
        ScreenScaffold("USB y archivos") {
            Notice(
                "Falta un permiso",
                "Para ver los archivos de la memoria USB el launcher necesita el permiso \"Acceso a todos los archivos\".",
            )
            Spacer(Modifier.height(16.dp))
            ListRow("Dar permiso", {
                noSettingsScreen = !Storage.requestAccess(context as Activity)
            }, Modifier.focusRequester(first), icon = Icons.Default.Lock)
            if (noSettingsScreen) {
                Spacer(Modifier.height(16.dp))
                Notice(
                    "Este proyector no tiene la pantalla del permiso",
                    "Dalo una sola vez desde un ordenador con adb (mira README):\n${Storage.ADB_GRANT}",
                )
            }
        }
        return
    }

    if (path == null) {
        LaunchedEffect(state.volumes.size) { state.refreshVolumes(); delay(50); runCatching { first.requestFocus() } }
        ScreenScaffold("USB y archivos", "Elige una memoria") {
            if (state.volumes.none { it.removable }) {
                Notice("No hay ninguna memoria USB", "Conecta una memoria o disco USB al proyector y aparecerá aquí.")
                Spacer(Modifier.height(16.dp))
            }
            LazyColumn(contentPadding = ListPadding) {
                items(state.volumes.size) { i ->
                    val v = state.volumes[i]
                    ListRow(
                        v.name, { state.push(Screen.Files(v.path)) },
                        if (i == 0) Modifier.focusRequester(first) else Modifier,
                        subtitle = v.path,
                        icon = if (v.removable) Icons.Default.Usb else Icons.Default.PhoneAndroid,
                        iconTint = if (v.removable) Palette.usb else Palette.textDim,
                    )
                }
            }
        }
        return
    }

    val dir = File(path)
    val files by produceState<List<File>?>(null, path, reload) {
        value = withContext(Dispatchers.IO) { FileTypes.list(dir).filter { FileTypes.kind(it) != FileKind.SUBTITLE } }
    }
    LaunchedEffect(files != null) { if (files != null) { delay(50); runCatching { first.requestFocus() } } }
    val volume = state.volumes.firstOrNull { path.startsWith(it.path) }
    val title = if (volume != null && volume.path == path) volume.name else dir.name

    ScreenScaffold(title, volume?.let { path.removePrefix(it.path).ifEmpty { "/" }.let { p -> "${it.name}$p" } } ?: path) {
        val list = files
        when {
            list == null -> {}
            list.isEmpty() -> Notice("Carpeta vacía", "No hay archivos aquí.")
            else -> LazyColumn(contentPadding = ListPadding) {
                items(list.size, key = { list[it].path }) { i ->
                    val f = list[i]
                    val kind = FileTypes.kind(f)
                    ListRow(
                        title = f.name,
                        subtitle = when (kind) {
                            FileKind.FOLDER -> null
                            else -> FileTypes.size(f.length())
                        },
                        icon = icon(kind),
                        iconTint = color(kind),
                        leading = if (kind == FileKind.IMAGE) ({ Thumb(f) }) else null,
                        onClick = { open(context, state, list, f) },
                        modifier = if (i == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun Thumb(f: File) {
    val img = rememberLocalImage(f, 96).value
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(6.dp)).background(Palette.surfaceHigh)) {
        if (img != null) Image(img, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

private fun open(context: android.content.Context, state: LauncherState, list: List<File>, f: File) {
    when (FileTypes.kind(f)) {
        FileKind.FOLDER -> state.push(Screen.Files(f.path))
        FileKind.VIDEO, FileKind.AUDIO -> {
            // The other videos (or songs) of the folder come next.
            val same = list.filter { FileTypes.kind(it) == FileTypes.kind(f) }
            context.startActivity(PlayerActivity.local(context, same, same.indexOf(f)))
        }
        FileKind.IMAGE -> {
            val images = list.filter { FileTypes.kind(it) == FileKind.IMAGE }
            state.push(Screen.Image(images.map { it.path }, images.indexOf(f)))
        }
        else -> {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, FileTypes.mime(f))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            Apps.start(context, intent, if (FileTypes.kind(f) == FileKind.APK)
                "Para instalar APKs, permite \"fuentes desconocidas\" para el launcher en Ajustes" else "Ninguna app puede abrir este archivo")
        }
    }
}

private fun icon(kind: FileKind) = when (kind) {
    FileKind.FOLDER -> Icons.Default.Folder
    FileKind.VIDEO -> Icons.Default.Movie
    FileKind.AUDIO -> Icons.Default.AudioFile
    FileKind.IMAGE -> Icons.Default.Image
    FileKind.SUBTITLE -> Icons.Default.Subtitles
    FileKind.APK -> Icons.Default.Android
    FileKind.OTHER -> Icons.AutoMirrored.Filled.InsertDriveFile
}

private fun color(kind: FileKind) = when (kind) {
    FileKind.FOLDER -> Palette.usb
    FileKind.VIDEO -> Palette.cinema
    FileKind.AUDIO -> Palette.mirror
    FileKind.IMAGE -> Palette.store
    FileKind.APK -> Palette.ok
    else -> Palette.textDim
}
