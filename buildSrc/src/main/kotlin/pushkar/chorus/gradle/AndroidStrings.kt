package pushkar.chorus.gradle

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

sealed interface AndroidStringValue {
    data class Text(val value: String) : AndroidStringValue
    data class Plural(val items: Map<String, String>) : AndroidStringValue
}

object AndroidStrings {

    private val pluralQuantities = setOf("zero", "one", "two", "few", "many", "other")
    private val skippedElements = setOf(
        "color", "dimen", "style", "integer", "bool", "declare-styleable", "attr",
        "drawable", "fraction", "id", "integer-array", "array", "public", "eat-comment", "skip",
    )
    private val legacyLanguages = mapOf("iw" to "he", "in" to "id", "ji" to "yi")
    private val languageRegex = Regex("[a-z]{2,3}")
    private val regionRegex = Regex("r[A-Z]{2}")
    private val apiLevelRegex = Regex("v\\d+")

    fun composeDirectoryName(androidDirectoryName: String): String? {
        if (androidDirectoryName == "values") return "values"
        require(androidDirectoryName.startsWith("values-")) { "Not a values directory: $androidDirectoryName" }
        val qualifiers = androidDirectoryName.removePrefix("values-").split('-')
        if (qualifiers.any { it.matches(apiLevelRegex) }) return null
        if (qualifiers == listOf("night")) return "values-dark"
        val first = qualifiers.first()
        if (first.startsWith("b+")) {
            require(qualifiers.size == 1) { "Unsupported qualifiers in $androidDirectoryName" }
            val parts = first.removePrefix("b+").split('+')
            val language = parts.first()
            require(language.matches(languageRegex)) { "Unsupported language in $androidDirectoryName" }
            val region = parts.drop(1).firstOrNull { it.matches(Regex("[A-Z]{2}")) }
            val rest = parts.drop(1).filterNot { it == region || it.matches(Regex("[A-Z][a-z]{3}")) }
            require(rest.isEmpty()) { "Unsupported qualifiers in $androidDirectoryName" }
            return "values-" + (legacyLanguages[language] ?: language) + (region?.let { "-r$it" } ?: "")
        }
        require(first.matches(languageRegex)) { "Unsupported qualifier '$first' in $androidDirectoryName" }
        require(qualifiers.size <= 2) { "Unsupported qualifiers in $androidDirectoryName" }
        val region = qualifiers.getOrNull(1)
        if (region != null) require(region.matches(regionRegex)) { "Unsupported region '$region' in $androidDirectoryName" }
        return "values-" + (legacyLanguages[first] ?: first) + (region?.let { "-$it" } ?: "")
    }

    fun readResDirectories(resDirectories: List<File>): Map<String, Map<String, AndroidStringValue>> {
        val result = sortedMapOf<String, MutableMap<String, AndroidStringValue>>()
        resDirectories.filter { it.isDirectory }.forEach { res ->
            res.listFiles { file -> file.isDirectory && (file.name == "values" || file.name.startsWith("values-")) }
                .orEmpty()
                .sortedBy { it.name }
                .forEach { directory ->
                    val target = result.getOrPut(directory.name) { sortedMapOf() }
                    readDirectory(directory).forEach { (name, value) ->
                        require(name !in target) { "Duplicate string '$name' in ${directory.name}" }
                        target[name] = value
                    }
                }
        }
        return result
    }

