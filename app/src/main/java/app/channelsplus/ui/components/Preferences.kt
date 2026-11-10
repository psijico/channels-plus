package app.channelsplus.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OuterCorner = 24.dp
private val InnerCorner = 6.dp

/** Android 16+ Settings groups: one rounded card split into rows with small inner corners. */
fun groupShape(index: Int, count: Int): Shape {
    val top = if (index == 0) OuterCorner else InnerCorner
    val bottom = if (index == count - 1) OuterCorner else InnerCorner
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

val GroupGap: Dp = 3.dp

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 20.dp, top = 20.dp, bottom = 10.dp),
    )
}

/**
 * One settings row. On a TV the focused row inverts its colors and grows slightly,
 * so it is obvious from the couch where the remote is.
 */
@Composable
fun PreferenceItem(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    shape: Shape = RoundedCornerShape(OuterCorner),
    selected: Boolean = false,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) { if (focused) onFocused?.invoke() }
    val colors = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            focused -> colors.inverseSurface
            selected -> colors.secondaryContainer
            else -> colors.surfaceContainerHigh
        },
        label = "container",
    )
    val content = when {
        focused -> colors.inverseOnSurface
        selected -> colors.onSecondaryContainer
        else -> colors.onSurface
    }
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "scale")

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().scale(scale),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (summary != null) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(16.dp))
                trailing()
            }
        }
    }
}

/** A tinted circle with an icon, like the entries on the Settings home page. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = tint, modifier = modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.Black.copy(alpha = 0.78f), modifier = Modifier.size(22.dp))
        }
    }
}

/** A brand-colored circle with a short wordmark, for streaming services. */
@Composable
fun TextBadge(text: String, color: Color, modifier: Modifier = Modifier) {
    val onColor = if (color.luminanceApprox() > 0.55f) Color.Black else Color.White
    Surface(shape = CircleShape, color = color, modifier = modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text,
                color = onColor,
                fontWeight = FontWeight.Bold,
                fontSize = if (text.length > 2) 11.sp else 15.sp,
                maxLines = 1,
            )
        }
    }
}

private fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** A centered notice for empty states, set in the same rounded card as the lists. */
@Composable
fun NoticeCard(title: String, body: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(OuterCorner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
