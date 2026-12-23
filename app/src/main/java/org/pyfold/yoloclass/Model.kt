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
/** A work on a section or a term that is in the timetable but has no mark yet. */
data class Work(val id: String, val subject: String, val date: LocalDate?, val kind: Kind, val max: Int)
data class Subject(val name: String, val final: String, val marks: List<Mark>, val misses: List<Miss>, val plans: List<Work> = emptyList()) {
    val works get() = marks.filter { it.kind != Kind.Plain }
}
data class Term(val number: Int, val type: String, val from: LocalDate, val to: LocalDate, val current: Boolean) {
    val title get() = if (type == "quarter") "$number четверть" else "$number полугодие"
}
data class Visit(val device: String, val time: String, val ip: String, val now: Boolean)
data class YearRow(val subject: String, val terms: List<String>, val year: String, val exam: String, val final: String, val missed: Int)

/** Whose diary it is: the pupil's own or that of a child of a parent. */
data class Pupil(val userId: String, val name: String, val schoolId: String, val schoolUuid: String, val groupId: String, val groups: List<String>, val className: String, val parallel: Int)

data class Account(
    val token: String, val chat: String, val parent: Boolean, val school: String, val year: Int,
    val pupils: List<Pupil>, val chosen: Int = 0,
) {
    val pupil get() = pupils[chosen.coerceIn(pupils.indices)]

    fun save() = JSONObject().put("token", token).put("chat", chat).put("parent", parent).put("school", school).put("year", year).put("chosen", chosen)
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
            o.optInt("chosen"),
        )
    }
}

// ---- reading JSON without surprises: null, numbers in quotes and lists instead of objects all happen ----

private val inner = listOf("label", "name", "title", "number", "value")
/** The same field may be a word in one school and {"id":…,"name":…} in another. */
fun JSONObject.text(key: String): String = when (val v = opt(key)) {
    null, JSONObject.NULL, is JSONArray -> ""
    is JSONObject -> inner.firstNotNullOfOrNull { v.text(it).ifBlank { null } }.orEmpty()
    else -> v.toString().trim()
}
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

private val nothing = setOf("қарастырылмаған", "берілмеген", "берілмейді", "жоқ", "нет", "не задано", "не предусмотрено", "без задания", "без домашнего задания", "үй тапсырмасы жоқ")
/** "Not planned" written by a teacher is not homework. */
fun homework(s: String): String = plain(s).let { t -> if (t.lowercase().trim(' ', '.', '!', '-', '–', '—').let { it.isEmpty() || it in nothing }) "" else t }

object Parse {
    private val clock = Regex("(\\d{1,2}):(\\d{2})")

