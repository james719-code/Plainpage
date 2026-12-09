package com.james.plainpage.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.james.plainpage.BuildConfig
import com.james.plainpage.R
import com.james.plainpage.ui.LocalNavigator
import com.james.plainpage.ui.components.AppIcons
import com.james.plainpage.ui.components.AppSheet
import com.james.plainpage.ui.components.BrandMark
import com.james.plainpage.ui.components.CommandBar
import com.james.plainpage.ui.components.Panel
import com.james.plainpage.ui.components.SectionLabel
import com.james.plainpage.ui.components.openLink
import com.james.plainpage.ui.theme.LocalExtraColors

/** An on-device model: what it is called, what it does in plain words, and how it works. */
private data class Model(
    val name: String,
    @StringRes val does: Int,
    val tech: String,
    val size: String,
    val licence: String,
    val url: String,
)

private val models = listOf(
    Model(
        "DocAligner · lcnet100 heatmap", R.string.about_model_corners,
        "DocsaidLab · LCNet backbone · 256×256 input · one heatmap per corner, refined against image edges · int8",
        "1.5 MB", "Apache-2.0", "github.com/DocsaidLab/DocAligner",
    ),
    Model(
        "PaddleOCR PP-OCRv5 mobile det", R.string.about_model_lines,
        "PaddlePaddle · PP-LCNetV3 backbone · DB (Differentiable Binarization) text detector",
        "4.8 MB", "Apache-2.0", "github.com/PaddlePaddle/PaddleOCR",
    ),
    Model(
        "PaddleOCR PP-OCRv5 Latin mobile rec", R.string.about_model_read,
        "PaddlePaddle · PP-LCNetV3 + SVTR recogniser · CTC output, Latin alphabet · int8",
        "2.2 MB", "Apache-2.0", "github.com/PaddlePaddle/PaddleOCR",
    ),
)

/** Techniques written for Plainpage itself (no library): what it is, and the idea behind it. */
private val inHouse = listOf(
    R.string.about_tech_flatten to "Homography · Gaussian elimination",
    R.string.about_tech_corners to "Edge-based quad search",
    R.string.about_tech_straighten to "Projection profiles · OCR 180° check",
    R.string.about_tech_enhance to "Paper-background map · unsharp mask",
    R.string.about_tech_bw to "Sauvola adaptive threshold",
    R.string.about_tech_steady to "One Euro filter (Casiez, Roussel & Vogel, CHI 2012)",
    R.string.about_tech_pdf to "PDF 1.4 · JPEG pages · invisible text layer",
)

private data class Library(val name: String, @StringRes val use: Int, val licence: String, val url: String, val licenceFile: String?)

private val libraries = listOf(
    Library("ONNX Runtime ${BuildConfig.ONNX_VERSION}", R.string.about_lib_onnx, "MIT", "onnxruntime.ai", "mit-onnxruntime.txt"),
    Library("Jetpack Compose · Material 3 (BOM ${BuildConfig.COMPOSE_BOM})", R.string.about_lib_compose, "Apache-2.0", "developer.android.com/compose", "apache-2.0.txt"),
    Library("CameraX ${BuildConfig.CAMERAX_VERSION}", R.string.about_lib_camerax, "Apache-2.0", "developer.android.com/camerax", "apache-2.0.txt"),
    Library("AndroidX Core, Activity, Lifecycle, ExifInterface", R.string.about_lib_androidx, "Apache-2.0", "developer.android.com/jetpack/androidx", "apache-2.0.txt"),
    Library("Kotlin ${BuildConfig.KOTLIN_VERSION} · kotlinx.coroutines", R.string.about_lib_kotlin, "Apache-2.0", "kotlinlang.org", "apache-2.0.txt"),
)

