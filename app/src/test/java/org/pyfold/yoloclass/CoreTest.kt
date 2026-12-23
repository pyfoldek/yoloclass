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
        assertEquals(4, Grades.grade(84.9))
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
        val a = Demo.account()
        val terms = Parse.terms(Demo.terms(a))
        assertEquals(4, terms.size)
        assertNotNull(terms.firstOrNull { it.current })
        val t = terms.first()
        val list = Parse.subjects(Demo.subjects(t), listOf(Demo.journal(t)))
        assertTrue(list.flatMap { it.marks }.all { it.value <= it.max && it.date!! in t.from..t.to })
        val w = Parse.week(monday, Demo.diary(monday), null)
        assertEquals(5, w.count { it.lessons.isNotEmpty() })
        assertEquals(12, Parse.year(Demo.year()).size)
    }

    @Test fun `after the last bell the next day is shown`() {
        val w = Parse.week(monday, Demo.diary(monday), null)
        assertEquals(monday, nextDay(w, monday, 600)!!.date)
        assertEquals(monday.plusDays(1), nextDay(w, monday, 1000)!!.date)
        assertNull(nextDay(w, monday.plusDays(5), 600))
    }
}
