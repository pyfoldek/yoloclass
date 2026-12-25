package org.pyfold.yoloclass

import org.pyfold.yoloclass.design.Wall
import org.pyfold.yoloclass.design.slab
import org.pyfold.yoloclass.design.DockPaint
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.pyfold.yoloclass.design.BigButton
import org.pyfold.yoloclass.design.Glyph
import org.pyfold.yoloclass.design.LocalForm
import org.pyfold.yoloclass.design.Motion
import org.pyfold.yoloclass.design.RoundButton
import org.pyfold.yoloclass.design.springy

val LocalHost = staticCompositionLocalOf<MainActivity> { error("no activity") }

/** One bottom sheet for the whole app. */
object Sheets {
    var now by mutableStateOf<(@Composable ColumnScope.() -> Unit)?>(null)
        private set
    fun show(what: @Composable ColumnScope.() -> Unit) { now = what }
    fun hide() { now = null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Root(host: MainActivity) = Wall(Nav.top.toString().substringBefore('(').substringBefore('@').substringAfterLast('.')) { Rooms(host) }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun Rooms(host: MainActivity) = androidx.compose.runtime.CompositionLocalProvider(LocalHost provides host) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(c.background)) {
        if (host.locked) LockScreen(host) else {
            if (!Data.ready) return@Box
            if (Data.me == null && Nav.top != Screen.Login) Welcome() else Screens()
            // lists go under the clock and the battery, but don't mix with them
            Box(Modifier.fillMaxWidth().height(WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()).background(c.background.copy(alpha = 0.92f)))
            Bottom(Modifier.align(Alignment.BottomCenter))
            val sheet = Sheets.now
            if (sheet != null) {
                ModalBottomSheet(
                    onDismissRequest = Sheets::hide,
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    shape = LocalForm.current.shape(36).copy(bottomStart = androidx.compose.foundation.shape.CornerSize(0), bottomEnd = androidx.compose.foundation.shape.CornerSize(0)),
                    containerColor = c.surfaceContainerLow,
                ) { Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp).imePadding(), Arrangement.spacedBy(10.dp)) { sheet() } }
            }
        }
    }
}

@Composable
private fun Screens() {
    BackHandler(Nav.stack.size > 1 || Nav.top != tabs[Prefs.start.coerceIn(0, 3)]) { Nav.back() }
    val saved = rememberSaveableStateHolder()
    val depth = Nav.stack.size
    AnimatedContent(
        Nav.top to depth,
        transitionSpec = {
            val way = if (Nav.deeper) 1 else -1
            (slideInHorizontally(Motion.move()) { way * it / 6 } + fadeIn(Motion.fade())) togetherWith
                (slideOutHorizontally(Motion.move()) { -way * it / 6 } + fadeOut(Motion.fade()))
        },
        label = "screen",
    ) { (screen, n) ->
        saved.SaveableStateProvider("$n:$screen") {
            when (screen) {
                Screen.Today -> TodayScreen()
                Screen.Diary -> DiaryScreen()
                Screen.Marks -> MarksScreen()
                Screen.Tasks -> TasksScreen()
                Screen.More -> MoreScreen()
                Screen.Look -> LookScreen()
                Screen.Privacy -> PrivacyScreen()
                Screen.Rules -> RulesScreen()
                Screen.Search -> SearchScreen()
                Screen.Lessons -> LessonsScreen()
                Screen.Visits -> VisitsScreen()
                Screen.Site -> SiteScreen()
                Screen.Login -> LoginScreen()
                is Screen.About -> SubjectScreen(screen.subject, screen.term)
            }
        }
    }
}

/** Room for the system bars and for the bar that floats below. */
@Composable
fun room(top: Boolean = false): PaddingValues {
    val p = WindowInsets.safeDrawing.asPaddingValues()
    return PaddingValues(12.dp + p.calculateEndPadding(LayoutDirection.Ltr), if (top) p.calculateTopPadding() + 8.dp else 4.dp, 12.dp + p.calculateEndPadding(LayoutDirection.Ltr), p.calculateBottomPadding() + 112.dp)
}

