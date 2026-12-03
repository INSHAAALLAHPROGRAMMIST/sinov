package uz.sinov.ilova.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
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
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Vaqt faqat ekran oldinda va tasdiq oynasi yopiq paytda ketadi
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, confirmLeave) {
        if (confirmLeave) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var last = SystemClock.elapsedRealtime()
            try {
                while (true) {
                    delay(200)
                    val now = SystemClock.elapsedRealtime()
                    model.tick(now - last)
                    last = now
                }
            } finally {
                model.saveProgress()
            }
        }
    }

    // Ketma-ket ikki bosiş keyingi savolga ham javob bölib ketmasin
    var ready by remember(session.index) { mutableStateOf(false) }
    LaunchedEffect(session.index) {
        delay(400)
        ready = true
    }

    // Har savol yuqoridan boşlanadi
    val scroll = remember(session.index) { ScrollState(0) }

    Page("${session.index + 1} / ${session.items.size}", onBack = { confirmLeave = true }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LinearProgressIndicator(
                progress = { (session.index + 1f) / session.items.size },
                modifier = Modifier.fillMaxWidth(),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )

            val chosen = session.answers[session.index]
            if (session.answered) {
                val (verdict, color) = when (chosen) {
                    null -> "⏱ Vaqt tugadi" to wrongStrong()
                    item.question.correct -> "✓ Töğri" to rightStrong()
                    else -> "✗ Xato" to wrongStrong()
                }
                Text(
                    verdict,
                    color = color,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            } else if (session.secondsPerQuestion > 0) {
                val left = ((session.questionMillisLeft + 999) / 1000).toInt()
                Text("Vaqt: ${clock(left)}", style = MaterialTheme.typography.titleLarge)
            }

            Text(
                item.question.text,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )

            for (option in item.options) {
                val right = session.answered && option == item.question.correct
                val wrong = session.answered && !right && option == chosen
                val state = when {
                    right -> "Töğri javob"
                    wrong -> "Siz tanlagan xato javob"
                    else -> ""
                }
                Surface(
                    onClick = { if (ready) model.answer(option) },
                    color = when {
                        right -> rightColor()
                        wrong -> wrongColor()
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = when {
                        right -> BorderStroke(3.dp, rightStrong())
                        wrong -> BorderStroke(3.dp, wrongStrong())
                        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
                ) {
                    // Rangni ajrata olmaydiganlar uçun belgi ham qöyiladi
                    val mark = when {
                        right -> "✓  "
                        wrong -> "✗  "
                        else -> ""
                    }
                    Text(
                        mark + option,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (right || wrong) FontWeight.Bold else null,
                    )
                }
            }

            if (session.answered) {
                if (item.question.note.isNotBlank()) Text(item.question.note)
                Button(onClick = { if (ready) model.next() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (session.index == session.items.lastIndex) "Natijani köriş" else "Keyingisi")
                }
            }
        }
    }

    if (confirmLeave) {
        val keeps = !session.mistakeRound && session.answers.isNotEmpty()
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("Imtihon töxtatildi") },
            text = {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "Javob berilgan: ${session.answeredCount}/${session.items.size}. " +
                            if (keeps) "Saqlab çiqsangiz, keyin davom ettirasiz." else "Vaqt hozir ketmayapti.",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { confirmLeave = false }) { Text("Davom etiş") }
                    if (session.answers.isNotEmpty()) {
                        TextButton(onClick = {
                            confirmLeave = false
                            model.finishEarly()
                        }) { Text("Yakunlab, natijani köriş") }
                    }
                    TextButton(onClick = model::leaveQuiz) { Text(if (keeps) "Saqlab çiqiş" else "Çiqiş") }
                }
            },
            confirmButton = {},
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
                        "${session.answeredCount} ta savoldan ${session.correctCount} tasi töğri, " +
                            "${mistakes.size} tasi xato",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (session.unansweredCount > 0) {
                        Text("${session.unansweredCount} ta savolga javob berilmadi, ular hisobga olinmadi.")
                    }
                    Text("Sarflangan vaqt: ${clock(session.totalSeconds)}")
                    if (mistakes.isNotEmpty()) {
                        Button(
                            onClick = {
                                model.startMistakes(session.setId, mistakes.map { session.items[it].question })
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Xatolar ustida işlaş (${mistakes.size})") }
                    }
                    // Tugallanmagan imtihon bölsa, uni bilmasdan öçirib yubormaslik uçun
                    if (model.saved[session.setId] == null) {
                        OutlinedButton(
                            onClick = { model.startQuiz(session.setId) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Testni qayta işlaş") }
                    }
                    OutlinedButton(onClick = model::leaveQuiz, modifier = Modifier.fillMaxWidth()) {
                        Text("Test sahifasiga qaytiş")
                    }
                }
            }
            items(mistakes) { index ->
                val question = session.items[index].question
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(question.text, style = MaterialTheme.typography.titleMedium)
                        Text(
                            session.answers[index]?.let { "✗ Sizning javobingiz: $it" }
                                ?: "✗ Javob berilmadi (vaqt tugadi)",
                            color = wrongStrong(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "✓ Töğri javob: ${question.correct}",
                            color = rightStrong(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (question.note.isNotBlank()) {
                            Text(question.note, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}
