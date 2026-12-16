package uz.sinov.ilova

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import uz.sinov.ilova.ui.DetailScreen
import uz.sinov.ilova.ui.EditScreen
import uz.sinov.ilova.ui.HomeScreen
import uz.sinov.ilova.ui.PasteScreen
import uz.sinov.ilova.ui.QuizScreen
import uz.sinov.ilova.ui.ResultScreen
import uz.sinov.ilova.ui.SinovTheme
import uz.sinov.ilova.ui.StatsScreen

class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // "Söngi ilovalar"dan qayta oçilganda eski ulaşilgan matn ikkinçi marta qöşilmasin
        val fromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromHistory) receive(intent)
        setContent { SinovTheme { App(model) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        receive(intent)
    }

    private fun receive(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
        model.receive(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(), uri)
    }
}

@Composable
private fun App(model: AppViewModel) {
    val screen = model.screen
    // Imtihon, tahrir va matn ekranlarining öz "orqaga" işlovçisi bor (tasdiq söraydi)
    BackHandler(enabled = screen != Screen.Home && screen != Screen.Quiz) { model.back() }

    when (screen) {
        Screen.Home -> HomeScreen(model)
        Screen.Paste -> PasteScreen(model)
        is Screen.Detail -> DetailScreen(model, screen.setId)
        is Screen.Stats -> StatsScreen(model, screen.setId)
        is Screen.Edit -> EditScreen(model, screen.setId, screen.index)
        Screen.Quiz -> QuizScreen(model)
        Screen.Result -> ResultScreen(model)
    }

    val context = LocalContext.current
    LaunchedEffect(model.outgoing) {
        model.outgoing?.let {
            runCatching { context.startActivity(it) }
            model.outgoing = null
        }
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
