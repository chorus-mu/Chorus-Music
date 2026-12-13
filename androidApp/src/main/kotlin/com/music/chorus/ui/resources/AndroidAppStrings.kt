package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

object AndroidAppStrings : AppStrings {
    @Composable
    override fun string(resource: StringResource, vararg formatArgs: Any): String {
        val id = SharedResourceIds.string(resource.key)
        return if (formatArgs.isEmpty()) stringResource(id) else stringResource(id, *formatArgs)
    }

    @Composable
    override fun pluralString(resource: PluralStringResource, quantity: Int, vararg formatArgs: Any): String {
        val id = SharedResourceIds.plural(resource.key)
        return if (formatArgs.isEmpty()) pluralStringResource(id, quantity) else pluralStringResource(id, quantity, *formatArgs)
    }
}
