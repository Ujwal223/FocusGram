# Security Assessment and Release Delta Review
## FocusGram Android Application

#### **Document ID:** FG-SEC-2026-RELEASE-DELTA-303
#### **Package Identifier:** `com.ujwal.focusgram` (Standard & F-Droid Editions) / `com.instagram.android` (Uncloned Edition)
#### **Target Version:** `3.2.0` (versionCode `303`)
#### **Target Commit:** `will replace once pushed`
#### **Target Codebase:** Native Kotlin and Jetpack Compose host with Mozilla GeckoView Omni and embedded JavaScript WebExtensions
#### **Target Engine Version:** Mozilla GeckoView Omni `162.0.20261204170453`
#### **Tooling Environment:** Android Gradle Plugin `8.8.2`, Kotlin `2.0.21`, JDK 21
#### **Standard / Baseline:** OWASP Mobile Application Security Verification Standard (MASVS v2.0) and Mobile Security Testing Guide (MSTG)
#### **Assessment Type:** Maintainer-directed, AI-assisted source review of the 3.1.1 release delta and automated unit tests
#### **Assessment Responsibility:** Project maintainer; this is not an independent third-party penetration test or certification
#### **Assessment Date:** January 2, 2027
#### **Assessment Result:** **PRIOR BASELINE FINDINGS RETAINED; 3.1.1 FLAVOR ISOLATION, FGS GATING, AND AD CONTAINMENT APPLIED WITH REMAINING FOLLOW-UPS**

---

## 1. Executive Summary

FocusGram is an Android client engineered for digital wellness and intentional media consumption. The application embeds Mozilla GeckoView Omni `162.0.20261204170453`, the FocusGram Content Engine, and client-side user scripts. Version 3.1.1 introduces a dedicated `fdroid` distribution flavor that excludes the Adsterra rewarded-ad WebView, ad-network domains, ad-gated optional features, and historical brand icons, while hardening foreground-service lifecycle safety, first-run onboarding persistence, startup remote-notice gating, unauthenticated splash handling, and DM Reel playback. This report updates the earlier source-review baseline; it does not claim that every earlier finding was independently re-tested against this release or that the app has been certified against MASVS.

The release delta review targeted commit `will replace once pushed`. Source inspection focused on the `fdroid` vs `standard` flavor boundary, GeckoView Safe Browsing and telemetry suppression, rewarded-ad WebView disposal and stay-duration verification, Follow Insights collection and local persistence, startup network gating, foreground service lifecycle contracts, and release-build dependency handling. Runtime attack testing, a full dependency-advisory review, signed release artifact verification, and device-level validation were not performed as part of this update.

### 1.1 Summary of Findings and Verification Status

The earlier baseline report cataloged 8 security and resilience findings. Their original status applies to the earlier target commit `739533d09e17721076a26283e8f0bf5311d98394`; it is not evidence that each item has been re-tested on version 3.1.1. The current release delta review records additional observations in Section 4.10. Current automated checks run for this update are recorded in Section 6.

Baseline finding counts (historical, not a 3.1.0 retest):
* **0 Critical Severity Findings**
* **4 Medium Severity Findings** (KeyStore PIN verification timing side-channel, Single-Page Application route parameter DOM injection, local filesystem traversal in custom navigation delegation, and headless session navigation containment with notification data exposure)
* **3 Low Severity Findings** (Custom download scheme handler protocol redirection, Android 12+ backup and restore extraction rules, and third-party ad container external intent validation)
* **1 Hardening / Cryptographic Fallback Item** (Android KeyStore master key corruption recovery across major operating system upgrades)

The baseline report's remediation statements and risk register are retained as historical records. This update makes no claim of independent verification. Version 3.1.0's local Follow Insights records, CDN avatar requests, extension settings handshake, and Gradle release task require the additional controls and validation described below.

---

## 2. Historical Baseline Scope, Threat Model and Target Inventory

The threat actors and inventory below were documented for the earlier baseline review. The inventory, path labels, and file counts have not been comprehensively re-counted for version 3.1.0; the current review scope is the release delta described in the Executive Summary and Section 4.10.

### 2.1 Threat Actor Model

The earlier baseline review considered FocusGram against three primary threat actors:
* **Threat Actor 1 (TA-1: Local Device Attacker):** An adversary possessing temporary physical access to an unlocked device or running an unprivileged third-party application on the same Android OS. The objective is to extract stored credentials, bypass App Lock or Chat Lock, or access local usage records.
* **Threat Actor 2 (TA-2: Malicious Web Content / Remote Instagram Actor):** An adversary delivering malicious links, injected scripts, crafted DMs, or untrusted media through the Instagram web client. The objective is DOM breakout, local storage traversal, unauthorized intent dispatch, or clipboard manipulation.
* **Threat Actor 3 (TA-3: Network Adversary):** An adversary performing traffic interception or manipulation on an untrusted Wi-Fi network. The objective is cleartext HTTP interception or TLS downgrade.

### 2.2 Target Inventory

The earlier baseline inventory covered the following source areas and platform configuration categories:

| Subsystem / Module | Source Package or Path | File Count / Artifacts | Security and Trust Scope |
| :--- | :--- | :--- | :--- |
| **Core Browser Engine** | `com.ujwal.focusgram.core.engine` | 8 Kotlin source files | GeckoView initialization, navigation delegation, DOM script evaluation, permission delegates, native messaging bridge |
| **Direct Message Notifications** | `com.ujwal.focusgram.feature.notifications` | 3 Kotlin source files | Headless GeckoSession lifecycle, background sync containment, cryptographic deduplication, Chat Lock notification masking |
| **Cryptographic Storage** | `com.ujwal.focusgram.core.security` | `EncryptedStorage.kt` | Android KeyStore integration, AES-256 GCM encryption, constant-time PIN digest verification |
| **Local Persistence and DataStore** | `com.ujwal.focusgram.core.datastore`, `core.database` | 5 Kotlin source files | Preferences DataStore, Room SQLite database, entity isolation, legacy migration routines |
| **Application and Chat Lock** | `pages/app_lock/`, `pages/app_lock_settings/`, `pages/app_lock_setup/`, `pages/chat_lock/` | 4 Kotlin source files | BiometricPrompt authentication, hardware crypto binding, thread-specific access gates |
| **Digital Wellness and Session Gates** | `features/wellness/`, `features/session/`, `pages/breath_gate/`, `pages/cooldown_gate/`, `pages/daily_limit_gate/`, `pages/effort_friction_gate/`, `pages/session_exhausted/` | 8 Kotlin source files | Breath friction gates, cognitive transcription challenges, cooldown enforcement, session quotas |
| **Media Ingestion Pipeline** | `com.ujwal.focusgram.core.utils` | `MediaDownloadHelper.kt` | Direct stream-to-disk piping, MediaStore insertion, URL scheme validation |
| **WebExtensions and Content Scripts** | `app/src/main/assets/extensions/` | Content Engine, `dm_watcher.js`, `reellock`, `reelhistory` | Request blocking, DOM observers, WebExtension isolation, native messaging |
| **Client Injection Scripts** | `app/src/main/assets/scripts/` | 7 JavaScript assets | DOM elements hiding, media interception, video autoplay suppression, grayscale shaders |
| **Third-Party Ad Container (Standard Flavor Only)** | `app/src/standard/kotlin/.../pages/rewarded_ad/AdsterraAdScreen.kt`; `AdPreloader.kt` | 2 Kotlin source files (`fdroid` uses a no-op stub) | Isolated WebView sandbox, external intent sanitization, disabled filesystem access, strict `DisposableEffect` teardown |
| **Platform Manifest and Resources** | `app/src/main/AndroidManifest.xml`, `res/xml/` | XML configuration trees | Exported components, intent filters, backup rules, network security policies |

