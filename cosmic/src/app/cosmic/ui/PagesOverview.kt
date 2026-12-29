package app.cosmic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cosmic.core.LocalSkin
import com.android.launcher3.uioverrides.QuickstepLauncher
import com.android.launcher3.CellLayout
import com.android.launcher3.R
import com.android.launcher3.popup.WorkspaceLongPressOptions
import kotlinx.coroutines.delay

/** Every page side by side: to go to one, move or remove it, choose the main one, or add another. */
object PagesOverview {

    fun show(launcher: QuickstepLauncher) {
        CosmicOverlay.show(launcher, "pages") { overlay, shown ->
            val edits = launcher.cosmicHome.edits
            val workspace = launcher.workspace
            edits.version
            val pages = edits.pages()
            val locked = edits.isLocked
            val list = rememberLazyListState(initialFirstVisibleItemIndex = (workspace.nextPage - 1).coerceAtLeast(0))
            Column(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        alpha = shown().coerceIn(0f, 1f)
                        scaleX = 1.06f - 0.06f * shown()
                        scaleY = scaleX
                    }
                    .drawBehind { drawRect(Color(0xFF07090E), alpha = 0.92f) }
                    .pointerInput(Unit) { detectTapGestures { overlay.close(true) } }
                    .systemBarsPadding(),
            ) {
                Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Label(
                        stringResource(R.string.cosmic_pages_in, stringResource(LocalSkin.current.theme.nameRes)),
                        25.sp, Color.White, Modifier.weight(1f),
                    )
                    PageButton("x", stringResource(R.string.cosmic_close)) { overlay.close(true) }
                }
                LazyRow(
                    Modifier.padding(top = 26.dp),
                    state = list,
                    contentPadding = PaddingValues(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    itemsIndexed(pages, key = { _, id -> id }) { index, id ->
                        val page = workspace.getScreenWithId(id) ?: return@itemsIndexed
                        val main = workspace.defaultPage == index
                        Column(Modifier.animateItem(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .pressable(0.97f) {
                                        overlay.close(true)
                                        workspace.snapToPage(workspace.getPageIndexForScreenId(id))
                                    }
                                    .size(SHOT_WIDTH, SHOT_HEIGHT)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .border(
                                        if (main) 2.dp else 1.dp,
                                        if (main) LocalSheet.current.accent else Color.White.copy(alpha = 0.15f),
                                        RoundedCornerShape(24.dp),
                                    ),
                            ) { PageShot(page) }
                            Label(
                                stringResource(if (main) R.string.cosmic_page_main else R.string.cosmic_page_number, index + 1),
                                15.sp, Color.White, Modifier.padding(top = 11.dp, bottom = 6.dp),
                            )
                            if (!locked) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PageButton("house", stringResource(R.string.cosmic_page_make_main), on = main) { edits.setMainPage(index) }
                                    PageButton("back", stringResource(R.string.cosmic_page_left), enabled = edits.canMoveLeft(id)) {
                                        edits.movePage(index, index - 1)
                                    }
                                    PageButton("x", stringResource(R.string.cosmic_page_remove), enabled = edits.canRemove(id)) {
                                        edits.removePage(id)
                                    }
                                }
                            }
                        }
                    }
                    if (!locked) {
                        item(key = "new") {
                            Column(
                                Modifier.pressable(0.97f) { edits.newPage() }
                                    .size(SHOT_WIDTH, SHOT_HEIGHT).clip(RoundedCornerShape(24.dp))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(24.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                            ) {
                                Drawn("plus", 30.dp, Color.White)
                                Label(stringResource(R.string.cosmic_page_add), 15.sp, Color.White)
                            }
                        }
                    }
                }
                Label(
                    stringResource(if (LocalSkin.current.theme.plain) R.string.cosmic_pages_note else R.string.cosmic_pages_note_theme), 14.5.sp, Color(0xFFB8BEC9),
                    Modifier.padding(horizontal = 22.dp, vertical = 18.dp), maxLines = 4,
                )
                if (!locked) {
                    Row(Modifier.padding(horizontal = 22.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        WideButton("widget", stringResource(R.string.cosmic_menu_widgets), Modifier.weight(1f)) {
                            overlay.close(true)
                            WorkspaceLongPressOptions.openWidgetPicker(launcher)
                        }
                        WideButton("grid", stringResource(R.string.cosmic_menu_apps), Modifier.weight(1f)) {
                            overlay.close(true)
                            AppPicker.showAdd(launcher)
                        }
                    }
                }
            }
        }
    }

    /** The page itself, drawn small. */
    @Composable
    private fun PageShot(page: CellLayout) {
        // What is on the page may still be settling when this opens or a page has moved.
        val frame = remember(page) { mutableIntStateOf(0) }
        LaunchedEffect(page) {
            repeat(6) {
                delay(120)
                frame.intValue++
            }
        }
        Box(
            Modifier.fillMaxSize().drawWithContent {
                frame.intValue
                if (page.width == 0 || page.height == 0) return@drawWithContent
                val fit = minOf(size.width / page.width, size.height / page.height)
                drawIntoCanvas { canvas ->
                    val native = canvas.nativeCanvas
                    native.save()
                    native.translate((size.width - page.width * fit) / 2, (size.height - page.height * fit) / 2)
                    native.scale(fit, fit)
                    page.draw(native)
                    native.restore()
                }
            },
        )
    }

    @Composable
    private fun PageButton(icon: String, description: String, on: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
        val colors = LocalSheet.current
        Box(
            Modifier.pressable(0.88f) { if (enabled) onClick() }.size(42.dp)
                .graphicsLayer { alpha = if (enabled) 1f else 0.3f }
                .clip(CircleShape).background(if (on) colors.accent else Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Drawn(icon, 18.dp, if (on) colors.onAccent else Color.White, description = description) }
    }

    @Composable
    private fun WideButton(icon: String, name: String, modifier: Modifier, onClick: () -> Unit) = Row(
        modifier.pressable(onClick = onClick).height(50.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Drawn(icon, 20.dp, Color.White)
        Label(name, 16.sp, Color.White)
    }

    private val SHOT_WIDTH = 176.dp
    private val SHOT_HEIGHT = 340.dp
}
