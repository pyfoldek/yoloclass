package org.pyfold.yoloclass

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import org.pyfold.yoloclass.design.*
import java.time.LocalDate

@Composable
fun MarksScreen() {
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    val number = if (chosen >= 0) chosen else Data.term?.number ?: 1
    val whole = chosen == 0
    LaunchedEffect(Data.me, chosen) { if (whole) Data.year() else Data.marks(chosen.takeIf { it > 0 }) }
    val w = Grades.rules(Data.me?.pupil?.parallel ?: 0)
    val list = Data.marks[number]
    Pull({ if (whole) Data.year(true) else Data.marks(chosen.takeIf { it > 0 }, true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = room(true), verticalArrangement = Arrangement.spacedBy(LocalForm.current.space(6))) {
            item("title") { Title("Оценки") { Corner() } }
            item("terms") {
                LazyRow(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(Data.terms) { t -> Chip(t.title, !whole && t.number == number) { chosen = t.number } }
                    item { Chip("Год", whole) { chosen = 0 } }
                }
            }
            item("banner") { Banner() }
            if (whole) {
                val rows = Data.year
                if (rows == null) item { Empty(R.drawable.ic_refresh, if (Data.trouble == null) "Загружаю итоги" else "Итоги не загрузились") }
                else items(rows, { it.subject }) { YearCard(it) }
                return@LazyColumn
            }
            if (list == null) { item { Empty(R.drawable.ic_refresh, if (Data.trouble == null) "Загружаю оценки" else "Оценки не загрузились") }; return@LazyColumn }
            val with = list.map { it to Grades.total(it.marks, w) }
            if (with.any { it.second != null }) item("sum") { Summary(with.mapNotNull { it.second }, list) }
            item("sort") {
                Row(Modifier.padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) { listOf("По алфавиту", "Слабые", "Новые").forEachIndexed { n, t -> Chip(t, Prefs.sort == n) { Prefs.sort = n } } }
            }
            val sorted = when (Prefs.sort) {
                1 -> with.sortedBy { it.second ?: 101.0 }
                2 -> with.sortedByDescending { p -> p.first.marks.mapNotNull { it.date }.maxOrNull() ?: LocalDate.MIN }
                else -> with
            }
            items(sorted, { it.first.name }) { (s, p) -> SubjectRow(s, p, Modifier.animateItem()) { Nav.go(Screen.About(s.name, number)) } }
        }
    }
}

@Composable
private fun Summary(totals: List<Double>, list: List<Subject>) {
    val c = MaterialTheme.colorScheme
    val grades = totals.map { Grades.grade(it) }
    val miss = list.sumOf { it.misses.size }
    Column(Modifier.fillMaxWidth().clip(LocalForm.current.shape(36)).background(c.primaryContainer).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Средний балл", color = c.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
                Text(hidden(String.format(RU, "%.2f", grades.average())), color = c.onPrimaryContainer, style = MaterialTheme.typography.displaySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(hidden(percent(totals.average())), color = c.onPrimaryContainer, style = MaterialTheme.typography.titleLarge)
                if (miss > 0) Text(plural(miss, "пропуск", "пропуска", "пропусков"), color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (!Prefs.hide) Row(Modifier.fillMaxWidth().height(40.dp), Arrangement.spacedBy(4.dp)) {
            for (g in 5 downTo 2) {
                val n = grades.count { it == g }
                if (n == 0) continue
                val (back, ink) = gradeColors(if (g == 2) 0.0 else Grades.floor(g))
                Box(Modifier.weight(n.toFloat()).fillMaxHeight().clip(LocalForm.current.shape(14)).background(back).semantics { contentDescription = "Оценка $g: ${plural(n, "предмет", "предмета", "предметов")}" }, Alignment.Center) {
                    Text(if (n > 1) "$g × $n" else "$g", Modifier.clearAndSetSemantics { }, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun SubjectRow(s: Subject, p: Double?, modifier: Modifier, onClick: () -> Unit) {
    val form = LocalForm.current
    Tile(modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 12.dp, vertical = form.space(11)), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Face(s.name)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(titleOf(s.name), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val last = s.marks.takeLast(7).joinToString("  ") { if (it.kind == Kind.Plain && it.max == 10.0) num(it.value) else "${num(it.value)}/${num(it.max)}" }
                Text(if (s.marks.isEmpty()) "Оценок пока нет" else if (Prefs.hide) plural(s.marks.size, "оценка", "оценки", "оценок") else last, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.StartEllipsis)
            }
            if (s.marks.any { it.id in Data.news }) Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            if (p != null) Text(hidden(percent(p)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            val final = s.final.toIntOrNull()
            if (final != null) Bubble(s.final, if (final <= 2) 0.0 else Grades.floor(final), label = "за четверть ${s.final}")
            else if (p != null) Bubble(Grades.grade(p).toString(), p, label = "выходит ${Grades.grade(p)}")
        }
    }
}

@Composable
private fun YearCard(r: YearRow) {
    val c = MaterialTheme.colorScheme
    Tile(Modifier.fillMaxWidth(), padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Face(r.subject)
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Text(titleOf(r.subject), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (g in r.terms) {
                        val n = g.toIntOrNull()
                        if (n != null) Bubble(g, if (n <= 2) 0.0 else Grades.floor(n))
                        else Box(Modifier.size(38.dp).clip(LocalForm.current.shape(15)).background(c.surfaceContainerHighest), Alignment.Center) { Text(g.take(2), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                val more = listOfNotNull(r.exam.ifBlank { null }?.let { "Экзамен ${hidden(it)}" }, if (r.missed > 0) plural(r.missed, "пропуск", "пропуска", "пропусков") else null)
                if (more.isNotEmpty()) Text(more.joinToString(" · "), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            val y = r.final.ifBlank { r.year }
            y.toIntOrNull()?.let { Bubble(y, if (it <= 2) 0.0 else Grades.floor(it), big = true, label = "за год $y") }
        }
    }
}

// ---- one subject ----

@Composable
fun SubjectScreen(name: String, term: Int) {
    LaunchedEffect(term) { Data.marks(term) }
    val s = Data.marks[term]?.firstOrNull { it.name == name }
    val w = Grades.rules(Data.me?.pupil?.parallel ?: 0)
    val extra = remember { mutableStateListOf<Mark>() }
    Column(Modifier.fillMaxSize()) {
        Header(titleOf(name), Data.terms.firstOrNull { it.number == term }?.title) { RoundButton(R.drawable.ic_palette, "Вид предмета") { Sheets.show { SubjectLook(name) } } }
        if (s == null) { Empty(R.drawable.ic_star, if (Data.busy > 0) "Загружаю оценки" else "По этому предмету оценок нет"); return@Column }
        LazyColumn(Modifier.weight(1f), contentPadding = room(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Top(s, w, extra) }
            item { WhatIf(s, w, extra) }
            item { Plan(s, w, extra) }
            if (s.marks.size > 1 && !Prefs.hide) item { Curve(s, w) }
            if (s.marks.isNotEmpty()) item { Group(title = "Все оценки") { s.marks.asReversed().forEach { MarkLine(it, false) } } }
            if (s.misses.isNotEmpty()) item { Group(title = "Пропуски") { s.misses.asReversed().forEach { Line(it.date?.let(::dayName) ?: "Без даты", text = it.why, icon = R.drawable.ic_block) } } }
        }
    }
}

@Composable
private fun Top(s: Subject, w: Weights, extra: List<Mark>) {
    val c = MaterialTheme.colorScheme
    val marks = s.marks + extra
    val p = Grades.total(marks, w)
    val shown by animateFloatAsState((p ?: 0.0).toFloat(), Motion.fade(), label = "percent")
    Column(Modifier.fillMaxWidth().clip(LocalForm.current.shape(36)).background(c.primaryContainer).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Face(s.name, size = 72.dp)
            Column(Modifier.weight(1f)) {
                Text(if (extra.isNotEmpty()) "Если получить" else if (s.final.isNotBlank()) "Выставлено: ${hidden(s.final)}" else "Сейчас выходит", color = c.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
                Text(if (p == null) "Нет оценок" else hidden(percent(shown.toDouble())), color = c.onPrimaryContainer, style = if (p == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.displaySmall)
            }
            if (p != null) Bubble(Grades.grade(p).toString(), p, big = true)
        }
        val parts = if (w.young) listOf("За уроки" to w.plain, "Промежуточные" to w.sor) else listOf("За уроки, ФО" to w.plain, "За раздел, СОР" to w.sor, "За четверть, СОЧ" to w.soch)
        parts.forEachIndexed { n, (title, weight) ->
            val v = Grades.share(marks, w, n)
            val part by animateFloatAsState(((v ?: 0.0) / 100).toFloat(), Motion.fade(), label = "part")
            Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(6.dp)) {
                Row {
                    Text(title, Modifier.weight(1f), color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                    Text(if (v == null) "пока нет" else "${hidden(percent(v))}, вес $weight %", color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                }
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.onPrimaryContainer.copy(alpha = 0.14f))) { if (!Prefs.hide) Box(Modifier.fillMaxHeight().fillMaxWidth(part).clip(CircleShape).background(c.primary)) }
            }
        }
    }
}

/** Invented marks change the number above at once and are gone when the screen is left. */
@Composable
private fun WhatIf(s: Subject, w: Weights, extra: MutableList<Mark>) {
    var kind by remember { mutableStateOf(Kind.Plain) }
    val kinds = if (w.young) listOf(Kind.Plain, Kind.Mid) else listOf(Kind.Plain, Kind.Sor, Kind.Soch)
    var max by remember { mutableIntStateOf(10) }
    var value by remember { mutableIntStateOf(9) }
    val c = MaterialTheme.colorScheme
    Group(title = "Что, если") {
        LazyRow(Modifier.padding(vertical = 6.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(kinds) { k -> Chip(k.title, k == kind) { kind = k; max = lastMax(s, k); value = (max * 0.9).toInt() } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Stepper("Балл", value, 0..max, Modifier.weight(1f)) { value = it }
            Stepper("Из", max, 1..100, Modifier.weight(1f)) { max = it; value = value.coerceAtMost(it) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
            BigButton("Добавить", Modifier.weight(1f), R.drawable.ic_add) { extra += Grades.made(kind, value.toDouble(), max.toDouble()).copy(id = "x${System.nanoTime()}") }
            if (extra.isNotEmpty()) BigButton("Убрать", Modifier.weight(1f), R.drawable.ic_close, true) { extra.clear() }
        }
        if (extra.isNotEmpty()) LazyRow(Modifier.padding(bottom = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(extra, { it.id }) { m -> Chip("${m.kind.short} ${num(m.value)}/${num(m.max)} ×", false) { extra.remove(m) } }
        }
        if (extra.isEmpty()) Text("Придумай оценку и посмотри, что станет с четвертью", Modifier.padding(horizontal = 18.dp, vertical = 6.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun lastMax(s: Subject, k: Kind) = s.marks.lastOrNull { it.kind == k }?.max?.toInt() ?: when (k) { Kind.Plain -> 10; Kind.Soch -> 25; else -> 15 }

@Composable
fun Stepper(title: String, value: Int, range: IntRange, modifier: Modifier = Modifier, step: Int = 1, set: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.clip(LocalForm.current.shape(24)).background(c.surfaceContainerHigh).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_remove, "$title меньше", Modifier.size(44.dp), color = c.surfaceContainerHighest) { set((value - step).coerceIn(range)) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value.toString(), style = MaterialTheme.typography.titleLarge, maxLines = 1)
            Text(title, color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        RoundButton(R.drawable.ic_add, "$title больше", Modifier.size(44.dp), color = c.surfaceContainerHighest) { set((value + step).coerceIn(range)) }
    }
}

/** What has to be earned for the wanted grade. */
@Composable
private fun Plan(s: Subject, w: Weights, extra: List<Mark>) {
    val look = Mine.look(s.name)
    val marks = s.marks + extra
    val goal = look.goal.takeIf { it in 3..5 } ?: 5
    Group(title = "Цель") {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) { for (g in 5 downTo 3) Chip("На $g", g == goal) { Mine.look(s.name, look.copy(goal = g)) } }
        val now = Grades.total(marks, w)
        if (now != null && now >= Grades.floor(goal)) Line("Цель достигнута", text = "Сейчас хватает на $goal", icon = R.drawable.ic_done_all)
        if (!w.young && w.soch > 0) {
            val max = lastMax(s, Kind.Soch)
            if (marks.any { it.kind == Kind.Soch }) Line("СОЧ уже написан", text = "Остались оценки за уроки и разделы", icon = R.drawable.ic_check)
            else {
                val need = Grades.need(marks, w, Kind.Soch, max, goal)
                Line(if (need == null) "Одним СОЧ не дотянуть" else if (need == 0) "Любой СОЧ подойдёт" else "СОЧ от $need из $max", text = if (need == null) "Даже $max из $max не хватит" else "Чтобы вышло $goal", icon = R.drawable.ic_fact_check)
            }
        }
        val k = if (w.young) Kind.Mid else Kind.Sor
        val max = lastMax(s, k)
        val need = Grades.need(marks, w, k, max, goal)
        if (need != null && need > 0) Line("${k.short} от $need из $max", text = "Если будет ещё одна такая работа", icon = R.drawable.ic_description)
        val tens = Grades.tens(marks, w, goal)
        if (tens == null) Line("Десятками за уроки не дотянуть", text = "Нужна хорошая работа за раздел или четверть", icon = R.drawable.ic_star)
        else if (tens > 0) Line(plural(tens, "десятка", "десятки", "десяток") + " за уроки", text = "И выйдет $goal без других работ", icon = R.drawable.ic_star)
    }
}

/** How the result has been changing from mark to mark. */
@Composable
private fun Curve(s: Subject, w: Weights) {
    val c = MaterialTheme.colorScheme
    val points = remember(s, w) { s.marks.indices.mapNotNull { Grades.total(s.marks.take(it + 1), w) } }
    Group(title = "Как менялось") {
        Canvas(Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 18.dp, vertical = 14.dp).semantics { contentDescription = "От ${percent(points.first())} до ${percent(points.last())}" }) {
            val low = (points.min() - 8).coerceIn(0.0, 60.0)
            fun y(v: Double) = (size.height * (1 - (v - low) / (100 - low))).toFloat()
            for (g in listOf(85.0, 65.0, 40.0)) if (g > low) drawLine(c.outlineVariant, Offset(0f, y(g)), Offset(size.width, y(g)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 12f)))
            val step = size.width / (points.size - 1).coerceAtLeast(1)
            val line = Path().apply { points.forEachIndexed { n, v -> if (n == 0) moveTo(0f, y(v)) else { val x = step * n; cubicTo(x - step / 2, y(points[n - 1]), x - step / 2, y(v), x, y(v)) } } }
            val fill = Path().apply { addPath(line); lineTo(step * (points.size - 1), size.height); lineTo(0f, size.height); close() }
            drawPath(fill, Brush.verticalGradient(listOf(c.primary.copy(alpha = 0.35f), c.primary.copy(alpha = 0f))))
            drawPath(line, c.primary, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(c.primary, 7.dp.toPx(), Offset(step * (points.size - 1), y(points.last())))
        }
        Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp)) {
            Text("Было ${percent(points.first())}", Modifier.weight(1f), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Text("Стало ${percent(points.last())}", color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SubjectLook(name: String) {
    val look = Mine.look(name)
    Row(Modifier.fillMaxWidth().padding(4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Face(name, size = 64.dp)
        Column(Modifier.weight(1f)) { Text(titleOf(name), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Field(look.title, "Своё название", icon = R.drawable.ic_edit) { Mine.look(name, look.copy(title = it.take(40))) }
    Field(look.sign, "Буква или эмодзи", icon = R.drawable.ic_auto_awesome) { t ->
        // an emoji may be made of many characters, so the last whole one is kept
        val b = java.text.BreakIterator.getCharacterInstance().apply { setText(t) }
        val end = b.last()
        Mine.look(name, look.copy(sign = if (end == 0) "" else t.substring(b.previous(), end)))
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(paints.size) { n -> Dot(paints[n].second.toInt(), paintOf(name) == n, "Цвет ${n + 1}") { Mine.look(name, look.copy(color = n)) } }
    }
    BigButton("Как было", Modifier.fillMaxWidth(), R.drawable.ic_refresh, true) { Mine.look(name, Mine.Look(goal = look.goal)) }
}
