package com.james.plainpage.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.james.plainpage.BuildConfig
import com.james.plainpage.R
import com.james.plainpage.data.PageSize
import com.james.plainpage.data.PdfQuality
import com.james.plainpage.data.ThemeMode
import com.james.plainpage.scan.core.FilterType
import com.james.plainpage.ui.LocalContainer
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.Screen
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.ChoiceSheet
import com.james.plainpage.ui.components.CommandBar
import com.james.plainpage.ui.components.LargeTitle
import com.james.plainpage.ui.components.Panel
import com.james.plainpage.ui.components.SectionLabel
import com.james.plainpage.ui.components.detailRes
import com.james.plainpage.ui.components.labelRes
import com.james.plainpage.ui.components.rememberHaptics

@Composable
fun SettingsScreen() {
    val c = LocalContainer.current
    val nav = LocalNavigator.current
    val context = LocalContext.current
    val res = LocalResources.current
    val haptics = rememberHaptics()
    val s by c.settings.state.collectAsState()
    var dialog by remember { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 40 } }
    fun toggle(block: () -> Unit) { haptics.tick(); block() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CommandBar(stringResource(R.string.settings_title), onBack = { nav.pop() }, showTitle = scrolled, elevated = scrolled) }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item { LargeTitle(stringResource(R.string.settings_title), Modifier.padding(start = 0.dp)) }
            item {
                SectionLabel(stringResource(R.string.settings_scanning))
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(AppIcons.Wand, stringResource(R.string.settings_default_look), stringResource(s.defaultFilter.labelRes)) { dialog = "filter" }
                        Divider()
                        SwitchRow(
                            AppIcons.Crop, stringResource(R.string.settings_live),
                            stringResource(if (s.liveDetection) R.string.settings_live_on else R.string.settings_live_off),
                            s.liveDetection,
                        ) { v -> toggle { c.settings.update { it.copy(liveDetection = v) } } }
                        if (s.liveDetection) {
                            Divider()
                            SwitchRow(AppIcons.Auto, stringResource(R.string.settings_auto), stringResource(R.string.settings_auto_detail), s.autoCapture) { v ->
                                toggle { c.settings.update { it.copy(autoCapture = v) } }
                            }
                        }
                        Divider()
                        SwitchRow(AppIcons.Rotate, stringResource(R.string.settings_straighten), stringResource(R.string.settings_straighten_detail), s.autoStraighten) { v ->
                            toggle { c.settings.update { it.copy(autoStraighten = v) } }
                        }
                        Divider()
                        SwitchRow(AppIcons.Batch, stringResource(R.string.settings_batch), stringResource(R.string.settings_batch_detail), s.batchMode) { v ->
                            toggle { c.settings.update { it.copy(batchMode = v) } }
                        }
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.settings_pdf))
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(AppIcons.Document, stringResource(R.string.settings_page_size), stringResource(s.pageSize.labelRes)) { dialog = "size" }
                        Divider()
                        SettingRow(AppIcons.Save, stringResource(R.string.settings_quality), stringResource(s.quality.labelRes)) { dialog = "quality" }
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.settings_appearance))
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(AppIcons.Settings, stringResource(R.string.settings_theme), stringResource(s.theme.labelRes)) { dialog = "theme" }
                        Divider()
                        val perApp = Build.VERSION.SDK_INT >= 33
                        SettingRow(
                            AppIcons.Language, stringResource(R.string.settings_language),
                            stringResource(if (perApp) R.string.settings_language_detail else R.string.settings_language_follow),
                            showChevron = perApp,
                        ) {
                            if (perApp) runCatching {
                                context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                            }
                        }
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.settings_help))
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(AppIcons.Help, stringResource(R.string.settings_tour), stringResource(R.string.settings_tour_detail)) { nav.push(Screen.Welcome) }
                        Divider()
                        SettingRow(AppIcons.Hand, stringResource(R.string.settings_tip), stringResource(R.string.settings_tip_detail)) {
                            haptics.confirm(); c.settings.update { it.copy(seenCameraTip = false) }
                            c.messages.show(res.getString(R.string.settings_tip_done))
                        }
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.settings_about))
                Panel(Modifier.fillMaxWidth()) {
                    SettingRow(AppIcons.Info, stringResource(R.string.about_title_app), stringResource(R.string.settings_about_detail, BuildConfig.VERSION_NAME)) { nav.push(Screen.About) }
                }
            }
        }
    }

    when (dialog) {
        "filter" -> ChoiceSheet(
            stringResource(R.string.settings_default_look), FilterType.entries, s.defaultFilter, { stringResource(it.labelRes) },
            { v -> c.settings.update { it.copy(defaultFilter = v) } }, { dialog = null }, detail = { stringResource(it.detailRes) }
        )
        "size" -> ChoiceSheet(stringResource(R.string.settings_page_size), PageSize.entries, s.pageSize, { stringResource(it.labelRes) }, { v -> c.settings.update { it.copy(pageSize = v) } }, { dialog = null })
        "quality" -> ChoiceSheet(
            stringResource(R.string.settings_quality), PdfQuality.entries, s.quality, { stringResource(it.labelRes) },
            { v -> c.settings.update { it.copy(quality = v) } }, { dialog = null }, detail = { stringResource(it.detailRes) }
        )
        "theme" -> ChoiceSheet(stringResource(R.string.settings_theme), ThemeMode.entries, s.theme, { stringResource(it.labelRes) }, { v -> c.settings.update { it.copy(theme = v) } }, { dialog = null })
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 68.dp))

@Composable
internal fun RowIcon(icon: ImageVector) {
    Box(
        Modifier.size(36.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, value: String, showChevron: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showChevron) Icon(AppIcons.Later, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Switch) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowIcon(icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, onCheckedChange = null)
    }
}
