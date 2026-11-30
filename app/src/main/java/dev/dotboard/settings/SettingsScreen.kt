package dev.dotboard.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.dotboard.R
import dev.dotboard.feedback.SoundEngine
import dev.dotboard.feedback.SoundProfile
import dev.dotboard.ime.DotboardIme
import dev.dotboard.theme.Decoration
import dev.dotboard.theme.KeyboardTheme
import dev.dotboard.theme.Lighting
import dev.dotboard.theme.Themes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// Layout tokens for the settings app (kept in one place so spacing stays consistent).
private val ScreenPadding = 16.dp
private val SectionGap = 22.dp
private val CardRadius = 16.dp
private val RowPaddingH = 16.dp
private val RowMinHeight = 56.dp

@Composable
fun SettingsScreen(repository: SettingsRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.settings.collectAsStateWithLifecycle(initialValue = null)

    // Setup status is re-checked whenever we come back from system settings or the picker.
    var status by remember { mutableStateOf(imeStatus(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { status = imeStatus(context) }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { status = imeStatus(context) }

    val sound = remember { SoundEngine(context) }
    DisposableEffect(Unit) { onDispose { sound.release() } }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        val s = settings ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(SectionGap),
        ) {
            item { Header(Themes.byId(s.themeId)) }
            if (!(status.enabled && status.selected)) item { SetupCard(status, context) }
            item { TryItCard() }

            item {
                SectionTitle(stringResource(R.string.section_appearance))
                ThemeRail(selected = s.themeId) { id -> scope.launch { repository.setTheme(id) } }
                Spacer(Modifier.size(12.dp))
                Surface(
                    modifier = Modifier.padding(horizontal = ScreenPadding),
                    shape = RoundedCornerShape(CardRadius),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    ToggleRow(
                        title = stringResource(R.string.pref_realistic),
                        subtitle = stringResource(R.string.pref_realistic_desc),
                        checked = s.style.realisticKeys,
                    ) { scope.launch { repository.setRealisticKeys(it) } }
                }
            }

            item {
                Section(stringResource(R.string.section_lighting), footer = stringResource(R.string.lighting_footer)) {
                    LightingControls(s.style, repository, scope)
                }
            }

            item {
                Section(stringResource(R.string.section_sound)) {
                    ToggleRow(
                        title = stringResource(R.string.pref_sound),
                        subtitle = stringResource(R.string.pref_sound_desc),
                        checked = s.soundEnabled,
                    ) { scope.launch { repository.setSoundEnabled(it) } }
                    RowDivider()
                    VolumeRow(enabled = s.soundEnabled, value = s.soundVolume, onPreview = { v ->
                        sound.ensureLoaded()
                        sound.profile = s.soundProfile
                        sound.volume = v
                        sound.play(SoundEngine.Kind.STANDARD)
                    }) { v -> scope.launch { repository.setSoundVolume(v) } }
                    RowDivider()
                    SoundProfilePicker(enabled = s.soundEnabled, selected = s.soundProfile) { profile ->
                        sound.ensureLoaded()
                        sound.volume = s.soundVolume
                        sound.profile = profile
                        // Let freshly loaded samples decode before the audition: a key, then space.
                        scope.launch {
                            delay(120)
                            sound.play(SoundEngine.Kind.STANDARD)
                            delay(170)
                            sound.play(SoundEngine.Kind.SPACE)
                        }
                        scope.launch { repository.setSoundProfile(profile) }
                    }
                }
            }

            item {
                Section(stringResource(R.string.section_emoji), footer = stringResource(R.string.emoji_style_footer)) {
                    Column(Modifier.padding(horizontal = RowPaddingH, vertical = 12.dp)) {
                        Text(stringResource(R.string.pref_emoji_style), style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.size(10.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SelectPill(stringResource(R.string.emoji_style_system), s.emojiStyle != "fluent", true) {
                                scope.launch { repository.setEmojiStyle("system") }
                            }
                            SelectPill(stringResource(R.string.emoji_style_fluent), s.emojiStyle == "fluent", true) {
                                scope.launch { repository.setEmojiStyle("fluent") }
                            }
                        }
                    }
                }
            }

            item {
                Section(stringResource(R.string.section_haptics)) {
                    ToggleRow(
                        title = stringResource(R.string.pref_haptics),
                        subtitle = stringResource(R.string.pref_haptics_desc),
                        checked = s.hapticsEnabled,
                    ) { scope.launch { repository.setHapticsEnabled(it) } }
                }
            }

            item {
                Section(stringResource(R.string.section_clipboard), footer = stringResource(R.string.clipboard_privacy)) {
                    ToggleRow(
                        title = stringResource(R.string.pref_strip),
                        subtitle = stringResource(R.string.pref_strip_desc),
                        checked = s.clipboardStripEnabled,
                    ) { scope.launch { repository.setClipboardStripEnabled(it) } }
                    RowDivider()
                    ToggleRow(
                        title = stringResource(R.string.pref_paste),
                        subtitle = stringResource(R.string.pref_paste_desc),
                        checked = s.pasteButtonEnabled,
                    ) { scope.launch { repository.setPasteButtonEnabled(it) } }
                    RowDivider()
                    ClearClipboardRow()
                }
            }

            item {
                Section(stringResource(R.string.section_typing)) {
                    ToggleRow(
                        title = stringResource(R.string.pref_popup),
                        subtitle = stringResource(R.string.pref_popup_desc),
                        checked = s.keyPopupEnabled,
                    ) { scope.launch { repository.setKeyPopupEnabled(it) } }
                    RowDivider()
                    ToggleRow(
                        title = stringResource(R.string.pref_autocap),
                        subtitle = stringResource(R.string.pref_autocap_desc),
                        checked = s.autoCapitalize,
                    ) { scope.launch { repository.setAutoCapitalize(it) } }
                    RowDivider()
                    ToggleRow(
                        title = stringResource(R.string.pref_double_space),
                        subtitle = stringResource(R.string.pref_double_space_desc),
                        checked = s.doubleSpacePeriod,
                    ) { scope.launch { repository.setDoubleSpacePeriod(it) } }
                }
            }

            item {
                Section(stringResource(R.string.section_languages), footer = stringResource(R.string.languages_hint)) {
                    ToggleRow(
                        title = stringResource(R.string.lang_english),
                        subtitle = stringResource(R.string.lang_english_desc),
                        checked = true,
                        enabled = false,
                    ) {}
                    RowDivider()
                    ToggleRow(
                        title = stringResource(R.string.lang_georgian),
                        subtitle = stringResource(R.string.lang_georgian_desc),
                        checked = s.georgianEnabled,
                    ) { scope.launch { repository.setGeorgianEnabled(it) } }
                }
            }

            item { Footer() }
        }
    }
}

// ---------------------------------------------------------------------- setup

private data class ImeStatus(val enabled: Boolean, val selected: Boolean)

private fun imeStatus(context: Context): ImeStatus {
    val me = ComponentName(context, DotboardIme::class.java)
    val imm = context.getSystemService(InputMethodManager::class.java)
    val enabled = imm?.enabledInputMethodList?.any { it.component == me } == true
    val current = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
    val selected = current?.let { ComponentName.unflattenFromString(it) } == me
    return ImeStatus(enabled, selected)
}

@Composable
private fun Header(theme: KeyboardTheme) {
    Column(Modifier.padding(horizontal = ScreenPadding)) {
        Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.app_name).uppercase(),
                fontFamily = dotFontFamily(),
                fontSize = 36.sp,
                letterSpacing = 2.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(NothingRed))
        }
        Text(
            stringResource(R.string.tagline),
            modifier = Modifier.padding(start = 4.dp, top = 2.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Live preview of the active theme — the most direct "what will I get" indicator.
        KeyboardPreview(
            theme,
            Modifier
                .fillMaxWidth()
                .aspectRatio(2.1f)
                .clip(RoundedCornerShape(CardRadius))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(CardRadius))
                .semantics { contentDescription = "Preview of the ${theme.name} theme" },
        )
    }
}

