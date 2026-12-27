package com.hironytic.moltonfkmp.workspace

import kotlinx.serialization.Serializable

/** ID of the section holding the characters which are not put into any user-made section. It is never removed. */
const val DEFAULT_MEMO_SECTION_ID = ""

/** A group of character memos, with the characters (avatar IDs) in their display order. */
@Serializable
data class MemoSection(
    val id: String,
    /** Empty for the default section, which has a fixed name. */
    val name: String,
    val avatarIds: List<String> = emptyList(),
    /** True while the characters of the section are hidden. */
    val collapsed: Boolean = false,
)

/**
 * Completes the stored [sections] so that every one of [avatarIds] belongs to exactly one section.
 * Characters not placed yet go to the end of the default section, which is added at the top if missing.
 */
fun arrangeMemoSections(sections: List<MemoSection>, avatarIds: List<String>): List<MemoSection> {
    val unplaced = LinkedHashSet(avatarIds)
    val kept = sections.map { section -> section.copy(avatarIds = section.avatarIds.filter { unplaced.remove(it) }) }
    val withDefault = if (kept.any { it.id == DEFAULT_MEMO_SECTION_ID }) {
        kept
    } else {
        listOf(MemoSection(DEFAULT_MEMO_SECTION_ID, "")) + kept
    }
    return withDefault.map {
        if (it.id == DEFAULT_MEMO_SECTION_ID) it.copy(avatarIds = it.avatarIds + unplaced) else it
    }
}

/** A row of the flattened list of sections as displayed: a section heading or a character. */
sealed interface MemoEntry {
    data class Header(val sectionId: String) : MemoEntry
    data class Character(val avatarId: String) : MemoEntry
}

fun List<MemoSection>.toMemoEntries(): List<MemoEntry> = flatMap { section ->
    val characters = if (section.collapsed) emptyList() else section.avatarIds.map { MemoEntry.Character(it) }
    listOf(MemoEntry.Header(section.id)) + characters
}

/**
 * Moves the character [avatarId] to where [target] is in the flattened list, as in drag and drop:
 * moving down puts it after [target] and moving up puts it before. It joins the section of the
 * nearest heading above it (the first section if it is moved above all headings).
 * It never enters a collapsed section, which would hide it while being dragged: it passes over to the
 * next expanded section in the direction of the move, or stays if there is none.
 */
fun moveCharacter(sections: List<MemoSection>, avatarId: String, target: MemoEntry): List<MemoSection> {
    val entries = sections.toMemoEntries().toMutableList()
    val from = entries.indexOf(MemoEntry.Character(avatarId))
    val to = entries.indexOf(target)
    if (from < 0 || to < 0 || from == to) return sections
    entries.add(to, entries.removeAt(from))

    val members = sections.associate { it.id to mutableListOf<String>() }
    var currentId = sections.first().id
    // Characters above the first heading precede the members of the first section.
    for (entry in entries) {
        when (entry) {
            is MemoEntry.Header -> currentId = entry.sectionId
            is MemoEntry.Character -> members.getValue(currentId).add(entry.avatarId)
        }
    }
    val entered = sections.indexOfFirst { it.collapsed && avatarId in members.getValue(it.id) }
    if (entered >= 0) {
        val isDown = to > from
        val passedTo = if (isDown) {
            sections.drop(entered + 1).firstOrNull { !it.collapsed }
        } else {
            sections.take(entered).lastOrNull { !it.collapsed }
        } ?: return sections
        members.getValue(sections[entered].id).remove(avatarId)
        members.getValue(passedTo.id).apply { if (isDown) add(0, avatarId) else add(avatarId) }
    }
    // The characters of collapsed sections are not in the entries, so they are left as they are.
    return sections.map { if (it.collapsed) it else it.copy(avatarIds = members.getValue(it.id)) }
}

/** Moves the character to the end of the section [sectionId]. */
fun moveCharacterToSection(sections: List<MemoSection>, avatarId: String, sectionId: String): List<MemoSection> {
    if (sections.none { it.id == sectionId }) return sections
    return sections.map {
        val others = it.avatarIds - avatarId
        it.copy(avatarIds = if (it.id == sectionId) others + avatarId else others)
    }
}

/** Removes a user-made section; its characters go to the end of the default section. */
fun removeMemoSection(sections: List<MemoSection>, sectionId: String): List<MemoSection> {
    if (sectionId == DEFAULT_MEMO_SECTION_ID) return sections
    val removed = sections.firstOrNull { it.id == sectionId } ?: return sections
    return sections.filterNot { it.id == sectionId }.map {
        if (it.id == DEFAULT_MEMO_SECTION_ID) it.copy(avatarIds = it.avatarIds + removed.avatarIds) else it
    }
}

/** Moves a section up (negative [offset]) or down among the sections. */
fun moveMemoSection(sections: List<MemoSection>, sectionId: String, offset: Int): List<MemoSection> {
    val from = sections.indexOfFirst { it.id == sectionId }
    if (from < 0) return sections
    val to = (from + offset).coerceIn(0, sections.lastIndex)
    return sections.toMutableList().apply { add(to, removeAt(from)) }
}
