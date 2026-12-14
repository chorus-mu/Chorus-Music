package pushkar.chorus.gradle

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

object AndroidDrawables {

    private val densities = setOf("ldpi", "mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")
    private val rasterExtensions = setOf("png", "jpg", "jpeg", "webp")
    private val apiLevelRegex = Regex("v\\d+")
    private val frameworkColors = mapOf(
        "white" to "#FFFFFFFF",
        "black" to "#FF000000",
        "transparent" to "#00000000",
    )
    private val colorAttribute = Regex("""(android:(?:fillColor|strokeColor|color|startColor|centerColor|endColor))="([^"]*)"""")
    private val leftoverReference = Regex("""(android:[A-Za-z]+)="[@?][^"]*"""")
    private val ignoredByCompose = setOf("android:tint", "android:tintMode")

    fun composeDirectoryName(androidDirectoryName: String): String? {
        if (androidDirectoryName == "drawable") return "drawable"
        require(androidDirectoryName.startsWith("drawable-")) { "Not a drawable directory: $androidDirectoryName" }
        val qualifiers = androidDirectoryName.removePrefix("drawable-").split('-')
        if (qualifiers.any { it.matches(apiLevelRegex) }) return null
        val mapped = qualifiers.mapNotNull { q ->
            when (q) {
                "night" -> "dark"
                "nodpi" -> null
                in densities -> q
                else -> error("Unsupported qualifier '$q' in $androidDirectoryName")
            }
        }
        return if (mapped.isEmpty()) "drawable" else "drawable-" + mapped.joinToString("-")
    }

    fun readColors(valuesDirectories: List<File>): Map<String, String> {
        val raw = linkedMapOf<String, String>()
        valuesDirectories.filter { it.isDirectory }.forEach { directory ->
            directory.listFiles { file -> file.isFile && file.extension == "xml" }.orEmpty().sortedBy { it.name }.forEach { file ->
                val factory = DocumentBuilderFactory.newInstance()
                val root = factory.newDocumentBuilder().parse(file).documentElement
                var child = root.firstChild
                while (child != null) {
                    if (child is Element && child.tagName == "color") {
                        val name = child.getAttribute("name")
                        require(name !in raw) { "Duplicate color '$name'" }
                        raw[name] = child.textContent.trim()
                    }
                    child = child.nextSibling
                }
            }
        }
        val resolved = linkedMapOf<String, String>()
        fun resolve(name: String, seen: Set<String>): String {
            resolved[name]?.let { return it }
            require(name !in seen) { "Color reference loop at '$name'" }
            val value = raw[name] ?: error("Unknown color '@color/$name'")
            val result = resolveValue(value, "@color/$name") { resolve(it, seen + name) }
            resolved[name] = result
            return result
        }
        raw.keys.forEach { resolve(it, emptySet()) }
        return resolved
    }

    private fun resolveValue(value: String, where: String, color: (String) -> String): String = when {
        value.startsWith("#") -> value
        value.startsWith("@android:color/") ->
            frameworkColors[value.removePrefix("@android:color/")] ?: error("$where: unsupported framework color $value")
        value.startsWith("@color/") -> color(value.removePrefix("@color/"))
        else -> error("$where: unsupported color value '$value'")
    }

    fun convertVector(text: String, where: String, colors: Map<String, String>): String {
        val converted = colorAttribute.replace(text) { match ->
            val value = match.groupValues[2]
            val resolved = resolveValue(value, "$where ${match.groupValues[1]}") { colors[it] ?: error("$where: unknown color '@color/$it'") }
            "${match.groupValues[1]}=\"$resolved\""
        }
        leftoverReference.findAll(converted).forEach { match ->
            require(match.groupValues[1] in ignoredByCompose) { "$where: unsupported reference in ${match.value}" }
        }
        return converted
    }

    fun rootTag(text: String): String =
        Regex("""<(?![?!])([A-Za-z][A-Za-z0-9_:-]*)""").find(text)?.groupValues?.get(1) ?: ""

    data class Result(val written: Int, val skipped: List<String>)

    fun convertAll(resDirectories: List<File>, colors: Map<String, String>, output: File): Result {
        val targets = sortedMapOf<String, String>()
        val skipped = ArrayList<String>()
        var written = 0
        resDirectories.filter { it.isDirectory }.forEach { res ->
            res.listFiles { file -> file.isDirectory && (file.name == "drawable" || file.name.startsWith("drawable-")) }
                .orEmpty()
                .sortedBy { it.name }
                .forEach { directory ->
                    val target = composeDirectoryName(directory.name)
                    if (target == null) {
                        skipped += "${directory.name}/ (API level)"
                        return@forEach
                    }
                    directory.listFiles { file -> file.isFile }.orEmpty().sortedBy { it.name }.forEach { file ->
                        val where = "${directory.name}/${file.name}"
                        val extension = file.extension.lowercase()
                        val outFile = File(output, "$target/${file.name}")
                        when {
                            file.name.endsWith(".9.png") -> skipped += "$where (nine-patch)"
                            extension in rasterExtensions -> {
                                claim(targets, "$target/${file.nameWithoutExtension}", where)
                                outFile.parentFile.mkdirs()
                                file.copyTo(outFile, overwrite = true)
                                written++
                            }
                            extension == "xml" -> {
                                val text = file.readText(Charsets.UTF_8)
                                if (rootTag(text) == "vector") {
                                    claim(targets, "$target/${file.nameWithoutExtension}", where)
                                    outFile.parentFile.mkdirs()
                                    val normalized = text.replace(
                                        Regex("""(android:(?:width|height)\s*=\s*")([0-9.]+)dip(")"""),
                                        "$1$2dp$3",
                                    )
                                    outFile.writeText(convertVector(normalized, where, colors), Charsets.UTF_8)
                                    written++
                                } else {
                                    skipped += "$where (<${rootTag(text)}>)"
                                }
                            }
                            else -> error("$where: unsupported drawable file")
                        }
                    }
                }
        }
        return Result(written, skipped)
    }

    private fun claim(targets: MutableMap<String, String>, key: String, where: String) {
        targets[key]?.let { error("$where and $it both map to $key") }
        targets[key] = where
    }
}
