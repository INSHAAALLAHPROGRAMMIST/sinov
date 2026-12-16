package uz.sinov.ilova.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.Screen
import uz.sinov.ilova.data.LEVELS
import uz.sinov.ilova.data.SCALES
import uz.sinov.ilova.data.Type
import uz.sinov.ilova.quiz.QuizBuilder

private enum class Dialog { NONE, RENAME, DELETE, RESTART }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(model: AppViewModel, setId: String) {
    val set = model.set(setId) ?: return
    val settings = set.settings
    val unfinished = model.saved[setId]
    val weak = set.weakQuestions.size
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf(Dialog.NONE) }
    val withoutOptions = set.questions.count { it.type == Type.SINGLE && it.wrong.isEmpty() }
    val topics = set.topics
    val levels = set.questions.map { it.level }.filter { it > 0 }.distinct().sorted()
    val available = QuizBuilder.filter(set.questions, settings).size
    val exam = !settings.showAnswers

    // Boşlaş tugmasi doim körinib turadi: sozlamalar kiçik ekranga sig'maydi
    val start: @Composable () -> Unit = {
        Surface(tonalElevation = 3.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (unfinished != null) {
                    OutlinedButton(onClick = { dialog = Dialog.RESTART }, modifier = Modifier.weight(1f)) {
                        Text("Yangidan", textAlign = TextAlign.Center)
                    }
                    Button(onClick = { model.resume(setId) }, modifier = Modifier.weight(1.4f)) {
                        Text(
                            "Davom etiş (${unfinished.answeredCount}/${unfinished.items.size})",
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    Button(
                        onClick = { model.startQuiz(setId) },
                        enabled = available > 0,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Boşlaş") }
                }
            }
        }
    }

    Page(set.title, onBack = model::back, bottomBar = start) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choices(
                        values = listOf(true, false),
                        selected = settings.showAnswers,
                        label = { if (it) "Mashq" else "Imtihon" },
                        onSelect = { model.updateSettings(setId, settings.copy(showAnswers = it)) },
                    )
                    Text(
                        if (exam) {
                            "Natija oxirida körinadi, javobni özgartiriş mumkin."
                        } else {
                            "Har javobdan keyin töğrisi va izoh körsatiladi."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (topics.isNotEmpty()) {
                        Text("Mavzular", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.topics.isEmpty(),
                                onClick = { model.updateSettings(setId, settings.copy(topics = emptyList())) },
                                label = { Text("Hammasi") },
                            )
                            for (topic in topics) {
                                val on = topic in settings.topics
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        val next = if (on) settings.topics - topic else settings.topics + topic
                                        model.updateSettings(setId, settings.copy(topics = next))
                                    },
                                    label = { Text(topic) },
                                )
                            }
                        }
                    }
                    if (levels.isNotEmpty()) {
                        Text("Qiyinlik", style = MaterialTheme.typography.titleSmall)
                        Choices(
                            values = listOf(0) + levels,
                            selected = settings.level,
                            label = { if (it == 0) "Hammasi" else LEVELS[it] },
                            onSelect = { model.updateSettings(setId, settings.copy(level = it)) },
                        )
                    }
                    val counts = listOf(10, 20, 30, 50).filter { it < available } + 0
                    Text("Savollar soni (mos keladigani $available)", style = MaterialTheme.typography.titleSmall)
                    // Tanlov bitta bölsa, tugma körsatilmaydi
                    if (counts.size > 1) {
                        Choices(
                            values = counts,
                            selected = if (settings.count >= available) 0 else settings.count,
                            label = { if (it == 0) "Hammasi" else "$it" },
                            onSelect = { model.updateSettings(setId, settings.copy(count = it)) },
                        )
                    }
                    Text("Umumiy vaqt, daqiqa", style = MaterialTheme.typography.titleSmall)
                    Choices(
                        values = listOf(0, 10, 20, 30, 45, 60, 90),
                        selected = settings.minutes,
                        label = { if (it == 0) "Yöq" else "$it" },
                        onSelect = { model.updateSettings(setId, settings.copy(minutes = it)) },
                    )
                    Text("Har savolga vaqt, soniya", style = MaterialTheme.typography.titleSmall)
                    Choices(
                        values = listOf(0, 10, 20, 30, 60),
                        selected = settings.seconds,
                        label = { if (it == 0) "Yöq" else "$it" },
                        onSelect = { model.updateSettings(setId, settings.copy(seconds = it)) },
                    )
                    Text("Baholaş (5, 4, 3 uçun eng kam foiz)", style = MaterialTheme.typography.titleSmall)
                    Choices(
                        values = SCALES.indices.toList(),
                        selected = settings.scale,
                        label = { i -> SCALES[i]?.let { (a, b, c) -> "$a/$b/$c" } ?: "Bahosiz" },
                        onSelect = { model.updateSettings(setId, settings.copy(scale = it)) },
                    )
                    Toggle("Savollarni aralaştiriş", settings.shuffleQuestions) {
                        model.updateSettings(setId, settings.copy(shuffleQuestions = it))
                    }
                    if (exam) {
                        Toggle("Ekran rasmini taqiqlaş", settings.secure) {
                            model.updateSettings(setId, settings.copy(secure = it))
                        }
                    }
                    if (withoutOptions > 0) {
                        Text(
                            "$withoutOptions ta savolda xato variant yozilmagan. Ular boşqa savollarning " +
                                "javoblaridan tanlanadi, şuning uçun ba'zan mantiqsiz çiqişi mumkin.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (weak > 0) {
                        OutlinedButton(onClick = { model.startMistakes(setId) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Xatolar ustida işlaş ($weak)")
                        }
                    }
                    ButtonPair(
                        first = "Savol qöşiş",
                        onFirst = { model.open(Screen.Edit(setId, -1)) },
                        second = "Fayl qilib yuboriş",
                        onSecond = { model.shareIntent(setId)?.let { context.startActivity(it) } },
                    )
                    ButtonPair(
                        first = "Natijalar tarixi",
                        onFirst = { model.open(Screen.Stats(setId)) },
                        second = "PDF qilib yuboriş",
                        onSecond = { model.printPdf(setId) },
                        enabled = set.questions.isNotEmpty(),
                    )
                    FlowRow {
                        TextButton(onClick = { dialog = Dialog.RENAME }) { Text("Nomini özgartiriş") }
                        TextButton(onClick = { dialog = Dialog.DELETE }) {
                            Text("Testni öçiriş", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                    if (set.questions.isEmpty()) {
                        Text("Hali savol yöq. \"Savol qöşiş\" tugmasi bilan boşlang.")
                    }
                }
            }
            itemsIndexed(set.questions) { index, question ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { model.open(Screen.Edit(setId, index)) }
                        .padding(vertical = 10.dp),
                ) {
                    Text("${index + 1}. ${question.text}")
                    Text(question.answerText, color = MaterialTheme.colorScheme.primary)
                    val tags = listOfNotNull(
                        question.type.takeIf { it != Type.SINGLE }?.label,
                        question.topic.ifEmpty { null },
                        LEVELS[question.level].takeIf { question.level > 0 },
                    )
                    if (tags.isNotEmpty()) {
                        Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
                HorizontalDivider()
            }
        }
    }

    val close = { dialog = Dialog.NONE }
    when (dialog) {
        Dialog.NONE -> Unit
        Dialog.RENAME -> {
            var title by remember { mutableStateOf(set.title) }
            AlertDialog(
                onDismissRequest = close,
                title = { Text("Test nomi") },
                text = { OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        model.rename(setId, title)
                        close()
                    }) { Text("Saqlaş") }
                },
                dismissButton = { TextButton(onClick = close) { Text("Bekor qiliş") } },
            )
        }
        Dialog.DELETE -> Confirm(
            title = "Test öçirilsinmi?",
            text = "\"${set.title}\" va undagi ${set.questions.size} ta savol butunlay öçiriladi. " +
                "Buni ortga qaytarib bölmaydi.",
            confirm = "Öçiriş",
            onConfirm = { model.deleteSet(setId) },
            onDismiss = close,
        )
        Dialog.RESTART -> Confirm(
            title = "Yangidan boşlansinmi?",
            text = "Tugallanmagan imtihondagi javoblar öçadi.",
            confirm = "Boşlaş",
            onConfirm = {
                close()
                model.startQuiz(setId)
            },
            onDismiss = close,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choices(values: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in values) {
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label(value)) })
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null, modifier = Modifier.padding(vertical = 8.dp))
    }
}
