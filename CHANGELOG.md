## FocusGram 3.2.0

### What's new

- Added an independent **Reels Session Timer** with configurable time and reel-count limits, session picker, and exhaustion gate.
- Added app screenshots and updated documentation.

### Bug fixes & improvements

- Fixed Reels getting stuck after watching a certain number of reels.
- Fixed flaky Reels counter tracking and native messaging serialization (`GeckoBundle`).
- Hardened unauthenticated page detection and fail-closed `isAuthenticated` state in `GeckoSessionManager`.
- Added API-level guards for predefined haptic effects (`HapticHelper`), removed obsolete `minSdk < 26` checks, and resolved safe Android Lint warnings.

### Uncloned Instagram Package Edition

Download the uncloned edition (`com.instagram.android` package name) directly from our distribution channel:
- **Download Uncloned Edition (`com.instagram.android`):** [https://focusgram.pages.dev/uncloned](https://focusgram.pages.dev/uncloned/) &nbsp; &nbsp; [Note: this webpage contains ads]

---

## FocusGram 3.1.1

### Bug fixes

- Fixed Reels sent in private DM chats showing a black screen when Block Video Autoplay is enabled ([#31](https://github.com/Ujwal223/FocusGram/issues/31)).
- Fixed `ForegroundServiceDidNotStartInTimeException` crash when opening Instagram links into the app while DM notifications are off.
- Fixed onboarding screen being skipped on fresh installs.
- Fixed unauthenticated start page getting stuck on the `"English / from Meta"` splash without login controls.
- few more bugfixes.
---

## FocusGram 3.1.0

### What's new

- Send many additional file types in DMs, including documents, spreadsheets, presentations, media, fonts, ebooks, code, and more.
- Save documents and files shared in DMs.
- Follow Insights: see who followed & unfollowed whom.
- Updated GeckoView to version `162.0.20261204170453`.

### Bug fixes

- Fixed missing haptic feedback on some devices.
- Fixed stories failing to load or displaying a dark page on some devices.
- Fixed tapping stories opening the file picker ([#25](https://github.com/Ujwal223/FocusGram/issues/25)).
- Fixed the feed going blank when Hide Notes Tray was enabled ([#30](https://github.com/Ujwal223/FocusGram/issues/30)).
- Fixed dropdown selection on Instagram's date-of-birth prompt ([#29](https://github.com/Ujwal223/FocusGram/issues/29)).
- Fixed the account bottom-bar icon opening the Notifications tab ([#24](https://github.com/Ujwal223/FocusGram/issues/24)).
- Fixed the app and device rendering in tablet mode ([#28](https://github.com/Ujwal223/FocusGram/issues/28)).
- Sanitized sensitive log output and removed verbose, debug, and info logs from release APKs ([#27](https://github.com/Ujwal223/FocusGram/issues/27)).
- Removed unnecessary preload operations and early network calls.
- Smoothed animations and improved performance and stability.

### Uncloned Instagram Package Edition

Download the uncloned edition (`com.instagram.android` package name) directly from our distribution channel:
- **Download Uncloned Edition (`com.instagram.android`):** [https://focusgram.blogspot.com/](https://focusgram.blogspot.com/)  [Note: this webpage contains ads]