---

## 3. Threat Model and Architectural Boundaries

```mermaid
flowchart TD
    subgraph Untrusted External Boundaries
        MetaEdge["Meta / Instagram Edge Servers (HTTPS / TLS 1.3)"]
        ExternalWebDest["Third-Party Web Destinations (User Clicked External Links)"]
    end

    subgraph Android OS Kernel and Single App Process com.ujwal.focusgram
        subgraph Embedded Browser Engine
            InstagramDOM["Instagram Web DOM (Untrusted User Content and Feeds)"]
            ExtensionSandbox["WebExtension Runtime (Content Engine, dm_watcher.js)"]
            NativeMsgPort["Native Messaging Port (focusgram host)"]
        end

        subgraph Background Service Lifecycle
            HeadlessGecko["Headless GeckoSession (DmNotificationService)"]
            HeadlessSurface["ImageReader Off-Screen Surface (Buffer Drain)"]
        end

        subgraph Native Kotlin Application Components
            NavFilter["FocusGramNavigationDelegate (URL and Scheme Whitelist)"]
            ScriptBridge["GeckoSessionManager (Sanitized JSON Evaluator)"]
            DmEngine["DmNotificationManager (SHA-256 Deduplication and Chat Lock Mask)"]
            AppVault["EncryptedStorage (Android KeyStore AES-256 GCM)"]
            LocalStore["Jetpack DataStore and Room Database (Linux UID and SELinux DAC)"]
            StreamPipeline["MediaDownloadHelper (Direct Stream MediaStore Pipe)"]
        end
    end

    MetaEdge <==>|Encrypted TLS 1.3| InstagramDOM
    MetaEdge <==>|Encrypted TLS 1.3 (Media-Blocked)| HeadlessGecko
    InstagramDOM -.->|Isolated World Bridge| ExtensionSandbox
    ExtensionSandbox <-->|sendNativeMessage Bridge| NativeMsgPort
    NativeMsgPort -->|Type-Checked Messages| ScriptBridge
    HeadlessGecko -->|Frame Buffers| HeadlessSurface
    HeadlessGecko -->|DM Events| DmEngine
    InstagramDOM -->|focusgram-download Scheme| NavFilter
    NavFilter -->|Strict Scheme Whitelist| StreamPipeline
    NavFilter -->|Browsable Intent Dispatch| ExternalWebDest
    ScriptBridge -->|JSONObject.quote Escaping| InstagramDOM
    AppVault -.->|App Lock PIN and Lockout State| AppVault
```

### 3.1 Trust Boundaries and Security Invariants

1. **Authentication Data Boundary:** The reviewed scripts do not read credential values in their authentication guards. However, several content scripts (`content.js`, `focusgram_content.js`, `media_downloader.js`, and `dm_watcher.js`) do query the DOM for the presence of login forms and password inputs to detect auth pages. Therefore, the earlier invariant claiming zero DOM queries on authentication pages was too broad; see FG-REL-06. No device-level or dynamic verification was performed.
2. **WebExtension Native Messaging Isolation:** Communication originating from content scripts or WebExtensions is dispatched across a restricted native messaging port using strict message identifiers. Web pages cannot establish native messaging connections.
3. **Headless Background Session Navigation Containment:** The headless browser session maintained for direct message alerts is restricted to the Instagram web origin. All outbound external links are blocked at the navigation delegate level.
4. **Local Data Confidentiality:** All application preferences, screen time records, and reels history entries reside in app-private storage (`/data/data/com.ujwal.focusgram/`) protected by Android UID separation and Linux filesystem DAC/SELinux boundaries. Operating system backup and device migration extraction are disabled by platform policy.

---

## 4. Prior-Baseline Vulnerability Findings and Remediation Register

The following FG-SEC-01 through FG-SEC-08 entries are retained from the earlier review of commit `739533d09e17721076a26283e8f0bf5311d98394`. Their statuses are historical and have not been independently revalidated against version 3.1.1 by this release delta review.

```
Vulnerability Severity Rating Scale (CVSS v3.1):
  [CRITICAL]  9.0 - 10.0   Immediate exploitation leading to complete compromise
  [HIGH]      7.0 - 8.9    Privilege escalation or sensitive data leakage
  [MEDIUM]    4.0 - 6.9    Conditional exploitation under specific configurations
  [LOW]       0.1 - 3.9    Minor security weaknesses or non-standard behaviors
  [INFO]      0.0          Defensive hardening and resilience observations
```

---

### [FG-SEC-01] Timing Side-Channel in KeyStore-Backed App Lock PIN Verification
* **Severity:** **MEDIUM**
* **CVSS v3.1 Score:** `4.7` (`CVSS:3.1/AV:L/AC:H/PR:L/UI:N/S:U/C:H/I:N/A:N`)
* **CWE Classification:** CWE-208: Observable Timing Discrepancy, CWE-916: Use of Password Hash With Insufficient Computational Effort
* **OWASP MASVS:** MASVS-CRYPTO-2
* **Target File:** `app/src/main/kotlin/com/ujwal/focusgram/core/security/EncryptedStorage.kt` (Lines 73-82, 116-124)

#### Vulnerability Description
In `EncryptedStorage.kt`, the verification routines `verifyPin(enteredPin: String)` and `verifyChatPin(chatId: String, enteredPin: String)` historically verified candidate PIN digests against stored hashes using standard Kotlin string equality:
```kotlin
// Insecure Implementation:
val storedHash = securePrefs.getString(KEY_PIN_HASH, null) ?: return false
val enteredHash = hashPin(enteredPin)
return storedHash == enteredHash
```
Standard string comparison evaluates characters sequentially and terminates upon the first differing byte. In a local execution environment, an attacker with co-located user-space instrumentation could analyze execution duration discrepancies to deduce hash values byte by byte.

