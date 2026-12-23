package org.pyfold.yoloclass

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** What a mark is given for. In classes 2 to 4 the works on a section are called "промежуточные" since 2026. */
enum class Kind(val title: String, val short: String) {
    Plain("За урок", "ФО"), Sor("За раздел", "СОР"), Soch("За четверть", "СОЧ"), Mid("Промежуточная", "ПО");

    companion object {
        fun of(type: String) = when (type.lowercase()) { "sor" -> Sor; "soch" -> Soch; "po" -> Mid; else -> Plain }
    }
}

/** Times are minutes since midnight, -1 when the school did not give them. */
data class Lesson(
    val id: String, val subject: String, val from: Int, val to: Int, val room: String = "", val teacher: String = "",
    val theme: String = "", val homework: String = "", val homeworkId: String = "", val files: Boolean = false, val kind: Kind = Kind.Plain,
) {
    val task get() = homeworkId.ifBlank { id }
}

data class Day(val date: LocalDate, val holiday: Boolean, val lessons: List<Lesson>)

data class Mark(val id: String, val lesson: String, val subject: String, val date: LocalDate?, val kind: Kind, val value: Double, val max: Double, val note: String = "") {
    val percent get() = if (max > 0) value / max * 100 else 0.0
}

data class Miss(val date: LocalDate?, val why: String)
data class Subject(val name: String, val final: String, val marks: List<Mark>, val misses: List<Miss>)
data class Term(val number: Int, val type: String, val from: LocalDate, val to: LocalDate, val current: Boolean) {
    val title get() = if (type == "quarter") "$number четверть" else "$number полугодие"
}
data class YearRow(val subject: String, val terms: List<String>, val year: String, val exam: String, val final: String, val missed: Int)

/** Whose diary it is: the pupil's own or that of a child of a parent. */
data class Pupil(val userId: String, val name: String, val schoolId: String, val schoolUuid: String, val groupId: String, val groups: List<String>, val className: String, val parallel: Int)

data class Account(
    val token: String, val chat: String, val parent: Boolean, val school: String, val year: Int,
    val pupils: List<Pupil>, val chosen: Int = 0, val demo: Boolean = false,
) {
    val pupil get() = pupils[chosen.coerceIn(pupils.indices)]

    fun save() = JSONObject().put("token", token).put("chat", chat).put("parent", parent).put("school", school).put("year", year).put("chosen", chosen).put("demo", demo)
        .put("pupils", JSONArray(pupils.map {
            JSONObject().put("userId", it.userId).put("name", it.name).put("schoolId", it.schoolId).put("schoolUuid", it.schoolUuid)
                .put("groupId", it.groupId).put("groups", JSONArray(it.groups)).put("className", it.className).put("parallel", it.parallel)
        }))

    companion object {
        fun load(o: JSONObject) = Account(
            o.text("token"), o.text("chat"), o.optBoolean("parent"), o.text("school"), o.optInt("year"),
            o.list("pupils").map {
                Pupil(it.text("userId"), it.text("name"), it.text("schoolId"), it.text("schoolUuid"), it.text("groupId"), it.words("groups"), it.text("className"), it.optInt("parallel"))
            },
            o.optInt("chosen"), o.optBoolean("demo"),
        )
    }
}

// ---- reading JSON without surprises: null, numbers in quotes and lists instead of objects all happen ----

fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()
fun JSONObject.list(key: String): List<JSONObject> = optJSONArray(key).objects()
fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONObject.words(key: String): List<String> = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() && it != "null" } }.orEmpty()
fun JSONObject.number(key: String): Double? = text(key).replace(',', '.').toDoubleOrNull()

private val dots = DateTimeFormatter.ofPattern("dd.MM.yyyy")
fun LocalDate.dotted(): String = format(dots)
fun dateOf(s: String): LocalDate? = runCatching { LocalDate.parse(s.take(10), dots) }.recoverCatching { LocalDate.parse(s.take(10)) }.getOrNull()

private val tag = Regex("<[^>]+>")
private val brk = Regex("(?i)<br\\s*/?>|</p>|</div>|</li>")

/** Teachers paste homework from anywhere, so there is HTML in it. */
fun plain(s: String): String = s.replace(brk, "\n").replace(tag, "")
    .replace("&nbsp;", " ").replace("&quot;", "\"").replace("&#39;", "'").replace("&laquo;", "«").replace("&raquo;", "»").replace("&ndash;", "–").replace("&mdash;", "–")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
    .lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()

