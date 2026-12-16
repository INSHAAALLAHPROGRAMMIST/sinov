package uz.sinov.ilova.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uz.sinov.ilova.data.Type
import uz.sinov.ilova.quiz.Session

/**
 * Savol turiga mos javob maydoni. Mashqda javob "Javob beriş" bilan topşiriladi (bitta javobli savolda
 * bosişning özida), imtihonda har özgariş darhol saqlanadi.
 */
@Composable
fun AnswerArea(session: Session, ready: Boolean, onAnswer: (List<String>?) -> Unit) {
    val item = session.current
    val question = item.question
    val chosen = session.answers[session.index]
    val revealed = session.revealed
    val practice = session.showAnswers

    var draft by rememberSaveable(session.index) {
        mutableStateOf(
            ArrayList(
                chosen ?: when (question.type) {
                    Type.SINGLE, Type.MULTI -> emptyList<String>()
                    Type.TEXT -> listOf("")
                    Type.ORDER -> item.options
                    Type.MATCH -> List(question.corrects.size) { "" }
                },
            ),
        )
    }
    fun change(value: List<String>) {
        draft = ArrayList(value)
        if (!practice) onAnswer(value)
    }

    when (question.type) {
        Type.SINGLE -> for (option in item.options) {
            val picked = chosen?.firstOrNull() == option
            val right = revealed && option == question.correct
            Option(
                text = option,
                picked = picked,
                right = right,
                wrong = revealed && !right && picked,
                mark = if (picked) "● " else "",
                onClick = { if (ready) onAnswer(listOf(option)) },
            )
        }

        Type.MULTI -> {
            Text("Bir neça variantni belgilang", style = MaterialTheme.typography.bodyMedium)
            for (option in item.options) {
                val picked = option in draft
                val right = revealed && option in question.corrects
                Option(
                    text = option,
                    picked = picked,
                    right = right,
                    wrong = revealed && !right && picked,
                    mark = if (picked) "☑ " else "☐ ",
                    onClick = { if (ready && !revealed) change(if (picked) draft - option else draft + option) },
                )
            }
        }

        Type.TEXT -> OutlinedTextField(
            value = draft.firstOrNull().orEmpty(),
            onValueChange = { change(listOf(it)) },
            label = { Text("Javobingiz") },
            readOnly = revealed,
            modifier = Modifier.fillMaxWidth(),
        )

        Type.ORDER -> {
            Text("Töğri tartibga keltiring", style = MaterialTheme.typography.bodyMedium)
            draft.forEachIndexed { i, value ->
                fun move(to: Int) = change(draft.toMutableList().also { it.add(to, it.removeAt(i)) })
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}. $value", modifier = Modifier.weight(1f).padding(12.dp))
                        TextButton(
                            onClick = { move(i - 1) },
                            enabled = !revealed && i > 0,
                            modifier = Modifier.semantics { contentDescription = "$value: yuqoriga" },
                        ) { Text("↑") }
                        TextButton(
                            onClick = { move(i + 1) },
                            enabled = !revealed && i < draft.lastIndex,
                            modifier = Modifier.semantics { contentDescription = "$value: pastga" },
                        ) { Text("↓") }
                    }
                }
            }
        }

        Type.MATCH -> question.corrects.forEachIndexed { i, left ->
            var open by remember(session.index) { mutableStateOf(false) }
            val value = draft.getOrNull(i).orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(left, style = MaterialTheme.typography.bodyLarge)
                Box {
                    OutlinedButton(onClick = { if (!revealed) open = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(value.ifEmpty { "Tanlang" })
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        for (right in item.options) {
                            DropdownMenuItem(
                                text = { Text(right) },
                                onClick = {
                                    open = false
                                    change(draft.toMutableList().also { it[i] = right })
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (practice && !revealed && question.type != Type.SINGLE) {
        val complete = when (question.type) {
            Type.MATCH -> draft.all { it.isNotEmpty() }
            else -> draft.any { it.isNotBlank() }
        }
        Button(
            onClick = { if (ready) onAnswer(draft.toList()) },
            enabled = complete,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Javob beriş") }
    }
}

@Composable
private fun Option(text: String, picked: Boolean, right: Boolean, wrong: Boolean, mark: String, onClick: () -> Unit) {
    val state = when {
        right -> "Töğri javob"
        wrong -> "Siz tanlagan xato javob"
        picked -> "Tanlangan"
        else -> ""
    }
    Surface(
        onClick = onClick,
        color = when {
            right -> rightColor()
            wrong -> wrongColor()
            picked -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = when {
            right -> BorderStroke(3.dp, rightStrong())
            wrong -> BorderStroke(3.dp, wrongStrong())
            picked -> BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        },
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
    ) {
        // Rangni ajrata olmaydiganlar uçun belgi ham qöyiladi
        val prefix = when {
            right -> "✓  "
            wrong -> "✗  "
            else -> mark
        }
        Text(
            prefix + text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (right || wrong) FontWeight.Bold else null,
        )
    }
}