@Composable
fun Header(title: String, text: String? = null, end: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_arrow_back, "Назад", onClick = Nav::back)
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        end()
    }
}

/** The large title of a tab. */
@Composable
fun Title(text: String, more: String? = null, end: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (more != null) Text(more, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

@Composable
fun Empty(@DrawableRes icon: Int, title: String, text: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(104.dp).slab(LocalForm.current.shape(36), MaterialTheme.colorScheme.surfaceContainerHigh), Alignment.Center) {
            Glyph(icon, size = 48.dp, tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

// ---- what floats at the bottom ----

@Composable
private fun Bottom(modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val top = Nav.top
    val web = top == Screen.Site || top == Screen.Login
    val bar = top in tabs && Data.me != null
    Column(
        modifier.fillMaxWidth()
            .then(if (web || Data.me == null) Modifier else Modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to c.background.copy(alpha = 0.9f), 0.8f to c.background)))
            .navigationBarsPadding().padding(horizontal = 12.dp).padding(top = 20.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally,
    ) {
        Said()
        AnimatedContent(
            bar,
            transitionSpec = { (slideInVertically(Motion.move()) { it } + fadeIn()) togetherWith (slideOutVertically(Motion.move()) { it } + fadeOut()) },
            label = "bar",
        ) { if (it) Tabs(top) else Spacer(Modifier.fillMaxWidth()) }
    }
}

@Composable
fun BarBox(content: @Composable RowScope.() -> Unit) {
    val shape = LocalForm.current.shape(36)
    Row(
        Modifier.widthIn(max = 560.dp).fillMaxWidth().slab(shape, DockPaint.back).padding(6.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically, content,
    )
}

@Composable
fun RowScope.BarButton(@DrawableRes icon: Int, text: String, on: Boolean = false, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val back by animateColorAsState(if (on) DockPaint.chosen else DockPaint.chosen.copy(alpha = 0f), Motion.fade(), label = "back")
    val ink = DockPaint.ink(on)
    Column(
        Modifier.weight(1f).springy(source, 0.92f).slab(LocalForm.current.shape(30), back)
            .clickable(source, null, role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(vertical = 9.dp),
        Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally,
    ) {
        Glyph(icon, tint = ink, size = 26.dp)
        Text(text, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun Tabs(top: Screen) = BarBox {
    BarButton(R.drawable.ic_home, "Сегодня", top == Screen.Today) { Nav.tab(Screen.Today) }
    BarButton(R.drawable.ic_menu_book, "Дневник", top == Screen.Diary) { Nav.tab(Screen.Diary) }
    BarButton(R.drawable.ic_star, "Оценки", top == Screen.Marks) { Nav.tab(Screen.Marks) }
    BarButton(R.drawable.ic_fact_check, "Задания", top == Screen.Tasks) { Nav.tab(Screen.Tasks) }
}

@Composable
fun SheetTitle(title: String, text: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Said() {
    val c = MaterialTheme.colorScheme
    var last by remember { mutableStateOf("") }
    val text = Data.said
    LaunchedEffect(text) {
        if (text != null) {
            last = text
            delay(3500)
            Data.said = null
        }
    }
    AnimatedVisibility(text != null, enter = fadeIn() + scaleIn(Motion.move(), 0.9f), exit = fadeOut() + scaleOut(targetScale = 0.9f)) {
        Text(
            text ?: last,
            Modifier.slab(CircleShape, c.inverseSurface).padding(horizontal = 22.dp, vertical = 14.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = c.inverseOnSurface, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun LockScreen(host: MainActivity) {
    val ask = { host.askPerson("YoloClass") { host.locked = false } }
    LaunchedEffect(Unit) { ask() }
    BackHandler { host.moveTaskToBack(true) }
    Column(Modifier.fillMaxSize().padding(24.dp).navigationBarsPadding(), Arrangement.Bottom, Alignment.CenterHorizontally) {
        Empty(R.drawable.ic_lock, "Дневник под замком", modifier = Modifier.weight(1f).padding(top = 160.dp))
        BigButton("Открыть", Modifier.fillMaxWidth(), R.drawable.ic_fingerprint, onClick = { ask() })
    }
}
