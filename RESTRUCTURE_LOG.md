# Restructure Log

## Phase 1 — plan (approved)

- Branch: `MIdway-PUsh` (verified before any changes).
- Initial working tree: one pre-existing untracked file, `REFACTOR_PROMPT.md`. It has been preserved.
- No source files, tests, build files, resources, assets, or settings were moved or edited.
- Proposed organization and the complete source/test mapping are in the Phase 1 plan reported in this conversation. All Android-required resource, manifest, and declared asset locations are to remain at their current paths; their logical ownership will be recorded in `ARCHITECTURE.md` during the later verification phase.
- No build, test, linter, or analyzer was run. Phase 1 is a design review; Phase 2 establishes the baseline after approval.
- Approved by the user; Phase 3 work is underway.

## Phase 3 — move and split (complete)

- Moved application startup/navigation sources under `app/`; moved feature-owned logic under `features/`; moved standalone screens under `pages/<page_name>/`.
- Split the Reels History screen, app-lock screens, wellness gate screens, follow-insights screen, and rewarded-ad preloader into their own page/feature files. Code was moved as written; required package/import/path updates were made.
- Kept manifest component class names unchanged for `DmNotificationService`, `DmBootReceiver`, and `ScreenTimeService` by preserving their declared Kotlin packages during path moves. The `MainActivity` and `FocusGramApp` Application class packages also remain unchanged. The Android manifest, build files, version catalog, dependencies, and declared asset paths were not modified.
- Commits, in order:
  - `9854f96` move update feature files.
  - `c1a22d9` move onboarding screen.
  - `ab9dd35` move app-lock feature; `6203132` move notification sources; `74d032a` move follow tracker; `0fcc747` move gesture guide.
  - `b8f229c` move Reels History; `52cf80e` split its screen into a page.
  - `c33e3c8` move screen-time sources; `174b64c` split its screen into a page.
  - `d2b0ebd` move Debug Menu into pages; `5880280` move navigation shell into app.
  - `23738c5` move session gates into pages; `f0e9ecf` move GeckoView container; `ce030e7` move settings screen into pages.
  - `428ec8a` move wellness sources; `40119d2` move breath/cooldown screens into pages; `4c34475` split out AdPreloader; `5c0af4c` move effort-friction screen into pages.
  - `3530ef7` split app-lock screens into pages; `d74f86d` split follow-insights page; `280ada1` move session picker; `5a7fb25` move Android entry points; `c59addc` move app root into app shell; `19f8bb7` correct the Reels History repository import found during the final source audit.
- The update-feature verification passed earlier under installed Gradle 9.9.3/Java 21: 29 suites, 203 tests, 0 failures/errors/skips; debug build passed; lint reported 0 errors and 133 warnings. The project wrapper remains at 8.12.
- Later moves were verified with `git diff --check`, old-path/package searches, and confirmation that protected build/manifest/assets files were untouched. The user ran `./gradlew clean assembleDebug` on Gradle 8.12: `BUILD SUCCESSFUL` in 1m 50s, 38 tasks executed. Gradle reported native libraries it could not strip and deprecated features that will be incompatible with Gradle 9.0.
- The user then ran final-tree verification on Gradle 8.12:
  - `./gradlew :app:testDebugUnitTest --console=plain` — `BUILD SUCCESSFUL`; 29 suites, 203 tests, 0 failures, 0 errors, 0 skipped.
  - `./gradlew :app:lintDebug --console=plain` — `BUILD SUCCESSFUL`; 0 errors, 133 warnings. Report: `app/build/reports/lint-results-debug.html`.
- The user reported manual verification of app behavior. No tests were deleted. Test source-path assertions were updated for moved files; the AdPreloader assertion now reads its new file.
- No tests were deleted. Test source-path assertions were updated for moved files; the AdPreloader assertion now reads its new file.
