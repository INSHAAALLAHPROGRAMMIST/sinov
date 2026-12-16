package uz.sinov.ilova.data

import org.json.JSONArray
import org.json.JSONObject
import uz.sinov.ilova.quiz.Item
import uz.sinov.ilova.quiz.Session
import java.io.File

/**
 * Har bir test va tugallanmagan imtihon alohida JSON faylda; hammasi telefonning özida.
 * Yangi maydonlar standart qiymat bilan öqiladi: eski versiyada saqlangan fayllar oçilaveradi.
 */
class Store(private val dir: File) {
    private val sessionDir = File(dir, "sessions")

    fun loadAll(): List<QuizSet> = read(dir, ::decode).sortedByDescending { it.createdAt }

    fun save(set: QuizSet) = write(File(dir, "${set.id}.json"), encode(set))

    fun delete(id: String) {
        File(dir, "$id.json").delete()
        deleteSession(id)
    }

    fun loadSessions(): Map<String, Session> = read(sessionDir, ::decodeSession).associateBy { it.setId }

    fun saveSession(session: Session) =
        write(File(sessionDir, "${session.setId}.json"), encodeSession(session))

    fun deleteSession(setId: String) {
        File(sessionDir, "$setId.json").delete()
    }

    // Buzilgan fayl ötkazib yuboriladi, lekin öçirilmaydi
    private fun <T> read(folder: File, parse: (String) -> T): List<T> =
        folder.listFiles { file -> file.name.endsWith(".json") }
            ?.mapNotNull { runCatching { parse(it.readText()) }.getOrNull() }
            ?: emptyList()

    private fun write(target: File, content: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".tmp")
        temp.writeText(content)
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "Faylni saqlab bölmadi" }
        }
    }

    private fun strings(values: List<String>) = JSONArray().also { array -> values.forEach { array.put(it) } }

    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

    private fun JSONObject.stringList(name: String): List<String> = optJSONArray(name)?.strings() ?: emptyList()

    private fun <T> JSONArray.objects(map: (JSONObject) -> T): List<T> =
        (0 until length()).map { map(getJSONObject(it)) }

    private fun encodeQuestion(q: Question) = JSONObject()
        .put("text", q.text)
        .put("correct", q.correct)
        .put("wrong", strings(q.wrong))
        .put("note", q.note)
        .put("type", q.type.name)
        .put("more", strings(q.more))
        .put("matches", strings(q.matches))
        .put("topic", q.topic)
        .put("level", q.level)

    private fun decodeQuestion(q: JSONObject) = Question(
        text = q.getString("text"),
        correct = q.getString("correct"),
        wrong = q.getJSONArray("wrong").strings(),
        note = q.optString("note"),
        type = Type.entries.firstOrNull { it.name == q.optString("type") } ?: Type.SINGLE,
        more = q.stringList("more"),
        matches = q.stringList("matches"),
        topic = q.optString("topic"),
        level = q.optInt("level"),
    )

    private fun encodeResult(r: LastResult) = JSONObject()
        .put("correct", r.correct)
        .put("total", r.total)
        .put("seconds", r.seconds)
        .put("at", r.at)
        .put("exam", r.exam)

    private fun decodeResult(r: JSONObject) = LastResult(
        correct = r.getInt("correct"),
        total = r.getInt("total"),
        seconds = r.getInt("seconds"),
        at = r.optLong("at"),
        exam = r.optBoolean("exam"),
    )

    private fun encode(set: QuizSet): String {
        val questions = JSONArray()
        set.questions.forEach { questions.put(encodeQuestion(it)) }
        val history = JSONArray()
        set.history.forEach { history.put(encodeResult(it)) }
        val stats = JSONArray()
        for ((key, stat) in set.stats) {
            stats.put(JSONObject().put("key", key).put("asked", stat.asked).put("wrong", stat.wrong))
        }
        val settings = set.settings
        val json = JSONObject()
            .put("id", set.id)
            .put("title", set.title)
            .put("createdAt", set.createdAt)
            .put("questions", questions)
            .put("count", settings.count)
            .put("seconds", settings.seconds)
            .put("shuffle", settings.shuffleQuestions)
            .put("showAnswers", settings.showAnswers)
            .put("minutes", settings.minutes)
            .put("topics", strings(settings.topics))
            .put("level", settings.level)
            .put("scale", settings.scale)
            .put("secure", settings.secure)
            .put("weak", strings(set.weak))
            .put("history", history)
            .put("stats", stats)
        set.last?.let { json.put("last", encodeResult(it)) }
        return json.toString()
    }

    private fun decode(source: String): QuizSet {
        val json = JSONObject(source)
        return QuizSet(
            id = json.getString("id"),
            title = json.getString("title"),
            questions = json.getJSONArray("questions").objects(::decodeQuestion),
            createdAt = json.getLong("createdAt"),
            settings = Settings(
                count = json.optInt("count", 0),
                seconds = json.optInt("seconds", 0),
                shuffleQuestions = json.optBoolean("shuffle", true),
                showAnswers = json.optBoolean("showAnswers", true),
                minutes = json.optInt("minutes", 0),
                topics = json.stringList("topics"),
                level = json.optInt("level", 0),
                scale = json.optInt("scale", 0),
                secure = json.optBoolean("secure", false),
            ),
            last = json.optJSONObject("last")?.let(::decodeResult),
            // 0.1.2 da saqlangan testlarda bu maydon yöq
            weak = json.stringList("weak"),
            history = json.optJSONArray("history")?.objects(::decodeResult) ?: emptyList(),
            stats = json.optJSONArray("stats")
                ?.objects { it.getString("key") to Stat(it.getInt("asked"), it.getInt("wrong")) }
                ?.toMap()
                ?: emptyMap(),
        )
    }

    private fun encodeSession(session: Session): String {
        val items = JSONArray()
        for (item in session.items) {
            items.put(encodeQuestion(item.question).put("options", strings(item.options)))
        }
        val answers = JSONArray()
        for ((index, answer) in session.answers) {
            val entry = JSONObject().put("i", index)
            if (answer != null) entry.put("a", strings(answer))
            answers.put(entry)
        }
        return JSONObject()
            .put("setId", session.setId)
            .put("items", items)
            .put("seconds", session.secondsPerQuestion)
            .put("showAnswers", session.showAnswers)
            .put("index", session.index)
            .put("answers", answers)
            .put("left", session.questionMillisLeft)
            .put("elapsed", session.elapsedMillis)
            .put("limit", session.limitSeconds)
            .toString()
    }

    private fun decodeSession(source: String): Session {
        val json = JSONObject(source)
        val items = json.getJSONArray("items").objects {
            Item(decodeQuestion(it), it.getJSONArray("options").strings())
        }
        val index = json.getInt("index")
        require(index in items.indices)
        val answers = json.getJSONArray("answers")
            .objects { entry ->
                // Eski versiyada javob bitta satr bölgan
                val answer = if (entry.has("a")) {
                    entry.optJSONArray("a")?.strings() ?: listOf(entry.getString("a"))
                } else {
                    null
                }
                entry.getInt("i") to answer
            }
            .toMap()
        require(answers.keys.all { it in items.indices })
        return Session(
            setId = json.getString("setId"),
            items = items,
            secondsPerQuestion = json.getInt("seconds"),
            showAnswers = json.getBoolean("showAnswers"),
            index = index,
            answers = answers,
            questionMillisLeft = json.getLong("left"),
            elapsedMillis = json.getLong("elapsed"),
            limitSeconds = json.optInt("limit", 0),
        )
    }
}
