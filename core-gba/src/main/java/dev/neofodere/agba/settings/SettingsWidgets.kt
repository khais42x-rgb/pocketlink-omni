package dev.neofodere.agba.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.neofodere.agba.R
import dev.neofodere.agba.app
import dev.neofodere.agba.data.Settings
import dev.neofodere.agba.data.ThemeMode

data class SettingsColors(
    val bg: Color,
    val card: Color,
    val iconBox: Color,
    val text: Color,
    val subtext: Color,
    val accent: Color,
    val border: Color,
)

@Composable
fun settingsColors(settings: Settings = LocalContext.current.app.settings): SettingsColors {
    val context = LocalContext.current
    val isSystemDark = isSystemInDarkTheme()
    val themeMode = context.app.themeMode.value
    val isDark = when (themeMode) {
        ThemeMode.AUTO -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    return if (isDark) {
        SettingsColors(
            bg = Color(0xFF141317),
            card = Color(0xFF2A2833),
            iconBox = Color(0x2E38BDF8),
            text = Color(0xFFF6F5F3),
            subtext = Color(0xFFB3B1BD),
            accent = Color(0xFF38BDF8),
            border = Color(0x14FFFFFF),
        )
    } else {
        SettingsColors(
            bg = Color(0xFFF4F3F0),
            card = Color(0xFFEEECE7),
            iconBox = Color(0x210284C7),
            text = Color(0xFF1B1A1F),
            subtext = Color(0xFF5B5962),
            accent = Color(0xFF0284C7),
            border = Color(0x1A000000),
        )
    }
}

@Composable
fun currentSettingsColors(): SettingsColors {
    val context = LocalContext.current
    return settingsColors(context.app.settings)
}

@Composable
fun SectionTitle(text: String, colors: SettingsColors = currentSettingsColors()) {
    Text(
        text = text.uppercase(),
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 0.8.sp,
        color = colors.subtext,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
fun SettingsCard(colors: SettingsColors = currentSettingsColors(), content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp),
        color = Color.Transparent,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
    }
}

@Composable
fun NoteText(text: String, colors: SettingsColors = currentSettingsColors()) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = colors.subtext,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    colors: SettingsColors = currentSettingsColors(),
    @DrawableRes icon: Int? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(colors.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.iconBox),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = colors.subtext,
                    fontSize = 11.5.sp,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun SwitchRow(
    title: String,
    subtitle: String? = null,
    get: () -> Boolean,
    set: (Boolean) -> Unit,
    colors: SettingsColors = currentSettingsColors(),
) {
    var value by remember { mutableStateOf(get()) }
    val toggle = {
        value = !value
        set(value)
    }
    SettingRow(
        title = title,
        subtitle = subtitle,
        onClick = toggle,
        colors = colors,
        trailing = {
            Switch(
                checked = value,
                onCheckedChange = { toggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = colors.accent,
                    uncheckedThumbColor = colors.subtext,
                    uncheckedTrackColor = colors.iconBox,
                ),
            )
        },
    )
}

@Composable
fun SliderRow(
    title: String,
    range: IntRange,
    step: Int = 1,
    format: (Int) -> String = { it.toString() },
    get: () -> Int,
    set: (Int) -> Unit,
    colors: SettingsColors = currentSettingsColors(),
) {
    var value by remember { mutableStateOf(get()) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(colors.card)
            .padding(start = 15.dp, end = 12.dp, top = 11.dp, bottom = 11.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = colors.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(format(value), color = colors.subtext, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(6.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { value = (it / step).toInt() * step },
            onValueChangeFinished = { set(value) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = ((range.last - range.first) / step - 1).coerceAtLeast(0),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.iconBox,
            ),
        )
    }
}

@Composable
fun <T> ChoiceRow(
    title: String,
    options: List<Pair<String, T>>,
    get: () -> T,
    set: (T) -> Unit,
    colors: SettingsColors = currentSettingsColors(),
) {
    var value by remember { mutableStateOf(get()) }
    var open by remember { mutableStateOf(false) }
    SettingRow(
        title = title,
        subtitle = options.firstOrNull { it.second == value }?.first ?: options.firstOrNull()?.first,
        onClick = { open = true },
        colors = colors,
    )
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = colors.card,
            title = { Text(title, color = colors.text, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    options.forEach { (label, option) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (option == value) colors.iconBox else Color.Transparent)
                                .clickable {
                                    value = option
                                    set(option)
                                    open = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = option == value,
                                onClick = null,
                                colors = RadioButtonDefaults.colors(selectedColor = colors.accent),
                            )
                            Text(label, color = colors.text, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { open = false }) {
                    Text(stringResource(R.string.close), color = colors.subtext)
                }
            },
        )
    }
}
