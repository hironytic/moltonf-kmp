package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hironytic.moltonfkmp.story.CharacterMap
import com.hironytic.moltonfkmp.story.Story
import com.hironytic.moltonfkmp.story.Talk
import com.hironytic.moltonfkmp.story.TalkMap
import com.hironytic.moltonfkmp.story.TalkType
import com.hironytic.moltonfkmp.story.TalkWithDay
import com.hironytic.moltonfkmp.story.resolveAvatarFaceIcon
import com.hironytic.moltonfkmp.story.resolveGraveIcon
import com.hironytic.moltonfkmp.story.timeString
import com.hironytic.moltonfkmp.ui.theme.MoltonfColors

private fun talkTypeContainerColor(talkType: TalkType) = when (talkType) {
    TalkType.PUBLIC -> MoltonfColors.talkPublic
    TalkType.WOLF -> MoltonfColors.talkWolf
    TalkType.PRIVATE -> MoltonfColors.talkPrivate
    TalkType.GRAVE -> MoltonfColors.talkGrave
}

private fun talkTypeLinkColor(talkType: TalkType) = when (talkType) {
    TalkType.PUBLIC -> MoltonfColors.talkLinkPublic
    TalkType.WOLF -> MoltonfColors.talkLinkWolf
    TalkType.PRIVATE -> MoltonfColors.talkLinkPrivate
    TalkType.GRAVE -> MoltonfColors.talkLinkGrave
}

private fun talkTypeHighlightColors(talkType: TalkType) = when (talkType) {
    TalkType.PUBLIC -> MoltonfColors.messageHighlightPublic
    TalkType.WOLF -> MoltonfColors.messageHighlightWolf
    TalkType.PRIVATE -> MoltonfColors.messageHighlightPrivate
    TalkType.GRAVE -> MoltonfColors.messageHighlightGrave
}

/**
 * Renders a single [Talk] (or an [com.hironytic.moltonfkmp.story.Assault] event disguised as a
 * wolf talk by the caller) as a chat-like item, with talk-mention links tappable via [onLinkClick].
 */
@Composable
fun TalkView(
    talk: Talk,
    day: Int,
    story: Story,
    characterMap: CharacterMap,
    talkMap: TalkMap,
    isTalkVisible: (TalkWithDay) -> Boolean,
    onLinkClick: (linkKey: String, targets: List<TalkWithDay>) -> Unit,
    modifier: Modifier = Modifier,
    isBookmarked: Boolean = false,
    onBookmarkClick: (() -> Unit)? = null,
    onIconClick: (() -> Unit)? = null,
) {
    val avatar = characterMap[talk.avatarId]?.avatar
    val faceIcon = if (talk.talkType == TalkType.GRAVE) {
        resolveGraveIcon(story)
    } else {
        talk.avatarId.let { resolveAvatarFaceIcon(story, it) }
    }
    val lines = talk.messageLines.map { line -> parseMessageSegments(line, day, talkMap, isTalkVisible) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (talk.talkNo != null) {
                Text("${talk.talkNo}.", color = MoltonfColors.talkTime, style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(4.dp))
            }
            Text(avatar?.fullName ?: talk.xname, color = MoltonfColors.avatarName, style = MaterialTheme.typography.labelMedium)
            val speechCount = talkMap.getSpeechCount(day, talk.elementId)
            if (speechCount != null) {
                Spacer(Modifier.width(4.dp))
                Text("($speechCount)", color = MoltonfColors.talkTime, style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.width(4.dp))
            Text(timeString(day, talk.time), color = MoltonfColors.talkTime, style = MaterialTheme.typography.labelSmall)
            if (onBookmarkClick != null) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (isBookmarked) "★" else "☆",
                    color = if (isBookmarked) MaterialTheme.colorScheme.primary else MoltonfColors.talkTime,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.clickable(onClick = onBookmarkClick).padding(horizontal = 8.dp),
                )
            }
        }
        Row(modifier = Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Top) {
            FaceIconImage(
                icon = faceIcon,
                contentDescription = avatar?.shortName,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .then(if (onIconClick != null) Modifier.clickable(onClick = onIconClick) else Modifier),
            )
            Spacer(Modifier.width(8.dp))
            TalkMessageText(
                lines = lines,
                onLinkClick = { linkKey, segment -> onLinkClick(linkKey, segment.talks) },
                color = MoltonfColors.onTalk,
                linkColor = talkTypeLinkColor(talk.talkType),
                highlightColors = talkTypeHighlightColors(talk.talkType),
                modifier = Modifier
                    .weight(1f)
                    .background(talkTypeContainerColor(talk.talkType), RoundedCornerShape(8.dp))
                    .padding(8.dp),
            )
        }
    }
}
