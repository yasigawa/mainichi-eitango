package jp.eitango

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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

@Composable internal fun Page(title: String, pic: Pic, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onBack, contentPadding = PaddingValues(end = 8.dp)) { Text("← 戻る", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Art(pic, 30.dp)
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Navy)
        }
        content()
    }
}

@Composable internal fun Note(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)

@Composable fun HomeScreen(m: AppModel) {
    val s = m.settings
    val line = Logic.passLine(m.dailyCount, s.percent)
    val triedToday = m.sessions.any { it.isDaily && it.date == m.today.toString() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Art(Pic.CALENDAR, 26.dp)
                Text("${m.today.monthValue}月${m.today.dayOfMonth}日", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Art(Pic.FLAME, 26.dp)
                Text("連続合格", fontSize = 16.sp)
                val t = if (m.streak > 0) Good else Bad
                Text(
                    "${m.streak}日", Modifier.background(t.bottom, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                    color = t.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        val ban = "合格するまでネット・ゲーム禁止"
        when {
            m.passedToday -> Banner(Good, Pic.CHARA_PASS, "今日は合格", "ネット・ゲーム OK", Pic.PHONE_OK, Pic.GAME_OK)
            triedToday -> Banner(Bad, Pic.CHARA_FAIL, "今日は不合格", ban, Pic.PHONE_NG, Pic.GAME_NG)
            else -> Banner(Bad, Pic.CHARA_YET, "今日はまだ", ban, Pic.PHONE_NG, Pic.GAME_NG)
        }
        Raised({ m.startDaily() }, Primary, Modifier.fillMaxWidth(), minHeight = 52.dp) {
            Art(Pic.TEST, 34.dp)
            Text(
                if (m.passedToday) "今日のテストをもう一度" else if (triedToday) "もう一度挑戦する" else "今日のテストを始める",
                Modifier.weight(1f, fill = false), fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            )
            Sparkles()
        }
        Note("${m.dailyCount}問中${line}問正解で合格" + if (s.limit > 0) "・1問${s.limit}秒" else "")
        val pill = RoundedCornerShape(50)
        Row(
            Modifier.background(Color.White.copy(alpha = 0.6f), pill).border(1.5.dp, Cream.border, pill).padding(horizontal = 12.dp, vertical = 4.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Art(Pic.LEARNED, 20.dp)
            Note("覚えた単語 ${m.wordsLearned} / ${m.wordGoal}語（中学卒業までの目標）")
        }
        Sub("単語帳", Pic.NOTEBOOK) { m.screen = Screen.NOTEBOOK }
        Sub("スペルテスト", Pic.SPELL) { m.screen = Screen.SPELL }
        Sub("自由に練習", Pic.PRACTICE) { m.screen = Screen.PRACTICE }
        Sub("苦手な単語・文（${m.weakWords.size}）", Pic.WEAK) { m.screen = Screen.WEAK }
        Sub("記録を見る", Pic.RECORD) { m.screen = Screen.RECORD }
        TextButton({ m.screen = Screen.SETTINGS }, Modifier.align(Alignment.End)) {
            Art(Pic.SETTINGS, 24.dp)
            Spacer(Modifier.width(6.dp))
            Text("設定", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable fun QuizScreen(m: AppModel) {
    val quiz = m.quiz ?: return
    val q = quiz.current
    val done = quiz.chosen != null
    val sentence = q.entry.isLong
    val spell = quiz.spell
    val target = Logic.letters(q.entry.en)
    // 最初の文字を見せるときは、打ってある状態から始める
    val start = if (spell?.hint == Hint.FIRST) target.take(1) else ""
    var typed by rememberSaveable(quiz.index) { mutableStateOf(start) }
    var notice by remember(quiz.index) { mutableStateOf("") }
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
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("${quiz.index + 1} / ${quiz.questions.size}問", fontSize = 16.sp)
            Text("正解 ${quiz.correct}", fontSize = 16.sp)
            TextButton({ confirm = true }) { Text("やめる") }
        }
        LinearProgressIndicator({ (quiz.index + if (done) 1 else 0) / quiz.questions.size.toFloat() }, Modifier.fillMaxWidth().height(8.dp), Blue, Color.White)
        if (quiz.deadline > 0) Row(Modifier.align(Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Art(Pic.TIMER, 26.dp)
            Text(
                "残り ${(left + 999) / 1000}秒", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = if (left <= 3000) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            Panel(gap = 2.dp) { Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Note(if (spell != null) "英語でどう書く？" else if (q.isQa) "どう答える？" else if (q.e2j) "日本語にすると？" else "英語で言うと？")
                Text(if (spell != null) q.entry.spellPrompt else q.prompt, fontSize = if (sentence) 24.sp else 32.sp, lineHeight = if (sentence) 32.sp else 40.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = Navy)
                if (spell != null) {
                    if (done) Text(q.entry.en, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = (if (quiz.ok) Good else Bad).fg)
                    else Slots(q.entry.en, typed, spell.hint)
                    if (notice.isNotEmpty() && !done) Text(notice, color = Bad.fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
                if (q.e2j || done || spell?.listen == true) Speak(m, q.entry.en)
            } }
            q.choices.forEachIndexed { i, c ->
                val right = c.en == q.entry.en
                val picked = i == quiz.chosen
                val tone = if (!done) Cream else if (right) Good else if (picked) Bad else Cream
                Raised({ m.answer(i) }, tone, Modifier.fillMaxWidth(), minHeight = 44.dp, arrangement = Arrangement.spacedBy(8.dp)) {
                    if (done && right) Art(Pic.CORRECT, 24.dp) else if (done && picked) Art(Pic.WRONG, 24.dp)
                    Text(q.label(c), Modifier.weight(1f), fontSize = if (sentence) 16.sp else 18.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (done) {
            val ok = quiz.ok
            val t = if (ok) Good else Bad
            val shape = RoundedCornerShape(14.dp)
            Row(
                Modifier.fillMaxWidth().background(t.top, shape).border(1.5.dp, t.border, shape).padding(12.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Art(if (ok) Pic.CORRECT else Pic.WRONG, 32.dp)
                Text(
                    (if (ok) "正解！ " else if (quiz.lucky) "不正解にしました " else if (quiz.chosen == -2) "時間切れ " else "不正解 ") +
                        (if (sentence) "\n${q.entry.en}\n${q.entry.body}" else "${q.entry.en} ＝ ${q.entry.ja}") +
                        (if (!ok && !quiz.lucky && quiz.typed.isNotEmpty()) "\nあなたの答え: ${quiz.typed}" else "") +
                        (if (quiz.known) "\n覚えた！ 次は30日後" else ""),
                    Modifier.weight(1f), color = t.fg, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                )
            }
            if (quiz.known) Sub("「覚えた」を取り消す") { m.toggleKnown() }
            else if (quiz.lucky) Sub("やっぱり正解にする") { m.toggleLucky() }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Sub("覚えた", Pic.LEARNED) { m.toggleKnown() } }
                if (ok) Box(Modifier.weight(1f)) { Sub("不正解にする") { m.toggleLucky() } }
            }
            Big(if (quiz.index + 1 == quiz.questions.size) "結果を見る" else "次へ") { m.next() }
        } else if (spell != null) {
            Keyboard({ if (typed.length < if (spell.hint == Hint.NONE) 20 else target.length) typed += it }) { if (typed.length > start.length) typed = typed.dropLast(1) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Sub("わからない") { m.answer(-1) } }
                Box(Modifier.weight(1f)) {
                    Big("答え合わせ", enabled = typed.isNotEmpty() && (spell.hint == Hint.NONE || typed.length == target.length)) {
                        val other = Logic.otherWord(q.entry, typed, m.all)
                        if (other == null) m.answerSpell(typed)
                        else { notice = "${other.en} も同じ意味ですが、ここでは別の単語です"; typed = start }
                    }
                }
            }
        } else Sub("わからない") { m.answer(-1) }
    }
}

@Composable fun ResultScreen(m: AppModel) {
    val quiz = m.quiz ?: return
    val total = quiz.questions.size
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp)) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val score = "$total 問中 ${quiz.correct} 問正解"
                val line = Logic.passLine(total, m.settings.percent)
                if (!quiz.isDaily) Banner(Cream, Pic.CHARA_PRACTICE, "${quiz.correct} / $total", quiz.kind)
                else if (m.passed(quiz)) Banner(Good, Pic.CHARA_PASS, "合格", "$score\nネット・ゲーム OK", Pic.PHONE_OK, Pic.GAME_OK)
                else Banner(Bad, Pic.CHARA_FAIL, "不合格", "$score（合格は${line}問）" + if (m.passedToday) "\n今日はもう合格しています" else "\nもう一度挑戦しよう")
            }
            item { Heading(if (quiz.missed.isEmpty()) "全問正解！" else "間違えた問題") }
            items(quiz.missed) { WordRow(m, it, null) }
        }
        val again = quiz.isDaily && !m.passedToday
        if (again) Big("もう一度挑戦する", Pic.TEST) { m.startDaily() }
        if (quiz.missed.isNotEmpty()) {
            val f = m::review
            if (again) Sub("間違いだけ復習", Pic.RETRY, f) else Big("間違いだけ復習", Pic.RETRY, onClick = f)
        }
        Sub("ホームへ") { m.home() }
    }
}

@Composable internal fun WordRow(m: AppModel, e: Entry, note: String?) = Panel {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.en, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Navy)
            Text(e.body, fontSize = 16.sp)
        }
        if (note != null) Note(note)
        Speak(m, e.en)
    }
}

@Composable internal fun Speak(m: AppModel, en: String) {
    if (m.voiceReady) IconButton({ m.speak(en) }, Modifier.semantics { contentDescription = "発音を聞く" }) { Art(Pic.SPEAKER, 28.dp) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: (T) -> Boolean, onPick: (T) -> Unit) = Column {
    Text(title, fontWeight = FontWeight.Bold, color = Navy)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((v, label) in options) FilterChip(
            selected(v), { onPick(v) }, { Text(label, fontSize = 15.sp, modifier = Modifier.padding(vertical = 8.dp)) },
            shape = RoundedCornerShape(12.dp),
            colors = FilterChipDefaults.filterChipColors(
                containerColor = Cream.top, labelColor = Navy, selectedContainerColor = Blue, selectedLabelColor = Color.White,
            ),
        )
    }
}

internal val grades = (1..4).map { it to if (it == 4) "発展" else "${it}年" }
internal val kinds = Kind.entries.map { it to it.label }
internal val counts = listOf(10, 20, 30, 50, 100).map { it to "${it}問" }

@Composable fun PracticeScreen(m: AppModel) = Page("自由に練習", Pic.PRACTICE, m::home) {
    var dir by remember { mutableStateOf(Dir.E2J) }
    var kind by remember { mutableStateOf(Kind.WORD) }
    var levels by remember { mutableStateOf(setOf(1)) }
    var count by remember { mutableIntStateOf(10) }
    val pool = m.all.filter { it.kind == kind && it.level in levels }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Panel {
        Choice("向き", Dir.entries.map { it to it.label }, { it == dir }) { dir = it }
        Choice("種類", kinds, { it == kind }) { kind = it }
        if (kind == Kind.QA) Note("英語の質問に英語で答えます（向きは関係しません）")
        Choice("学年（いくつでも）", grades, { it in levels }) { levels = levels.toggle(it) }
        Choice("問題数", counts, { it == count }) { count = it }
        }
        if (pool.size < count) Note("選んだ範囲には${pool.size}問しかないので、${pool.size}問出ます")
        Note("練習の結果は、今日の合否には関係しません")
    }
    Big("始める", Pic.PRACTICE, pool.isNotEmpty()) { m.start("練習", pool.shuffled().take(count), dir) }
}

@Composable fun WeakScreen(m: AppModel) = Page("苦手な単語・文", Pic.WEAK, m::home) {
    val words = m.weakWords
    if (words.isEmpty()) Panel { Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Art(Pic.CHARA_EMPTY, 130.dp)
        Heading("苦手なものはありません")
        Note("間違えた単語や文がここに出ます。")
    } }
    else {
        Note("間違いが多い順。3回続けて正解すると消えます。")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(words) { WordRow(m, it, "${m.stats[it.en]!!.wrong}回ミス") }
        }
        Big("苦手だけテスト", Pic.TEST) { m.start("苦手テスト", words.take(20).shuffled(), m.settings.dir) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun RecordScreen(m: AppModel) = Page("記録", Pic.RECORD, m::home) {
    var month by remember { mutableStateOf(YearMonth.from(m.today)) }
    val passed = m.passedDates
    val studied = m.sessions.map { it.date }.toSet()
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Panel(gap = 6.dp) {
            Heading("覚えた数")
            for ((g, name) in grades) Row {
                Text(name, Modifier.width(48.dp), fontWeight = FontWeight.Bold)
                // 項目の途中で改行しないようにする
                FlowRow(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                    for (k in Kind.entries) {
                        val a = m.all.filter { it.level == g && it.kind == k }
                        if (a.isNotEmpty()) Text("${k.label} ${a.count { m.stats[it.en]?.learned == true }}/${a.size}")
                    }
                    val a = m.all.filter { it.level == g && it.canSpell }
                    Text("スペル ${a.count { m.stats[it.spellKey]?.learned == true }}/${a.size}")
                }
            }
            Note("3回続けて正解したもの")
        } }
        item { Panel {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("← 前の月") }
                Text("${month.year}年${month.monthValue}月", fontWeight = FontWeight.Bold)
                TextButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(m.today)) { Text("次の月 →") }
            }
            Calendar(month, passed, studied)
            Note("○ 合格した日　・ 学習した日")
        } }
        item { Heading("成績") }
        if (m.sessions.isEmpty()) item { Note("まだ記録がありません") }
        items(m.sessions.take(100)) { s ->
            val d = LocalDate.parse(s.date)
            Panel { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("${d.monthValue}/${d.dayOfMonth}  ${s.kind}")
                Text("${s.correct} / ${s.total}" + if (s.isDaily) (if (s.passed) "  合格" else "  不合格") else "")
            } }
        }
    }
}

