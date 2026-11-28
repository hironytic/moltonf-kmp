package com.hironytic.moltonfkmp.ui.watching

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import com.hironytic.moltonfkmp.story.PeriodType
import com.hironytic.moltonfkmp.story.effectiveCommitTime
import com.hironytic.moltonfkmp.story.hourPartOf
import com.hironytic.moltonfkmp.story.minutePartOf
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.hironytic.moltonfkmp.workspace.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hironytic.moltonfkmp.story.Assault
import com.hironytic.moltonfkmp.story.Talk
import com.hironytic.moltonfkmp.story.TalkWithDay
import com.hironytic.moltonfkmp.ui.theme.MoltonfColors
import com.hironytic.moltonfkmp.ui.theme.MoltonfTopAppBar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import moltonf_kmp.shared.generated.resources.Res
import moltonf_kmp.shared.generated.resources.ic_arrow_back
import moltonf_kmp.shared.generated.resources.ic_bookmark
import moltonf_kmp.shared.generated.resources.ic_chat_bubble
import moltonf_kmp.shared.generated.resources.ic_keyboard_arrow_down
import moltonf_kmp.shared.generated.resources.ic_keyboard_arrow_up
import moltonf_kmp.shared.generated.resources.ic_lightbulb
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/**
 * Lower bounds of the height of a list row, used by the "scroll to bottom" button.
 * A talk row has at least a name line, the 40dp avatar icon and the row's own vertical padding
 * (the name line is about 16dp at the default font size; kept a little below the real value).
 * Other rows (events, synthesized messages) are just a bordered text.
 */
private val MIN_TALK_ROW_HEIGHT = 64.dp
private val MIN_OTHER_ROW_HEIGHT = 40.dp

/** How long the jump button stays visible after scrolling stops. */
private val JUMP_BUTTON_HIDE_DELAY = 2.seconds

