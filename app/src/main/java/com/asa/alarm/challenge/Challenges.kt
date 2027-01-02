package com.asa.alarm.challenge

import android.graphics.Bitmap
import com.asa.alarm.data.AnkiCard
import com.asa.alarm.data.ChallengeType
import kotlin.math.abs
import kotlin.random.Random

data class JaWord(val kana: String, val romaji: String, val meaning: String)

data class AnkiQuestion(
    val prompt: String,
    val answer: String,
    val hint: String = "",
    val choices: List<String> = emptyList()
)

data class Challenge(
    val type: ChallengeType,
    val prompt: String = "",
    val answer: String = "",
    val hint: String = "",
    val holdSeconds: Int = 5,
    val shakeCount: Int = 10,
    val jaQuestions: List<JaWord> = emptyList(),
    val ankiQuestions: List<AnkiQuestion> = emptyList(),
    val reverse: Boolean = false,
    val walkMeters: Int = 100
)

val JA_N5 = listOf(
    JaWord("あさ", "asa", "morning"),
    JaWord("ひる", "hiru", "noon"),
    JaWord("よる", "yoru", "night"),
    JaWord("ねこ", "neko", "cat"),
    JaWord("いぬ", "inu", "dog"),
    JaWord("みず", "mizu", "water"),
    JaWord("ごはん", "gohan", "rice / meal"),
    JaWord("がっこう", "gakkou", "school"),
    JaWord("せんせい", "sensei", "teacher"),
    JaWord("ともだち", "tomodachi", "friend"),
    JaWord("いえ", "ie", "house"),
    JaWord("やま", "yama", "mountain"),
    JaWord("かわ", "kawa", "river"),
    JaWord("そら", "sora", "sky"),
    JaWord("うみ", "umi", "sea"),
    JaWord("さくら", "sakura", "cherry blossom"),
    JaWord("でんしゃ", "densha", "train"),
    JaWord("えき", "eki", "station"),
    JaWord("ほん", "hon", "book"),
    JaWord("かさ", "kasa", "umbrella"),
    JaWord("あめ", "ame", "rain"),
    JaWord("ゆき", "yuki", "snow"),
    JaWord("はな", "hana", "flower"),
    JaWord("とり", "tori", "bird"),
    JaWord("さかな", "sakana", "fish"),
    JaWord("りんご", "ringo", "apple"),
    JaWord("おちゃ", "ocha", "tea"),
    JaWord("すし", "sushi", "sushi"),
    JaWord("たべる", "taberu", "to eat"),
    JaWord("のむ", "nomu", "to drink"),
    JaWord("いく", "iku", "to go"),
    JaWord("みる", "miru", "to see"),
    JaWord("きく", "kiku", "to listen"),
    JaWord("はなす", "hanasu", "to speak"),
    JaWord("ねる", "neru", "to sleep"),
    JaWord("おきる", "okiru", "to wake up"),
    JaWord("はしる", "hashiru", "to run"),
    JaWord("かく", "kaku", "to write"),
    JaWord("よむ", "yomu", "to read")
)

val JA_N4 = listOf(
    JaWord("でんわ", "denwa", "phone"),
    JaWord("じかん", "jikan", "time"),
    JaWord("しごと", "shigoto", "work"),
    JaWord("かぞく", "kazoku", "family"),
    JaWord("せんしゅう", "senshuu", "last week"),
    JaWord("らいげつ", "raigetsu", "next month"),
    JaWord("びょういん", "byouin", "hospital"),
    JaWord("ぎんこう", "ginkou", "bank"),
    JaWord("ゆうびんきょく", "yuubinkyoku", "post office"),
    JaWord("でぐち", "deguchi", "exit"),
    JaWord("いりぐち", "iriguchi", "entrance"),
    JaWord("つぎ", "tsugi", "next"),
    JaWord("おいしい", "oishii", "delicious"),
    JaWord("たのしい", "tanoshii", "fun"),
    JaWord("むずかしい", "muzukashii", "difficult"),
    JaWord("かんたん", "kantan", "easy"),
    JaWord("しずか", "shizuka", "quiet"),
    JaWord("にぎやか", "nigiyaka", "lively"),
    JaWord("きれい", "kirei", "pretty / clean"),
    JaWord("あたらしい", "atarashii", "new"),
    JaWord("ふるい", "furui", "old"),
    JaWord("おおきい", "ookii", "big"),
    JaWord("ちいさい", "chiisai", "small"),
    JaWord("はやい", "hayai", "fast / early"),
    JaWord("おそい", "osoi", "slow / late"),
    JaWord("りょうり", "ryouri", "cooking"),
    JaWord("りょこう", "ryokou", "travel"),
    JaWord("しゃしん", "shashin", "photo"),
    JaWord("おんがく", "ongaku", "music"),
    JaWord("えいが", "eiga", "movie")
)

