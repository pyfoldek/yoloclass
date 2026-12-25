package org.pyfold.yoloclass

import org.pyfold.yoloclass.design.DesignGroup
import org.pyfold.yoloclass.design.Wall
import org.pyfold.yoloclass.design.slab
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
import android.app.KeyguardManager
import android.os.Build

val palette = listOf(0xFF6750A4, 0xFF3F6FD8, 0xFF0B8793, 0xFF2E8B57, 0xFF7A8B1F, 0xFFC98A1B, 0xFFD9622B, 0xFFCF3F4F, 0xFFC2458F, 0xFF6F6A78).map { it.toInt() }
private val icons = listOf("Violet" to 0xFF4F378B, "Black" to 0xFF000000, "Red" to 0xFF8C1D18, "Green" to 0xFF00513A)

@Composable
fun Dot(color: Int, on: Boolean, label: String, size: Dp = 54.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).slab(if (on) LocalForm.current.shape((size.value / 3).toInt()) else CircleShape, Color(color)).clickable(role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label; selected = on }, Alignment.Center) {
        if (on) Glyph(R.drawable.ic_check, tint = Color.White, size = 28.dp)
    }
}

@Composable
fun <T> Pickers(title: String, options: List<Pair<String, T>>, now: T, set: (T) -> Unit) {
    Column(Modifier.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(horizontal = 18.dp), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), Arrangement.spacedBy(6.dp)) { for ((name, v) in options) Chip(name, v == now) { set(v) } }
    }
}

@Composable
fun AppIcon(color: Long, size: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp).slab(LocalForm.current.shape(size / 3), Color(color)), Alignment.Center) { Image(androidx.compose.ui.res.painterResource(R.drawable.icon_front), null, Modifier.requiredSize((size * 1.35f).dp)) }
}

fun askLink(context: android.content.Context, url: String) = Sheets.show {
    SheetTitle("Открыть в браузере?", url)
    BigButton("Открыть", Modifier.fillMaxWidth(), R.drawable.ic_open_in_new) { Sheets.hide(); openLink(context, url) }
    BigButton("Скопировать", Modifier.fillMaxWidth(), R.drawable.ic_content_copy, quiet = true) { Sheets.hide(); copyText(context, url) }
}

@Composable
fun MoreScreen() {
    val context = LocalContext.current
    val me = Data.me ?: return
    val p = me.pupil
    Page("Настройки") {
        Group { Line(p.name, text = listOf(p.className, me.school).filter { it.isNotBlank() }.joinToString(" · "), icon = R.drawable.ic_people) }
        Banner()
        if (me.pupils.size > 1) Group(title = "Чей дневник") {
            me.pupils.forEachIndexed { n, k -> Line(k.name, text = k.className, icon = R.drawable.ic_people, onClick = { if (n != me.chosen) Data.choose(n) }) { if (n == me.chosen) Glyph(R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary) } }
        }
        Group {
            Line("Своё расписание", text = if (Mine.table.isEmpty()) "Если на сайте уроки перепутаны" else "Включено", icon = R.drawable.ic_event, onClick = { Nav.go(Screen.Lessons) })
            Line("Оформление", text = "Цвет, форма, размер, значок", icon = R.drawable.ic_palette, onClick = { Nav.go(Screen.Look) })
            Line("Приватность", text = "Замок, скрытие оценок, слежка на сайте", icon = R.drawable.ic_shield, onClick = { Nav.go(Screen.Privacy) })
            Line("Оценки и уведомления", text = "Как считать четверть, что напоминать", icon = R.drawable.ic_star, onClick = { Nav.go(Screen.Rules) })
        }
        Group {
            Line("Сайт BilimClass", text = "Тесты, чаты и всё, чего нет в приложении", icon = R.drawable.ic_public, onClick = { Nav.go(Screen.Site) })
            Line("Не видно оценок", text = "Скопировать отчёт для разработчика", icon = R.drawable.ic_bug_report, onClick = {
                Data.report { text -> Sheets.show {
                    SheetTitle("Отчёт", "Только названия полей и количество. Имён, предметов и самих оценок в нём нет.")
                    Text(text, Modifier.weight(1f, false).slab(LocalForm.current.shape(20), MaterialTheme.colorScheme.surfaceContainerHigh).verticalScroll(rememberScrollState()).padding(14.dp), style = MaterialTheme.typography.bodySmall)
                    BigButton("Скопировать", Modifier.fillMaxWidth(), R.drawable.ic_content_copy) { copyText(context, text); Sheets.hide() }
                } }
            })
            Line("Исходный код", text = "AGPL-3.0, на GitHub", icon = R.drawable.ic_code, onClick = { askLink(context, "https://github.com/pyfoldek/yoloclass") })
            Line("YoloClass ${BuildConfig.VERSION_NAME}", text = "Неофициальное приложение, с BilimClass не связано", icon = R.drawable.ic_info)
        }
        Group {
            Line("Выйти", text = "Всё сохранённое сотрётся с телефона", icon = R.drawable.ic_lock, onClick = {
                Sheets.show {
                    SheetTitle("Выйти?", "С телефона сотрутся вход, дневник, оценки, свои задания и цели. На сайте ничего не изменится.")
                    BigButton("Выйти и стереть", Modifier.fillMaxWidth(), R.drawable.ic_delete) { Sheets.hide(); Nav.tab(Screen.Today); Data.leave() }
                    BigButton("Остаться", Modifier.fillMaxWidth(), quiet = true) { Sheets.hide() }
                }
            })
        }
    }
}

