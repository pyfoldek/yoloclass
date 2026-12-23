package org.pyfold.yoloclass

import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

fun LocalDate.monday(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Shows at once what the phone remembers and asks the site for news behind it. */
object Data {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var ready by mutableStateOf(false)
        private set
    var me by mutableStateOf<Account?>(null)
        private set
    val weeks = mutableStateMapOf<LocalDate, List<Day>>()
    val marks = mutableStateMapOf<Int, List<Subject>>()
    /** Marks by lesson, for the diary. */
    val scores = mutableStateMapOf<String, List<Mark>>()
    var terms by mutableStateOf(emptyList<Term>())
        private set
    var year by mutableStateOf<List<YearRow>?>(null)
        private set
    var news by mutableStateOf(emptySet<String>())
        private set
    var trouble by mutableStateOf<Trouble?>(null)
    var said by mutableStateOf<String?>(null)
    var busy by mutableIntStateOf(0)
        private set

    private val jobs = HashMap<String, Job>()
    private val asked = HashMap<String, Long>()
    private var opening: Job? = null

    val term: Term? get() = termOn(LocalDate.now())
    fun termOn(d: LocalDate) = terms.firstOrNull { d in it.from..it.to } ?: terms.lastOrNull { it.from <= d } ?: terms.firstOrNull()

    fun say(text: String) { said = text }

    /** Files of different children never mix. */
    private fun name(a: Account, what: String) = "${a.pupil.userId}/${a.year}/$what"
    private fun load(a: Account, what: String) = Safe.read(name(a, what))?.let { runCatching { JSONObject(it) }.getOrNull() }

    fun account(): Account? = Safe.read("me")?.let { runCatching { Account.load(JSONObject(it)) }.getOrNull() }?.takeIf { it.pupils.isNotEmpty() && it.token.isNotBlank() }
    private fun parseWeek(monday: LocalDate, o: JSONObject) = Parse.week(monday, o.optJSONObject("diary"), o.optJSONObject("table")).let { if (Mine.table.isEmpty() || monday < Mine.since) it else Table.week(it, Mine.table) }
    /** The own timetable has changed: the weeks are put together anew from what the phone has. */
    fun rearrange() {
        val a = me ?: return
        scope.launch {
            for (m in weeks.keys.toList()) withContext(Dispatchers.IO) { remembered(a, m) }?.let { weeks[m] = it }
            Widget.refresh()
        }
    }
    private fun parseMarks(o: JSONObject, t: Term) = Parse.subjects(o.optJSONObject("subjects") ?: JSONObject(), o.list("journals"), t)
    /** For the widget: only what is already here, no network. */
    fun remembered(a: Account, monday: LocalDate): List<Day>? = load(a, "week/$monday")?.let { parseWeek(monday, it) }

    fun names(a: Account) = Mine.load(name(a, "mine"))

    fun open(): Job = opening ?: scope.launch {
        val a = withContext(Dispatchers.IO) { account() }
        if (a != null) show(a)
        ready = true
    }.also { opening = it }

    private suspend fun show(a: Account) {
        val monday = LocalDate.now().monday()
        class First(val week: List<Day>?, val next: List<Day>?, val terms: List<Term>, val news: Set<String>)
        val f = withContext(Dispatchers.IO) {
            Mine.load(name(a, "mine"))
            First(remembered(a, monday), remembered(a, monday.plusWeeks(1)), load(a, "terms")?.let(Parse::terms).orEmpty(), load(a, "news")?.words("ids").orEmpty().toSet())
        }
        weeks.clear(); marks.clear(); scores.clear(); asked.clear(); year = null
        f.week?.let { weeks[monday] = it }
        f.next?.let { weeks[monday.plusWeeks(1)] = it }
        terms = f.terms
        news = f.news
        me = a
    }

    fun enter(a: Account) {
        scope.launch {
            forgetJobs()
            trouble = null
            withContext(Dispatchers.IO) { Safe.write("me", a.save().toString()) }
            show(a)
            Widget.refresh()
            Watch.plan()
        }
    }

    fun choose(n: Int) { me?.let { enter(it.copy(chosen = n)) } }

    fun leave() {
        val a = me
        scope.launch {
            forgetJobs()
            me = null
            weeks.clear(); marks.clear(); scores.clear(); terms = emptyList(); year = null; news = emptySet(); trouble = null
            clearSite()
            withContext(Dispatchers.IO) { if (a != null) Api.logout(a); Safe.wipe() }
            Mine.clear()
            Watch.plan()
            Widget.refresh()
        }
    }

    fun clearSite(then: () -> Unit = {}) {
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies { CookieManager.getInstance().flush(); then() }
    }

    private fun forgetJobs() { jobs.values.forEach { it.cancel() }; jobs.clear(); asked.clear() }

    /** One question at a time about one thing, and not again for a few minutes unless the person pulls the list. */
    private fun ask(key: String, force: Boolean, block: suspend (Account) -> Unit) {
        val a = me ?: return
        if (jobs[key]?.isActive == true) return
        if (!force && System.currentTimeMillis() - (asked[key] ?: 0) < 300_000) return
        asked[key] = System.currentTimeMillis()
        jobs[key] = scope.launch {
            busy++
            try {
                block(a)
                if (trouble?.login != true) trouble = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("yoloclass", key.substringBefore('/'), e)
                asked.remove(key)
                trouble = e as? Trouble ?: Trouble("Не получилось обновить")
            } finally {
                busy--
            }
        }
    }

    fun week(monday: LocalDate, force: Boolean = false) = ask("week/$monday", force) { a ->
        if (monday !in weeks) withContext(Dispatchers.IO) { remembered(a, monday) }?.let { weeks[monday] = it }
        val o = withContext(Dispatchers.IO) { fetchWeek(a, monday) }
        weeks[monday] = withContext(Dispatchers.Default) { parseWeek(monday, o) }
        if (monday <= LocalDate.now().plusDays(7)) Widget.refresh()
    }

    private suspend fun fetchWeek(a: Account, monday: LocalDate): JSONObject = coroutineScope {
        val table = async(Dispatchers.IO) { runCatching { Api.table(a, monday) } }
        val diary = async(Dispatchers.IO) { runCatching { Api.diary(a, monday) } }
        val t = table.await()
        val d = diary.await()
        // either of the two is enough to live on
        if (t.isFailure && d.isFailure) throw d.exceptionOrNull()!!
        JSONObject().put("diary", d.getOrNull()).put("table", t.getOrNull()).also { Safe.write(name(a, "week/$monday"), it.toString()); remember(a, monday) }
    }

    private suspend fun needTerms(a: Account, force: Boolean): List<Term> {
        if (terms.isNotEmpty() && !force) return terms
        val o = withContext(Dispatchers.IO) { Api.terms(a).also { Safe.write(name(a, "terms"), it.toString()) } }
        return Parse.terms(o).also { if (it.isNotEmpty()) terms = it }
    }

    fun terms(force: Boolean = false) = ask("terms", force) { a -> needTerms(a, true) }

    fun marks(number: Int? = null, force: Boolean = false) = ask("marks/${number ?: 0}", force) { a ->
        val list = needTerms(a, false)
        val t = list.firstOrNull { it.number == number } ?: termOn(LocalDate.now()) ?: return@ask
        val old = marks[t.number] ?: withContext(Dispatchers.IO) { load(a, "marks/${t.number}")?.let { parseMarks(it, t) } }
        if (old != null && t.number !in marks) put(t.number, old)
        val new = withContext(Dispatchers.IO) { fetchMarks(a, t, list) }
        if (old != null) addNews(a, fresh(old, new))
        put(t.number, new)
    }

    private fun put(n: Int, list: List<Subject>) {
        marks[n] = list
        scores.putAll(list.flatMap { it.marks }.groupBy { it.lesson })
    }

    private suspend fun fetchMarks(a: Account, t: Term, all: List<Term>): List<Subject> = coroutineScope {
        val from = if (t.type == "quarter" && t.number % 2 == 0) all.firstOrNull { it.number == t.number - 1 }?.from ?: t.from else t.from
        val subjects = async(Dispatchers.IO) { Api.subjects(a, t) }
        val journals = a.pupil.groups.map { g -> async(Dispatchers.IO) { runCatching { Api.journal(a, g, t, from) } } }.awaitAll()
        if (journals.isNotEmpty() && journals.all { it.isFailure }) throw journals.first().exceptionOrNull()!!
        val o = JSONObject().put("subjects", subjects.await()).put("journals", JSONArray(journals.mapNotNull { it.getOrNull() }))
        Safe.write(name(a, "marks/${t.number}"), o.toString())
        parseMarks(o, t)
    }

    private fun fresh(old: List<Subject>, new: List<Subject>): List<Mark> {
        val had = old.flatMap { it.marks }.map { it.id to it.value }.toSet()
        return new.flatMap { it.marks }.filter { (it.id to it.value) !in had }
    }

    private suspend fun addNews(a: Account, list: List<Mark>) {
        if (list.isEmpty()) return
        news = news + list.map { it.id }
        withContext(Dispatchers.IO) { saveNews(a, news) }
    }
    private fun saveNews(a: Account, ids: Set<String>) = Safe.write(name(a, "news"), JSONObject().put("ids", JSONArray(ids.toList())).toString())
    fun seen() { val a = me ?: return; news = emptySet(); scope.launch(Dispatchers.IO) { saveNews(a, emptySet()) } }

    fun year(force: Boolean = false) = ask("year", force) { a ->
        if (year == null) withContext(Dispatchers.IO) { load(a, "year") }?.let { year = Parse.year(it) }
        val o = withContext(Dispatchers.IO) { Api.year(a).also { Safe.write(name(a, "year"), it.toString()) } }
        year = Parse.year(o)
    }

    /** The background check. Returns what is new; the app may not be on the screen at all. */
    suspend fun look(): List<Mark> = withContext(Dispatchers.IO) {
        val a = account() ?: return@withContext emptyList()
        val now = LocalDate.now()
        val o = load(a, "terms") ?: Api.terms(a).also { Safe.write(name(a, "terms"), it.toString()) }
        val list = Parse.terms(o)
        val t = list.firstOrNull { now in it.from..it.to } ?: return@withContext emptyList()
        val old = load(a, "marks/${t.number}")?.let { parseMarks(it, t) }
        val new = fetchMarks(a, t, list)
        runCatching { fetchWeek(a, now.monday()) }
        val add = if (old == null) emptyList() else fresh(old, new)
        if (add.isNotEmpty()) {
            val ids = load(a, "news")?.words("ids").orEmpty().toSet() + add.map { it.id }
            saveNews(a, ids)
            withContext(Dispatchers.Main) { if (me != null) { news = ids; put(t.number, new) } }
        }
        add
    }

    /** Works of tomorrow, for the reminder. Only what the phone already has. */
    fun tomorrow(): List<Work> {
        val a = account() ?: return emptyList()
        if (me == null) names(a)
        val day = LocalDate.now().plusDays(1)
        val t = load(a, "terms")?.let(Parse::terms).orEmpty().firstOrNull { day in it.from..it.to }
        val list = t?.let { load(a, "marks/${it.number}")?.let { o -> parseMarks(o, it) } }.orEmpty()
        return soon(list, remembered(a, day.monday()).orEmpty(), day).filter { it.date == day }
    }

    /** Who is logged in to the account, and whether the password is still the one the school gave. */
    suspend fun visits(): Triple<List<Visit>, List<Visit>, Boolean> = withContext(Dispatchers.IO) {
        val a = me ?: throw Trouble("Сначала войди", login = true)
        coroutineScope {
            val now = async { Api.visits(a, "active-sessions") }
            val old = async { runCatching { Api.visits(a, "ended-sessions") }.getOrNull() }
            val weak = async { runCatching { Api.password(a).optJSONObject("data")?.optInt("defaultPass") == 1 }.getOrDefault(false) }
            Triple(Parse.visits(now.await()), old.await()?.let(Parse::visits).orEmpty().take(20), weak.await())
        }
    }

    fun report(done: (String) -> Unit) {
        val a = me ?: return
        val t = term
        scope.launch {
            val text = withContext(Dispatchers.IO) { t?.let { load(a, "marks/${it.number}") }?.let { o -> Parse.report(o.optJSONObject("subjects") ?: JSONObject(), o.list("journals")) } }
            if (text == null) say("Сначала открой оценки") else done("YoloClass ${BuildConfig.VERSION_NAME}, ${t?.title}\n$text")
        }
    }

    /** Search goes through the weeks that have been opened at least once. */
    @Synchronized
    private fun remember(a: Account, monday: LocalDate) {
        val list = load(a, "weeks")?.words("list").orEmpty()
        if (monday.toString() !in list) Safe.write(name(a, "weeks"), JSONObject().put("list", JSONArray(list + monday.toString())).toString())
    }

    suspend fun everything(): List<Day> = withContext(Dispatchers.IO) {
        val a = me ?: return@withContext emptyList()
        load(a, "weeks")?.words("list").orEmpty().mapNotNull { dateOf(it) }.sorted().flatMap { remembered(a, it).orEmpty() }
    }

    fun files(l: Lesson, done: (List<Pair<String, String>>) -> Unit) {
        val a = me ?: return
        scope.launch {
            busy++
            try {
                val o = withContext(Dispatchers.IO) { Api.files(a, l.homeworkId) }
                val list = o.optJSONObject("data")?.list("files").orEmpty().mapNotNull { f ->
                    val link = f.text("link").ifBlank { f.text("url") }
                    if (link.startsWith("https://")) f.text("name").ifBlank { "Файл" } to link else null
                }
                if (list.isEmpty()) say("Файлов нет") else done(list)
            } catch (e: Trouble) {
                say(e.message!!)
            } finally {
                busy--
            }
        }
    }
}

/** Works that are still ahead, both from the list of the term and from the diary. */
fun soon(list: List<Subject>, days: List<Day>, today: LocalDate): List<Work> {
    val have = list.flatMap { it.works }.map { it.lesson }.toSet()
    val near = days.flatMap { d -> d.lessons.filter { it.kind != Kind.Plain && it.id !in have }.map { Work(it.id, it.subject, d.date, it.kind, 0) } }
    return (list.flatMap { it.plans } + near).filter { it.date != null && it.date >= today }.distinctBy { it.id }.sortedBy { it.date }
}

/** What the person adds: done homework, own tasks, looks of subjects and goals. It never leaves the phone. */
object Mine {
    data class Task(val id: Long, val text: String, val date: LocalDate)
    data class Look(val title: String = "", val sign: String = "", val color: Int = -1, val goal: Int = 0)

    private var file = ""
    var done by mutableStateOf(emptySet<String>())
        private set
    var tasks by mutableStateOf(emptyList<Task>())
        private set
    val looks = mutableStateMapOf<String, Look>()
    /** The own timetable by the day of the week, from the week in which it was written: the past stays as it was. */
    var table by mutableStateOf(emptyMap<Int, String>())
        private set
    var since: LocalDate = LocalDate.MIN
        private set

    fun load(name: String) {
        file = name
        val o = Safe.read(name)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        done = o.words("done").toSet()
        tasks = o.list("tasks").mapNotNull { Task(it.optLong("id"), it.text("text"), dateOf(it.text("date")) ?: return@mapNotNull null) }
        table = o.optJSONObject("table")?.let { t -> t.keys().asSequence().mapNotNull { k -> k.toIntOrNull()?.let { it to t.optString(k) } }.toMap() }.orEmpty()
        since = dateOf(o.text("since")) ?: LocalDate.MIN
        looks.clear()
        o.optJSONObject("looks")?.let { l -> for (k in l.keys()) l.optJSONObject(k)?.let { looks[k] = Look(it.text("title"), it.text("sign"), it.optInt("color", -1), it.optInt("goal")) } }
    }

    private fun save() {
        val o = JSONObject().put("done", JSONArray(done.toList().takeLast(600)))
            .put("tasks", JSONArray(tasks.map { JSONObject().put("id", it.id).put("text", it.text).put("date", it.date.toString()) }))
            .put("table", JSONObject().also { t -> for ((k, v) in table) t.put(k.toString(), v) }).put("since", if (table.isEmpty()) "" else since.toString())
            .put("looks", JSONObject().also { l -> for ((k, v) in looks) l.put(k, JSONObject().put("title", v.title).put("sign", v.sign).put("color", v.color).put("goal", v.goal)) })
        val to = file
        if (to.isNotEmpty()) Data.scope.launch(Dispatchers.IO) { Safe.write(to, o.toString()) }
    }

    fun flip(id: String) { done = if (id in done) done - id else done + id; save() }
    fun add(text: String, date: LocalDate) { tasks = tasks + Task(System.currentTimeMillis(), text.trim(), date); save() }
    fun drop(t: Task) { tasks = tasks - t; save() }
    fun look(subject: String) = looks[subject] ?: Look()
    fun look(subject: String, l: Look) { looks[subject] = l; save() }
    fun table(week: Map<Int, String>) {
        if (table.isEmpty()) since = LocalDate.now().monday()
        table = week.filterValues { it.isNotBlank() }
        save()
    }
    fun clear() { file = ""; table = emptyMap(); since = LocalDate.MIN; done = emptySet(); tasks = emptyList(); looks.clear() }
}

fun titleOf(subject: String) = Mine.look(subject).title.ifBlank { subject }
