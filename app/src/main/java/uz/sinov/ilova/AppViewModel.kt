package uz.sinov.ilova

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.sinov.ilova.data.FileReader
import uz.sinov.ilova.data.LastResult
import uz.sinov.ilova.data.ParseResult
import uz.sinov.ilova.data.Parsers
import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.QuizSet
import uz.sinov.ilova.data.Settings
import uz.sinov.ilova.data.Store
import uz.sinov.ilova.quiz.QuizBuilder
import uz.sinov.ilova.quiz.Session
import java.io.File
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object Paste : Screen
    data class Detail(val setId: String) : Screen

    /** index = -1 — yangi savol */
    data class Edit(val setId: String, val index: Int) : Screen
    data object Quiz : Screen
    data object Result : Screen
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = Store(File(application.filesDir, "tests"))

    var sets by mutableStateOf(store.loadAll())
        private set
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    fun set(id: String): QuizSet? = sets.firstOrNull { it.id == id }

    fun open(target: Screen) {
        screen = target
    }

    fun dismissMessage() {
        message = null
    }

    private fun persist(updated: QuizSet) {
        runCatching { store.save(updated) }
            .onFailure { message = "Saqlab bölmadi: ${it.message}" }
        sets = if (sets.any { it.id == updated.id }) {
            sets.map { if (it.id == updated.id) updated else it }
        } else {
            listOf(updated) + sets
        }
    }

    private fun addSet(title: String, questions: List<Question>): QuizSet {
        val created = QuizSet(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifEmpty { "Yangi test" },
            questions = questions,
            createdAt = System.currentTimeMillis(),
        )
        persist(created)
        return created
    }

    private fun finishImport(title: String, result: ParseResult) {
        val details = result.skipped.take(5).joinToString("\n")
        if (result.questions.isEmpty()) {
            message = "Savol topilmadi.\n$details".trim()
            return
        }
        val created = addSet(title, result.questions)
        screen = Screen.Detail(created.id)
        message = buildString {
            append("${result.questions.size} ta savol qöşildi.")
            if (result.skipped.isNotEmpty()) {
                append("\n\nÖtkazib yuborildi: ${result.skipped.size} ta\n$details")
            }
        }
    }

    fun importFile(uri: Uri) {
        if (loading) return
        loading = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = getApplication<Application>().contentResolver
                    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                        ?: "Test"
                    val bytes = resolver.openInputStream(uri)?.use { FileReader.readLimited(it) }
                        ?: error("Fayl oçilmadi")
                    name to FileReader.parse(name, bytes)
                }
            }
            loading = false
            outcome
                .onSuccess { (name, result) -> finishImport(name.substringBeforeLast('.'), result) }
                .onFailure { message = "Faylni öqib bölmadi: ${it.message}" }
        }
    }

    fun importText(title: String, text: String) {
        finishImport(title, Parsers.fromText(text))
    }

    fun newEmptySet() {
        screen = Screen.Detail(addSet("Yangi test", emptyList()).id)
    }

    fun rename(id: String, title: String) {
        val current = set(id) ?: return
        if (title.isNotBlank()) persist(current.copy(title = title.trim()))
    }

    fun updateSettings(id: String, settings: Settings) {
        val current = set(id) ?: return
        persist(current.copy(settings = settings))
    }

    fun saveQuestion(id: String, index: Int, question: Question) {
        val current = set(id) ?: return
        val questions = current.questions.toMutableList()
        if (index in questions.indices) questions[index] = question else questions.add(question)
        persist(current.copy(questions = questions))
        screen = Screen.Detail(id)
    }

    fun deleteQuestion(id: String, index: Int) {
        val current = set(id) ?: return
        if (index in current.questions.indices) {
            persist(current.copy(questions = current.questions.filterIndexed { i, _ -> i != index }))
        }
        screen = Screen.Detail(id)
    }

    fun deleteSet(id: String) {
        store.delete(id)
        sets = sets.filterNot { it.id == id }
        screen = Screen.Home
    }

    /** Testni matn fayli qilib boşqa ilovaga uzatadi; qabul qilgan tomon "Fayldan qöşiş" bilan oçadi. */
    fun shareIntent(id: String): Intent? {
        val current = set(id) ?: return null
        return runCatching {
            val context = getApplication<Application>()
            val dir = File(context.cacheDir, "share").apply { mkdirs() }
            val safeName = current.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
            val file = File(dir, "$safeName.txt")
            file.writeText(Parsers.toText(current.questions))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Intent.createChooser(send, "Testni yuboriş")
        }.onFailure { message = "Yuborib bölmadi: ${it.message}" }.getOrNull()
    }

    private fun now() = SystemClock.elapsedRealtime()

    fun startQuiz(id: String, only: List<Question>? = null) {
        val current = set(id) ?: return
        // Xatolar ustida işlaşda hamma xato savollar beriladi
        val settings = if (only == null) current.settings else current.settings.copy(count = 0)
        val started = QuizBuilder.start(id, only ?: current.questions, current.questions, settings, now())
        if (started == null) {
            message = "Test boşlaş uçun kamida bitta variantli savol kerak."
            return
        }
        session = started
        screen = Screen.Quiz
    }

    fun answer(option: String?) {
        val current = session ?: return
        update(current.answer(option, now()))
    }

    fun next() {
        val current = session ?: return
        update(current.advance(now()))
    }

    private fun update(updated: Session) {
        val justFinished = updated.finished && session?.finished != true
        session = updated
        if (!justFinished) return
        set(updated.setId)?.let {
            persist(it.copy(last = LastResult(updated.correctCount, updated.items.size, updated.totalSeconds)))
        }
        screen = Screen.Result
    }

    fun leaveQuiz() {
        val id = session?.setId
        session = null
        screen = if (id != null && set(id) != null) Screen.Detail(id) else Screen.Home
    }

    fun back() {
        screen = when (val current = screen) {
            is Screen.Edit -> Screen.Detail(current.setId)
            else -> Screen.Home
        }
    }
}