private enum class JumpDirection { TOP, BOTTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchingScreen(
    viewModel: WatchingViewModel,
    onBack: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val expandedThreads by viewModel.expandedThreads.collectAsState()
    var filterExpanded by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            val loaded = uiState as? WatchingUiState.Loaded
            MoltonfTopAppBar(
                title = {
                    Column {
                        Text(loaded?.workspaceName ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (loaded != null) {
                            val subtitle = watchingSubtitle(loaded)
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(Res.drawable.ic_arrow_back), contentDescription = "戻る")
                    }
                },
                actions = {
                    if (loaded != null && loaded.selectedTab == WatchingTab.TALK) {
                        TalkFilterToggleButton(
                            isFilterActive = !loaded.talkFilter.isDefault,
                            onClick = { filterExpanded = !filterExpanded },
                        )
                    }
                },
            )
        },
        bottomBar = {
            (uiState as? WatchingUiState.Loaded)?.let { loaded ->
                WatchingNavigationBar(selectedTab = loaded.selectedTab, onSelectTab = viewModel::selectTab)
            }
        },
    ) { innerPadding ->
        when (val state = uiState) {
            is WatchingUiState.Loading -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is WatchingUiState.Loaded -> {
                // Hoisted here so the talk list keeps its scroll position while other tabs are shown.
                val listState = rememberLazyListState()
                var scrolledToTopForDay by rememberSaveable { mutableStateOf(state.currentDay) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        // The bottom bar's inset is already applied above, so only the part of the
                        // keyboard that goes beyond it pushes the content up (e.g. the memo field).
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                ) {
                    when (state.selectedTab) {
                        WatchingTab.TALK -> TalkTab(
                            state = state,
                            viewModel = viewModel,
                            expandedThreads = expandedThreads,
                            listState = listState,
                            filterExpanded = filterExpanded,
                            onFilterDismiss = { filterExpanded = false },
                            scrolledToTopForDay = scrolledToTopForDay,
                            onScrolledToTopForDay = { scrolledToTopForDay = it },
                            modifier = Modifier.weight(1f),
                        )
                        WatchingTab.BOOKMARK -> BookmarkTab(state, viewModel, Modifier.weight(1f))
                        WatchingTab.CONSIDERATION -> ConsiderationTab(viewModel, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private fun watchingSubtitle(state: WatchingUiState.Loaded): String {
    val parts = mutableListOf<String>()
    state.story.effectiveCommitTime()?.let { time ->
        val hour = hourPartOf(time).toString().padStart(2, '0')
        val minute = minutePartOf(time).toString().padStart(2, '0')
        parts.add("$hour:$minute に更新")
    }
    // The viewpoint character is revealed at the start of day 1, so hide it while the prologue is the latest day.
    val isPrologueLatest = state.dayProgress?.let { state.story.periods.getOrNull(it)?.type == PeriodType.PROLOGUE } == true
    if (!isPrologueLatest) {
        state.characterMap[state.playerCharacter]?.let { parts.add(it.avatar.fullName) }
    }
    return parts.joinToString(" - ")
}

@Composable
private fun WatchingNavigationBar(selectedTab: WatchingTab, onSelectTab: (WatchingTab) -> Unit) {
    Column {
        HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.background)
        NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            WatchingTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = selectedTab == tab,
                    onClick = { onSelectTab(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { Text(tab.title) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurface,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                        indicatorColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                )
            }
        }
    }
}

private val WatchingTab.icon: DrawableResource
    get() = when (this) {
        WatchingTab.TALK -> Res.drawable.ic_chat_bubble
        WatchingTab.BOOKMARK -> Res.drawable.ic_bookmark
        WatchingTab.CONSIDERATION -> Res.drawable.ic_lightbulb
    }

private val WatchingTab.title: String
    get() = when (this) {
        WatchingTab.TALK -> "トーク"
        WatchingTab.BOOKMARK -> "ブックマーク"
        WatchingTab.CONSIDERATION -> "考察"
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TalkTab(
    state: WatchingUiState.Loaded,
    viewModel: WatchingViewModel,
    expandedThreads: Map<String, TalkThreadEntry>,
    listState: LazyListState,
    filterExpanded: Boolean,
    onFilterDismiss: () -> Unit,
    scrolledToTopForDay: Int,
    onScrolledToTopForDay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewerCharacter = state.characterMap[state.playerCharacter]
    val isVisible: (TalkWithDay) -> Boolean = { talkWithDay ->
        viewerCharacter != null &&
            isTalkVisible(state.story, talkWithDay.day, talkWithDay.talk, viewerCharacter, state.dayProgress)
    }
    // Maps list items to the element they belong to (an element's row plus the talk thread
    // rows expanded beneath it), because readPosition is an element index and does not
    // change when threads are expanded or collapsed. The owner is the element's index in the
    // unfiltered list, so readPosition does not depend on the talk filter either.
    val itemOwners = mutableListOf<Int>()
    // The list item index of each displayed element's row (parallel to state.displayedElements).
    val displayedItemIndices = mutableListOf<Int>()
    // The list item index of each expanded thread entry's row, by entry id.
    val threadEntryItemIndices = mutableMapOf<String, Int>()
    state.displayedElements.forEach { (index, element) ->
        displayedItemIndices += itemOwners.size
        itemOwners += index
        expandedThreads[threadKey(state.currentDay, element.elementId)]
            ?.flattenDescendants()?.forEach { flat ->
                threadEntryItemIndices[flat.entry.id] = itemOwners.size
                itemOwners += index
            }
    }
    // Talk being bookmarked (day, elementId) and existing bookmark whose action is being chosen / comment edited.
    var bookmarkTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var bookmarkMenuTarget by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkEditTarget by remember { mutableStateOf<Bookmark?>(null) }
    var bookmarkDeleteTarget by remember { mutableStateOf<Bookmark?>(null) }
    val onStarClick = { day: Int, elementId: String ->
        val existing = state.bookmarkItems.firstOrNull {
            it.bookmark.day == day && it.bookmark.elementId == elementId
        }
        // A bookmarked talk's star lets the user choose between editing and viewing; otherwise add a new one.
        if (existing != null) bookmarkMenuTarget = existing.bookmark else bookmarkTarget = day to elementId
    }
    var highlightedElementId by remember { mutableStateOf<String?>(null) }
    // Separate from the scroll effect, which restarts once the scroll target is consumed.
    LaunchedEffect(highlightedElementId) {
        if (highlightedElementId != null) {
            delay(HIGHLIGHT_FLASH_HOLD)
            highlightedElementId = null
        }
    }
    val currentItemOwners by rememberUpdatedState(itemOwners.toList())
    val currentLastElementIndex by rememberUpdatedState(state.elements.lastIndex)
    val isNewestDay = state.dayProgress != null && state.currentDay >= state.dayProgress
    // On the newest revealed day, the furthest item seen is persisted in the workspace so
    // that "scroll to bottom" never jumps past what the user has seen (spoiler prevention).
    val furthestSeenIndex = state.readPosition
    // Once the last element of the newest day has been seen, there is nothing left to spoil,
    // so "scroll to bottom" may go to the very end of the list like on past days.
    val isLimitedToReadPosition = isNewestDay && state.readPosition < state.elements.lastIndex
    // A pending jump from the bookmark list wins. Otherwise reset to top only when the day
    // actually changes, not merely when this tab re-enters composition — otherwise the
    // scroll position kept in listState would be immediately discarded.
    LaunchedEffect(state.currentDay, isNewestDay, state.scrollTargetElementId, state.talkFilter.isDefault) {
        val target = state.scrollTargetElementId
        if (target != null) {
            val displayedPos = state.displayedElements.indexOfFirst { it.element.elementId == target }
            listState.scrollToItem(displayedItemIndices.getOrNull(displayedPos) ?: 0)
            onScrolledToTopForDay(state.currentDay)
            highlightedElementId = target
            viewModel.consumeScrollTarget()
            return@LaunchedEffect
        }
        if (state.currentDay != scrolledToTopForDay) {
            listState.scrollToItem(0)
            onScrolledToTopForDay(state.currentDay)
        }
        // Tracking starts only after the reset above so a stale scroll position from the
        // previously shown day is never recorded as read.
        // While filtered, the list ends at the read position, so reaching its end must not mark the day as read.
        if (!isNewestDay || !state.talkFilter.isDefault) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { itemIndex ->
                // Items past the owners list (e.g. the "next day" button) mean the whole day was seen.
                val owners = currentItemOwners
                val owner = owners.getOrNull(itemIndex) ?: currentLastElementIndex
                if (owner >= 0) viewModel.updateReadPosition(owner)
            }
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    // readPosition indexes the unfiltered elements; the element it points to may be
    // hidden by the talk filter, in which case use the last displayed one before it.
    val lastSeenDisplayedPos = { state.displayedElements.indexOfLast { it.index <= furthestSeenIndex } }
    // Scroll so that only the top part of the last-seen element is shown, with
    // a fixed length that is no longer than any element (so nothing unseen
    // below it can appear). Unlike aligning its bottom to the viewport's,
    // this needs no knowledge of the element's real height.
    val revealPxOf = { displayedPos: Int ->
        with(density) {
            val element = state.displayedElements.getOrNull(displayedPos)?.element
            val storyElement = (element as? WatchingElement.Element)?.storyElement
            val isTalkLike = storyElement is Talk || storyElement is Assault
            (if (isTalkLike) MIN_TALK_ROW_HEIGHT else MIN_OTHER_ROW_HEIGHT).toPx().toInt()
        }
    }
    // Whether the list is already scrolled to the position that "scroll to bottom" leads to
    // on the newest day, i.e. the jump would not move anything.
    val isAtReadPosition = isAtReadPosition@{
        if (!isLimitedToReadPosition) return@isAtReadPosition false
        val displayedPos = lastSeenDisplayedPos()
        if (displayedPos < 0) return@isAtReadPosition false
        val target = displayedItemIndices.getOrNull(displayedPos) ?: return@isAtReadPosition false
        val info = listState.layoutInfo
        val viewportEnd = info.viewportEndOffset - info.afterContentPadding
        val item = info.visibleItemsInfo.firstOrNull { it.index == target } ?: return@isAtReadPosition false
        item.offset + revealPxOf(displayedPos) - viewportEnd <= 0
    }
    val currentIsAtReadPosition by rememberUpdatedState(isAtReadPosition)

    // Scroll so that the top of the newly shown linked talk is visible, with the same visible
    // height as "scroll to bottom" uses. Only ever scrolls forward.
    val threadScrollTarget by viewModel.threadScrollTarget.collectAsState()
    LaunchedEffect(threadScrollTarget) {
        val targetId = threadScrollTarget ?: return@LaunchedEffect
        // Let the list lay out the inserted rows first.
        withFrameNanos { }
        val target = threadEntryItemIndices[targetId]
        if (target != null) {
            val revealPx = with(density) { MIN_TALK_ROW_HEIGHT.toPx().toInt() }
            val info = listState.layoutInfo
            val viewportEnd = info.viewportEndOffset - info.afterContentPadding
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            if (item != null) {
                val cutOff = item.offset + revealPx - viewportEnd
                if (cutOff > 0) listState.animateScrollBy(cutOff.toFloat())
            } else if (target > (info.visibleItemsInfo.lastOrNull()?.index ?: 0)) {
                val viewportHeight = viewportEnd - info.viewportStartOffset - info.beforeContentPadding
                listState.animateScrollToItem(target, (revealPx - viewportHeight).coerceAtMost(0))
            }
        }
        // Consumed last: clearing the key restarts (and so cancels) this effect.
        viewModel.consumeThreadScrollTarget()
    }

    val scrollToBottom: () -> Job = {
        val displayedPos = lastSeenDisplayedPos()
        // Read when the button is tapped, not during composition, as it changes on every scroll.
        val lastItemIndex = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
        val target = if (isLimitedToReadPosition) {
            displayedItemIndices.getOrNull(displayedPos) ?: lastItemIndex
        } else {
            lastItemIndex
        }
        scope.launch {
            if (!isLimitedToReadPosition) {
                listState.animateScrollToItem(target)
                return@launch
            }
            if (displayedPos < 0) {
                listState.animateScrollToItem(0)
                return@launch
            }
            val revealPx = revealPxOf(displayedPos)
            val info = listState.layoutInfo
            val viewportEnd = info.viewportEndOffset - info.afterContentPadding
            val item = info.visibleItemsInfo.firstOrNull { it.index == target }
            if (item != null) {
                // Already on screen: only move forward, and only if needed.
                val cutOff = item.offset + revealPx - viewportEnd
                if (cutOff > 0) listState.animateScrollBy(cutOff.toFloat())
            } else {
                val viewportHeight = viewportEnd - info.viewportStartOffset - info.beforeContentPadding
                listState.animateScrollToItem(target, (revealPx - viewportHeight).coerceAtMost(0))
            }
        }
    }

    // Which jump button to offer: "to top" only while the user is scrolling back toward the
    // beginning, "to bottom" only while scrolling forward with somewhere further down to go.
    // Null otherwise.
    val jumpDirection by remember(listState) {
        derivedStateOf {
            when {
                listState.lastScrolledBackward && listState.canScrollBackward -> JumpDirection.TOP
                listState.lastScrolledForward && listState.canScrollForward && !currentIsAtReadPosition() ->
                    JumpDirection.BOTTOM
                else -> null
            }
        }
    }
    // Kept so that the button's icon does not change to nothing while it fades out.
    var lastJumpDirection by remember { mutableStateOf(JumpDirection.BOTTOM) }
    // The button is shown while the list is scrolling and hides itself a while after it stops.
    var isJumpButtonActive by remember { mutableStateOf(false) }
    // True while a scroll started by the button itself is running; the button stays hidden then.
    var isJumpButtonSuppressed by remember { mutableStateOf(false) }
    val isJumpButtonVisible = isJumpButtonActive && !isJumpButtonSuppressed && jumpDirection != null
    LaunchedEffect(jumpDirection) { jumpDirection?.let { lastJumpDirection = it } }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collectLatest { scrolling ->
            if (scrolling) {
                isJumpButtonActive = true
            } else {
                delay(JUMP_BUTTON_HIDE_DELAY)
                isJumpButtonActive = false
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        DayChanger(
            watchableDays = state.watchableDays,
            currentDay = state.currentDay,
            onDaySelected = viewModel::changeDay,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                state.displayedElements.forEach { (_, element) ->
                    item(key = element.elementId) {
                        WatchingElementRow(
                            element = element,
                            day = state.currentDay,
                            story = state.story,
                            characterMap = state.characterMap,
                            talkMap = state.talkMap,
                            isTalkVisible = isVisible,
                            onLinkClick = { talk, linkKey, targets ->
                                viewModel.toggleLink(state.currentDay, talk, emptyList(), linkKey, targets)
                            },
                            bookmarkedElementIds = state.bookmarkedElementIds,
                            onBookmarkClick = { talk -> onStarClick(state.currentDay, talk.elementId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(highlightFlashColor(element.elementId == highlightedElementId))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                    val thread = expandedThreads[threadKey(state.currentDay, element.elementId)]
                    if (thread != null) thread.flattenDescendants().forEach { flat ->
                        item(key = flat.entry.id) {
                            TalkView(
                                talk = flat.entry.talk,
                                day = flat.entry.day,
                                story = state.story,
                                characterMap = state.characterMap,
                                talkMap = state.talkMap,
                                isTalkVisible = isVisible,
                                onLinkClick = { linkKey, targets ->
                                    viewModel.toggleLink(state.currentDay, thread.talk, flat.path, linkKey, targets)
                                },
                                isBookmarked = state.bookmarkItems.any {
                                    it.bookmark.day == flat.entry.day && it.bookmark.elementId == flat.entry.talk.elementId
                                },
                                onBookmarkClick = { onStarClick(flat.entry.day, flat.entry.talk.elementId) },
                                onIconClick = {
                                    viewModel.closeThreadEntry(state.currentDay, thread.talk, flat.path)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MoltonfColors.linkedTalkBackground)
                                    .padding(start = (8 + flat.depth * 16).dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            )
                        }
                    }
                }
                if (state.isUnreadHiddenByFilter) {
                    item(key = "filter-unread-hidden") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "フィルタ適用中は、まだ読んでいない部分は表示されません。続きを読むにはフィルタを解除してください。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = viewModel::resetTalkFilter,
                                modifier = Modifier.padding(top = 12.dp),
                            ) {
                                Text("フィルタを解除")
                            }
                        }
                    }
                }
                // Moving on while unread talks are hidden by the filter would skip them.
                if (state.canMoveToNextDay && !state.isUnreadHiddenByFilter) {
                    item {
                        Button(
                            onClick = viewModel::moveToNextDay,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Text("次の日へ")
                        }
                    }
                }
            }
            JumpButton(
                visible = isJumpButtonVisible,
                direction = lastJumpDirection,
                onClick = {
                    val job = when (lastJumpDirection) {
                        JumpDirection.TOP -> scope.launch { listState.animateScrollToItem(0) }
                        JumpDirection.BOTTOM -> scrollToBottom()
                    }
                    // Hide right away and keep it hidden until the jump has finished.
                    isJumpButtonSuppressed = true
                    isJumpButtonActive = false
                    job.invokeOnCompletion {
                        isJumpButtonSuppressed = false
                        isJumpButtonActive = false
                    }
                },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
        if (filterExpanded) {
            ModalBottomSheet(onDismissRequest = onFilterDismiss) {
                TalkFilterPanel(
                    avatars = state.story.avatarList,
                    filter = state.talkFilter,
                    onToggleAvatar = viewModel::toggleAvatarFilter,
                    onToggleTalkType = viewModel::toggleTalkTypeFilter,
                    onShowOnlyAvatar = viewModel::showOnlyAvatar,
                    onShowOnlyTalkType = viewModel::showOnlyTalkType,
                    onCheckAllAvatars = viewModel::checkAllAvatars,
                    onUncheckAllAvatars = viewModel::uncheckAllAvatars,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        }
    }

    bookmarkTarget?.let { (day, elementId) ->
        BookmarkEditDialog(
            initialComment = "",
            isExisting = false,
            onSave = {
                viewModel.saveBookmark(day, elementId, it)
                bookmarkTarget = null
            },
            onDismiss = { bookmarkTarget = null },
        )
    }
    bookmarkMenuTarget?.let { bookmark ->
        AlertDialog(
            onDismissRequest = { bookmarkMenuTarget = null },
            title = { Text("ブックマーク") },
            text = {
                Column {
                    TextButton(onClick = {
                        bookmarkMenuTarget = null
                        bookmarkEditTarget = bookmark
                    }) { Text("コメントを編集") }
                    TextButton(onClick = {
                        bookmarkMenuTarget = null
                        viewModel.showBookmark(bookmark.id)
                    }) { Text("ブックマークを見る") }
                    TextButton(
                        onClick = {
                            bookmarkMenuTarget = null
                            bookmarkDeleteTarget = bookmark
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text("ブックマークを削除") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { bookmarkMenuTarget = null }) { Text("キャンセル") }
            },
        )
    }
    bookmarkDeleteTarget?.let { bookmark ->
        BookmarkDeleteDialog(
            onConfirm = {
                viewModel.removeBookmark(bookmark.id)
                bookmarkDeleteTarget = null
            },
            onDismiss = { bookmarkDeleteTarget = null },
        )
    }
    bookmarkEditTarget?.let { bookmark ->
        BookmarkEditDialog(
            initialComment = bookmark.comment,
            isExisting = true,
            onSave = {
                viewModel.saveBookmark(bookmark.day, bookmark.elementId, it)
                bookmarkEditTarget = null
            },
            onDismiss = { bookmarkEditTarget = null },
        )
    }
}

/**
 * A small floating button that jumps to the top or the bottom of the talk list.
 * Declared at top level so that it is not affected by the implicit receivers of its caller.
 */
@Composable
private fun JumpButton(
    visible: Boolean,
    direction: JumpDirection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
        modifier = modifier,
    ) {
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Icon(
                painter = painterResource(
                    when (direction) {
                        JumpDirection.TOP -> Res.drawable.ic_keyboard_arrow_up
                        JumpDirection.BOTTOM -> Res.drawable.ic_keyboard_arrow_down
                    },
                ),
                contentDescription = when (direction) {
                    JumpDirection.TOP -> "先頭へ"
                    JumpDirection.BOTTOM -> "末尾へ"
                },
            )
        }
    }
}
