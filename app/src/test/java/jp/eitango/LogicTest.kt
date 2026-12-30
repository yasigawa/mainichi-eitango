package jp.eitango

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

class LogicTest {
    private val all = listOf("words", "sentences", "qa").flatMap { Logic.parse(File("src/main/assets/$it.txt").readText()) }

    @Test fun data() {
        assertTrue("単語 ${all.count { it.kind == Kind.WORD }}", all.count { it.kind == Kind.WORD && it.level <= 3 } >= 2500)
        assertTrue(all.count { it.kind == Kind.IDIOM } >= 50)
        assertEquals(emptyList<String>(), all.groupBy { it.en }.filter { it.value.size > 1 }.keys.toList())
        assertTrue(all.all { it.level in 1..4 && it.en.isNotBlank() && it.ja.isNotBlank() })
        println("words=${all.count { it.kind == Kind.WORD }} idioms=${all.count { it.kind == Kind.IDIOM }}")
    }

    @Test fun gradesAndSentences() {
        for (g in 1..3) {
            println("grade $g: " + Kind.entries.joinToString { k -> "$k=${all.count { it.level == g && it.kind == k }}" })
            assertTrue(all.count { it.level == g && it.kind == Kind.WORD } >= 100)
        }
        val s = all.filter { it.kind == Kind.SENTENCE }
        assertTrue(s.groupBy { it.group }.values.all { it.size >= 6 })
        assertEquals(s.size, s.map { it.ja }.toSet().size)
    }

    @Test fun englishAnswers() {
        val qa = all.filter { it.kind == Kind.QA }
        assertEquals(90, qa.size)
        for (e in qa) {
            assertTrue(e.answer.isNotEmpty() && "→" in e.ja)
            val q = Logic.question(e, all, Dir.J2E, Random(1))
            assertTrue(q.e2j)
            assertTrue(q.choices.all { it.group == e.group })
            assertEquals(6, q.choices.map { q.label(it) }.toSet().size)
        }
        assertTrue(qa.groupBy { it.group }.values.all { g -> g.map { it.answer }.toSet().size == 6 })
    }

    @Test fun spelling() {
        assertEquals("icecream", Logic.letters("ice cream"))
        assertEquals("ice _____", Logic.slots("ice cream", "ice"))
        assertEquals("T-shirt", Logic.slots("T-shirt", "tshirt"))
        val words = all.filter { it.canSpell }
        assertTrue(words.all { it.kind == Kind.WORD } && words.size >= 2900)
        for (e in words) {
            // 画面のキーボードだけで打てて、打ち終わると元の語の形になる
            val t = Logic.letters(e.en)
            assertTrue(e.en, t.all { it in 'a'..'z' } && t.length <= 20)
            assertEquals(e.en, Logic.slots(e.en, t))
            assertNull(Logic.otherWord(e, t, all))
            // 問題文に答えがそのまま出ていない
            assertTrue(e.en, e.spellPrompt.isNotBlank())
            assertFalse("${e.en}=${e.spellPrompt}", e.spellPrompt.contains(e.en, ignoreCase = true))
        }
        val a = Entry("big", "大きい", 1, "形容詞")
        val b = Entry("large", "大きい、広い", 1, "形容詞")
        assertEquals(b, Logic.otherWord(a, "large", listOf(a, b)))
        assertNull(Logic.otherWord(a, "bigg", listOf(a, b)))
    }

    @Test fun speechText() {
        assertEquals("look at", Logic.speech("look at 〜"))
        assertEquals("too to", Logic.speech("too 〜 to ..."))
    }

    @Test fun hundredQuestions() {
        val pool = all.filter { it.level == 2 }
        assertEquals(100, Logic.daily(pool, emptyMap(), 100, today, Random(6)).toSet().size)
        val s = all.filter { it.kind == Kind.SENTENCE }
        assertEquals(100, Logic.daily(s, emptyMap(), 100, today, Random(7)).toSet().size)
        assertEquals(80, Logic.passLine(100, 80))
    }

    @Test fun sixDistinctChoicesOfSamePos() {
        val rnd = Random(1)
        repeat(20) {
            for (e in all) {
                val q = Logic.question(e, all, Dir.MIX, rnd)
                assertEquals(6, q.choices.map { q.label(it) }.toSet().size)
                assertEquals(1, q.choices.count { it.en == e.en })
                assertTrue(q.choices.all { it.pos == e.pos })
                assertTrue(q.choices.none { it.en != e.en && it.meanings.any { m -> m in e.meanings } })
            }
        }
    }

    @Test fun passLine() {
        assertEquals(16, Logic.passLine(20, 80))
        assertEquals(7, Logic.passLine(10, 70))
        assertEquals(27, Logic.passLine(30, 90))
        assertEquals(20, Logic.passLine(20, 100))
    }