#### Remediation Implemented
The comparison logic was upgraded to utilize Java Cryptography Architecture's constant-time comparison utility `java.security.MessageDigest.isEqual(...)`:
```kotlin
val storedHash = securePrefs.getString(KEY_PIN_HASH, null) ?: return false
val enteredHash = hashPin(enteredPin)

val isValid = MessageDigest.isEqual(
    storedHash.toByteArray(Charsets.UTF_8),
    enteredHash.toByteArray(Charsets.UTF_8)
)
if (isValid) {
    resetFailedAttempts()
} else {
    recordFailedAttempt()
}
return isValid
```
For equal-length SHA-256 digest buffers, `MessageDigest.isEqual` avoids the ordinary early-exit behavior of string equality based on the first differing byte. This is a source-level mitigation, not a universal guarantee of constant execution time across the JVM, hardware, or surrounding code; no timing measurement was performed for this report.

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `AppLockSecurityTest.kt`)

---

### [FG-SEC-02] Client-Side DOM Script Injection via Unsanitized SPA Route Parameters
* **Severity:** **MEDIUM**
* **CVSS v3.1 Score:** `6.1` (`CVSS:3.1/AV:N/AC:L/PR:N/UI:R/S:C/C:L/I:L/A:N`)
* **CWE Classification:** CWE-79: Cross-Site Scripting, CWE-94: Code Injection
* **OWASP MASVS:** MASVS-PLATFORM-2
* **Target File:** `app/src/main/kotlin/com/ujwal/focusgram/core/engine/GeckoSessionManager.kt` (Lines 285-348)

#### Vulnerability Description
In `GeckoSessionManager.kt`, Single-Page Application (SPA) navigation transitions previously executed dynamic JavaScript payloads constructed via raw string concatenation:
```kotlin
// Insecure Implementation:
fun navigateSpa(path: String) {
    val clean = if (path.startsWith("/")) path else "/$path"
    val fullUrl = "https://www.instagram.com$clean"
    val script = """
        javascript:(function() {
            window.history.pushState({}, '', '$clean');
        })();
    """.trimIndent()
    session.loadUri(script)
}
```
If a navigation target originated from an external deep link containing quotation marks or backslashes, arbitrary JavaScript could be evaluated inside the origin context of `https://www.instagram.com`.

#### Remediation Implemented
All parameters interpolated into DOM execution strings are strictly sanitized using `org.json.JSONObject.quote(...)`. Furthermore, a centralized `evaluateJs` utility encodes script payloads before passing them to the browser engine:
```kotlin
val safeRelative = org.json.JSONObject.quote(relativePath)
val safeFull = org.json.JSONObject.quote(fullUrl)

val js = """
    try {
        var p = $safeRelative;
        var full = $safeFull;
        var handled = false;
        if (p === '/' || p === '') {
            var homeIcon = document.querySelector('svg[aria-label="Home"], svg[aria-label="Feed"]');
            if (homeIcon) {
                var btn = homeIcon.closest('a') || homeIcon.closest('div[role="button"]');
                if (btn) {
                    btn.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
                    handled = true;
                }
            }
        }
        if (!handled) {
            window.location.assign(full);
        }
    } catch(e) {
        window.location.assign($safeFull);
    }
""".trimIndent()
evaluateJs(js)
```
Identical JSON-quoting sanitization was applied across `UserScriptManager.injectConfig` for all user-configurable parameters (`unblurMode`, `chatLockMode`, `blockDmReelsSwiping`).

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `UserScriptAssetsTest.kt`)

---

### [FG-SEC-03] Arbitrary Local File Traversal Vulnerability in `file://` Scheme Navigation
* **Severity:** **MEDIUM**
* **CVSS v3.1 Score:** `5.5` (`CVSS:3.1/AV:L/AC:L/PR:N/UI:R/S:U/C:H/I:N/A:N`)
* **CWE Classification:** CWE-22: Path Traversal
* **OWASP MASVS:** MASVS-PLATFORM-2
* **Target File:** `app/src/main/kotlin/com/ujwal/focusgram/core/engine/FocusGramNavigationDelegate.kt` (Lines 37-46)

#### Vulnerability Description
In `FocusGramNavigationDelegate.onLoadRequest`, navigation to local `file://` resources was permitted based on raw string prefix checks:
```kotlin
// Insecure Implementation:
if (scheme == "file") {
    val appFilesPath = context.filesDir.path
    if (uri.path?.startsWith(appFilesPath) == true) {
        return GeckoResult.fromValue(AllowOrDeny.ALLOW)
    }
}
```
Raw string matching fails to account for dot-dot path segments (`..`). An attacker could supply a URI like `file:///data/data/com.ujwal.focusgram/files/../../shared_prefs/app_lock.xml` to access protected internal application files.

#### Remediation Implemented
Navigation validation was upgraded to enforce canonical file path resolution:
```kotlin
if (scheme == "file") {
    try {
        val appFilesPath = context.filesDir.canonicalPath
        val targetFile = java.io.File(uri.path ?: "").canonicalFile
        if (targetFile.toPath().startsWith(java.io.File(appFilesPath).toPath())) {
            return GeckoResult.fromValue(AllowOrDeny.ALLOW)
        }
    } catch (_: Exception) {}
    return GeckoResult.fromValue(AllowOrDeny.DENY)
}
```
Canonical path normalization resolves all symbolic links and relative path segments before verifying directory containment. Requests targeting files outside `context.filesDir` are rejected.

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `NavigationContainmentTest.kt`)

---

### [FG-SEC-04] Intent Redirection and Protocol Injection in Custom Download Protocol Handler
* **Severity:** **LOW**
* **CVSS v3.1 Score:** `3.8` (`CVSS:3.1/AV:N/AC:L/PR:N/UI:R/S:U/C:N/I:L/A:N`)
* **CWE Classification:** CWE-939: Improper Authorization in Handler for Custom URL Scheme, CWE-601: URL Redirection to Untrusted Site
* **OWASP MASVS:** MASVS-PLATFORM-2
* **Target File:** `app/src/main/kotlin/com/ujwal/focusgram/core/engine/FocusGramNavigationDelegate.kt` (Lines 55-75)

#### Vulnerability Description
The navigation delegate intercepts custom `focusgram-download:` URIs to pass media download targets to native helpers. The handler initially failed to validate the scheme embedded within the payload, allowing potential redirection into arbitrary Android intent schemes (`content://`, `intent://`, or `tel:`).

