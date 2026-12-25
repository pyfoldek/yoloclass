package org.pyfold.yoloclass

import org.pyfold.yoloclass.design.slab
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.pyfold.yoloclass.design.Glyph
import org.pyfold.yoloclass.design.LocalForm
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru")

fun plural(n: Int, one: String, few: String, many: String): String {
    val word = when {
        n % 100 in 11..14 -> many
        n % 10 == 1 -> one
        n % 10 in 2..4 -> few
        else -> many
    }
    return "$n $word"
}

fun num(v: Double): String = if (v == Math.rint(v)) v.toInt().toString() else String.format(RU, "%.1f", v)
fun percent(v: Double): String = String.format(RU, "%.0f %%", Math.rint(v))
fun clock(m: Int): String = "%d:%02d".format(m / 60, m % 60)
fun span(m: Int): String = if (m < 60) "$m мин" else "${m / 60} ч" + if (m % 60 > 0) " ${m % 60} мин" else ""
fun times(l: Lesson) = if (l.from < 0) "" else if (l.to < 0) clock(l.from) else "${clock(l.from)} – ${clock(l.to)}"

private val short = DateTimeFormatter.ofPattern("d MMMM", RU)
private val week = DateTimeFormatter.ofPattern("EEEE", RU)
fun dayMonth(d: LocalDate): String = d.format(short)
fun weekday(d: LocalDate): String = d.format(week).replaceFirstChar { it.uppercase() }
fun dayName(d: LocalDate): String = when (ChronoUnit.DAYS.between(LocalDate.now(), d)) {
    0L -> "Сегодня"
    1L -> "Завтра"
    -1L -> "Вчера"
    else -> weekday(d) + ", " + dayMonth(d)
}

/** Minutes since midnight, moving on by themselves. */
@Composable
fun nowMinutes(): Int {
    val v by produceState(minute()) { while (true) { value = minute(); delay(5_000) } }
    return v
}
fun minute() = LocalTime.now().let { it.hour * 60 + it.minute }

/** A light and a deep tone of every colour a subject may have. */
val paints = listOf(
    0xFFF0716B to 0xFFD9423F, 0xFFF5B95C to 0xFFE08A34, 0xFFB39DF5 to 0xFF8168CF, 0xFF7CCB7A to 0xFF439A4C,
    0xFF5CC8C0 to 0xFF2C8F8C, 0xFF6FA8F5 to 0xFF3C74D0, 0xFFF08DB8 to 0xFFCF4F86, 0xFF8FA3B8 to 0xFF5D7186,
)

fun paintOf(subject: String): Int = Mine.look(subject).color.takeIf { it in paints.indices } ?: signOf(subject)?.paint ?: Math.floorMod(subject.lowercase().hashCode(), paints.size)

