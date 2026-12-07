package com.marcoh03.projectorlauncher.ui

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.draw.alpha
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

val TileShape = RoundedCornerShape(14.dp)
val CardShape = RoundedCornerShape(16.dp)
val RowShape = RoundedCornerShape(12.dp)

/** Safe area: the projected picture can be cut at the edges by keystone correction. */
val SafeH = 48.dp
val SafeV = 27.dp

/** The 5:3 size of a home-screen tile (6 per row on the 1280×720 canvas). */
val TileW = 176.dp
val TileH = 106.dp

/**
 * A tile that lifts towards you when selected, like on Apple TV: it grows, casts a soft shadow,
 * catches a little light, and its name under it brightens.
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
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onFocus?.invoke() }
    val labelAlpha by animateFloatAsState(if (focused) 1f else 0.55f, label = "label")
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            onLongClick = onLongClick,
            interactionSource = interaction,
            modifier = Modifier.width(width).height(height).semantics { if (label != null) contentDescription = label },
            shape = ClickableSurfaceDefaults.shape(TileShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Palette.surface, focusedContainerColor = Palette.surface, pressedContainerColor = Palette.surface,
                contentColor = Color.White, focusedContentColor = Color.White,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f, pressedScale = 1.06f),
            glow = ClickableSurfaceDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.75f), 22.dp)),
            border = ClickableSurfaceDefaults.border(),
        ) {
            Box(Modifier.fillMaxSize()) {
                content()
                // The light that runs across a selected icon on Apple TV, without the motion.
                val glare by animateFloatAsState(if (focused) 1f else 0f, label = "glare")
                Box(
                    Modifier.fillMaxSize().alpha(glare)
                        .background(Brush.linearGradient(0f to Color.White.copy(alpha = 0.22f), 0.45f to Color.Transparent)),
                )
            }
        }
        if (label != null) {
            Spacer(Modifier.height(14.dp))
            Text(
                label, fontSize = 17.sp, fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.alpha(labelAlpha),
            )
        }
    }
}

/** A built-in function's icon: a coloured gradient with a white symbol, in the style of tvOS app icons. */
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
fun AppArt(app: AppInfo) {
    val image = rememberAppImage(app).value
    when {
        // Still loading, or no icon at all: the app's initial, like an empty tvOS tile.
        image == null -> Box(Modifier.fillMaxSize().background(Palette.surface), contentAlignment = Alignment.Center) {
            Text(app.label.take(1).uppercase(), fontSize = 40.sp, fontWeight = FontWeight.Light, color = Palette.text.copy(alpha = 0.7f))
        }
        image.banner -> Image(image.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else -> Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(lerp(image.color, Color.White, 0.12f), lerp(image.color, Color.Black, 0.45f))),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Image(image.bitmap, contentDescription = null, modifier = Modifier.size(58.dp))
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Palette.textDim,
        letterSpacing = 1.2.sp, modifier = modifier.padding(top = 8.dp, bottom = 8.dp, start = 4.dp),
    )
}

/**
 * Every screen but the home screen, laid out like Apple TV's Settings:
 * a large symbol and the title on the left, the list on the right.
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
            .background(Brush.radialGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), radius = 900f, center = androidx.compose.ui.geometry.Offset(260f, 330f))),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = SafeH, vertical = SafeV)) {
            Column(
                Modifier.width(400.dp).fillMaxHeight().padding(end = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (icon != null) {
                    Box(Modifier.size(width = 220.dp, height = 132.dp).clip(TileShape)) {
                        GlyphArt(icon, color, iconSize = 64.dp)
                    }
                    Spacer(Modifier.height(28.dp))
                }
                Text(title, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                if (subtitle != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(subtitle, fontSize = 17.sp, color = Palette.textDim, textAlign = TextAlign.Center, lineHeight = 24.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 20.dp), content = content)
        }
    }
}

/** A row of a list. Selected, it turns white with dark text, as in Apple TV's Settings. */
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
) {
    val lead: (@Composable BoxScope.() -> Unit)? = when {
        leading != null -> { { leading() } }
        icon != null -> { { Icon(icon, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(26.dp)) } }
        else -> null
    }
    ListItem(
        selected = false,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (status != null) {
                    Box(Modifier.size(10.dp).background(status, RoundedCornerShape(5.dp)))
                    Spacer(Modifier.width(10.dp))
                }
                Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        supportingContent = subtitle?.let { { Text(it, fontSize = 15.sp, color = LocalContentColor.current.copy(alpha = 0.65f), maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        leadingContent = lead,
        trailingContent = trailing?.let { { Text(it, fontSize = 17.sp, color = LocalContentColor.current.copy(alpha = 0.65f)) } },
        colors = ListItemDefaults.colors(
            containerColor = Palette.surface.copy(alpha = 0.06f),
            contentColor = Palette.text,
            focusedContainerColor = Palette.focusBg,
            focusedContentColor = Palette.focusText,
            pressedContainerColor = Palette.focusBg,
            pressedContentColor = Palette.focusText,
        ),
        shape = ListItemDefaults.shape(RowShape),
        scale = ListItemDefaults.scale(focusedScale = 1.03f),
        glow = ListItemDefaults.glow(focusedGlow = Glow(Color.Black.copy(alpha = 0.6f), 14.dp)),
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
