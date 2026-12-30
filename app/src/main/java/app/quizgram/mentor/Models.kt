package app.quizgram.mentor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StudyDay(
    val date: String,
    val label: String,
    val month: String,
    val phase: String,
    val history: String,
    val polity: String,
    val gs: String,
    val sources: List<String>,
    val isMock: Boolean,
    val isRevision: Boolean
)

data class ScheduleSlot(
    val id: String,
    val time: String,
    val title: String,
    val detail: String,
    val mins: Int = 60
)

data class MockEntry(
    val id: String,
    val date: String,
    val name: String,
    val type: String,
    val score: Double,
    val max: Double = 120.0
)

data class MistakeEntry(
    val id: String,
    val subject: String,
    val question: String,
    val answer: String,
    val revised: Boolean = false
)

data class PlanBundle(
    val plan: List<StudyDay>,
    val defaultSchedules: Map<String, List<ScheduleSlot>>,
    val quotes: List<String>
)

object StudyRepository {
    private const val PREFS = "quizgram_study_mentor_prefs"
    private const val KEY_JSON = "state_json"

    fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun loadBundle(context: Context): PlanBundle {
        val raw = context.assets.open("study_plan.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(raw)

        val planArr = root.getJSONArray("plan")
        val plan = ArrayList<StudyDay>(planArr.length())
        for (i in 0 until planArr.length()) {
            val o = planArr.getJSONObject(i)
            val sArr = o.getJSONArray("sources")
            val sources = List(sArr.length()) { sArr.getString(it) }
            plan.add(
                StudyDay(
                    date = o.getString("date"),
                    label = o.getString("label"),
                    month = o.getString("month"),
                    phase = o.getString("phase"),
                    history = o.getString("history"),
                    polity = o.getString("polity"),
                    gs = o.getString("gs"),
                    sources = sources,
                    isMock = o.optBoolean("isMock", false),
                    isRevision = o.optBoolean("isRevision", false)
                )
            )
        }

        val schedObj = root.getJSONObject("schedules")
        val schedules = LinkedHashMap<String, List<ScheduleSlot>>()
        for (m in listOf("jan", "feb", "mar", "apr")) {
            val arr = schedObj.optJSONArray(m) ?: continue
            val list = ArrayList<ScheduleSlot>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ScheduleSlot(
                        id = o.getString("id"),
                        time = o.getString("time"),
                        title = o.getString("title"),
                        detail = o.optString("detail", ""),
                        mins = o.optInt("mins", 60)
                    )
                )
            }
            schedules[m] = list
        }

        val qArr = root.getJSONArray("quotes")
        val quotes = List(qArr.length()) { qArr.getString(it) }
        return PlanBundle(plan, schedules, quotes)
    }

    fun saveState(context: Context, json: JSONObject) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, json.toString())
            .apply()
    }

    fun loadState(context: Context): JSONObject {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return JSONObject()
        return try {
            JSONObject(raw)
        } catch (_: Throwable) {
            JSONObject()
        }
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun parseStringSet(arr: JSONArray?): Set<String> {
        if (arr == null) return emptySet()
        val out = LinkedHashSet<String>(arr.length())
        for (i in 0 until arr.length()) out.add(arr.getString(i))
        return out
    }

    fun parseStringMap(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optString(k, "")
        }
        return out
    }

    fun parseIntMap(obj: JSONObject?): Map<String, Int> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = obj.optInt(k, 0)
        }
        return out
    }

    fun parseMocks(arr: JSONArray?): List<MockEntry> {
        if (arr == null) return emptyList()
        val out = ArrayList<MockEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                MockEntry(
                    id = o.optString("id", i.toString()),
                    date = o.optString("date", ""),
                    name = o.optString("name", "मॉक टेस्ट"),
                    type = o.optString("type", "Full-Length"),
                    score = o.optDouble("score", 0.0),
                    max = o.optDouble("max", 120.0)
                )
            )
        }
        return out
    }

    fun parseMistakes(arr: JSONArray?): List<MistakeEntry> {
        if (arr == null) return emptyList()
        val out = ArrayList<MistakeEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(
                MistakeEntry(
                    id = o.optString("id", i.toString()),
                    subject = o.optString("subject", "इतिहास"),
                    question = o.optString("question", ""),
                    answer = o.optString("answer", ""),
                    revised = o.optBoolean("revised", false)
                )
            )
        }
        return out
    }

    fun parseCustomSchedules(obj: JSONObject?): Map<String, List<ScheduleSlot>> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, List<ScheduleSlot>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val m = keys.next()
            val arr = obj.optJSONArray(m) ?: continue
            val list = ArrayList<ScheduleSlot>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ScheduleSlot(
                        id = o.optString("id", "c$i"),
                        time = o.optString("time", ""),
                        title = o.optString("title", ""),
                        detail = o.optString("detail", ""),
                        mins = o.optInt("mins", 60)
                    )
                )
            }
            out[m] = list
        }
        return out
    }
}
