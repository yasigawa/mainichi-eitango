package jp.eitango

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class Show(val label: String) { ALL("すべて"), NEW("まだ"), WEAK("苦手"), LEARNED("覚えた"), STAR("★") }
private enum class Hide(val label: String) { NONE("隠さない"), JA("日本語を隠す"), EN("英語を隠す") }

@Composable fun NotebookScreen(m: AppModel) {
    var levels by remember { mutableStateOf(setOf(1)) }
    var kind by remember { mutableStateOf(Kind.WORD) }
    var show by remember { mutableStateOf(Show.ALL) }
    var hide by remember { mutableStateOf(Hide.NONE) }
    var query by remember { mutableStateOf("") }
    var opened by remember(hide) { mutableStateOf(emptySet<String>()) }
    var cards by remember { mutableStateOf<List<Entry>?>(null) }

    val words = remember(levels, kind, show, query, m.stats, m.stars) {
        val q = query.trim()
        // 検索中は学年・種類に関係なく全体から探す
        m.all.filter { e ->
            (if (q.isEmpty()) e.level in levels && e.kind == kind
            else e.en.contains(q, ignoreCase = true) || q in e.ja) &&
                when (show) {
                    Show.ALL -> true
                    Show.NEW -> m.stats[e.en]?.learned != true
                    Show.WEAK -> m.stats[e.en]?.weak == true
                    Show.LEARNED -> m.stats[e.en]?.learned == true
                    Show.STAR -> e.en in m.stars
                }
        }
    }

    cards?.let { Cards(m, it, jaFirst = hide == Hide.EN) { cards = null }; return }

    Page("単語帳", Pic.NOTEBOOK, m::home) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Panel(gap = 6.dp) {
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("さがす（英語・日本語）") },
                    shape = RoundedCornerShape(12.dp),
                )
                if (query.isBlank()) {
                    Choice("学年", grades, { it in levels }) { levels = levels.toggle(it) }
                    Choice("種類", kinds, { it == kind }) { kind = it }
                }
                Choice("しぼりこみ", Show.entries.map { it to it.label }, { it == show }) { show = it }
                Choice("隠す（押すと見える）", Hide.entries.map { it to it.label }, { it == hide }) { hide = it }
                Note("${words.size}件")
            } }
            items(words, key = { it.en }) { e ->
                val open = hide == Hide.NONE || e.en in opened
                Panel(Modifier.clickable(enabled = hide != Hide.NONE) { opened = if (e.en in opened) opened - e.en else opened + e.en }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (open || hide != Hide.EN) e.en else "・・・・・", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Navy)
                            Text(if (open || hide != Hide.JA) e.body else "・・・・・", fontSize = 16.sp)
                        }
                        if (open || hide != Hide.EN) Speak(m, e.en)
                        Star(m, e)
                    }
                }
            }
        }
        if (words.isEmpty()) Note("あてはまるものがありません")
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { Big("めくる", Pic.CARDS) { cards = words } }
            Box(Modifier.weight(1f)) { Sub("${minOf(20, words.size)}問テスト", Pic.TEST) { m.start("単語帳テスト", words.shuffled().take(20), m.settings.dir) } }
        }
    }
}

@Composable private fun Star(m: AppModel, e: Entry) {
    val on = e.en in m.stars
    TextButton({ m.toggleStar(e) }, contentPadding = PaddingValues(0.dp)) {
        Text(if (on) "★" else "☆", fontSize = 26.sp, color = if (on) Color(0xFFE09A00) else Cream.edge, modifier = Modifier.semantics { contentDescription = if (on) "印を外す" else "印をつける" })
    }
}

/** 紙の単語カードのように、押すと裏返る */
@Composable private fun Cards(m: AppModel, start: List<Entry>, jaFirst: Boolean, onClose: () -> Unit) = Page("カード", Pic.CARDS, onClose) {
    BackHandler(onBack = onClose)
    var list by remember { mutableStateOf(start) }
    var i by remember { mutableIntStateOf(0) }
    var back by remember(i, list) { mutableStateOf(false) }
    val e = list[i]
    val english = back == jaFirst
    LaunchedEffect(e, english) { if (english && m.settings.voice) m.speak(e.en) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("${i + 1} / ${list.size}", fontSize = 16.sp)
        TextButton({ list = list.shuffled(); i = 0 }) { Text("順番をまぜる") }
    }
    val card = RoundedCornerShape(20.dp)
    Column(
        Modifier.weight(1f).fillMaxWidth()
            .background(Cream.edge, card).padding(bottom = 5.dp)
            .background(Brush.verticalGradient(listOf(Color.White, Cream.bottom)), card).border(2.dp, Cream.border, card).clip(card)
            .clickable { back = !back }.verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Text(
            if (english) e.en else e.body, fontSize = if (e.isLong) 26.sp else 38.sp, lineHeight = if (e.isLong) 36.sp else 48.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Navy,
        )
        Spacer(Modifier.height(16.dp))
        Note("押すと裏返る")
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        if (english || back) Speak(m, e.en)
        Star(m, e)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { Sub("← 前") { if (i > 0) i-- } }
        Box(Modifier.weight(1f)) { Big(if (i + 1 < list.size) "次 →" else "終わる") { if (i + 1 < list.size) i++ else onClose() } }
    }
}