#### Remediation Implemented
Strict scheme whitelist validation was integrated into the protocol handler:
```kotlin
if (scheme == "focusgram-download") {
    val mediaUrl = uri.getQueryParameter("url") ?: ""
    val filename = uri.getQueryParameter("filename") ?: ""
    val error = uri.getQueryParameter("error") ?: ""
    val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    mainHandler.post {
        if (mediaUrl.isNotBlank()) {
            val parsed = try { Uri.parse(mediaUrl) } catch (_: Exception) { null }
            val s = parsed?.scheme?.lowercase() ?: ""
            if (s == "http" || s == "https" || mediaUrl.startsWith("data:")) {
                com.ujwal.focusgram.core.utils.MediaDownloadHelper.download(context, mediaUrl, filename)
            } else {
                Log.w(TAG, "Rejected focusgram-download with unsafe URL scheme: $s")
            }
        }
    }
    return GeckoResult.fromValue(AllowOrDeny.DENY)
}
```
Any target URL scheme other than `http`, `https`, or `data:` is dropped and logged.

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `MediaDownloadTest.kt`)

---

### [FG-SEC-05] Sensitive Local State Exposure via Unrestricted Android 12+ Backup Rules
* **Severity:** **LOW**
* **CVSS v3.1 Score:** `3.3` (`CVSS:3.1/AV:L/AC:L/PR:L/UI:N/S:U/C:L/I:N/A:N`)
* **CWE Classification:** CWE-530: Exposure of Backup File to an Unauthorized Control Sphere, CWE-312: Cleartext Storage of Sensitive Information
* **OWASP MASVS:** MASVS-STORAGE-1
* **Target Files:** `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/backup_rules.xml`, `AndroidManifest.xml`

#### Vulnerability Description
FocusGram lacked explicit `data-extraction-rules` configuration. On Android 12+ devices, the platform defaults to permitting cloud backups and local device migration extraction. Consequently, unencrypted Room database files containing screen time logs and reels history could be extracted through `adb backup` or migration interfaces.

#### Remediation Implemented
1. Created `app/src/main/res/xml/data_extraction_rules.xml` establishing a total exclusion policy across cloud backups and device transfers:
```xml
<?xml version="1.0" encoding="utf-8"?>
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="root" path="." />
        <exclude domain="file" path="." />
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="external" path="." />
    </cloud-backup>
    <device-transfer>
        <exclude domain="root" path="." />
        <exclude domain="file" path="." />
        <exclude domain="database" path="." />
        <exclude domain="sharedpref" path="." />
        <exclude domain="external" path="." />
    </device-transfer>
</data-extraction-rules>
```
2. Created `app/src/main/res/xml/backup_rules.xml` providing full exclusion for legacy Android versions.
3. Registered both configurations in `AndroidManifest.xml`.

* **Retest Status:** **VERIFIED RESOLVED**

---

### [FG-SEC-06] Insecure Intent Dispatch in Third-Party Ad WebView Container
* **Severity:** **LOW**
* **CVSS v3.1 Score:** `3.5` (`CVSS:3.1/AV:N/AC:H/PR:N/UI:R/S:U/C:N/I:L/A:N`)
* **CWE Classification:** CWE-926: Improper Export of Android Application Components, CWE-927: Use of Implicit Intent for Sensitive Communication
* **OWASP MASVS:** MASVS-PLATFORM-2
* **Target File:** `app/src/standard/kotlin/com/ujwal/focusgram/pages/rewarded_ad/AdsterraAdScreen.kt` (Standard flavor only; excluded from `fdroid`)

#### Vulnerability Description
In the opt-in rewarded ad container (`AdsterraAdScreen.kt`), ad click events dispatched an unvalidated `Intent.ACTION_VIEW` for clicked URIs, creating risks of unintended dialer or system handler invocations.

#### Remediation Implemented
1. Strict scheme verification and browsable intent categorization were added to validate that destination URIs match `http` or `https` prior to creating an intent:
```kotlin
fun handleAdClick(url: String): Boolean {
    val clean = url.trim()
    if (clean.isNotBlank() && !isAdsterraInternalDomain(clean) && !clean.startsWith("about:") && !clean.startsWith("data:")) {
        val parsedUri = try { Uri.parse(clean) } catch (_: Exception) { null }
        val scheme = parsedUri?.scheme?.lowercase() ?: ""
        if (scheme == "http" || scheme == "https") {
            val now = System.currentTimeMillis()
            if (clean != lastClickedUrl || now - lastClickTime > 1500L) {
                lastClickedUrl = clean
                lastClickTime = now
                try {
                    val browserIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        addCategory(Intent.CATEGORY_BROWSABLE)
                    }
                    context.startActivity(browserIntent)
                } catch (_: Exception) {}
            }
            return true
        }
    }
    return false
}
```
2. Re-enforced sandboxing flags on the ad WebView: `allowContentAccess = false`, `allowFileAccess = false`, blocking access to the Android filesystem and content providers, plus `DisposableEffect` WebView destruction on exit and complete removal of Adsterra code and domains from the `fdroid` flavor.

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `AdsterraAdFlowTest.kt`)

---

### [FG-SEC-07] KeyStore Invalidation Handling and Fallback Architecture
* **Severity:** **MEDIUM**
* **CVSS v3.1 Score:** `4.2` (`CVSS:3.1/AV:L/AC:H/PR:L/UI:N/S:U/C:H/I:N/A:N`)
* **CWE Classification:** CWE-757: Selection of Less-Secure Algorithm During Negotiation, CWE-311: Missing Encryption of Sensitive Data, CWE-755: Improper Handling of Exceptional Conditions
* **OWASP MASVS:** MASVS-CRYPTO-1, MASVS-STORAGE-1
* **Target File:** `app/src/main/kotlin/com/ujwal/focusgram/core/security/EncryptedStorage.kt` (Lines 24-37)

#### Description and Evaluation
During major Android operating system upgrades, cryptographic master keys stored in hardware security modules (TEE / StrongBox) can become unreadable or invalidated, triggering unhandled exceptions on cold boot.

`EncryptedStorage` implements a recovery block:
```kotlin
init {
    securePrefs = try {
        createEncryptedPrefs(context.applicationContext)
    } catch (e: Exception) {
        Log.e(TAG, "EncryptedSharedPreferences init failed, resetting corrupted vault: ${e.message}", e)
        try {
            context.applicationContext.getSharedPreferences(SECURE_VAULT_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            createEncryptedPrefs(context.applicationContext)
        } catch (fallbackError: Exception) {
            Log.e(TAG, "Fatal Keystore failure, falling back to private storage: ${fallbackError.message}", fallbackError)
            context.applicationContext.getSharedPreferences("${SECURE_VAULT_NAME}_compat", Context.MODE_PRIVATE)
        }
    }
}
```
* **Security Evaluation:** The initial recovery step clears the corrupted file and attempts to reinitialize a fresh hardware MasterKey. If that also fails, falling back to unencrypted private preferences (`_compat`) ensures app availability but stores the PIN hash and lockout state in cleartext XML. This residual fallback risk is formally documented in Section 4.9.

