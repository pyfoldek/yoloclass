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

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import kotlinx.coroutines.launch
import java.time.temporal.ChronoUnit

private const val MIDDLE = 3000

/** Every day is a page, so a swipe goes on through weeks without end. */
@Composable
fun DiaryScreen() {
    val today = remember { LocalDate.now() }
    val pager = rememberPagerState(MIDDLE) { MIDDLE * 2 }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    fun page(d: LocalDate) = MIDDLE + ChronoUnit.DAYS.between(today, d).toInt()
    val date = today.plusDays((pager.targetPage - MIDDLE).toLong())
    val monday = date.monday()
    LaunchedEffect(Nav.day) { Nav.day?.let { pager.scrollToPage(page(it)); Nav.day = null } }
    LaunchedEffect(Data.me, monday) { Data.week(monday); Data.marks(Data.termOn(date)?.number) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(horizontal = 12.dp)) {
            Title(dayName(date).substringBefore(',')) { Corner() }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val day = Data.weeks[monday]?.firstOrNull { it.date == date }
                Text("${dayMonth(date)}, неделя с ${dayMonth(monday)}", Modifier.weight(1f).padding(start = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (date != today) Chip("К сегодня", false) { scope.launch { if (Math.abs(page(date) - MIDDLE) < 8) pager.animateScrollToPage(MIDDLE) else pager.scrollToPage(MIDDLE) } }
                else if (day != null && day.lessons.isNotEmpty()) RoundButton(R.drawable.ic_share, "Отправить день") { shareText(context, dayText(day)) }
                else Spacer(Modifier.height(52.dp))
            }
            WeekStrip(monday, date, today) { scope.launch { pager.animateScrollToPage(page(it)) } }
        }
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1, key = { it }) { n ->
            val d = today.plusDays((n - MIDDLE).toLong())
            val list = Data.weeks[d.monday()]
            val day = list?.firstOrNull { it.date == d }
            val now = nowMinutes()
            Pull({ Data.week(d.monday(), true); Data.marks(Data.termOn(d)?.number, true) }) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = room(), verticalArrangement = Arrangement.spacedBy(LocalForm.current.space(6))) {
                    if (Data.trouble != null) item { Banner() }
                    if (day == null || day.lessons.isEmpty()) item {
                        when {
                            list == null && Data.trouble == null -> Empty(R.drawable.ic_refresh, "Загружаю неделю")
                            list == null -> Empty(R.drawable.ic_public, "Эта неделя ещё не загружена", "Открой её, когда будет связь, и она останется в телефоне")
                            else -> Empty(R.drawable.ic_auto_awesome, if (day?.holiday == true) "Праздник" else "Уроков нет")
                        }
                    } else items(day.lessons, { it.id }) { LessonRow(it, d, d == today && now in it.from until it.to) }
                }
            }
        }
    }
}

