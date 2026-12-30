package jp.eitango

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.random.Random

enum class Kind(val label: String) { WORD("単語"), IDIOM("熟語"), SENTENCE("文"), QA("英問英答") }

/** level は学年（4=発展）。answer は英問英答の答え。group は同じ見出しの下にある語・文のまとまり */
data class Entry(val en: String, val ja: String, val level: Int, val pos: String, val group: Int = 0, val answer: String = "") {
    val kind = when (pos) { "熟語" -> Kind.IDIOM; "文" -> Kind.SENTENCE; "応答" -> Kind.QA; else -> Kind.WORD }
    /** 文を扱う問題。選択肢は同じ組の中から選ぶ */
    val isLong get() = kind == Kind.SENTENCE || kind == Kind.QA
    /** スペルテストに出せる語か */
    val canSpell get() = kind == Kind.WORD && Logic.letters(en).length >= 2
    /** スペルの成績は、意味の成績とは別に数える */
    val spellKey get() = "spell:$en"
    /** スペルテストの問題文。「(born)」のような英語入りの注は、答えが見えてしまうので除く */
    val spellPrompt get() = ja.replace(Regex("\\([^)]*[A-Za-z][^)]*\\)"), "")
    val body get() = if (kind == Kind.QA) "→ $answer\n$ja" else ja

    /** 意味を1つずつに分けたもの。同じ意味の語を選択肢に並べないために使う */
    val meanings: Set<String> =
        if (kind == Kind.QA) setOf(answer)
        else if (kind == Kind.SENTENCE) setOf(ja)
        else ja.replace(Regex("\\(.*?\\)"), "").split("、").map { it.replace("〜", "").trim() }.toSet()
}

data class Stat(val correct: Int = 0, val wrong: Int = 0, val streak: Int = 0, val weak: Boolean = false, val lastSeen: Long = 0) {
    val learned get() = streak >= GRADUATE
    fun answered(ok: Boolean, now: Long): Stat {
        val s = if (ok) streak + 1 else 0
        return Stat(
            correct + if (ok) 1 else 0,
            wrong + if (ok) 0 else 1,
            s,
            if (ok) weak && s < GRADUATE else true,
            now,
        )
    }
    /** 自分で「覚えた」にしたとき。苦手から外し、次に出るのを30日後にする */
    fun known() = copy(streak = maxOf(streak, KNOWN), weak = false)
    companion object { const val GRADUATE = 3; const val KNOWN = 5 }
}

enum class Dir(val label: String) { E2J("英語→日本語"), J2E("日本語→英語"), MIX("両方") }

enum class Hint(val label: String) { NONE("なし"), COUNT("文字数"), FIRST("文字数と最初の文字") }

/** スペルテストの出し方。listen=先に発音を聞く */
data class Spell(val listen: Boolean, val hint: Hint)

data class Question(val entry: Entry, val e2j: Boolean, val choices: List<Entry>) {
    val prompt get() = if (e2j) entry.en else entry.ja
    val isQa get() = entry.kind == Kind.QA
    fun label(c: Entry) = if (isQa) c.answer else if (e2j) c.ja else c.en
}

object Logic {
    fun parse(text: String): List<Entry> {
        var level = 0
        var pos = ""
        var group = 0
        val out = mutableListOf<Entry>()
        for (raw in text.lines()) {
            val line = raw.trim().removePrefix("\uFEFF")
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("[")) {
                val (l, p) = line.trim('[', ']').split(" ")
                level = l.toInt(); pos = p; group++
            } else {
                val p = line.split("=").map { it.trim() }
                out += Entry(p[0], p.last(), level, pos, group, if (p.size == 3) p[1] else "")
            }
        }
        return out
    }

    /** 読み上げ用に「〜」などの記号を除く */
    fun speech(en: String) = en.replace("〜", " ").replace("...", " ").replace(Regex("\\(.*?\\)"), "").replace(Regex(" +"), " ").trim()

    /** つづりとして打つ文字。大文字・小文字と、空白や記号は問わない */
    fun letters(en: String) = en.filter { it.isLetter() }.lowercase()

    /** 打った文字を元の語の形に当てはめる。例: ice cream に "ice" → "ice _____" */
    fun slots(en: String, typed: String): String {
        var i = 0
        return en.map { c -> if (c.isLetter()) typed.getOrNull(i++)?.let { if (c.isUpperCase()) it.uppercaseChar() else it } ?: '_' else c }.joinToString("")
    }

    /** 問題とは別の語だが、同じ意味がある語を打ったとき、その語を返す */
    fun otherWord(e: Entry, typed: String, all: List<Entry>): Entry? =
        if (typed == letters(e.en)) null
        else all.firstOrNull { it.canSpell && letters(it.en) == typed && it.meanings.any { m -> m in e.meanings } }

    fun passLine(total: Int, percent: Int) = (total * percent + 99) / 100

    fun question(e: Entry, all: List<Entry>, dir: Dir, rnd: Random): Question {
        val used = e.meanings.toMutableSet()
        val picks = mutableListOf<Entry>()
        val same = all.filter { it.pos == e.pos && (!e.isLong || it.group == e.group) }.shuffled(rnd)
        val rest = all.filter { it.pos != e.pos && it.kind == e.kind }.shuffled(rnd)
        for (c in same + rest) {
            if (picks.size == 5) break
            if (c.en == e.en || c.meanings.any { it in used }) continue
            picks += c
            used += c.meanings
        }
        val e2j = e.kind == Kind.QA || when (dir) { Dir.E2J -> true; Dir.J2E -> false; Dir.MIX -> rnd.nextBoolean() }
        return Question(e, e2j, (picks + e).shuffled(rnd))
    }

    /** 次に出すまでの日数。続けて正解した回数が多いほど長くする */
    fun interval(streak: Int) = when (streak) { 0, 1 -> 1; 2 -> 3; 3 -> 7; 4 -> 14; else -> 30 }

    private fun daysSince(s: Stat, today: LocalDate) =
        ChronoUnit.DAYS.between(Instant.ofEpochMilli(s.lastSeen).atZone(ZoneId.systemDefault()).toLocalDate(), today)

    fun isDue(s: Stat, today: LocalDate) = daysSince(s, today) >= interval(s.streak)

    /** 初めての語を、どの学年からも同じくらい出るように並べる */
    private fun mixLevels(words: List<Entry>, rnd: Random) =
        words.groupBy { it.level }.values.shuffled(rnd).flatMap { it.withIndex() }.sortedBy { it.index }.map { it.value }

    /**
     * 今日のテスト: 初めての語を半分、残りは出す時期が来た苦手（3割まで）と復習。
     * 足りない分は、初めての語、時期が来た語、まだ時期でない語（前に出たのが古い順）で補う
     */
    fun daily(pool: List<Entry>, stats: Map<String, Stat>, n: Int, today: LocalDate, rnd: Random): List<Entry> {
        val (seen, fresh) = pool.shuffled(rnd).partition { it.en in stats }
        fun st(e: Entry) = stats.getValue(e.en)
        val (due, early) = seen.sortedBy { st(it).lastSeen }.partition { isDue(st(it), today) }
        val (weak, review) = due.partition { st(it).weak }
        val new = mixLevels(fresh, rnd)
        val again = weak.take(n * 3 / 10).let { it + review.take(n / 2 - it.size) }
        return (again + new.take(n - again.size) + due + early).distinct().take(n).shuffled(rnd)
    }
}
