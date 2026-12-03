package uz.sinov.ilova.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun SinovTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF9CC3FF), onPrimary = Color(0xFF00305F))
    } else {
        lightColorScheme(primary = Color(0xFF1F5AA6), onPrimary = Color.White)
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
fun rightColor(): Color = if (isSystemInDarkTheme()) Color(0xFF1E4D2B) else Color(0xFFC8E6C9)

@Composable
fun wrongColor(): Color = if (isSystemInDarkTheme()) Color(0xFF5C2323) else Color(0xFFFFCDD2)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) {
                        TextButton(onClick = onBack) { Text("←", fontSize = 24.sp) }
                    }
                },
            )
        },
        content = content,
    )
}

fun clock(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)
