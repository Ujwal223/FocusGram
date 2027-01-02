<div align="center">
  <!-- Main Hero Banner -->
  <a href="https://focusgram.pages.dev">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="https://focusgram.pages.dev/api/fg?view=banner&theme=dark" />
      <source media="(prefers-color-scheme: light)" srcset="https://focusgram.pages.dev/api/fg?view=banner&theme=light" />
      <img alt="FocusGram: Use Instagram on your terms" src="https://focusgram.pages.dev/api/fg?view=banner&theme=dark" width="920" />
    </picture>
  </a>
  <br /><br />
  <!-- Tinted Status Pills -->
  <a href="https://github.com/Ujwal223/FocusGram/blob/main/Reports/SECURITY_REPORT.md">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=audit&theme=dark" />
      <source media="(prefers-color-scheme: light)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=audit&theme=light" />
      <img alt="MASVS Audit Passed" src="https://focusgram.pages.dev/api/fg?view=pill&type=audit&theme=dark" />
    </picture>
  </a>
  <a href="https://buymemomo.com/ujwal">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=dark" />
      <source media="(prefers-color-scheme: light)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=light" />
      <img alt="Buy Me Momo" src="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=dark" />
    </picture>
  </a>
  <br /><br />
  <!-- Downloads Tray Card -->
  <a href="https://focusgram.pages.dev/#builds">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="https://focusgram.pages.dev/api/fg?view=tray&theme=dark" />
      <source media="(prefers-color-scheme: light)" srcset="https://focusgram.pages.dev/api/fg?view=tray&theme=light" />
      <img alt="Downloads" src="https://focusgram.pages.dev/api/fg?view=tray&theme=dark" width="340" />
    </picture>
  </a>
  <br /><br />
</div>


---

## The Problem & The Solution

**The Problem:** Instagram is built to trap your attention with *autoplay videos*, *endless feeds*, and *nonstop recommendations*, even when you just want to reply to DMs, check stories, or share a photo.

**The Solution:** FocusGram loads Instagram's mobile web app inside a **sandboxed, private browser** with a built-in content engine (<ins>no modded APKs, no private APIs</ins>). **Ads are blocked**, **distractions stay hidden**, and **strict timers** keep you in control, all **on-device**.

---

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/images/difference-dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="assets/images/difference-light.png" />
    <img alt="FocusGram vs Official Instagram comparison table: Ads & Sponsored Content: Official Instagram shows ads everywhere in feeds and stories vs FocusGram blocks them via Content Engine; Reels: Endless scroll trap vs Blocked or timed (1-30 min); Feed & Explore: Constant recommendations vs Blur or hide until tapped; Video Autoplay: Plays automatically vs Tap-to-play only; Screen Time Limits: Basic reminders vs Strict daily limits & insights; Mindfulness Gates: None vs Reflection pause, cooldown, or challenge; App & Chat Lock: None vs PIN / Biometric lock; Link Tracking: Appends igsh, fbclid vs Stripped before opening/sharing; DM File Sharing: Standard media vs Docs, fonts, ebooks, code & more; Follow Insights: None vs Tracked-account history; Data Privacy: Telemetry & tracking vs Zero FocusGram telemetry, on-device." src="assets/images/difference-dark.png" width="760" />
  </picture>
</p>

---

## Screenshots

<p align="center">
  <table>
    <tr>
      <td align="center"><img src="assets/images/screens/home-clean.png" alt="FocusGram Clean Home Feed screenshot showing ad-free Instagram browsing with hidden distractions and minimal navigation" width="200" /><br /><sub><b>Clean Home Feed</b></sub></td>
      <td align="center"><img src="assets/images/screens/set-intention.png" alt="FocusGram Set Intention screen prompting the user to choose a timed session duration before entering Instagram" width="200" /><br /><sub><b>Set Intention</b></sub></td>
      <td align="center"><img src="assets/images/screens/breathe-gate.png" alt="FocusGram Breath Gate mindfulness pause screen requiring a short breathing countdown before opening Instagram" width="200" /><br /><sub><b>Breath Gate</b></sub></td>
      <td align="center"><img src="assets/images/screens/effort-gate.png" alt="FocusGram Effort Friction Gate requiring a deliberate typing challenge before bypassing focus restrictions" width="200" /><br /><sub><b>Effort Gate</b></sub></td>
    </tr>
    <tr>
      <td align="center"><img src="assets/images/screens/focus-mode.png" alt="FocusGram Focus Mode screenshot showing distraction-free settings with Reels, Explore, and autoplay controls" width="200" /><br /><sub><b>Focus Mode</b></sub></td>
      <td align="center"><img src="assets/images/screens/grayscale-mode.png" alt="FocusGram Grayscale Mode screenshot showing Instagram rendered in monochrome to reduce visual overstimulation" width="200" /><br /><sub><b>Grayscale Mode</b></sub></td>
      <td align="center"><img src="assets/images/screens/screen-time.png" alt="FocusGram Screen Time Insights screen displaying local on-device daily usage stats and session limits" width="200" /><br /><sub><b>Screen Time</b></sub></td>
      <td align="center"><img src="assets/images/screens/app-lock.png" alt="FocusGram App Lock screen showing local PIN and biometric fingerprint authentication protecting the app" width="200" /><br /><sub><b>App Lock</b></sub></td>
    </tr>
  </table>