    private fun lesson(o: JSONObject, date: LocalDate, n: Int): Lesson {
        val t = clock.findAll(o.text("timeslot")).map { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }.toList()
        return Lesson(
            o.text("scheduleUuid").ifBlank { o.text("uuid") }.ifBlank { "$date-$n" },
            o.text("label").ifBlank { o.text("subjectName") }.ifBlank { o.text("subject") }.ifBlank { "Урок" },
            t.getOrElse(0) { -1 }, t.getOrElse(1) { -1 },
            o.text("cabinet"), o.text("teacherFio"), plain(o.text("theme")), homework(o.text("homeworkBody")), o.text("homeworkUuid"),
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
    fun subjects(root: JSONObject, journals: List<JSONObject>, term: Term? = null): List<Subject> {
        val scores = merge(journals)
        val known = root.optJSONArray("data").objects().flatMap { it.list("schedules") }.map { it.text("uuid") }.toSet()
        return root.optJSONArray("data").objects().map { s ->
            val name = s.text("subjectName").ifBlank { "Предмет" }
            val marks = ArrayList<Mark>()
            val misses = ArrayList<Miss>()
            val plans = ArrayList<Work>()
            for (l in s.list("schedules")) {
                val id = l.text("uuid")
                val date = dateOf(l.text("date"))
                val type = Kind.of(l.text("type"))
                val e = scores[id]
                if (type != Kind.Plain && parts.none { (key, kind) -> kind == type && e?.optJSONObject(key)?.number("mark") != null }) plans += Work(id, name, date, type, l.number("markMax")?.toInt() ?: 0)
                if (e == null) continue
                for ((key, kind) in parts) {
                    val p = e.optJSONObject(key) ?: continue
                    val value = p.number("mark") ?: continue
                    marks += Mark("$id-$key", id, name, date, kind, value, p.number("markMax")?.takeIf { it > 0 } ?: l.number("markMax")?.takeIf { it > 0 } ?: 10.0, plain(p.text("comment")))
                }
                e.text("attendance").takeIf { it.isNotBlank() && it != "was_in_class" }?.let { misses += Miss(date, why(it)) }
            }
            // a mark whose lesson is not in the list still says which subject it is for
            val subject = s.text("subjectId")
            if (subject.isNotBlank() && term != null) for ((id, e) in scores) {
                if (id in known) continue
                for ((key, kind) in parts) {
                    val p = e.optJSONObject(key)?.takeIf { it.text("subjectId") == subject } ?: continue
                    val value = p.number("mark") ?: continue
                    val date = dateOf(p.text("date").ifBlank { e.text("date") })?.takeIf { it in term.from..term.to } ?: continue
                    marks += Mark("$id-$key", id, name, date, kind, value, p.number("markMax")?.takeIf { it > 0 } ?: 10.0, plain(p.text("comment")))
                }
            }
            val final = s.text("finalScore")
            val shown = when (s.text("scoreType")) { "no_score" -> ""; "credit" -> when (final) { "1" -> "Зачёт"; "0" -> "Незачёт"; else -> "" }; else -> final }
            Subject(name, shown, marks.sortedBy { it.date ?: LocalDate.MIN }, misses.sortedBy { it.date ?: LocalDate.MIN }, plans.sortedBy { it.date ?: LocalDate.MAX })
        }.sortedBy { it.name.lowercase() }
    }

    /** A pupil may be in several groups, and an empty field of one must not wipe a mark from another. */
    private fun merge(journals: List<JSONObject>): Map<String, JSONObject> {
        val all = LinkedHashMap<String, JSONObject>()
        for (j in journals) {
            val d = j.optJSONObject("data") ?: continue
            for (k in d.keys()) {
                val e = d.optJSONObject(k) ?: continue
                val old = all[k]
                if (old == null) { all[k] = e; continue }
                val both = JSONObject(old.toString())
                for (f in e.keys()) {
                    val has = both.optJSONObject(f)
                    if (if (has != null) has.number("mark") == null && e.optJSONObject(f)?.number("mark") != null else both.isNull(f)) both.put(f, e.opt(f))
                }
                all[k] = both
            }
        }
        return all
    }

    /** What the answers are made of, for a bug report: names of fields and counts, never names of people or marks. */
    fun report(root: JSONObject, journals: List<JSONObject>): String {
        val word = Regex("[A-Za-z_]{1,40}")
        fun shape(o: JSONObject, deep: Int): String = o.keys().asSequence().filter { word.matches(it) }.sorted().joinToString(", ", "{", "}") { k ->
            k + ":" + when (val v = o.opt(k)) { null, JSONObject.NULL -> "null"; is JSONObject -> if (deep > 0) shape(v, deep - 1) else "{}"; is JSONArray -> "[${v.length()}]"; is Number -> "number"; is Boolean -> "bool"; else -> "text" }
        }
        val subjects = root.optJSONArray("data").objects()
        val lessons = subjects.flatMap { it.list("schedules") }
        val all = merge(journals)
        val ids = lessons.map { it.text("uuid") }.toSet()
        return buildString {
            appendLine("Предметов ${subjects.size}, занятий ${lessons.size}, журналов ${journals.size}, записей ${all.size}, без занятия ${all.keys.count { it !in ids }}")
            appendLine("Занятия: " + lessons.groupingBy { it.text("type").takeIf(word::matches) ?: "?" }.eachCount())
            appendLine("С оценкой: " + parts.map { it.first }.associateWith { k -> all.values.count { it.optJSONObject(k)?.number("mark") != null } })
            subjects.firstOrNull()?.let { appendLine("Предмет: " + shape(it, 1)) }
            lessons.map { shape(it, 1) }.distinct().take(4).forEach { appendLine("Занятие: $it") }
            all.values.map { shape(it, 1) }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).forEach { appendLine("Запись ×${it.value}: ${it.key}") }
        }.trim()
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

    fun visits(root: JSONObject): List<Visit> {
        val d = root.optJSONObject("data") ?: return emptyList()
        return d.list("rows").map { r ->
            val device = r.optJSONObject("device") ?: JSONObject()
            Visit(
                listOf(device.text("os").ifBlank { device.text("type") }, r.text("info")).filter { it.isNotBlank() }.joinToString(", ").ifBlank { "Неизвестное устройство" },
                listOf(r.optJSONObject("time")?.text("additional").orEmpty(), r.text("time")).filter { it.isNotBlank() }.joinToString(" в "),
                r.text("ip"), r.text("id").let { it.isNotBlank() && it == d.text("currentSessionId") },
            )
        }
    }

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
