package com.ujwal.focusgram.core.utils

import com.ujwal.focusgram.R

/**
 * Provides historical "Originals" launcher icon entries for standard builds.
 */
internal object FlavorIconCatalog {
    val originalOptions: List<AppIconManager.IconOption> = listOf(
        AppIconManager.IconOption(
            id = "polaroid",
            aliasSuffix = "MainActivityPolaroid",
            displayName = "Polaroid Camera",
            subtitle = "Iconic 2010 debut with rainbow stripe",
            category = "Originals",
            iconRes = R.mipmap.ic_launcher_polaroid
        ),
        AppIconManager.IconOption(
            id = "viewfinder",
            aliasSuffix = "MainActivityViewfinder",
            displayName = "Viewfinder",
            subtitle = "2011 classic retro leather camera",
            category = "Originals",
            iconRes = R.mipmap.ic_launcher_viewfinder
        ),
        AppIconManager.IconOption(
            id = "minimalist",
            aliasSuffix = "MainActivityMinimalist",
            displayName = "Minimalist Colors",
            subtitle = "2016 breakthrough flat sunset gradient",
            category = "Originals",
            iconRes = R.mipmap.ic_launcher_minimalist
        ),
        AppIconManager.IconOption(
            id = "vibrant",
            aliasSuffix = "MainActivityVibrant",
            displayName = "Vibrant Gradient",
            subtitle = "2022 radiant illuminated brand design",
            category = "Originals",
            iconRes = R.mipmap.ic_launcher_vibrant
        )
    )
}