object Parse {
    private val clock = Regex("(\\d{1,2}):(\\d{2})")

    private fun lesson(o: JSONObject, date: LocalDate, n: Int): Lesson {
        val t = clock.findAll(o.text("timeslot")).map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.toList()
        return Lesson(
            o.text("scheduleUuid").ifBlank { o.text("uuid") }.ifBlank { "$date-$n" },
            o.text("label").ifBlank { o.text("subjectName") }.ifBlank { "Урок" },
            t.getOrElse(0) { -1 }, t.getOrElse(1) { -1 },
            o.text("cabinet"), o.text("teacherFio"), plain(o.text("theme")), plain(o.text("homeworkBody")), o.text("homeworkUuid"),
            o.optBoolean("hasFiles"), Kind.of(o.text("type")),
        )
    }

    private fun days(root: JSONObject?, monday: LocalDate): Map<LocalDate, Day> {
        val list = root?.optJSONObject("data")?.list("days").orEmpty()
        return list.mapIndexed { n, d ->
            // the diary gives "20 октября" and no year, the timetable gives 20.10.2025
            val number = d.text("date").takeWhile { it.isDigit() }.takeIf { it.length in 1..2 }?.toInt()
            val date = dateOf(d.text("dateFormat")) ?: (0L..6L).map { monday.plusDays(it) }.firstOrNull { it.dayOfMonth == number } ?: monday.plusDays(n.toLong())
            val items = (if (d.has("subjects")) d.list("subjects") else d.list("schedule")).mapIndexed { i, o -> lesson(o, date, i) }
            date to Day(date, d.optBoolean("isHoliday"), items)
        }.toMap()
    }

    /** The diary knows homework and themes, the timetable knows rooms. */
    fun week(monday: LocalDate, diary: JSONObject?, table: JSONObject?): List<Day> {
        val a = days(diary, monday)
        val b = days(table, monday)
        return (0L..6L).map { monday.plusDays(it) }.map { date ->
            val one = a[date]
            val two = b[date]
            val spare = two?.lessons.orEmpty()
            val lessons = one?.lessons.orEmpty().ifEmpty { spare }.map { l ->
                val s = spare.firstOrNull { it.id == l.id } ?: spare.firstOrNull { it.from == l.from && it.subject == l.subject } ?: return@map l
                l.copy(room = l.room.ifBlank { s.room }, teacher = l.teacher.ifBlank { s.teacher }, theme = l.theme.ifBlank { s.theme }, homework = l.homework.ifBlank { s.homework })
            }
            Day(date, one?.holiday == true || two?.holiday == true, lessons.sortedBy { if (it.from < 0) 9999 else it.from })
        }
    }

    fun terms(root: JSONObject): List<Term> = root.optJSONObject("data")?.list("periods").orEmpty().mapNotNull {
        Term(it.optInt("period"), it.text("periodType").ifBlank { "quarter" }, dateOf(it.text("periodStart")) ?: return@mapNotNull null, dateOf(it.text("periodEnd")) ?: return@mapNotNull null, it.optBoolean("isCurrent"))
    }.distinctBy { it.number }.sortedBy { it.number }

    private val parts = listOf("formattedScore" to Kind.Plain, "sor" to Kind.Sor, "soch" to Kind.Soch, "po" to Kind.Mid)

    /** One list says which lesson belongs to which subject, the journal gives marks by lesson. */
    fun subjects(root: JSONObject, journals: List<JSONObject>): List<Subject> {
        val scores = HashMap<String, JSONObject>()
        for (j in journals) j.optJSONObject("data")?.let { d -> for (k in d.keys()) d.optJSONObject(k)?.let { scores[k] = it } }
        return root.optJSONArray("data").objects().map { s ->
            val name = s.text("subjectName").ifBlank { "Предмет" }
            val marks = ArrayList<Mark>()
            val misses = ArrayList<Miss>()
            for (l in s.list("schedules")) {
                val id = l.text("uuid")
                val e = scores[id] ?: continue
                val date = dateOf(l.text("date"))
                for ((key, kind) in parts) {
                    val p = e.optJSONObject(key) ?: continue
                    val value = p.number("mark") ?: continue
                    marks += Mark("$id-$key", id, name, date, kind, value, p.number("markMax")?.takeIf { it > 0 } ?: l.number("markMax")?.takeIf { it > 0 } ?: 10.0, plain(p.text("comment")))
                }
                e.text("attendance").takeIf { it.isNotBlank() && it != "was_in_class" }?.let { misses += Miss(date, why(it)) }
            }
            Subject(name, s.text("finalScore"), marks.sortedBy { it.date ?: LocalDate.MIN }, misses.sortedBy { it.date ?: LocalDate.MIN })
        }.sortedBy { it.name.lowercase() }
    }