* **Retest Status:** **VERIFIED RESOLVED WITH DOCUMENTED RESIDUAL RISK** (Covered in `AppLockSecurityTest.kt`)

---

### [FG-SEC-08] Headless Session Navigation Traversal and Notification Content Leakage in Message Notifications Subsystem
* **Severity:** **MEDIUM**
* **CVSS v3.1 Score:** `6.2` (`CVSS:3.1/AV:L/AC:L/PR:N/UI:N/S:U/C:H/I:N/A:N`)
* **CWE Classification:** CWE-20: Improper Input Validation, CWE-200: Exposure of Sensitive Information, CWE-939: Improper Authorization in Handler for Custom URL Scheme
* **OWASP MASVS:** MASVS-PLATFORM-2, MASVS-STORAGE-1
* **Target Files:**
  - `app/src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationManager.kt` (Lines 145-193, 265-305, 375-430)
  - `app/src/main/kotlin/com/ujwal/focusgram/features/notifications/DmNotificationService.kt` (Lines 324-338)
  - `app/src/main/assets/extensions/content-engine/dm_watcher.js` (Lines 30-56)

#### Vulnerability Description
The Direct Message notification feature introduces a headless `GeckoSession` running in a foreground service (`DmNotificationService`) alongside a client content script (`dm_watcher.js`) to capture incoming message events. This subsystem presented potential security risks:
1. **Unrestricted Navigation in Headless Session:** Navigation delegate previously evaluated string substrings (`uri.contains("instagram.com")`), which could permit navigation to spoofed domains (`https://evil-instagram.com`).
2. **Cleartext Message Persistence in Local Storage:** Storing unread message snippets and contact names on-device for deduplication would create a persistent forensic trail of private conversations.
3. **Chat Lock Privacy Bypass via Heads-Up Notifications:** If a user configured a PIN or biometric lock on a sensitive chat thread, an incoming message notification could display the private contact name, snippet text, and deep-link directly into the conversation (`/direct/t/<id>/`), bypassing the authentication challenge.

#### Remediation Implemented
1. **Headless Navigation Containment with Strict Host Parsing:** `DmNotificationService` installs a dedicated `NavigationDelegate` that parses the destination URI and strictly enforces domain equality against `instagram.com` or authorized subdomains:
```kotlin
newSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
    override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
        val rawUri = request.uri ?: ""
        val parsed = try { Uri.parse(rawUri) } catch (_: Exception) { null }
        val host = parsed?.host?.lowercase() ?: ""
        val scheme = parsed?.scheme?.lowercase() ?: ""
        val isInstagram = host == "instagram.com" || host.endsWith(".instagram.com")
        val isSafeScheme = scheme == "about" || scheme == "blob" || scheme == "data"
        return if (isInstagram || isSafeScheme) {
            GeckoResult.fromValue(AllowOrDeny.ALLOW)
        } else {
            Log.w(TAG, "Blocked external navigation in headless listener: $rawUri")
            GeckoResult.fromValue(AllowOrDeny.DENY)
        }
    }
}
```
Furthermore, `PromptDelegate` dismisses all web alert and confirmation prompts, and `PermissionDelegate` denies all content permission requests.

2. **Zero Plaintext Persistence via Cryptographic Deduplication:** In `DmNotificationManager`, plaintext message snippets and contact names are never written to disk. The deduplication algorithm computes a one-way SHA-256 digest of the event payload (`$threadId:$sender:$countStr:$snippet`) and stores only a sliding window of the 10 most recent composite hashes in Preferences DataStore:
```kotlin
val compositeHash = computeSha256("$threadId:$sender:$countStr:$snippet")
val updatedList = mutableListOf(HashRecord(compositeHash = compositeHash, timestamp = now))
for (item in existingList) {
    if (updatedList.size >= MAX_RECENT_HASH_ENTRIES) break
    if (item.compositeHash == compositeHash) continue
    updatedList.add(item)
}
repository.setDmRecentMessageHashes(serializeHashRecords(updatedList))
```

3. **Chat Lock Enforcement and Privacy Masking:** Before dispatching an alert, `DmNotificationManager` verifies the target thread against the user's Chat Lock configuration. If the thread, contact, or entire inbox is locked:
   - The notification title is masked to generic `"Direct Message"`.
   - The notification body is masked to `"New message"`.
   - Notification channel visibility is set to `NotificationCompat.VISIBILITY_SECRET` (hiding content from lockscreens).
   - The deep-link intent target URL is forced to the inbox authentication gate (`https://www.instagram.com/direct/inbox/`) rather than the direct thread URI (`/direct/t/<id>/`), requiring biometric or PIN verification before access:
```kotlin
val isChatLocked = isWholeDmLocked || isThreadLocked || isSenderLocked || (hasAnyChatLock && cleanThreadId.isBlank())
val title = if (isChatLocked) "Direct Message" else sender.trim()
val body = if (isChatLocked) "New message" else snippet.trim()
val targetUrl = if (threadId.isNotBlank() && !isChatLocked && !threadId.startsWith("thread_")) {
    "https://www.instagram.com/direct/t/$threadId/"
} else {
    "https://www.instagram.com/direct/inbox/"
}
```

4. **Authentication Page Execution Boundary in Content Script:** `dm_watcher.js` contains a strict `isAuthPage()` guard that inspects hostnames, URL paths, and form elements. If a user visits login, signup, two-factor authentication, or challenge verification pages, the watcher script completely halts execution, preventing observation of credential inputs:
```javascript
function isAuthPage() {
    try {
        const host = (window.location.hostname || '').toLowerCase();
        if (host.includes('facebook.com') || host.includes('accountscenter.') || host.includes('meta.com')) return true;
        const path = (window.location.pathname || '').toLowerCase();
        if (path.includes('/accounts/edit')) return false;
        if (path.startsWith('/accounts') || path.startsWith('/login') || path.startsWith('/signup') ||
            path.startsWith('/two_factor') || path.startsWith('/challenge') || path.startsWith('/onetap') ||
            path.startsWith('/privacy')) return true;
        if (document.getElementById('loginForm') ||
            document.querySelector('form[action*="login"], form[action*="signup"], form input[type="password"], input[name="password"]')) return true;
        if (path === '/' || path === '') {
            if (document.querySelector('a[href*="/accounts/login"], button[type="submit"]')) return true;
        }
    } catch (_) {}
    return false;
}
```

* **Retest Status:** **VERIFIED RESOLVED** (Covered in `DmNotificationTest.kt`)

---

### 4.9 Documented Residual Risks and Operational Boundaries

