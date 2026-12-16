package uz.sinov.ilova.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.quiz.Grading
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ResultScreen(model: AppViewModel) {
    val session = model.session ?: return
    val set = model.set(session.setId)
    val mistakes = session.mistakes
    val mark = Grading.mark(session.percent, set?.settings?.scale ?: 0)
    val topics = session.byTopic()
    val context = LocalContext.current

    val summary = "${session.scoredCount} ta savoldan ${session.correctCount} tasi töğri, ${mistakes.size} tasi xato"
    fun share() {
        val text = buildString {
            append(set?.title ?: "Test").append('\n')
            append("Natija: ${session.percent}%")
            if (mark != null) append(", baho: $mark")
            append('\n').append(summary).append('\n')
            append("Sarflangan vaqt: ${clock(session.totalSeconds)}\n")
            append(if (session.showAnswers) "Rejim: mashq" else "Rejim: imtihon")
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        runCatching { context.startActivity(Intent.createChooser(send, "Natijani yuboriş")) }
    }

    Page("Natija", onBack = model::leaveQuiz) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${session.percent}%", style = MaterialTheme.typography.displayLarge)
                    if (mark != null) Text("Baho: $mark", style = MaterialTheme.typography.headlineSmall)
                    Text(summary, style = MaterialTheme.typography.titleMedium)
                    if (session.limitSeconds > 0 && session.secondsLeft == 0) Text("Umumiy vaqt tugadi.")
                    if (session.unansweredCount > 0) {
                        val fate = if (session.showAnswers) "ular hisobga olinmadi" else "ular xato hisoblandi"
                        Text("${session.unansweredCount} ta savolga javob berilmadi, $fate.")
                    }
                    Text("Sarflangan vaqt: ${clock(session.totalSeconds)}")
                    if (topics.isNotEmpty()) {
                        Text("Mavzular böyiça", style = MaterialTheme.typography.titleSmall)
                        for ((topic, score) in topics) Text("$topic: ${score.first}/${score.second}")
                    }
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
                    ButtonPair(
                        first = "Natijani yuboriş",
                        onFirst = ::share,
                        second = "Test sahifasiga qaytiş",
                        onSecond = model::leaveQuiz,
                    )
                }
            }
            items(mistakes) { index ->
                val question = session.items[index].question
                val answer = session.answers[index]
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(question.text, style = MaterialTheme.typography.titleMedium)
                        Text(
                            when {
                                answer != null -> "✗ Sizning javobingiz: ${question.describe(answer)}"
                                index in session.answers -> "✗ Javob berilmadi (vaqt tugadi)"
                                else -> "✗ Javob berilmadi"
                            },
                            color = wrongStrong(),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            "✓ Töğri javob: ${question.answerText}",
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

/** Testning urinişlar tarixi va eng köp xato qilingan savollari. */
@Composable
fun StatsScreen(model: AppViewModel, setId: String) {
    val set = model.set(setId) ?: return
    val dates = SimpleDateFormat("d.MM.yyyy HH:mm", Locale.ROOT)
    val hardest = set.questions
        .mapNotNull { q -> set.stats[q.key]?.takeIf { it.wrong > 0 }?.let { q to it } }
        .sortedByDescending { (_, stat) -> stat.wrong * 1000 / stat.asked.coerceAtLeast(1) }
        .take(10)
    val topics = set.questions
        .filter { it.topic.isNotEmpty() }
        .groupBy { it.topic }
        .mapValues { (_, list) ->
            val stats = list.mapNotNull { set.stats[it.key] }
            stats.sumOf { it.asked - it.wrong } to stats.sumOf { it.asked }
        }
        .filterValues { it.second > 0 }

    Page("Natijalar tarixi", onBack = model::back) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Text(set.title, style = MaterialTheme.typography.titleMedium) }
            items(set.history.asReversed()) { r ->
                val date = if (r.at > 0) dates.format(Date(r.at)) else "Sana nomalum"
                val mode = if (r.exam) "imtihon" else "mashq"
                Column {
                    Text("${r.percent}%  ·  ${r.correct}/${r.total}  ·  ${clock(r.seconds)}")
                    Text("$date  ·  $mode", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
            if (topics.isNotEmpty()) {
                item { Text("Mavzular böyiça töğri javoblar", style = MaterialTheme.typography.titleSmall) }
                items(topics.entries.toList()) { (topic, score) ->
                    Text("$topic: ${score.first * 100 / score.second}%")
                }
            }
            if (hardest.isNotEmpty()) {
                item { Text("Eng köp xato qilingan savollar", style = MaterialTheme.typography.titleSmall) }
                items(hardest) { (question, stat) ->
                    Column {
                        Text(question.text)
                        Text("${stat.asked} martadan ${stat.wrong} marta xato", color = wrongStrong())
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
