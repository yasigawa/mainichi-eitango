package jp.eitango

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ---- 色 ----

internal val Navy = Color(0xFF1B3566)
private val Ink = Color(0xFF2B2B33)
internal val Blue = Color(0xFF2A6FD6)

internal val AppColors = lightColorScheme(
    primary = Color(0xFF1F5FBF), onPrimary = Color.White,
    background = Color(0xFFFFF6E6), onBackground = Ink,
    surface = Color(0xFFFFFAF2), onSurface = Ink,
    surfaceVariant = Color(0xFFFBEFE3), onSurfaceVariant = Color(0xFF46536F),
    surfaceContainerHigh = Color(0xFFFFFAF2),
    outline = Color(0xFFD9BDAA), outlineVariant = Color(0xFFEBD9CB),
    error = Color(0xFFB3261E),
)

/** 画面全体の背景 */
internal val Backdrop = Brush.linearGradient(
    0f to Color(0xFFFFF7E4), 0.5f to Color(0xFFFCE9E9), 1f to Color(0xFFDDF0F8),
)

/** ボタンや枠の色の組。edge は下側の厚みの色 */
internal class Tone(val top: Color, val bottom: Color, val edge: Color, val border: Color, val fg: Color)

internal val Cream = Tone(Color(0xFFFFFCF6), Color(0xFFFCEFE4), Color(0xFFDDBFAC), Color(0xFFE5CBBB), Navy)
internal val Primary = Tone(Color(0xFF3488E6), Color(0xFF2A66CB), Color(0xFF1D4C9E), Color(0xFF2A6FD6), Color.White)
internal val Good = Tone(Color(0xFFE6F8E3), Color(0xFFC9EDC8), Color(0xFF8CC98D), Color(0xFF8FD091), Color(0xFF14501A))
internal val Bad = Tone(Color(0xFFFFE9E5), Color(0xFFFFD3CE), Color(0xFFEB9C98), Color(0xFFF2A6A0), Color(0xFF8A1A1A))

// ---- 絵 ----

/**
 * 画面で使う絵。assets/pic/ に「ファイル名.png」か「ファイル名.webp」を置くと表示される。
 * まだファイルがない絵は、代わりに emoji を出す。
 */
enum class Pic(val file: String, val emoji: String) {
    CHARA_YET("chara_yet", "😤"), CHARA_PASS("chara_pass", "🎉"), CHARA_FAIL("chara_fail", "😢"),
    CHARA_PRACTICE("chara_practice", "💪"), CHARA_EMPTY("chara_empty", "😌"),
    CALENDAR("ic_calendar", "📅"), FLAME("ic_flame", "🔥"), TEST("ic_test", "📝"), LEARNED("ic_learned", "📙"),
    NOTEBOOK("ic_notebook", "📚"), PRACTICE("ic_practice", "✏️"), SPELL("ic_spell", "🔤"), WEAK("ic_weak", "🔍"), RECORD("ic_record", "🏆"),
    SETTINGS("ic_settings", "⚙️"),
    PHONE_NG("ic_phone_ng", "📵"), GAME_NG("ic_game_ng", "🔒"), PHONE_OK("ic_phone_ok", "📱"), GAME_OK("ic_game_ok", "🎮"),
    SPEAKER("ic_speaker", "🔊"), CORRECT("ic_correct", "⭕"), WRONG("ic_wrong", "❌"),
    TIMER("ic_timer", "⏰"), RETRY("ic_retry", "🔁"), CARDS("ic_cards", "🃏"),
}

private object Pics {
    private val cache = mutableMapOf<Pic, ImageBitmap?>()
    fun get(ctx: Context, p: Pic): ImageBitmap? = cache.getOrPut(p) {
        listOf("webp", "png").firstNotNullOfOrNull { ext ->
            runCatching { ctx.assets.open("pic/${p.file}.$ext").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
        }
    }
}

/** 飾りの絵。読み上げの対象にはしない */
@Composable internal fun Art(p: Pic, height: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val image = remember(p) { Pics.get(ctx, p) }
    if (image != null) Image(image, null, modifier.height(height), filterQuality = FilterQuality.Medium)
    else {
        // 文字の大きさの設定に関係なく、枠に収める
        val size = with(LocalDensity.current) { (height * 0.76f).toSp() }
        Box(modifier.height(height), Alignment.Center) {
            Text(p.emoji, Modifier.clearAndSetSemantics {}, fontSize = size, lineHeight = size * 1.2f, maxLines = 1, softWrap = false)
        }
    }
}

// ---- 部品 ----

/** 下に厚みのある、押すと沈むボタン */
@Composable internal fun Raised(
    onClick: () -> Unit, tone: Tone, modifier: Modifier = Modifier, enabled: Boolean = true, minHeight: Dp = 46.dp,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    Box(
        modifier.alpha(if (enabled) 1f else 0.45f).clip(shape).background(if (down) Color.Transparent else tone.edge)
            .clickable(touch, LocalIndication.current, enabled, role = Role.Button, onClick = onClick)
            .padding(top = if (down) 4.dp else 0.dp, bottom = if (down) 0.dp else 4.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides tone.fg) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = minHeight)
                    .background(Brush.verticalGradient(listOf(tone.top, tone.bottom)), shape)
                    .border(1.5.dp, tone.border, shape).padding(horizontal = 14.dp, vertical = 6.dp),
                arrangement, Alignment.CenterVertically, content,
            )
        }
    }
}