    fun readDirectory(directory: File): Map<String, AndroidStringValue> {
        val result = sortedMapOf<String, AndroidStringValue>()
        directory.listFiles { file -> file.isFile && file.extension == "xml" }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                readFile(file).forEach { (name, value) ->
                    require(name !in result) { "Duplicate string '$name' in ${directory.name}" }
                    result[name] = value
                }
            }
        return result
    }

    fun readFile(file: File): Map<String, AndroidStringValue> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isCoalescing = false
        val document = factory.newDocumentBuilder().parse(file)
        val root = document.documentElement
        require(root.tagName == "resources") { "${file.path}: root is not <resources>" }
        val result = linkedMapOf<String, AndroidStringValue>()
        root.childElements().forEach { element ->
            val where = "${file.parentFile.name}/${file.name}"
            when (element.tagName) {
                "string" -> {
                    val name = element.requireName(where)
                    result[name] = AndroidStringValue.Text(compile(element.plainText(where), "$where:$name"))
                }
                "plurals" -> {
                    val name = element.requireName(where)
                    val items = linkedMapOf<String, String>()
                    element.childElements().forEach { item ->
                        require(item.tagName == "item") { "$where:$name has <${item.tagName}>" }
                        val quantity = item.getAttribute("quantity")
                        require(quantity in pluralQuantities) { "$where:$name has quantity '$quantity'" }
                        items[quantity] = compile(item.plainText(where), "$where:$name:$quantity")
                    }
                    result[name] = AndroidStringValue.Plural(items)
                }
                "string-array" -> error("$where: <string-array> is not supported yet")
                "item" -> require(element.getAttribute("type") !in setOf("string", "plurals")) {
                    "$where: <item type=\"${element.getAttribute("type")}\"> is not supported"
                }
                in skippedElements -> Unit
                else -> error("$where: unknown element <${element.tagName}>")
            }
        }
        return result
    }

    fun compile(raw: String, where: String): String {
        val trimmed = raw.trim { it in androidSpaces }
        if (trimmed.startsWith("@") || trimmed.startsWith("?")) error("$where: references are not supported: $trimmed")
        val chars = StringBuilder()
        val trimmable = ArrayList<Boolean>()
        fun add(c: Char, canTrim: Boolean = false) {
            chars.append(c)
            trimmable.add(canTrim)
        }
        var quoted = false
        var lastWasSpace = false
        var hasQuote = false
        var lastQuoteIndex = -1
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\\' -> {
                    require(i + 1 < raw.length) { "$where: trailing backslash" }
                    val next = raw[i + 1]
                    when (next) {
                        'n' -> add('\n')
                        't' -> add('\t')
                        'u' -> {
                            val hex = raw.substring(i + 2, minOf(i + 6, raw.length))
                            require(hex.length == 4 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
                                "$where: bad unicode escape"
                            }
                            add(hex.toInt(16).toChar())
                            i += 4
                        }
                        else -> add(next)
                    }
                    i += 2
                    lastWasSpace = false
                    continue
                }
                c == '"' -> {
                    quoted = !quoted
                    hasQuote = true
                    lastQuoteIndex = i
                }
                !quoted && c in androidSpaces -> {
                    if (!lastWasSpace) add(' ', canTrim = true)
                    lastWasSpace = true
                    i++
                    continue
                }
                else -> add(c)
            }
            lastWasSpace = false
            i++
        }
        val firstSignificant = raw.indexOfFirst { it !in androidSpaces }
        val lastSignificant = raw.indexOfLast { it !in androidSpaces }
        val trimStart = !hasQuote || (firstSignificant >= 0 && raw[firstSignificant] == '"')
        val trimEnd = !hasQuote || (lastSignificant >= 0 && lastSignificant == lastQuoteIndex)
        var start = 0
        var end = chars.length
        if (trimStart) while (start < end && trimmable[start]) start++
        if (trimEnd) while (end > start && trimmable[end - 1]) end--
        return chars.substring(start, end)
    }

    fun composeXml(strings: Map<String, AndroidStringValue>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
        strings.toSortedMap().forEach { (name, value) ->
            when (value) {
                is AndroidStringValue.Text ->
                    append("    <string name=\"").append(name).append("\">").append(composeText(value.value)).append("</string>\n")
                is AndroidStringValue.Plural -> {
                    append("    <plurals name=\"").append(name).append("\">\n")
                    value.items.forEach { (quantity, text) ->
                        append("        <item quantity=\"").append(quantity).append("\">").append(composeText(text)).append("</item>\n")
                    }
                    append("    </plurals>\n")
                }
            }
        }
        append("</resources>\n")
    }

    fun composeText(value: String): String = buildString {
        value.forEach { c ->
            when (c) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\t' -> append("\\t")
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '\r' -> append("&#13;")
                else -> append(c)
            }
        }
    }

    private val androidSpaces = setOf(' ', '\t', '\n', '\r', '\u000B', '\u000C')

    private fun Element.requireName(where: String): String =
        getAttribute("name").also { require(it.isNotEmpty()) { "$where: element without name" } }

    private fun Element.plainText(where: String): String {
        val text = StringBuilder()
        var child = firstChild
        while (child != null) {
            when (child.nodeType) {
                Node.TEXT_NODE -> text.append(child.nodeValue)
                Node.COMMENT_NODE -> Unit
                Node.CDATA_SECTION_NODE -> error("$where: CDATA in '${getAttribute("name")}' is not supported")
                Node.ELEMENT_NODE -> error("$where: markup <${child.nodeName}> in '${getAttribute("name")}' is not supported")
                Node.ENTITY_REFERENCE_NODE -> error("$where: entity reference in '${getAttribute("name")}' is not supported")
                else -> error("$where: unexpected node in '${getAttribute("name")}'")
            }
            child = child.nextSibling
        }
        return text.toString()
    }

    private fun Element.childElements(): List<Element> {
        val list = ArrayList<Element>()
        var child = firstChild
        while (child != null) {
            if (child is Element) list.add(child)
            child = child.nextSibling
        }
        return list
    }
}
