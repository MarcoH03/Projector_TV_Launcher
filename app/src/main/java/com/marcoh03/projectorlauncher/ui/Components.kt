package com.marcoh03.projectorlauncher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.marcoh03.projectorlauncher.data.AppInfo
import com.marcoh03.projectorlauncher.data.rememberAppImage

val CardShape = RoundedCornerShape(14.dp)

/** Anything you can select with the remote: grows a little and gets a white frame when focused. */
@Composable
fun FocusCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    color: Color = Palette.surface,
    focusedColor: Color = Palette.surfaceHigh,
    scale: Float = 1.07f,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CardShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = color, contentColor = Palette.text,
            focusedContainerColor = focusedColor, focusedContentColor = Palette.text,
            pressedContainerColor = focusedColor,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = scale),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Palette.focus), shape = CardShape),
        ),
    ) { content() }
}

/** A big coloured tile on the home screen (Home Cinema, HDMI, USB…). */
@Composable
fun ActionTile(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    width: Dp = 128.dp,
) {
    FocusCard(
        onClick = onClick, onLongClick = onLongClick,
        modifier = modifier.width(width).height(112.dp),
        color = color.copy(alpha = 0.85f), focusedColor = color,
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f))))
                .padding(12.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(32.dp), tint = Color.White)
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** An app: its TV banner when it has one, otherwise its icon and name. */
@Composable
fun AppCard(
    app: AppInfo,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
) {
    val image = rememberAppImage(app).value
    FocusCard(
        onClick = onClick, onLongClick = onLongClick,
        modifier = modifier.width(160.dp).height(90.dp).semantics { contentDescription = app.label },
    ) {
        Box(Modifier.fillMaxSize()) {
            if (image?.banner == true) {
                Image(image.bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Column(
                    Modifier.fillMaxSize().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (image != null) Image(image.bitmap, contentDescription = null, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (favorite) {
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(8.dp).background(Palette.warn, RoundedCornerShape(4.dp)))
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Palette.text,
        modifier = modifier.padding(bottom = 10.dp),
    )
}

/** Layout for every screen other than home: a title, a "Back" hint and the content. */
@Composable
fun ScreenScaffold(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Palette.background).padding(horizontal = 48.dp, vertical = 28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Palette.textDim, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                if (subtitle != null) Text(subtitle, fontSize = 14.sp, color = Palette.textDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(20.dp))
        content()
    }
}

/** One row of a list (settings, files, inputs). */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Palette.textDim,
    trailing: String? = null,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val lead: (@Composable BoxScope.() -> Unit)? = when {
        leading != null -> { { leading() } }
        icon != null -> { { Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(26.dp)) } }
        else -> null
    }
    ListItem(
        selected = false,
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth(),
        headlineContent = { Text(title, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = subtitle?.let { { Text(it, fontSize = 13.sp, color = Palette.textDim, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
        leadingContent = lead,
        trailingContent = trailing?.let { { Text(it, fontSize = 14.sp, color = Palette.textDim) } },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Palette.surfaceHigh,
            focusedContentColor = Palette.text,
        ),
        border = ListItemDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Palette.focus), shape = RoundedCornerShape(10.dp))),
        shape = ListItemDefaults.shape(RoundedCornerShape(10.dp)),
        scale = ListItemDefaults.scale(focusedScale = 1.0f),
    )
}

/** A plain message box (empty folder, no inputs found…). */
@Composable
fun Notice(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().background(Palette.surface, CardShape).padding(20.dp),
    ) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, fontSize = 14.sp, color = Palette.textDim, lineHeight = 20.sp)
    }
}

val ListPadding = PaddingValues(bottom = 24.dp)
