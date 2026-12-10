package com.vault.docs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vault.docs.ui.theme.Apple

/** Bar with a back link on the left and an optional action on the right, Balance style. */
@Composable
fun TopBar(back: String?, onBack: () -> Unit = {}, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) Text("‹ $back", color = Apple.colors.accent, style = Apple.type.body,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(8.dp))
        Spacer(Modifier.weight(1f))
        if (action != null) Text(action, color = Apple.colors.accent, style = Apple.type.headline,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(8.dp))
    }
}

@Composable
fun LargeTitle(text: String, sub: String? = null) {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 4.dp, bottom = 12.dp)) {
        Text(text, style = Apple.type.largeTitle, color = Apple.colors.label)
        if (sub != null) Text(sub, style = Apple.type.subheadline, color = Apple.colors.secondaryLabel, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
fun Section(text: String) = Text(text, style = Apple.type.footnote.copy(fontWeight = FontWeight.SemiBold), color = Apple.colors.secondaryLabel,
    modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 18.dp, bottom = 6.dp))

/** An inset grouped list: white rounded card holding [Cell]s separated by hairlines. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Apple.colors.cell), content = content)
}

@Composable
fun Cell(
    title: String, sub: String? = null, icon: String? = null, iconColor: Color = Color.Gray,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable () -> Unit)? = null, titleColor: Color = Apple.colors.label,
    chevron: Boolean = false, divider: Boolean = true, onClick: (() -> Unit)? = null,
) {
    Column {
        if (divider) Box(Modifier.padding(start = if (icon != null) 58.dp else 16.dp).fillMaxWidth().height(0.5.dp).background(Apple.colors.separator))
        Row(
            Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            lead?.invoke()
            if (icon != null) { Sq(icon, iconColor); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = Apple.type.body.copy(fontWeight = FontWeight.Medium), color = titleColor)
                if (sub != null) Text(sub, style = Apple.type.footnote, color = Apple.colors.secondaryLabel)
            }
            trail?.invoke()
            if (chevron) Text("›", color = Apple.colors.tertiaryLabel, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
fun Sq(icon: String, color: Color, size: Dp = 32.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(color), contentAlignment = Alignment.Center) {
        Text(icon, fontSize = (size.value * 0.48f).sp)
    }
}

@Composable
fun Pill(text: String, fg: Color = Color(0xFFC93400), bg: Color = Color(0xFFFFF1E8)) =
    Text(text, color = fg, style = Apple.type.caption1.copy(fontWeight = FontWeight.SemiBold),
        modifier = Modifier.clip(CircleShape).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) = Switch(on, onChange,
    colors = SwitchDefaults.colors(checkedTrackColor = Apple.colors.switchOn, checkedThumbColor = Color.White, uncheckedTrackColor = Apple.colors.switchOff, uncheckedBorderColor = Color.Transparent, uncheckedThumbColor = Color.White))

@Composable
fun BigButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp))
            .background(if (!filled) Apple.colors.fill else if (enabled) Apple.colors.accent else Apple.colors.accent.copy(alpha = .4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (filled) Color.White else Apple.colors.label, style = Apple.type.headline) }
}

/** A white rounded text field. */
@Composable
fun Field(value: String, onChange: (String) -> Unit, placeholder: String, password: Boolean = false, number: Boolean = false) {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Apple.colors.cell).padding(horizontal = 14.dp, vertical = 14.dp)) {
        if (value.isEmpty()) Text(placeholder, style = Apple.type.body, color = Apple.colors.tertiaryLabel)
        BasicTextField(
            value, onChange, singleLine = true, textStyle = Apple.type.body.copy(color = Apple.colors.label),
            cursorBrush = SolidColor(Apple.colors.accent), modifier = Modifier.fillMaxWidth(),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else if (number) KeyboardType.Number else KeyboardType.Text),
        )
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

/** Wallet cards use a deeper shade of the folder colour, like Balance's solid cards. */
fun cardColor(folderColor: Long): Color = Color(androidx.core.graphics.ColorUtils.blendARGB(folderColor.toInt(), 0xFF101114.toInt(), 0.45f))
