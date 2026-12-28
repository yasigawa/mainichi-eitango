package jp.eitango

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.SystemClock
import kotlinx.coroutines.delay
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate
import java.time.YearMonth

internal class Tone(val bg: Color, val fg: Color)

@Composable internal fun good() =
    if (isSystemInDarkTheme()) Tone(Color(0xFF1E4620), Color(0xFFC4F0C5)) else Tone(Color(0xFFD9F2DA), Color(0xFF14501A))

@Composable internal fun bad() =
    if (isSystemInDarkTheme()) Tone(Color(0xFF5C1D1D), Color(0xFFFFD3CF)) else Tone(Color(0xFFFFDEDB), Color(0xFF8A1410))

@Composable internal fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onBack, contentPadding = PaddingValues(end = 12.dp)) { Text("← 戻る") }
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable internal fun Big(text: String, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = enabled, shape = RoundedCornerShape(12.dp)) {
        Text(text, fontSize = 18.sp)
    }

@Composable internal fun Sub(text: String, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(12.dp)) {
        Text(text, fontSize = 16.sp)
    }

@Composable internal fun Note(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)

/** 合格・不合格の大きな表示 */
@Composable private fun Banner(tone: Tone, mark: String, title: String, sub: String) =
    Column(
        Modifier.fillMaxWidth().background(tone.bg, RoundedCornerShape(16.dp)).padding(vertical = 28.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(mark, color = tone.fg, fontSize = 64.sp, lineHeight = 72.sp)
        Text(title, color = tone.fg, fontSize = 40.sp, lineHeight = 48.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(sub, color = tone.fg, fontSize = 16.sp, textAlign = TextAlign.Center)
    }

@Composable fun HomeScreen(m: AppModel) {
    val s = m.settings
    val line = Logic.passLine(m.dailyCount, s.percent)
    val triedToday = m.sessions.any { it.isDaily && it.date == m.today.toString() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("${m.today.monthValue}月${m.today.dayOfMonth}日", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("連続合格 ${m.streak}日", fontSize = 18.sp)
        }
        when {
            m.passedToday -> Banner(good(), "○", "今日は合格", "ネット・ゲーム OK")
            triedToday -> Banner(bad(), "×", "今日は不合格", "合格するまでネット・ゲーム禁止")
            else -> Banner(bad(), "!", "今日はまだ", "合格するまでネット・ゲーム禁止")
        }
        Big(if (m.passedToday) "今日のテストをもう一度" else if (triedToday) "もう一度挑戦する" else "今日のテストを始める") { m.startDaily() }
        Note("${m.dailyCount}問中${line}問正解で合格" + if (s.limit > 0) "・1問${s.limit}秒" else "")
        Note("覚えた単語 ${m.wordsLearned} / ${m.wordGoal}語（中学卒業までの目標）")
        Sub("単語帳") { m.screen = Screen.NOTEBOOK }
        Sub("自由に練習") { m.screen = Screen.PRACTICE }
        Sub("苦手な単語・文（${m.weakWords.size}）") { m.screen = Screen.WEAK }
        Sub("記録を見る") { m.screen = Screen.RECORD }
        TextButton({ m.screen = Screen.SETTINGS }, Modifier.align(Alignment.End)) { Text("設定") }
    }
}

@Composable fun QuizScreen(m: AppModel) {
    val quiz = m.quiz ?: return
    val q = quiz.current
    val done = quiz.chosen != null
    val sentence = q.entry.isLong
    var left by remember(quiz.deadline) { mutableLongStateOf((quiz.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)) }
    if (quiz.deadline > 0 && !done) LaunchedEffect(quiz.deadline) {
        while (left > 0) {
            delay(100)
            left = (quiz.deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        }
        m.answer(-2)
    }
    var confirm by remember { mutableStateOf(false) }
    BackHandler { confirm = true }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("やめますか？") },
        text = { Text("途中でやめると、この回の点数は記録されません。") },
        confirmButton = { TextButton({ m.home() }) { Text("やめる") } },
        dismissButton = { TextButton({ confirm = false }) { Text("続ける") } },
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${quiz.index + 1} / ${quiz.questions.size}問", fontSize = 16.sp)
            Text("正解 ${quiz.correct}", fontSize = 16.sp)
            TextButton({ confirm = true }) { Text("やめる") }
        }
        LinearProgressIndicator({ (quiz.index + if (done) 1 else 0) / quiz.questions.size.toFloat() }, Modifier.fillMaxWidth())
        if (quiz.deadline > 0) Text(
            "残り ${(left + 999) / 1000}秒", Modifier.align(Alignment.CenterHorizontally), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = if (left <= 3000) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Note(if (q.isQa) "どう答える？" else if (q.e2j) "日本語にすると？" else "英語で言うと？")
                Text(q.prompt, fontSize = if (sentence) 24.sp else 32.sp, lineHeight = if (sentence) 32.sp else 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (q.e2j || done) Speak(m, q.entry.en)
            }
            q.choices.forEachIndexed { i, c ->
                val right = c.en == q.entry.en
                val tone = if (!done) null else if (right) good() else if (i == quiz.chosen) bad() else null
                OutlinedButton(
                    { m.answer(i) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = tone?.bg ?: Color.Transparent,
                        contentColor = tone?.fg ?: MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    val mark = if (!done) "" else if (right) "○ " else if (i == quiz.chosen) "× " else ""
                    Text(mark + q.label(c), Modifier.fillMaxWidth(), fontSize = if (sentence) 16.sp else 18.sp)
                }
            }
        }
        if (done) {
            val ok = quiz.chosen!!.let { it >= 0 && q.choices[it].en == q.entry.en }
            val t = if (ok) good() else bad()
            Text(
                (if (ok) "正解！ " else if (quiz.chosen == -2) "時間切れ " else "不正解 ") +
                    if (sentence) "\n${q.entry.en}\n${q.entry.body}" else "${q.entry.en} ＝ ${q.entry.ja}",
                Modifier.fillMaxWidth().background(t.bg, RoundedCornerShape(12.dp)).padding(12.dp),
                color = t.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
            Big(if (quiz.index + 1 == quiz.questions.size) "結果を見る" else "次へ") { m.next() }
        } else Sub("わからない") { m.answer(-1) }
    }
}

@Composable fun ResultScreen(m: AppModel) {
    val quiz = m.quiz ?: return
    val total = quiz.questions.size
    Column(Modifier.fillMaxSize().padding(20.dp), Arrangement.spacedBy(12.dp)) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val score = "$total 問中 ${quiz.correct} 問正解"
                val line = Logic.passLine(total, m.settings.percent)
                if (!quiz.isDaily) Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Note(quiz.kind)
                    Text("${quiz.correct} / $total", fontSize = 48.sp, fontWeight = FontWeight.Bold)
                }
                else if (m.passed(quiz)) Banner(good(), "○", "合格", "$score\nネット・ゲーム OK")
                else Banner(bad(), "×", "不合格", "$score（合格は${line}問）" + if (m.passedToday) "\n今日はもう合格しています" else "\nもう一度挑戦しよう")
            }
            item { Text(if (quiz.missed.isEmpty()) "全問正解！" else "間違えた問題", fontWeight = FontWeight.Bold) }
            items(quiz.missed) { WordRow(m, it, null) }
        }
        val again = quiz.isDaily && !m.passedToday
        if (again) Big("もう一度挑戦する") { m.startDaily() }
        if (quiz.missed.isNotEmpty()) {
            val f = { m.start("間違いの復習", quiz.missed.shuffled(), m.settings.dir) }
            if (again) Sub("間違いだけ復習", f) else Big("間違いだけ復習", onClick = f)
        }
        Sub("ホームへ") { m.home() }
    }
}

