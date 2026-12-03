package uz.sinov.ilova.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Har bir test alohida JSON faylda; hammasi telefonning özida turadi. */
class Store(private val dir: File) {

    fun loadAll(): List<QuizSet> {
        val files = dir.listFiles { file -> file.name.endsWith(".json") } ?: return emptyList()
        // Buzilgan fayl ötkazib yuboriladi, lekin öçirilmaydi
        return files.mapNotNull { runCatching { decode(it.readText()) }.getOrNull() }
            .sortedByDescending { it.createdAt }
    }

    fun save(set: QuizSet) {
        dir.mkdirs()
        val target = File(dir, "${set.id}.json")
        val temp = File(dir, "${set.id}.tmp")
        temp.writeText(encode(set))
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "Testni saqlab bölmadi" }
        }
    }

    fun delete(id: String) {
        File(dir, "$id.json").delete()
    }

    fun encode(set: QuizSet): String {
        val questions = JSONArray()
        for (q in set.questions) {
            questions.put(
                JSONObject()
                    .put("text", q.text)
                    .put("correct", q.correct)
                    .put("wrong", JSONArray().also { array -> q.wrong.forEach { array.put(it) } })
                    .put("note", q.note),
            )
        }
        val json = JSONObject()
            .put("id", set.id)
            .put("title", set.title)
            .put("createdAt", set.createdAt)
            .put("questions", questions)
            .put("count", set.settings.count)
            .put("seconds", set.settings.seconds)
            .put("shuffle", set.settings.shuffleQuestions)
            .put("showAnswers", set.settings.showAnswers)
        set.last?.let {
            json.put(
                "last",
                JSONObject().put("correct", it.correct).put("total", it.total).put("seconds", it.seconds),
            )
        }
        return json.toString()
    }

    fun decode(source: String): QuizSet {
        val json = JSONObject(source)
        val array = json.getJSONArray("questions")
        val questions = (0 until array.length()).map { i ->
            val q = array.getJSONObject(i)
            val wrong = q.getJSONArray("wrong")
            Question(
                text = q.getString("text"),
                correct = q.getString("correct"),
                wrong = (0 until wrong.length()).map { wrong.getString(it) },
                note = q.optString("note"),
            )
        }
        val last = json.optJSONObject("last")?.let {
            LastResult(it.getInt("correct"), it.getInt("total"), it.getInt("seconds"))
        }
        return QuizSet(
            id = json.getString("id"),
            title = json.getString("title"),
            questions = questions,
            createdAt = json.getLong("createdAt"),
            settings = Settings(
                count = json.optInt("count", 0),
                seconds = json.optInt("seconds", 0),
                shuffleQuestions = json.optBoolean("shuffle", true),
                showAnswers = json.optBoolean("showAnswers", true),
            ),
            last = last,
        )
    }
}
