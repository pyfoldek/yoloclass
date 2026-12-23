package org.pyfold.yoloclass

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.runtime.MutableState
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild
import java.io.File
import java.time.Duration
import java.time.LocalDate

/** Draws the real screens to build/screens with an invented pupil, so the look can be reviewed without a phone. Nothing goes to the network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ru-rRU-w411dp-h891dp-night-420dpi")
class ScreensTest {
    private val fingerprint = android.os.Build.FINGERPRINT
    // rounded shapes are replaced with rectangles otherwise
    @Before fun setup() = ShadowBuild.setFingerprint("screenshots")
    @After fun tearDown() = ShadowBuild.setFingerprint(fingerprint)

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(name: String) = Data::class.java.getDeclaredField(name).apply { isAccessible = true }.get(Data) as T
    private fun idle(ms: Long = 700) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun fill() {
        val a = Sample.account()
        val monday = LocalDate.now().monday()
        val terms = Parse.terms(Sample.terms(a))
        val asked = field<HashMap<String, Long>>("asked")
        val now = System.currentTimeMillis() + 3_600_000
        for (n in -3L..3L) monday.plusWeeks(n).let { Data.weeks[it] = Parse.week(it, Sample.diary(it), null); asked["week/$it"] = now }
        for (t in terms) { Data.marks[t.number] = Parse.subjects(Sample.subjects(t), listOf(Sample.journal(t)), t); asked["marks/${t.number}"] = now }
        asked["marks/0"] = now; asked["year"] = now
        Data.scores.putAll(Data.marks.values.flatten().flatMap { it.marks }.groupBy { it.lesson })
        field<MutableState<List<Term>>>("terms\$delegate").value = terms
        field<MutableState<List<YearRow>?>>("year\$delegate").value = Parse.year(Sample.year())
        field<MutableState<Account?>>("me\$delegate").value = a
    }

    @Test fun dark() = walk("dark")
    @Test fun light() { RuntimeEnvironment.setQualifiers("+notnight"); walk("light") }

    private fun walk(mode: String) {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        for (n in 1..100) { idle(50); if (Data.ready) break; Thread.sleep(50) }
        assertTrue(Data.ready)
        val view = activity.window.decorView
        fun shot(name: String) {
            idle()
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            val f = File("build/screens/$mode-$name.png").apply { parentFile!!.mkdirs() }
            f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue(f.length() > 5_000)
        }
        shot("0-welcome")
        fill()
        Nav.tab(Screen.Today); shot("1-today")
        Nav.tab(Screen.Diary); shot("2-diary")
        MarksView.works = false; Nav.tab(Screen.Marks); shot("3-marks")
        MarksView.works = true; shot("4-works")
        MarksView.works = false
        Nav.go(Screen.About("Алгебра", Data.term!!.number)); shot("5-subject")
        Nav.tab(Screen.Tasks); shot("6-tasks")
        Nav.tab(Screen.Today); Nav.go(Screen.More); shot("7-more")
        Nav.go(Screen.Look); shot("8-look")
        Nav.go(Screen.Lessons); shot("9-lessons")
        // the widgets are built by the same code that sends them to the home screen
        val today = LocalDate.now()
        val days = Data.weeks.toSortedMap().values.flatten().filter { it.lessons.isNotEmpty() }
        val day = nextDay(days, today, 600)
        val m = android.appwidget.AppWidgetManager.getInstance(activity)
        for ((name, views, high) in listOf(Triple("w1-list", Draw.schedule(activity, m, 1, true, days, day, today, 600), 290), Triple("w2-next", Draw.next(activity, true, day, today, 600), 70))) {
            val d = activity.resources.displayMetrics.density
            val w = views.apply(activity, android.widget.FrameLayout(activity))
            w.measure(android.view.View.MeasureSpec.makeMeasureSpec((330 * d).toInt(), android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec((high * d).toInt(), android.view.View.MeasureSpec.EXACTLY))
            w.layout(0, 0, w.measuredWidth, w.measuredHeight)
            val b = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
            w.draw(Canvas(b))
            File("build/screens/$mode-$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        Nav.tab(Screen.Today)
        Data.weeks.clear(); Data.marks.clear(); Data.scores.clear()
        field<MutableState<Account?>>("me\$delegate").value = null
        activity.finish()
        idle()
    }
}
