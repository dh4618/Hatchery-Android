package io.github.dh4618.hatchery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/** A screen that opens over the tabs, full height, like an iOS sheet: a bar with its title
 *  and its two buttons — cancel or back on the left, the action on the right — over its
 *  content. Back closes it. */
@Composable
fun SheetScreen(
    title: String,
    onClose: () -> Unit,
    closeLabel: String? = null,
    actionLabel: String? = null,
    actionEnabled: Boolean = true,
    onAction: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    Dialog(
        onDismissRequest = { (onBack ?: onClose)() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // The dialog's own window: its bar icons follow the theme too.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val view = LocalView.current
        SideEffect {
            window?.let {
                val bars = WindowCompat.getInsetsController(it, view)
                bars.isAppearanceLightStatusBars = !p.isDark
                bars.isAppearanceLightNavigationBars = !p.isDark
            }
        }
        Column(Modifier.fillMaxSize().background(p.surfaceColor).windowInsetsPadding(WindowInsets.systemBars).imePadding()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (onBack != null) {
                        IconAction(Icons.AutoMirrored.Outlined.ArrowBack, LocalLang.current.t("common.back"), onBack, tint = p.accentColor, size = 22.dp)
                    } else if (closeLabel != null) {
                        BarButton(closeLabel, onClose)
                    }
                }
                Text(
                    title, Modifier.weight(2f), style = p.ui(16, FontWeight.SemiBold).copy(textAlign = TextAlign.Center),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    if (actionLabel != null) BarButton(actionLabel, onAction, enabled = actionEnabled, strong = true)
                }
            }
            val body = if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier
            Column(Modifier.weight(1f).fillMaxWidth().then(body), content = content)
        }
    }
}

@Composable
private fun BarButton(text: String, onClick: () -> Unit, enabled: Boolean = true, strong: Boolean = false) {
    val p = LocalPalette.current
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        style = p.ui(16, if (strong) FontWeight.SemiBold else FontWeight.Normal).copy(color = p.accentColor),
        maxLines = 1,
    )
}

/** A text field drawn as the app's inputs: on the page colour, with a hairline. The text
 *  lives in `state`, which the caller keeps and reads. `email` gives it an email keyboard
 *  with no capitals or corrections. */
@Composable
fun InputBox(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Int = 0,
    mono: Boolean = false,
    email: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val style = (if (mono) p.mono(12) else p.ui(16)).copy(color = p.inkColor)
    val plain = mono || email
    BasicTextField(
        state,
        modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        textStyle = style,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
        cursorBrush = SolidColor(p.accentColor),
        keyboardOptions = KeyboardOptions(
            capitalization = if (plain) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
            autoCorrectEnabled = !plain,
            keyboardType = if (email) KeyboardType.Email else KeyboardType.Text,
            imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
        ),
        onKeyboardAction = if (onDone == null) null else KeyboardActionHandler { onDone() },
        decorator = { inner -> InputFrame(state, placeholder, style, minHeight, inner) },
    )
}

/** A password: drawn as the other inputs, showing each character only as it is typed. */
@Composable
fun PasswordBox(state: TextFieldState, placeholder: String, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val style = p.ui(16).copy(color = p.inkColor)
    BasicSecureTextField(
        state,
        modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        textStyle = style,
        cursorBrush = SolidColor(p.accentColor),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        onKeyboardAction = if (onDone == null) null else KeyboardActionHandler { onDone() },
        decorator = { inner -> InputFrame(state, placeholder, style, 0, inner) },
    )
}

@Composable
private fun InputFrame(state: TextFieldState, placeholder: String, style: TextStyle, minHeight: Int, inner: @Composable () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.clip(shape).background(p.bgColor).border(1.dp, p.lineColor, shape)
            .heightIn(min = minHeight.dp).padding(horizontal = 12.dp, vertical = 11.dp),
    ) {
        if (state.text.isEmpty()) Text(placeholder, style = style.copy(color = p.mutedColor.copy(alpha = 0.7f)))
        inner()
    }
}

/** A switch with its words, a row wide. */
@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, Modifier.weight(1f), style = p.ui(14))
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = p.accentColor, checkedThumbColor = p.onAccentColor,
                uncheckedTrackColor = p.lineColor, uncheckedThumbColor = p.mutedColor, uncheckedBorderColor = p.lineColor,
            ),
        )
    }
}

/** A labelled field in a form. */
@Composable
fun Field(label: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        content()
    }
}

/** A value that opens a picker: a date, a time. */
@Composable
fun PickerButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(8.dp)
    Text(
        text,
        modifier.widthIn(min = 64.dp).clip(shape).background(p.mutedSoft).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        style = p.ui(15, FontWeight.Medium).copy(textAlign = TextAlign.Center),
        maxLines = 1,
    )
}
