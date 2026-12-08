package com.marcoh03.projectorlauncher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Glow
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.rememberAppImage

val TileShape = RoundedCornerShape(12.dp)
val CardShape = RoundedCornerShape(16.dp)
val RowShape = RoundedCornerShape(12.dp)

/** Safe area: the projected picture can be cut at the edges by keystone correction. */
val SafeH = 48.dp
val SafeV = 27.dp

/** The 5:3 size of a home-screen tile: 5 per row on the 1280×720 canvas, as on Apple TV. */
val TileW = 210.dp
val TileH = 126.dp
val TileGap = 33.dp

/**
 * A tile that lifts towards you when selected, like on Apple TV. Because a projected picture has
 * little contrast, the selection is made unmistakable in several ways at once:
 * the tile grows 16 %, its neighbours dim, light catches its edge, it sways gently
 * (the tvOS parallax, without a touch surface) and only its name is shown under it.
 */
@Composable
fun LiftTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
    width: Dp = TileW,
    height: Dp = TileH,
    onFocus: (() -> Unit)? = null,
    /** Darken it while another tile is selected (off for Top Shelf content, which stays bright). */
    dim: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onFocus?.invoke() }
    // Read inside graphics layers and draw blocks only, so animating does not recompose the tile.
    val lift = animateFloatAsState(if (focused) 1f else 0f, tween(if (focused) 200 else 260), label = "lift")
    val sway = if (focused) {
        rememberInfiniteTransition(label = "sway")
            .animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(5600, easing = LinearEasing)), label = "phase")
    } else null
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interaction,
            modifier = Modifier.width(width).height(height)
                .graphicsLayer {
                    val p = sway?.value ?: 0f
                    rotationY = sin(p) * 2.5f * lift.value
                    rotationX = cos(p) * 1.8f * lift.value
                    cameraDistance = 14f * density
                }
                .semantics { if (label != null) contentDescription = label },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Palette.surface, focusedContainerColor = Palette.surface, pressedContainerColor = Palette.surface,
                contentColor = Color.White, focusedContentColor = Color.White,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.16f, pressedScale = 1.08f),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.9f), 30.dp)),
            border = ClickableSurfaceDefaults.border(),
        ) {
            Box(Modifier.fillMaxSize()) {
                content()
                Box(
                    Modifier.fillMaxSize().drawBehind {
                        val a = lift.value
                        // Not selected: darker, so the selected tile stands out on a washed-out projection.
                        if (dim && a < 1f) drawRect(Color.Black.copy(alpha = 0.45f * (1f - a)))
                        if (a > 0f) {
                            val p = sway?.value ?: 0f
                            // The specular highlight of Apple TV icons, drifting with the sway.
                            val c = Offset(size.width * (0.5f + 0.3f * sin(p)), size.height * (0.1f + 0.15f * cos(p)))
                            drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.30f * a), Color.Transparent), c, size.width * 0.75f))
                            // Light on the edge, strongest at the top.
                            val stroke = 2.dp.toPx()
                            drawRoundRect(
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f * a), Color.White.copy(alpha = 0.35f * a))),
                                topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
                                cornerRadius = CornerRadius(12.dp.toPx() - stroke / 2), style = Stroke(stroke),
                            )
                        }
                    },
                )
            }
        }
        if (label != null) {
            // Only the selected tile shows its name, as on Apple TV; the space is kept so nothing jumps.
            Spacer(Modifier.height(20.dp))
            Text(
                label, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = lift.value },
            )
        }
    }
}

@Composable
fun GlyphArt(icon: ImageVector, color: Color, iconSize: Dp = 46.dp) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(lerp(color, Color.White, 0.18f), color, lerp(color, Color.Black, 0.35f))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

/** An app's tile: its TV banner, or its icon on a background made from the icon's own colour. */
@Composable
fun AppArt(app: AppInfo, small: Boolean = false) {
    val image = rememberAppImage(app).value
    when {
        // Still loading, or no icon at all: the app's initial, like an empty tvOS tile.
        image == null -> Box(Modifier.fillMaxSize().background(Palette.surface), contentAlignment = Alignment.Center) {
            Text(app.label.take(1).uppercase(), fontSize = if (small) 18.sp else 40.sp, fontWeight = FontWeight.Light, color = Palette.text.copy(alpha = 0.7f))
        }
        image.banner -> Image(image.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else -> Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(lerp(image.color, Color.White, 0.12f), lerp(image.color, Color.Black, 0.45f))),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Image(image.bitmap, contentDescription = null, modifier = Modifier.size(if (small) 26.dp else 64.dp))
        }
    }
}