    fun why(s: String) = when {
        "sick" in s -> "По болезни"
        "without" in s -> "Без причины"
        "late" in s -> "Опоздание"
        "due" in s -> "По уважительной причине"
        else -> "Не был на уроке"
    }

    fun year(root: JSONObject): List<YearRow> = root.optJSONObject("data")?.list("rows").orEmpty().map { r ->
        val a = r.optJSONObject("attestations") ?: JSONObject()
        val y = r.optJSONObject("yearScores") ?: JSONObject()
        val half = r.text("periodType").startsWith("half") || a.keys().asSequence().any { it.startsWith("half") }
        val keys = a.keys().asSequence().sorted().toList()
        YearRow(
            r.text("subjectName"), if (keys.isEmpty()) List(if (half) 2 else 4) { "" } else keys.map { a.text(it) },
            y.text("yearScore"), y.text("examScore"), y.text("finalScore"), r.optJSONObject("attendances")?.optInt("totalMissCount") ?: 0,
        )
    }.sortedBy { it.subject.lowercase() }

    /** The answer of the site to a login. For a parent the children come with a second request. */
    fun account(root: JSONObject, children: JSONObject? = null): Account? {
        val token = root.text("access_token")
        val u = root.optJSONObject("user_info") ?: return null
        if (token.isBlank()) return null
        val school = u.optJSONObject("school") ?: JSONObject()
        val years = school.list("eduYears")
        val now = years.firstOrNull { it.optBoolean("isCurrent") } ?: years.maxByOrNull { it.optInt("eduYear") }
        val schoolId = u.text("school_id").ifBlank { now?.text("schoolId").orEmpty() }
        val year = now?.optInt("eduYear") ?: yearOf(LocalDate.now())
        val kids = children?.optJSONObject("data")?.list("children").orEmpty().mapNotNull { c ->
            val i = c.optJSONObject("studentInfo") ?: return@mapNotNull null
            val y = c.optJSONObject("school")?.list("eduYears")?.firstOrNull { it.optBoolean("isCurrent") }
            val cls = i.optJSONObject("groupsByYear")?.text((y?.optInt("eduYear") ?: year).toString()).orEmpty()
            Pupil(i.text("studentUserId"), nice(i.text("studentName")), y?.text("schoolId").orEmpty().ifBlank { schoolId }, i.text("studentSchoolUuid"), "", groups(i), cls, parallel(cls))
        }
        val parent = "parent" in u.text("role").lowercase()
        val s = u.optJSONObject("studentInfo")
        val pupils = kids.ifEmpty {
            if (s == null || s.text("studentSchoolUuid").isBlank()) return null
            val g = u.optJSONObject("group") ?: JSONObject()
            val name = listOf(u.text("firstname"), u.text("surname")).filter { it.isNotBlank() }.joinToString(" ").ifBlank { s.text("fullname") }
            listOf(Pupil(u.text("userId"), nice(name), schoolId, s.text("studentSchoolUuid"), g.text("id"), groups(s), g.text("name"), g.optInt("parallel").takeIf { it > 0 } ?: parallel(g.text("name"))))
        }
        return Account(token, u.text("chatToken"), parent, school.text("name"), year, pupils)
    }

    fun isParent(root: JSONObject) = "parent" in root.optJSONObject("user_info")?.text("role").orEmpty().lowercase()
    private fun groups(o: JSONObject) = o.words("studentGroupUuids").ifEmpty { listOf(o.text("studentGroupUuid")).filter { it.isNotBlank() } }
    private fun parallel(name: String) = Regex("\\d+").find(name)?.value?.toInt() ?: 0
    private fun nice(name: String) = name.split(' ').filter { it.isNotBlank() }.joinToString(" ") { w -> if (w.all { !it.isLowerCase() }) w.lowercase().replaceFirstChar { it.uppercase() } else w }
}

/** 2026 is the school year 2026–2027. */
fun yearOf(d: LocalDate) = if (d.monthValue >= 8) d.year else d.year - 1