private val PHRASES = listOf(
    "i am awake now",
    "rise and shine",
    "the sun is up",
    "coffee first then everything",
    "today is going to be a good day",
    "wake up buttercup",
    "the early bird catches the worm",
    "one two three four five",
    "no more sleeping in",
    "time to get moving"
)

fun generateChallenge(
    types: List<ChallengeType>,
    snoozeCount: Int,
    japaneseLevel: String = "N5",
    japaneseQuestions: Int = 1,
    mercyRule: Boolean = true,
    ankiCards: List<AnkiCard> = emptyList(),
    ankiMode: String = "TYPE",
    japaneseReverse: Boolean = false,
    walkBaseMeters: Int = 50,
    customPhrase: String = "",
    hasPhotoRef: Boolean = false
): Challenge {
    var type = if (types.isEmpty()) ChallengeType.PHRASE else types.random()
    // Photo match needs a reference photo; fall back to phrase instead of trapping the user.
    if (type == ChallengeType.PHOTO && !hasPhotoRef) type = ChallengeType.PHRASE
    val uncapped = snoozeCount + 1
    val level = if (mercyRule) uncapped.coerceAtMost(3) else uncapped
    return when (type) {
        ChallengeType.PHRASE -> {
            val custom = customPhrase.trim()
            if (custom.isNotBlank()) {
                Challenge(type = type, prompt = custom, answer = custom)
            } else {
                val words = PHRASES.random().split(" ")
                val count = (3 + level * 2).coerceAtMost(words.size)
                val phrase = words.take(count).joinToString(" ")
                Challenge(type = type, prompt = phrase, answer = phrase)
            }
        }
        ChallengeType.MATH -> {
            val a = Random.nextInt(3, 7 + level * 2)
            val b = Random.nextInt(3, 7 + level * 2)
            val c = Random.nextInt(2, 15 + level * 5)
            Challenge(type = type, prompt = "$a × $b + $c = ?", answer = (a * b + c).toString())
        }
        ChallengeType.HOLD -> Challenge(type = type, holdSeconds = 4 + level * 3)
        ChallengeType.SHAKE -> Challenge(type = type, shakeCount = 8 + level * 4)
        ChallengeType.WALKING -> Challenge(type = type, walkMeters = walkBaseMeters + (level - 1) * 25)
        ChallengeType.PHOTO -> Challenge(type = type)
        ChallengeType.JAPANESE -> {
            if (ankiCards.isNotEmpty()) {
                val count = japaneseQuestions.coerceIn(1, 5)
                val picked = ankiCards.shuffled().take(count)
                val qs = picked.map { card ->
                    // Reverse quiz: prompt with the answer side, expect the prompt side.
                    val prompt = if (japaneseReverse) card.back else card.front
                    val answer = if (japaneseReverse) card.front else card.back
                    val choices = if (ankiMode == "CHOICE") {
                        val pool = ankiCards.map { if (japaneseReverse) it.front else it.back }
                        (listOf(answer) + pool.filter { it != answer }.shuffled().take(3)).shuffled()
                    } else emptyList()
                    AnkiQuestion(prompt = prompt, answer = answer, choices = choices)
                }
                Challenge(type = type, ankiQuestions = qs, reverse = japaneseReverse)
            } else {
                val pool = if (japaneseLevel == "N4") JA_N4 else JA_N5
                val questions = List(japaneseQuestions.coerceIn(1, 5)) { pool.random() }
                Challenge(type = type, jaQuestions = questions, reverse = japaneseReverse)
            }
        }
    }
}

/** Rough photo similarity: mean per-pixel luminance difference on 32x32 downscales. */
fun photoMatches(candidate: Bitmap, reference: Bitmap): Boolean {
    val size = 32
    val a = Bitmap.createScaledBitmap(candidate, size, size, true)
    val b = Bitmap.createScaledBitmap(reference, size, size, true)
    val pa = IntArray(size * size)
    val pb = IntArray(size * size)
    a.getPixels(pa, 0, size, 0, 0, size, size)
    b.getPixels(pb, 0, size, 0, 0, size, size)
    fun lum(c: Int): Double =
        0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
    var total = 0.0
    for (i in pa.indices) total += abs(lum(pa[i]) - lum(pb[i]))
    return total / pa.size <= 28.0
}

fun normalizeRomaji(text: String): String {
    var s = text.lowercase().trim().replace(" ", "")
    s = s.replace("kk", "k").replace("tt", "t").replace("pp", "p").replace("ss", "s")
    return s
}