@Composable internal fun WordRow(m: AppModel, e: Entry, note: String?) = Column {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.en, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(e.body, fontSize = 16.sp)
        }
        if (note != null) Note(note)
        Speak(m, e.en)
    }
    HorizontalDivider(Modifier.padding(top = 8.dp))
}

@Composable internal fun Speak(m: AppModel, en: String) {
    if (m.voiceReady) TextButton({ m.speak(en) }) { Text("🔊", fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = "発音を聞く" }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: (T) -> Boolean, onPick: (T) -> Unit) = Column {
    Text(title, fontWeight = FontWeight.Bold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, label) in options) FilterChip(selected(v), { onPick(v) }, { Text(label, fontSize = 16.sp, modifier = Modifier.padding(vertical = 8.dp)) })
    }
}

internal val grades = (1..4).map { it to if (it == 4) "発展" else "${it}年" }
internal val kinds = Kind.entries.map { it to it.label }
internal val counts = listOf(10, 20, 30, 50, 100).map { it to "${it}問" }

@Composable fun PracticeScreen(m: AppModel) = Page("自由に練習", m::home) {
    var dir by remember { mutableStateOf(Dir.E2J) }
    var kind by remember { mutableStateOf(Kind.WORD) }
    var levels by remember { mutableStateOf(setOf(1)) }
    var count by remember { mutableIntStateOf(10) }
    val pool = m.all.filter { it.kind == kind && it.level in levels }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
        Choice("向き", Dir.entries.map { it to it.label }, { it == dir }) { dir = it }
        Choice("種類", kinds, { it == kind }) { kind = it }
        if (kind == Kind.QA) Note("英語の質問に英語で答えます（向きは関係しません）")
        Choice("学年（いくつでも）", grades, { it in levels }) { levels = levels.toggle(it) }
        Choice("問題数", counts, { it == count }) { count = it }
        if (pool.size < count) Note("選んだ範囲には${pool.size}問しかないので、${pool.size}問出ます")
        Note("練習の結果は、今日の合否には関係しません")
    }
    Big("始める", pool.isNotEmpty()) { m.start("練習", pool.shuffled().take(count), dir) }
}

