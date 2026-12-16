package uz.sinov.ilova.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.Screen
import uz.sinov.ilova.data.Parsers

@Composable
fun HomeScreen(model: AppViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importFile(uri)
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    var combining by rememberSaveable { mutableStateOf(false) }

    Page("Testlar") { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Hamma fayl turi: Telegram'dan kelgan hujjatlar turi köpinça nomalum boladi
                    Button(
                        onClick = { picker.launch(arrayOf("*/*")) },
                        enabled = !model.loading,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Fayldan qöşiş (Word, Excel)") }
                    ButtonPair(
                        first = "Matn joylaş",
                        onFirst = { model.open(Screen.Paste) },
                        second = "Qölda kiritiş",
                        onSecond = { naming = true },
                        enabled = !model.loading,
                    )
                    if (model.sets.size > 1) {
                        OutlinedButton(onClick = { combining = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Testlarni birlaştiriş")
                        }
                    }
                    if (model.loading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(Modifier.size(24.dp))
                            Text("Fayl öqilyapti…")
                        }
                    }
                }
            }
            if (model.sets.isEmpty()) {
                item {
                    Text(
                        "Hali test yöq.\n\nWord yoki Excel jadvalida 1-ustun savol, " +
                            "2-ustun töğri javob, keyingi ustunlar xato variantlar bölsin.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(model.sets, key = { it.id }) { set ->
                Card(modifier = Modifier.fillMaxWidth().clickable { model.open(Screen.Detail(set.id)) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(set.title, style = MaterialTheme.typography.titleMedium)
                        val last = set.last?.let { " · oxirgi natija ${it.correct}/${it.total}" }.orEmpty()
                        Text("${set.questions.size} ta savol$last", style = MaterialTheme.typography.bodyMedium)
                        model.saved[set.id]?.let {
                            Text(
                                "Tugallanmagan: ${it.answeredCount}/${it.items.size}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }

    if (naming) {
        var title by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Yangi test") },
            text = {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Test nomi") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        naming = false
                        model.newEmptySet(title)
                    },
                    enabled = title.isNotBlank(),
                ) { Text("Davom etiş") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Bekor qiliş") } },
        )
    }

    if (combining) {
        var title by rememberSaveable { mutableStateOf("Umumiy test") }
        var chosen by remember { mutableStateOf(emptySet<String>()) }
        AlertDialog(
            onDismissRequest = { combining = false },
            title = { Text("Testlarni birlaştiriş") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Savollar nusxalanadi, asl testlar qoladi.")
                    for (set in model.sets) {
                        val on = set.id in chosen
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().toggleable(value = on, role = Role.Checkbox) {
                                chosen = if (it) chosen + set.id else chosen - set.id
                            },
                        ) {
                            Checkbox(checked = on, onCheckedChange = null, modifier = Modifier.padding(8.dp))
                            Text("${set.title} (${set.questions.size})")
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Yangi test nomi") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        combining = false
                        model.combine(model.sets.map { it.id }.filter { it in chosen }, title)
                    },
                    enabled = chosen.size > 1,
                ) { Text("Birlaştiriş") }
            },
            dismissButton = { TextButton(onClick = { combining = false }) { Text("Bekor qiliş") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PasteScreen(model: AppViewModel) {
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmAdd by rememberSaveable { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue(model.pasteText)) }
    // Matn tugma yoki boşqa ilovadan özgargan bölsa, maydon ham yangilanadi
    if (field.text != model.pasteText) {
        field = TextFieldValue(model.pasteText, TextRange(minOf(field.selection.end, model.pasteText.length)))
    }
    val preview = remember(model.pasteText) { Parsers.fromText(model.pasteText) }
    val marked = remember(model.pasteText) { Parsers.mark(model.pasteText) }

    fun discard() {
        model.clearPaste()
        model.back()
    }
    fun leave() {
        if (model.pasteText.isBlank()) discard() else confirmLeave = true
    }
    BackHandler { leave() }

    fun prefix(sign: String) {
        val (text, cursor) =
            Parsers.prefixLines(field.text, field.selection.min, field.selection.max, sign)
        field = TextFieldValue(text, TextRange(cursor))
        model.pasteText = text
    }

    Page("Matn joylaş", onBack = { leave() }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (model.sets.isNotEmpty()) {
                Text("Qayerga qöşilsin", style = MaterialTheme.typography.titleSmall)
                // Bitta qator: testlar köpaysa ham matn maydoni pastga surilib ketmaydi
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = model.pasteTarget == null,
                        onClick = { model.pasteTarget = null },
                        label = { Text("Yangi test") },
                    )
                    for (set in model.sets) {
                        FilterChip(
                            selected = model.pasteTarget == set.id,
                            onClick = { model.pasteTarget = set.id },
                            label = { Text(set.title) },
                        )
                    }
                }
            }
            if (model.pasteTarget == null) {
                OutlinedTextField(
                    value = model.pasteTitle,
                    onValueChange = { model.pasteTitle = it },
                    label = { Text("Test nomi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (marked != model.pasteText) {
                OutlinedButton(onClick = { model.pasteText = marked }, modifier = Modifier.fillMaxWidth()) {
                    Text("Raqamli testni belgilaş (1. … A) …)")
                }
            }
            if (model.pasteText.isNotBlank()) {
                Text("Kursor turgan qatorni belgilaş:", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((sign, label) in listOf("#" to "# savol", "+" to "+ töğri", "-" to "- xato")) {
                        OutlinedButton(onClick = { prefix(sign) }) { Text(label) }
                    }
                }
            }
            OutlinedTextField(
                value = field,
                onValueChange = {
                    field = it
                    model.pasteText = it.text
                },
                label = { Text("Savollar") },
                supportingText = {
                    Text(
                        "Har birini alohida qatorga yozing: savol # bilan, töğri javob + bilan, " +
                            "xato variant - bilan, izoh = bilan. Bir neça + — bir neça javob, " +
                            "> yozma javob, ^ tartib, ~ çap | öng, @ mavzu, ! qiyin. Word yoki Excel'dan " +
                            "nusxalangan jadval ham böladi.\n\n# 2 + 2 neçaga teng?\n- 3\n+ 4\n- 5",
                    )
                },
                minLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            if (model.pasteText.isNotBlank()) {
                val problems = if (preview.skipped.isNotEmpty()) ", muammoli: ${preview.skipped.size}" else ""
                Text("Tayyor savollar: ${preview.questions.size}$problems")
                preview.skipped.take(3).forEach {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(
                onClick = {
                    // Bir qismi tayyor bölmasa, u matn bilan birga yöqolişidan oldin sörab olinadi
                    if (preview.questions.isNotEmpty() && preview.skipped.isNotEmpty()) {
                        confirmAdd = true
                    } else {
                        model.importPaste()
                    }
                },
                enabled = model.pasteText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Qöşiş") }
        }
    }

    if (confirmLeave) {
        Confirm(
            title = "Matn saqlanmasinmi?",
            text = "Yozganlaringiz yöqoladi.",
            confirm = "Çiqiş",
            onConfirm = ::discard,
            onDismiss = { confirmLeave = false },
        )
    }
    if (confirmAdd) {
        Confirm(
            title = "Faqat tayyor savollar qöşilsinmi?",
            text = "Tayyor: ${preview.questions.size}. Muammoli ${preview.skipped.size} tasi qöşilmaydi " +
                "va matn bilan birga öçadi.",
            confirm = "Qöşiş",
            onConfirm = {
                confirmAdd = false
                model.importPaste()
            },
            onDismiss = { confirmAdd = false },
        )
    }
}
