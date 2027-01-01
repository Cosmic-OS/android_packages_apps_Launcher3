package app.cosmic.ui

import app.cosmic.home.CosmicHome
import app.cosmic.core.LocalSkin
import app.cosmic.core.LocalCosmic
import android.view.WindowInsetsController
import kotlin.math.roundToInt
import app.cosmic.glass.glass
import app.cosmic.glass.GlassKind
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.cosmic.core.Palette
import app.cosmic.core.Step
import com.android.launcher3.R
import kotlinx.coroutines.delay
import android.graphics.RectF
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import app.cosmic.glass.KnobGlass
import kotlin.math.abs

/** Colours for menus and dialogs. */
@Immutable
data class SheetColors(
    val sheet: Color,
    val raised: Color,
    val ink: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val ring: Color,
) {
    companion object {
        /** Readable whatever colours the theme has been given, so the place to change them always works. */
        val Neutral = SheetColors(
            sheet = Color(0xFF1C1D22),
            raised = Color(0xFF2B2C32),
            ink = Color(0xFFF2F2F2),
            muted = Color(0xFFA6A7AD),
            accent = Color(0xFFF2F2F2),
            onAccent = Color(0xFF111111),
            ring = Color(0x33FFFFFF),
        )

        /** The theme's colours on dark or pale glass, unless someone has chosen colours that can't be read on it. */
        fun onGlass(palette: Palette): SheetColors {
            val sheet = if (palette.dark) lerp(Color(0xFF0D0F18), palette.sheet.copy(red = palette.sheet.red * 0.72f, green = palette.sheet.green * 0.72f, blue = palette.sheet.blue * 0.72f), 0.5f) else palette.sheet
            val light = maxOf(palette.ink.luminance(), sheet.luminance()) + 0.05f
            val dark = minOf(palette.ink.luminance(), sheet.luminance()) + 0.05f
            if (light / dark < 4.5f) return Neutral
            return of(palette).copy(sheet = sheet, raised = palette.ink.copy(alpha = 0.13f))
        }

        fun of(palette: Palette) = SheetColors(
            sheet = palette.sheet,
            raised = palette.raised,
            ink = palette.ink,
            muted = palette.muted,
            accent = palette.accent,
            onAccent = palette.onAccent,
            ring = palette.line,
        )
    }
}

val LocalSheet = compositionLocalOf { SheetColors.Neutral }

/** A pane of the theme's glass with what is on it cut to its shape. Its colours are those of [SheetColors.onGlass]. */
@Composable
fun Modifier.sheetGlass(corner: Dp): Modifier =
    glass(corner, LocalSheet.current.sheet, GlassKind.SHEET, LocalSkin.current.look.glass).clip(RoundedCornerShape(corner))

/** Comes up from below the screen as [shown] goes to 1. */
fun Modifier.rising(shown: () -> Float): Modifier = layout { measurable, room ->
    val placed = measurable.measure(room)
    layout(placed.width, placed.height) { placed.place(0, ((1f - shown()) * placed.height).roundToInt()) }
}

