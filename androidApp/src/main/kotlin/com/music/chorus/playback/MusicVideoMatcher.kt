package pushkar.chorus.music.playback

import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import pushkar.chorus.music.models.MediaMetadata
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Matching, filtering, and scoring logic for resolving the right music video
 * counterpart for a playing track.
 */
object MusicVideoMatcher {
    const val REJECT_SCORE = -10_000
    const val MIN_ACCEPT_SCORE = 175

    private const val BASE = 100
    private const val ARTIST_EXACT = 120
    private const val ARTIST_SHARED = 70
    private const val CREDITS_DISAGREE = -40
    private const val CREDIT_OVERRIDE_SEC = 2
    private const val DURATION_TIGHT = 80
    private const val DURATION_LOOSE = 30
    private const val DURATION_TIGHT_SEC = 3
    private const val DURATION_LIMIT_SEC = 30
    private const val VIDEO_DURATION_LIMIT_SEC = 90
    private const val CONTEXT_SHARED = 30
    private const val ALBUM_EXACT = 35
    private const val BRACKET_PASSES = 3
    private const val DASH_PASSES = 3

    private val UNWANTED_MARKER_PATTERNS = listOf(
        Regex("\\blyrics?\\b"),
        Regex("\\blyrical\\b"),
        Regex("\\blyric\\s*video\\b"),
        Regex("\\bcolor\\s*coded\\b"),
        Regex("\\b(?:han|kan|eng|rom)\\s*/\\s*(?:rom|eng)\\b"),
        Regex("\\bsub\\s*espa[nñ]ol\\b"),
        Regex("\\beng\\s*sub\\b"),
        Regex("\\blive\\b"),
        Regex("\\bconcerts?\\b"),
        Regex("\\btours?\\b"),
        Regex("\\bfestivals?\\b"),
        Regex("\\bfancams?\\b"),
        Regex("\\bcovers?\\b"),
        Regex("\\bkaraoke\\b"),
        Regex("\\breactions?\\b"),
        Regex("\\bacoustic\\b"),
        Regex("\\bunplugged\\b"),
        Regex("\\bsessions?\\b"),
        Regex("\\bremix(?:es)?\\b"),
        Regex("\\bsped up\\b"),
        Regex("\\bslowed\\b"),
        Regex("\\boperas?\\b"),
        Regex("\\borchestra(?:l)?\\b"),
        Regex("\\bsymphon(?:y|ic)\\b"),
        Regex("\\bphilharmonic\\b"),
        Regex("\\bchamber\\b"),
        Regex("\\bensemble\\b"),
        Regex("\\binstrumental\\b"),
        Regex("\\bmashups?\\b"),
        Regex("\\bmedleys?\\b"),
        Regex("\\bparod(?:y|ies)\\b"),
        Regex("\\bads?\\b"),
        Regex("\\badvert(?:isement)?\\b"),
        Regex("\\bcommercial\\b"),
        Regex("\\bsponsored\\b"),
        Regex("\\bpromo\\b"),
        Regex("\\bjingle\\b"),
        Regex("\\bshorts?\\b"),
        Regex("\\bdialogues?\\b"),
        Regex("\\blofi\\b"),
        Regex("\\breverb\\b"),
        Regex("\\bvisualizers?\\b"),
        Regex("\\bofficial audio\\b"),
        Regex("\\baudio only\\b"),
        Regex("[\\(\\[]\\s*audio\\s*[\\)\\]]"),
        Regex("\\bpiano\\b"),
        Regex("\\bguitar\\b"),
        Regex("\\bviolin\\b"),
        Regex("\\b8d\\b"),
        Regex("\\bnightcore\\b"),
        Regex("\\bamv\\b"),
        Regex("\\bfan\\s*made\\b"),
        Regex("\\bfanmade\\b"),
        Regex("\\btribute\\b"),
        Regex("\\bbgm\\b"),
        Regex("\\b1\\s*hour\\b"),
        Regex("\\bloop\\b"),
        Regex("\\bringtone\\b"),
        Regex("\\bstatus\\b"),
        Regex("\\bbehind the scenes\\b"),
        Regex("\\bmaking of\\b"),
        Regex("\\bteasers?\\b"),
        Regex("\\btrailers?\\b"),
        Regex("\\binterviews?\\b"),
        Regex("\\btutorials?\\b"),
    )

