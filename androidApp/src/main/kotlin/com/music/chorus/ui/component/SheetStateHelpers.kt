package pushkar.chorus.music.ui.component

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberExpandedSheetState(
    confirmValueChange: (SheetValue) -> Boolean = { true },
): SheetState {
    val state = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        confirmValueChange = confirmValueChange,
    )
    LaunchedEffect(Unit) {
        if (!state.isVisible) {
            state.show()
        }
    }
    return state
}