/** A centred card in its own window, so the keyboard and back button work without the launcher. */
@Composable
fun CosmicDialog(onDismiss: () -> Unit, width: Dp = 320.dp, content: @Composable ColumnScope.() -> Unit) =
    SheetWindow(onDismiss, scrim = 0.45f) { shown ->
        Column(
            Modifier
                .align(Alignment.Center)
                .systemBarsPadding()
                .imePadding()
                .padding(16.dp)
                .graphicsLayer {
                    alpha = shown()
                    scaleX = 0.96f + 0.04f * shown()
                    scaleY = scaleX
                }
                .widthIn(max = width)
                .fillMaxWidth()
                .sheetGlass(28.dp)
                // Taps on the card itself must not close it.
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

/** A panel along the bottom that leaves the home screen in view, for changes that show as they are made. */
@Composable
fun BottomSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    SheetWindow(onDismiss, scrim = 0f) { shown ->
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .rising(shown)
                .imePadding()
                .padding(GlassSheetGap)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .sheetGlass(36.dp)
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

/** A pane of glass floating above the lower edge, as tall as [body] and a row of tabs. The home screen steps back for it. */
@Composable
fun GlassSheet(onDismiss: () -> Unit, body: Dp, content: @Composable ColumnScope.() -> Unit) =
    SheetWindow(onDismiss, scrim = 0f) { shown ->
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .offset { IntOffset(0, ((1f - shown()) * (body + 200.dp).toPx()).roundToInt()) }
                .imePadding()
                .padding(GlassSheetGap)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .glass(44.dp, LocalSheet.current.sheet, GlassKind.SHEET)
                .clip(RoundedCornerShape(44.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }

val GlassSheetGap = 10.dp

/** Everything of a [GlassSheet] but its body and the system's bar. */
val GlassSheetFrame = 76.dp

@Composable
private fun SheetWindow(
    onDismiss: () -> Unit,
    scrim: Float,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(shown: () -> Float) -> Unit,
) {
    val dismiss by rememberUpdatedState(onDismiss)
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val shown = remember { Animatable(0f) }
        LaunchedEffect(Unit) { shown.animateTo(1f, tween(190)) }
        // The window's own dimming can't be animated with the card.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // This window's bars are its own. Without a scrim what is behind them is still the home screen.
        val launcher = LocalCosmic.current.launcher
        // Asked again for every theme that is tried on.
        val bright = LocalSkin.current.let { CosmicHome.isBright(launcher) }
        SideEffect {
            window?.setDimAmount(0f)
            val bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window?.insetsController?.setSystemBarsAppearance(if (scrim < 0.3f && bright) bars else 0, bars)
        }
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = shown.value * scrim) }
                .pointerInput(Unit) { detectTapGestures { dismiss() } },
        ) { content { shown.value } }
    }
}

@Composable
fun SheetSwitch(title: String, checked: Boolean, note: String? = null, onChange: (Boolean) -> Unit) {
    val colors = LocalSheet.current
    val knob by animateFloatAsState(if (checked) 1f else 0f, spring(0.75f, 420f), label = "switch")
    val touch = remember { MutableInteractionSource() }
    val isPressed by touch.collectIsPressedAsState()
    // It stays a drop until it has arrived.
    val clear by animateFloatAsState(if (isPressed || abs(knob - if (checked) 1f else 0f) > 0.04f) 1f else 0f, spring(0.6f, 500f), label = "drop")
    val glass = remember { KnobGlass() }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, interactionSource = touch, indication = null, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Label(title, 14.5.sp, colors.ink)
            note?.let { Label(it, 12.sp, colors.muted, maxLines = 2) }
        }
        Box(
            Modifier.size(52.dp, 30.dp).drawBehind {
                val share = knob.coerceIn(0f, 1f)
                val lane = RectF(0f, 0f, size.width, size.height)
                val track = lerp(colors.raised, colors.accent, share)
                drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
                val room = RectF(lane).apply { inset(0f, -2.dp.toPx()) }
                val end = size.height / 2
                glass.draw(
                    drawContext.canvas.nativeCanvas, end + (size.width - 2 * end) * share, end, 22.dp.toPx(), lerp(colors.muted, colors.onAccent, share).toArgb(),
                    clear.coerceIn(0f, 1f), 0f, lane, track.toArgb(), track.toArgb(), 0f, room, density,
                )
            },
        )
    }
}

@Composable
fun StepOption(title: String, value: Step, onChange: (Step) -> Unit) {
    SheetHeading(title)
    Segments(
        listOf(
            Step.SMALL to stringResource(R.string.cosmic_small),
            Step.MEDIUM to stringResource(R.string.cosmic_medium),
            Step.LARGE to stringResource(R.string.cosmic_large),
        ),
        value,
        onSelect = onChange,
    )
}

/** A number with minus and plus. */
@Composable
fun SheetStepper(title: String, value: Int, range: IntRange, say: @Composable (Int) -> String = { it.toString() }, onChange: (Int) -> Unit) {
    val colors = LocalSheet.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(title, 14.5.sp, colors.ink, Modifier.weight(1f))
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(colors.raised),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fewer = value > range.first
            val more = value < range.last
            IconTap(
                Icons.Rounded.Remove, stringResource(R.string.cosmic_fewer, title),
                if (fewer) colors.ink else colors.muted.copy(alpha = 0.4f), 18.dp, 40.dp,
            ) { if (fewer) onChange(value - 1) }
            Label(say(value), 15.sp, colors.ink, Modifier.widthIn(min = 24.dp), align = TextAlign.Center)
            IconTap(
                Icons.Rounded.Add, stringResource(R.string.cosmic_more_of, title),
                if (more) colors.ink else colors.muted.copy(alpha = 0.4f), 18.dp, 40.dp,
            ) { if (more) onChange(value + 1) }
        }
    }
}

@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier) =
    Label(text, 18.sp, LocalSheet.current.ink, modifier, weight = FontWeight.Medium)

@Composable
fun SheetHeading(text: String, value: String? = null) {
    val colors = LocalSheet.current
    Row(Modifier.fillMaxWidth()) {
        Label(text, 12.sp, colors.muted, Modifier.weight(1f))
        value?.let { Label(it, 12.sp, colors.ink) }
    }
}

@Composable
fun SheetNote(text: String) = Label(text, 13.sp, LocalSheet.current.muted, maxLines = 8)

@Composable
fun SheetButton(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    val colors = LocalSheet.current
    Box(
        modifier
            .pressable(onClick = onClick)
            .fillMaxWidth()
            .height(46.dp)
            .clip(CircleShape)
            .background(if (primary) colors.accent else colors.raised),
        contentAlignment = Alignment.Center,
    ) {
        Label(text, 14.sp, if (primary) colors.onAccent else colors.ink, weight = FontWeight.Medium)
    }
}

@Composable
fun SheetRow(title: String, note: String? = null, checked: Boolean = false, leading: @Composable (() -> Unit)? = null, onClick: () -> Unit) {
    val colors = LocalSheet.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Label(title, 14.5.sp, colors.ink)
            note?.let { Label(it, 12.sp, colors.muted, maxLines = 2) }
        }
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(18.dp), tint = colors.accent)
    }
}

