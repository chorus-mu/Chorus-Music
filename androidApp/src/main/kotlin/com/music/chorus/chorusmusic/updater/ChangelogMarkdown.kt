package pushkar.chorus.music.chorusmusic.updater

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Splits `"Title: description"` style changelog entries into `(title, detail)` so UI cards can
 * render a crisp bold title above a muted description line. Returns `(null, cleanedText)` when
 * no clean leading title separator exists.
 */
fun splitChangelogItem(raw: String): Pair<String?, String> {
    val clean = raw
        .removePrefix("* ")
        .removePrefix("- ")
        .removePrefix("• ")
        .trim()
    val colonIdx = clean.indexOf(':')
    if (colonIdx in 3..54 && colonIdx < clean.lastIndex) {
        val before = clean.substring(0, colonIdx).replace("**", "").trim()
        val after = clean.substring(colonIdx + 1).trim()
        if (before.isNotEmpty() && after.isNotEmpty() && !before.contains("://")) {
            return before to after
        }
    }
    return null to clean
}

/**
 * Parses markdown release notes into an optional intro description and structured [ChangelogSection] list.
 */
fun parseMarkdownToSections(markdown: String): Pair<String?, List<ChangelogSection>> {
    val lines = markdown.replace("\r\n", "\n").lines()
    val introLines = mutableListOf<String>()
    val sections = mutableListOf<ChangelogSection>()
    var currentTitle: String? = null
    val currentItems = mutableListOf<String>()

    fun flushSection() {
        val title = currentTitle ?: return
        if (currentItems.isNotEmpty()) {
            sections.add(ChangelogSection(title, currentItems.toList()))
        }
        currentItems.clear()
        currentTitle = null
    }

    for (raw in lines) {
        val line = raw.trim()
        if (line.isEmpty()) continue
        when {
            line.startsWith("### ") || line.startsWith("## ") || line.startsWith("# ") -> {
                flushSection()
                currentTitle = line.trimStart('#').trim()
            }
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                val item = line.drop(2).trim()
                if (item.isNotEmpty()) {
                    if (currentTitle == null) currentTitle = "Highlights"
                    currentItems.add(item)
                }
            }
            else -> {
                if (currentTitle == null) introLines.add(line)
                else currentItems.add(line)
            }
        }
    }
    flushSection()
    val intro = introLines.joinToString("\n").trim().takeIf { it.isNotEmpty() }
    return intro to sections
}

/**
 * Renders lightweight inline markdown (`**bold**`, `` `code` ``) into an [AnnotatedString].
 */
fun parseSimpleMarkdown(text: String, accentColor: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium,
                            color = accentColor,
                        ),
                    ) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}
