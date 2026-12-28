package com.ujwal.focusgram.pages.rewarded_ad

import androidx.compose.runtime.Composable

@Composable
fun RewardedAdHost(
    sessionType: String = "Instagram",
    requiredSeconds: Int = 20,
    onRewardClaimed: () -> Unit,
    onCancel: () -> Unit
) {
    AdsterraAdScreen(
        sessionType = sessionType,
        requiredSeconds = requiredSeconds,
        onRewardClaimed = onRewardClaimed,
        onCancel = onCancel
    )
}