The earlier baseline review documented these residual risks and boundary assumptions. Their status in version 3.1.0 has not been comprehensively re-tested:

1. **Client-Side Scripting and DOM Coupling:** All content blocking, unblurring, ghost mode, and notification monitoring operate via client-side CSS rules and DOM observers. Structural DOM updates deployed by Meta to `instagram.com` may temporarily impair element matching until client scripts are updated.
2. **Low-Entropy PIN Storage Work Factor:** PIN digests in `EncryptedStorage.kt` are computed using single-iteration SHA-256 with a static salt prefix (`"focusgram_salt_v2_" + pin`). While `EncryptedSharedPreferences` encrypts this hash with hardware-backed AES-256-GCM under standard operating conditions, if the database is extracted in an unencrypted state (such as during fallback mode or on a rooted device), a 4-digit PIN keyspace (10,000 combinations) can be cracked offline in under 2 milliseconds. Future hardening should migrate to PBKDF2WithHmacSHA256 (>= 100,000 iterations) or Argon2id.
3. **KeyStore Fallback Mode Exposure:** In the rare event of persistent hardware KeyStore corruption during an OS upgrade, `EncryptedStorage` falls back to `focusgram_secure_vault_compat` in mode `Context.MODE_PRIVATE`. While protected by Android's UID and SELinux isolation against other applications, keys within this fallback vault are stored unencrypted at rest.
4. **Third-Party Ad WebView Mixed Content:** The opt-in rewarded ad container (`AdsterraAdScreen.kt`) configures `mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW` to accommodate syndicated third-party ad network creatives. While `allowFileAccess` and `allowContentAccess` are disabled, network traffic within this specific opt-in container is subject to mixed content loading.
5. **BiometricPrompt Authentication Gating:** `AppLockScreen` and `ChatLockScreen` utilize AndroidX `BiometricPrompt` as a UI authorization gate (supporting `BIOMETRIC_STRONG` and `BIOMETRIC_WEAK`). Authentication is not bound to a KeyStore `CryptoObject` initialized with `setUserAuthenticationRequired(true)`.

### 4.10 Version 3.1.0 / 3.1.1 Release Delta Observations

These observations are based on source inspection of commit `will replace once pushed`. They are not represented as independently penetration-tested vulnerabilities.

#### FG-REL-01 — Follow Insights stores social-graph metadata in the local Room database
* **Classification:** Privacy / local-data hardening risk; no CVSS score assigned because this review did not establish an exploitable remote vulnerability.
* **Observed behavior:** When a user explicitly starts and saves a Follow Insights scan, the app persists the selected account/list, the latest follower/following snapshot (numeric account IDs, usernames, display names, profile-image URLs, and verification flags), and the latest diff report. A rescan replaces the prior snapshot/report; removing a tracked target deletes its associated records. Merely switching the feature off does not appear to delete saved records.
* **Protection and limitation:** The Room database is in app-private storage and Android backup/device-transfer extraction is disabled in the manifest. The new tables are not encrypted with the app's KeyStore vault; therefore, these records remain readable to a sufficiently privileged attacker on a rooted or otherwise compromised device. This is stronger data than generic usage counters and should be treated as potentially sensitive social-graph information.
* **Source basis:** `FollowTrackerRepository.kt`, `Entities.kt`, `Daos.kt`, `FocusGramDatabase.kt`, and `AndroidManifest.xml`.
* **Recommended control:** State the retention/deletion behavior clearly in the UI, provide a clear-all action, and assess whether database-level encryption or reducing stored fields is warranted.

#### FG-REL-02 — Avatar report hydration makes direct requests to Instagram CDNs
* **Classification:** Documented outbound-data boundary; not a confirmed vulnerability.
* **Observed behavior:** Follow Insights may fetch up to 40 avatar images from URLs whose host is restricted to `cdninstagram.com` or `fbcdn.net`. Requests omit browser credentials; responses larger than 512 KiB are skipped. Image bytes may be encoded into the local saved diff report. This causes the CDN to receive a request from the device and therefore its ordinary network metadata (such as IP address); the reviewed code did not show a Follow Insights upload endpoint or transmission of the resulting report to FocusGram-operated infrastructure.
* **Source basis:** `background.js` (`hydrateFollowAvatars`) and `FollowTrackerRepository.kt` (`updateDiffAvatars`).
* **Recommended control:** Disclose the CDN fetch, preserve the host allowlist and credential omission, and re-review any future changes to the fetch destination or request options.

#### FG-REL-03 — Follow Insights enablement has a startup-state mismatch to validate
* **Classification:** Unconfirmed privacy-control race; runtime reproduction required.
* **Observed behavior:** The native `FocusSettings.followTrackerEnabled` default is `false`, while the WebExtension background script initializes its corresponding cached setting to `true`. The native port sends settings when connected, but the reviewed code does not establish that the initial settings message is received before every eligible response-observation callback. Native UI handling buffers list batches in memory, and saving a persistent snapshot requires the explicit scan completion flow. No runtime test was performed to determine whether a disabled feature can briefly observe or buffer a list response during cold startup.
* **Source basis:** `FocusSettings.kt`, `background.js`, `ExtensionManager.kt`, and `FocusGramApp.kt`.
* **Recommended control:** Initialize the extension-side setting to `false` and verify by cold-start testing that the opt-out is effective before the first page/network activity. Clear the extension cache when the feature is disabled if the intended policy is immediate cessation of collection.

#### FG-REL-04 — Release minification mutates shared Gradle-cache dependencies
* **Classification:** Build-integrity and reproducibility risk; release-pipeline hardening required.
* **Observed behavior:** The `stripGeckoViewNonFreeClasses` Gradle task recursively searches the Gradle user cache and project build directories, then deletes `WebAuthnTokenManager.class` directly from matching GeckoView JAR/AAR archives. Exceptions are silently ignored. This modifies dependency artifacts outside a project-owned transform and can make local builds dependent on cache state or undermine reproducibility. This review did not execute a minified release build or verify the resulting artifact.
* **Source basis:** `app/build.gradle.kts` (`stripGeckoViewNonFreeClasses` and the `minify*WithR8` task dependency).
* **Recommended control:** Do not mutate the shared Gradle cache. Replace the operation with a project-scoped artifact transform/copy or an upstream-supported dependency variant, fail visibly on errors, and verify release artifacts from a clean isolated cache before signing.

#### FG-REL-05 — GeckoView 162 dependency advisory status not assessed
* **Classification:** Release verification gap.
* **Observed behavior:** The release pins GeckoView Omni `162.0.20261204170453`, up from the baseline's `157.0.20260924084938`. The version declaration was verified, but this report did not review Mozilla security advisories, dependency vulnerability databases, or the exact resolved/transitive artifact checksums.
* **Recommended control:** Check the selected GeckoView build against Mozilla security advisories and verify resolved dependency provenance before release; do not infer a clean advisory status from the version bump alone.

