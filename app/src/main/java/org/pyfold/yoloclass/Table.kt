package org.pyfold.yoloclass

/**
 * The person's own order of lessons. Some schools fill the site in the wrong order, so the order and the rooms come from here,
 * and homework, themes and marks stay with the lessons of the site.
 */
object Table {
    data class Entry(val name: String, val room: String)

    private val place = Regex("^\\p{L}{0,3}\\d{1,3}(/\\p{L}{0,3}\\d{0,3})*$")
    private val count = Regex("^\\d{1,2}[.)]\\s*")
    private val days = listOf(
        setOf("понедельник", "пн", "дүйсенбі", "дс"), setOf("вторник", "вт", "сейсенбі", "сс"), setOf("среда", "ср", "сәрсенбі"),
        setOf("четверг", "чт", "бейсенбі", "бс"), setOf("пятница", "пт", "жұма", "жм"), setOf("суббота", "сб", "сенбі"),
    )
    val names = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота")

    fun lines(text: String): List<Entry> = text.lines().map { it.trim().replace(count, "") }.filter { it.isNotEmpty() }.map { s ->
        val last = s.substringAfterLast(' ', "")
        val name = if (place.matches(last)) s.substringBeforeLast(' ').trim() else s
        Entry(name.replaceFirstChar { it.uppercase() }, if (name === s) "" else last)
    }

    /** A whole week in one text, with the names of days on their own lines. Empty when there are no such lines. */
    fun split(text: String): Map<Int, String> {
        val all = LinkedHashMap<Int, MutableList<String>>()
        var now: MutableList<String>? = null
        for (l in text.lines()) {
            val n = days.indexOfFirst { l.lowercase().trim(' ', ':', '.') in it }
            if (n >= 0) now = all.getOrPut(n + 1) { ArrayList() } else if (l.isNotBlank()) now?.add(l.trim())
        }
        return all.mapValues { it.value.joinToString("\n") }.filterValues { it.isNotEmpty() }
    }

    fun join(week: Map<Int, String>) = week.toSortedMap().filterValues { it.isNotBlank() }.map { (n, t) -> names[n - 1] + "\n" + t.trim() }.joinToString("\n\n")

    /** The same subject is called differently on paper and on the site, often in another language: exact kind and a wider family. */
    private val kinds = listOf(
        Triple("kl", "k", listOf("қазақ әдеб", "казахская лит")), Triple("kt", "k", listOf("қазақ т", "казахский яз")),
        Triple("rl", "r", listOf("орыс әдеб", "русская лит")), Triple("ru", "r", listOf("орыс т", "русский яз")),
        Triple("ict", "ict", listOf("ict")), Triple("en", "en", listOf("шет", "иностр", "англ", "ағылш", "english")),
        Triple("al", "al", listOf("алгебр")), Triple("ge", "ge", listOf("геометр")), Triple("ma", "ma", listOf("матем")), Triple("gg", "gg", listOf("географ")),
        Triple("in", "in", listOf("инф")), Triple("sp", "s", listOf("спорт")), Triple("pe", "s", listOf("дене ш", "физическая культ", "физкульт")),
        Triple("fa", "p", listOf("физика әлем", "мире физик")), Triple("fp", "p", listOf("физ.есеп", "физикалық есеп", "по физике")), Triple("ph", "p", listOf("физик")),
        Triple("cs", "c", listOf("химиядан", "химия өз", "по химии")), Triple("ch", "c", listOf("хими")), Triple("bi", "bi", listOf("биол")),
        Triple("wh", "h", listOf("дүниежүзі", "всемирн")), Triple("kh", "h", listOf("қазақстан тарих", "история казах")),
        Triple("la", "la", listOf("құқық", "основы прав")), Triple("ar", "ar", listOf("көркем еңбек", "художественный тр")),
        Triple("sz", "sz", listOf("сөз")), Triple("gr", "gr", listOf("граммат")), Triple("to", "to", listOf("топоним")),
        Triple("or", "or", listOf("заң және", "закон и поряд")), Triple("sa", "sa", listOf("қауіпсіз", "безопасн")),
    )
    private fun kind(s: String): Pair<String, String> {
        val t = s.lowercase()
        return kinds.firstOrNull { k -> k.third.any { it in t } }?.let { it.first to it.second } ?: t.take(6).let { it to it }
    }

    fun week(days: List<Day>, own: Map<Int, String>): List<Day> {
        val bells = days.map(::times).maxByOrNull { it.size }.orEmpty()
        return days.map { d -> arrange(d, lines(own[d.date.dayOfWeek.value].orEmpty()), bells) }
    }

    private fun times(d: Day) = d.lessons.filter { it.from >= 0 }.map { it.from to it.to }.distinct().sortedBy { it.first }

    /** A day without lessons on the site is a holiday and stays empty. */
    private fun arrange(day: Day, own: List<Entry>, bells: List<Pair<Int, Int>>): Day {
        if (own.isEmpty() || day.lessons.isEmpty()) return day
        val left = day.lessons.toMutableList()
        val found = arrayOfNulls<Lesson>(own.size)
        for (wide in listOf(false, true)) for ((n, e) in own.withIndex()) {
            if (found[n] != null) continue
            val k = kind(e.name)
            val l = left.firstOrNull { kind(it.subject).let { o -> if (wide) o.second == k.second else o.first == k.first } } ?: continue
            found[n] = l
            left -= l
        }
        val here = times(day)
        val last = here.lastOrNull()?.first ?: -1
        fun slot(n: Int) = here.getOrNull(n) ?: bells.getOrNull(n)?.takeIf { it.first > last } ?: (-1 to -1)
        val list = own.mapIndexed { n, e ->
            val (from, to) = slot(n)
            val l = found[n] ?: Lesson("own-${day.date}-$n", e.name, from, to)
            l.copy(from = from, to = to, room = e.room.ifBlank { l.room })
        }
        // what the paper doesn't know is not lost, it only goes to the end
        return day.copy(lessons = list + left.mapIndexed { n, l -> val (from, to) = slot(own.size + n); l.copy(from = from, to = to) })
    }
}