@Composable
private fun WeekStrip(monday: LocalDate, date: LocalDate, today: LocalDate, go: (LocalDate) -> Unit) {
    val c = MaterialTheme.colorScheme
    val names = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp), Arrangement.spacedBy(5.dp)) {
        for (n in 0..6) {
            val d = monday.plusDays(n.toLong())
            val on = d == date
            val back by animateColorAsState(if (on) c.primary else if (d == today) c.primaryContainer else c.surfaceContainer, Motion.fade(), label = "day")
            val corner by animateDpAsState(LocalForm.current.corner(if (on) 26 else 18), Motion.move(), label = "corner")
            val ink = if (on) c.onPrimary else if (d == today) c.onPrimaryContainer else c.onSurface
            Column(
                Modifier.weight(1f).clip(androidx.compose.foundation.shape.RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(back)
                    .clickable(role = Role.Tab) { go(d) }.semantics { selected = on; contentDescription = "${weekday(d)}, ${dayMonth(d)}" }.padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(names[n], Modifier.clearAndSetSemantics { }, color = ink.copy(alpha = 0.75f), style = MaterialTheme.typography.labelMedium)
                Text(d.dayOfMonth.toString(), Modifier.clearAndSetSemantics { }, color = ink, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// ---- homework ----

@Composable
fun TasksScreen() {
    val today = LocalDate.now()
    val monday = today.monday()
    LaunchedEffect(Data.me, monday) { Data.week(monday); Data.week(monday.plusWeeks(1)) }
    val days = (Data.weeks[monday].orEmpty() + Data.weeks[monday.plusWeeks(1)].orEmpty()).filter { it.date >= today }
    var all by rememberSaveable { mutableStateOf(false) }
    val dates = (days.filter { d -> d.lessons.any { it.homework.isNotBlank() } }.map { it.date } + Mine.tasks.map { maxOf(it.date, today) }).distinct().sorted()
    Pull({ Data.week(monday, true); Data.week(monday.plusWeeks(1), true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = room(true), verticalArrangement = Arrangement.spacedBy(LocalForm.current.space(6))) {
            item("title") {
                Title("Задания") {
                    RoundButton(R.drawable.ic_search, "Поиск") { Nav.go(Screen.Search) }
                    RoundButton(R.drawable.ic_add, "Своё задание", color = MaterialTheme.colorScheme.primaryContainer) { Sheets.show { NewTask(days) } }
                }
            }
            item("filter") { Row(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp)) { Chip("Осталось", !all) { all = false }; Chip("Все", all) { all = true } } }
            var shown = 0
            for (d in dates) {
                val lessons = days.firstOrNull { it.date == d }?.lessons.orEmpty().filter { it.homework.isNotBlank() }
                val left = lessons.filter { all || it.task !in Mine.done }
                val own = Mine.tasks.filter { maxOf(it.date, today) == d }
                if (left.isEmpty() && own.isEmpty()) continue
                shown++
                item("d$d") { Head(dayName(d), "${lessons.count { it.task in Mine.done }} из ${lessons.size}") { Nav.diary(d) } }
                items(own, { "o${it.id}" }) { t -> TaskRow(Modifier.animateItem(), t.text, "Своё задание", false, { Glyph(R.drawable.ic_sticky_note_2, tint = MaterialTheme.colorScheme.primary, size = 30.dp) }, {}) { Mine.drop(t) } }
                items(left, { "l${it.id}" }) { l -> TaskRow(Modifier.animateItem(), titleOf(l.subject), l.homework, l.task in Mine.done, { Face(l.subject, size = 46.dp) }, { Sheets.show { LessonSheet(l, d) } }) { Mine.flip(l.task) } }
            }
            if (shown == 0) item("none") {
                if (days.isEmpty() && Data.busy > 0) Empty(R.drawable.ic_refresh, "Загружаю задания") else Empty(R.drawable.ic_done_all, "Всё сделано", "Новые задания появятся здесь сами")
            }
        }
    }
}

@Composable
private fun TaskRow(modifier: Modifier, title: String, text: String, done: Boolean, lead: @Composable () -> Unit, open: () -> Unit, flip: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val form = LocalForm.current
    Tile(modifier.fillMaxWidth(), padding = PaddingValues(start = 14.dp, end = 6.dp, top = form.space(8), bottom = form.space(8)), onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Box(Modifier.size(46.dp), Alignment.Center) { lead() }
            Column(Modifier.weight(1f).alpha(if (done) 0.55f else 1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(text, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis, textDecoration = if (done) TextDecoration.LineThrough else null)
            }
            Box(Modifier.size(52.dp).clip(CircleShape).toggleBox(done, flip), Alignment.Center) {
                val back by animateColorAsState(if (done) c.primary else c.surfaceContainerHighest, Motion.fade(), label = "check")
                Box(Modifier.size(34.dp).clip(form.shape(12)).background(back), Alignment.Center) { if (done) Glyph(R.drawable.ic_check, tint = c.onPrimary, size = 24.dp) }
            }
        }
    }
}

private fun Modifier.toggleBox(on: Boolean, flip: () -> Unit) = clickable(role = Role.Checkbox, onClick = flip).semantics { contentDescription = if (on) "Сделано" else "Отметить сделанным" }

@Composable
private fun NewTask(days: List<Day>) {
    var text by remember { mutableStateOf("") }
    val today = LocalDate.now()
    val dates = (0L..7L).map { today.plusDays(it) }
    var date by remember { mutableStateOf(days.firstOrNull { it.date > today && it.lessons.isNotEmpty() }?.date ?: today.plusDays(1)) }
    SheetTitle("Своё задание", "Останется только в этом телефоне")
    Field(text, "Что нужно сделать", lines = 2) { text = it }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(dates) { d -> Chip(dayName(d).substringBefore(','), d == date) { date = d } } }
    BigButton("Добавить", Modifier.fillMaxWidth(), R.drawable.ic_add, enabled = text.isNotBlank()) { Mine.add(text, date); Sheets.hide() }
}

@Composable
fun SearchScreen() {
    var text by rememberSaveable { mutableStateOf("") }
    val days by produceState<List<Day>?>(null) { value = Data.everything() }
    val word = text.trim().lowercase()
    val found = remember(word, days) {
        if (word.length < 2) emptyList() else days.orEmpty().asReversed().flatMap { d -> d.lessons.filter { l -> listOf(l.subject, titleOf(l.subject), l.homework, l.theme, l.teacher).any { word in it.lowercase() } }.map { d.date to it } }.take(200)
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        Header("Поиск")
        Field(text, "Предмет, тема, задание, учитель", Modifier.padding(horizontal = 12.dp), R.drawable.ic_search) { text = it }
        LazyColumn(Modifier.weight(1f), contentPadding = room(), verticalArrangement = Arrangement.spacedBy(LocalForm.current.space(6))) {
            if (found.isEmpty()) item { Empty(R.drawable.ic_search, if (word.length < 2) "Поиск по дневнику" else "Ничего не нашлось", "Ищет в неделях, которые уже загружены в телефон. Работает без интернета") }
            found.groupBy { it.first }.forEach { (d, list) ->
                item("h$d") { Head(dayName(d), "") { Nav.diary(d) } }
                items(list, { it.second.id }) { LessonRow(it.second, d) }
            }
        }
    }
}
