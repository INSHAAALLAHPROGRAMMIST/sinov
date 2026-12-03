package uz.sinov.ilova.data

import org.json.JSONArray
import org.json.JSONObject
import uz.sinov.ilova.quiz.Item
import uz.sinov.ilova.quiz.Session
import java.io.File

/** Har bir test va tugallanmagan imtihon alohida JSON faylda; hammasi telefonning özida. */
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

    private fun encodeQuestion(q: Question) = JSONObject()
        .put("text", q.text)
        .put("correct", q.correct)
        .put("wrong", strings(q.wrong))
        .put("note", q.note)

    private fun decodeQuestion(q: JSONObject) = Question(
        text = q.getString("text"),
        correct = q.getString("correct"),
        wrong = q.getJSONArray("wrong").strings(),
        note = q.optString("note"),
    )

    private fun <T> JSONArray.objects(map: (JSONObject) -> T): List<T> =
        (0 until length()).map { map(getJSONObject(it)) }

    private fun encode(set: QuizSet): String {
        val questions = JSONArray()
        set.questions.forEach { questions.put(encodeQuestion(it)) }
        val json = JSONObject()
            .put("id", set.id)
            .put("title", set.title)
            .put("createdAt", set.createdAt)
            .put("questions", questions)
            .put("count", set.settings.count)
            .put("seconds", set.settings.seconds)
            .put("shuffle", set.settings.shuffleQuestions)
            .put("showAnswers", set.settings.showAnswers)
            .put("weak", strings(set.weak))
        set.last?.let {
            json.put(
                "last",
                JSONObject().put("correct", it.correct).put("total", it.total).put("seconds", it.seconds),
            )
        }
        return json.toString()
    }

    private fun decode(source: String): QuizSet {
        val json = JSONObject(source)
        val last = json.optJSONObject("last")?.let {
            LastResult(it.getInt("correct"), it.getInt("total"), it.getInt("seconds"))
        }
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
            ),
            last = last,
            // 0.1.2 da saqlangan testlarda bu maydon yöq
            weak = json.optJSONArray("weak")?.strings() ?: emptyList(),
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
            if (answer != null) entry.put("a", answer)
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
            .objects { it.getInt("i") to if (it.has("a")) it.getString("a") else null }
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
        )
    }
}