    private val CJK_BLOCKS = setOf(
        Character.UnicodeBlock.HIRAGANA,
        Character.UnicodeBlock.KATAKANA,
        Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS,
        Character.UnicodeBlock.HANGUL_SYLLABLES,
    )

    private val BRACKETED = Regex("""[(\[]([^()\[\]]*)[)\]]""")
    private val DASH = Regex("""\s+[-–—|]+\s+""")
    private val FEATURING = Regex("""\b(feat|ft|featuring|with)\b.*""")
    private val PT_BR_FEATURING = Regex(
        """\bpart\.\s+(?!(?:\d|[ivx]+\b))[^)\]]*[)\]]?|\bpart\s+(?:esp\.?|especial)\b[^)\]]*[)\]]?""",
        RegexOption.IGNORE_CASE,
    )
    private val WORD_SPLIT = Regex("""[\s.·~〜]+""")
    private val NON_ALNUM = Regex("""[^\p{L}\p{N}]""")
    private val LATIN = Regex("[a-z0-9]")
    private const val LATIN_QUERY_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789 "
    private val CJK_OPEN = Regex("[「『【〈《〔［｛]")
    private val CJK_CLOSE = Regex("[」』】〉》〕］｝]")
    private val ARTIST_SEPARATORS =
        Regex("""\s*(?:[,&/;·|、，×]|\band\b|\bx\b|\bvs\.?\b|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b)\s*""")

    private val VERSION_WORDS = setOf(
        "remix", "remixes", "rmx", "refix", "flip", "bootleg", "mashup", "medley",
        "live", "concert", "unplugged", "acoustic", "instrumental", "karaoke",
        "vocals", "vocal", "acapella", "acappella", "backing", "stems", "stem",
        "cover", "demo", "reprise", "remake", "rework", "extended", "edit",
        "version", "mix", "dub", "vip", "session", "sessions",
        "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "symphonic",
        "part", "pt", "chapter",
        "female", "male", "duet", "solo", "sad", "happy", "club", "party", "film", "movie",
        "hindi", "tamil", "telugu", "malayalam", "kannada", "punjabi", "bengali",
        "marathi", "english", "japanese", "korean", "spanish",
        "カバー", "カラオケ", "リミックス", "ライブ", "アコースティック",
        "インスト", "バージョン", "歌ってみた", "踊ってみた", "弾いてみた",
        "翻唱", "现场", "混音",
        "커버", "라이브", "리믹스",
    )

    private val TRAILING_TAKES = setOf(
        "instrumental", "karaoke", "acapella", "acappella", "remix", "rmx", "nightcore",
    )

    private val NOVOCAL_TAKES = setOf(
        "instrumental", "karaoke", "acapella", "acappella", "backing", "stems", "stem",
    )

    private val NEUTRAL_SEGMENTS = setOf(
        "albumversion", "originalversion", "originalmix", "singleversion",
        "radioversion", "radioedit", "stereoversion", "monoversion",
        "studioversion", "fullversion", "standardversion", "explicitversion",
        "deluxeversion", "originaltrack",
    )

    private val YOUTUBE_TYPE_LABELS = setOf(
        "música", "musica", "vídeo", "video", "song", "album", "álbum", "artista", "artist",
    )

    private val NOISE_WORDS = setOf(
        "official", "video", "audio", "lyrics", "lyric", "lyrical", "visualizer",
        "song", "songs", "full", "music", "the", "and", "from", "feat", "ft",
        "featuring", "with", "new", "latest", "free", "download", "remaster",
        "remastered", "explicit", "clean", "bonus", "track", "deluxe", "original",
        "album", "single", "hd", "hq", "4k", "mp3", "mv", "m/v",
    )

    private val ALBUM_NOISE_WORDS = setOf(
        "album", "deluxe", "edition", "expanded", "remaster", "remastered",
        "version", "explicit", "clean", "bonus", "anniversary",
    )

    private val OFFICIAL_CHANNEL_MARKERS = listOf(
        "vevo", "records", "music", "entertainment", "labels", "studios", "official", "topic",
    )