@Composable
private fun Page(title: String, content: @Composable ColumnScope.() -> Unit) = Wall(title) {
    Column(Modifier.fillMaxSize()) {
        Header(title)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(room()), Arrangement.spacedBy(12.dp), content = content)
    }
}

/** A text field per day: moving a line moves the lesson. A whole week can be pasted or sent to a classmate. */
@Composable
fun LessonsScreen() = Page("Своё расписание") {
    val context = LocalContext.current
    var day by rememberSaveable { mutableIntStateOf(java.time.LocalDate.now().dayOfWeek.value.coerceAtMost(5)) }
    val table = Mine.table
    LaunchedEffect(table) { kotlinx.coroutines.delay(500); Data.rearrange() }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Порядок и кабинеты берутся отсюда, задания и оценки с сайта. Один урок в строке, в конце кабинет.", Modifier.padding(horizontal = 12.dp), color = quiet, style = MaterialTheme.typography.bodyLarge)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(6) { n -> Chip(weekday(java.time.LocalDate.now().monday().plusDays(n.toLong())), day == n + 1) { day = n + 1 } } }
    Field(table[day].orEmpty(), "Алгебра 220\nФизика 200", lines = 8) { t ->
        val week = Table.split(t)
        if (week.isEmpty()) Mine.table(table + (day to t)) else { Mine.table(table + week); Data.say("Вставлено: " + plural(week.size, "день", "дня", "дней")) }
    }
    if (table[day].isNullOrBlank()) BigButton("Взять уроки с сайта", Modifier.fillMaxWidth(), R.drawable.ic_refresh, true) {
        val list = Data.weeks.toSortedMap(compareByDescending { it }).values.flatten().firstOrNull { it.date.dayOfWeek.value == day && it.lessons.isNotEmpty() }?.lessons
        if (list == null) Data.say("Этого дня в телефоне ещё нет") else Mine.table(table + (day to list.joinToString("\n") { (it.subject + " " + it.room).trim() }))
    }
    if (table.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BigButton("Отправить", Modifier.weight(1f), R.drawable.ic_share) { shareText(context, Table.join(table)) }
        BigButton("Убрать", Modifier.weight(1f), R.drawable.ic_delete, true) { Sheets.show { SheetTitle("Убрать своё расписание?", "Уроки снова пойдут так, как на сайте."); BigButton("Убрать", Modifier.fillMaxWidth(), R.drawable.ic_delete) { Mine.table(emptyMap()); Sheets.hide() } } }
    }
    Text("Можно вставить сразу всю неделю, если над уроками написаны дни: «Понедельник», «Вторник». Кнопка «Отправить» делает такой текст для одноклассников.", Modifier.padding(horizontal = 12.dp), color = quiet, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun VisitsScreen() = Page("Кто входил") {
    var bad by remember { mutableStateOf<String?>(null) }
    val all by produceState<Triple<List<Visit>, List<Visit>, Boolean>?>(null) {
        try { value = Data.visits() } catch (e: Trouble) { bad = e.message }
    }
    val v = all
    if (v == null) { Empty(if (bad == null) R.drawable.ic_refresh else R.drawable.ic_warning, bad ?: "Спрашиваю сайт"); return@Page }
    if (v.third) Group { Line("Пароль ещё школьный", text = "Его могут знать другие. Смени на сайте, в профиле", icon = R.drawable.ic_warning, onClick = { Nav.go(Screen.Site) }) }
    for ((title, list) in listOf("Сейчас в аккаунте" to v.first, "Раньше" to v.second)) if (list.isNotEmpty()) Group(title = title) {
        list.forEach { Line(it.device, text = listOf(it.time, it.ip).filter { t -> t.isNotBlank() }.joinToString(" · "), icon = R.drawable.ic_people) { if (it.now) Tag("Этот вход") } }
    }
    if (v.first.isEmpty() && v.second.isEmpty()) Empty(R.drawable.ic_people, "Сайт не показал входов")
}

@Composable
fun LookScreen() = Page("Оформление") {
    val host = LocalHost.current
    val today = java.time.LocalDate.now()
    // what is changed below is seen here at once
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val some = Data.weeks.values.flatten().firstOrNull { it.lessons.size > 1 }?.lessons.orEmpty().take(2)
        some.forEachIndexed { n, l -> LessonRow(l, today, n == 0, piece(n, some.size)) }
    }
    DesignGroup()
    Group(title = "Цвет") {
        LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(palette.size) { n -> Dot(palette[n], !Prefs.wallpaper && Prefs.seed == palette[n], "Цвет ${n + 1}") { Prefs.wallpaper = false; Prefs.seed = palette[n] } }
        }
        if (Build.VERSION.SDK_INT >= 31) Toggle("Цвет обоев", Prefs.wallpaper, icon = R.drawable.ic_wallpaper) { Prefs.wallpaper = it }
        Pickers("Тема", listOf("Как в системе" to 0, "Светлая" to 1, "Тёмная" to 2), Prefs.mode) { Prefs.mode = it }
        Toggle("Чёрный фон", Prefs.amoled, "В тёмной теме, для AMOLED", R.drawable.ic_contrast) { Prefs.amoled = it }
        Toggle("Цветные оценки", Prefs.bright, "Зелёные, синие, жёлтые, красные", R.drawable.ic_star) { Prefs.bright = it }
    }
    Group(title = "Форма") {
        Pickers("Скругление", listOf("Мало" to 0.5f, "Средне" to 0.8f, "Много" to 1f, "Очень" to 1.3f), Prefs.corners) { Prefs.corners = it }
        Pickers("Плотность", listOf("Плотно" to 0.8f, "Обычно" to 1f, "Свободно" to 1.25f), Prefs.density) { Prefs.density = it }
        Pickers("Размер текста", listOf("Мельче" to 0.9f, "Обычный" to 1f, "Крупнее" to 1.12f, "Крупный" to 1.25f), Prefs.size) { Prefs.size = it }
        Pickers("Значки предметов", listOf("Круг" to 0, "Квадрат" to 1), Prefs.face) { Prefs.face = it }
        Toggle("Значки одного цвета", Prefs.mono, icon = R.drawable.ic_palette) { Prefs.mono = it }
    }
    Group(title = "Уроки") {
        Pickers("Под названием урока", listOf("Задание" to 0, "Тема" to 1, "Учитель" to 2), Prefs.second) { Prefs.second = it }
        Toggle("Оценки в процентах", Prefs.percent, "Вместо баллов", R.drawable.ic_functions) { Prefs.percent = it }
    }
    Group(title = "Главный экран") {
        Pickers("Открывать первым", listOf("Сегодня" to 0, "Дневник" to 1, "Оценки" to 2, "Задания" to 3), Prefs.start) { Prefs.start = it }
        Toggle("Время до звонка", Prefs.showNow, icon = R.drawable.ic_timer) { Prefs.showNow = it }
        Toggle("Новые оценки", Prefs.showNew, icon = R.drawable.ic_notifications) { Prefs.showNew = it }
        Toggle("Ближайшие СОР и СОЧ", Prefs.showWorks, icon = R.drawable.ic_event) { Prefs.showWorks = it }
        Toggle("Сколько заданий осталось", Prefs.showTasks, icon = R.drawable.ic_fact_check) { Prefs.showTasks = it }
    }
    Group(title = "Значок приложения") {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.SpaceBetween) {
            for ((name, color) in icons) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(color, 68, Modifier.clip(LocalForm.current.shape(22)).clickable(role = Role.RadioButton) { host.setIcon(name) }.semantics { contentDescription = "Значок $name" })
                if (Prefs.icon == name) Glyph(R.drawable.ic_check, Modifier.padding(top = 4.dp), MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun PrivacyScreen() = Page("Приватность") {
    val host = LocalHost.current
    Group(title = "Экран") {
        Toggle("Спрятать оценки", Prefs.hide, "То же, что глаз в оценках", R.drawable.ic_visibility_off) { Prefs.hide = it }
        Toggle("Замок на приложении", Prefs.lock, "Отпечаток или код экрана при каждом входе", R.drawable.ic_lock) { on ->
            if (on && !host.getSystemService(KeyguardManager::class.java).isDeviceSecure) Data.say("Сначала поставь код на экран телефона")
            else host.askPerson("Подтверди, что это ты", fail = Data::say) { Prefs.lock = on }
        }
        Toggle("Без скриншотов", Prefs.secure, "И без картинки в недавних приложениях", R.drawable.ic_shield) { Prefs.secure = it }
    }
    Group { Line("Кто входил в аккаунт", text = "Устройства и время, по данным сайта", icon = R.drawable.ic_people, onClick = { Nav.go(Screen.Visits) }) }
    Group(title = "Сайт внутри приложения") {
        Toggle("Останавливать слежку", Prefs.trackers, "Счётчики Google, Яндекса, Meta и другие", R.drawable.ic_block) { Prefs.trackers = it }
        Line("Стереть данные сайта", text = "Куки и вход на самом сайте. Приложение останется в аккаунте", icon = R.drawable.ic_cleaning_services, onClick = { Data.clearSite(); Data.say("Стёрто") })
    }
    Group(title = "Как это устроено") {
        Line("Пароль видит только сайт", text = "Ты вводишь его на странице bilimclass.kz. Приложение получает от сайта ключ входа, а не пароль", icon = R.drawable.ic_fingerprint)
        Line("Данные зашифрованы", text = "AES-256, ключ хранится в защищённой части телефона. В облачные копии ничего не попадает", icon = R.drawable.ic_lock)
        Line("Никого посередине", text = "Телефон говорит прямо с bilimclass.kz. Своего сервера, рекламы и статистики у приложения нет", icon = R.drawable.ic_public)
    }
}

@Composable
fun RulesScreen() = Page("Оценки и уведомления") {
    val host = LocalHost.current
    val young = (Data.me?.pupil?.parallel ?: 0) in 1..4
    Group(title = "Новые оценки") {
        Pickers("Проверять", listOf("Нет" to 0, "Каждый час" to 60, "Раз в 3 часа" to 180, "Раз в 12 часов" to 720), Prefs.watch) { n ->
            if (n == 0) { Prefs.watch = 0; Watch.plan() }
            else host.askNotify { ok -> if (ok) { Prefs.watch = n; Watch.plan() } else Data.say("Без разрешения уведомлений не будет") }
        }
        Toggle("Оценка в уведомлении", Prefs.tell, "Иначе там будет только число новых", R.drawable.ic_visibility) { Prefs.tell = it }
        Toggle("Напоминать про СОР и СОЧ", Prefs.remind, "Накануне днём, если включена проверка", R.drawable.ic_event) { Prefs.remind = it }
        Line("Без сервисов Google", text = "Телефон сам спрашивает сайт, поэтому уведомление может немного опоздать", icon = R.drawable.ic_info)
    }
    Group(title = "Как считать четверть") {
        Line(if (young) "Уроки 50 %, работы 50 %" else "ФО 25 %, СОР 25 %, СОЧ 50 %", text = "Правила министерства от 16 сентября 2026 года для ${if (young) "2–4" else "5–11"} классов. Чего ещё не писали, то не учитывается", icon = R.drawable.ic_functions)
        Toggle("Свои доли", Prefs.own, "Если в школе считают иначе", R.drawable.ic_tune) { Prefs.own = it }
        AnimatedVisibility(Prefs.own) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                Stepper("За уроки, %", Prefs.plain, 0..100, step = 5) { Prefs.plain = it }
                Stepper("За раздел, %", Prefs.sor, 0..100, step = 5) { Prefs.sor = it }
                Stepper("За четверть, %", Prefs.soch, 0..100, step = 5) { Prefs.soch = it }
                val sum = Prefs.plain + Prefs.sor + Prefs.soch
                if (sum != 100) Text("Вместе $sum %, приложение приведёт к ста", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Line("Пятёрка с 85 %, четвёрка с 65 %, тройка с 40 %", icon = R.drawable.ic_star)
    }
    Group(title = "Язык дневника") {
        Pickers("Темы и предметы с сайта", listOf("Русский" to false, "Қазақша" to true), Prefs.kazakh) { Prefs.kazakh = it; Data.week(java.time.LocalDate.now().monday(), true); Data.marks(force = true) }
    }
}
