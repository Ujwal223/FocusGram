package com.ujwal.focusgram.pages.rewarded_ad

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * F-Droid builds exclude all ad networks and ad views.
 */
@Composable
fun RewardedAdHost(
    sessionType: String = "Instagram",
    requiredSeconds: Int = 20,
    onRewardClaimed: () -> Unit,
    onCancel: () -> Unit
) {
    LaunchedEffect(Unit) {
        onCancel()
    }
}