</p>

---

## Core Capabilities

> [!NOTE]
> **Privacy Boundary:** Login runs in a sandboxed browser engine (GeckoView); FocusGram does not log credentials, and core settings stay on-device.

<details>
<summary><strong>Focus Guardrails</strong>: Timed Reel sessions, daily limits, breath gate &amp; cooldowns</summary>

- **Timed Reel Sessions:** Watch Reels in structured blocks (1–30 min) before a gentle pause.
- **Daily Screen Time Limits:** Set strict daily quotas for overall usage.
- **Mindfulness Breath Gate:** A reflection pause before entering the app.
- **Cooldown Periods:** Enforce mandatory break intervals between sessions.

</details>

<details>
<summary><strong>Calm Feeds &amp; Content Control</strong>: Blur Explore/Feed, autoplay blocker, minimal mode &amp; grayscale</summary>

- **Blur Explore & Feed:** Keep recommendation grids blurred until tapped.
- **Autoplay Blocker:** Prevents intrusive video playback from hijacking attention.
- **Minimal Mode:** Strips unnecessary clutter down to essential DMs and Feed.
- **Grayscale Filter:** Eliminates vibrant dopamine colors on demand or on schedule.

</details>

<details>
<summary><strong>Privacy &amp; Security Locks</strong>: Biometric/PIN app lock, chat lock, link sanitizer &amp; zero telemetry</summary>

- **Biometric & PIN App Lock:** Secure the entire app behind Android Keystore authentication.
- **Individual Chat Lock:** Lock specific sensitive direct message conversations with separate PINs.
- **Link Sanitizer:** Strips `fbclid` and tracking parameters before sharing.
- **Zero FocusGram Telemetry:** No analytics, no crash reporting SDKs, and no user data sent by FocusGram.
- **Free Core + Optional Ad-Gated Extras:** All core focus, blocking, screen-time, and privacy features are free. Optional extras (**Media Downloader**, **Ghost Mode**, **Follow Insights**, **re-enabling the Ad Blocker**, and **extending expired session/daily limits**) are gated behind an isolated Adsterra rewarded-ad WebView that makes ad requests only while that screen is open (and can be disabled in Developer Options).

</details>

<details>
<summary><strong>Native Android Experience</strong>: Guided onboarding, updates, dynamic icons, Room DB &amp; DM file tools</summary>

- **Modern Onboarding:** Clear guided setup explaining permissions and boundaries.
- **Update Checker:** In-app GitHub release notifications with one-tap downloads.
- **Dynamic Launcher Icons:** Custom app icons including OLED Pitch Black, Abstract, and Classic.
- **Reel History:** Re-visit the reels you watched & search through them.
- **Follow Insights:** See follower and following changes for accounts you track.
- **DM File Tools:** Send DOCX, JSON, CSV, PDF, PPTX, XLSX, audio/video, font, ebook, code, and other files; save documents and files from direct messages.

</details>

---

## Quick Start

### Installation

> [!NOTE]
> This APK does not require the "Advanced Flow" to install on Android devices.

