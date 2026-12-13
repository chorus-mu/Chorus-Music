package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import java.util.Locale
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

object ComposeAppStrings : AppStrings {
    @Composable
    override fun string(resource: StringResource, vararg formatArgs: Any): String =
        formatAndroidStyle(stringResource(resource), formatArgs)

    @Composable
    override fun pluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String =
        formatAndroidStyle(pluralStringResource(resource, quantity), formatArgs)
}

internal fun formatAndroidStyle(template: String, formatArgs: Array<out Any>, locale: Locale = Locale.getDefault()): String =
    if (formatArgs.isEmpty()) template else String.format(locale, template, *formatArgs)
