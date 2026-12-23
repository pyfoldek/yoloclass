package org.pyfold.yoloclass

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreTest {
    private val monday = LocalDate.of(2025, 10, 20)
    private val rules = Weights(25, 25, 50)
    private fun m(kind: Kind, value: Int, max: Int) = Grades.made(kind, value.toDouble(), max.toDouble())

    @Test fun `a week is put together from the diary and the timetable`() {
        val diary = JSONObject("""{"data":{"days":[{"day":"понедельник","date":"20 октября","isHoliday":false,"subjects":[
            {"scheduleUuid":"a","label":"Алгебра","homeworkUuid":"h","type":"soch","homeworkBody":"<p>№ 10 &amp; 11</p><p>учить</p>","hasFiles":true,"timeslot":"08:50 - 09:35","cabinet":null,"theme":"Тема","teacherFio":"И. А."},
            {"scheduleUuid":"b","label":"Физика","type":"regular","timeslot":"08:00 - 08:45","cabinet":null}]}]}}""")
        val table = JSONObject("""{"data":{"days":[{"dateFormat":"20.10.2025","schedule":[{"uuid":"a","label":"Алгебра","timeslot":"08:50 - 09:35","cabinet":"204"}]},
            {"dateFormat":"21.10.2025","isHoliday":true,"schedule":[]},{"dateFormat":"22.10.2025","schedule":[{"uuid":"c","label":"Химия","timeslot":"08:00 - 08:45"}]}]}}""")
        val w = Parse.week(monday, diary, table)
        assertEquals(7, w.size)
        assertEquals(listOf("Физика", "Алгебра"), w[0].lessons.map { it.subject })
        val l = w[0].lessons[1]
        assertEquals("204", l.room)
        assertEquals("№ 10 & 11\nучить", l.homework)
        assertEquals(Kind.Soch, l.kind)
        assertEquals(530 to 575, l.from to l.to)
        assertEquals("", w[0].lessons[0].room)
        assertTrue(w[1].holiday)
        assertEquals("Химия", w[2].lessons.single().subject)
    }

    @Test fun `marks find their subject by lesson`() {
        val subjects = JSONObject("""{"data":[{"subjectName":"Геометрия","finalScore":null,"schedules":[{"uuid":"1","date":"02.09.2025","markMax":10},{"uuid":"2","date":"04.09.2025","markMax":10},{"uuid":"3","date":"05.09.2025"}]}]}""")
        val journal = JSONObject("""{"data":{"1":{"attendance":"was_in_class","formattedScore":{"mark":9,"markMax":10,"comment":"Молодец"}},"2":{"sor":{"mark":"12","markMax":"15"},"formattedScore":{"mark":null}},"3":{"attendance":"missing_by_sick"},"чужой":{"soch":{"mark":1}}}}""")
        val s = Parse.subjects(subjects, listOf(journal, JSONObject("""{"data":[]}"""))).single()
        assertEquals("", s.final)
        assertEquals(listOf(Kind.Plain to 9.0, Kind.Sor to 12.0), s.marks.map { it.kind to it.value })
        assertEquals("Молодец", s.marks[0].note)
        assertEquals("По болезни", s.misses.single().why)
    }

    @Test fun `a login gives a pupil`() {
        val a = Parse.account(JSONObject("""{"success":true,"access_token":"t","user_info":{"surname":"Иванов","firstname":"Иван","userId":9,"role":"student","school":{"name":"Школа","eduYears":[{"schoolId":1,"eduYear":2025,"isCurrent":true},{"schoolId":1,"eduYear":2024}]},
            "studentInfo":{"studentSchoolUuid":"s","studentGroupUuids":["g1","g2"]},"school_id":1000001,"group":{"id":900001,"name":"7 В","parallel":7},"chatToken":"c"}}"""))!!
        assertEquals("Иван Иванов", a.pupil.name)
        assertEquals("1000001", a.pupil.schoolId)
        assertEquals(listOf("g1", "g2"), a.pupil.groups)
        assertEquals(2025, a.year)
        assertEquals(a, Account.load(JSONObject(a.save().toString())))
        assertNull(Parse.account(JSONObject("""{"success":false}""")))
        assertNull(Parse.account(JSONObject("""{"access_token":"t","user_info":{"role":"teacher"}}""")))
    }

    @Test fun `a parent gets the children`() {
        val login = JSONObject("""{"access_token":"t","user_info":{"role":"parent","school_id":5,"school":{"eduYears":[{"schoolId":5,"eduYear":2025,"isCurrent":true}]}}}""")
        val kids = JSONObject("""{"data":{"children":[{"studentInfo":{"studentName":"ИВАНОВ ИВАН","studentUserId":7,"studentSchoolUuid":"s","studentGroupUuids":["g"],"groupsByYear":{"2025":"7В"}},"school":{"eduYears":[{"schoolId":6,"eduYear":2025,"isCurrent":true}]}}]}}""")
        val a = Parse.account(login, kids)!!
        assertTrue(a.parent)
        assertEquals("Иванов Иван", a.pupil.name)
        assertEquals("6", a.pupil.schoolId)
        assertEquals(7, a.pupil.parallel)
    }

    @Test fun `a term is counted by the rules`() {
        val marks = listOf(m(Kind.Plain, 8, 10), m(Kind.Plain, 10, 10), m(Kind.Sor, 12, 15), m(Kind.Soch, 15, 20))
        assertEquals(0.25 * 90 + 0.25 * 80 + 0.5 * 75, Grades.total(marks, rules)!!, 1e-9)
        // without the last work the two others share the whole
        assertEquals(85.0, Grades.total(marks.dropLast(1), rules)!!, 1e-9)
        assertEquals(5, Grades.grade(85.0))
        assertEquals(5, Grades.grade(84.5))
        assertEquals(4, Grades.grade(84.4))
        assertNull(Grades.total(emptyList(), rules))
        // in the primary school there are only lessons and works
        assertEquals(70.0, Grades.total(listOf(m(Kind.Plain, 8, 10), m(Kind.Mid, 6, 10)), Weights(50, 50, 0, true))!!, 1e-9)
    }

    @Test fun `what is needed is the least that is enough`() {
        val marks = listOf(m(Kind.Plain, 8, 10), m(Kind.Sor, 12, 15))
        val need = Grades.need(marks, rules, Kind.Soch, 20, 5)!!
        assertEquals(18, need)
        assertTrue(Grades.total(marks + m(Kind.Soch, need, 20), rules)!! >= 85)
        assertTrue(Grades.total(marks + m(Kind.Soch, need - 1, 20), rules)!! < 85)
        assertNull(Grades.need(listOf(m(Kind.Plain, 2, 10), m(Kind.Sor, 3, 15)), rules, Kind.Soch, 20, 5))
        assertEquals(1, Grades.tens(listOf(m(Kind.Plain, 8, 10)), rules, 5))
    }

    @Test fun `the example goes the same way as real answers`() {
        val a = Sample.account()
        val terms = Parse.terms(Sample.terms(a))
        assertEquals(4, terms.size)
        assertNotNull(terms.firstOrNull { it.current })
        val t = terms.first()
        val list = Parse.subjects(Sample.subjects(t), listOf(Sample.journal(t)))
        assertTrue(list.flatMap { it.marks }.all { it.value <= it.max && it.date!! in t.from..t.to })
        val w = Parse.week(monday, Sample.diary(monday), null)
        assertEquals(5, w.count { it.lessons.isNotEmpty() })
        assertEquals(12, Parse.year(Sample.year()).size)
    }

    @Test fun `after the last bell the next day is shown`() {
        val w = Parse.week(monday, Sample.diary(monday), null)
        assertEquals(monday, nextDay(w, monday, 600)!!.date)
        assertEquals(monday.plusDays(1), nextDay(w, monday, 1000)!!.date)
        assertNull(nextDay(w, monday.plusDays(5), 600))
    }

    @Test fun `a field may be an object`() {
        val o = JSONObject("""{"a":{"id":null,"name":null,"number":null},"b":{"label":null},"c":{"id":3,"name":null,"number":"204"},"d":null,"e":5}""")
        assertEquals(listOf("", "", "204", "", "5"), listOf("a", "b", "c", "d", "e").map(o::text))
        assertEquals("", homework("Қарастырылмаған."))
        assertEquals("", homework("<p>-</p>"))
        assertEquals("№10.14; 83 бет", homework("№10.14; 83 бет"))
    }

    @Test fun `a second group does not wipe the works of the first`() {
        val term = Term(2, "quarter", LocalDate.of(2025, 11, 1), LocalDate.of(2025, 12, 31), true)
        val subjects = JSONObject("""{"data":[{"subjectId":7,"subjectName":"Химия","schedules":[{"uuid":"1","date":"02.12.2025","type":"sor","markMax":15},{"uuid":"2","date":"20.12.2025","type":"soch","markMax":25}]}]}""")
        val one = JSONObject("""{"data":{"1":{"sor":{"mark":12,"markMax":15},"soch":{"mark":null}},"x":{"soch":{"mark":20,"markMax":25,"subjectId":7,"date":"19.12.2025"}},"old":{"sor":{"mark":3,"markMax":15,"subjectId":7,"date":"10.10.2025"}}}}""")
        val two = JSONObject("""{"data":{"1":{"sor":{"mark":null},"soch":null}}}""")
        for (order in listOf(listOf(one, two), listOf(two, one))) {
            val s = Parse.subjects(subjects, order, term).single()
            assertEquals(listOf(Kind.Sor to 12.0, Kind.Soch to 20.0), s.works.map { it.kind to it.value })
            assertEquals(listOf("2"), s.plans.map { it.id })
            assertEquals(1, soon(listOf(s), emptyList(), LocalDate.of(2025, 12, 20)).size)
            assertTrue(soon(listOf(s), emptyList(), LocalDate.of(2025, 12, 21)).isEmpty())
        }
        val report = Parse.report(subjects, listOf(one, two))
        assertTrue("sor=2" in report)
        assertTrue("Химия" !in report && "19.12" !in report)
    }

    @Test fun `the own timetable puts lessons in order`() {
        fun l(id: String, name: String, n: Int) = Lesson(id, name, 480 + n * 50, 525 + n * 50, homework = "дз $id")
        val thursday = monday.plusDays(3)
        val site = Day(thursday, false, listOf(l("a", "Биология", 0), l("b", "Казахская литература", 1), l("c", "Иностранный язык", 2), l("d", "Алгебра", 3), l("e", "Химиядан өздік жұмыс", 4), l("f", "Кружок", 6)))
        val text = "Бейсенбі:\n1. алгебра АХ220\nқазақ т. 314\nшет. тілі 324/307\nкөркем еңбек 110\nбиология 207\nхимия өзд.жұм. 208\n\nЖұма\nфизика 200"
        val own = Table.split(text)
        assertEquals(setOf(4, 5), own.keys)
        assertEquals(own, Table.split(Table.join(own)))
        val d = Table.week(listOf(site, Day(thursday.plusDays(1), true, emptyList())), own)
        assertEquals(listOf("d", "b", "c", "own-$thursday-3", "a", "e", "f"), d[0].lessons.map { it.id })
        assertEquals(listOf("АХ220", "314", "324/307", "110", "207", "208", ""), d[0].lessons.map { it.room })
        assertEquals("дз d", d[0].lessons[0].homework)
        assertEquals(listOf(480, 530, 580, 630, 680, 780), d[0].lessons.map { it.from }.take(6))
        assertTrue(d[1].lessons.isEmpty())
        assertEquals("Алгебра", Table.lines("алгебра").single().name)
        assertTrue(Table.split("алгебра 220\nфизика").isEmpty())
    }

    @Test fun `visits are read`() {
        val v = Parse.visits(JSONObject("""{"data":{"currentSessionId":5,"rows":[{"id":{"label":5},"time":{"label":"01:14","additional":"19.06.2026"},"ip":{"label":"192.0.2.1"},"device":{"type":"Мобильный телефон","os":"Android 15"},"info":{"label":"Chrome 149"},"exitTime":null}]}}""")).single()
        assertEquals(Visit("Android 15, Chrome 149", "19.06.2026 в 01:14", "192.0.2.1", true), v)
    }

    @Test fun `subjects get their icons in both languages`() {
        for ((a, b) in listOf("Алгебра" to "алгебра", "Казахский язык" to "қазақ т.", "Иностранный язык" to "шет. тілі", "Информатика" to "инф", "Физика" to "физика әлемінде", "Физическая культура" to "дене шынықтыру", "История Казахстана" to "қазақстан тарих", "Казахская литература" to "қазақ әдеб."))
            assertEquals(a, signOf(a)!!.icon, signOf(b)!!.icon)
        assertTrue(signOf("Физика")!!.icon != signOf("Физическая культура")!!.icon)
    }
}
