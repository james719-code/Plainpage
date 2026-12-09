package com.james.plainpage.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.james.plainpage.R
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.theme.LocalExtraColors
import java.io.File

/**
 * The screen's top bar: back button, title (with optional subtitle) and actions. When
 * [showTitle] is false the title is hidden (a large title below shows it instead) and fades in
 * once the page scrolls; [elevated] draws the hairline divider for scrolled content.
 */
@Composable
fun CommandBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onTitleClick: (() -> Unit)? = null,
    titleClickLabel: String? = null,
    leading: (@Composable () -> Unit)? = null,
    showTitle: Boolean = true,
    elevated: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.background,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val titleAlpha by animateFloatAsState(if (showTitle) 1f else 0f, Motion.quick(), label = "titleAlpha")
    val dividerAlpha by animateFloatAsState(if (elevated) 1f else 0f, Motion.quick(), label = "divider")
    Surface(color = containerColor, modifier = modifier) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) IconCommand(AppIcons.Back, stringResource(R.string.action_back), onBack)
                else Spacer(Modifier.size(12.dp))
                leading?.invoke()
                Column(
                    Modifier.weight(1f).padding(horizontal = 4.dp).alpha(titleAlpha)
                        .clip(MaterialTheme.shapes.small)
                        .then(
                            if (onTitleClick != null) Modifier.clickable(onClickLabel = titleClickLabel, role = Role.Button, onClick = onTitleClick)
                            else Modifier
                        )
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).semantics { heading() }
                        )
                        if (onTitleClick != null) {
                            Spacer(Modifier.width(6.dp))
                            Icon(AppIcons.Edit, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (subtitle != null) Text(
                        subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                actions()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = dividerAlpha))
        }
    }
}

/** A big serif page title, shown under a [CommandBar] whose own title is hidden until scroll. */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun IconCommand(
    icon: ImageVector, label: String, onClick: () -> Unit,
    enabled: Boolean = true, tint: Color = Color.Unspecified, modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon, contentDescription = label, modifier = Modifier.size(24.dp),
            tint = when {
                !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                tint != Color.Unspecified -> tint
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}

/** Icon above a short label: the tool button used in editing toolbars. */
@Composable
fun RibbonButton(
    icon: ImageVector, label: String, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, selected: Boolean = false, danger: Boolean = false,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val color = when {
        !enabled -> contentColor.copy(alpha = 0.38f)
        danger -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> contentColor
    }
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .widthIn(min = 64.dp)
            .pressScale(interaction)
            .clip(MaterialTheme.shapes.medium)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickable(interaction, indication = androidx.compose.material3.ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private val ButtonPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)

@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp).pressScale(interaction), enabled = enabled && !busy,
        shape = CircleShape, contentPadding = ButtonPadding, interactionSource = interaction,
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp)
    ) {
        if (busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.size(10.dp)) }
        else if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp).pressScale(interaction), enabled = enabled,
        shape = CircleShape, contentPadding = ButtonPadding, interactionSource = interaction,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick, modifier = modifier.heightIn(min = 52.dp).pressScale(interaction), enabled = enabled,
        shape = CircleShape, contentPadding = ButtonPadding, interactionSource = interaction,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.size(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A soft card on the paper background, the basic container. */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (LocalExtraColors.current.isDark) 1f else 0.7f)),
        content = content
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 8.dp).semantics { heading() }
    )
}

