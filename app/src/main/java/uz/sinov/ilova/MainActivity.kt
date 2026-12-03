package uz.sinov.ilova

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import uz.sinov.ilova.ui.DetailScreen
import uz.sinov.ilova.ui.EditScreen
import uz.sinov.ilova.ui.HomeScreen
import uz.sinov.ilova.ui.PasteScreen
import uz.sinov.ilova.ui.QuizScreen
import uz.sinov.ilova.ui.ResultScreen
import uz.sinov.ilova.ui.SinovTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SinovTheme { App() } }
    }
}

@Composable
private fun App(model: AppViewModel = viewModel()) {
    val screen = model.screen
    // Imtihon, tahrir va matn ekranlarining öz "orqaga" işlovçisi bor (tasdiq söraydi)
    BackHandler(enabled = screen != Screen.Home && screen != Screen.Quiz) { model.back() }

    when (screen) {
        Screen.Home -> HomeScreen(model)
        Screen.Paste -> PasteScreen(model)
        is Screen.Detail -> DetailScreen(model, screen.setId)
        is Screen.Edit -> EditScreen(model, screen.setId, screen.index)
        Screen.Quiz -> QuizScreen(model)
        Screen.Result -> ResultScreen(model)
    }

    model.message?.let { message ->
        AlertDialog(
            onDismissRequest = model::dismissMessage,
            confirmButton = { TextButton(onClick = model::dismissMessage) { Text("Tuşunarli") } },
            title = { Text(message.title) },
            text = { Text(message.text, modifier = Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}