@Composable
private fun SetupCard(status: ImeStatus, context: Context) {
    Section(stringResource(R.string.section_setup)) {
        SetupStep(
            number = 1,
            title = stringResource(R.string.setup_enable),
            done = status.enabled,
            action = stringResource(R.string.setup_enable_action),
        ) {
            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        RowDivider()
        SetupStep(
            number = 2,
            title = stringResource(R.string.setup_select),
            done = status.selected,
            action = stringResource(R.string.setup_select_action),
            enabled = status.enabled,
        ) {
            context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
        }
    }
}

@Composable
private fun SetupStep(number: Int, title: String, done: Boolean, action: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = RowMinHeight).padding(horizontal = RowPaddingH, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .background(if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (done) "✓" else number.toString(),
                color = if (done) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (!done) PillButton(action, enabled = enabled, onClick = onClick)
    }
}

@Composable
private fun TryItCard() {
    var text by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.onSurface,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        cursorColor = NothingRed,
    )
    Section(stringResource(R.string.section_try)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.try_placeholder)) },
                minLines = 2,
                shape = RoundedCornerShape(12.dp),
                colors = colors,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.try_password_placeholder)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                colors = colors,
            )
        }
    }
}

@Composable
private fun Footer() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding * 2, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) { i ->
                Box(Modifier.size(4.dp).clip(CircleShape).background(if (i == 2) NothingRed else MaterialTheme.colorScheme.outline))
            }
        }
        Text(
            stringResource(R.string.privacy_footer),
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

// ---------------------------------------------------------------------- building blocks

@Composable
private fun SectionTitle(title: String) {
    Text(
        title.uppercase(),
        modifier = Modifier.padding(start = ScreenPadding + 4.dp, bottom = 10.dp).semantics { heading() },
        fontFamily = dotFontFamily(),
        fontSize = 15.sp,
        letterSpacing = 1.5.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Section(title: String, footer: String? = null, content: @Composable () -> Unit) {
    Column {
        SectionTitle(title)
        Surface(
            modifier = Modifier.padding(horizontal = ScreenPadding),
            shape = RoundedCornerShape(CardRadius),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { content() }
        }
        if (footer != null) Caption(footer, Modifier.padding(horizontal = ScreenPadding + 4.dp))
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(Modifier.padding(start = RowPaddingH), thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun monoSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.background,
    checkedTrackColor = MaterialTheme.colorScheme.onSurface,
    checkedBorderColor = MaterialTheme.colorScheme.onSurface,
    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
)

@Composable
private fun ToggleRow(title: String, subtitle: String?, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = RowPaddingH, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        // The row handles the click so the whole line is one accessible target.
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = monoSwitchColors())
    }
}

@Composable
private fun VolumeRow(enabled: Boolean, value: Float, onPreview: (Float) -> Unit, onCommit: (Float) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value) }
    val label = stringResource(R.string.pref_volume)
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(start = RowPaddingH, end = RowPaddingH, top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "${(local * 100).toInt()}",
                fontFamily = dotFontFamily(),
                fontSize = 18.sp,
                color = if (enabled) onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = {
                onCommit(local)
                onPreview(local)
            },
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = onSurface,
                activeTrackColor = onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun SoundProfilePicker(enabled: Boolean, selected: SoundProfile, onSelect: (SoundProfile) -> Unit) {
    Column(Modifier.padding(horizontal = RowPaddingH, vertical = 12.dp)) {
        Text(
            stringResource(R.string.pref_sound_profile),
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            selected.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SoundProfile.entries.forEach { profile ->
                SelectPill(profile.label, profile == selected, enabled) { onSelect(profile) }
            }
        }
    }
}

/** Outlined pill that inverts when selected — the one selection pattern used across the app. */
@Composable
private fun SelectPill(label: String, isSelected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (isSelected) cs.onSurface else Color.Transparent, tween(160), label = "pill")
    val fg by animateColorAsState(if (isSelected) cs.surface else cs.onSurface, tween(160), label = "pillText")
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, if (isSelected) cs.onSurface else cs.outline, CircleShape)
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = isSelected }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) fg else cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PillButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(if (enabled) cs.onSurface else cs.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (enabled) cs.surface else cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ClearClipboardRow() {
    val context = LocalContext.current
    var cleared by remember { mutableStateOf(false) }
    LaunchedEffect(cleared) { if (cleared) { delay(1600); cleared = false } }
    Row(
        Modifier.fillMaxWidth().heightIn(min = RowMinHeight).padding(horizontal = RowPaddingH, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.pref_clear_clip), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.pref_clear_clip_desc), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        PillButton(stringResource(if (cleared) R.string.pref_clear_clip_done else R.string.pref_clear_clip_action), enabled = !cleared) {
            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
            if (cm != null) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) cm.clearPrimaryClip()
                else cm.setPrimaryClip(android.content.ClipData.newPlainText("", ""))
            }
            cleared = true
        }
    }
}