    private fun isOfficialLabelChannel(artistText: String): Boolean {
        val lower = artistText.lowercase()
        return OFFICIAL_CHANNEL_MARKERS.any { lower.contains(it) }
    }

    private val TRAILING_NOISE = setOf(
        "song", "songs", "video", "audio", "lyrics", "lyric", "lyrical",
        "official", "full", "hd", "hq", "4k", "mp3", "ost", "soundtrack",
    )

    private val JOINING_WORDS = setOf("and")

    private val KANA_ROMAJI: Map<Char, String> = run {
        fun row(consonant: String, kana: String, vowels: String = "aiueo"): Map<Char, String> =
            kana.toList().zip(vowels.toList()).associate { (k, v) -> k to "$consonant$v" }
        buildMap {
            putAll(row("", "あいうえお"))
            putAll(row("k", "かきくけこ")); putAll(row("g", "がぎぐげご"))
            putAll(row("s", "さしすせそ")); put('し', "shi")
            putAll(row("z", "ざじずぜぞ")); put('じ', "ji")
            putAll(row("t", "たちつてと")); put('ち', "chi"); put('つ', "tsu")
            putAll(row("d", "だぢづでど")); put('ぢ', "ji"); put('づ', "zu")
            putAll(row("n", "なにぬねの"))
            putAll(row("h", "はひふへほ")); put('ふ', "fu")
            putAll(row("b", "ばびぶべぼ")); putAll(row("p", "ぱぴぷぺぽ"))
            putAll(row("m", "まみむめも"))
            put('や', "ya"); put('ゆ', "yu"); put('よ', "yo")
            putAll(row("r", "らりるれろ"))
            put('わ', "wa"); put('を', "wo"); put('ん', "n")
            put('ゔ', "vu")
            put('ぁ', "a"); put('ぃ', "i"); put('ぅ', "u"); put('ぇ', "e"); put('ぉ', "o")
            put('ゃ', "ya"); put('ゅ', "yu"); put('ょ', "yo"); put('ゎ', "wa")
            put('ゕ', "ka"); put('ゖ', "ke")
        }
    }
    private val SMALL_Y = mapOf('ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo")
    private val SMALL_V = mapOf('ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o")
    private val CONS_OVERRIDES = mapOf(
        "shi" to "sh", "chi" to "ch", "tsu" to "ts", "fu" to "f", "ji" to "j", "zu" to "z",
    )

    internal data class TitleParts(
        val words: List<String>,
        val core: String,
        val versions: Set<String>,
        val context: Set<String>,
    )

    internal fun parseTitle(raw: String, artist: String = ""): TitleParts {
        val versions = sortedSetOf<String>()
        val context = mutableSetOf<String>()
        var text = normalize(raw)

        text = text.replace(PT_BR_FEATURING, " ")

        repeat(BRACKET_PASSES) {
            if (!BRACKETED.containsMatchIn(text)) return@repeat
            text = BRACKETED.replace(text) { match ->
                classify(match.groupValues[1], versions, context)
                " "
            }
        }
        text.indexOfFirst { it == '(' || it == '[' }.takeIf { it >= 0 }?.let { open ->
            classify(text.substring(open), versions, context)
            text = text.substring(0, open)
        }

        repeat(DASH_PASSES) {
            val dash = DASH.find(text) ?: return@repeat
            val head = text.substring(0, dash.range.first)
            val tail = text.substring(dash.range.last + 1)
            text = if (isArtistName(head, artist)) {
                classify(head, versions, context)
                tail
            } else if (!hasFilingLatin(head) && hasFilingLatin(tail) && !isArtistName(tail, artist)) {
                classify(head, versions, context)
                tail
            } else {
                classify(tail, versions, context)
                head
            }
        }

        text = text.replace(FEATURING, " ")
        val containsCJK = text.any { Character.UnicodeBlock.of(it) in CJK_BLOCKS }

        var words = text.split(WORD_SPLIT)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() && it !in JOINING_WORDS }
        while (words.size > 1) {
            val last = words.last()
            if (last in TRAILING_NOISE) words = words.dropLast(1)
            else if (last in TRAILING_TAKES) {
                versions += last
                words = words.dropLast(1)
            } else break
        }

        val coreString = if (containsCJK) {
            text.replace(Regex("""[\s\p{Punct}・～〜ー-]+"""), "")
        } else {
            foldLatin(words.joinToString(""))
        }

        return TitleParts(
            words = words,
            core = coreString,
            versions = versions,
            context = context,
        )
    }

    private fun classify(
        segment: String,
        versions: MutableSet<String>,
        context: MutableSet<String>,
    ) {
        val words = segment.split(WORD_SPLIT)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return
        if (words.joinToString("") in NEUTRAL_SEGMENTS) return
        val marks = words.filter { it in VERSION_WORDS }
        if (marks.isNotEmpty()) {
            versions += marks
            return
        }
        context += words.filter { (it.length > 2 || containsCJKChar(it)) && it !in NOISE_WORDS }
    }

    private fun isTranslationMatch(wanted: TitleParts, got: TitleParts): Boolean {
        val wantedCJK = containsCJKChar(wanted.core) && !hasFilingLatin(wanted.core)
        val gotCJK = containsCJKChar(got.core) && !hasFilingLatin(got.core)
        val wantedLatin = hasFilingLatin(wanted.core)
        val gotLatin = hasFilingLatin(got.core)
        if ((wantedCJK && gotLatin) || (gotCJK && wantedLatin)) {
            if (foldLatin(wanted.context.joinToString("")) == got.core) return true
            if (foldLatin(got.context.joinToString("")) == wanted.core) return true
        }
        return false
    }

    private fun containsCJKChar(text: String): Boolean = text.any {
        Character.UnicodeBlock.of(it) in CJK_BLOCKS
    }

    private fun isArtistName(text: String, artist: String): Boolean {
        if (artist.isBlank()) return false
        val words = text.split(WORD_SPLIT).map { it.replace(NON_ALNUM, "") }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return false
        val credited = normalize(artist).split(WORD_SPLIT)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() }
            .toSet()
        return words.all { it in credited }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace("&", " and ")
            .replace(CJK_OPEN, "(")
            .replace(CJK_CLOSE, ")")

    private fun foldLatin(text: String): String = buildString(text.length) {
        text.forEach { c ->
            when {
                c == 'ı' -> append('i')
                c.code < 0x80 || Character.UnicodeScript.of(c.code) != Character.UnicodeScript.LATIN -> append(c)
                else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).forEach {
                    if (Character.getType(it) != Character.NON_SPACING_MARK.toInt()) append(it)
                }
            }
        }
    }

