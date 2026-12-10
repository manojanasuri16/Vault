package com.vault.docs.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentType

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.vault.docs.ui.theme.Apple

val Red = Color(0xFFD70015)

/** Bar with a back link on the left and an optional text action on the right, Balance style. */
@Composable
fun TopBar(back: String?, onBack: () -> Unit = {}, action: String? = null, title: String? = null, onAction: () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 6.dp)) {
        if (back != null) Row(
            Modifier.align(Alignment.CenterStart).clip(RoundedCornerShape(10.dp)).clickable(onClick = onBack).padding(end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ChevronLeft, null, tint = Apple.colors.accent, modifier = Modifier.size(30.dp))
            Text(back, color = Apple.colors.accent, style = Apple.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
        }
        if (title != null) Text(title, style = Apple.type.headline, color = Apple.colors.label, modifier = Modifier.align(Alignment.Center))
        if (action != null) Text(action, color = Apple.colors.accent, style = Apple.type.headline,
            modifier = Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction).padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
fun LargeTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 2.dp, bottom = 14.dp)) {
        Text(text, style = Apple.type.largeTitle, color = Apple.colors.label)
        if (sub != null) Text(sub, style = Apple.type.subheadline, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun Section(text: String) = Text(text.uppercase(), style = Apple.type.caption1.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.secondaryLabel,
    letterSpacing = androidx.compose.ui.unit.TextUnit(0.6f, androidx.compose.ui.unit.TextUnitType.Sp),
    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 22.dp, bottom = 7.dp))

/** Small grey note under a group. */
@Composable
fun Footnote(text: String) = Text(text, style = Apple.type.footnote, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 7.dp))

/** An inset grouped list: white rounded card holding [Cell]s separated by hairlines. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Apple.colors.cell), content = content)
}

/**
 * One row. [icon] draws a white glyph on a solid [iconColor] square (settings style); [tinted] draws the glyph in
 * [iconColor] on a soft tint of it (document rows).
 */
@Composable
fun Cell(
    title: String, sub: String? = null, icon: ImageVector? = null, iconColor: Color = Color(0xFF8E8E93), tinted: Boolean = false,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, titleColor: Color = Apple.colors.label,
    chevron: Boolean = false, divider: Boolean = true, onClick: (() -> Unit)? = null,
) {
    Column {
        if (divider) Box(Modifier.padding(start = if (icon != null) 62.dp else 16.dp).fillMaxWidth().height(0.5.dp).background(Apple.colors.separator))
        Row(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lead?.invoke()
            if (icon != null) { if (tinted) Tinted(icon, iconColor) else Sq(icon, iconColor); Spacer(Modifier.width(14.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = Apple.type.body.copy(fontWeight = FontWeight.Medium), color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub != null) Text(sub, style = Apple.type.footnote, color = Apple.colors.secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
            }
            trail?.invoke()
            if (chevron) Icon(Icons.Rounded.ChevronRight, null, tint = Apple.colors.tertiaryLabel, modifier = Modifier.padding(start = 4.dp).size(22.dp))
        }
    }
}

/** White glyph on a solid rounded square. */
@Composable
fun Sq(icon: ImageVector, color: Color, size: Dp = 34.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.56f))
    }
}

/** Coloured glyph on a soft tint of the colour. */
@Composable
fun Tinted(icon: ImageVector, color: Color, size: Dp = 38.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(color.copy(alpha = 0.13f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun Pill(text: String, fg: Color = Color(0xFFC93400), bg: Color = Color(0xFFFFEEE3)) =
    Text(text, color = fg, style = Apple.type.caption1.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 9.dp, vertical = 4.dp))

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) = Switch(on, onChange,
    colors = SwitchDefaults.colors(checkedTrackColor = Apple.colors.switchOn, checkedThumbColor = Color.White, checkedBorderColor = Color.Transparent,
        uncheckedTrackColor = Apple.colors.switchOff, uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
            .background(if (!filled) Apple.colors.cell else if (enabled) Apple.colors.accent else Apple.colors.accent.copy(alpha = .35f))
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (filled) Color.White else Apple.colors.accent
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, style = Apple.type.headline)
    }
}

/** A white rounded text field. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, password: Boolean = false, number: Boolean = false, phone: Boolean = false, padded: Boolean = true,
          /** Tells the system's password manager what this field is (it then offers to fill or save). */
          autofill: androidx.compose.ui.autofill.ContentType? = null, mono: Boolean = false) {
    Box(Modifier.then(if (padded) Modifier.padding(horizontal = 16.dp) else Modifier).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Apple.colors.cell).padding(horizontal = 16.dp, vertical = 15.dp)) {
        if (value.isEmpty()) Text(placeholder, style = Apple.type.body, color = Apple.colors.tertiaryLabel)
        BasicTextField(
            value, onChange, singleLine = true, textStyle = Apple.type.body.copy(color = Apple.colors.label, fontFamily = if (mono) androidx.compose.ui.text.font.FontFamily.Monospace else Apple.type.body.fontFamily),
            cursorBrush = SolidColor(Apple.colors.accent),
            modifier = Modifier.fillMaxWidth().then(if (autofill != null) Modifier.androidx_semantics(autofill) else Modifier),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (phone) KeyboardType.Phone else if (number) KeyboardType.Number else KeyboardType.Text),
        )
    }
}

/** A centred icon + text for empty lists. */
@Composable
fun Empty(icon: ImageVector, title: String, sub: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Apple.colors.fill), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Apple.colors.secondaryLabel, modifier = Modifier.size(30.dp))
        }
        Text(title, style = Apple.type.headline, color = Apple.colors.label, modifier = Modifier.padding(top = 14.dp))
        Text(sub, style = Apple.type.subheadline, color = Apple.colors.secondaryLabel, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

fun fmtSize(b: Long) = when { b >= 1 shl 20 -> "%.1f MB".format(b / 1048576.0); b >= 1024 -> "${b / 1024} KB"; else -> "$b B" }

/** A screen with a pinned [top] bar and scrolling content below it. */
@Composable
fun Page(top: @Composable () -> Unit, ime: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().then(if (ime) Modifier.imePadding() else Modifier)) {
        top()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), content = content)
    }
}

/** Wallet cards use deeper shades of the folder colour, like Balance's solid cards. */
fun cardColor(folderColor: Long, depth: Float = 0.45f): Color = Color(ColorUtils.blendARGB(folderColor.toInt(), 0xFF101114.toInt(), depth))

private fun Modifier.androidx_semantics(t: androidx.compose.ui.autofill.ContentType) =
    this.then(Modifier.semantics { contentType = t })
