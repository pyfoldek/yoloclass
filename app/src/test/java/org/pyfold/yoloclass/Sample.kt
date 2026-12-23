package org.pyfold.yoloclass

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.random.Random

/** An invented pupil for the tests only. The answers look like those of the site. */
object Sample {
    private class S(val name: String, val room: String, val teacher: String, val level: Int, vararg val work: Pair<String, String>)

    private val all = listOf(
        S("Алгебра", "204", "Ахметова Гульнара Сериковна", 8, "Квадратные уравнения" to "§ 14, № 312–316, выучить формулу дискриминанта", "Теорема Виета" to "§ 15, № 330, 332"),
        S("Физика", "310", "Ким Виктор Андреевич", 9, "Закон Ома" to "Задачи 1–5 после параграфа", "Последовательное соединение" to "§ 22, лабораторная в тетради"),
        S("Қазақ тілі", "118", "Нұрланова Айгерім Болатқызы", 7, "Сын есім" to "12-жаттығу, жаңа сөздерді жаттау", "Етістік" to "Эссе «Менің қалам», 80 сөз"),
        S("Русская литература", "215", "Соколова Ирина Павловна", 9, "Лирика Пушкина" to "Выучить «К Чаадаеву»", "Капитанская дочка" to "Главы 3–5, вопросы на странице 118"),
        S("Английский язык", "302", "Омарова Динара Ерлановна", 8, "Present Perfect" to "Workbook p. 34, ex. 2, 3", "Travelling" to "Words for unit 4"),
        S("История Казахстана", "121", "Сапаров Ерлан Маратович", 10, "Абылай хан" to "§ 18, таблица реформ", "Казахское ханство в XVIII веке" to "Карта, § 17"),
        S("Химия", "312", "Литвинова Ольга Юрьевна", 6, "Кислоты" to "§ 11, уравнения 1–4", "Соли" to ""),
        S("Биология", "308", "Есенова Мадина Кайратовна", 8, "Кровообращение" to "Рисунок сердца с подписями", "Дыхание" to "§ 20"),
        S("География", "220", "Тлеубаев Арман Даулетович", 9, "Климат Евразии" to "", "Реки Казахстана" to "Контурная карта"),
        S("Информатика", "401", "Пак Алексей Игоревич", 10, "Циклы в Python" to "Программа с циклом while", "Списки" to ""),
        S("Геометрия", "204", "Ахметова Гульнара Сериковна", 7, "Площадь трапеции" to "№ 480, 481", "Теорема Пифагора" to "Доказательство, № 498"),
        S("Физкультура", "Спортзал", "Бондарь Сергей Олегович", 10, "Баскетбол" to "", "Волейбол" to ""),
    )
    private val week = listOf(listOf(0, 1, 2, 3, 4, 11), listOf(5, 6, 10, 9, 4), listOf(0, 7, 2, 8, 3, 1), listOf(10, 5, 4, 6, 0, 9), listOf(2, 0, 7, 3, 11))
    private val bells = listOf("08:00 - 08:45", "08:50 - 09:35", "09:50 - 10:35", "10:50 - 11:35", "11:40 - 12:25", "12:30 - 13:15")

    fun account(): Account {
        val year = yearOf(LocalDate.now())
        return Account("t", "c", false, "Школа-лицей № 1", year, listOf(Pupil("0", "Алия Серикова", "0", "0", "0", listOf("0"), "8 А", 8)))
    }

    private fun id(d: LocalDate, n: Int) = "s-$d-$n"
    private fun chance(d: LocalDate, n: Int) = Random(d.toEpochDay() * 31 + n)
    private fun type(d: LocalDate, n: Int): String { val r = chance(d, n).nextInt(100); return if (d.dayOfMonth in 18..24 && r < 22) "soch" else if (r in 40..52) "sor" else "regular" }