@Composable
fun AboutScreen() {
    val nav = LocalNavigator.current
    val context = LocalContext.current
    var licence by remember { mutableStateOf<Pair<String, String>?>(null) }
    val list = rememberLazyListState()
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 160 } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CommandBar(stringResource(R.string.about_title_app), onBack = { nav.pop() }, showTitle = scrolled, elevated = scrolled) }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp)) {
            item { Hero() }

            item {
                SectionLabel(stringResource(R.string.about_privacy))
                Panel(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Promise(AppIcons.Lock, R.string.about_promise_offline, R.string.about_promise_offline_detail)
                        Promise(AppIcons.Shield, R.string.about_promise_ads, R.string.about_promise_ads_detail)
                        Promise(AppIcons.Camera, R.string.about_promise_camera, R.string.about_promise_camera_detail)
                        Promise(AppIcons.Text, R.string.about_promise_ocr, R.string.about_promise_ocr_detail)
                    }
                }
            }

            item {
                SectionLabel(stringResource(R.string.about_models))
                Text(
                    stringResource(R.string.about_models_intro), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)
                )
            }
            models.forEach { m ->
                item(key = m.name) {
                    ModelCard(m, onOpen = { openLink(context, m.url) }, onLicence = { licence = "Apache License 2.0" to "apache-2.0.txt" })
                    Spacer(Modifier.height(10.dp))
                }
            }

            item {
                SectionLabel(stringResource(R.string.about_inhouse))
                Text(
                    stringResource(R.string.about_inhouse_intro), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)
                )
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        inHouse.forEachIndexed { i, (what, how) ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 16.dp))
                            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(stringResource(what), style = MaterialTheme.typography.bodyLarge)
                                Text(how, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            item {
                SectionLabel(stringResource(R.string.about_libraries))
                Panel(Modifier.fillMaxWidth()) {
                    Column {
                        libraries.forEachIndexed { i, l ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(start = 16.dp))
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button) { openLink(context, l.url) }
                                    .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(l.name, style = MaterialTheme.typography.titleSmall)
                                    Text(stringResource(l.use), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                LicenceChip(l.licence) { l.licenceFile?.let { f -> licence = (if (l.licence == "MIT") "MIT License" else "Apache License 2.0") to f } }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(20.dp))
                Text(
                    stringResource(R.string.about_footer), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                )
            }
        }
    }

    licence?.let { (title, file) -> LicenceSheet(title, file) { licence = null } }
}

@Composable
private fun Hero() {
    val extra = LocalExtraColors.current
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BrandMark(Modifier.size(88.dp))
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.brand_tagline), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp)
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            Tag(stringResource(R.string.about_tag_offline), extra.successSoft, extra.success)
            Tag(stringResource(R.string.about_tag_open), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun Tag(text: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Box(Modifier.clip(CircleShape).background(bg).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

@Composable
private fun Promise(icon: ImageVector, @StringRes title: Int, @StringRes detail: Int) {
    val extra = LocalExtraColors.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(36.dp).background(extra.successSoft, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp), tint = extra.success)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ModelCard(m: Model, onOpen: () -> Unit, onLicence: () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.clickable(role = Role.Button, onClick = onOpen).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RowIcon(AppIcons.Chip)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(m.does), style = MaterialTheme.typography.titleMedium)
                    Text(m.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Icon(AppIcons.External, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(10.dp))
            Text(m.tech, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Tag(m.size, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                Tag(stringResource(R.string.about_tag_ondevice), LocalExtraColors.current.successSoft, LocalExtraColors.current.success)
                Spacer(Modifier.weight(1f))
                LicenceChip(m.licence, onLicence)
            }
        }
    }
}

@Composable
private fun LicenceChip(text: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.about_read_licence), onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(AppIcons.Book, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** Full licence text, read from the app's own assets so it works offline. */
@Composable
private fun LicenceSheet(title: String, file: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // The files are wrapped at ~80 columns; join each paragraph so it wraps to the phone's width.
    val text = remember(file) {
        runCatching { context.assets.open("licenses/$file").bufferedReader().use { it.readText() } }.getOrDefault("")
            .split(Regex("\\n\\s*\\n")).joinToString("\n\n") { p -> p.lines().joinToString(" ") { it.trim() }.trim() }
    }
    AppSheet(onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)) {
                SelectionContainer {
                    Text(
                        text, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                        modifier = Modifier.verticalScroll(rememberScrollState()).padding(14.dp)
                    )
                }
            }
        }
    }
}
