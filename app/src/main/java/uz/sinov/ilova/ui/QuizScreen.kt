package uz.sinov.ilova.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uz.sinov.ilova.AppViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizScreen(model: AppViewModel) {
    val session = model.session ?: return
    val item = session.current
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmLeave = true }

    // Imtihon paytida ekran öçib qolmasin
    val view = LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val timed = session.secondsPerQuestion > 0 && !session.answered
    LaunchedEffect(session.index, session.questionStartedAt, timed) {
        while (timed) {
            now = SystemClock.elapsedRealtime()
            if (session.remainingMillis(now) == 0L) {
                model.answer(null)
                break
            }
            delay(200)
        }
    }

    Page("${session.index + 1} / ${session.items.size}", onBack = { confirmLeave = true }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LinearProgressIndicator(
                progress = { (session.index + 1f) / session.items.size },
                modifier = Modifier.fillMaxWidth(),
            )
            if (session.secondsPerQuestion > 0) {
                val left = ((session.remainingMillis(maxOf(now, session.questionStartedAt)) + 999) / 1000).toInt()
                Text(
                    if (session.answered && session.answers[session.index] == null) "Vaqt tugadi" else "Vaqt: ${clock(left)}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(item.question.text, style = MaterialTheme.typography.headlineSmall)

            val chosen = session.answers[session.index]
            for (option in item.options) {
                val color = when {
                    !session.answered -> MaterialTheme.colorScheme.surfaceVariant
                    option == item.question.correct -> rightColor()
                    option == chosen -> wrongColor()
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Surface(
                    onClick = { model.answer(option) },
                    enabled = !session.answered,
                    color = color,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // Rangni ajrata olmaydiganlar uçun belgi ham qöyiladi
                    val mark = when {
                        !session.answered -> ""
                        option == item.question.correct -> "✓ "
                        option == chosen -> "✗ "
                        else -> ""
                    }
                    Text(mark + option, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (session.answered) {
                if (item.question.note.isNotBlank()) Text(item.question.note)
                Button(onClick = model::next, modifier = Modifier.fillMaxWidth()) {
                    Text(if (session.index == session.items.lastIndex) "Natijani köriş" else "Keyingisi")
                }
            }
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Testdan çiqasizmi?") },
            text = { Text("Javoblaringiz saqlanmaydi.") },
            confirmButton = { TextButton(onClick = model::leaveQuiz) { Text("Çiqiş") } },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Davom etiş") } },
        )
    }
}

@Composable
fun ResultScreen(model: AppViewModel) {
    val session = model.session ?: return
    val mistakes = session.mistakes

    Page("Natija", onBack = model::leaveQuiz) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${session.percent}%", style = MaterialTheme.typography.displayLarge)
                    Text(
                        "${session.items.size} ta savoldan ${session.correctCount} tasi töğri, " +
                            "${mistakes.size} tasi xato",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text("Sarflangan vaqt: ${clock(session.totalSeconds)}")
                    if (mistakes.isNotEmpty()) {
                        Button(
                            onClick = {
                                model.startQuiz(session.setId, mistakes.map { session.items[it].question })
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Xatolar ustida işlaş") }
                    }
                    OutlinedButton(
                        onClick = { model.startQuiz(session.setId) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Qaytadan boşlaş") }
                    OutlinedButton(onClick = model::leaveQuiz, modifier = Modifier.fillMaxWidth()) {
                        Text("Testga qaytiş")
                    }
                }
            }
            items(mistakes) { index ->
                val question = session.items[index].question
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(question.text, style = MaterialTheme.typography.titleSmall)
                        Text("✗ Sizning javobingiz: ${session.answers[index] ?: "vaqt tugagan"}")
                        Text("✓ Töğri javob: ${question.correct}")
                        if (question.note.isNotBlank()) Text(question.note)
                    }
                }
            }
        }
    }
}
