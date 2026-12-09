package com.github.kr328.clash.spatial.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.CircularProgressIndicator
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.CheckCircle
import com.pico.spatial.ui.design.icons.outlined.ExclamationMark
import com.pico.spatial.ui.design.icons.outlined.Info
import com.pico.spatial.ui.design.icons.outlined.Lock
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.vibrant.Vibrant
import com.pico.spatial.ui.foundation.vibrant.withVibrant
import com.pico.spatial.ui.graphics.Vibrant

/*
 * Layout and colour rules shared by every window, so that they read as one app:
 * - an 8 dp grid: 32 dp from the window edge, 24 dp between sections, 12 dp between cards;
 * - text in three tones mixed with the window material (the PICO typography guide asks for
 *   mixed-mode text colours), semantic colours only for state: running, latency, errors;
 * - content on rounded "cards" of the Light tone; rows of one group share a card and are
 *   split by 1 dp gaps, as in the official SpatialUI sample's settings page.
 */

object Dimens {
    /** Between the window edge and the content of a page. */
    val PagePaddingH = 32.dp
    val PagePaddingV = 28.dp

    /** Between a page header and what follows, and between unrelated blocks. */
    val SectionGap = 24.dp

    /** Between cards of one list. */
    val CardGap = 12.dp

    /** Inside a card, around its content. */
    val CardPadding = 20.dp

    val CardRadius = 16.dp
    val SmallRadius = 12.dp

    /** Minimum height of a row with a title and a summary. */
    val RowMinHeight = 68.dp

    /** Width of the left navigation column of every window. */
    val NavWidth = 300.dp
}

val CardShape: Shape = RoundedCornerShape(Dimens.CardRadius)

/** Text tones, strongest first, and the card surface. */
object Tones {
    val Primary: Color get() = Color.Vibrant.withVibrant(Vibrant.Darkest)
    val Secondary: Color get() = Color.Vibrant.withVibrant(Vibrant.Semidark)
    val Tertiary: Color get() = Color.Vibrant.withVibrant(Vibrant.Dark)
    val Surface: Color get() = Color.Vibrant.withVibrant(Vibrant.Light)
    val NeutralFill: Color get() = Color.Vibrant.withVibrant(Vibrant.Neutral)
}

/** Semantic colours of the theme. */
object Semantic {
    val positive: Color @Composable get() = PicoTheme.colorScheme.passable
    val negative: Color @Composable get() = PicoTheme.colorScheme.error
    val accent: Color @Composable get() = PicoTheme.colorScheme.interaction
}

/**
 * Green and amber for text. The theme's passable and alert colours are bright fills (fine
 * for a status dot) that are hard to read as small text on the light window material: seen
 * on a Swan, latency pills in those colours were close to invisible.
 */
object SemanticText {
    val positive = Color(0xFF15803D)
    val warning = Color(0xFFB45309)
}

/** Colours of a secondary button or icon button: neutral fill, strongest text tone. */
@Composable
fun neutralButtonColors() = ButtonDefaults.buttonColors(
    containerColor = Tones.NeutralFill,
    contentColor = Tones.Primary,
)

@Composable
fun neutralIconButtonColors() = IconButtonDefaults.iconButtonColors(
    containerColor = Tones.NeutralFill,
    contentColor = Tones.Primary,
)

/**
 * A rounded surface. Clickable when [onClick] is set: then it gets the system hover effect
 * and the theme's hover and press states, clipped to its shape.
 */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    color: Color = Tones.Surface,
    shape: Shape = CardShape,
    contentPadding: PaddingValues = PaddingValues(Dimens.CardPadding),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    var surface = modifier.clip(shape).background(color)
    if (onClick != null) {
        if (enabled) surface = surface.spatialHoverEffect()
        surface = surface.clickable(enabled = enabled, onClick = onClick)
    }
    Column(
        modifier = surface.padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** Rows that belong together: one rounded card, rows split by 1 dp gaps. */
@Composable
fun RowGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().clip(CardShape),
        verticalArrangement = Arrangement.spacedBy(1.dp),
        content = content,
    )
}

/**
 * Corner shape of row [index] of [count] rows drawn as one group in a lazy list, where the
 * rows cannot share a clipped parent.
 */
fun groupRowShape(index: Int, count: Int): Shape {
    val radius = Dimens.CardRadius
    return RoundedCornerShape(
        topStart = if (index == 0) radius else 0.dp,
        topEnd = if (index == 0) radius else 0.dp,
        bottomStart = if (index == count - 1) radius else 0.dp,
        bottomEnd = if (index == count - 1) radius else 0.dp,
    )
}