    @Test fun weakGraduatesAfterThreeInARow() {
        var s = Stat().answered(false, 1)
        assertTrue(s.weak)
        s = s.answered(true, 2).answered(true, 3)
        assertTrue(s.weak)
        s = s.answered(false, 4).answered(true, 5).answered(true, 6)
        assertTrue(s.weak)
        s = s.answered(true, 7)
        assertFalse(s.weak)
        assertTrue(s.learned)
        assertFalse(Stat().answered(true, 1).weak)
    }

    private val today = LocalDate.of(2026, 12, 30)
    private fun ago(days: Long) = today.minusDays(days).atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun dailyMix() {
        val st = all.take(30).associate { it.en to Stat(weak = true, wrong = 1, lastSeen = ago(1)) } +
            all.drop(30).take(30).associate { it.en to Stat(correct = 1, streak = 1, lastSeen = ago(1)) }
        val d = Logic.daily(all, st, 20, today, Random(2))
        assertEquals(20, d.toSet().size)
        assertEquals(6, d.count { st[it.en]?.weak == true })
        assertEquals(4, d.count { st[it.en]?.weak == false })
        assertEquals(10, d.count { it.en !in st })
        // 同じ日にもう一度受けても、今日出た語は出ない
        val done = st + d.associate { it.en to Stat(wrong = 1, weak = true, lastSeen = ago(0)) }
        assertTrue(Logic.daily(all, done, 20, today, Random(3)).none { it in d })
    }

    @Test fun newWordsComeFromAllGrades() {
        val pool = all.filter { it.level <= 3 }
        val d = Logic.daily(pool, emptyMap(), 20, today, Random(8))
        for (g in 1..3) assertTrue(d.count { it.level == g } in 6..7)
        assertTrue(Logic.daily(pool.filter { it.level == 2 }, emptyMap(), 20, today, Random(8)).all { it.level == 2 })
    }

    @Test fun intervalGrows() {
        for ((streak, days) in listOf(0 to 1L, 1 to 1L, 2 to 3L, 3 to 7L, 4 to 14L, 5 to 30L, 9 to 30L)) {
            assertFalse(Logic.isDue(Stat(streak = streak, lastSeen = ago(days - 1)), today))
            assertTrue(Logic.isDue(Stat(streak = streak, lastSeen = ago(days)), today))
        }
    }

    @Test fun knownWordsRestThirtyDays() {
        for (s in listOf(Stat().answered(true, ago(0)), Stat(weak = true, wrong = 3).answered(false, ago(0)))) {
            val k = s.known()
            assertTrue(k.learned && !k.weak)
            assertEquals(s.correct to s.wrong, k.correct to k.wrong)
            assertFalse(Logic.isDue(k, today.plusDays(29)))
            assertTrue(Logic.isDue(k, today.plusDays(30)))
            // あとで間違えたら、また苦手に戻る
            assertTrue(k.answered(false, ago(0)).let { it.weak && !it.learned })
        }
        assertEquals(9, Stat(streak = 9).known().streak)
    }

    @Test fun dailyFillsWhenShort() {
        assertEquals(20, Logic.daily(all, emptyMap(), 20, today, Random(4)).toSet().size)
        // 初めての語も時期が来た語もないときは、前に出たのが古い語から出す
        val few = all.take(22)
        val st = few.mapIndexed { i, e -> e.en to Stat(correct = 9, streak = 9, lastSeen = ago(if (i < 2) 0 else 5)) }.toMap()
        assertEquals(few.drop(2).toSet(), Logic.daily(few, st, 20, today, Random(5)).toSet())
    }

    /** 1日1回を30日続けたときの出方 */
    @Test fun thirtyDays() {
        val pool = all.filter { it.level <= 3 && (it.kind == Kind.WORD || it.kind == Kind.IDIOM) }
        for (rate in listOf(0.7, 0.9)) {
            val rnd = Random(9)
            val st = mutableMapOf<String, Stat>()
            var early = 0
            for (i in 29L downTo 0) {
                val day = today.minusDays(i)
                val d = Logic.daily(pool, st, 20, day, rnd)
                assertEquals(20, d.toSet().size)
                assertTrue(d.count { it.en in st } <= 10)
                early += d.count { e -> st[e.en]?.let { !Logic.isDue(it, day) } == true }
                for (e in d) st[e.en] = (st[e.en] ?: Stat()).answered(rnd.nextDouble() < rate, ago(i))
            }
            val levels = (1..3).map { g -> pool.count { it.level == g && it.en in st } }
            println("30days rate=$rate kinds=${st.size} levels=$levels learned=${st.values.count { it.learned }}")
            assertEquals(0, early)
            assertTrue(st.size >= 300 && levels.max() - levels.min() <= 30)
        }
    }
}
