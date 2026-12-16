package uz.sinov.ilova.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Hamma sirtlar asosiy kök rangga moslangan, aks holda Material'ning binafşa tusi aralaşadi
private val LightColors = lightColorScheme(
    primary = Color(0xFF1F5AA6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E3FF),
    onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF4A5F7F),
    secondaryContainer = Color(0xFFC5DAF8),
    onSecondaryContainer = Color(0xFF0A1D36),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF1A1C1E),
    surface = Color(0xFFF8F9FC),
    onSurface = Color(0xFF1A1C1E),
    surfaceVariant = Color(0xFFE4E8F0),
    onSurfaceVariant = Color(0xFF43474E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF2F4F9),
    surfaceContainer = Color(0xFFEEF1F6),
    surfaceContainerHigh = Color(0xFFE8EBF1),
    surfaceContainerHighest = Color(0xFFE2E5EC),
    outline = Color(0xFF73777F),
    outlineVariant = Color(0xFFC3C6CF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CC3FF),
    onPrimary = Color(0xFF00305F),
    primaryContainer = Color(0xFF0E4785),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBAC8E0),
    secondaryContainer = Color(0xFF2F4A6D),
    onSecondaryContainer = Color(0xFFD6E3FF),
    background = Color(0xFF111418),
    onBackground = Color(0xFFE2E2E6),
    surface = Color(0xFF111418),
    onSurface = Color(0xFFE2E2E6),
    surfaceVariant = Color(0xFF2A2F37),
    onSurfaceVariant = Color(0xFFC3C6CF),
    surfaceContainerLowest = Color(0xFF0C0E12),
    surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024),
    surfaceContainerHigh = Color(0xFF23272D),
    surfaceContainerHighest = Color(0xFF2E3238),
    outline = Color(0xFF8D9199),
    outlineVariant = Color(0xFF43474E),
)

@Composable
fun SinovTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

/** Töğri va xato javobning foni hamda yorqin hoşiya/yozuv rangi. */
@Composable
fun rightColor(): Color = if (isSystemInDarkTheme()) Color(0xFF1B4A29) else Color(0xFFC8E6C9)

@Composable
fun rightStrong(): Color = if (isSystemInDarkTheme()) Color(0xFF81C784) else Color(0xFF1B5E20)

@Composable
fun wrongColor(): Color = if (isSystemInDarkTheme()) Color(0xFF5C2323) else Color(0xFFFFCDD2)

@Composable
fun wrongStrong(): Color = if (isSystemInDarkTheme()) Color(0xFFFF9E9E) else Color(0xFFB71C1C)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        bottomBar = bottomBar,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.semantics { contentDescription = "Orqaga" },
                        ) {
                            Text("←", fontSize = 24.sp, modifier = Modifier.clearAndSetSemantics {})
                        }
                    }
                },
            )
        },
        content = content,
    )
}

/** Yonma-yon ikki tugma: matni ikki qatorga bölinsa ham balandligi bir xil qoladi. */
@Composable
fun ButtonPair(first: String, onFirst: () -> Unit, second: String, onSecond: () -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for ((label, action) in listOf(first to onFirst, second to onSecond)) {
            OutlinedButton(onClick = action, enabled = enabled, modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text(label, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun Confirm(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Bekor qiliş") } },
    )
}

fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
