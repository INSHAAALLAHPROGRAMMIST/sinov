package uz.sinov.ilova

import android.app.Application
import android.content.ClipData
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
import uz.sinov.ilova.data.Printout
import uz.sinov.ilova.data.Question
import uz.sinov.ilova.data.QuizSet
import uz.sinov.ilova.data.Settings
import uz.sinov.ilova.data.Stat
import uz.sinov.ilova.data.Store
import uz.sinov.ilova.quiz.QuizBuilder
import uz.sinov.ilova.quiz.Session
import java.io.File
import java.util.UUID

sealed interface Screen {
    data object Home : Screen
    data object Paste : Screen
    data class Detail(val setId: String) : Screen
    data class Stats(val setId: String) : Screen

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

    /** «Matn joylaş» ekranidagi yozuv: boşqa ilovadan kelgan matn ham şu yerga qöşiladi. */
    var pasteTitle by mutableStateOf("")
    var pasteText by mutableStateOf("")

    /** Matn qöşiladigan test; null — yangi test. */
    var pasteTarget by mutableStateOf<String?>(null)

    /** Ekran işga tuşirişi kerak bölgan tayyor "Yuboriş" oynasi. */
    var outgoing by mutableStateOf<Intent?>(null)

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
        // Öçib ketgan mavzu yoki daraja tanlovda qolsa, testni boşlab bölmay qoladi
        val topics = updated.topics
        val settings = updated.settings
        val tidy = updated.copy(
            settings = settings.copy(
                topics = settings.topics.filter { it in topics },
                level = if (updated.questions.any { it.level == settings.level }) settings.level else 0,
            ),
        )
        runCatching { store.save(tidy) }.onFailure { saveFailed() }
        sets = if (sets.any { it.id == tidy.id }) {
            sets.map { if (it.id == tidy.id) tidy else it }
        } else {
            listOf(tidy) + sets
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

    private fun details(result: ParseResult): String {
        val shown = result.skipped.take(5).joinToString("\n")
        val more = result.skipped.size - 5
        return if (more > 0) "$shown\n…va yana $more ta" else shown
    }

    private fun finishImport(title: String, result: ParseResult): Boolean {
        val details = details(result)
        if (result.questions.isEmpty()) {
            message = Message("Savol topilmadi", details.ifEmpty { "Faylda jadval yoki savollar körinmadi." })
            return false
        }
        val existed = sets.any { it.title == title.trim() }
        val created = addSet(title, result.questions)
        screen = Screen.Detail(created.id)
        val first = result.questions.first()
        val text = buildString {
            append("${result.questions.size} ta savol qöşildi.")
            // Ustunlar surilib ketgan bölsa darrov körinsin
            append("\n\nBirinçi savol: ${first.text}\nTöğri javob: ${first.answerText}")
            if (existed) append("\n\nBu nomli test bor edi, yangisi \"${created.title}\" deb saqlandi.")
            result.notes.forEach { append("\n\n$it") }
            if (result.skipped.isNotEmpty()) {
                append("\n\nÖtkazib yuborildi: ${result.skipped.size} ta\n$details")
            }
        }
        message = Message("Test qöşildi", text)
        return true
    }

    private fun displayName(uri: Uri): String =
        getApplication<Application>().contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: "Test"

    fun importFile(uri: Uri) = load(uri, shared = false)

    /** [shared] — boşqa ilovadan kelgan matn faylida savol belgilari bölmasa, tahrirlaş uçun oçiladi. */
    private fun load(uri: Uri, shared: Boolean) {
        if (loading) return
        loading = true
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val name = displayName(uri)
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)
                        ?.use { FileReader.readLimited(it) }
                        ?: throw ImportException("Fayl oçilmadi.")
                    val result = FileReader.parse(name, bytes)
                    val raw = if (shared && result.questions.isEmpty()) FileReader.plainText(bytes) else null
                    Triple(name.substringBeforeLast('.'), result, raw)
                }
            }
            loading = false
            outcome
                .onSuccess { (name, result, raw) ->
                    if (raw != null) editText(name, raw) else finishImport(name, result)
                }
                .onFailure { error ->
                    // Texnik xato matni foydalanuvçiga hech narsa demaydi
                    val reason = (error as? ImportException)?.message
                        ?: "Fayl buzilgan yoki bu turdagi fayl emas. " +
                        "Word (.docx), Excel (.xlsx), CSV yoki matn faylini tanlang."
                    message = Message("Fayl öqilmadi", reason)
                }
        }
    }

    private fun editText(title: String, text: String) {
        if (pasteTitle.isBlank()) pasteTitle = title
        pasteText = if (pasteText.isBlank()) text else "${pasteText.trimEnd()}\n\n$text"
        screen = Screen.Paste
    }

    /** Boşqa ilovadan "Ulaşiş" orqali kelgan matn yoki fayl. */
    fun receive(text: String?, uri: Uri?) {
        if (session != null) leaveQuiz()
        if (uri != null) {
            load(uri, shared = true)
        } else if (!text.isNullOrBlank()) {
            editText("", text)
        }
    }

    fun clearPaste() {
        pasteTitle = ""
        pasteText = ""
        pasteTarget = null
    }

    /** «Matn joylaş»dagi savollarni yangi yoki tanlangan testga qöşadi. */
    fun importPaste() {
        val result = Parsers.fromText(pasteText)
        val target = pasteTarget?.let { set(it) }
        if (target == null) {
            if (finishImport(pasteTitle, result)) clearPaste()
        } else if (result.questions.isEmpty()) {
            message = Message("Savol topilmadi", details(result))
        } else {
            persist(target.copy(questions = target.questions + result.questions))
            screen = Screen.Detail(target.id)
            message = Message("Savollar qöşildi", "\"${target.title}\": ${result.questions.size} ta savol qöşildi.")
            clearPaste()
        }
    }

    /** Bir neça testdan bitta umumiy test: mavzusiz savollar öz testining nomini mavzu qilib oladi. */
    fun combine(ids: List<String>, title: String) {
        val questions = ids.mapNotNull(::set).flatMap { source ->
            source.questions.map { it.copy(topic = it.topic.ifEmpty { source.title }) }
        }
        screen = Screen.Detail(addSet(title, questions).id)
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
        if (pasteTarget == id) pasteTarget = null
        screen = Screen.Home
    }

    private fun shareFile(title: String, extension: String, write: (File) -> Unit): File {
        val dir = File(getApplication<Application>().cacheDir, "share").apply { mkdirs() }
        val safeName = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60)
        return File(dir, "$safeName.$extension").also(write)
    }

    private fun sendIntent(file: File, type: String): Intent {
        val context = getApplication<Application>()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(type)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(file.name, uri)
        return send
    }

    private fun sendFailed() {
        message = Message("Yuborib bölmadi", "Fayl tayyorlanmadi yoki uni oladigan ilova yöq.")
    }

    /** Testni matn fayli qilib boşqa ilovaga uzatadi; qabul qilgan tomon "Fayldan qöşiş" bilan oçadi. */
    fun shareIntent(id: String): Intent? {
        val current = set(id) ?: return null
        return runCatching {
            val file = shareFile(current.title, "txt") { it.writeText(Parsers.toText(current.questions)) }
            val send = sendIntent(file, "text/plain")
                .putExtra(Intent.EXTRA_TEXT, "Sinov ilovasida \"Fayldan qöşiş\" orqali oçing.")
            Intent.createChooser(send, "Testni yuboriş")
        }.onFailure { sendFailed() }.getOrNull()
    }

    /** Test varaqasini (variantlar va javoblar kaliti bilan) PDF qilib yuborişga tayyorlaydi. */
    fun printPdf(id: String) {
        val current = set(id) ?: return
        viewModelScope.launch {
            runCatching {
                val file = withContext(Dispatchers.IO) {
                    shareFile(current.title, "pdf") { target ->
                        target.outputStream().use {
                            PdfWriter.write(Printout.of(current.title, current.questions), it)
                        }
                    }
                }
                outgoing = Intent.createChooser(sendIntent(file, "application/pdf"), "PDF yuboriş")
            }.onFailure { sendFailed() }
        }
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
                current.settings.copy(count = 0, topics = emptyList(), level = 0, minutes = 0),
                mistakeRound = true,
            ),
        )
    }

    fun resume(id: String) {
        begin(saved[id] ?: return)
    }

    fun answer(value: List<String>?) = update(session?.answer(value))

    fun next() = update(session?.advance())

    fun goTo(index: Int) = update(session?.goTo(index))

    fun tick(millis: Long) = update(session?.tick(millis))

    fun finishEarly() {
        val current = session ?: return
        // Mashqda hech narsaga javob berilmagan bölsa, natija yöq
        if (current.answers.isEmpty() && current.showAnswers) leaveQuiz() else update(current.finish())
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
            val result = LastResult(
                correct = done.correctCount,
                total = done.scoredCount,
                seconds = done.totalSeconds,
                at = System.currentTimeMillis(),
                exam = !done.showAnswers,
            )
            val stats = current.stats.toMutableMap()
            for ((key, right) in done.outcomes()) {
                val old = stats[key] ?: Stat(0, 0)
                stats[key] = Stat(old.asked + 1, old.wrong + if (right) 0 else 1)
            }
            persist(
                current.copy(
                    last = if (done.mistakeRound) current.last else result,
                    history = if (done.mistakeRound) {
                        current.history
                    } else {
                        (current.history + result).takeLast(QuizSet.HISTORY_LIMIT)
                    },
                    weak = done.updatedWeak(current.weak),
                    stats = stats,
                ),
            )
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
            is Screen.Stats -> screen = Screen.Detail(current.setId)
            Screen.Result -> leaveQuiz()
            else -> screen = Screen.Home
        }
    }
}