@Composable private fun Calendar(month: YearMonth, passed: Set<String>, studied: Set<String>) {
    val lead = month.atDay(1).dayOfWeek.value % 7
    val cells = List<Int?>(lead) { null } + (1..month.lengthOfMonth())
    Column {
        Row { for (w in "日月火水木金土") Text("$w", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp) }
        for (week in cells.chunked(7)) Row {
            for (i in 0 until 7) {
                val d = week.getOrNull(i)
                val key = d?.let { month.atDay(it).toString() }
                val ok = key in passed
                Column(
                    Modifier.weight(1f).padding(2.dp).background(if (ok) Good.bottom else Color.Transparent, RoundedCornerShape(8.dp)).padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val c = if (ok) Good.fg else MaterialTheme.colorScheme.onSurface
                    Text(d?.toString() ?: "", color = c, fontSize = 14.sp)
                    Text(if (ok) "○" else if (key in studied) "・" else "", color = c, fontSize = 12.sp, lineHeight = 14.sp)
                }
            }
        }
    }
}

/** 1つ以上は必ず選ばれた状態にする */
internal fun <T> Set<T>.toggle(v: T) = if (v !in this) this + v else if (size > 1) this - v else this

@Composable fun SettingsScreen(m: AppModel) = Page("設定", Pic.SETTINGS, m::home) {
    val s = m.settings
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
        Note("変えるとすぐ保存されます。")
        Panel {
        Heading("今日のテスト")
        Choice("学年（いくつでも）", grades, { it in s.levels }) { m.update(s.copy(levels = s.levels.toggle(it))) }
        Choice("種類（いくつでも）", kinds, { it in s.kinds }) { m.update(s.copy(kinds = s.kinds.toggle(it))) }
        Choice("問題数", counts, { it == s.count }) { m.update(s.copy(count = it)) }
        Choice("合格ライン", listOf(70, 80, 90, 100).map { it to "$it%" }, { it == s.percent }) { m.update(s.copy(percent = it)) }
        Choice("向き", Dir.entries.map { it to it.label }, { it == s.dir }) { m.update(s.copy(dir = it)) }
        Text("${m.dailyCount}問中${Logic.passLine(m.dailyCount, s.percent)}問正解で合格", fontWeight = FontWeight.Bold)
        if (m.dailyCount < s.count) Note("選んだ範囲には${m.dailyCount}問しかありません")
        }
        Panel {
        Heading("すべてのテスト")
        Choice("1問の制限時間（スペルテストは2倍）", listOf(0, 5, 10, 15, 20, 30, 60).map { it to if (it == 0) "なし" else "${it}秒" }, { it == s.limit }) { m.update(s.copy(limit = it)) }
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
        Panel {
        Heading("プライバシー")
        Note("名前やメールアドレスなどの個人情報は集めません。成績と設定はこの端末の中に保存し、開発者には送りません。広告もありません。")
        Note("端末のバックアップを使っている場合は、成績と設定も、お使いのGoogleアカウントのバックアップに入ることがあります。英語の読み上げには、端末の読み上げ機能を使います。")
        Note("アプリを削除すると、端末の中の成績と設定も消えます。")
        }
    }
}
