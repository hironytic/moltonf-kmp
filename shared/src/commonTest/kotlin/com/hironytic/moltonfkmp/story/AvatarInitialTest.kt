package com.hironytic.moltonfkmp.story

import kotlin.test.Test
import kotlin.test.assertEquals

class AvatarInitialTest {
    @Test
    fun knownCharacterHasConventionalLetter() {
        assertEquals("楽", Avatar("gerd", "楽天家 ゲルト", "ゲルト").initial)
        // Different from the first letter of the full name.
        assertEquals("者", Avatar("dieter", "ならず者 ディーター", "ディーター").initial)
    }

    @Test
    fun unknownCharacterUsesFirstLetterOfFullName() {
        assertEquals("魔", Avatar("someone", "魔法使い", "魔法").initial)
        assertEquals("𠮷", Avatar("someone", "𠮷田", "𠮷田").initial)
        assertEquals("", Avatar("someone", "", "").initial)
    }
}
