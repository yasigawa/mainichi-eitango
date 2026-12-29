package jp.eitango

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class Range(val label: String) { ALL("すべて"), NEW("まだ"), WEAK("苦手"), STAR("★") }

/** スペルテストの範囲を選ぶ画面 */
@Composable fun SpellScreen(m: AppModel) = Page("スペルテスト", Pic.SPELL, m::home) {
    var listen by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(Hint.COUNT) }
    var range by remember { mutableStateOf(Range.ALL) }
    var levels by remember { mutableStateOf(m.settings.levels) }
    var count by remember { mutableIntStateOf(10) }
    val words = m.all.filter { it.canSpell && it.level in levels }
    fun pool(r: Range) = words.filter {
        val s = m.stats[it.spellKey]
        when (r) {
            Range.ALL -> true
            Range.NEW -> s?.learned != true
            Range.WEAK -> s?.weak == true
            Range.STAR -> it.en in m.stars
        }
    }
    val pool = pool(range)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Note("日本語を見て、英語のつづりを1文字ずつ打ちます。")
        Panel {
            Choice("学年（いくつでも）", grades, { it in levels }) { levels = levels.toggle(it) }
            Choice("範囲", Range.entries.map { it to it.label + if (it == Range.WEAK || it == Range.STAR) " ${pool(it).size}" else "" }, { it == range }) { range = it }
            Choice("問題数", counts, { it == count }) { count = it }
            Choice("ヒント", Hint.entries.map { it to it.label }, { it == hint }) { hint = it }
            if (m.voiceReady) Choice("発音", listOf(false to "答えたあとに聞く", true to "先に聞く"), { it == listen }) { listen = it }
        }
        when {
            pool.isEmpty() -> Note(if (range == Range.STAR) "★は単語帳でつけられます" else "この範囲には単語がありません")
            pool.size < count -> Note("選んだ範囲には${pool.size}語しかないので、${pool.size}問出ます")
        }
        Note("「まだ」「苦手」は、スペルテストの成績で決まります。3回続けて正解すると「覚えた」になります。結果は、今日の合否には関係しません。")
    }
    Big("始める", Pic.SPELL, pool.isNotEmpty()) { m.startSpell("スペルテスト", pool.shuffled().take(count), Spell(listen, hint)) }
}

/** 入力中の文字。まだの文字は「_」で見せる */
@Composable internal fun Slots(en: String, typed: String, hint: Hint) {
    val text = if (hint == Hint.NONE) typed.ifEmpty { "＿" } else Logic.slots(en, typed)
    val size = when { text.length <= 8 -> 32; text.length <= 11 -> 26; else -> 20 }
    Text(
        text, fontSize = size.sp, lineHeight = (size * 1.4).sp, letterSpacing = (size / 4).sp, color = Navy,
        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
    )
}

/** 英字だけのキーボード。スマホのキーボードだと、つづりの候補が出て答えがわかってしまう */
@Composable internal fun Keyboard(onKey: (Char) -> Unit, onDelete: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    for ((i, row) in listOf("qwertyuiop", "asdfghjkl", "zxcvbnm").withIndex()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        if (i > 0) Spacer(Modifier.weight(if (i == 1) 0.5f else 1f))
        for (c in row) Key("$c", 22, Modifier.weight(1f)) { onKey(c) }
        if (i == 1) Spacer(Modifier.weight(0.5f))
        if (i == 2) Key("消す", 15, Modifier.weight(2f), onDelete)
    }
}

@Composable private fun Key(label: String, size: Int, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier.height(46.dp).clip(shape).background(Cream.edge).clickable(role = Role.Button, onClick = onClick)
            .padding(bottom = 3.dp).background(Cream.top, shape).border(1.dp, Cream.border, shape),
        Alignment.Center,
    ) { Text(label, fontSize = size.sp, fontWeight = FontWeight.Bold, color = Navy, maxLines = 1, softWrap = false) }
}