    private fun hasFilingLatin(text: String): Boolean =
        text.split(WORD_SPLIT)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() }
            .any {
                LATIN.containsMatchIn(it) && it !in VERSION_WORDS && it !in NOISE_WORDS &&
                    it !in TRAILING_NOISE && it !in JOINING_WORDS
            }

    private fun scriptMates(raw: String): List<String> {
        val text = normalize(raw)
        val dash = DASH.find(text) ?: return emptyList()
        val head = searchableTitle(text.substring(0, dash.range.first))
        val tail = searchableTitle(text.substring(dash.range.last + 1))
        if (head.isBlank() || tail.isBlank() || head == tail) return emptyList()
        return if (romajiOf(head) == tail || romajiOf(tail) == head) listOf(head, tail) else emptyList()
    }

    private fun romajiOf(text: String): String {
        val out = StringBuilder()
        var i = 0
        var geminate = false
        var lastVowel: Char? = null
        fun emit(roma: String) {
            var r = roma
            if (geminate) {
                geminate = false
                r = when {
                    r.startsWith("ch") -> "t$r"
                    r.startsWith("sh") -> "s$r"
                    r.startsWith("ts") -> "t$r"
                    else -> "${r[0]}$r"
                }
            }
            out.append(r)
            lastVowel = r.lastOrNull { it in "aeiou" }
        }
        while (i < text.length) {
            var c = text[i]
            if (c in 'ァ'..'ヶ') c = (c.code - 0x60).toChar()
            when (c) {
                'っ' -> { geminate = true; i++ }
                'ー' -> { lastVowel?.let(out::append); i++ }
                'ん' -> {
                    val peek = text.getOrNull(i + 1)?.let { nc ->
                        val fc = if (nc in 'ァ'..'ヶ') (nc.code - 0x60).toChar() else nc
                        KANA_ROMAJI[fc]?.firstOrNull()
                    }
                    emit(if (peek == 'b' || peek == 'm' || peek == 'p') "m" else "n")
                    i++
                }
                else -> {
                    val base = KANA_ROMAJI[c]
                    if (base == null) {
                        out.append(c); lastVowel = null; geminate = false; i++
                    } else {
                        val n1 = text.getOrNull(i + 1)?.let { nc ->
                            if (nc in 'ァ'..'ヶ') (nc.code - 0x60).toChar() else nc
                        }
                        val small = n1?.let { SMALL_Y[it] ?: SMALL_V[it] }
                        if (small != null) {
                            val cons = CONS_OVERRIDES.entries
                                .firstOrNull { base.startsWith(it.key) }?.value
                                ?: base.dropLast(1)
                            val glide = if (cons == "sh" || cons == "ch" || cons == "j") small.removePrefix("y") else small
                            emit(cons + glide)
                            i += 2
                        } else {
                            emit(base); i++
                        }
                    }
                }
            }
        }
        return out.toString()
    }

    private fun artistNames(value: String): Set<List<String>> = foldLatin(normalize(value))
        .split(ARTIST_SEPARATORS)
        .map { name ->
            name.split(WORD_SPLIT)
                .map { it.replace(NON_ALNUM, "") }
                .filter { it.length > 1 }
        }
        .filter { it.isNotEmpty() }
        .toSet()

    private fun sameArtist(a: List<String>, b: List<String>) = runOf(a, b) || runOf(b, a)

    private fun runOf(outer: List<String>, inner: List<String>): Boolean {
        if (inner.isEmpty() || inner.size > outer.size) return false
        return (0..outer.size - inner.size).any { at ->
            outer.subList(at, at + inner.size) == inner
        }
    }

    private fun artistScore(wanted: String, got: String): Int? {
        val want = artistNames(wanted)
        val have = artistNames(got)
        if (want.isEmpty() || have.isEmpty()) return 0
        val shared = want.any { w -> have.any { h -> sameArtist(w, h) } }
        if (!shared) return null
        return if (want == have) ARTIST_EXACT else ARTIST_SHARED
    }

    private fun durationScore(wanted: Int?, got: Int?, allowVideoDrift: Boolean): Int? {
        if (wanted == null || got == null || wanted <= 0 || got <= 0) return 0
        val drift = abs(wanted - got)
        return when {
            drift > DURATION_LIMIT_SEC && allowVideoDrift && drift <= VIDEO_DURATION_LIMIT_SEC -> 0
            drift > DURATION_LIMIT_SEC -> null
            drift <= DURATION_TIGHT_SEC -> DURATION_TIGHT
            else -> DURATION_LOOSE
        }
    }

    private fun albumKey(value: String?): String? {
        var text = normalize(value.orEmpty()).trim()
        if (text.isEmpty()) return null
        repeat(BRACKET_PASSES) { text = BRACKETED.replace(text, " ") }
        val words = text.split(WORD_SPLIT)
            .map { it.replace(NON_ALNUM, "") }
            .filter { it.isNotEmpty() && it !in ALBUM_NOISE_WORDS }
        return words.joinToString("").takeIf { it.isNotEmpty() }
    }

    private fun searchableTitle(title: String, artist: String = ""): String =
        parseTitle(title, artist).let { (it.words + it.versions).joinToString(" ") }

    private fun primaryArtist(artist: String): String {
        val primary = normalize(artist).split(ARTIST_SEPARATORS).firstOrNull()?.trim().orEmpty()
        return primary.takeUnless { it in YOUTUBE_TYPE_LABELS }.orEmpty()
    }

    private val LYRICAL_MARKER = Regex("\\b(?:lyrics?|lyrical|lyric\\s*video)\\b", RegexOption.IGNORE_CASE)
    private val MASHUP_MARKER = Regex("\\b(?:mashups?|medleys?)\\b", RegexOption.IGNORE_CASE)
    private val TITLE_X_JOIN = Regex("\\S\\s+[x×]\\s+\\S", RegexOption.IGNORE_CASE)

    enum class VersionMode { OFFICIAL, LYRICAL, MASHUP }

    fun detectVersionMode(title: String): VersionMode {
        val lower = title.lowercase(Locale.ROOT)
        return when {
            MASHUP_MARKER.containsMatchIn(lower) || TITLE_X_JOIN.containsMatchIn(lower) -> VersionMode.MASHUP
            LYRICAL_MARKER.containsMatchIn(lower) -> VersionMode.LYRICAL
            else -> VersionMode.OFFICIAL
        }
    }

    private fun isUnwantedForMode(candidateTitle: String, sourceTitle: String, mode: VersionMode): Boolean {
        val cand = candidateTitle.lowercase(Locale.ROOT)
        val src = sourceTitle.lowercase(Locale.ROOT)
        val candMode = detectVersionMode(candidateTitle)
        if (candMode != mode) return true
        return UNWANTED_MARKER_PATTERNS.any { pattern ->
            // Mode-specific markers are already validated by candMode == mode above.
            if (mode == VersionMode.LYRICAL && (pattern.pattern == "\\blyrics?\\b" || pattern.pattern == "\\blyrical\\b" || pattern.pattern == "\\blyric\\s*video\\b")) {
                false
            } else if (mode == VersionMode.MASHUP && (pattern.pattern == "\\bmashups?\\b" || pattern.pattern == "\\bmedleys?\\b")) {
                false
            } else {
                pattern.containsMatchIn(cand) && !pattern.containsMatchIn(src)
            }
        }
    }

    fun hasUnwantedVideoMarker(candidateTitle: String, sourceTitle: String): Boolean {
        return isUnwantedForMode(candidateTitle, sourceTitle, detectVersionMode(sourceTitle))
    }

    fun buildSearchQuery(source: MediaMetadata): String =
        buildSearchQueries(source).firstOrNull().orEmpty()

    fun buildSearchQueries(source: MediaMetadata): List<String> {
        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val cleanTitle = searchableTitle(source.title, sourceArtist).ifBlank { source.title.trim() }
        if (cleanTitle.isBlank()) return emptyList()
        val artist = primaryArtist(sourceArtist)
        val mode = detectVersionMode(source.title)
        val suffix = when (mode) {
            VersionMode.LYRICAL -> "lyrical video"
            VersionMode.MASHUP -> "mashup video"
            VersionMode.OFFICIAL -> "official music video"
        }
        val out = mutableListOf<String>()
        if (artist.isNotBlank()) {
            out += "$cleanTitle $artist $suffix"
            out += "$cleanTitle $artist"
        }
        out += if (mode == VersionMode.OFFICIAL) cleanTitle else "$cleanTitle $suffix"
        val latin = romajiOf(cleanTitle).trim()
        val otherScript = latin.takeIf { it.isNotBlank() && it != cleanTitle && it.all { c -> c in LATIN_QUERY_CHARS } }
            ?: scriptMates(source.title).firstOrNull { it.isNotBlank() && it != cleanTitle }
        otherScript?.let { out += it }
        return out.distinct()
    }

    fun buildAudioSearchQueries(source: MediaMetadata): List<String> {
        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val cleanTitle = searchableTitle(source.title, sourceArtist).ifBlank { source.title.trim() }
        if (cleanTitle.isBlank()) return emptyList()
        val artist = primaryArtist(sourceArtist)
        val mode = detectVersionMode(source.title)
        val out = mutableListOf<String>()
        if (artist.isNotBlank()) {
            when (mode) {
                VersionMode.LYRICAL -> out += "$cleanTitle $artist lyrical"
                VersionMode.MASHUP -> out += "$cleanTitle $artist mashup"
                VersionMode.OFFICIAL -> out += "$cleanTitle $artist"
            }
            out += "$cleanTitle $artist audio"
        }
        out += cleanTitle
        return out.distinct()
    }

    fun isAcceptableCounterpart(counterpart: SongItem, source: MediaMetadata): Boolean {
        if (counterpart.musicVideoType == MUSIC_VIDEO_TYPE_ATV) return false
        val mode = detectVersionMode(source.title)
        if (isUnwantedForMode(counterpart.title, source.title, mode)) return false
        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val candArtist = counterpart.artists.joinToString(", ") { it.name }
        val creditedArtist = artistScore(sourceArtist, candArtist)
        val artistInTitle = creditedArtist == null &&
            sourceArtist.isNotBlank() &&
            artistNames(sourceArtist).any { want ->
                artistNames(counterpart.title).any { have -> sameArtist(want, have) }
            }
        if (sourceArtist.isNotBlank() && creditedArtist == null && !artistInTitle) return false
        val wanted = parseTitle(source.title, sourceArtist)
        val got = parseTitle(counterpart.title, candArtist)
        val albumMarks = counterpart.album?.name?.let { parseTitle(it).versions }.orEmpty()
        val effectiveVersions = got.versions + (albumMarks intersect NOVOCAL_TAKES) +
            (albumMarks intersect wanted.versions)
        if (wanted.versions != effectiveVersions) return false
        val counterpartDuration = counterpart.duration
        if (source.duration > 0 && counterpartDuration != null) {
            if (abs(counterpartDuration - source.duration) > 120) return false
        }
        return true
    }

    fun isAcceptableAudioCounterpart(counterpart: SongItem, source: MediaMetadata): Boolean {
        val isAudioType = counterpart.musicVideoType == MUSIC_VIDEO_TYPE_ATV ||
            counterpart.musicVideoType == null
        if (!isAudioType) return false
        val mode = detectVersionMode(source.title)
        if (detectVersionMode(counterpart.title) != mode) return false
        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val candArtist = counterpart.artists.joinToString(", ") { it.name }
        val creditedArtist = artistScore(sourceArtist, candArtist)
        val artistInTitle = creditedArtist == null &&
            sourceArtist.isNotBlank() &&
            artistNames(sourceArtist).any { want ->
                artistNames(counterpart.title).any { have -> sameArtist(want, have) }
            }
        if (sourceArtist.isNotBlank() && creditedArtist == null && !artistInTitle) return false
        val counterpartDuration = counterpart.duration
        if (source.duration > 0 && counterpartDuration != null) {
            if (abs(counterpartDuration - source.duration) > 90) return false
        }
        return true
    }

    fun scoreAudioCandidate(candidate: SongItem, source: MediaMetadata): Int {
        if (candidate.musicVideoType != null && candidate.musicVideoType != MUSIC_VIDEO_TYPE_ATV) {
            return REJECT_SCORE
        }
        val mode = detectVersionMode(source.title)
        if (isUnwantedForMode(candidate.title, source.title, mode)) return REJECT_SCORE

        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val candArtist = candidate.artists.joinToString(", ") { it.name }
        val wanted = parseTitle(source.title, sourceArtist)
        val got = parseTitle(candidate.title, candArtist)
        if (wanted.core.isBlank() || got.core.isBlank()) return REJECT_SCORE

        val isTitleMatch = when {
            wanted.core == got.core -> true
            romajiOf(wanted.core) == romajiOf(got.core) -> true
            isTranslationMatch(wanted, got) -> true
            wanted.core.length <= 3 || got.core.length <= 3 -> false
            else -> {
                val minLen = minOf(wanted.core.length, got.core.length)
                val maxLen = maxOf(wanted.core.length, got.core.length)
                (minLen.toFloat() / maxLen.toFloat()) >= 0.72f &&
                    (wanted.core.contains(got.core) || got.core.contains(wanted.core))
            }
        }
        if (!isTitleMatch) return REJECT_SCORE

        val creditedArtist = artistScore(sourceArtist, candArtist) ?: return REJECT_SCORE
        val duration = durationScore(
            wanted = source.duration.takeIf { it > 0 },
            got = candidate.duration,
            allowVideoDrift = false,
        ) ?: return REJECT_SCORE

        var score = BASE + creditedArtist + duration
        if (candidate.musicVideoType == MUSIC_VIDEO_TYPE_ATV) score += 160
        if (!candidate.album?.name.isNullOrBlank()) score += 45
        return score
    }

    fun scoreCandidate(candidate: SongItem, source: MediaMetadata): Int {
        if (candidate.musicVideoType == MUSIC_VIDEO_TYPE_ATV) return REJECT_SCORE
        val mode = detectVersionMode(source.title)
        if (isUnwantedForMode(candidate.title, source.title, mode)) return REJECT_SCORE

        val sourceArtist = source.artists.joinToString(", ") { it.name }
        val candArtist = candidate.artists.joinToString(", ") { it.name }
        val wanted = parseTitle(source.title, sourceArtist)
        val got = parseTitle(candidate.title, candArtist)
        if (wanted.core.isBlank() || got.core.isBlank()) return REJECT_SCORE

        val isTitleMatch = when {
            wanted.core == got.core -> true
            romajiOf(wanted.core) == romajiOf(got.core) -> true
            isTranslationMatch(wanted, got) -> true
            wanted.core.length <= 3 || got.core.length <= 3 -> false
            else -> {
                val minLen = minOf(wanted.core.length, got.core.length)
                val maxLen = maxOf(wanted.core.length, got.core.length)
                (minLen.toFloat() / maxLen.toFloat()) >= 0.72f &&
                    (wanted.core.contains(got.core) || got.core.contains(wanted.core))
            }
        }
        if (!isTitleMatch) return REJECT_SCORE

        val albumMarks = candidate.album?.name?.let { parseTitle(it).versions }.orEmpty()
        val effectiveVersions = got.versions + (albumMarks intersect NOVOCAL_TAKES) +
            (albumMarks intersect wanted.versions)
        if (wanted.versions != effectiveVersions) return REJECT_SCORE

        val candLower = candidate.title.lowercase(Locale.ROOT)
        val hasOfficialOrFullVideoTag =
            candLower.contains("official music video") ||
                candLower.contains("official video") ||
                candLower.contains("official 4k video") ||
                candLower.contains("full video") ||
                candLower.contains("video song") ||
                candLower.contains("music video") ||
                candLower.contains("m/v")

        val creditedArtist = artistScore(sourceArtist, candArtist)
        val artistInTitle = creditedArtist == null &&
            sourceArtist.isNotBlank() &&
            artistNames(sourceArtist).any { want ->
                val titleWords = artistNames(candidate.title)
                titleWords.any { have -> sameArtist(want, have) }
            }
        val isVerifiedOmv = candidate.musicVideoType == MUSIC_VIDEO_TYPE_OMV

        // Strictly require the singer/artist to match — never accept a random ad or
        // another singer's video just because it is tagged OMV or from a big label.
        if (sourceArtist.isNotBlank() && creditedArtist == null && !artistInTitle) {
            return REJECT_SCORE
        }

        val duration = durationScore(
            wanted = source.duration.takeIf { it > 0 },
            got = candidate.duration,
            allowVideoDrift = creditedArtist != null || artistInTitle || isVerifiedOmv,
        ) ?: return REJECT_SCORE

        val artistPoints = when {
            creditedArtist != null -> creditedArtist
            artistInTitle && (isVerifiedOmv || hasOfficialOrFullVideoTag) -> ARTIST_SHARED / 2
            artistInTitle && source.duration > 0 && candidate.duration != null &&
                abs(source.duration - candidate.duration!!) <= 15 -> CREDITS_DISAGREE
            else -> return REJECT_SCORE
        }

        var score = BASE + artistPoints + duration
        score += when (candidate.musicVideoType) {
            MUSIC_VIDEO_TYPE_OMV -> 150
            MUSIC_VIDEO_TYPE_UGC -> -40
            else -> 0
        }
        when (mode) {
            VersionMode.LYRICAL -> {
                if (LYRICAL_MARKER.containsMatchIn(candLower)) score += 100
            }
            VersionMode.MASHUP -> {
                if (MASHUP_MARKER.containsMatchIn(candLower) || TITLE_X_JOIN.containsMatchIn(candLower)) score += 100
            }
            VersionMode.OFFICIAL -> {
                if (candLower.contains("official music video") ||
                    candLower.contains("official video") ||
                    candLower.contains("official 4k video")
                ) {
                    score += 90
                } else if (hasOfficialOrFullVideoTag) {
                    score += 50
                }
            }
        }
        val wantAlbum = albumKey(source.album?.title)
        val gotAlbum = albumKey(candidate.album?.name)
        if (wantAlbum != null && gotAlbum != null && wantAlbum == gotAlbum) {
            score += ALBUM_EXACT
        }
        if (wanted.context.any { it in got.context }) {
            score += CONTEXT_SHARED
        }
        return score
    }
}
