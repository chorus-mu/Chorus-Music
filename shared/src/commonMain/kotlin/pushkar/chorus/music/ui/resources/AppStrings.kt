package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

interface AppStrings {
    @Composable
    fun string(resource: StringResource, vararg formatArgs: Any): String

    @Composable
    fun pluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { error("LocalAppStrings is not provided") }

@Composable
fun appString(resource: StringResource, vararg formatArgs: Any): String =
    LocalAppStrings.current.string(resource, *formatArgs)

@Composable
fun appPluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
    LocalAppStrings.current.pluralString(resource, quantity, *formatArgs)