@Composable
private fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---------------------------------------------------------------------- lighting

private val Swatches = listOf(
    0xFF00E5FF, 0xFFFF2BD6, 0xFFD71921, 0xFFFF7A00, 0xFFFFD400, 0xFF39FF14, 0xFF2962FF, 0xFFFFFFFF,
).map { it.toInt() }

@Composable
private fun LightingControls(style: dev.dotboard.theme.StyleOptions, repository: SettingsRepository, scope: kotlinx.coroutines.CoroutineScope) {
    val mode = style.rgbMode
    Column(Modifier.padding(horizontal = RowPaddingH, vertical = 12.dp)) {
        Text(stringResource(R.string.pref_rgb_mode), style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.size(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            dev.dotboard.theme.RgbMode.entries.forEach { m ->
                SelectPill(m.label, m == mode, true) { scope.launch { repository.setRgbMode(m) } }
            }
        }
    }
    val custom = mode != dev.dotboard.theme.RgbMode.THEME && mode != dev.dotboard.theme.RgbMode.OFF
    val usesColor = mode == dev.dotboard.theme.RgbMode.STATIC || mode == dev.dotboard.theme.RgbMode.BREATHING
    if (usesColor) {
        RowDivider()
        Column(Modifier.padding(horizontal = RowPaddingH, vertical = 12.dp)) {
            Text(stringResource(R.string.pref_rgb_color), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.size(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Swatches.forEach { c ->
                    val sel = c == style.rgbColor
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                            .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable(role = Role.RadioButton) { scope.launch { repository.setRgbColor(c) } }
                            .semantics { selected = sel },
                    )
                }
            }
            // Free hue choice, like an RGB keyboard's colour wheel.
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(style.rgbColor, it) }
            var hue by remember(style.rgbColor) { mutableFloatStateOf(hsv[0]) }
            Slider(
                value = hue,
                onValueChange = { hue = it },
                onValueChangeFinished = { scope.launch { repository.setRgbColor(android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))) } },
                valueRange = 0f..360f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.hsv(hue, 1f, 1f),
                    activeTrackColor = Color.hsv(hue, 1f, 1f),
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                modifier = Modifier.padding(top = 8.dp).semantics { contentDescription = "Hue" },
            )
        }
    }
    if (custom) {
        RowDivider()
        LabeledSlider(stringResource(R.string.pref_rgb_brightness), style.rgbBrightness) { scope.launch { repository.setRgbBrightness(it) } }
        if (mode == dev.dotboard.theme.RgbMode.WAVE || mode == dev.dotboard.theme.RgbMode.BREATHING) {
            LabeledSlider(stringResource(R.string.pref_rgb_speed), style.rgbSpeed) { scope.launch { repository.setRgbSpeed(it) } }
        }
        RowDivider()
        ToggleRow(
            title = stringResource(R.string.pref_rgb_reactive),
            subtitle = stringResource(R.string.pref_rgb_reactive_desc),
            checked = style.rgbReactive,
        ) { scope.launch { repository.setRgbReactive(it) } }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, onCommit: (Float) -> Unit) {
    var local by remember(value) { mutableFloatStateOf(value) }
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(start = RowPaddingH, end = RowPaddingH, top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text("${(local * 100).toInt()}", fontFamily = dotFontFamily(), fontSize = 18.sp)
        }
        Slider(
            value = local, onValueChange = { local = it }, onValueChangeFinished = { onCommit(local) },
            colors = SliderDefaults.colors(thumbColor = onSurface, activeTrackColor = onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

// ---------------------------------------------------------------------- themes

@Composable
private fun ThemeRail(selected: String, onSelect: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(Themes.all, key = { it.id }) { theme ->
            ThemeCard(theme, theme.id == selected, Modifier.width(150.dp)) { onSelect(theme.id) }
        }
    }
}

@Composable
private fun ThemeCard(theme: KeyboardTheme, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(if (isSelected) cs.onSurface else cs.outlineVariant, tween(160), label = "border")
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .border(if (isSelected) 2.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = isSelected }
            .padding(6.dp),
    ) {
        KeyboardPreview(theme, Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(9.dp)))
        Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(theme.name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            if (isSelected) Box(Modifier.size(7.dp).clip(CircleShape).background(NothingRed))
        }
    }
}