/** A rounded tag such as a sort chip or a status. */
@Composable
fun PillChip(
    text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, trailingIcon: ImageVector? = null,
    selected: Boolean = false, onClick: (() -> Unit)? = null, onClickLabel: String? = null,
) {
    val bg by animateColorAsState(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, label = "chipBg")
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Row(
        modifier.heightIn(min = 40.dp).clip(CircleShape).background(bg)
            .border(1.dp, if (selected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = fg); Spacer(Modifier.width(6.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
        if (trailingIcon != null) { Spacer(Modifier.width(4.dp)); Icon(trailingIcon, null, Modifier.size(16.dp), tint = fg) }
    }
}

/**
 * A row of equal choices with a sliding selection pill. Large rows (52dp) so they are easy to hit.
 */
@Composable
fun <T> SegmentedChoice(
    options: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)
    ) {
        val segW: Dp = maxWidth / options.size
        val x by animateDpAsState(segW * index, Motion.gentle(), label = "segment")
        Box(
            Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(segW).height(44.dp)
                .shadow(1.dp, CircleShape).clip(CircleShape).background(MaterialTheme.colorScheme.surface)
        )
        Row(Modifier.fillMaxWidth().height(44.dp)) {
            options.forEach { o ->
                val sel = o == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(sel, role = Role.RadioButton) { if (!sel) { haptics.tick(); onSelect(o) } },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label(o), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyState(
    title: String, body: String, modifier: Modifier = Modifier,
    illustration: @Composable () -> Unit = { PaperStackIllustration(Modifier.size(168.dp)) },
    action: @Composable () -> Unit = {},
) {
    Column(modifier.padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        illustration()
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        action()
    }
}

/**
 * A page thumbnail on "paper": the image with a soft shadow; when [stack] > 1, one or two sheets
 * peek out behind it so multi-page documents read as a pile.
 */
@Composable
fun PageThumb(file: File?, rev: Int, busy: Boolean, modifier: Modifier = Modifier, stack: Int = 1, maxSide: Int = 240) {
    val extra = LocalExtraColors.current
    val sheet = MaterialTheme.colorScheme.surface
    val edge = MaterialTheme.colorScheme.outlineVariant
    Box(modifier.aspectRatio(0.76f).padding(end = if (stack > 1) 4.dp else 0.dp, top = if (stack > 1) 4.dp else 0.dp)) {
        if (stack > 2) Box(Modifier.matchParentSize().offset(5.dp, (-5).dp).rotate(4f).clip(RoundedCornerShape(6.dp)).background(sheet).border(1.dp, edge, RoundedCornerShape(6.dp)))
        if (stack > 1) Box(Modifier.matchParentSize().offset(3.dp, (-3).dp).rotate(2f).clip(RoundedCornerShape(6.dp)).background(sheet).border(1.dp, edge, RoundedCornerShape(6.dp)))
        Box(
            Modifier.matchParentSize().shadow(2.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)).background(extra.paper),
            contentAlignment = Alignment.Center
        ) {
            if (file != null) {
                val bmp by rememberPageBitmap(file, rev, maxSide, busy)
                bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) }
                if (busy || bmp == null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else Icon(AppIcons.Document, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            Button(
                onClick = { onConfirm(); onDismiss() }, shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp),
                colors = if (danger) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                else ButtonDefaults.buttonColors()
            ) { Text(confirm, style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge) } },
    )
}

@Composable
fun TextInputDialog(title: String, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value, { value = it }, singleLine = true, shape = MaterialTheme.shapes.medium,
                textStyle = MaterialTheme.typography.bodyLarge,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (value.text.isNotBlank()) { onConfirm(value.text.trim()); onDismiss() } }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(value.text.trim()); onDismiss() }, enabled = value.text.isNotBlank(),
                shape = CircleShape, modifier = Modifier.heightIn(min = 48.dp)
            ) { Text(confirm, style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge) } },
    )
}

/** A bottom sheet with one large radio row per option. Picking one closes it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ChoiceSheet(
    title: String, options: List<T>, selected: T, label: @Composable (T) -> String,
    onSelect: (T) -> Unit, onDismiss: () -> Unit, detail: (@Composable (T) -> String?)? = null,
) {
    val haptics = rememberHaptics()
    AppSheet(onDismiss) {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Spacer(Modifier.height(8.dp))
        options.forEach { o ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .selectable(o == selected, role = Role.RadioButton) { haptics.tick(); onSelect(o); onDismiss() }
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(label(o), style = MaterialTheme.typography.bodyLarge)
                    detail?.invoke(o)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                RadioButton(selected = o == selected, onClick = null)
            }
        }
    }
}

/** The app's standard bottom sheet: rounded top, drag handle, safe bottom padding. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) { content() }
    }
}

/** Opens a web link if the phone has a browser; the app itself never goes online. */
fun openLink(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(if (url.startsWith("http")) url else "https://$url"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Whether the app-wide rendering queue is working on this page. */
@Composable
fun isRendering(pageId: String): Boolean {
    val rendering by LocalContainer.current.repository.rendering.collectAsState()
    return pageId in rendering
}
