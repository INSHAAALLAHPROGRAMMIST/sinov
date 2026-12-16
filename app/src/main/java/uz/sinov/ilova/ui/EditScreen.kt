package uz.sinov.ilova.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.data.LEVELS
import uz.sinov.ilova.data.Parsers
import uz.sinov.ilova.data.Type

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(model: AppViewModel, setId: String, index: Int) {
    val set = model.set(setId) ?: return
    val original = set.questions.getOrNull(index)
    val initialAnswers = when {
        original == null -> ""
        original.type == Type.MATCH ->
            original.corrects.zip(original.matches).joinToString("\n") { (l, r) -> "$l | $r" }
        else -> original.corrects.joinToString("\n")
    }
    val initialType = original?.type ?: Type.SINGLE
    val initial = listOf(
        original?.text.orEmpty(),
        initialAnswers,
        original?.wrong?.joinToString("\n").orEmpty(),
        original?.note.orEmpty(),
        // Yangi savol oldingisining mavzusini oladi: ketma-ket kiritişda qayta yozilmasin
        original?.topic ?: set.questions.lastOrNull()?.topic.orEmpty(),
    )
    var type by rememberSaveable { mutableStateOf(initialType) }
    var level by rememberSaveable { mutableIntStateOf(original?.level ?: 0) }
    var text by rememberSaveable { mutableStateOf(initial[0]) }
    var answers by rememberSaveable { mutableStateOf(initial[1]) }
    var wrong by rememberSaveable { mutableStateOf(initial[2]) }
    var note by rememberSaveable { mutableStateOf(initial[3]) }
    var topic by rememberSaveable { mutableStateOf(initial[4]) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    fun leave() {
        val unchanged = listOf(text, answers, wrong, note, topic) == initial &&
            type == initialType && level == (original?.level ?: 0)
        if (unchanged) model.back() else confirmLeave = true
    }
    BackHandler { leave() }

    val (built, problem) = Parsers.build(
        type = type,
        text = text,
        // Bitta javobli savolda qator sindirilgan bölsa ham bitta javob
        answers = if (type == Type.SINGLE) listOf(answers) else answers.split('\n'),
        wrong = wrong.split('\n'),
        note = note,
        topic = topic,
        level = level,
    )

    Page(if (original == null) "Yangi savol" else "${index + 1}-savol", onBack = { leave() }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in Type.entries) {
                    FilterChip(selected = type == option, onClick = { type = option }, label = { Text(option.label) })
                }
            }
            Field("Savol", text) { text = it }
            when (type) {
                Type.SINGLE -> Field("Töğri javob", answers) { answers = it }
                Type.MULTI -> Field("Töğri javoblar (har qatorga bittadan)", answers, 3) { answers = it }
                Type.TEXT -> Field("Qabul qilinadigan javoblar (har qatorga bittadan)", answers, 2) { answers = it }
                Type.ORDER -> Field("Elementlar töğri tartibda (har qatorga bittadan)", answers, 4) { answers = it }
                Type.MATCH -> Field("Juftliklar: çap | öng (har qatorga bittadan)", answers, 4) { answers = it }
            }
            when (type) {
                Type.SINGLE, Type.MULTI -> Field("Xato variantlar (har qatorga bittadan)", wrong, 3) { wrong = it }
                Type.MATCH -> Field("Ortiqça öng variantlar (majburiy emas)", wrong) { wrong = it }
                Type.TEXT, Type.ORDER -> Unit
            }
            Field("Mavzu (majburiy emas)", topic) { topic = it }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LEVELS.forEachIndexed { i, label ->
                    FilterChip(selected = level == i, onClick = { level = i }, label = { Text(label) })
                }
            }
            Field("Izoh (majburiy emas)", note) { note = it }
            if (built == null && text.isNotBlank() && answers.isNotBlank()) {
                Text(problem.replaceFirstChar { it.uppercaseChar() }, color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = { if (built != null) model.saveQuestion(setId, index, built) },
                enabled = built != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Saqlaş") }
            if (original != null) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text("Savolni öçiriş", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (confirmLeave) {
        Confirm(
            title = "Özgarişlar saqlanmasinmi?",
            text = "Yozganlaringiz yöqoladi.",
            confirm = "Çiqiş",
            onConfirm = model::back,
            onDismiss = { confirmLeave = false },
        )
    }
    if (confirmDelete) {
        Confirm(
            title = "Savol öçirilsinmi?",
            text = original?.text.orEmpty(),
            confirm = "Öçiriş",
            onConfirm = { model.deleteQuestion(setId, index) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun Field(label: String, value: String, lines: Int = 1, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        minLines = lines,
        modifier = Modifier.fillMaxWidth(),
    )
}