/**
 * One row of a [RowGroup] (or of a lazy list using [groupRowShape]): optional leading
 * icon, title with an optional summary, and a trailing control.
 */
@Composable
fun GroupRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    summaryMaxLines: Int = 2,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    var surface = modifier.fillMaxWidth()
    if (shape != null) surface = surface.clip(shape)
    surface = surface.background(Tones.Surface)
    if (onClick != null) {
        if (enabled) surface = surface.spatialHoverEffect()
        surface = surface.clickable(enabled = enabled, onClick = onClick)
    }

    Row(
        modifier = surface
            .defaultMinSize(minHeight = Dimens.RowMinHeight)
            .padding(horizontal = Dimens.CardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = PicoTheme.typography.bodyLarge,
                color = Tones.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            summary?.let {
                Text(
                    text = it,
                    style = PicoTheme.typography.bodySmall,
                    color = Tones.Secondary,
                    maxLines = summaryMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke(this)
    }
}

/** Title of a page (right side of a window), with an optional line below and actions. */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = PicoTheme.typography.headlineMedium,
                color = Tones.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.let {
                Text(
                    text = it,
                    style = PicoTheme.typography.bodyMedium,
                    color = Tones.Secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions?.invoke(this)
    }
}

/** Small heading above a group of rows. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = PicoTheme.typography.titleSmall,
        color = Tones.Secondary,
        maxLines = 1,
        modifier = modifier.padding(start = 4.dp),
    )
}

/**
 * Header of a window's left SideNavigation: the window title, placed like the SpatialUI
 * sample's, with optional [actions] on the right and [content] below it.
 */
@Composable
fun NavHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(start = 8.dp, top = 28.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = PicoTheme.typography.headlineMedium,
                color = Tones.Primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            actions?.invoke(this)
        }
        content?.invoke(this)
    }
}

/** Feedback text with its kind, shown with [Notice]. */
class Message(val text: String, val kind: NoticeKind)

@Composable
fun StatusDot(color: Color, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier = modifier.size(size).clip(CircleShape).background(color))
}

enum class NoticeKind { Info, Locked, Progress, Success, Error }

/** One line of feedback: an icon (or a spinner) in the tone of [kind], and the text. */
@Composable
fun Notice(text: String, kind: NoticeKind, modifier: Modifier = Modifier) {
    val tint = when (kind) {
        NoticeKind.Info, NoticeKind.Locked, NoticeKind.Progress -> Tones.Secondary
        NoticeKind.Success -> Semantic.positive
        NoticeKind.Error -> Semantic.negative
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.SmallRadius))
            .background(Tones.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val iconModifier = Modifier.size(18.dp)
        when (kind) {
            NoticeKind.Progress -> CircularProgressIndicator(modifier = iconModifier)
            else -> Icon(
                imageVector = when (kind) {
                    NoticeKind.Locked -> PicoIcons.Outlined.Lock
                    NoticeKind.Success -> PicoIcons.Outlined.CheckCircle
                    NoticeKind.Error -> PicoIcons.Outlined.ExclamationMark
                    else -> PicoIcons.Outlined.Info
                },
                contentDescription = null,
                tint = tint,
                modifier = iconModifier,
            )
        }
        Text(
            text = text,
            style = PicoTheme.typography.bodySmall,
            color = if (kind == NoticeKind.Error) tint else Tones.Secondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Placeholder for a page with nothing to show: icon, title, description and an optional
 * action, a little above the centre (golden ratio, as in the SpatialUI sample).
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(0.382f))
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Tones.Tertiary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = PicoTheme.typography.titleLarge,
            color = Tones.Primary,
            textAlign = TextAlign.Center,
        )
        description?.let {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = it,
                style = PicoTheme.typography.bodyMedium,
                color = Tones.Secondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 440.dp),
            )
        }
        action?.let {
            Spacer(modifier = Modifier.height(24.dp))
            it()
        }
        Spacer(modifier = Modifier.weight(0.618f))
    }
}

/** A short coloured label, such as a latency: text in [color] on a faint fill of it. */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = PicoTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

/** Label and value on one line, label in the secondary tone. */
@Composable
fun InfoLine(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = PicoTheme.typography.bodyMedium,
            color = Tones.Secondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = PicoTheme.typography.bodyMedium,
            color = Tones.Primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}