/** 画面でいちばん大切なボタン */
@Composable internal fun Big(text: String, pic: Pic? = null, enabled: Boolean = true, onClick: () -> Unit) =
    Raised(onClick, Primary, Modifier.fillMaxWidth(), enabled, 52.dp) {
        if (pic != null) Art(pic, 32.dp)
        Text(text, Modifier.weight(1f, fill = false), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

@Composable internal fun Sub(text: String, pic: Pic? = null, onClick: () -> Unit) =
    Raised(onClick, Cream, Modifier.fillMaxWidth()) {
        if (pic != null) Art(pic, 32.dp)
        Text(text, Modifier.weight(1f, fill = false), fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

/** 内容をまとめる白っぽい枠 */
@Composable internal fun Panel(modifier: Modifier = Modifier, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.78f), shape).border(1.5.dp, Cream.border, shape)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        Arrangement.spacedBy(gap), content = content,
    )
}

@Composable internal fun Heading(text: String) = Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Navy)

/** 白いふちのついた大きな文字 */
@Composable internal fun OutlinedTitle(text: String, tone: Tone) {
    val style = TextStyle(fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
    val width = with(LocalDensity.current) { 8.dp.toPx() }
    Box(contentAlignment = Alignment.Center) {
        Text(text, Modifier.clearAndSetSemantics {}, style = style.copy(color = Color.White, drawStyle = Stroke(width, join = StrokeJoin.Round)))
        Text(text, style = style.copy(brush = Brush.verticalGradient(listOf(lerp(tone.fg, Color.White, 0.22f), tone.fg))))
    }
}

/** 今日の状態や合否を大きく見せる枠 */
@Composable internal fun Banner(tone: Tone, pic: Pic, title: String, sub: String, left: Pic? = null, right: Pic? = null) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().background(tone.edge, shape).padding(bottom = 5.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(tone.top, tone.bottom)))
                .drawBehind { decorate(tone) }.border(2.dp, tone.border, shape).padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Art(pic, 88.dp)
            OutlinedTitle(title, tone)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (left != null) Art(left, 26.dp)
                Text(sub, Modifier.weight(1f, fill = false), color = tone.fg, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (right != null) Art(right, 26.dp)
            }
        }
    }
}

/** 枠の中の水玉・しま・丸・星 */
private fun DrawScope.decorate(tone: Tone) {
    val c = tone.border.copy(alpha = 0.45f)
    val w = size.width
    val h = size.height
    val u = 1.dp.toPx()
    drawCircle(c.copy(alpha = 0.22f), 62 * u, Offset(8 * u, 4 * u))
    drawCircle(c.copy(alpha = 0.22f), 58 * u, Offset(w - 4 * u, h))
    drawCircle(c, 70 * u, Offset(12 * u, 2 * u), style = Stroke(1.5f * u))
    drawCircle(c, 64 * u, Offset(w - 6 * u, h - 4 * u), style = Stroke(1.5f * u))
    for (i in 0..5) for (j in 0..3) drawCircle(c, 1.6f * u, Offset(w - (66 - i * 9) * u, (14 + j * 9) * u))
    for (i in 0..5) drawLine(c, Offset((14 + i * 9) * u, h - 8 * u), Offset((26 + i * 9) * u, h - 26 * u), 2.5f * u, StrokeCap.Round)
    val gold = Color(0xFFF6BE4B)
    sparkle(Offset(w * 0.16f, h * 0.26f), 9 * u, gold)
    sparkle(Offset(w * 0.86f, h * 0.36f), 8 * u, gold)
    sparkle(Offset(w * 0.09f, h * 0.55f), 5 * u, tone.border)
    sparkle(Offset(w * 0.93f, h * 0.58f), 5 * u, tone.border)
}

private fun DrawScope.sparkle(at: Offset, r: Float, color: Color) {
    val k = r * 0.2f
    drawPath(Path().apply {
        moveTo(at.x, at.y - r)
        quadraticTo(at.x + k, at.y - k, at.x + r, at.y)
        quadraticTo(at.x + k, at.y + k, at.x, at.y + r)
        quadraticTo(at.x - k, at.y + k, at.x - r, at.y)
        quadraticTo(at.x - k, at.y - k, at.x, at.y - r)
        close()
    }, color)
}

/** ボタンの横につけるキラキラ */
@Composable internal fun Sparkles() = Spacer(
    Modifier.size(28.dp).drawBehind {
        val gold = Color(0xFFFFE08A)
        sparkle(Offset(size.width * 0.35f, size.height * 0.35f), size.width * 0.32f, gold)
        sparkle(Offset(size.width * 0.8f, size.height * 0.6f), size.width * 0.2f, gold)
        sparkle(Offset(size.width * 0.38f, size.height * 0.88f), size.width * 0.13f, gold)
    }
)
