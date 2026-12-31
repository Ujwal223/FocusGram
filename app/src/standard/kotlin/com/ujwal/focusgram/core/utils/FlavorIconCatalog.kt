package com.ujwal.focusgram.core.utils

import com.ujwal.focusgram.R

/**
 * Provides brand-glyph and historical "Originals" launcher icon entries for standard builds.
 */
internal object FlavorIconCatalog {
    val coreOptions: List<AppIconManager.IconOption> = listOf(
        AppIconManager.IconOption(
            id = "pitch_black",
            aliasSuffix = "MainActivityPitchBlack",
            displayName = "Pitch Black",
            subtitle = "True OLED stealth black aesthetic",
            category = "Core",
            iconRes = R.mipmap.ic_launcher_pitch_black
        ),
        AppIconManager.IconOption(
            id = "all_white",
            aliasSuffix = "MainActivityAllWhite",
            displayName = "All White",
            subtitle = "Minimalist bright white with clean camera",
            category = "Core",
            iconRes = R.mipmap.ic_launcher_all_white
        )
    )

    val redesignOptions: List<AppIconManager.IconOption> = listOf(
        AppIconManager.IconOption(
            id = "redesign",
            aliasSuffix = "MainActivityRedesign",
            displayName = "Modern Insta",
            subtitle = "Official modern brand redesign",
            category = "Redesigns",
            iconRes = R.mipmap.ic_launcher_redesign
        )
    )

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
