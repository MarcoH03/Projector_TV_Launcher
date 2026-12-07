package com.marcoh03.projectorlauncher.files

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.data.rememberLocalImage
import com.marcoh03.projectorlauncher.ui.Palette
import java.io.File

/** Pictures full screen; ◀ ▶ for the previous and next one. */
@Composable
fun ImageScreen(paths: List<String>, start: Int) {
    var index by remember { mutableIntStateOf(start.coerceIn(0, paths.lastIndex)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val file = File(paths[index])
    val img = rememberLocalImage(file, widthPx).value
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (e.key) {
                    Key.DirectionRight -> { index = (index + 1).coerceAtMost(paths.lastIndex); true }
                    Key.DirectionLeft -> { index = (index - 1).coerceAtLeast(0); true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        if (img != null) Image(img, file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        Text(
            "${file.name}   ${index + 1} / ${paths.size}",
            color = Palette.textDim, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}
