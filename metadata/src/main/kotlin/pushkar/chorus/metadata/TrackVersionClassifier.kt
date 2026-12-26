package pushkar.chorus.metadata

/**
 * Pure Kotlin/JVM track version classifier (mirrors Echo's native metadata classifier
 * without requiring Rust/NDK cross-compilation). Safe for future KMP sharing in :shared.
 */
enum class TrackVersionType {
    ORIGINAL,
    REMIX,
    LIVE,
    ACOUSTIC,
    REMASTER,
    INSTRUMENTAL,
    COVER,
    EDIT,
    EXTENDED,
    RADIO_EDIT,
    SLOWED,
    SPED_UP,
    OTHER_VERSION,
}

object TrackVersionClassifier {
    private val rules: List<Pair<Regex, TrackVersionType>> = listOf(
        Regex("""\b(slowed|reverb\s*\+\s*slowed|slowed\s*(?:and|\+|&)\s*reverb)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.SLOWED,
        Regex("""\b(sped\s*up|speed\s*up|nightcore)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.SPED_UP,
        Regex("""\b(radio\s*edit)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.RADIO_EDIT,
        Regex("""\b(extended\s*(?:mix|version|edit)?)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.EXTENDED,
        Regex("""\b(instrumental|karaoke)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.INSTRUMENTAL,
        Regex("""\b(acoustic|unplugged)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.ACOUSTIC,
        Regex("""\b(remaster(?:ed)?)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.REMASTER,
        Regex("""\b(remix(?:ed)?|bootleg|flip)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.REMIX,
        Regex("""\b(live(?:\s+(?:at|in|from|version))?)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.LIVE,
        Regex("""\b(cover)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.COVER,
        Regex("""\b(edit|vip)\b""", RegexOption.IGNORE_CASE) to TrackVersionType.EDIT,
    )

    private val parentheticalRegex = Regex("""[\(\[]([^\)\]]+)[\)\]]""")

    fun classify(title: String): TrackVersionType {
        val annotations = parentheticalRegex.findAll(title)
            .map { it.groupValues[1] }
            .toList()
        if (annotations.isEmpty()) return TrackVersionType.ORIGINAL

        for (annotation in annotations) {
            for ((regex, type) in rules) {
                if (regex.containsMatchIn(annotation)) return type
            }
        }
        return TrackVersionType.OTHER_VERSION
    }
}
