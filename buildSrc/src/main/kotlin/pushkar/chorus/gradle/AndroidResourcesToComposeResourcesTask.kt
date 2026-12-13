package pushkar.chorus.gradle

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileTree
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

@CacheableTask
abstract class AndroidResourcesToComposeResourcesTask : DefaultTask() {

    @get:Internal
    abstract val androidResDirectories: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val inputFiles: FileTree
        get() = androidResDirectories.asFileTree.matching {
            include("values*/*.xml")
            include("drawable*/*")
        }

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun convert() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        output.mkdirs()
        val resDirectories = androidResDirectories.files.toList()

        val merged = AndroidStrings.readResDirectories(resDirectories)
        val written = sortedMapOf<String, String>()
        merged.forEach { (androidDirectory, strings) ->
            val target = AndroidStrings.composeDirectoryName(androidDirectory) ?: return@forEach
            if (strings.isEmpty()) return@forEach
            written[target]?.let { error("$androidDirectory and $it both map to $target") }
            written[target] = androidDirectory
            File(output, "$target/strings.xml").apply {
                parentFile.mkdirs()
                writeText(AndroidStrings.composeXml(strings), Charsets.UTF_8)
            }
        }
        require("values" in written) { "No default values/ strings found" }

        val colors = AndroidDrawables.readColors(resDirectories.map { File(it, "values") })
        val drawables = AndroidDrawables.convertAll(resDirectories, colors, output)

        logger.info("Converted ${written.size} values directories and ${drawables.written} drawables")
        drawables.skipped.forEach { logger.info("Skipped drawable: $it") }
    }
}
