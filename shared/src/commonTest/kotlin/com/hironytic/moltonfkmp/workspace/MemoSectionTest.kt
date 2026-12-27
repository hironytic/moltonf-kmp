package com.hironytic.moltonfkmp.workspace

import kotlin.test.Test
import kotlin.test.assertEquals

private fun sections(vararg members: Pair<String, String>) = members.map { (id, avatars) ->
    MemoSection(id, id, avatars.split(" ").filter { it.isNotEmpty() })
}

private fun List<MemoSection>.members() = map { it.id to it.avatarIds.joinToString(" ") }

class MemoSectionTest {
    @Test
    fun arrangePutsAllCharactersIntoTheDefaultSectionAtFirst() {
        assertEquals(listOf("" to "a b"), arrangeMemoSections(emptyList(), listOf("a", "b")).members())
    }

    @Test
    fun arrangeKeepsStoredOrderAndDropsUnknownAndDuplicatedCharacters() {
        val stored = sections("s" to "c x a c", "" to "a")
        assertEquals(listOf("s" to "c a", "" to "b"), arrangeMemoSections(stored, listOf("a", "b", "c")).members())
    }

    @Test
    fun moveCharacterDownAndUpWithinASection() {
        val s = sections("" to "a b c")
        assertEquals(listOf("" to "b c a"), moveCharacter(s, "a", MemoEntry.Character("c")).members())
        assertEquals(listOf("" to "c a b"), moveCharacter(s, "c", MemoEntry.Character("a")).members())
    }

    @Test
    fun moveCharacterAcrossHeadings() {
        val s = sections("" to "a b", "s" to "", "t" to "c")
        // Moving down onto a heading enters its section, moving up onto it enters the previous one.
        assertEquals(listOf("" to "a", "s" to "b", "t" to "c"), moveCharacter(s, "b", MemoEntry.Header("s")).members())
        assertEquals(listOf("" to "a b", "s" to "c", "t" to ""), moveCharacter(s, "c", MemoEntry.Header("t")).members())
    }

    @Test
    fun moveCharacterAboveTheFirstHeadingKeepsItInTheFirstSection() {
        val s = sections("" to "a b")
        assertEquals(listOf("" to "b a"), moveCharacter(s, "b", MemoEntry.Header("")).members())
    }

    @Test
    fun moveCharacterToSectionAppendsIt() {
        val s = sections("" to "a b", "s" to "c")
        assertEquals(listOf("" to "b", "s" to "c a"), moveCharacterToSection(s, "a", "s").members())
    }

    @Test
    fun removeSectionReturnsItsCharactersToTheDefaultSection() {
        val s = sections("s" to "c", "" to "a")
        assertEquals(listOf("" to "a c"), removeMemoSection(s, "s").members())
        assertEquals(s, removeMemoSection(s, ""))
    }

    @Test
    fun moveCharacterPastACollapsedSection() {
        val s = sections("" to "a", "s" to "b", "t" to "c").map { if (it.id == "s") it.copy(collapsed = true) else it }
        // It does not enter the collapsed section, whose characters stay, but passes over it.
        assertEquals(listOf("" to "", "s" to "b", "t" to "a c"), moveCharacter(s, "a", MemoEntry.Header("s")).members())
        assertEquals(listOf("" to "", "s" to "b", "t" to "a c"), moveCharacter(s, "a", MemoEntry.Header("t")).members())
        // Moving up onto its heading goes to the section before it.
        assertEquals(listOf("" to "a c", "s" to "b", "t" to ""), moveCharacter(s, "c", MemoEntry.Header("s")).members())
        // Also when moved just above its own heading.
        assertEquals(listOf("" to "a c", "s" to "b", "t" to ""), moveCharacter(s, "c", MemoEntry.Header("t")).members())
    }

    @Test
    fun moveCharacterStaysIfOnlyCollapsedSectionsAreAhead() {
        val s = sections("" to "a", "s" to "b").map { if (it.id == "s") it.copy(collapsed = true) else it }
        assertEquals(s, moveCharacter(s, "a", MemoEntry.Header("s")))
    }

    @Test
    fun moveSection() {
        val s = sections("" to "a", "s" to "b")
        assertEquals(listOf("s" to "b", "" to "a"), moveMemoSection(s, "s", -1).members())
        assertEquals(s, moveMemoSection(s, "s", 1))
    }
}
