package com.hironytic.moltonfkmp.story

private val initials = mapOf(
    "albin" to "商",
    "clara" to "書",
    "dieter" to "者",
    "erna" to "服",
    "fridel" to "尼",
    "gerd" to "楽",
    "jacob" to "農",
    "joachim" to "青",
    "katharina" to "羊",
    "liesa" to "妙",
    "moritz" to "老",
    "nicolas" to "旅",
    "otto" to "屋",
    "pamela" to "娘",
    "peter" to "年",
    "regina" to "宿",
    "simon" to "兵",
    "simson" to "神",
    "thomas" to "樵",
    "walter" to "長",
)

/**
 * The single letter conventionally used to stand for the character, such as "羊" for Katharina.
 * It is the first letter of the full name for characters without a conventional one.
 */
val Avatar.initial: String
    get() = initials[avatarId]
        // A letter outside the BMP takes two chars.
        ?: fullName.take(if (fullName.firstOrNull()?.isHighSurrogate() == true) 2 else 1)