/** An Apple TV folder: a frosted tile with the first apps inside it, small. */
@Composable
fun FolderArt(apps: List<AppInfo>) {
    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.16f)).padding(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            apps.take(6).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { app ->
                        Box(Modifier.size(width = 55.dp, height = 45.dp).clip(RoundedCornerShape(6.dp))) { AppArt(app, small = true) }
                    }
                }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.textDim,
        modifier = modifier.padding(top = 10.dp, bottom = 6.dp, start = 22.dp),
    )
}

/**
 * Every screen but the home screen, laid out like Apple TV's Settings: the title centred at the top,
 * a large picture on the left half and the list on the right half.
 */
@Composable
fun ScreenScaffold(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    color: Color = Palette.settings,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Palette.background)
            .background(Brush.radialGradient(listOf(color.copy(alpha = 0.26f), Color.Transparent), radius = 950f, center = Offset(300f, 380f))),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = SafeH, vertical = SafeV)) {
            Text(
                title, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp),
            )
            Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(470.dp).fillMaxHeight().padding(end = 50.dp, bottom = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        Box(
                            Modifier.size(width = 300.dp, height = 180.dp)
                                .shadow(30.dp, TileShape, ambientColor = Color.Black, spotColor = Color.Black)
                                .clip(TileShape),
                        ) {
                            GlyphArt(icon, color, iconSize = 84.dp)
                        }
                    }
                    if (subtitle != null) {
                        Spacer(Modifier.height(26.dp))
                        Text(subtitle, fontSize = 17.sp, color = Palette.textDim, textAlign = TextAlign.Center, lineHeight = 24.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight(), content = content)
            }
        }
    }
}

/**
 * A row of an Apple TV list: plain text on the background; selected, it becomes a white card that
 * comes forward. [chevron] marks rows that lead to another screen.
 */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    /** A small coloured dot (e.g. green = HDMI with signal). */
    status: Color? = null,
    trailing: String? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
) {
    val lead: (@Composable BoxScope.() -> Unit)? = when {
        leading != null -> { { leading() } }
        icon != null -> { { Icon(icon, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(26.dp)) } }
        else -> null
    }
    val trail: (@Composable () -> Unit)? = if (trailing == null && !chevron) null else { {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (trailing != null) Text(trailing, fontSize = 18.sp, color = LocalContentColor.current.copy(alpha = 0.6f))
            if (chevron) Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = LocalContentColor.current.copy(alpha = 0.5f), modifier = Modifier.size(26.dp),
            )
        }
    } }
    ListItem(
        selected = false,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().padding(vertical = 1.dp),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status != null) {
                    Box(Modifier.size(10.dp).background(status, RoundedCornerShape(5.dp)))
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        supportingContent = subtitle?.let { { Text(it, fontSize = 15.sp, color = LocalContentColor.current.copy(alpha = 0.62f), maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        leadingContent = lead,
        trailingContent = trail,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Palette.text,
            focusedContainerColor = Palette.focusBg,
            focusedContentColor = Palette.focusText,
            pressedContainerColor = Palette.focusBg,
            pressedContentColor = Palette.focusText,
        ),
        shape = ListItemDefaults.shape(RowShape),
        scale = ListItemDefaults.scale(focusedScale = 1.05f),
        glow = ListItemDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.8f), 20.dp)),
    )
}

/** A quiet information card. */
@Composable
fun Notice(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().background(Palette.surface.copy(alpha = 0.08f), CardShape).padding(22.dp)) {
        Text(title, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(body, fontSize = 16.sp, color = Palette.textDim, lineHeight = 24.sp)
    }
}

/** Apple TV style alert: the screen dims and a column of choices appears in the middle. */
@Composable
fun ActionSheet(title: String, subtitle: String? = null, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(min = 460.dp, max = 540.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (subtitle != null) Text(subtitle, fontSize = 16.sp, color = Palette.textDim, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(24.dp))
                Column(Modifier.fillMaxWidth(), content = content)
            }
        }
    }
}

/** A thin progress line (how much of an episode has been watched). */
@Composable
fun ProgressLine(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(4.dp).background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color, RoundedCornerShape(2.dp)))
    }
}

val ListPadding = PaddingValues(top = 4.dp, bottom = 32.dp, start = 8.dp, end = 8.dp)