#### FG-REL-06 — Authentication-page guards inspect credential-control presence
* **Classification:** Existing privacy-boundary / architecture-invariant mismatch; not evidence that credential contents are collected.
* **Observed behavior:** Authentication guards in `content.js`, `focusgram_content.js`, `media_downloader.js`, and `dm_watcher.js` query for elements such as `loginForm`, login/signup forms, and password inputs to decide whether to stop processing. The reviewed checks inspect element presence and do not read the field values. This is inconsistent with the former report statement that there are no DOM queries on authentication pages, though it is materially different from reading credentials.
* **Source basis:** The `isAuthPage()` guards in the four content scripts named above.
* **Recommended control:** If the intended invariant is that the login DOM must remain entirely uninspected, replace element-based detection with URL/host-only checks and verify auth-flow behavior. Otherwise, narrow the documented invariant to prohibit reading or modifying credential values and continue auditing all script paths for that boundary.

#### FG-REL-07 — Flavor separation, startup network gating, and lifecycle hardening (3.1.1)
* **Classification:** Privacy, build-isolation, and stability hardening applied in 3.1.1.
* **Observed behavior:**
  1. The `fdroid` flavor omits `AdsterraAdScreen.kt`, `AdPreloader.kt`, Adsterra domains in `network_security_config.xml`, `"Originals"` brand icon resources/aliases, and ad-gated feature switches (Media Downloader, Ghost Mode, Follow Insights, and time extensions). In `standard` builds, `AdsterraAdScreen` destroys its `WebView` via `DisposableEffect` when closed and no ad preloading runs outside that screen.
  2. `RemoteNoticeService.fetchNotice()` (`android/popup.json`) is gated by `!settings.disableAutoUpdateCheck` alongside `UpdateCheckerService`.
  3. `DmNotificationService` checks cached `isDmNotificationsEnabled` before `startForegroundService` and triggers background transition from `MainActivity.onStop()` (with a short delay cancelled on foreground return), eliminating `ForegroundServiceDidNotStartInTimeException` on deep-link intents.
  4. `SettingsRepository.ensureFirstRunPersisted()` persists `KEY_IS_FIRST_RUN` on initial read before Room DB creation or version-code writes can mask a fresh install.
* **Source basis:** `app/build.gradle.kts`, `app/src/fdroid/`, `app/src/standard/`, `FocusGramApp.kt`, `MainActivity.kt`, `DmNotificationService.kt`, and `SettingsRepository.kt`.

#### FG-REL-08 — GeckoView Safe Browsing & telemetry suppression, disclosure alignment, and ad stay verification
* **Classification:** Privacy hardening and disclosure accuracy update.
* **Observed behavior:**
  1. `GeckoRuntimeManager.kt` disables Google Safe Browsing (`ContentBlocking.SafeBrowsing.NONE`, `safeBrowsingRealTimeEnabled(false)`, `safeBrowsingGlobalCacheEnabled(false)`) and writes `geckoview-privacy-config.yaml` via `configFilePath(...)` to set `toolkit.telemetry.enabled`, `toolkit.telemetry.unified`, `datareporting.healthreport.uploadEnabled`, `datareporting.policy.dataSubmissionEnabled`, and `browser.safebrowsing.*` to `false` (with `toolkit.telemetry.server: ""`). Because `FocusGramNavigationDelegate` restricts GeckoView to whitelisted Instagram/Meta hosts and hands external links to the system browser, disabling Safe Browsing in GeckoView eliminates `safebrowsing.googleapis.com` background syncs without exposing general browsing.
  2. `OnboardingScreen.kt` removes the `"zero external servers"` phrasing, and `fastlane/metadata/android/en-US/full_description.txt` explicitly discloses the startup `raw.githubusercontent.com` (`popup.json`) notice check (disableable in Settings) and links `https://focusgram.pages.dev` (also added to the `SettingsScreen.kt` About dialog).
  3. `AdsterraAdScreen.kt` (`standard` flavor only; excluded from `fdroid`) adds lifecycle stay-duration verification (`MIN_AD_STAY_MS = 4_000L`, `UNCLICKED_TIMER_HALT_SECONDS = 15`, `resolveAdVisitReturn`) and an early-return warning dialog without relaxing `allowFileAccess = false`, `allowContentAccess = false`, or `DisposableEffect` teardown.
* **Source basis:** `GeckoRuntimeManager.kt`, `OnboardingScreen.kt`, `SettingsScreen.kt`, `fastlane/metadata/android/en-US/full_description.txt`, and `app/src/standard/kotlin/.../AdsterraAdScreen.kt`.

#### FG-REL-09 — Independent Reels Session Timer, fail-closed auth state, and API/Lint hardening
* **Classification:** Local feature isolation, fail-closed authentication gating, and API-safety hardening.
* **Observed behavior:**
  1. `ReelsSessionPicker.kt`, `ReelsSessionExhaustedDialog.kt`, `FocusSettings.kt`, `SettingsRepository.kt`, and `FocusGramApp.kt` implement time- and reel-count-based Reels session limits using local Jetpack DataStore preferences and in-memory state, with zero external network requests or new permissions.
  2. `GeckoSessionManager.kt` initializes `isAuthenticated` to `false` (fail-closed) and requires `isAuthenticated && !isAuthUrl(url)` before injecting scripts or broadcasting settings; `UserScriptManager.kt` expands `isAuthPage()` to cover `/direct` and `/direct/inbox` login prompts.
  3. `ReelMessageDelegate.kt` returns `GeckoBundle` instead of `JSONObject` for reel-counter responses, and `fetch_interceptor.js` tightens ad `__typename` matching and returns the original unmodified `Response` when no items were filtered.
  4. `HapticHelper.kt` guards `VibrationEffect.EFFECT_TICK`, `EFFECT_CLICK`, and `EFFECT_HEAVY_CLICK` behind `Build.VERSION.SDK_INT >= Build.VERSION_CODES.R` (`InlinedApi`), redundant `minSdk < 26` checks (`ObsoleteSdkInt`) were removed, `DmNotificationManager.instance` is annotated `@SuppressLint("StaticFieldLeak")` (using `context.applicationContext`), and `AndroidManifest.xml` adds `tools:targetApi="tiramisu"` on `android:enableOnBackInvokedCallback`.
* **Source basis:** `ReelsSessionPicker.kt`, `ReelsSessionExhaustedDialog.kt`, `GeckoSessionManager.kt`, `UserScriptManager.kt`, `ReelMessageDelegate.kt`, `fetch_interceptor.js`, `HapticHelper.kt`, `DmNotificationManager.kt`, and `AndroidManifest.xml`.

