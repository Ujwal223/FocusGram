package com.ujwal.focusgram.feature.guide

/**
 * State machine representing progression of the initial interactive gesture onboarding guide.
 */
enum class GestureGuideStep {
    IDLE,
    DOUBLE_TAP_REFRESH,
    LONG_PRESS_PROFILE,
    SETTINGS_WAIT,
    SETTINGS_PRESS_BACK,
    COMPLETED
}
