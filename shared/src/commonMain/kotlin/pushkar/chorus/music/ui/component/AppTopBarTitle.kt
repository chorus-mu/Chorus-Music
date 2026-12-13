package pushkar.chorus.music.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun appTopBarTitleStyle(): TextStyle = MaterialTheme.typography.displayLarge.copy(
    fontWeight = FontWeight.W800,
    fontSize = 34.sp,
    letterSpacing = (-0.5).sp,
)

@Composable
fun AppTopBarTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = appTopBarTitleStyle(),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
