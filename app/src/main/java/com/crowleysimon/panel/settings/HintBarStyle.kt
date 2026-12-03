package com.crowleysimon.panel.settings

import com.crowleysimon.family.ui.components.FamilyHintBarStyle

enum class HintBarStyle {
    DEFAULT,
    COMPACT,
    OFF,
}

fun HintBarStyle.toFamily(): FamilyHintBarStyle = when (this) {
    HintBarStyle.DEFAULT -> FamilyHintBarStyle.DEFAULT
    HintBarStyle.COMPACT -> FamilyHintBarStyle.COMPACT
    HintBarStyle.OFF -> FamilyHintBarStyle.OFF
}