    fun diary(monday: LocalDate): JSONObject {
        val days = (0L..6L).map { monday.plusDays(it) }.map { d ->
            JSONObject().put("dateFormat", d.dotted()).put("isHoliday", false).put("subjects", JSONArray(week.getOrNull(d.dayOfWeek.value - 1).orEmpty().mapIndexed { n, s ->
                val w = all[s].work[(d.toEpochDay() / 7 % 2).toInt()]
                JSONObject().put("scheduleUuid", id(d, n)).put("label", all[s].name).put("type", type(d, n)).put("timeslot", bells[n]).put("cabinet", JSONObject().put("id", JSONObject.NULL).put("name", JSONObject.NULL).put("number", if (s % 3 == 0) all[s].room else JSONObject.NULL))
                    .put("teacherFio", all[s].teacher).put("theme", w.first).put("homeworkBody", w.second).put("hasFiles", false)
            }))
        }
        return JSONObject().put("data", JSONObject().put("days", JSONArray(days)))
    }

    fun terms(a: Account): JSONObject {
        val y = a.year
        val now = LocalDate.now()
        val spans = listOf(LocalDate.of(y, 9, 1) to LocalDate.of(y, 10, 31), LocalDate.of(y, 11, 1) to LocalDate.of(y, 12, 31), LocalDate.of(y + 1, 1, 1) to LocalDate.of(y + 1, 3, 25), LocalDate.of(y + 1, 3, 26) to LocalDate.of(y + 1, 8, 31))
        return JSONObject().put("data", JSONObject().put("periods", JSONArray(spans.mapIndexed { n, (from, to) ->
            JSONObject().put("period", n + 1).put("periodType", "quarter").put("periodStart", from.dotted()).put("periodEnd", to.dotted()).put("isCurrent", now in from..to)
        })))
    }

    private fun lessons(t: Term) = generateSequence(t.from) { it.plusDays(1) }.takeWhile { it <= t.to }.flatMap { d -> week.getOrNull(d.dayOfWeek.value - 1).orEmpty().mapIndexed { n, s -> Triple(d, n, s) } }

    fun subjects(t: Term): JSONObject {
        val by = lessons(t).groupBy { it.third }
        val over = LocalDate.now() > t.to
        return JSONObject().put("data", JSONArray(all.mapIndexed { s, x ->
            JSONObject().put("subjectName", x.name).put("finalScore", if (over) (if (x.level >= 9) "5" else if (x.level >= 7) "4" else "3") else JSONObject.NULL)
                .put("schedules", JSONArray(by[s].orEmpty().map { (d, n, _) -> JSONObject().put("uuid", id(d, n)).put("date", d.dotted()).put("markMax", 10).put("type", type(d, n)) }))
        }))
    }

    fun journal(t: Term): JSONObject {
        val now = LocalDate.now()
        val data = JSONObject()
        for ((d, n, s) in lessons(t)) {
            if (d > now) break
            val r = chance(d, n + 50)
            val kind = type(d, n)
            val level = all[s].level
            val e = JSONObject().put("attendance", if (r.nextInt(100) < 3) "missing_by_sick" else "was_in_class")
            fun mark(max: Int) = JSONObject().put("mark", ((level + r.nextInt(-2, 2)) * max / 10.0).toInt().coerceIn(1, max)).put("markMax", max)
            when {
                kind == "soch" -> e.put("soch", mark(25))
                kind == "sor" -> e.put("sor", mark(15))
                r.nextInt(100) < 45 -> e.put("formattedScore", mark(10).put("comment", if (r.nextInt(5) == 0) "Хорошо, но следи за оформлением" else ""))
            }
            data.put(id(d, n), e)
        }
        return JSONObject().put("data", data)
    }

    fun year(): JSONObject = JSONObject().put("data", JSONObject().put("rows", JSONArray(all.map { x ->
        val g = if (x.level >= 9) "5" else if (x.level >= 7) "4" else "3"
        JSONObject().put("subjectName", x.name).put("periodType", "quarter").put("attendances", JSONObject().put("totalMissCount", x.level % 4))
            .put("attestations", JSONObject().put("quarter1", g).put("quarter2", JSONObject.NULL).put("quarter3", JSONObject.NULL).put("quarter4", JSONObject.NULL))
    })))
}
