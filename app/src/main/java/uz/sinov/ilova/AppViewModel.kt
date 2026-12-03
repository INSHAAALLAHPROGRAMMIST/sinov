package uz.sinov.ilova

import android.app.Application
import android.content.Intent
import android.net.Uri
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
import uz.sinov.ilova.data.ImportException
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

data class Message(val title: String, val text: String)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = Store(File(application.filesDir, "tests"))

    var sets by mutableStateOf(store.loadAll())
        private set

    /** Tugallanmagan imtihonlar: test id -> holat */
    var saved by mutableStateOf(store.loadSessions())
        private set
    var screen by mutableStateOf<Screen>(Screen.Home)
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    var message by mutableStateOf<Message?>(null)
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

    private fun saveFailed() {
        message = Message("Saqlab bölmadi", "Telefon xotirasida böş joy borligini tekşiring.")
    }

    private fun persist(updated: QuizSet) {
        runCatching { store.save(updated) }.onFailure { saveFailed() }
        sets = if (sets.any { it.id == updated.id }) {
            sets.map { if (it.id == updated.id) updated else it }
        } else {
            listOf(updated) + sets
        }
    }

    /** Bir xil nomli testlar ajralib tursin. */
    private fun uniqueTitle(base: String): String {
        var title = base
        var number = 2
        while (sets.any { it.title == title }) title = "$base (${number++})"
        return title
    }

    private fun addSet(title: String, questions: List<Question>): QuizSet {
        val created = QuizSet(
            id = UUID.randomUUID().toString(),
            title = uniqueTitle(title.trim().ifEmpty { "Yangi test" }),
            questions = questions,
            createdAt = System.currentTimeMillis(),
        )
        persist(created)
        return created
    }

    private fun finishImport(title: String, result: ParseResult) {
        val shown = result.skipped.take(5).joinToString("\n")
        val more = result.skipped.size - 5
        val details = if (more > 0) "$shown\n…va yana $more ta" else shown
        if (result.questions.isEmpty()) {
            message = Message("Savol topilmadi", details.ifEmpty { "Faylda jadval yoki savollar körinmadi." })
            return
        }
        val existed = sets.any { it.title == title.trim() }
        val created = addSet(title, result.questions)
        screen = Screen.Detail(created.id)
        val first = result.questions.first()
        val text = buildString {
            append("${result.questions.size} ta savol qöşildi.")
            // Ustunlar surilib ketgan bölsa darrov körinsin
            append("\n\nBirinçi savol: ${first.text}\nTöğri javob: ${first.correct}")
            if (existed) append("\n\nBu nomli test bor edi, yangisi \"${created.title}\" deb saqlandi.")
            result.notes.forEach { append("\n\n$it") }
            if (result.skipped.isNotEmpty()) {
                append("\n\nÖtkazib yuborildi: ${result.skipped.size} ta\n$details")
            }
        }
        message = Message("Test qöşildi", text)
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
                        ?: throw ImportException("Fayl oçilmadi.")
                    name to FileReader.parse(name, bytes)
                }
            }
            loading = false
            outcome
                .onSuccess { (name, result) -> finishImport(name.substringBeforeLast('.'), result) }
                .onFailure { error ->
                    // Texnik xato matni foydalanuvçiga hech narsa demaydi
                    val reason = (error as? ImportException)?.message
                        ?: "Fayl buzilgan yoki bu turdagi fayl emas. " +
                        "Word (.docx), Excel (.xlsx), CSV yoki matn faylini tanlang."
                    message = Message("Fayl öqilmadi", reason)
                }
        }
    }

    fun importText(title: String, text: String) {
        finishImport(title, Parsers.fromText(text))
    }

    fun newEmptySet(title: String) {
        screen = Screen.Detail(addSet(title, emptyList()).id)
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
        saved = saved - id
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
                .putExtra(Intent.EXTRA_TEXT, "Sinov ilovasida \"Fayldan qöşiş\" orqali oçing.")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            Intent.createChooser(send, "Testni yuboriş")
        }.onFailure {
            message = Message("Yuborib bölmadi", "Fayl tayyorlanmadi yoki uni oladigan ilova yöq.")
        }.getOrNull()
    }

    private fun begin(started: Session?) {
        if (started == null) {
            message = Message("Testni boşlab bölmadi", "Xato variant yozing yoki javobi boşqaça savol qöşing.")
            return
        }
        session = started
        screen = Screen.Quiz
    }

    /** Yangi imtihon; tugallanmagani bölsa öçadi. */
    fun startQuiz(id: String) {
        val current = set(id) ?: return
        val started = QuizBuilder.start(id, current.questions, current.questions, current.settings)
        if (started != null) deleteSaved(id)
        begin(started)
    }

    /** questions = null — testning xatolar röyxati */
    fun startMistakes(id: String, questions: List<Question>? = null) {
        val current = set(id) ?: return
        begin(
            QuizBuilder.start(
                id,
                questions ?: current.weakQuestions,
                current.questions,
                // Hamma xato savollar beriladi
                current.settings.copy(count = 0),
                mistakeRound = true,
            ),
        )
    }

    fun resume(id: String) {
        begin(saved[id] ?: return)
    }

    fun answer(option: String?) = update(session?.answer(option))

    fun next() = update(session?.advance())

    fun tick(millis: Long) = update(session?.tick(millis))

    fun finishEarly() {
        val current = session ?: return
        if (current.answers.isEmpty()) leaveQuiz() else update(current.finish())
    }

    private fun update(updated: Session?) {
        val before = session ?: return
        if (updated == null || updated == before) return
        session = updated
        if (updated.finished) {
            if (!before.finished) complete(updated)
        } else if (updated.index != before.index || updated.answers.size != before.answers.size) {
            saveProgress()
        }
    }

    private fun complete(done: Session) {
        set(done.setId)?.let { current ->
            val last = if (done.mistakeRound) {
                current.last
            } else {
                LastResult(done.correctCount, done.answeredCount, done.totalSeconds)
            }
            persist(current.copy(last = last, weak = done.updatedWeak(current.weak)))
        }
        if (!done.mistakeRound) deleteSaved(done.setId)
        screen = Screen.Result
    }

    /** Android ilovani yopib qöysa ham imtihon davom ettirilişi uçun. */
    fun saveProgress() {
        val current = session ?: return
        if (current.finished || current.mistakeRound || current.answers.isEmpty()) return
        runCatching { store.saveSession(current) }.onFailure { saveFailed() }
        saved = saved + (current.setId to current)
    }

    private fun deleteSaved(setId: String) {
        store.deleteSession(setId)
        saved = saved - setId
    }

    fun leaveQuiz() {
        saveProgress()
        val id = session?.setId
        session = null
        screen = if (id != null && set(id) != null) Screen.Detail(id) else Screen.Home
    }

    fun back() {
        when (val current = screen) {
            is Screen.Edit -> screen = Screen.Detail(current.setId)
            Screen.Result -> leaveQuiz()
            else -> screen = Screen.Home
        }
    }
}
