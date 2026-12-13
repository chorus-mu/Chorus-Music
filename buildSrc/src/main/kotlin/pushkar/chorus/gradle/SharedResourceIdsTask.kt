package pushkar.chorus.gradle

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileTree
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

@CacheableTask
abstract class SharedResourceIdsTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sharedSources: ConfigurableFileCollection

    @get:Internal
    abstract val androidResDirectories: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val resourceFiles: FileTree
        get() = androidResDirectories.asFileTree.matching {
            include("values/*.xml")
            include("drawable*/*")
        }

    @get:Input
    abstract val rPackage: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val used = SharedResourceUsage.usedKeys(sharedSources.asFileTree.matching { include("**/*.kt") }.files)
        val resDirectories = androidResDirectories.files.toList()
        val defaults = AndroidStrings.readResDirectories(resDirectories)["values"].orEmpty()
        val drawables = SharedResourceUsage.androidDrawableNames(resDirectories)
        val source = SharedResourceUsage.renderAndroidIds(rPackage.get(), used, defaults, drawables)
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        File(output, "pushkar/chorus/music/ui/resources/SharedResourceIds.kt").apply {
            parentFile.mkdirs()
            writeText(source, Charsets.UTF_8)
        }
        logger.info("SharedResourceIds: ${used.strings.size} strings, ${used.plurals.size} plurals, ${used.drawables.size} drawables")
    }
}

@CacheableTask
abstract class SharedDrawableKeysTask : DefaultTask() {

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sharedSources: ConfigurableFileCollection

    @get:Input
    abstract val resPackage: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val used = SharedResourceUsage.usedKeys(sharedSources.asFileTree.matching { include("**/*.kt") }.files)
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        File(output, "pushkar/chorus/music/ui/resources/SharedDrawableKeys.kt").apply {
            parentFile.mkdirs()
            writeText(SharedResourceUsage.renderDrawableKeys(resPackage.get(), used.drawables), Charsets.UTF_8)
        }
    }
}

object SharedResourceUsage {

    data class UsedKeys(val strings: Set<String>, val plurals: Set<String>, val drawables: Set<String>)

    private val usage = Regex("""\bRes\s*\.\s*(string|plurals|drawable)\s*\.\s*([A-Za-z_][A-Za-z0-9_]*)""")

    fun usedKeys(files: Collection<File>): UsedKeys {
        val strings = sortedSetOf<String>()
        val plurals = sortedSetOf<String>()
        val drawables = sortedSetOf<String>()
        files.sortedBy { it.path }.forEach { file ->
            usage.findAll(file.readText()).forEach { match ->
                when (match.groupValues[1]) {
                    "string" -> strings += match.groupValues[2]
                    "plurals" -> plurals += match.groupValues[2]
                    else -> drawables += match.groupValues[2]
                }
            }
        }
        return UsedKeys(strings, plurals, drawables)
    }

    fun androidDrawableNames(resDirectories: List<File>): Set<String> =
        resDirectories.filter { it.isDirectory }
            .flatMap { res -> res.listFiles { f -> f.isDirectory && (f.name == "drawable" || f.name.startsWith("drawable-")) }.orEmpty().toList() }
            .flatMap { it.listFiles { f -> f.isFile }.orEmpty().toList() }
            .map { it.name.substringBefore('.') }
            .toSortedSet()

    fun renderAndroidIds(
        rPackage: String,
        used: UsedKeys,
        defaults: Map<String, AndroidStringValue>,
        drawables: Set<String>,
    ): String {
        used.strings.forEach { key ->
            require(defaults[key] is AndroidStringValue.Text) { "Shared code uses Res.string.$key but values/ has no <string name=\"$key\">" }
        }
        used.plurals.forEach { key ->
            require(defaults[key] is AndroidStringValue.Plural) { "Shared code uses Res.plurals.$key but values/ has no <plurals name=\"$key\">" }
        }
        used.drawables.forEach { key ->
            require(key in drawables) { "Shared code uses Res.drawable.$key but androidApp has no drawable '$key'" }
        }
        return buildString {
            append("package pushkar.chorus.music.ui.resources\n\n")
            append("import $rPackage.R\n\n")
            append("internal object SharedResourceIds {\n")
            append(lookup("string", "string", used.strings))
            append("\n")
            append(lookup("plural", "plurals", used.plurals))
            append("\n")
            append(lookup("drawable", "drawable", used.drawables))
            append("}\n")
        }
    }

    fun renderDrawableKeys(resPackage: String, drawables: Set<String>): String = buildString {
        append("package pushkar.chorus.music.ui.resources\n\n")
        append("import org.jetbrains.compose.resources.DrawableResource\n")
        append("import $resPackage.Res\n")
        drawables.forEach { append("import $resPackage.").append(it).append("\n") }
        append("\nobject SharedDrawableKeys {\n")
        append("    fun key(resource: DrawableResource): String = when (resource) {\n")
        drawables.forEach { append("        Res.drawable.").append(it).append(" -> \"").append(it).append("\"\n") }
        append("        else -> error(\"Drawable is not registered for Android: \$resource\")\n")
        append("    }\n")
        append("}\n")
    }

    private fun lookup(function: String, type: String, keys: Set<String>): String = buildString {
        append("    fun $function(key: String): Int = when (key) {\n")
        keys.forEach { append("        \"").append(it).append("\" -> R.").append(type).append(".").append(it).append("\n") }
        append("        else -> error(\"No Android $type resource for shared key '\$key'\")\n")
        append("    }\n")
    }
}
