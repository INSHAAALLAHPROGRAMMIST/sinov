package uz.sinov.ilova.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.Screen
import uz.sinov.ilova.data.Parsers
import uz.sinov.ilova.data.Question

private enum class Dialog { NONE, RENAME, DELETE }

@Composable
fun DetailScreen(model: AppViewModel, setId: String) {
    val set = model.set(setId) ?: return
    val settings = set.settings
    val context = LocalContext.current
    var dialog by rememberSaveable { mutableStateOf(Dialog.NONE) }
    val withoutOptions = set.questions.count { it.wrong.isEmpty() }

    Page(set.title, onBack = model::back) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Savollar soni", style = MaterialTheme.typography.titleSmall)
                    Choices(
                        values = listOf(10, 20, 30, 50).filter { it < set.questions.size } + 0,
                        selected = if (settings.count >= set.questions.size) 0 else settings.count,
                        label = { if (it == 0) "Hammasi (${set.questions.size})" else "$it" },
                        onSelect = { model.updateSettings(setId, settings.copy(count = it)) },
                    )
                    Text("Har savolga vaqt", style = MaterialTheme.typography.titleSmall)
                    Choices(
                        values = listOf(0, 10, 20, 30, 60),
                        selected = settings.seconds,
                        label = { if (it == 0) "Çeklovsiz" else "$it s" },
                        onSelect = { model.updateSettings(setId, settings.copy(seconds = it)) },
                    )
                    Toggle("Savollarni aralaştiriş", settings.shuffleQuestions) {
                        model.updateSettings(setId, settings.copy(shuffleQuestions = it))
                    }
                    Toggle("Javobni darrov körsatiş", settings.showAnswers) {
                        model.updateSettings(setId, settings.copy(showAnswers = it))
                    }
                    if (withoutOptions > 0) {
                        Text(
                            "$withoutOptions ta savolda variant yöq: ular boşqa javoblardan avtomatik " +
                                "olinadi va har doim ham sifatli çiqmaydi.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(
                        onClick = { model.startQuiz(setId) },
                        enabled = set.questions.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Boşlaş") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { model.open(Screen.Edit(setId, -1)) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Savol qöşiş") }
                        OutlinedButton(
                            onClick = { model.shareIntent(setId)?.let { context.startActivity(it) } },
                            enabled = set.questions.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) { Text("Yuboriş") }
                    }
                    Row {
                        TextButton(onClick = { dialog = Dialog.RENAME }) { Text("Nomini özgartiriş") }
                        TextButton(onClick = { dialog = Dialog.DELETE }) {
                            Text("Testni öçiriş", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    HorizontalDivider()
                }
            }
            itemsIndexed(set.questions) { index, question ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { model.open(Screen.Edit(setId, index)) }
                        .padding(vertical = 6.dp),
                ) {
                    Text("${index + 1}. ${question.text}")
                    Text(question.correct, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    when (dialog) {
        Dialog.NONE -> Unit
        Dialog.RENAME -> {
            var title by remember { mutableStateOf(set.title) }
            AlertDialog(
                onDismissRequest = { dialog = Dialog.NONE },
                title = { Text("Test nomi") },
                text = { OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        model.rename(setId, title)
                        dialog = Dialog.NONE
                    }) { Text("Saqlaş") }
                },
                dismissButton = { TextButton(onClick = { dialog = Dialog.NONE }) { Text("Bekor qiliş") } },
            )
        }
        Dialog.DELETE -> AlertDialog(
            onDismissRequest = { dialog = Dialog.NONE },
            title = { Text("Test öçirilsinmi?") },
            text = { Text("\"${set.title}\" va undagi ${set.questions.size} ta savol qaytarib bölmaydigan qilib öçiriladi.") },
            confirmButton = { TextButton(onClick = { model.deleteSet(setId) }) { Text("Öçiriş") } },
            dismissButton = { TextButton(onClick = { dialog = Dialog.NONE }) { Text("Bekor qiliş") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun Choices(values: List<Int>, selected: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (value in values) {
            FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label(value)) })
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun EditScreen(model: AppViewModel, setId: String, index: Int) {
    val set = model.set(setId) ?: return
    val original = set.questions.getOrNull(index)
    var text by rememberSaveable { mutableStateOf(original?.text.orEmpty()) }
    var correct by rememberSaveable { mutableStateOf(original?.correct.orEmpty()) }
    var wrong1 by rememberSaveable { mutableStateOf(original?.wrong?.getOrNull(0).orEmpty()) }
    var wrong2 by rememberSaveable { mutableStateOf(original?.wrong?.getOrNull(1).orEmpty()) }
    var wrong3 by rememberSaveable { mutableStateOf(original?.wrong?.getOrNull(2).orEmpty()) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }

    Page(if (original == null) "Yangi savol" else "${index + 1}-savol", onBack = model::back) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Field("Savol", text) { text = it }
            Field("Töğri javob", correct) { correct = it }
            Field("1-xato variant", wrong1) { wrong1 = it }
            Field("2-xato variant", wrong2) { wrong2 = it }
            Field("3-xato variant", wrong3) { wrong3 = it }
            Field("Izoh (majburiy emas)", note) { note = it }
            Button(
                onClick = {
                    // Uçtadan ortiq variant bölsa, qolganlari yöqolmaydi
                    val extra = original?.wrong?.drop(3).orEmpty()
                    val answer = Parsers.clean(correct)
                    model.saveQuestion(
                        setId,
                        index,
                        Question(
                            text = Parsers.clean(text),
                            correct = answer,
                            wrong = Parsers.distinctWrong(answer, listOf(wrong1, wrong2, wrong3) + extra),
                            note = Parsers.clean(note),
                        ),
                    )
                },
                enabled = text.isNotBlank() && correct.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Saqlaş") }
            if (original != null) {
                TextButton(onClick = { model.deleteQuestion(setId, index) }) {
                    Text("Savolni öçiriş", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
    )
}
