package uz.sinov.ilova.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.AppViewModel
import uz.sinov.ilova.Screen

@Composable
fun HomeScreen(model: AppViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importFile(uri)
    }
    var naming by rememberSaveable { mutableStateOf(false) }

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
}

@Composable
fun PasteScreen(model: AppViewModel) {
    var title by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    fun leave() {
        if (text.isBlank()) {
            model.back()
        } else {
            confirmLeave = true
        }
    }
    BackHandler { leave() }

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
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Test nomi") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Savollar") },
                supportingText = {
                    Text(
                        "Har birini alohida qatorga yozing: savol # bilan, töğri javob + bilan, " +
                            "xato variant - bilan, izoh = bilan. Word yoki Excel'dan nusxalangan " +
                            "jadval ham böladi.\n\n# 2 + 2 neçaga teng?\n- 3\n+ 4\n- 5",
                    )
                },
                minLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { model.importText(title, text) },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Qöşiş") }
        }
    }

    if (confirmLeave) {
        Confirm(
            title = "Matn saqlanmasinmi?",
            text = "Yozganlaringiz yöqoladi.",
            confirm = "Çiqiş",
            onConfirm = model::back,
            onDismiss = { confirmLeave = false },
        )
    }
}