/** The icon of a subject on a quiet tint of its colour, or the letter or emoji the person has chosen. */
@Composable
fun Face(subject: String, modifier: Modifier = Modifier, size: Dp = 50.dp) {
    val c = MaterialTheme.colorScheme
    val (light, deep) = paints[paintOf(subject)]
    val dark = c.background.luminance() < 0.5f
    val back = if (Prefs.mono) c.primaryContainer else if (dark) Color(deep).copy(alpha = 0.34f) else Color(light).copy(alpha = 0.34f)
    val ink = if (Prefs.mono) c.onPrimaryContainer else if (dark) lerp(Color(light), Color.White, 0.25f) else lerp(Color(deep), Color.Black, 0.3f)
    val sign = Mine.look(subject).sign
    val shape = if (Prefs.face == 0) CircleShape else LocalForm.current.shape((size.value * 0.34f).toInt())
    Box(modifier.size(size).slab(shape, back).clearAndSetSemantics { }, Alignment.Center) {
        if (sign.isBlank()) Glyph(signOf(subject)?.icon ?: R.drawable.ic_menu_book, tint = ink, size = size * 0.54f)
        else Text(sign, color = ink, fontSize = (size.value * 0.42f / Prefs.size).sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Rows of one list look like one card cut into pieces: round outside, almost straight inside. */
@Composable
fun piece(n: Int, size: Int): Shape {
    val f = LocalForm.current
    val top = f.corner(if (n == 0) 28 else 7)
    val low = f.corner(if (n == size - 1) 28 else 7)
    return RoundedCornerShape(top, top, low, low)
}

/** A work with its points: "СОР 12/15". */
@Composable
fun WorkTag(m: Mark) {
    val c = MaterialTheme.colorScheme
    val (back, ink) = if (Prefs.hide) c.surfaceContainerHighest to c.onSurfaceVariant else gradeColors(m.percent)
    Text(
        "${m.kind.short} " + if (Prefs.hide) "•" else if (Prefs.percent) percent(m.percent) else "${num(m.value)}/${num(m.max)}",
        Modifier.slab(LocalForm.current.shape(10), back).padding(horizontal = 9.dp, vertical = 3.dp), color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1,
    )
}

/** Good is green, bad is red, and both stay readable on light and dark. */
@Composable
fun gradeColors(p: Double): Pair<Color, Color> {
    val c = MaterialTheme.colorScheme
    if (!Prefs.bright) return c.primaryContainer to c.onPrimaryContainer
    val dark = c.background.luminance() < 0.5f
    return when (Grades.grade(p)) {
        5 -> if (dark) Color(0xFF1F5129) to Color(0xFFB2F2B5) else Color(0xFFC3F0C4) to Color(0xFF0B3D16)
        4 -> if (dark) Color(0xFF17496B) to Color(0xFFBFE3FF) else Color(0xFFCBE6FF) to Color(0xFF08324F)
        3 -> if (dark) Color(0xFF5E4100) to Color(0xFFFFDEA6) else Color(0xFFFFE2B0) to Color(0xFF432C00)
        else -> c.errorContainer to c.onErrorContainer
    }
}

/** With hidden marks the bubble stays, its number does not. */
@Composable
fun Bubble(text: String, percent: Double, modifier: Modifier = Modifier, big: Boolean = false, label: String = text) {
    val c = MaterialTheme.colorScheme
    val (back, ink) = if (Prefs.hide) c.surfaceContainerHighest to c.onSurfaceVariant else gradeColors(percent)
    val side = if (big) 52.dp else 38.dp
    Box(
        modifier.slab(LocalForm.current.shape(if (big) 20 else 15), back).defaultMinSize(side, side).padding(horizontal = if (big) 14.dp else 10.dp)
            .semantics { contentDescription = if (Prefs.hide) "Оценка скрыта" else "Оценка $label" },
        Alignment.Center,
    ) {
        Text(if (Prefs.hide) "•" else text, Modifier.clearAndSetSemantics { }, color = ink, style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun Bubble(m: Mark, modifier: Modifier = Modifier) {
    val full = "${num(m.value)} из ${num(m.max)}"
    Bubble(if (Prefs.percent) percent(m.percent) else if (m.kind == Kind.Plain && m.max == 10.0) num(m.value) else "${num(m.value)}/${num(m.max)}", m.percent, modifier, label = full)
}

fun hidden(text: String) = if (Prefs.hide) "••" else text

/** The site of the school, files and code are opened only by a tap and only over https. */
fun openLink(context: Context, link: String) {
    if (!link.startsWith("https://")) return
    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { Data.say("Нет приложения для ссылок") }
}

fun shareText(context: Context, text: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", text))
    Data.say("Скопировано")
}

fun dayText(d: Day) = buildString {
    append(weekday(d.date)).append(", ").append(dayMonth(d.date)).append('\n')
    d.lessons.forEachIndexed { n, l ->
        append("\n${n + 1}. ${titleOf(l.subject)}")
        if (l.from >= 0) append(" · ${clock(l.from)}")
        if (l.room.isNotBlank()) append(" · каб. ${l.room}")
        if (l.homework.isNotBlank()) append("\nДЗ: ${l.homework}")
        append('\n')
    }
}.trim()
