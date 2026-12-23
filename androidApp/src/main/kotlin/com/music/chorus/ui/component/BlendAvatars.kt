package pushkar.chorus.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import pushkar.chorus.music.blend.BlendMember
import com.music.chorus.sync.AvatarSync
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun BlendMemberAvatar(
    member: BlendMember,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val resolvedUrl = remember(member.avatar) { AvatarSync.resolveAvatarUrl(member.avatar) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isNothing) tokens.surface2 else colors.primaryContainer)
            .border(1.5.dp, if (isNothing) tokens.canvas else colors.surface, CircleShape),
    ) {
        if (!resolvedUrl.isNullOrBlank()) {
            AsyncImage(
                model = resolvedUrl,
                contentDescription = member.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = member.displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isNothing) tokens.accentRed else colors.onPrimaryContainer,
            )
        }
    }
}

@Composable
fun BlendAvatarStack(
    members: List<BlendMember>,
    maxVisible: Int = 3,
    avatarSize: Dp = 24.dp,
    onOverflowClick: (() -> Unit)? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val visible = members.take(maxVisible)
    val overflow = (members.size - maxVisible).coerceAtLeast(0)
    val overlapStep = avatarSize * 0.65f
    val totalCount = visible.size + if (overflow > 0) 1 else 0
    val boxWidth = if (totalCount == 0) 0.dp else avatarSize + overlapStep * (totalCount - 1)

    Box(
        modifier = Modifier
            .width(boxWidth)
            .height(avatarSize)
            .then(if (onOverflowClick != null) Modifier.clickable(onClick = onOverflowClick) else Modifier),
    ) {
        visible.forEachIndexed { idx, member ->
            BlendMemberAvatar(
                member = member,
                size = avatarSize,
                modifier = Modifier.offset(x = overlapStep * idx),
            )
        }
        if (overflow > 0) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset(x = overlapStep * visible.size)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .background(if (isNothing) tokens.surface2 else colors.secondaryContainer)
                    .border(1.5.dp, if (isNothing) tokens.canvas else colors.surface, CircleShape),
            ) {
                Text(
                    text = "+$overflow",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isNothing) tokens.textPrimary else colors.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
fun BlendClusterArtwork(
    members: List<BlendMember>,
    size: Dp = 52.dp,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val count = members.size.coerceIn(1, 4)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
    ) {
        when (count) {
            1 -> {
                val m0 = members.firstOrNull()
                if (m0 != null) BlendMemberAvatar(m0, size = size * 0.56f)
                else Box(Modifier.size(size * 0.54f).clip(CircleShape).background(if (isNothing) tokens.accentRed else colors.primary))
            }
            2 -> {
                BlendMemberAvatar(members[0], size = size * 0.5f, modifier = Modifier.align(Alignment.CenterStart).padding(start = 5.dp))
                BlendMemberAvatar(members[1], size = size * 0.5f, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 5.dp))
            }
            3 -> {
                BlendMemberAvatar(members[0], size = size * 0.44f, modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
                BlendMemberAvatar(members[1], size = size * 0.44f, modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp))
                BlendMemberAvatar(members[2], size = size * 0.44f, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp))
            }
            else -> {
                BlendMemberAvatar(members[0], size = size * 0.43f, modifier = Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 4.dp))
                BlendMemberAvatar(members[1], size = size * 0.43f, modifier = Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 4.dp))
                BlendMemberAvatar(members[2], size = size * 0.43f, modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = 4.dp))
                BlendMemberAvatar(members[3], size = size * 0.43f, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 4.dp))
            }
        }
    }
}
