package uz.sinov.ilova.ui

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.data.Type

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuizScreen(model: AppViewModel) {
    val session = model.session ?: return
    val item = session.current
    val question = item.question
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    var showMap by rememberSaveable { mutableStateOf(false) }
    BackHandler { confirmLeave = true }

    // Imtihon paytida ekran öçib qolmasin
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Himoyalangan imtihon: ekran rasmi va yozib oliş taqiqlanadi
    val window = (LocalContext.current as? Activity)?.window
    val secure = !session.showAnswers && model.set(session.setId)?.settings?.secure == true
    DisposableEffect(window, secure) {
        if (secure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    // Vaqt faqat ekran oldinda va çiqiş oynasi yopiq paytda ketadi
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
    val last = session.index == session.items.lastIndex

    Page("${session.index + 1} / ${session.items.size}", onBack = { confirmLeave = true }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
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

            if (session.limitSeconds > 0) {
                Text("Qolgan vaqt: ${clock(session.secondsLeft)}", style = MaterialTheme.typography.titleMedium)
            }
            val chosen = session.answers[session.index]
            if (session.revealed) {
                val correct = session.isCorrect(session.index)
                val (verdict, color) = when {
                    chosen == null -> "⏱ Vaqt tugadi" to wrongStrong()
                    correct -> "✓ Töğri" to rightStrong()
                    else -> "✗ Xato" to wrongStrong()
                }
                Text(
                    verdict,
                    color = color,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                // Variantli savolda töğrisi variantlarning özida belgilanadi
                if (!correct && question.type != Type.SINGLE && question.type != Type.MULTI) {
                    Text("Töğri javob: ${question.answerText}", color = rightStrong())
                }
            } else if (session.secondsPerQuestion > 0) {
                val left = ((session.questionMillisLeft + 999) / 1000).toInt()
                Text("Vaqt: ${clock(left)}", style = MaterialTheme.typography.titleLarge)
            }

            Text(
                question.text,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )

            AnswerArea(session, ready, model::answer)

            if (session.showAnswers) {
                if (session.revealed) {
                    if (question.note.isNotBlank()) Text(question.note)
                    Button(onClick = { if (ready) model.next() }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (last) "Natijani köriş" else "Keyingisi")
                    }
                }
            } else {
                val forward: () -> Unit = {
                    if (ready) {
                        if (last) {
                            confirmFinish = true
                        } else {
                            model.next()
                        }
                    }
                }
                val forwardLabel = if (last) "Yakunlaş" else "Keyingisi"
                if (session.canGoBack && session.index > 0) {
                    ButtonPair("Oldingi", { model.goTo(session.index - 1) }, forwardLabel, forward)
                } else {
                    Button(onClick = forward, modifier = Modifier.fillMaxWidth()) { Text(forwardLabel) }
                }
                if (session.canGoBack) {
                    TextButton(onClick = { showMap = true }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Savollar (${session.answeredCount}/${session.items.size} belgilangan)")
                    }
                }
            }
        }
    }

    if (showMap) {
        AlertDialog(
            onDismissRequest = { showMap = false },
            title = { Text("Savollar") },
            text = {
                FlowRow(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (i in session.items.indices) {
                        // Belgilanganlari tanlangan holda körinadi
                        FilterChip(
                            selected = i in session.answers,
                            onClick = {
                                showMap = false
                                model.goTo(i)
                            },
                            label = { Text(if (i == session.index) "[${i + 1}]" else "${i + 1}") },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showMap = false
                    confirmFinish = true
                }) { Text("Yakunlaş") }
            },
            dismissButton = { TextButton(onClick = { showMap = false }) { Text("Yopiş") } },
        )
    }

    if (confirmFinish) {
        Confirm(
            title = "Test yakunlansinmi?",
            text = if (session.unansweredCount > 0) {
                "${session.unansweredCount} ta savolga javob berilmagan, ular xato hisoblanadi."
            } else {
                "Hamma savolga javob berilgan."
            },
            confirm = "Yakunlaş",
            onConfirm = {
                confirmFinish = false
                model.finishEarly()
            },
            onDismiss = { confirmFinish = false },
        )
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
