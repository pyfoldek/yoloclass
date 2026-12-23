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

/** The eye and the search in the corner of the main screens. */
@Composable
fun Corner() {
    if (Prefs.hide) RoundButton(R.drawable.ic_visibility_off, "Показать оценки") { Prefs.hide = false }
    else RoundButton(R.drawable.ic_visibility, "Спрятать оценки") { Prefs.hide = true }
    RoundButton(R.drawable.ic_search, "Поиск") { Nav.go(Screen.Search) }
}

@Composable
fun Banner() {
    val c = MaterialTheme.colorScheme
    val t = Data.trouble
    val me = Data.me ?: return
    val old = !me.demo && me.year != yearOf(LocalDate.now())
    val text = when {
        me.demo -> "Это пример с выдуманным учеником"
        t != null -> t.message!!
        old -> "Начался новый учебный год. Войди заново, чтобы увидеть новый класс"
        else -> return
    }
    val login = me.demo || old || t?.login == true
    val bad = !me.demo
    Row(
        Modifier.fillMaxWidth().clip(LocalForm.current.shape(28)).background(if (bad) c.errorContainer else c.secondaryContainer).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        val ink = if (bad) c.onErrorContainer else c.onSecondaryContainer
        Glyph(if (bad) R.drawable.ic_warning else R.drawable.ic_info, tint = ink)
        Text(text, Modifier.weight(1f).padding(vertical = 8.dp), color = ink, style = MaterialTheme.typography.bodyMedium)
        if (login) Chip("Войти", true) { Nav.go(Screen.Login) }
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Text(text, modifier.clip(CircleShape).background(c.tertiaryContainer).padding(horizontal = 9.dp, vertical = 2.dp), color = c.onTertiaryContainer, style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** One lesson looks like one chat of Yologram: a round badge, two lines, the time and the marks at the end. */
@Composable
fun LessonRow(l: Lesson, date: LocalDate, now: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val form = LocalForm.current
    val first = when (Prefs.second) { 1 -> l.theme.ifBlank { l.homework }; 2 -> l.teacher; else -> l.homework.ifBlank { l.theme } }
    val back by animateColorAsState(if (now) c.primaryContainer else c.surfaceContainer, Motion.fade(), label = "row")
    Tile(Modifier.fillMaxWidth(), back, form.shape(28), PaddingValues(horizontal = 12.dp, vertical = form.space(11)), { Sheets.show { LessonSheet(l, date) } }) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
            Face(l.subject)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(titleOf(l.subject), Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (l.kind != Kind.Plain) Tag(l.kind.short)
                }
                Text(first.replace('\n', ' ').ifBlank { "Без задания" }, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (l.from >= 0) Text(clock(l.from), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                val marks = Data.scores[l.id].orEmpty()
                if (marks.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { marks.forEach { Bubble(it) } }
                else if (l.room.isNotBlank()) Text(l.room, Modifier.widthIn(max = 84.dp), color = c.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text(listOf(dayName(date), times(l)).filter { it.isNotBlank() }.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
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
            if (l.room.isNotBlank()) Line(l.room, text = "Кабинет", icon = R.drawable.ic_home)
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
        lead = { if (subject) Face(m.subject, size = 46.dp) else Badge(R.drawable.ic_star) },
    ) { if (new) Tag("Новая"); Bubble(m) }
}

// ---- today ----

@Composable
fun TodayScreen() {
    val today = LocalDate.now()
    val monday = today.monday()
    val now = nowMinutes()
    LaunchedEffect(Data.me, monday) { Data.week(monday); Data.week(monday.plusWeeks(1)); Data.marks() }
    val days = Data.weeks[monday].orEmpty() + Data.weeks[monday.plusWeeks(1)].orEmpty()
    val here = days.firstOrNull { it.date == today }
    val day = nextDay(days, today, now)
    Pull({ Data.week(monday, true); Data.week(monday.plusWeeks(1), true); Data.marks(force = true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = room(true), verticalArrangement = Arrangement.spacedBy(LocalForm.current.space(6))) {
            item("title") {
                Title(weekday(today)) { Corner() }
                Text(listOfNotNull(dayMonth(today), Data.me?.pupil?.className?.ifBlank { null }).joinToString(" · "), Modifier.padding(start = 12.dp, bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
            item("banner") { Banner() }
            if (Prefs.showNow && days.isNotEmpty()) item("now") { NowCard(here, day, now) }
            if (Prefs.showNew && Data.news.isNotEmpty()) item("news") { News() }
            if (Prefs.showTasks && day != null) item("tasks") { TasksCard(days, today) }
            if (day != null) {
                item("head") { Head(dayName(day.date), plural(day.lessons.size, "урок", "урока", "уроков")) { Nav.diary(day.date) } }
                val at = if (day.date == today) day.lessons.firstOrNull { now in it.from until it.to } else null
                items(day.lessons, { it.id }) { LessonRow(it, day.date, it == at) }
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
    val ring = at != null || soon != null
    val shown by animateFloatAsState(part, Motion.fade(), label = "ring")
    Row(
        Modifier.fillMaxWidth().clip(LocalForm.current.shape(36)).background(c.primaryContainer).padding(20.dp).semantics(mergeDescendants = true) { },
        Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(top, color = c.onPrimaryContainer.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
            Text(big, color = c.onPrimaryContainer, style = MaterialTheme.typography.headlineLarge)
            Text(text, color = c.onPrimaryContainer, style = MaterialTheme.typography.bodyLarge)
        }
        if (ring) Box(Modifier.size(84.dp), Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                val s = Stroke(10.dp.toPx(), cap = StrokeCap.Round)
                drawArc(c.onPrimaryContainer.copy(alpha = 0.16f), 0f, 360f, false, style = s)
                drawArc(c.primary, -90f, 360f * shown, false, style = s)
            }
            Glyph(if (at != null) R.drawable.ic_menu_book else R.drawable.ic_timer, tint = c.onPrimaryContainer, size = 30.dp)
        } else Glyph(R.drawable.ic_auto_awesome, tint = c.primary, size = 44.dp)
    }
}

@Composable
private fun News() {
    val list = Data.marks.values.flatten().flatMap { it.marks }.filter { it.id in Data.news }.sortedByDescending { it.date }
    if (list.isEmpty()) return
    Group {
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
    Tile(Modifier.fillMaxWidth(), onClick = { Nav.tab(Screen.Tasks) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Badge(if (done == list.size) R.drawable.ic_done_all else R.drawable.ic_fact_check)
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                Text(if (done == list.size) "Всё сделано" else "Задания: ${dayName(next.date).lowercase()}", style = MaterialTheme.typography.titleMedium)
                Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(c.surfaceContainerHighest)) { Box(Modifier.fillMaxHeight().fillMaxWidth(part).clip(CircleShape).background(c.primary)) }
            }
            Text("$done из ${list.size}", style = MaterialTheme.typography.labelLarge)
        }
    }
}