@Composable fun WeakScreen(m: AppModel) = Page("苦手な単語・文", m::home) {
    val words = m.weakWords
    if (words.isEmpty()) Note("苦手なものはありません。間違えた単語や文がここに出ます。")
    else {
        Note("間違いが多い順。3回続けて正解すると消えます。")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(words) { WordRow(m, it, "${m.stats[it.en]!!.wrong}回ミス") }
        }
        Big("苦手だけテスト") { m.start("苦手テスト", words.take(20).shuffled(), m.settings.dir) }
    }
}

@Composable fun RecordScreen(m: AppModel) = Page("記録", m::home) {
    var month by remember { mutableStateOf(YearMonth.from(m.today)) }
    val passed = m.passedDates
    val studied = m.sessions.map { it.date }.toSet()
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("覚えた数", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            for ((g, name) in grades) Text(name + "　" + Kind.entries.filter { k -> m.all.any { it.level == g && it.kind == k } }.joinToString("　") { k ->
                val a = m.all.filter { it.level == g && it.kind == k }
                "${k.label} ${a.count { m.stats[it.en]?.learned == true }}/${a.size}"
            })
            Note("3回続けて正解したもの")
        }
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("← 前の月") }
                Text("${month.year}年${month.monthValue}月", fontWeight = FontWeight.Bold)
                TextButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(m.today)) { Text("次の月 →") }
            }
            Calendar(month, passed, studied)
            Note("○ 合格した日　・ 学習した日")
        }
        item { Text("成績", fontWeight = FontWeight.Bold) }
        if (m.sessions.isEmpty()) item { Note("まだ記録がありません") }
        items(m.sessions.take(100)) { s ->
            val d = LocalDate.parse(s.date)
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("${d.monthValue}/${d.dayOfMonth}  ${s.kind}")
                Text("${s.correct} / ${s.total}" + if (s.isDaily) (if (s.passed) "  合格" else "  不合格") else "")
            }
        }
    }
}

@Composable private fun Calendar(month: YearMonth, passed: Set<String>, studied: Set<String>) {
    val lead = month.atDay(1).dayOfWeek.value % 7
    val cells = List<Int?>(lead) { null } + (1..month.lengthOfMonth())
    val g = good()
    Column {
        Row { for (w in "日月火水木金土") Text("$w", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp) }
        for (week in cells.chunked(7)) Row {
            for (i in 0 until 7) {
                val d = week.getOrNull(i)
                val key = d?.let { month.atDay(it).toString() }
                val ok = key in passed
                Column(
                    Modifier.weight(1f).padding(2.dp).background(if (ok) g.bg else Color.Transparent, RoundedCornerShape(8.dp)).padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val c = if (ok) g.fg else MaterialTheme.colorScheme.onSurface
                    Text(d?.toString() ?: "", color = c, fontSize = 14.sp)
                    Text(if (ok) "○" else if (key in studied) "・" else "", color = c, fontSize = 12.sp, lineHeight = 14.sp)
                }
            }
        }
    }
}

/** 1つ以上は必ず選ばれた状態にする */
internal fun <T> Set<T>.toggle(v: T) = if (v !in this) this + v else if (size > 1) this - v else this

@Composable fun SettingsScreen(m: AppModel) = Page("設定", m::home) {
    val s = m.settings
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
        Note("変えるとすぐ保存されます。")
        Text("今日のテスト", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Choice("学年（いくつでも）", grades, { it in s.levels }) { m.update(s.copy(levels = s.levels.toggle(it))) }
        Choice("種類（いくつでも）", kinds, { it in s.kinds }) { m.update(s.copy(kinds = s.kinds.toggle(it))) }
        Choice("問題数", counts, { it == s.count }) { m.update(s.copy(count = it)) }
        Choice("合格ライン", listOf(70, 80, 90, 100).map { it to "$it%" }, { it == s.percent }) { m.update(s.copy(percent = it)) }
        Choice("向き", Dir.entries.map { it to it.label }, { it == s.dir }) { m.update(s.copy(dir = it)) }
        Text("${m.dailyCount}問中${Logic.passLine(m.dailyCount, s.percent)}問正解で合格", fontWeight = FontWeight.Bold)
        if (m.dailyCount < s.count) Note("選んだ範囲には${m.dailyCount}問しかありません")
        HorizontalDivider()
        Text("すべてのテスト", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Choice("1問の制限時間", listOf(0, 5, 10, 15, 20, 30, 60).map { it to if (it == 0) "なし" else "${it}秒" }, { it == s.limit }) { m.update(s.copy(limit = it)) }
        Choice("正解・不正解の音", listOf(true to "あり", false to "なし"), { it == s.sound }) { m.update(s.copy(sound = it)) }
        Choice("英語を自動で読み上げる", listOf(true to "あり", false to "なし"), { it == s.voice }) { m.update(s.copy(voice = it)) }
        if (!m.voiceReady) {
            val ctx = LocalContext.current
            Note("このスマホでは、まだ英語の読み上げが使えません。読み上げの設定で、英語（米国）の音声を入れてください。")
            Sub("読み上げの設定を開く") {
                runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS")) }
            }
        }
    }
}