- **Direct APK**: Download the latest release from [GitHub Releases](https://github.com/Ujwal223/FocusGram/releases/latest). Available in architecture splits (`arm64-v8a`, `armeabi-v7a`, `x86_64`) and Universal APK.
- **Uptodown**: Download verified builds on [FocusGram on Uptodown](https://focusgram.en.uptodown.com/android).
<!-- - **F-Droid**: Download verified builds on [F-Droid](https://f-droid.org/packages/com.ujwal.focusgram). -->
- **Uncloned Edition (`com.instagram.android`)**: Replace the official Instagram app directly on your device via the [Uncloned Edition page](https://focusgram.pages.dev/uncloned).

---

### Building from Source

#### Prerequisites
- Android 8.0+ (API Level 26+)
- JDK 21 (Temurin / Adoptium recommended)
- Android SDK Command-line Tools (Build-Tools 35.0.0)

#### Build Commands

```bash
# Clone repository
git clone https://github.com/Ujwal223/FocusGram.git
cd FocusGram

# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build standard release APKs (Universal & ABI splits)
./gradlew :app:assembleStandardRelease

# Build F-Droid release APKs (without Originals brand icons)
./gradlew :app:assembleFdroidRelease

# Build uncloned edition with official package name (com.instagram.android)
./gradlew :app:assembleStandardRelease -PuseInstaPackage=true

# Or launch the interactive build selector
./build-release.sh
```

---

## Security & Privacy Boundary

> [!IMPORTANT]
> **Why FocusGram Presents Instagram's Web Login Screen:**  
> Meta does not offer public OAuth or user-generated app passwords for third-party consumer apps. To connect to Instagram securely without risking account bans or scraping violations, FocusGram loads the official web login directly from `https://www.instagram.com/` inside an isolated Mozilla GeckoView browser session.

- **Zero Credential Interception**: The login interface is rendered inside GeckoView as a sealed black box. FocusGram's Kotlin codebase cannot inspect, intercept, or log passwords or 2FA codes.
- **Strictly Local Storage**: All settings, screen time stats, and session records stay encrypted on your phone.
- **No Analytics or Telemetry SDKs**: Zero Google Firebase, zero analytics, and zero crash reporting services. All core features make no ad requests; only the optional Adsterra rewarded-ad WebView makes ad requests, and strictly while that screen is open.

### Independent Security Audit (AI Agents)

FocusGram undergoes deep automated architectural and security reviews conducted by autonomous AI Security Research Agents. The full independent assessment report, threat model analyses, and OWASP MASVS compliance verification are published directly in the repository:

* **[Security Architecture & Audit Report](Reports/SECURITY_REPORT.md)**: Comprehensive review covering trust boundaries, OWASP MASVS compliance, KeyStore cryptographic hardening, direct message notification sandboxing, DOM injection defenses, and zero-backup rules.

For detailed security architecture, threat model explanations, and vulnerability disclosure instructions, see **[SECURITY.md](SECURITY.md)**.  
For contribution guidelines and development standards, see **[CONTRIBUTING.md](CONTRIBUTING.md)**.

---

## Frequently Asked Questions

**Will this get my Instagram account banned?**  
No, Core Focusgram features won't get your account banned. FocusGram's web traffic is identical to accessing Instagram inside a standard Firefox or Chrome browser on Android. FocusGram does not use Instagram's private internal API, does not automate actions, and does not scrape content.

**Can I use FocusGram alongside the official Instagram app?**  
Yes! The default release uses package name `com.ujwal.focusgram` so it installs side-by-side with Instagram. If you wish to replace the official app completely so system links open in FocusGram automatically, build or download the Uncloned Edition (`com.instagram.android`).

---

## Legal Disclaimer

FocusGram is an independent, free, and open-source productivity tool licensed under AGPL-3.0. It is not affiliated with, endorsed by, or associated with Meta Platforms, Inc. or Instagram in any way.

- **How it works**: FocusGram embeds a sandboxed browser engine (Mozilla GeckoView) that loads `instagram.com`, the same website accessible in any mobile browser. All user-facing features operate exclusively via client-side modifications and are never transmitted to or processed by Meta's servers.
- **What we do not do**:
  - Use or alter Instagram's or Meta's private APIs
  - Intercept, read, log, or store user credentials, session data, or sensitive content
  - Modify any server-side Meta or Instagram services
  - Scrape, harvest, or collect any user data
  - Claim ownership of any Meta or Instagram trademarks, logos, or intellectual property
- **Terms**: Using FocusGram is functionally equivalent to accessing Instagram through a mobile web browser with a content blocker extension. By using FocusGram, you acknowledge that you remain bound by Instagram's Terms of Service.

For legal concerns, contact `notujwal@proton.me` before taking any other action.

---

## License & Support

Copyright (c) 2026-2027 [Ujwal Chapagain](https://github.com/Ujwal223).  
Licensed under the [GNU Affero General Public License v3.0 (AGPL-3.0)](LICENSE).

If FocusGram has helped you regain control of your attention, support continuous open-source development:

<a href="https://buymemomo.com/ujwal">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=dark" />
    <source media="(prefers-color-scheme: light)" srcset="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=light" />
    <img alt="Buy Me a Momo" src="https://focusgram.pages.dev/api/fg?view=pill&type=momo&theme=dark" />
  </picture>
</a>