/** One of a few choices, side by side. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val colors = LocalSheet.current
    Row(
        modifier.fillMaxWidth().clip(CircleShape).background(colors.raised).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, name) ->
            val active = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(if (active) colors.accent else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .semantics { this.selected = active }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label(name, 14.sp, if (active) colors.onAccent else colors.ink)
            }
        }
    }
}

/** A plain level, or with [track] a position along a range of colours. [onDone] is called once it is let go. */
@Composable
fun SheetSlider(name: String, value: Float, track: List<Color>? = null, onDone: () -> Unit = {}, onChange: (Float) -> Unit) {
    val colors = LocalSheet.current
    val update by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val thumb = 22.dp
    val glass = remember { KnobGlass() }
    var isHeld by remember { mutableStateOf(false) }
    var isDragged by remember { mutableStateOf(false) }
    val clear by animateFloatAsState(if (isHeld) 1f else 0f, spring(0.6f, 500f), label = "drop")
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress {
                    update(it.coerceIn(0f, 1f))
                    done()
                    true
                }
            }
            .pointerInput(Unit) {
                val inset = thumb.toPx() / 2
                detectTapGestures(
                    onPress = {
                        isHeld = true
                        // Whoever drags it takes over.
                        if (tryAwaitRelease() || !isDragged) isHeld = false
                    },
                ) {
                    update(((it.x - inset) / (size.width - inset * 2)).coerceIn(0f, 1f))
                    done()
                }
            }
            .pointerInput(Unit) {
                val inset = thumb.toPx() / 2
                fun drop() {
                    isDragged = false
                    isHeld = false
                }
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragged = true
                        isHeld = true
                    },
                    onDragEnd = {
                        drop()
                        done()
                    },
                    onDragCancel = ::drop,
                ) { change, _ ->
                    update(((change.position.x - inset) / (size.width - inset * 2)).coerceIn(0f, 1f))
                }
            }
            .drawBehind {
                val radius = thumb.toPx() / 2
                val bar = (if (track == null) 6.dp else 14.dp).toPx()
                val top = (size.height - bar) / 2
                val corner = androidx.compose.ui.geometry.CornerRadius(bar / 2)
                val at = radius + (size.width - radius * 2) * value.coerceIn(0f, 1f)
                val offset = androidx.compose.ui.geometry.Offset(0f, top)
                val full = androidx.compose.ui.geometry.Size(size.width, bar)
                if (track == null) {
                    drawRoundRect(colors.raised, offset, full, corner)
                    drawRoundRect(colors.accent, offset, full.copy(width = at), corner)
                } else {
                    drawRoundRect(Brush.horizontalGradient(track), offset, full, corner)
                }
                val drop = clear.coerceIn(0f, 1f)
                // On a range of colours the drop has the one it stands on.
                val here = if (track == null) colors.accent else colourAt(track, value)
                glass.draw(
                    drawContext.canvas.nativeCanvas, at, size.height / 2, radius * 2, colors.accent.toArgb(), drop, 0f,
                    RectF(0f, top, size.width, top + bar), here.toArgb(), (if (track == null) colors.raised else here).toArgb(), at,
                    RectF(-radius, 0f, size.width + radius, size.height), density,
                )
                drawCircle(colors.sheet, radius * 0.45f, androidx.compose.ui.geometry.Offset(at, size.height / 2), alpha = 1f - drop)
            },
    )
}

@Composable
fun SheetField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    autoFocus: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    onDone: () -> Unit = {},
) {
    val colors = LocalSheet.current
    val focus = remember { FocusRequester() }
    if (autoFocus) {
        LaunchedEffect(Unit) {
            // The dialog window has to exist before it can take the keyboard.
            delay(120)
            focus.requestFocus()
        }
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().focusRequester(focus),
        singleLine = singleLine,
        textStyle = TextStyle(color = colors.ink, fontSize = 15.sp, fontFamily = LocalFont.current),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (singleLine) imeAction else ImeAction.Default,
        ),
        keyboardActions = KeyboardActions(onAny = { onDone() }),
        decorationBox = { field ->
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(colors.raised).padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) Label(hint, 15.sp, colors.muted, maxLines = 3)
                field()
            }
        },
    )
}

/** A rounded square showing a background colour with a dot of the accent. */
@Composable
fun SwatchBox(base: Color, accent: Color, active: Boolean, size: Dp = 46.dp) {
    val colors = LocalSheet.current
    val shape = RoundedCornerShape(size * 0.32f)
    Box(
        Modifier.size(size).clip(shape).background(base)
            .border(if (active) 2.dp else 1.dp, if (active) colors.accent else colors.ring, shape),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.32f).clip(CircleShape).background(accent))
    }
}

/** The colour at [share] of a range of colours. */
private fun colourAt(track: List<Color>, share: Float): Color {
    val place = share.coerceIn(0f, 1f) * (track.size - 1)
    val from = place.toInt().coerceAtMost(track.size - 1)
    return lerp(track[from], track[minOf(from + 1, track.size - 1)], place - from)
}
