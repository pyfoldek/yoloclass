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

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import kotlinx.coroutines.delay

/** Pulling asks the site again; what is loaded by itself shows no spinner. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pull(onRefresh: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    var pulled by remember { mutableStateOf(false) }
    val busy = Data.busy
    LaunchedEffect(pulled, busy) { if (pulled && busy == 0) { delay(400); pulled = false } }
    PullToRefreshBox(pulled, { pulled = true; onRefresh() }, Modifier.fillMaxSize(), content = content)
}

/** Hides the marks from whoever looks over the shoulder. */
@Composable
fun Eye() {
    if (Prefs.hide) RoundButton(R.drawable.ic_visibility_off, "Показать оценки") { Prefs.hide = false }
    else RoundButton(R.drawable.ic_visibility, "Спрятать оценки") { Prefs.hide = true }
}

@Composable
fun Banner() {
    val c = MaterialTheme.colorScheme
    val t = Data.trouble
    val me = Data.me ?: return
    val old = me.year != yearOf(LocalDate.now())
    val text = when {
        t != null -> t.message!!
        old -> "Начался новый учебный год. Войди заново, чтобы увидеть новый класс"
        else -> return
    }
    val login = old || t?.login == true
    Row(
        Modifier.fillMaxWidth().clip(LocalForm.current.shape(28)).background(c.errorContainer).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val ink = c.onErrorContainer
        Glyph(R.drawable.ic_warning, tint = ink)
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), color = ink, style = MaterialTheme.typography.bodyMedium)
        if (login) Chip("Войти", true) { Nav.go(Screen.Login) }
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Text(text, modifier.clip(CircleShape).background(c.tertiaryContainer).padding(horizontal = 9.dp, vertical = 2.dp), color = c.onTertiaryContainer, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** A lesson in one glance: what, what is set, when, and the mark if there is one. */
@Composable
fun LessonRow(l: Lesson, date: LocalDate, now: Boolean = false, shape: Shape = LocalForm.current.shape(28)) {
    val c = MaterialTheme.colorScheme
    val form = LocalForm.current
    val text = when (Prefs.second) { 1 -> l.theme.ifBlank { l.homework }; 2 -> l.teacher; else -> l.homework }.replace('\n', ' ')
    val back by animateColorAsState(if (now) c.primaryContainer else c.surfaceContainer, Motion.fade(), label = "row")
    val quiet = if (now) c.onPrimaryContainer else c.onSurfaceVariant
    Tile(Modifier.fillMaxWidth(), back, shape, PaddingValues(start = 12.dp, end = 16.dp, top = form.space(10), bottom = form.space(10)), { Sheets.show { LessonSheet(l, date) } }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Face(l.subject)
            Column(Modifier.weight(1f)) {
                Text(titleOf(l.subject), color = if (now) c.onPrimaryContainer else c.onSurface, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (text.isNotBlank()) Text(text, color = quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (l.from >= 0) Text(clock(l.from), color = quiet, style = MaterialTheme.typography.labelLarge)
                val marks = Data.scores[l.id].orEmpty()
                val works = marks.filter { it.kind != Kind.Plain }
                works.forEach { WorkTag(it) }
                if (works.isEmpty() && l.kind != Kind.Plain) Tag(l.kind.short)
                marks.filter { it.kind == Kind.Plain }.takeIf { it.isNotEmpty() }?.let { list -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { list.forEach { Bubble(it) } } }
                if (marks.isEmpty() && l.kind == Kind.Plain && l.room.isNotBlank()) Text(l.room, Modifier.widthIn(max = 90.dp), color = quiet, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun ColumnScope.LessonSheet(l: Lesson, date: LocalDate) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Face(l.subject, size = 64.dp)
        Column(Modifier.weight(1f)) {
            Text(titleOf(l.subject), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(dayName(date), times(l), l.room).filter { it.isNotBlank() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        val marks = Data.scores[l.id].orEmpty()
        if (marks.isNotEmpty()) Group { marks.forEach { MarkLine(it, false) } }
        if (l.homework.isNotBlank() || l.files) Group(title = "Задание") {
            if (l.homework.isNotBlank()) Text(l.homework, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge)
            if (l.homework.isNotBlank()) Toggle("Сделано", l.task in Mine.done, icon = R.drawable.ic_done_all) { Mine.flip(l.task) }
            if (l.files && l.homeworkId.isNotBlank()) Line("Файлы к заданию", icon = R.drawable.ic_description, onClick = { Data.files(l) { list -> Sheets.show { SheetTitle("Файлы"); Group { list.forEach { (n, link) -> Line(n, icon = R.drawable.ic_description, onClick = { openLink(context, link) }) } } } } })
        }
        Group {
            if (l.theme.isNotBlank()) Line(l.theme, text = "Тема", icon = R.drawable.ic_auto_stories)
            if (l.teacher.isNotBlank()) Line(l.teacher, text = "Учитель", icon = R.drawable.ic_people)
            Line("Оценки по предмету", icon = R.drawable.ic_star, onClick = { Sheets.hide(); Data.termOn(date)?.let { Nav.go(Screen.About(l.subject, it.number)) } })
        }
    }
    if (l.homework.isNotBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val text = "${titleOf(l.subject)}, ${dayMonth(date)}\n${l.homework}"
        BigButton("Копировать", Modifier.weight(1f), R.drawable.ic_content_copy, true) { copyText(context, text); Sheets.hide() }
        BigButton("Отправить", Modifier.weight(1f), R.drawable.ic_share) { shareText(context, text) }
    }
}

@Composable
fun MarkLine(m: Mark, subject: Boolean = true) {
    val new = m.id in Data.news
    Line(
        if (subject) titleOf(m.subject) else m.kind.title,
        text = listOfNotNull(m.date?.let(::dayName), if (subject) m.kind.title else null, if (Prefs.hide) null else m.note.ifBlank { null }).joinToString(" · "),
        lead = { if (subject) Face(m.subject) else Badge(if (m.kind == Kind.Plain) R.drawable.ic_star else R.drawable.ic_trophy) },
    ) { if (new) Tag("Новая"); Bubble(m) }
}

// ---- today ----

@Composable
fun TodayScreen() {
    val today = LocalDate.now()
    val monday = today.monday()
    val now = nowMinutes()
    LaunchedEffect(Data.me, monday) { Data.week(monday); Data.week(monday.plusWeeks(1)); Data.marks() }
    val works = soon(Data.term?.let { Data.marks[it.number] }.orEmpty(), Data.weeks.values.flatten(), today).filter { it.date!! <= today.plusDays(14) }
    val days = Data.weeks[monday].orEmpty() + Data.weeks[monday.plusWeeks(1)].orEmpty()
    val here = days.firstOrNull { it.date == today }
    val day = nextDay(days, today, now)
    Pull({ Data.week(monday, true); Data.week(monday.plusWeeks(1), true); Data.marks(force = true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = room(true), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            item("title") {
                Title(weekday(today), dayMonth(today)) {
                    RoundButton(R.drawable.ic_search, "Поиск") { Nav.go(Screen.Search) }
                    RoundButton(R.drawable.ic_settings, "Настройки") { Nav.go(Screen.More) }
                }
            }
            item("banner") { Box(Modifier.padding(bottom = 5.dp)) { Banner() } }
            if (Prefs.showNow && days.isNotEmpty()) item("now") { NowCard(here, day, now) }
            if (Prefs.showNew && Data.news.isNotEmpty()) item("news") { News() }
            if (Prefs.showWorks && works.isNotEmpty()) item("works") { WorksCard(works) }
            if (Prefs.showTasks && day != null) item("tasks") { TasksCard(days, today) }
            if (day != null) {
                item("head") { Head(dayName(day.date), plural(day.lessons.size, "урок", "урока", "уроков")) { Nav.diary(day.date) } }
                val at = if (day.date == today) day.lessons.firstOrNull { now in it.from until it.to } else null
                itemsIndexed(day.lessons, { _, l -> l.id }) { n, l -> LessonRow(l, day.date, l == at, piece(n, day.lessons.size)) }
            } else item("none") {
                if (Data.busy > 0) Empty(R.drawable.ic_refresh, "Загружаю уроки") else Empty(R.drawable.ic_auto_awesome, "Уроков нет", "Ни сегодня, ни на следующей неделе")
            }
        }
    }
}

@Composable
fun Head(title: String, text: String, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        if (onClick != null) Glyph(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What is going on right now, with a ring that closes towards the bell. */
@Composable
private fun NowCard(here: Day?, next: Day?, now: Int) {
    val c = MaterialTheme.colorScheme
    val list = here?.lessons.orEmpty().filter { it.from >= 0 && it.to > it.from }
    val at = list.firstOrNull { now in it.from until it.to }
    val soon = list.firstOrNull { it.from > now }
    val before = list.lastOrNull { it.to <= now }
    val big: String
    val top: String
    val text: String
    var part = 1f
    when {
        at != null -> {
            top = "До звонка"; big = span(at.to - now); part = (at.to - now).toFloat() / (at.to - at.from)
            text = titleOf(at.subject) + (soon?.let { ". Потом ${titleOf(it.subject)}" + if (it.room.isNotBlank()) ", ${it.room}" else "" } ?: ". Это последний урок")
        }
        soon != null && before != null -> {
            top = "Перемена"; big = span(soon.from - now); part = (soon.from - now).toFloat() / (soon.from - before.to).coerceAtLeast(1)
            text = "Дальше ${titleOf(soon.subject)}" + if (soon.room.isNotBlank()) ", ${soon.room}" else ""
        }
        soon != null -> { top = "До первого урока"; big = span(soon.from - now); part = 1f - ((soon.from - now) / 720f).coerceIn(0f, 1f); text = titleOf(soon.subject) + if (soon.room.isNotBlank()) ", ${soon.room}" else "" }
        next != null -> {
            top = if (list.isEmpty()) "Сегодня без уроков" else "Уроки кончились"
            val f = next.lessons.first()
            big = if (f.from >= 0) "${dayName(next.date).substringBefore(',')} к ${clock(f.from)}" else dayName(next.date).substringBefore(',')
            text = "Первым ${titleOf(f.subject)}" + (next.lessons.last().to.takeIf { it > 0 }?.let { ", домой в ${clock(it)}" } ?: "")
        }
        else -> { top = "Отдых"; big = "Уроков нет"; text = "Можно выдохнуть" }
    }
    val shown by animateFloatAsState(1f - part, Motion.fade(), label = "part")
    Column(
        Modifier.padding(bottom = 5.dp).fillMaxWidth().clip(LocalForm.current.shape(32)).background(c.primaryContainer).padding(horizontal = 22.dp, vertical = 18.dp).semantics(mergeDescendants = true) { },
        Arrangement.spacedBy(2.dp),
    ) {
        Text(top, color = c.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
        Text(big, color = c.onPrimaryContainer, style = MaterialTheme.typography.displaySmall)
        Text(text, color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyLarge)
        // the line fills up towards the bell; before the first lesson there is nothing to measure
        if (at != null || soon != null && before != null) Bar(shown, c.primary, c.onPrimaryContainer.copy(alpha = 0.16f), Modifier.padding(top = 12.dp))
    }
}

@Composable
fun Bar(part: Float, color: Color, back: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(back)) { Box(Modifier.fillMaxHeight().fillMaxWidth(part.coerceIn(0f, 1f)).clip(CircleShape).background(color)) }
}

/** Works of the next two weeks, the nearest first. */
@Composable
private fun WorksCard(list: List<Work>) {
    Group(Modifier.padding(bottom = 5.dp)) {
        list.take(3).forEach { WorkLine(it) }
        if (list.size > 3) Line("Ещё ${list.size - 3}", icon = R.drawable.ic_event, onClick = { MarksView.works = true; Nav.tab(Screen.Marks) })
    }
}

@Composable
fun WorkLine(w: Work, subject: Boolean = true) {
    val days = w.date?.let { java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), it) }
    Line(
        if (subject) titleOf(w.subject) else w.kind.title,
        text = when { days == null -> "Без даты"; days < 0 -> dayName(w.date) + ", оценки ещё нет"; days > 1 -> dayName(w.date) + ", через " + plural(days.toInt(), "день", "дня", "дней"); else -> dayName(w.date) },
        lead = { if (subject) Face(w.subject) else Badge(R.drawable.ic_event) },
    ) { Tag(w.kind.short) }
}

@Composable
private fun News() {
    val list = Data.marks.values.flatten().flatMap { it.marks }.filter { it.id in Data.news }.sortedByDescending { it.date }
    if (list.isEmpty()) return
    Group(Modifier.padding(bottom = 5.dp)) {
        Line(plural(list.size, "новая оценка", "новые оценки", "новых оценок"), icon = R.drawable.ic_notifications) { Chip("Понятно", false) { Data.seen() } }
        list.take(4).forEach { MarkLine(it) }
    }
}

@Composable
private fun TasksCard(days: List<Day>, today: LocalDate) {
    val next = days.firstOrNull { it.date > today && it.lessons.isNotEmpty() } ?: return
    val list = next.lessons.filter { it.homework.isNotBlank() }
    if (list.isEmpty()) return
    val done = list.count { it.task in Mine.done }
    val c = MaterialTheme.colorScheme
    val part by animateFloatAsState(done.toFloat() / list.size, Motion.fade(), label = "done")
    Tile(Modifier.padding(bottom = 5.dp).fillMaxWidth(), onClick = { Nav.tab(Screen.Tasks) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Badge(if (done == list.size) R.drawable.ic_done_all else R.drawable.ic_fact_check)
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Text(if (done == list.size) "Всё сделано" else "Задания на " + if (next.date == today.plusDays(1)) "завтра" else dayMonth(next.date), style = MaterialTheme.typography.titleMedium)
                Bar(part, c.primary, c.surfaceContainerHighest)
            }
            Text("$done из ${list.size}", style = MaterialTheme.typography.labelLarge)
        }
    }
}