/** Miniature, to-scale sketch of the keyboard in [theme]'s exact colours. */
@Composable
fun KeyboardPreview(theme: KeyboardTheme, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(Color(theme.background))
        if (theme.decoration == Decoration.SNOW) {
            val rnd = Random(7)
            repeat(40) {
                drawCircle(
                    Color(0x38FFFFFF),
                    radius = size.minDimension * (0.006f + rnd.nextFloat() * 0.008f),
                    center = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height),
                )
            }
        }
        val pad = size.width * 0.025f
        val toolbarH = size.height * 0.15f
        val unit = (size.width - pad * 2) / 10f
        val gap = unit * 0.15f
        val r = CornerRadius(unit * 0.2f)
        // clipboard strip + paste pill
        val chipTop = pad
        val chipH = toolbarH - pad * 0.6f
        drawRoundRect(Color(theme.stripChip), Offset(pad + gap / 2, chipTop), Size(unit * 7.4f, chipH), CornerRadius(chipH))
        drawRoundRect(Color(theme.functionKey), Offset(pad + unit * 7.6f + gap / 2, chipTop), Size(unit * 2.4f - gap, chipH), CornerRadius(chipH))
        val rowH = (size.height - toolbarH - pad * 1.5f) / 4f
        for (ri in 0 until 4) {
            val top = toolbarH + pad * 0.5f + ri * rowH
            val widths: List<Float> = when (ri) {
                1 -> List(9) { 1f }
                2 -> listOf(1.5f) + List(7) { 1f } + 1.5f
                3 -> listOf(1.5f, 1f, 1f, 4f, 1f, 1.5f)
                else -> List(10) { 1f }
            }
            var x = pad + (10f - widths.sum()) / 2f * unit
            widths.forEachIndexed { ki, w ->
                val isFn = (ri == 2 && (ki == 0 || ki == widths.lastIndex)) || (ri == 3 && ki != 3 && ki != widths.lastIndex)
                val isAction = ri == 3 && ki == widths.lastIndex
                val c = when {
                    isAction -> theme.actionKey
                    isFn -> theme.functionKey
                    else -> theme.key
                }
                drawRoundRect(Color(c), Offset(x + gap / 2, top + gap / 2), Size(w * unit - gap, rowH - gap), r)
                if (theme.lighting != Lighting.NONE) {
                    val light = if (theme.lighting == Lighting.SOLID) Color(theme.glowColor)
                    else Color.hsv(((x + w * unit / 2) / size.width * 300f + ri * 14f) % 360f, 0.85f, 1f)
                    drawRoundRect(
                        light.copy(alpha = 0.85f), Offset(x + gap / 2, top + gap / 2), Size(w * unit - gap, rowH - gap), r,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.minDimension * 0.008f),
                    )
                }
                x += w * unit
            }
        }
    }
}
