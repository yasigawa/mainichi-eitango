package jp.eitango

import android.app.Application
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import java.util.Locale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.time.LocalDate
import kotlin.random.Random

enum class Screen { HOME, QUIZ, RESULT, PRACTICE, SPELL, RECORD, WEAK, NOTEBOOK, SETTINGS }

data class Settings(
    val count: Int = 20,
    val percent: Int = 80,
    val levels: Set<Int> = setOf(1, 2, 3),
    val kinds: Set<Kind> = setOf(Kind.WORD, Kind.IDIOM),
    val dir: Dir = Dir.MIX,
    /** 1問の制限時間（秒）。0=なし */
    val limit: Int = 0,
    val sound: Boolean = true,
    /** 英語を自動で読み上げる */
    val voice: Boolean = true,
)

data class Quiz(
    val kind: String,
    val date: String,
    val questions: List<Question>,
    val index: Int = 0,
    val correct: Int = 0,
    val missed: List<Entry> = emptyList(),
    /** 答えた選択肢。null=未回答、-1=わからない、-2=時間切れ */
    val chosen: Int? = null,
    /** 時間切れになる時刻（elapsedRealtime）。0=制限なし */
    val deadline: Long = 0,
    /** スペルテストの出し方。null=選択肢の問題 */
    val spell: Spell? = null,
    /** 今の問題に正解したか */
    val ok: Boolean = false,
    /** スペルテストで打った答え */
    val typed: String = "",
    /** たまたまの正解なので、不正解として数えることにした */
    val lucky: Boolean = false,
    /** 自分で「覚えた」にした */
    val known: Boolean = false,
    /** 今の問題に答える前の成績 */
    val before: Stat = Stat(),
) {
    val isDaily get() = kind == Session.DAILY
    val current get() = questions[index]
    val statKey get() = current.entry.let { if (spell != null) it.spellKey else it.en }
}

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    val all = listOf("words.txt", "sentences.txt", "qa.txt").flatMap { f ->
        app.assets.open(f).bufferedReader().use { Logic.parse(it.readText()) }
    }

    private val sounds = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val soundIds = listOf(R.raw.correct, R.raw.wrong, R.raw.passed, R.raw.failed).associateWith { sounds.load(app, it, 1) }
    private fun play(res: Int) { if (settings.sound) sounds.play(soundIds.getValue(res), 1f, 1f, 1, 0, 1f) }

    var voiceReady by mutableStateOf(false); private set
    private var tts: TextToSpeech? = null

    init { connectVoice() }

    /** 端末の読み上げ機能につなぐ。使えなければ voiceReady は false のまま */
    fun connectVoice() {
        if (voiceReady) return
        tts?.shutdown()
        val main = Handler(Looper.getMainLooper())
        tts = TextToSpeech(getApplication()) { status -> main.post { setUpVoice(status) } }
    }

    private fun setUpVoice(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS || t.setLanguage(Locale.US) < TextToSpeech.LANG_AVAILABLE) return
        // ネットなしで使える音声を優先する
        if (t.voice?.isNetworkConnectionRequired == true) t.voices?.firstOrNull {
            it.locale == Locale.US && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features
        }?.let { t.voice = it }
        t.setSpeechRate(0.9f)
        voiceReady = true
    }

    /** after=true なら、正解・不正解の音のあとに読む */
    fun speak(en: String, after: Boolean = false) {
        if (!voiceReady) return
        val t = tts ?: return
        t.stop()
        if (after) t.playSilentUtterance(600, TextToSpeech.QUEUE_ADD, "wait")
        t.speak(Logic.speech(en), TextToSpeech.QUEUE_ADD, null, "en")
    }

    private fun speakPrompt() {
        val quiz = quiz ?: return
        val q = quiz.current
        if (quiz.spell?.listen ?: (settings.voice && q.e2j)) speak(q.entry.en)
    }

    var stars by mutableStateOf(store.get("stars")?.split("\n")?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()); private set
    fun toggleStar(e: Entry) {
        stars = if (e.en in stars) stars - e.en else stars + e.en
        store.set("stars", stars.joinToString("\n"))
    }

    var screen by mutableStateOf(Screen.HOME)
    var today by mutableStateOf(LocalDate.now()); private set
    var stats by mutableStateOf(store.stats()); private set
    var sessions by mutableStateOf(store.sessions()); private set
    var settings by mutableStateOf(loadSettings()); private set
    var quiz by mutableStateOf<Quiz?>(null); private set

    val passedDates get() = sessions.filter { it.isDaily && it.passed }.map { it.date }.toSet()
    val passedToday get() = today.toString() in passedDates
    val weakWords get() = all.filter { stats[it.en]?.weak == true }.sortedByDescending { stats[it.en]!!.wrong }
    val wordGoal = all.count { it.kind == Kind.WORD && it.level <= 3 }
    val wordsLearned get() = all.count { it.kind == Kind.WORD && it.level <= 3 && stats[it.en]?.learned == true }
    val dailyPool get() = all.filter { it.level in settings.levels && it.kind in settings.kinds }
    val dailyCount get() = minOf(settings.count, dailyPool.size)

    /** 連続合格日数。今日まだ合格していなくても、昨日までの連続は残す */
    val streak: Int get() {
        val p = passedDates
        var d = if (passedToday) today else today.minusDays(1)
        var n = 0
        while (d.toString() in p) { n++; d = d.minusDays(1) }
        return n
    }

    fun refreshDate() { today = LocalDate.now() }

    fun startDaily() {
        refreshDate()
        start(Session.DAILY, Logic.daily(dailyPool, stats, settings.count, today, Random), settings.dir)
    }

    fun start(kind: String, words: List<Entry>, dir: Dir) {
        if (words.isEmpty()) return
        quiz = Quiz(kind, LocalDate.now().toString(), words.map { Logic.question(it, all, dir, Random) }, deadline = newDeadline())
        screen = Screen.QUIZ
        speakPrompt()
    }

    fun startSpell(kind: String, words: List<Entry>, spell: Spell) {
        if (words.isEmpty()) return
        quiz = Quiz(kind, LocalDate.now().toString(), words.map { Question(it, false, emptyList()) }, deadline = newDeadline(true), spell = spell)
        screen = Screen.QUIZ
        speakPrompt()
    }

    /** 間違えた問題だけを、同じ出し方でもう一度 */
    fun review() {
        val q = quiz ?: return
        val words = q.missed.shuffled()
        if (q.spell != null) startSpell("スペルの復習", words, q.spell) else start("間違いの復習", words, settings.dir)
    }

    /** スペルは打つ時間がかかるので2倍にする */
    private fun newDeadline(spell: Boolean = false) =
        if (settings.limit == 0) 0 else SystemClock.elapsedRealtime() + settings.limit * if (spell) 2000L else 1000L

    fun answer(i: Int) {
        val q = quiz?.current ?: return
        judge(i, i >= 0 && q.choices[i].en == q.entry.en)
    }

    fun answerSpell(typed: String) {
        val q = quiz?.current ?: return
        judge(0, typed == Logic.letters(q.entry.en), typed)
    }

    private fun judge(chosen: Int, ok: Boolean, typed: String = "") {
        val q = quiz ?: return
        if (q.chosen != null) return
        val e = q.current.entry
        val before = stats[q.statKey] ?: Stat()
        play(if (ok) R.raw.correct else R.raw.wrong)
        saveStat(q.statKey, before.answered(ok, System.currentTimeMillis()))
        if (settings.voice) {
            if (q.current.isQa) speak(e.answer, after = true) else if (!q.current.e2j) speak(e.en, after = true)
        }
        quiz = q.copy(chosen = chosen, ok = ok, typed = typed, lucky = false, known = false, before = before, correct = q.correct + if (ok) 1 else 0, missed = if (ok) q.missed else q.missed + e)
    }

    private fun saveStat(key: String, s: Stat) {
        store.saveStat(key, s)
        stats = stats + (key to s)
    }

    /** たまたまの正解を不正解として数え直す。もう一度呼ぶと正解に戻る */
    fun toggleLucky() {
        val q = quiz ?: return
        if (q.chosen == null || q.known || !q.ok && !q.lucky) return
        val ok = q.lucky
        saveStat(q.statKey, q.before.answered(ok, System.currentTimeMillis()))
        quiz = q.copy(
            ok = ok, lucky = !ok, correct = q.correct + if (ok) 1 else -1,
            missed = if (ok) q.missed.dropLast(1) else q.missed + q.current.entry,
        )
    }

    /** 覚えた語にする。点数は変えない。もう一度呼ぶと取り消す */
    fun toggleKnown() {
        val q = quiz ?: return
        if (q.chosen == null || q.lucky) return
        val s = q.before.answered(q.ok, System.currentTimeMillis())
        saveStat(q.statKey, if (q.known) s else s.known())
        quiz = q.copy(known = !q.known)
    }

    fun next() {
        val q = quiz ?: return
        if (q.chosen == null) return
        if (q.index + 1 < q.questions.size) {
            quiz = q.copy(index = q.index + 1, chosen = null, deadline = newDeadline(q.spell != null))
            speakPrompt()
            return
        }
        val s = Session(q.date, q.kind, q.correct, q.questions.size, passed(q))
        tts?.stop()
        store.addSession(s)
        if (q.isDaily) play(if (s.passed) R.raw.passed else R.raw.failed)
        sessions = listOf(s) + sessions
        refreshDate()
        screen = Screen.RESULT
    }

    fun passed(q: Quiz) = q.correct >= Logic.passLine(q.questions.size, settings.percent)

    fun home() { tts?.stop(); quiz = null; refreshDate(); screen = Screen.HOME }

    fun update(s: Settings) {
        settings = s
        store.set("count", s.count.toString()); store.set("percent", s.percent.toString())
        store.set("levels", s.levels.sorted().joinToString(",")); store.set("dir", s.dir.name)
        store.set("kinds", s.kinds.joinToString(",") { it.name })
        store.set("limit", s.limit.toString()); store.set("sound", s.sound.toString())
        store.set("voice", s.voice.toString())
    }

    private fun loadSettings() = Settings().let { d ->
        Settings(
            store.get("count")?.toInt() ?: d.count,
            store.get("percent")?.toInt() ?: d.percent,
            // "level" は1.0版の設定（この難易度まで出す）
            store.get("levels")?.split(",")?.map { it.toInt() }?.toSet()
                ?: store.get("level")?.let { (1..it.toInt()).toSet() } ?: d.levels,
            store.get("kinds")?.split(",")?.map(Kind::valueOf)?.toSet() ?: d.kinds,
            store.get("dir")?.let(Dir::valueOf) ?: d.dir,
            store.get("limit")?.toInt() ?: d.limit,
            store.get("sound")?.toBoolean() ?: d.sound,
            store.get("voice")?.toBoolean() ?: d.voice,
        )
    }

    override fun onCleared() { store.close(); sounds.release(); tts?.shutdown() }
}
