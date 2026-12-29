package jp.eitango

import org.junit.Assert.*
import org.junit.Test
import java.io.File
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
        assertEquals(100, Logic.daily(pool, emptyMap(), 100, emptySet(), Random(6)).toSet().size)
        val s = all.filter { it.kind == Kind.SENTENCE }
        assertEquals(100, Logic.daily(s, emptyMap(), 100, emptySet(), Random(7)).toSet().size)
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

    @Test fun dailyMix() {
        val st = all.take(30).associate { it.en to Stat(weak = true, wrong = 1) } +
            all.drop(30).take(30).associate { it.en to Stat(correct = 1, streak = 1) }
        val d = Logic.daily(all, st, 20, emptySet(), Random(2))
        assertEquals(20, d.toSet().size)
        assertEquals(6, d.count { st[it.en]?.weak == true })
        assertEquals(8, d.count { st[it.en]?.weak == false })
        assertEquals(6, d.count { st[it.en] == null })
        val retry = Logic.daily(all, st, 20, d.map { it.en }.toSet(), Random(3))
        assertTrue(retry.none { it in d })
    }

    @Test fun dailyFillsWhenShort() {
        assertEquals(20, Logic.daily(all, emptyMap(), 20, emptySet(), Random(4)).toSet().size)
        val few = all.take(22)
        assertEquals(20, Logic.daily(few, emptyMap(), 20, few.take(20).map { it.en }.toSet(), Random(5)).toSet().size)
    }
}