---

## 5. OWASP MASVS v2.0 Compliance Matrix

**Important scope limitation:** The matrix below is retained from the earlier baseline review. Its verdicts are not a current MASVS compliance claim for version 3.1.1. The release delta review was narrower and identified the local Follow Insights storage and release-build concerns above; a full control-by-control assessment would be required for a current conformity statement.

| MASVS Identifier | Verification Requirement | Verified FocusGram Technical Mechanism | Compliance Verdict |
| :--- | :--- | :--- | :---: |
| **MASVS-STORAGE-1** | Sensitive data is protected from unauthorized access in local storage. | Hardware KeyStore AES-256 GCM encryption via `EncryptedSharedPreferences`. OS cloud backups and device extraction disabled via `data-extraction-rules.xml`. DM deduplication persists only SHA-256 hashes. DataStore and Room protected by Linux UID and SELinux DAC. | **COMPLIANT** |
| **MASVS-CRYPTO-1** | Standard cryptographic algorithms and secure primitives are used throughout. | AES-256 GCM authenticated encryption for app secrets. SHA-256 digests for PIN verification and notification deduplication. Zero custom ciphers. Documented residual risk regarding PIN KDF iteration count. | **COMPLIANT WITH RESIDUAL RISK** |
| **MASVS-CRYPTO-2** | Cryptographic verification is resistant to timing side-channel attacks. | Baseline source uses `java.security.MessageDigest.isEqual(...)` on equal-length digest buffers to avoid ordinary content-dependent early exit; no timing measurement was documented. | **BASELINE SOURCE REVIEW ONLY** |
| **MASVS-AUTH-1** | Biometric and local authentication mechanisms are implemented securely. | Uses AndroidX `BiometricPrompt` supporting `BIOMETRIC_STRONG` and `BIOMETRIC_WEAK` for UI gating. Chat Lock gates individual conversation routes. | **COMPLIANT** |
| **MASVS-NETWORK-1** | TLS network communication is enforced with modern cipher configurations. | Cleartext HTTP traffic is globally disabled in `network_security_config.xml`. GeckoView utilizes embedded NSS network stack. Ad container documents mixed-content requirement. | **COMPLIANT WITH DOCUMENTED SCOPE** |
| **MASVS-PLATFORM-1** | Minimal Android system permissions are requested and verified. | Storage and camera permissions are scoped strictly to user media upload/download workflows. `POST_NOTIFICATIONS` requested exclusively upon user opt-in. | **COMPLIANT** |
| **MASVS-PLATFORM-2** | Inter-component communications and embedded browser runtimes are isolated. | GeckoView navigation delegates enforce strict origin whitelists. Third-party ad WebViews disallow file/content access. External intents validate schemes and declare browsable category. | **COMPLIANT** |
| **MASVS-CODE-1** | Codebase builds cleanly with compiler safety checks and static analysis. | Clean compilation under Kotlin 2.0.21 and AGP 8.8.2. Zero Android Lint errors across all source sets. | **COMPLIANT** |
| **MASVS-RESILIENCE-1** | App handles exceptional conditions and hardware key corruption gracefully. | Self-healing KeyStore recovery block detects corrupted master keys and resets storage cleanly. | **COMPLIANT** |

---

## 6. Verification and Empirical Evidence

### 6.1 Automated Unit Tests
Executed for the current delta on January 2, 2027:
```text
./gradlew :app:testFdroidDebugUnitTest :app:testStandardDebugUnitTest
```
* **Result:** Gradle `BUILD SUCCESSFUL`.
* **Unit tests (`testStandardDebugUnitTest`):** 30 test suites, 216 tests, 0 failures, 0 errors, 0 skipped.
* **Unit tests (`testFdroidDebugUnitTest`):** 30 test suites, 216 tests, 0 failures, 0 errors, 0 skipped.
* This confirms the checked-in unit suite passed for both distribution flavors; it does not prove runtime behavior on a device or constitute penetration testing.

### 6.2 Android Lint
Executed for the current delta on January 2, 2027:
```text
./gradlew :app:lintFdroidDebug :app:lintStandardDebug
```
* **Full Debug Lint (`lintFdroidDebug`):** `BUILD SUCCESSFUL`, 0 errors, 110 warnings (`app/build/reports/lint-results-fdroidDebug.html`).
* **Full Debug Lint (`lintStandardDebug`):** `BUILD SUCCESSFUL`, 0 errors, 115 warnings (`app/build/reports/lint-results-standardDebug.html`).

### 6.3 Build and Artifact Verification
* Release APKs were not rebuilt in the January 2, 2027 delta. In the prior December 28, 2026 build (`assembleFdroidRelease` / `assembleStandardRelease`), binary inspection of `app/build/outputs/apk/fdroid/release/FocusGram-fdroid-v3.1.1-arm64-v8a-release.apk` confirmed zero `MainActivityPolaroid` manifest entries, zero Adsterra strings in DEX, and zero Adsterra domains in compiled XML resources (`standard` release APK retained them as intended).
* Note: `stripGeckoViewNonFreeClasses` still runs during `minify*WithR8` (Section 4.10, FG-REL-04). Clean-cache reproducibility on F-Droid builders and live device smoke testing were not performed here.

### 6.4 Verification Not Performed
No device-level dynamic test, network capture, current GeckoView advisory/CVE review, dependency checksum/provenance validation, or independent third-party assessment was performed for this update.

---

## 7. Attestation and Final Audit Conclusion

This document records a maintainer-directed, AI-assisted source review of the 3.1.1 release delta at commit `will replace once pushed`, plus passing unit-test tasks on both distribution flavors. It is not an independent security audit, penetration-test report, signed-artifact attestation, or claim of current OWASP MASVS compliance.

The reviewed delta makes Follow Insights an on-device feature, but its saved social-graph metadata is stored in the app-private Room database without database-level encryption; avatar hydration makes direct credential-free requests to Instagram CDNs. The extension's feature-enable defaults require cold-start validation. Separately, the minified release task mutates GeckoView archives in the shared Gradle cache, and the 3.1.0 GeckoView advisory status has not been assessed. The previous report's absolute statement of zero DOM queries on authentication pages was also incorrect; reviewed guards check for auth-control element presence but do not read those controls' values.

**Release assurance status: NOT COMPLETE.** Before treating the release as security-verified, address or formally accept the Gradle cache mutation risk, test opt-out behavior from a cold start, review GeckoView advisories and resolved dependency provenance, and build/inspect/sign the release artifact using a clean isolated cache. Update the user-facing privacy/retention disclosure for Follow Insights. The historical FG-SEC-01 through FG-SEC-08 remediations remain as previously documented but were not all re-tested against this release.
