/**
 * In-page WebExtension controller injected across web sessions at document_start.
 * Handles stealth request filtering, navigation bar trimming, viewport margin offsets,
 * client-side chat locking, and dynamic wellness guardrails.
 */

'use strict';

(function () {
    // Only execute in the top-level browsing context
    if (window !== window.top) return;

    const _rawConsole = window.console;
    const isDebugLogsEnabled = () => window.__FG_DEBUG__ === true;
    const console = {
        log: function () { if (isDebugLogsEnabled() && _rawConsole && _rawConsole.log) _rawConsole.log.apply(_rawConsole, arguments); },
        debug: function () { if (isDebugLogsEnabled() && _rawConsole && _rawConsole.debug) _rawConsole.debug.apply(_rawConsole, arguments); },
        info: function () { if (isDebugLogsEnabled() && _rawConsole && _rawConsole.info) _rawConsole.info.apply(_rawConsole, arguments); },
        warn: function () { if (_rawConsole && _rawConsole.warn) _rawConsole.warn.apply(_rawConsole, arguments); },
        error: function () { if (_rawConsole && _rawConsole.error) _rawConsole.error.apply(_rawConsole, arguments); }
    };

    function isNotesInboxLanding() {
        const path = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
        return path === '/direct' || path === '/direct/inbox';
    }

    // If running in the headless background direct message session, bail out immediately.
    // The background session only monitors incoming DMs via dm_watcher.js and must never
    // inject foreground UI bars, report URL changes, trigger theme changes, or hijack ports.
    try {
        const ua = navigator.userAgent || '';
        const href = (window.location.href || '').toLowerCase();
        if (ua.includes('FocusGramBgDm') || href.includes('focusgram_bg_dm=1') || href.includes('focusgram_bg_dm%3d1')) {
            return;
        }
    } catch (_) {}

    function postToNative(message) {
        if (!message) return;
        const isFollowBatch = message.action === 'followListBatch';
        const followMeta = isFollowBatch ? {
            listType: String(message.listType || ''),
            userCount: Array.isArray(message.users) ? message.users.length : 0
        } : null;
        try {
            if (typeof browser !== 'undefined' && browser.runtime) {
                // Deliver directly to Android from this tab's GeckoSession. The
                // background-port route remains a fallback for Gecko versions that
                // don't expose native messaging to content scripts.
                const forwardToBackground = function () {
                    if (typeof browser.runtime.sendMessage === 'function') {
                        browser.runtime.sendMessage(message).then(() => {
                            if (isFollowBatch) console.debug('[FocusGram Follow Insights] page forwarded through background', followMeta);
                        }).catch((error) => {
                            if (isFollowBatch) console.debug('[FocusGram Follow Insights] background forwarding failed', String(error && error.name || 'error'));
                        });
                    }
                };
                if (typeof browser.runtime.sendNativeMessage === 'function') {
                    try {
                        browser.runtime.sendNativeMessage('focusgram', message).then(() => {
                            if (isFollowBatch) console.debug('[FocusGram Follow Insights] native message sent', followMeta);
                        }).catch((error) => {
                            if (isFollowBatch) console.debug('[FocusGram Follow Insights] native messaging failed; trying background', String(error && error.name || 'error'));
                            forwardToBackground();
                        });
                    } catch (_) {
                        if (isFollowBatch) console.debug('[FocusGram Follow Insights] native messaging threw; trying background');
                        forwardToBackground();
                    }
                } else if (typeof browser.runtime.sendMessage === 'function') {
                    forwardToBackground();
                }
            }
        } catch (_) {}
    }

    // Content scripts run in an isolated world, so replacing navigator.clipboard
    // directly does not see calls made by Instagram itself. Install this bridge in
    // the page world at document_start using window.wrappedJSObject and exportFunction.
    // The page world only forwards text to Android; Android performs
    // the actual system-clipboard write through the native-message host.
    (function installPageClipboardBridge() {
        const bridgeType = 'focusgram:page-clipboard-copy';

        function sanitizeUrlsInText(raw) {
            if (!raw || typeof raw !== 'string') return raw;
            if (typeof currentSettings !== 'undefined' && currentSettings.sanitizeLinks === false) return raw;
            try {
                return raw.replace(/https?:\/\/[^\s"'<>]+/gi, function (match) {
                    try {
                        const u = new URL(match);
                        const trackingNames = [
                            'igsh', 'igshid', 'fbclid', 'ref', 'hl', 'taken-by',
                            'source_ve_path', 'ig_rid'
                        ];
                        let changed = false;
                        const params = new URLSearchParams(u.search);
                        const keys = Array.from(params.keys());
                        for (let i = 0; i < keys.length; i++) {
                            const k = keys[i];
                            const lowerK = k.toLowerCase().trim();
                            if (lowerK.startsWith('utm_') || trackingNames.includes(lowerK)) {
                                params.delete(k);
                                changed = true;
                            }
                        }
                        if (changed) {
                            const newSearch = params.toString();
                            u.search = newSearch ? ('?' + newSearch) : '';
                            return u.toString();
                        }
                    } catch (_) {}
                    return match;
                });
            } catch (_) {
                return raw;
            }
        }

        function isBareInstagramRootUrl(val) {
            if (!val || typeof val !== 'string') return false;
            try {
                const trimmed = val.trim();
                if (trimmed === 'https://www.instagram.com/' || trimmed === 'https://www.instagram.com' ||
                    trimmed === 'http://www.instagram.com/' || trimmed === 'http://www.instagram.com' ||
                    trimmed === 'https://instagram.com/' || trimmed === 'https://instagram.com') {
                    return true;
                }
                const u = new URL(trimmed);
                const host = u.hostname.toLowerCase();
                if (host === 'instagram.com' || host === 'www.instagram.com') {
                    const p = u.pathname.replace(/\/+$/, '');
                    if (p === '' || p === '/') return true;
                }
            } catch (_) {}
            return false;
        }

        let lastReportedText = '';
        let lastReportedTime = 0;

        function report(value) {
            if (value === null || value === undefined) return;
            const text = sanitizeUrlsInText(String(value));
            const trimmed = text.trim();
            if (!trimmed || isBareInstagramRootUrl(trimmed)) return;
            const now = Date.now();
            if (trimmed === lastReportedText && (now - lastReportedTime) < 1000) {
                return;
            }
            lastReportedText = trimmed;
            lastReportedTime = now;
            postToNative({ action: 'clipboardCopy', text: trimmed });
            try {
                window.location.href = 'focusgram-clipboard://copy?text=' + encodeURIComponent(trimmed);
            } catch (_) {}
        }

        window.addEventListener('message', function (event) {
            try {
                if (!event || !event.data) return;
                if (event.data.type === bridgeType || event.data.type === 'focusgram_clipboard_copy') {
                    if (typeof event.data.text === 'string' && event.data.text.trim()) {
                        report(event.data.text);
                    }
                }
            } catch (_) {}
        }, true);

        window.addEventListener('focusgram_clipboard_copy', function (event) {
            try {
                if (event && event.detail && typeof event.detail.text === 'string' && event.detail.text.trim()) {
                    report(event.detail.text);
                }
            } catch (_) {}
        }, true);

        const pageWin = window.wrappedJSObject || window;

        function hookClipboard(targetClipboard) {
            if (!targetClipboard) return;
            try {
                if (Object.prototype.hasOwnProperty.call(targetClipboard, '__focusgramPatched')) return;
                Object.defineProperty(targetClipboard, '__focusgramPatched', { value: true, configurable: true, writable: true });
            } catch (_) {}

            const bridgedWriteText = function (text) {
                try {
                    if (text !== null && text !== undefined) {
                        const s = String(text);
                        if (s.trim()) {
                            report(s);
                            try {
                                window.postMessage({ type: bridgeType, text: s }, '*');
                                window.postMessage({ type: 'focusgram_clipboard_copy', text: s }, '*');
                            } catch (_) {}
                            try {
                                window.dispatchEvent(new CustomEvent('focusgram_clipboard_copy', { detail: { text: s } }));
                            } catch (_) {}
                        }
                    }
                } catch (_) {}
                // Android writes the sanitized text. Suppress the page's original
                // write so its raw tracking URL cannot replace the cleaned clipboard.
                if (pageWin.Promise && typeof pageWin.Promise === 'function') {
                    return pageWin.Promise.resolve();
                }
                return Promise.resolve();
            };

            let exportedWriteText = bridgedWriteText;
            if (typeof exportFunction === 'function') {
                try {
                    exportedWriteText = exportFunction(bridgedWriteText, pageWin);
                } catch (_) {}
            }
            try {
                Object.defineProperty(targetClipboard, 'writeText', {
                    value: exportedWriteText,
                    configurable: true,
                    writable: true
                });
            } catch (_) {
                try { targetClipboard.writeText = exportedWriteText; } catch (_) {}
            }

            const bridgedWrite = function (items) {
                try {
                    if (items && items.length) {
                        for (let i = 0; i < items.length; i++) {
                            const item = items[i];
                            if (item && item.types && item.types.includes('text/plain')) {
                                item.getType('text/plain').then(function (blob) {
                                    return blob.text();
                                }).then(function (text) {
                                    if (text && text.trim()) {
                                        try {
                                            window.postMessage({ type: bridgeType, text: text }, '*');
                                        } catch (_) {}
                                    }
                                }).catch(function () {});
                            }
                        }
                    }
                } catch (_) {}
                // Native FocusGram writes sanitized content; prevent the raw page
                // clipboard payload from overwriting it.
                if (pageWin.Promise && typeof pageWin.Promise === 'function') {
                    return pageWin.Promise.resolve();
                }
                return Promise.resolve();
            };

            let exportedWrite = bridgedWrite;
            if (typeof exportFunction === 'function') {
                try {
                    exportedWrite = exportFunction(bridgedWrite, pageWin);
                } catch (_) {}
            }
            try {
                Object.defineProperty(targetClipboard, 'write', {
                    value: exportedWrite,
                    configurable: true,
                    writable: true
                });
            } catch (_) {
                try { targetClipboard.write = exportedWrite; } catch (_) {}
            }
        }

        function hookExecCommand(targetDoc) {
            if (!targetDoc || typeof targetDoc.execCommand !== 'function') return;
            try {
                if (Object.prototype.hasOwnProperty.call(targetDoc, '__focusgramExecPatched')) return;
                Object.defineProperty(targetDoc, '__focusgramExecPatched', { value: true, configurable: true, writable: true });
            } catch (_) {}

            const origExec = targetDoc.execCommand;
            const bridgedExec = function (cmd) {
                if (String(cmd).toLowerCase() === 'copy') {
                    try {
                        let text = '';
                        if (pageWin.document && pageWin.document.activeElement) {
                            const active = pageWin.document.activeElement;
                            if (active.tagName === 'INPUT' || active.tagName === 'TEXTAREA') {
                                text = active.value || '';
                            }
                        }
                        if (!text && pageWin.getSelection) {
                            const sel = pageWin.getSelection();
                            if (sel) text = sel.toString();
                        }
                        if (text) {
                            try {
                                window.postMessage({ type: bridgeType, text: text }, '*');
                            } catch (_) {}
                            report(text);
                        }
                    } catch (_) {}
                    return true;
                }
                return origExec.apply(this, arguments);
            };

            let exportedExec = bridgedExec;
            if (typeof exportFunction === 'function') {
                try {
                    exportedExec = exportFunction(bridgedExec, pageWin);
                } catch (_) {}
            }
            try {
                Object.defineProperty(targetDoc, 'execCommand', {
                    value: exportedExec,
                    configurable: true,
                    writable: true
                });
            } catch (_) {
                try { targetDoc.execCommand = exportedExec; } catch (_) {}
            }
        }

        function hookDataTransfer(proto) {
            if (!proto || typeof proto.setData !== 'function') return;
            try {
                if (Object.prototype.hasOwnProperty.call(proto, '__fgSetDataPatched')) return;
                Object.defineProperty(proto, '__fgSetDataPatched', { value: true, configurable: true, writable: true });
            } catch (_) {}

            const origSetData = proto.setData;
            const bridgedSetData = function (format, data) {
                try {
                    if (data && (!format || String(format).toLowerCase().includes('text'))) {
                        const s = String(data);
                        try {
                            window.postMessage({ type: bridgeType, text: s }, '*');
                        } catch (_) {}
                        report(s);
                    }
                } catch (_) {}
                return origSetData.apply(this, arguments);
            };

            let exportedSetData = bridgedSetData;
            if (typeof exportFunction === 'function') {
                try {
                    exportedSetData = exportFunction(bridgedSetData, pageWin);
                } catch (_) {}
            }
            try {
                Object.defineProperty(proto, 'setData', {
                    value: exportedSetData,
                    configurable: true,
                    writable: true
                });
            } catch (_) {
                try { proto.setData = exportedSetData; } catch (_) {}
            }
        }

        function hookShare(targetNav) {
            if (!targetNav || typeof targetNav.share !== 'function') return;
            try {
                if (Object.prototype.hasOwnProperty.call(targetNav, '__fgSharePatched')) return;
                Object.defineProperty(targetNav, '__fgSharePatched', { value: true, configurable: true, writable: true });
            } catch (_) {}

            const origShare = targetNav.share;
            const bridgedShare = function (data) {
                try {
                    if (data) {
                        const val = data.url || data.text || '';
                        if (val) {
                            const s = String(val);
                            try {
                                window.postMessage({ type: bridgeType, text: s }, '*');
                            } catch (_) {}
                            report(s);
                        }
                    }
                } catch (_) {}
                return origShare.apply(this, arguments);
            };

            let exportedShare = bridgedShare;
            if (typeof exportFunction === 'function') {
                try {
                    exportedShare = exportFunction(bridgedShare, pageWin);
                } catch (_) {}
            }
            try {
                Object.defineProperty(targetNav, 'share', {
                    value: exportedShare,
                    configurable: true,
                    writable: true
                });
            } catch (_) {
                try { targetNav.share = exportedShare; } catch (_) {}
            }
        }

        function applyHooks() {
            try {
                if (pageWin.navigator && pageWin.navigator.clipboard) {
                    hookClipboard(pageWin.navigator.clipboard);
                }
                if (pageWin.Clipboard && pageWin.Clipboard.prototype) {
                    hookClipboard(pageWin.Clipboard.prototype);
                }
                if (pageWin.document) {
                    hookExecCommand(pageWin.document);
                }
                if (pageWin.Document && pageWin.Document.prototype) {
                    hookExecCommand(pageWin.Document.prototype);
                }
                if (pageWin.DataTransfer && pageWin.DataTransfer.prototype) {
                    hookDataTransfer(pageWin.DataTransfer.prototype);
                }
                if (pageWin.navigator) {
                    hookShare(pageWin.navigator);
                }
            } catch (_) {}
        }

        applyHooks();
        if (document.readyState === 'loading') {
            document.addEventListener('DOMContentLoaded', applyHooks);
        }
        window.addEventListener('load', applyHooks);

        const handleCopy = function (event) {
            try {
                if (event && event.clipboardData) {
                    const cd = event.clipboardData;
                    const origSet = cd.setData;
                    if (typeof origSet === 'function' && !cd.__fgSetDataHooked) {
                        cd.__fgSetDataHooked = true;
                        cd.setData = function (format, data) {
                            try {
                                if (data && (!format || String(format).toLowerCase().includes('text'))) {
                                    report(String(data));
                                }
                            } catch (_) {}
                            return origSet.apply(this, arguments);
                        };
                    }
                }
                let text = '';
                if (window.getSelection) {
                    const sel = window.getSelection();
                    if (sel) text = sel.toString();
                }
                if (!text && pageWin.getSelection) {
                    const sel = pageWin.getSelection();
                    if (sel) text = sel.toString();
                }
                if (!text && document.activeElement && (document.activeElement.tagName === 'INPUT' || document.activeElement.tagName === 'TEXTAREA')) {
                    text = document.activeElement.value || '';
                }
                if (text) report(text);
            } catch (_) {}
        };
        document.addEventListener('copy', handleCopy, true);
        window.addEventListener('copy', handleCopy, true);
        if (pageWin !== window) {
            try {
                pageWin.document.addEventListener('copy', handleCopy, true);
                pageWin.addEventListener('copy', handleCopy, true);
            } catch (_) {}
        }
    })();

    function isBareInstagramRootUrl(val) {
        if (!val || typeof val !== 'string') return true;
        try {
            const trimmed = val.trim();
            if (!trimmed) return true;
            const base = trimmed.split('?')[0].split('#')[0].replace(/\/+$/, '');
            if (base === 'https://www.instagram.com' || base === 'http://www.instagram.com' ||
                base === 'https://instagram.com' || base === 'http://instagram.com' ||
                base === '') {
                return true;
            }
            const u = new URL(trimmed);
            const host = u.hostname.toLowerCase();
            if (host === 'instagram.com' || host === 'www.instagram.com') {
                const p = u.pathname.replace(/\/+$/, '');
                if (p === '' || p === '/') return true;
            }
        } catch (_) {}
        return false;
    }

    function extractUrlFromDialog(dialog) {
        if (!dialog) return '';
        try {
            const inputs = dialog.querySelectorAll('input, textarea');
            for (let i = 0; i < inputs.length; i++) {
                const inp = inputs[i];
                const val = (inp.value || inp.getAttribute('value') || inp.placeholder || '').trim();
                if (val && !isBareInstagramRootUrl(val)) {
                    if (val.includes('/p/') || val.includes('/reel/') || val.includes('/reels/') || val.includes('/stories/') || val.includes('instagram.com/')) {
                        return val;
                    }
                }
            }
            const links = dialog.querySelectorAll('a[href*="/p/"], a[href*="/reel/"], a[href*="/reels/"], a[href*="/stories/"], a[href*="instagram.com/"]');
            for (let i = 0; i < links.length; i++) {
                const h = (links[i].href || links[i].getAttribute('href') || '').trim();
                if (h && !isBareInstagramRootUrl(h)) {
                    return h;
                }
            }
            const html = dialog.innerHTML || '';
            const match = html.match(/https?:\/\/(?:www\.)?instagram\.com\/(?:p|reel|reels|stories)\/[A-Za-z0-9_-]+(?:\/[^\s"'<>]*)?/i);
            if (match && match[0] && !isBareInstagramRootUrl(match[0])) {
                return match[0];
            }
            const text = dialog.textContent || '';
            const textMatch = text.match(/https?:\/\/[^\s"'<>]+/i);
            if (textMatch && textMatch[0] && !isBareInstagramRootUrl(textMatch[0])) {
                return textMatch[0];
            }
        } catch (_) {}
        return '';
    }

    let lastActiveMediaUrl = '';
    let lastActiveMediaTimestamp = 0;

    ['pointerdown', 'touchstart', 'mousedown'].forEach(function (evt) {
        document.addEventListener(evt, function (e) {
            try {
                const target = e.target;
                if (!target) return;
                const article = target.closest('article, [role="article"], div[data-testid*="post"]');
                if (article) {
                    const link = article.querySelector('a[href*="/p/"], a[href*="/reel/"], a[href*="/reels/"]');
                    if (link && link.href) {
                        const clean = link.href.split('?')[0].replace(/\/comments\/?.*$/, '/');
                        if (!isBareInstagramRootUrl(clean)) {
                            lastActiveMediaUrl = clean;
                            lastActiveMediaTimestamp = Date.now();
                        }
                    }
                }
            } catch (_) {}
        }, { capture: true, passive: true });
    });

    const AUTH_PREFIXES = [
        '/accounts/login',
        '/accounts/emailsignup',
        '/accounts/signup',
        '/accounts/two_factor',
        '/accounts/password',
        '/accounts/suspended',
        '/accounts/challenge',
        '/login',
        '/signup',
        '/two_factor',
        '/challenge',
        '/onetap',
        '/privacy'
    ];

    function isAuthPage() {
        try {
            const host = (window.location.hostname || '').toLowerCase();
            if (host.includes('facebook.com') || host.includes('accountscenter.') || host.includes('meta.com')) {
                return true;
            }
            const path = (window.location.pathname || '').toLowerCase();
            for (let i = 0; i < AUTH_PREFIXES.length; i++) {
                if (path.startsWith(AUTH_PREFIXES[i])) {
                    return true;
                }
            }
            if (document.getElementById('loginForm') ||
                document.querySelector('form[action*="login"], form[action*="signup"], form input[type="password"], input[name="password"]')) {
                return true;
            }
        } catch (_) {}
        return false;
    }

    function hasUnauthenticatedLandingControls() {
        try {
            if (document.querySelector('a[href*="/accounts/login"], a[href*="/accounts/emailsignup"], a[href*="/accounts/signup"]')) {
                return true;
            }
            const controls = document.querySelectorAll('button, [role="button"]');
            for (let i = 0; i < controls.length; i++) {
                const text = (controls[i].textContent || '').trim().toLowerCase().replace(/\s+/g, ' ');
                if (/^(?:log\s*in|sign\s*up|open\s+instagram|create\s+new\s+account|use\s+the\s+instagram\s+app)$/.test(text)) {
                    return true;
                }
            }
        } catch (_) {}
        return false;
    }

    function isUnauthenticatedLandingSplash() {
        try {
            const path = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
            if (path !== '/' && path !== '/direct' && path !== '/direct/inbox') return false;
            if (document.getElementById('loginForm') ||
                document.querySelector('form[action*="login"], form[action*="signup"], form input[type="password"], input[name="password"]')) {
                return false;
            }
            const hasExplicitLoginControls = hasUnauthenticatedLandingControls();
            const hasStrongAuthDom = !!document.querySelector(
                'svg[aria-label="New post"], svg[aria-label="Notifications"], svg[aria-label="Activity Feed"], ' +
                'a[href*="/direct/t/"], img[alt*="profile picture" i]'
            );
            // Logged-out landing renders an <article> + bottom <nav>, so explicit login/signup buttons take precedence.
            if (hasExplicitLoginControls && !hasStrongAuthDom) {
                return true;
            }
            if (hasStrongAuthDom || document.querySelector('svg[aria-label="Home"], svg[aria-label="Direct"], svg[aria-label="Messages"], svg[aria-label="Search"], svg[aria-label="Explore"], svg[aria-label="Reels"], a[href*="/direct/inbox"], a[href*="/explore/"]')) {
                return false;
            }
            const bodyText = (document.body?.innerText || '').trim();
            const hasMetaElement = !!document.querySelector('svg[aria-label*="meta" i], img[alt*="meta" i], [aria-label*="from meta" i]');
            const hasLanguageSelect = !!document.querySelector('select[aria-label*="language" i], footer select');
            if (!bodyText && !hasMetaElement && !hasLanguageSelect) return false;
            const hasSvgLogoFallback = bodyText.length <= 200 && /\bfrom\b/i.test(bodyText) && (!!document.querySelector('svg') || /\benglish\b/i.test(bodyText));
            const hasMetaFooter = /from\s+meta/i.test(bodyText) || (hasMetaElement && (/\bfrom\b/i.test(bodyText) || hasLanguageSelect)) || (hasLanguageSelect && /\bfrom\b/i.test(bodyText)) || hasSvgLogoFallback;
            const hasLoginPrompt = /\b(log\s*in|sign\s*up|create\s+new\s+account|open\s+(?:the\s+)?app|open\s+instagram|use\s+the\s+instagram\s+app|share\s+everyday\s+moments)\b/i.test(bodyText);
            return hasMetaFooter || hasLoginPrompt;
        } catch (_) {}
        return false;
    }

    function redirectSplashToLoginIfNeeded() {
        if (window.__fgRedirectedSplashToLogin) return false;
        if (!isUnauthenticatedLandingSplash()) return false;
        window.__fgRedirectedSplashToLogin = true;
        postToNative({ action: 'authStateChanged', isAuthenticated: false, isAuthPage: true, url: window.location.href });
        window.location.replace('https://www.instagram.com/accounts/login/?mtn');
        return true;
    }

    function hasAuthenticatedDom() {
        try {
            if (isAuthPage() || isUnauthenticatedLandingSplash()) return false;
            return !!document.querySelector(
                'svg[aria-label="Home"], svg[aria-label="Direct"], svg[aria-label="Messages"], ' +
                'svg[aria-label="Search"], svg[aria-label="Explore"], svg[aria-label="New post"], ' +
                'svg[aria-label="Reels"], svg[aria-label="Notifications"], svg[aria-label="Activity Feed"], ' +
                'a[href*="/direct/t/"], a[href*="/explore/"], img[alt*="profile picture" i], ' +
                '[role="grid"], [role="list"]'
            );
        } catch (_) {
            return false;
        }
    }

    let lastReportedAuthState = null;
    function reportAuthState(isAuthenticated, isAuth) {
        const key = `${!!isAuthenticated}:${!!isAuth}`;
        if (lastReportedAuthState === key) return;
        lastReportedAuthState = key;
        postToNative({ action: 'authStateChanged', isAuthenticated: !!isAuthenticated, isAuthPage: !!isAuth, url: window.location.href });
    }

    // Absolute black-box boundary: if on any auth/login page,
    // do NOT touch the DOM, do NOT inject styles, do NOT install interceptors.
    if (isAuthPage()) {
        reportAuthState(false, true);
        let authCheckInterval = setInterval(() => {
            if (isAuthPage()) return;
            if (isUnauthenticatedLandingSplash()) {
                clearInterval(authCheckInterval);
                redirectSplashToLoginIfNeeded();
                return;
            }
            if (hasAuthenticatedDom()) {
                clearInterval(authCheckInterval);
                reportAuthState(true, false);
                window.location.reload();
            }
        }, 1000);
        return;
    } else if (isUnauthenticatedLandingSplash()) {
        reportAuthState(false, true);
        redirectSplashToLoginIfNeeded();
        return;
    } else if (hasAuthenticatedDom()) {
        reportAuthState(true, false);
    }

    // Re-verify login form, unauthenticated splash, or confirmed authenticated DOM once hydrated.
    const scheduleRootAuthRecheck = () => {
        if (isAuthPage()) {
            reportAuthState(false, true);
            return;
        }
        if (redirectSplashToLoginIfNeeded()) return;
        if (hasAuthenticatedDom()) {
            reportAuthState(true, false);
        }
        setTimeout(() => {
            if (isAuthPage()) {
                reportAuthState(false, true);
                return;
            }
            if (!redirectSplashToLoginIfNeeded() && hasAuthenticatedDom()) {
                reportAuthState(true, false);
            }
        }, 700);
        setTimeout(() => {
            if (!isAuthPage() && !redirectSplashToLoginIfNeeded() && hasAuthenticatedDom()) {
                reportAuthState(true, false);
            }
        }, 1800);
    };

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', scheduleRootAuthRecheck, { once: true });
    } else {
        scheduleRootAuthRecheck();
    }
    window.addEventListener('load', scheduleRootAuthRecheck, { once: true });
    window.addEventListener('pageshow', scheduleRootAuthRecheck);
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) scheduleRootAuthRecheck();
    });

    console.log('[FocusGram] In-page controller initialized.');

    // Anti-flash style injected at document_start.
    try {
        const immediateStyle = document.createElement('style');
        immediateStyle.id = 'focusgram-immediate-nav-hide';
        immediateStyle.textContent = `
            [data-fg-hide],
            [data-fg-hide="1"],
            div[data-focusgram-hidden-bottom-bar="true"],
            nav[role="navigation"]:has(a[href*="/explore/"]),
            div[role="navigation"]:has(a[href*="/explore/"]),
            footer[role="contentinfo"]:has(a[href*="/explore/"]) {
                display: none !important;
                visibility: hidden !important;
                height: 0 !important;
                min-height: 0 !important;
                max-height: 0 !important;
                overflow: hidden !important;
                opacity: 0 !important;
                pointer-events: none !important;
            }
        `;
        (document.head || document.documentElement).appendChild(immediateStyle);
    } catch (_) {}

    let currentSettings = {
        noAds: true,
        noStories: false,
        noReels: false,
        blurExplore: false,
        blurReels: false,
        blurFeed: false,
        unblurMode: 'tap',
        tapToUnblur: true,
        hideLikeCounts: false,
        hideFollowerCounts: false,
        hideSuggestedPosts: false,
        hideShopTab: false,
        hideNotesTray: false,
        hideFeedPosts: false,
        minimalMode: false,
        noAutoplay: false,
        grayscale: false,
        videoDownloadEnabled: false,
        storySearchEnabled: true,
        customBioFontsEnabled: true,
        followTrackerEnabled: true,
        dmExtendedFileUploadEnabled: true,
        sanitizeLinks: true,
        ghostModeEnabled: false,
        ghostHideStorySeen: true,
        ghostHideDirectSeen: true,
        ghostHideTypingIndicator: true
    };

    function setupGhostModeInterceptors() {
        const GHOST_SCRIPT_ID = 'focusgram-ghost-interceptor';
        if (document.getElementById(GHOST_SCRIPT_ID)) return;

        const script = document.createElement('script');
        script.id = GHOST_SCRIPT_ID;
        script.textContent = `
        (function() {
            window.__focusgramGhostSettings = {
                enabled: false,
                hideStorySeen: true,
                hideDirectSeen: true,
                hideTyping: true
            };

            window.__fgFilterConfig = {
                blockAds: true,
                blockSponsored: true,
                blockSuggested: false,
                blockVideos: false,
                blockAutoplay: false,
                storySearchEnabled: true,
                customBioFontsEnabled: true
            };

            // HTML5 video autoplay interception
            const allowedVideos = new WeakSet();
            let lastTrustedDmTapMs = 0;

            function isReelVideo() {
                try {
                    const path = (window.location.pathname || '').toLowerCase();
                    return path.startsWith('/reel') || path.includes('/reel');
                } catch (_) {
                    return false;
                }
            }

            function isDirectThreadPath() {
                try {
                    const path = (window.location.pathname || '').toLowerCase();
                    return path.startsWith('/direct/t/') || path.startsWith('/direct/threads/');
                } catch (_) {
                    return false;
                }
            }

            function isUserOpenedMediaPlayer(videoEl) {
                if (!videoEl) return false;
                try {
                    if (videoEl.closest && videoEl.closest('[role="dialog"], [aria-modal="true"]')) {
                        return true;
                    }
                    // Reels/videos tapped in private DM threads often mount asynchronously
                    // inside a full-screen player or inline thread player without changing URL.
                    if (isDirectThreadPath() && (Date.now() - lastTrustedDmTapMs) < 8000) {
                        return true;
                    }
                } catch (_) {}
                return false;
            }

            function shouldBlockAutoplay(videoEl) {
                if (isReelVideo()) return false;
                // If "Block Reels & Short Videos" is active, always block home feed autoplay
                const isHome = (window.location.pathname === '/' || window.location.pathname === '' || document.documentElement.hasAttribute('data-fg-feed'));
                if (isHome && currentSettings.noReels) {
                    return true;
                }
                if (isUserOpenedMediaPlayer(videoEl)) {
                    return false;
                }
                if (window.__fgFilterConfig && typeof window.__fgFilterConfig.blockAutoplay === 'boolean') {
                    return window.__fgFilterConfig.blockAutoplay;
                }
                return currentSettings.noAutoplay !== false;
            }

            if (window.HTMLVideoElement && HTMLVideoElement.prototype.play) {
                const origPlay = HTMLVideoElement.prototype.play;
                HTMLVideoElement.prototype.play = function() {
                    try {
                        if (window.__fgMediaPaused) {
                            this.removeAttribute('autoplay');
                            this.autoplay = false;
                            this.pause();
                            return Promise.resolve();
                        }
                        if (!shouldBlockAutoplay(this) || allowedVideos.has(this)) {
                            return origPlay.apply(this, arguments);
                        }
                        this.removeAttribute('autoplay');
                        this.autoplay = false;
                        this.pause();
                        return Promise.resolve();
                    } catch (_) {
                        return origPlay.apply(this, arguments);
                    }
                };

                ['click', 'pointerup'].forEach(function(eventType) {
                    document.addEventListener(eventType, function(e) {
                        if (!e.isTrusted) return;
                        if (isDirectThreadPath()) {
                            lastTrustedDmTapMs = Date.now();
                        }
                        if (!isDirectThreadPath() && e.target.closest('button[aria-label="Like"], button[aria-label="Comment"], button[aria-label="Share"], a[role="link"]:not(:has(video))')) return;
                        // If "Block Reels & Short Videos" is active, do not allow manual tap-to-play on home feed
                        const isHome = (window.location.pathname === '/' || window.location.pathname === '' || document.documentElement.hasAttribute('data-fg-feed'));
                        if (isHome && currentSettings.noReels) {
                            return;
                        }
                        const v = e.target.tagName === 'VIDEO' ? e.target : (e.target.closest('video') || (e.target.querySelector ? e.target.querySelector('video') : null));
                        if (v) {
                            allowedVideos.add(v);
                            try { origPlay.apply(v); } catch (_) {}
                        }
                    }, true);
                });
            }

            // Clipboard bridge: intercept copy events and navigator.clipboard.writeText so copied links reach Android system clipboard
            (function setupClipboardBridge() {
                function sanitizeUrlsInText(raw) {
                    if (!raw || typeof raw !== 'string') return raw;
                    if (window.__FOCUSGRAM_CONFIG__ && window.__FOCUSGRAM_CONFIG__.sanitizeLinks === false) return raw;
                    try {
                        return raw.replace(/https?:\/\/[^\s"'<>]+/gi, function (match) {
                            try {
                                const u = new URL(match);
                                const trackingNames = [
                                    'igsh', 'igshid', 'fbclid', 'ref', 'hl', 'taken-by',
                                    'source_ve_path', 'ig_rid'
                                ];
                                let changed = false;
                                const params = new URLSearchParams(u.search);
                                const keys = Array.from(params.keys());
                                for (let i = 0; i < keys.length; i++) {
                                    const k = keys[i];
                                    const lowerK = k.toLowerCase().trim();
                                    if (lowerK.startsWith('utm_') || trackingNames.includes(lowerK)) {
                                        params.delete(k);
                                        changed = true;
                                    }
                                }
                                if (changed) {
                                    const newSearch = params.toString();
                                    u.search = newSearch ? ('?' + newSearch) : '';
                                    return u.toString();
                                }
                            } catch (_) {}
                            return match;
                        });
                    } catch (_) {
                        return raw;
                    }
                }

                function isBareInstagramRootUrl(val) {
                    if (!val || typeof val !== 'string') return false;
                    try {
                        const trimmed = val.trim();
                        if (trimmed === 'https://www.instagram.com/' || trimmed === 'https://www.instagram.com' ||
                            trimmed === 'http://www.instagram.com/' || trimmed === 'http://www.instagram.com' ||
                            trimmed === 'https://instagram.com/' || trimmed === 'https://instagram.com') {
                            return true;
                        }
                        const u = new URL(trimmed);
                        const host = u.hostname.toLowerCase();
                        if (host === 'instagram.com' || host === 'www.instagram.com') {
                            const p = u.pathname.replace(/\/+$/, '');
                            if (p === '' || p === '/') return true;
                        }
                    } catch (_) {}
                    return false;
                }

                let lastInPageCopy = '';
                let lastInPageCopyTime = 0;
                function forwardToNative(raw) {
                    if (raw === null || raw === undefined) return;
                    const text = sanitizeUrlsInText(String(raw));
                    const trimmed = text.trim();
                    if (!trimmed || isBareInstagramRootUrl(trimmed)) return;
                    const now = Date.now();
                    if (trimmed === lastInPageCopy && (now - lastInPageCopyTime) < 1000) {
                        return;
                    }
                    lastInPageCopy = trimmed;
                    lastInPageCopyTime = now;
                    try {
                        window.postMessage({ type: 'focusgram:page-clipboard-copy', text: trimmed }, '*');
                        window.postMessage({ type: 'focusgram_clipboard_copy', text: trimmed }, '*');
                    } catch (_) {}
                    try {
                        window.dispatchEvent(new CustomEvent('focusgram_clipboard_copy', { detail: { text: trimmed } }));
                    } catch (_) {}
                    try {
                        window.location.href = 'focusgram-clipboard://copy?text=' + encodeURIComponent(trimmed);
                    } catch (_) {}
                }

                function extractUrlFromDialog(dialog) {
                    if (!dialog) return '';
                    try {
                        const inputs = dialog.querySelectorAll('input, textarea');
                        for (let i = 0; i < inputs.length; i++) {
                            const inp = inputs[i];
                            const val = (inp.value || inp.getAttribute('value') || inp.placeholder || '').trim();
                            if (val && !isBareInstagramRootUrl(val)) {
                                if (val.includes('/p/') || val.includes('/reel/') || val.includes('/reels/') || val.includes('/stories/') || val.includes('instagram.com/')) {
                                    return val;
                                }
                            }
                        }
                        const links = dialog.querySelectorAll('a[href*="/p/"], a[href*="/reel/"], a[href*="/reels/"], a[href*="/stories/"], a[href*="instagram.com/"]');
                        for (let i = 0; i < links.length; i++) {
                            const h = (links[i].href || links[i].getAttribute('href') || '').trim();
                            if (h && !isBareInstagramRootUrl(h)) {
                                return h;
                            }
                        }
                        const html = dialog.innerHTML || '';
                        const match = html.match(/https?:\/\/(?:www\.)?instagram\.com\/(?:p|reel|reels|stories)\/[A-Za-z0-9_-]+(?:\/[^\s"'<>]*)?/i);
                        if (match && match[0] && !isBareInstagramRootUrl(match[0])) {
                            return match[0];
                        }
                        const text = dialog.textContent || '';
                        const textMatch = text.match(/https?:\/\/[^\s"'<>]+/i);
                        if (textMatch && textMatch[0] && !isBareInstagramRootUrl(textMatch[0])) {
                            return textMatch[0];
                        }
                    } catch (_) {}
                    return '';
                }

                function transformLinkModal() {
                    try {
                        const dialogs = document.querySelectorAll('div[role="dialog"]');
                        if (!dialogs || dialogs.length === 0) return;

                        let linkDialog = null;
                        const otherDialogs = [];

                        for (let i = 0; i < dialogs.length; i++) {
                            const d = dialogs[i];
                            const input = d.querySelector('input[type="text"], input:not([type]), input[readonly], textarea');
                            const dText = (d.textContent || '').toLowerCase();
                            let isLinkModal = false;
                            if (input) {
                                const val = (input.value || input.getAttribute('value') || '').toLowerCase();
                                if (val.includes('instagram.com') || val.startsWith('http') || val.length > 5) {
                                    isLinkModal = true;
                                }
                            }
                            if (!isLinkModal) {
                                if (dText.includes('select post link') || 
                                    dText.includes('select profile link') || 
                                    dText.includes('select link') || 
                                    dText.includes('select text') || 
                                    (input && dText.includes('select'))) {
                                    isLinkModal = true;
                                }
                            }
                            if (!isLinkModal) {
                                const btns = d.querySelectorAll('button, [role="button"]');
                                for (let b = 0; b < btns.length; b++) {
                                    const txt = (btns[b].textContent || '').toLowerCase().trim();
                                    if (txt.includes('select') || txt.includes('auswählen') || txt.includes('seleccionar')) {
                                        isLinkModal = true;
                                        break;
                                    }
                                }
                            }
                            if (isLinkModal) {
                                linkDialog = d;
                            } else {
                                otherDialogs.push(d);
                            }
                        }

                        if (linkDialog) {
                            // 1. Hide the background "Share to..." or 3-dots action sheet completely so it doesn't appear beside/behind it
                            for (let j = 0; j < otherDialogs.length; j++) {
                                try {
                                    const od = otherDialogs[j];
                                    od.style.setProperty('display', 'none', 'important');
                                    const pres = od.closest('[role="presentation"]');
                                    if (pres && pres !== linkDialog.closest('[role="presentation"]')) {
                                        pres.style.setProperty('display', 'none', 'important');
                                    }
                                } catch (_) {}
                            }

                            // Also hide any floating share sheets or backdrops that are beside it
                            const shareSheets = document.querySelectorAll('div[aria-label*="Share" i], div[aria-label*="Share to" i]');
                            for (let s = 0; s < shareSheets.length; s++) {
                                const sheet = shareSheets[s];
                                if (sheet !== linkDialog && !sheet.contains(linkDialog)) {
                                    sheet.style.setProperty('display', 'none', 'important');
                                }
                            }

                            // 2. Elevate link dialog and presentation wrapper to topmost z-index
                            const pres = linkDialog.closest('[role="presentation"]') || linkDialog;
                            pres.style.setProperty('z-index', '2147483647', 'important');
                            linkDialog.style.setProperty('position', 'fixed', 'important');
                            linkDialog.style.setProperty('top', '50%', 'important');
                            linkDialog.style.setProperty('left', '50%', 'important');
                            linkDialog.style.setProperty('transform', 'translate(-50%, -50%)', 'important');
                            linkDialog.style.setProperty('z-index', '2147483647', 'important');

                            // 3. Compact modern modal styling (reduce size)
                            linkDialog.style.setProperty('max-width', '320px', 'important');
                            linkDialog.style.setProperty('width', '88%', 'important');
                            linkDialog.style.setProperty('max-height', '70vh', 'important');
                            linkDialog.style.setProperty('border-radius', '20px', 'important');
                            linkDialog.style.setProperty('box-shadow', '0 12px 36px rgba(0, 0, 0, 0.6)', 'important');
                            linkDialog.style.setProperty('margin', '0', 'important');

                            // 4. Change "Select Post Link" / "Select text" button to "Copy" and auto-copy on click
                            const btns = linkDialog.querySelectorAll('button, [role="button"]');
                            for (let b = 0; b < btns.length; b++) {
                                const btn = btns[b];
                                const txt = (btn.textContent || '').toLowerCase().trim();
                                const isSelectBtn = txt.includes('select post link') ||
                                                    txt.includes('select profile link') ||
                                                    txt.includes('select link') ||
                                                    txt.includes('select text') ||
                                                    txt.includes('select') ||
                                                    txt.includes('text auswählen') ||
                                                    txt.includes('seleccionar texto') ||
                                                    txt.includes('sélectionner le texte') ||
                                                    txt.includes('seleziona testo') ||
                                                    txt.includes('auswählen') ||
                                                    txt.includes('seleccionar') ||
                                                    btn.getAttribute('data-fg-transformed') === 'true';

                                const isClose = (btn.getAttribute('aria-label') || '').toLowerCase().includes('close') || 
                                                txt === 'cancel' || txt === 'close' || txt === '✕' || txt === '×';

                                if (isSelectBtn && !isClose && btn.getAttribute('data-fg-transformed') !== 'true') {
                                    btn.setAttribute('data-fg-transformed', 'true');
                                    btn.textContent = 'Copy';
                                    btn.style.setProperty('font-weight', '600', 'important');
                                    btn.style.setProperty('cursor', 'pointer', 'important');
                                    btn.style.setProperty('background-color', '#0095f6', 'important');
                                    btn.style.setProperty('color', '#ffffff', 'important');
                                    btn.style.setProperty('border-radius', '8px', 'important');

                                    btn.addEventListener('click', function (e) {
                                        e.preventDefault();
                                        e.stopPropagation();

                                        let urlToCopy = extractUrlFromDialog(linkDialog);
                                        if (!urlToCopy || isBareInstagramRootUrl(urlToCopy)) {
                                            if (lastActiveMediaUrl && !isBareInstagramRootUrl(lastActiveMediaUrl)) {
                                                urlToCopy = lastActiveMediaUrl;
                                            }
                                        }
                                        if (!urlToCopy || isBareInstagramRootUrl(urlToCopy)) {
                                            const path = window.location.pathname || '';
                                            if (path.startsWith('/p/') || path.startsWith('/reel/')) {
                                                urlToCopy = window.location.href;
                                            }
                                        }

                                        if (urlToCopy && !isBareInstagramRootUrl(urlToCopy)) {
                                            forwardToNative(urlToCopy);
                                            btn.textContent = 'Copied!';
                                            btn.style.setProperty('background-color', '#10b981', 'important');
                                            btn.style.setProperty('color', '#ffffff', 'important');

                                            setTimeout(function () {
                                                try {
                                                    const closeBtn = linkDialog.querySelector('button[aria-label="Close"], svg[aria-label="Close"]')?.closest('button');
                                                    if (closeBtn) {
                                                        closeBtn.click();
                                                    } else {
                                                        pres.remove();
                                                    }
                                                } catch (_) {
                                                    try { pres.remove(); } catch (_) {}
                                                }
                                            }, 300);
                                        }
                                    }, true);
                                }
                            }
                        }
                    } catch (_) {}
                }

                let lastActiveMediaUrl = '';
                let lastActiveDmText = '';
                let lastActiveDmTimestamp = 0;

                function isDmActionSheet(el) {
                    if (!el) return false;
                    return !!el.closest('[role="dialog"], [role="menu"], [role="menuitem"], ul[role="menu"]');
                }

                function captureDmText(e) {
                    try {
                        const target = e.target;
                        if (!target || isDmActionSheet(target)) return;

                        const dirAuto = target.closest('[dir="auto"]');
                        const EXCLUDED = ['copy', 'copy text', 'copy message', 'reply', 'forward', 'report', 'share', 'like', 'delete', 'cancel', 'seen', 'delivered', 'select'];
                        if (dirAuto) {
                            const rawText = (dirAuto.innerText || dirAuto.textContent || '').trim();
                            const lower = rawText.toLowerCase();
                            if (rawText && rawText.length > 0 && !EXCLUDED.includes(lower) && !lower.startsWith('active ') && !lower.startsWith('sent ')) {
                                lastActiveDmText = rawText;
                                lastActiveDmTimestamp = Date.now();
                                return;
                            }
                        }

                        const row = target.closest('[role="listitem"], [role="row"], [data-testid*="message"], [data-testid*="incoming"], [data-testid*="outgoing"]');
                        if (row && !isDmActionSheet(row)) {
                            const nodes = row.querySelectorAll('[dir="auto"]');
                            for (let i = 0; i < nodes.length; i++) {
                                const txt = (nodes[i].innerText || nodes[i].textContent || '').trim();
                                const lower = txt.toLowerCase();
                                if (txt.length > 0 && !EXCLUDED.includes(lower) && !lower.startsWith('active ') && !lower.startsWith('seen ')) {
                                    lastActiveDmText = txt;
                                    lastActiveDmTimestamp = Date.now();
                                    return;
                                }
                            }
                        }
                    } catch (_) {}
                }

                function captureMediaUrl(e) {
                    try {
                        const target = e.target;
                        if (!target) return;
                        const article = target.closest('article, [role="article"], div[data-testid*="post"]');
                        if (article) {
                            const mediaLink = article.querySelector('a[href*="/p/"], a[href*="/reel/"], a[href*="/reels/"]');
                            if (mediaLink && mediaLink.href) {
                                const clean = mediaLink.href.split('?')[0].replace(/\/comments\/?.*$/, '/');
                                if (!isBareInstagramRootUrl(clean)) {
                                    lastActiveMediaUrl = clean;
                                }
                            }
                        }
                    } catch (_) {}
                }

                ['pointerdown', 'touchstart', 'mousedown'].forEach(function(evt) {
                    document.addEventListener(evt, function(e) {
                        try {
                            captureDmText(e);
                            captureMediaUrl(e);
                        } catch (_) {}
                    }, { capture: true, passive: true });
                });

                document.addEventListener('copy', function (e) {
                    try {
                        if (e && e.clipboardData && typeof e.clipboardData.setData === 'function') {
                            const origSet = e.clipboardData.setData;
                            e.clipboardData.setData = function (format, data) {
                                if (data && (!format || String(format).toLowerCase().includes('text'))) {
                                    forwardToNative(String(data));
                                }
                                return origSet.apply(this, arguments);
                            };
                        }
                        let text = '';
                        if (window.getSelection) {
                            const sel = window.getSelection();
                            if (sel) text = sel.toString();
                        }
                        if (!text && document.activeElement && (document.activeElement.tagName === 'INPUT' || document.activeElement.tagName === 'TEXTAREA')) {
                            text = document.activeElement.value || '';
                        }
                        if (!text && lastActiveDmText && window.location.pathname.startsWith('/direct')) {
                            text = lastActiveDmText;
                        }
                        if (text) forwardToNative(text);
                    } catch (_) {}
                }, true);

                window.addEventListener('focusgram_clipboard_copy', function (e) {
                    try {
                        if (e && e.detail && e.detail.text) {
                            forwardToNative(e.detail.text);
                        }
                    } catch (_) {}
                }, true);

                document.addEventListener('focusgram_clipboard_copy', function (e) {
                    try {
                        if (e && e.detail && e.detail.text) {
                            forwardToNative(e.detail.text);
                        }
                    } catch (_) {}
                }, true);

                window.addEventListener('message', function (e) {
                    try {
                        if (e && e.data && e.data.type === 'focusgram_clipboard_copy' && e.data.text) {
                            forwardToNative(e.data.text);
                        }
                    } catch (_) {}
                }, true);

                document.addEventListener('click', function (e) {
                    try {
                        const target = e.target;
                        if (!target) return;

                        // Track active article media link on click
                        const clickedArticle = target.closest('article');
                        if (clickedArticle) {
                            const mediaLink = clickedArticle.querySelector('a[href*="/p/"], a[href*="/reel/"]');
                            if (mediaLink && mediaLink.href) {
                                lastActiveMediaUrl = mediaLink.href;
                            }
                        }

                        const btn = target.closest('button, [role="button"], [role="menuitem"], a, li');
                        if (!btn) return;
                        const label = (btn.innerText || btn.textContent || btn.getAttribute('aria-label') || '').toLowerCase();
                        const cleanLabel = label.trim();

                        const isProfilePath = window.location.pathname.length > 2 &&
                            !window.location.pathname.startsWith('/p/') &&
                            !window.location.pathname.startsWith('/reel') &&
                            !window.location.pathname.startsWith('/direct') &&
                            !window.location.pathname.startsWith('/explore') &&
                            !window.location.pathname.startsWith('/stories');

                        // 1. Copy profile link / profile URL
                        if (isProfilePath && (label.includes('copy link') || cleanLabel.includes('copy link') || label.includes('copy profile') || cleanLabel.includes('copy profile') || cleanLabel.includes('profil-url') || cleanLabel.includes('profil-link') || cleanLabel.includes('enlace del perfil') || cleanLabel.includes('lien du profil'))) {
                            setTimeout(function () {
                                const currentUrl = window.location.origin + window.location.pathname.replace(/\/+$/, '') + '/';
                                forwardToNative(currentUrl);
                                transformLinkModal();
                            }, 50);
                            setTimeout(transformLinkModal, 150);
                            setTimeout(transformLinkModal, 300);
                            return;
                        }

                        // 2. Copy post / reel link
                        if (label.includes('copy link') || cleanLabel.includes('copy link') || cleanLabel.includes('link kopieren') || cleanLabel.includes('copiar enlace') || cleanLabel.includes('copier le lien') || cleanLabel.includes('copia link') || cleanLabel.includes('скопировать ссылку') || cleanLabel.includes('リンクをコピー')) {
                            // Find target URL from multiple potential DOM sources
                            setTimeout(function () {
                                let foundUrl = '';
                                const openDialog = document.querySelector('div[role="dialog"]');
                                if (openDialog) {
                                    foundUrl = extractUrlFromDialog(openDialog);
                                }
                                if (!foundUrl || isBareInstagramRootUrl(foundUrl)) {
                                    if (lastActiveMediaUrl && !isBareInstagramRootUrl(lastActiveMediaUrl)) {
                                        foundUrl = lastActiveMediaUrl;
                                    }
                                }
                                if (!foundUrl || isBareInstagramRootUrl(foundUrl)) {
                                    const currentUrl = window.location.href;
                                    if (currentUrl.includes('/p/') || currentUrl.includes('/reel/') || currentUrl.includes('/stories/')) {
                                        foundUrl = currentUrl;
                                    }
                                }
                                if (foundUrl && !isBareInstagramRootUrl(foundUrl)) {
                                    forwardToNative(foundUrl);
                                }
                                transformLinkModal();
                            }, 50);
                            setTimeout(transformLinkModal, 150);
                            setTimeout(transformLinkModal, 300);
                            return;
                        }

                        // 2b. Select text / Select Post Link button inside link/share modals: copy link directly to Android clipboard
                        if (label.includes('select post link') || cleanLabel.includes('select post link') || label.includes('select link') || cleanLabel.includes('select link') || label.includes('select text') || cleanLabel.includes('select text') || cleanLabel.includes('text auswählen') || cleanLabel.includes('seleccionar texto') || cleanLabel.includes('sélectionner le texte') || cleanLabel.includes('seleziona testo')) {
                            setTimeout(function () {
                                const dialog = target.closest('[role="dialog"]') || document.querySelector('div[role="dialog"]');
                                let foundUrl = '';
                                if (dialog) {
                                    foundUrl = extractUrlFromDialog(dialog);
                                }
                                if (!foundUrl || isBareInstagramRootUrl(foundUrl)) {
                                    foundUrl = lastActiveMediaUrl;
                                }
                                if (foundUrl && !isBareInstagramRootUrl(foundUrl)) {
                                    forwardToNative(foundUrl);
                                }
                                transformLinkModal();
                            }, 50);
                            setTimeout(transformLinkModal, 150);
                            return;
                        }

                        // 3. Copy text (DM message text, comment text, Copy button in DMs or Bio/Profile)
                        if (cleanLabel === 'copy' || cleanLabel === 'copy text' || cleanLabel === 'copy message' || cleanLabel === 'kopieren' || cleanLabel === 'copiar' || cleanLabel === 'copier' || cleanLabel === 'copia' || cleanLabel.includes('copy text') || cleanLabel.includes('copy message') || cleanLabel.includes('text kopieren') || cleanLabel.includes('copier le texte') || cleanLabel.includes('copiar texto') || cleanLabel.includes('copiar mensaje')) {
                            setTimeout(function () {
                                let foundText = '';
                                if (lastActiveDmText && (Date.now() - lastActiveDmTimestamp < 30000)) {
                                    foundText = lastActiveDmText;
                                }
                                if (!foundText && window.location.pathname.startsWith('/direct') && lastActiveDmText) {
                                    foundText = lastActiveDmText;
                                }
                                if (!foundText) {
                                    const row = target.closest('[role="listitem"], [role="row"], [data-testid*="message"]');
                                    if (row && !isDmActionSheet(row)) {
                                        const dirAuto = row.querySelector('[dir="auto"]');
                                        if (dirAuto) foundText = (dirAuto.innerText || dirAuto.textContent || '').trim();
                                    }
                                }
                                if (!foundText && window.getSelection) {
                                    const sel = window.getSelection().toString();
                                    if (sel && sel.trim()) foundText = sel.trim();
                                }
                                if (foundText) {
                                    forwardToNative(foundText);
                                }
                            }, 50);
                        }
                    } catch (_) {}
                }, true);

                try {
                    const modalObserver = new MutationObserver(function () {
                        transformLinkModal();
                    });
                    const rootEl = document.body || document.documentElement;
                    if (rootEl) {
                        modalObserver.observe(rootEl, { childList: true, subtree: true });
                    }
                    setInterval(transformLinkModal, 250);
                } catch (_) {}

                try {
                    const pageWin = window.wrappedJSObject || window;
                    const nav = pageWin && pageWin.navigator;
                    if (nav && nav.clipboard) {
                        const proto = (pageWin.Clipboard && pageWin.Clipboard.prototype) || Object.getPrototypeOf(nav.clipboard);
                        const patchWriteText = function (target) {
                            if (!target) return false;
                            try { if (target.__focusgramNativeClipboardPatched) return true; } catch (_) {}
                            let originalWriteText;
                            try { originalWriteText = target.writeText; } catch (_) { return false; }
                            if (typeof originalWriteText !== 'function') return false;
                            const bridgedWriteText = function (text) {
                                forwardToNative(text);
                                if (pageWin.Promise && typeof pageWin.Promise === 'function') {
                                    return pageWin.Promise.resolve();
                                }
                                return Promise.resolve();
                            };
                            if (typeof exportFunction === 'function') {
                                try {
                                    exportFunction(bridgedWriteText, target, { defineAs: 'writeText' });
                                    target.__focusgramNativeClipboardPatched = true;
                                    return true;
                                } catch (_) {
                                    try {
                                        target.writeText = exportFunction(bridgedWriteText, pageWin);
                                        target.__focusgramNativeClipboardPatched = true;
                                        return true;
                                    } catch (_) {}
                                }
                            }
                            try {
                                Object.defineProperty(target, 'writeText', {
                                    value: bridgedWriteText,
                                    configurable: true,
                                    writable: true
                                });
                                Object.defineProperty(target, '__focusgramNativeClipboardPatched', { value: true });
                                return target.writeText === bridgedWriteText;
                            } catch (_) {
                                try {
                                    target.writeText = bridgedWriteText;
                                    return target.writeText === bridgedWriteText;
                                } catch (_) { return false; }
                            }
                        };
                        if (!patchWriteText(proto)) patchWriteText(nav.clipboard);
                    }
                    if (pageWin && pageWin.DataTransfer && pageWin.DataTransfer.prototype) {
                        const origSetData = pageWin.DataTransfer.prototype.setData;
                        const bridgedSetData = function (format, data) {
                            try {
                                if (String(format).toLowerCase().includes('text') && data) {
                                    forwardToNative(data);
                                }
                            } catch (_) {}
                            return origSetData.apply(this, arguments);
                        };
                        if (typeof exportFunction === 'function') {
                            try {
                                exportFunction(bridgedSetData, pageWin.DataTransfer.prototype, { defineAs: 'setData' });
                            } catch (_) {
                                try { pageWin.DataTransfer.prototype.setData = exportFunction(bridgedSetData, pageWin); } catch (_) {}
                            }
                        } else {
                            try { pageWin.DataTransfer.prototype.setData = bridgedSetData; } catch (_) {}
                        }
                    }
                } catch (_) {}
            })();

            window.addEventListener('message', function(e) {
                if (!e || !e.data) return;
                if (e.data.type === 'GHOSTIFY_SETTINGS_UPDATE' && e.data.settings) {
                    const s = e.data.settings;
                    if (s.enabled !== undefined) window.__focusgramGhostSettings.enabled = !!s.enabled;
                    const story = s.hideStorySeen !== undefined ? !!s.hideStorySeen : (s.igStory !== undefined ? !!s.igStory : window.__focusgramGhostSettings.hideStorySeen);
                    const seen = s.hideDirectSeen !== undefined ? !!s.hideDirectSeen : (s.igSeen !== undefined ? !!s.igSeen : window.__focusgramGhostSettings.hideDirectSeen);
                    const typing = s.hideTyping !== undefined ? !!s.hideTyping : (s.igTyping !== undefined ? !!s.igTyping : window.__focusgramGhostSettings.hideTyping);
                    window.__focusgramGhostSettings.hideStorySeen = story;
                    window.__focusgramGhostSettings.hideDirectSeen = seen;
                    window.__focusgramGhostSettings.hideTyping = typing;
                    window.__focusgramGhostSettings.igStory = story;
                    window.__focusgramGhostSettings.igSeen = seen;
                    window.__focusgramGhostSettings.igTyping = typing;
                }
                if (e.data.type === 'FOCUSGRAM_FILTER_UPDATE' && e.data.config) {
                    Object.assign(window.__fgFilterConfig, e.data.config);
                }
            });

            const AD_KEYWORDS = [
                'sponsored', 'gesponsert', 'sponsorisé', 'sponsorise', 'publicidad',
                'patrocinado', 'sponsorizzato', 'sponsrad', 'paid partnership', 'werbung',
                'anuncio', 'werbeanzeige', 'publicité'
            ];

            function textHasAdSignal(value) {
                if (!value) return false;
                const s = String(value).toLowerCase();
                return AD_KEYWORDS.some(kw => s.includes(kw));
            }

            function isAdNode(node) {
                if (!node || typeof node !== 'object') return false;
                const typename = String(node.__typename || '');
                if (node.is_ad || node.is_paid_partnership || (Array.isArray(node.sponsor_tags) && node.sponsor_tags.length > 0)) {
                    return true;
                }
                if (node.ad_id || node.ad_action_link || node.ad_impression_token || node.ad_metadata) {
                    return true;
                }
                if (node.commerciality_status === 'commercial' || (node.product_type && node.product_type === 'ad')) {
                    return true;
                }
                if (node.ad_header_style && node.ad_header_style !== 'none') {
                    return true;
                }
                if (typename === 'GraphAdStory' || /^(?:XDT)?GraphAd|Ads(?:Unit|Media|Item)?$|AdStory/i.test(typename)) {
                    return true;
                }

                const values = [node.social_context, node.title, node.header, node.label, node.overlay_text]
                    .filter(Boolean).map(v => typeof v === 'object' ? JSON.stringify(v) : String(v)).join(' ');

                return textHasAdSignal(values);
            }

            function isSponsoredNode(node) {
                if (!node || typeof node !== 'object') return false;
                if (node.is_paid_partnership || (Array.isArray(node.sponsor_tags) && node.sponsor_tags.length > 0)) {
                    return true;
                }
                if (node.ad_action_link && node.ad_action_link.href) {
                    return true;
                }
                if (node.ad_header_style && node.ad_header_style !== 'none') {
                    return true;
                }
                const text = [node.social_context, node.header, node.label].filter(Boolean).map(v => typeof v === 'object' ? JSON.stringify(v) : String(v)).join(' ');
                return textHasAdSignal(text);
            }

            function isSuggestedNode(node) {
                if (!node || typeof node !== 'object') return false;
                const typename = String(node.__typename || '');
                if (node.is_suggested || node.is_suggested_for_you || node.is_recommendation ||
                    node.suggested_users || node.suggested_media || node.suggested_content ||
                    node.recommendation_source || typename.includes('Suggested') || typename.includes('Recommendation')
                ) {
                    return true;
                }
                const text = [node.suggested_reason, node.social_context, node.title, node.header, node.label]
                    .filter(Boolean).map(v => typeof v === 'object' ? JSON.stringify(v) : String(v)).join(' ').toLowerCase();
                return text.includes('suggested') || text.includes('recommend');
            }

            function shouldFilterNode(node) {
                const config = window.__fgFilterConfig;
                if (!config || !node || typeof node !== 'object') return false;
                if (config.blockAds !== false && isAdNode(node)) return true;
                if (config.blockSponsored !== false && isSponsoredNode(node) && !isAdNode(node)) return true;
                if (config.blockSuggested && isSuggestedNode(node)) return true;
                return false;
            }

            function unwrapNode(item) {
                if (!item || typeof item !== 'object') return item;
                return item.media || item.node || item.post || item;
            }

            function filterList(list) {
                if (!Array.isArray(list)) return { list: list, changed: false };
                const filtered = list.filter(item => {
                    if (!item) return false;
                    const target = unwrapNode(item);
                    return !shouldFilterNode(target);
                });
                return { list: filtered, changed: filtered.length !== list.length };
            }

            window.__fg_media_harvest = window.__fg_media_harvest || {};
            window.__fg_recent_media = window.__fg_recent_media || [];
            window.__fg_profile_pics = window.__fg_profile_pics || {};

            function harvestReelFromObj(node) {
                if (!node || typeof node !== 'object') return;

                // Harvest profile pictures
                if (node.user && typeof node.user === 'object' && node.user.username) {
                    const uName = String(node.user.username).toLowerCase();
                    const pic = node.user.profile_pic_url_hd || node.user.profile_pic_url;
                    if (pic) window.__fg_profile_pics[uName] = pic;
                }
                if (node.owner && typeof node.owner === 'object' && node.owner.username) {
                    const uName = String(node.owner.username).toLowerCase();
                    const pic = node.owner.profile_pic_url_hd || node.owner.profile_pic_url;
                    if (pic) window.__fg_profile_pics[uName] = pic;
                }

                const code = node.code || node.shortcode;
                if (typeof code === 'string' && code.length >= 4 && !['reels', 'reel', 'audio', 'videos', 'clips'].includes(code.toLowerCase())) {
                    const author = node.user?.username || node.owner?.username || '';
                    let caption = '';
                    if (typeof node.caption === 'string') {
                        caption = node.caption;
                    } else if (node.caption && typeof node.caption.text === 'string') {
                        caption = node.caption.text;
                    } else if (node.edge_media_to_caption?.edges?.[0]?.node?.text) {
                        caption = node.edge_media_to_caption.edges[0].node.text;
                    }

                    // Harvest direct media URLs
                    const isVideo = !!(node.is_video || (node.video_versions && node.video_versions.length > 0) || node.video_url);
                    const videoUrl = (node.video_versions && node.video_versions[0]?.url) || node.video_url || '';
                    const imageUrl = (node.image_versions2?.candidates && node.image_versions2.candidates[0]?.url) || node.display_url || '';

                    const carousel = [];
                    if (Array.isArray(node.carousel_media)) {
                        for (let c = 0; c < node.carousel_media.length; c++) {
                            const cItem = node.carousel_media[c];
                            const cIsVideo = !!(cItem.is_video || (cItem.video_versions && cItem.video_versions.length > 0));
                            const cVideoUrl = (cItem.video_versions && cItem.video_versions[0]?.url) || '';
                            const cImageUrl = (cItem.image_versions2?.candidates && cItem.image_versions2.candidates[0]?.url) || '';
                            carousel.push({
                                url: cIsVideo && cVideoUrl ? cVideoUrl : cImageUrl,
                                videoUrl: cVideoUrl,
                                imageUrl: cImageUrl,
                                isVideo: cIsVideo && !!cVideoUrl
                            });
                        }
                    }

                    const entry = {
                        code: code,
                        videoUrl: videoUrl,
                        imageUrl: imageUrl,
                        url: isVideo && videoUrl ? videoUrl : (imageUrl || videoUrl),
                        isVideo: isVideo && !!videoUrl,
                        carousel: carousel,
                        author: author,
                        caption: caption
                    };

                    window.__fg_media_harvest[code] = entry;
                    window.__fg_recent_media.unshift(entry);
                    if (window.__fg_recent_media.length > 100) {
                        window.__fg_recent_media.pop();
                    }

                    const metaStr = JSON.stringify(entry);
                    try {
                        let cacheEl = document.getElementById('fg-meta-cache');
                        if (!cacheEl) {
                            cacheEl = document.createElement('div');
                            cacheEl.id = 'fg-meta-cache';
                            cacheEl.style.display = 'none';
                            (document.body || document.documentElement).appendChild(cacheEl);
                        }
                        cacheEl.setAttribute('data-reel-' + code, metaStr);
                    } catch (_) {}
                    try {
                        document.dispatchEvent(new CustomEvent('focusgram:reel-meta', {
                            detail: metaStr
                        }));
                    } catch (_) {}
                }
            }

            function walkAndFilter(obj, visited = new Set()) {
                if (!obj || typeof obj !== 'object' || visited.has(obj)) return false;
                visited.add(obj);
                let modified = false;

                harvestReelFromObj(obj);

                if (Array.isArray(obj)) {
                    for (let i = 0; i < obj.length; i++) {
                        if (walkAndFilter(obj[i], visited)) modified = true;
                    }
                    return modified;
                }

                if (obj.edges && Array.isArray(obj.edges)) {
                    const res = filterList(obj.edges);
                    obj.edges = res.list;
                    if (res.changed) modified = true;
                }
                if (obj.items && Array.isArray(obj.items)) {
                    const res = filterList(obj.items);
                    obj.items = res.list;
                    if (res.changed) modified = true;
                }
                if (obj.feed_items && Array.isArray(obj.feed_items)) {
                    const res = filterList(obj.feed_items);
                    obj.feed_items = res.list;
                    if (res.changed) modified = true;
                }
                if (obj.tray && Array.isArray(obj.tray)) {
                    const res = filterList(obj.tray);
                    obj.tray = res.list;
                    if (res.changed) modified = true;
                }

                for (const key in obj) {
                    if (key === 'page_info' || key === 'pagination_info' || key === 'paging_info') continue;
                    if (Object.prototype.hasOwnProperty.call(obj, key) && key !== '__typename') {
                        const val = obj[key];
                        if (val && typeof val === 'object') {
                            if (walkAndFilter(val, visited)) modified = true;
                        }
                    }
                }
                return modified;
            }

            const STORY_PATTERNS = [
                'storiesupdateseenmutation',
                'polarisstoriesseenmutation',
                'usepolarisstoriesv3seenmutation',
                'reelmediaseen',
                'storiesupdateseen',
                'seenstoriesupdatemutation',
                'polarisapireelseenmutation',
                'xdt_mark_story_reel_seen',
                '26997980659837802',
                'polarisapiforcestoryseenmutation',
                'xdt_api__v1__stories__reel__seen',
                '9647304595318258',
                'api/v1/stories/reel/seen',
                'stories/reel/seen',
                'mark_story_seen',
                'update_seen_for_reel',
                'reel_seen',
                'stories_update_seen',
                'mark_story_read',
                'viewseenat'
            ];

            const SEEN_PATTERNS = [
                'mark_read',
                'mark_seen',
                'thread_seen',
                'directmarkasseen',
                'markasseen',
                'directthreadmarkitemsseen',
                'polarisdirectmarkasseenmutation',
                'directseenmutation',
                'usepolarismarkthreadseenmutation',
                'useigdmarkthreadasreadmutation',
                'markdirectthreadseen',
                'mark_direct_thread_seen',
                'direct_v2/threads/seen',
                'direct_v2/threads/mark_seen',
                'direct_v2/threads/mark_read'
            ];

            const TYPING_PATTERNS = [
                'indicate_activity',
                'typing_indicator',
                'activity_indicator',
                'is_typing',
                'direct_v2/threads/broadcast/typing',
                'direct_v2/threads/typing',
                'sendtypingindicator',
                'send_typing_indicator',
                'typing_on',
                'is_composing',
                'update_activity_status',
                'activity_status',
                'typingindicatorstoredprocedure',
                'directsendtyping',
                'direct_send_typing',
                'igdsendtyping'
            ];

            function isDirectSendEndpoint(url) {
                const u = String(url || '').toLowerCase();
                return u.includes('broadcast/text') ||
                       u.includes('broadcast/media') ||
                       u.includes('threads/broadcast') ||
                       u.includes('action=send_message') ||
                       u.includes('send_item') ||
                       u.includes('publish_message');
            }

            async function decodeBody(body) {
                if (!body) return '';
                try {
                    if (typeof body === 'string') return body;
                    if (typeof URLSearchParams !== 'undefined' && body instanceof URLSearchParams) {
                        return body.toString();
                    }
                    if (typeof FormData !== 'undefined' && body instanceof FormData) {
                        const parts = [];
                        for (const [k, v] of body.entries()) {
                            parts.push(k + '=' + (typeof v === 'string' ? v : ''));
                        }
                        return parts.join('&');
                    }
                    if (typeof Blob !== 'undefined' && body instanceof Blob) {
                        return await body.text();
                    }
                    if (body instanceof ArrayBuffer) {
                        return new TextDecoder().decode(body);
                    }
                    if (ArrayBuffer.isView(body)) {
                        return new TextDecoder().decode(body);
                    }
                } catch (_) {}
                return '';
            }

            function matchesAny(combined, patterns) {
                for (let i = 0; i < patterns.length; i++) {
                    if (combined.includes(patterns[i])) return true;
                }
                return false;
            }

            function checkBlock(url, bodyStr) {
                if (isDirectSendEndpoint(url) || isDirectSendEndpoint(bodyStr)) return null;
                const path = String(window.location?.pathname || '').toLowerCase();
                if (path.startsWith('/accounts') || path.startsWith('/login')) return null;
                const s = window.__focusgramGhostSettings;
                if (!s || !s.enabled) return null;

                const storyActive = s.hideStorySeen !== undefined ? s.hideStorySeen : !!s.igStory;
                const seenActive = s.hideDirectSeen !== undefined ? s.hideDirectSeen : !!s.igSeen;
                const typingActive = s.hideTyping !== undefined ? s.hideTyping : !!s.igTyping;

                const combined = (String(bodyStr || '') + ' ' + String(url || '')).toLowerCase();
                if (storyActive && matchesAny(combined, STORY_PATTERNS)) return 'IG_STORY';
                if (seenActive && matchesAny(combined, SEEN_PATTERNS)) return 'IG_SEEN';
                if (typingActive && matchesAny(combined, TYPING_PATTERNS)) return 'IG_TYPING';
                return null;
            }

            function createGhostPayload(blockType, url, bodyStr) {
                const combined = (String(bodyStr || '') + ' ' + String(url || '')).toLowerCase();
                const isGraphQL = String(url || '').includes('/graphql') ||
                                  combined.includes('fb_api_req_friendly_name') ||
                                  combined.includes('doc_id');

                if (!isGraphQL) {
                    return { status: 'ok', blocked: blockType };
                }

                if (blockType === 'IG_STORY') {
                    if (combined.includes('xdt_api__v1__stories__reel__seen') ||
                        combined.includes('polarisapiforcestoryseenmutation') ||
                        combined.includes('9647304595318258')) {
                        return {
                            data: {
                                xdt_api__v1__stories__reel__seen: {
                                    __typename: 'XDTEmptyRecord'
                                }
                            }
                        };
                    }
                    return {
                        data: {
                            xdt_mark_story_reel_seen: {
                                __typename: 'XDTMarkSeenResponse'
                            }
                        }
                    };
                }

                return { data: {} };
            }

            // Visibility and focus spoofing.
            function shouldSpoofVisibility() {
                const s = window.__focusgramGhostSettings;
                if (!s || !s.enabled) return null;
                const storyActive = s.hideStorySeen !== undefined ? s.hideStorySeen : !!s.igStory;
                const path = String(window.location?.pathname || '').toLowerCase();

                if (storyActive && path.startsWith('/stories/')) {
                    return 'unfocused';
                }
                return null;
            }

            try {
                const originalHasFocus = document.hasFocus ? document.hasFocus.bind(document) : () => true;
                Object.defineProperty(document, 'hasFocus', {
                    value: function() {
                        const spoof = shouldSpoofVisibility();
                        if (spoof === 'unfocused') return false;
                        return originalHasFocus();
                    },
                    configurable: true
                });

                const originalVisibilityState = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
                Object.defineProperty(document, 'visibilityState', {
                    get: function() {
                        const spoof = shouldSpoofVisibility();
                        if (spoof === 'unfocused') return 'hidden';
                        return originalVisibilityState && originalVisibilityState.get ?
                            originalVisibilityState.get.call(document) : 'visible';
                    },
                    configurable: true
                });

                const originalHidden = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden');
                Object.defineProperty(document, 'hidden', {
                    get: function() {
                        const spoof = shouldSpoofVisibility();
                        if (spoof === 'unfocused') return true;
                        return originalHidden && originalHidden.get ?
                            originalHidden.get.call(document) : false;
                    },
                    configurable: true
                });
            } catch (err) {
                console.warn('[FocusGram Ghost] Focus hook notice:', err);
            }

            // Intercept WebSocket frames (MQTT typing indicators and read receipts).
            if (typeof WebSocket !== 'undefined' && WebSocket.prototype && WebSocket.prototype.send) {
                if (!window.__FG_GHOST_WS_HOOKED__) {
                    window.__FG_GHOST_WS_HOOKED__ = true;
                    const originalWsSend = WebSocket.prototype.send;
                    const wsUrls = new WeakMap();

                    const OriginalWebSocket = window.WebSocket;
                    window.WebSocket = new Proxy(OriginalWebSocket, {
                        construct(target, args, newTarget) {
                            const ws = Reflect.construct(target, args, newTarget);
                            try {
                                wsUrls.set(ws, String(args[0] || ''));
                            } catch (_) {}
                            return ws;
                        }
                    });

                    function decodeWsSync(data) {
                        if (!data) return '';
                        try {
                            if (typeof data === 'string') return data;
                            if (data instanceof ArrayBuffer) return new TextDecoder().decode(data);
                            if (ArrayBuffer.isView(data)) return new TextDecoder().decode(data);
                        } catch (_) {}
                        return '';
                    }

                    WebSocket.prototype.send = function(data) {
                        try {
                            const socketUrl = wsUrls.get(this) || this.url || '';
                            const dataText = decodeWsSync(data);
                            const blockType = checkBlock(socketUrl, dataText);
                            if (blockType) {
                                console.log('[FocusGram Ghost] Hooked ' + blockType + ' WebSocket frame: ' + socketUrl);
                                return; // Drop frame
                            }
                        } catch (e) {
                            console.warn('[FocusGram Ghost] WebSocket check error:', e);
                        }
                        return originalWsSend.apply(this, arguments);
                    };
                }
            }

            const originalFetch = window.fetch;
            window.fetch = async function(input, init) {
                const url = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                let rawBody = init && init.body !== undefined ? init.body : null;

                if (!rawBody && typeof Request !== 'undefined' && input instanceof Request) {
                    try {
                        rawBody = await input.clone().text();
                    } catch (_) {}
                }

                const bodyStr = await decodeBody(rawBody);
                const blockType = checkBlock(url, bodyStr);

                if (blockType) {
                    console.log('[FocusGram Ghost] Hooked ' + blockType + ' fetch request: ' + url);
                    const payload = createGhostPayload(blockType, url, bodyStr);
                    return new Response(JSON.stringify(payload), {
                        status: 200,
                        headers: { 'Content-Type': 'application/json' }
                    });
                }

                const response = await originalFetch.apply(this, arguments);

                // Main-World GraphQL, Clips, & Feed Ad Filtering & Reel Meta Harvesting & DM Masking
                if (url.includes('/graphql') || url.includes('/api/v1/feed') || url.includes('/api/v1/clips/') || url.includes('/clips/') || url.includes('/direct/')) {
                    try {
                        const contentType = response.headers.get('content-type') || '';
                        if (contentType.includes('json') || contentType.includes('javascript')) {
                            const cloned = response.clone();
                            let rawText = '';
                            try {
                                rawText = await cloned.text();
                            } catch (_) {
                                return response;
                            }
                            const cleanText = rawText.replace(/^for\s*\(\s*;\s*;\s*\)\s*;\s*/, '').trim();
                            if (!cleanText) return response;

                            let data = null;
                            try {
                                data = JSON.parse(cleanText);
                            } catch (_) {
                                // Relay streaming responses often emit newline-delimited JSON chunks.
                                const chunks = cleanText.split('\n');
                                for (let c = 0; c < chunks.length; c++) {
                                    const part = chunks[c].trim();
                                    if (!part || !part.startsWith('{')) continue;
                                    try {
                                        walkAndFilter(JSON.parse(part));
                                    } catch (_) {}
                                }
                                return response;
                            }

                            let directModified = false;
                            if (typeof window.__fgProcessDirectMessagesPayload === 'function') {
                                directModified = window.__fgProcessDirectMessagesPayload(data);
                            }

                            let adModified = false;
                            if (window.__fgFilterConfig && window.__fgFilterConfig.blockAds !== false) {
                                adModified = walkAndFilter(data);
                            }

                            if (directModified || adModified) {
                                const newHeaders = new Headers(response.headers);
                                newHeaders.delete('content-length');
                                newHeaders.delete('content-encoding');
                                newHeaders.set('content-type', contentType || 'application/json; charset=utf-8');
                                return new Response(JSON.stringify(data), {
                                    status: response.status,
                                    statusText: response.statusText,
                                    headers: newHeaders
                                });
                            }
                        }
                    } catch (_) {}
                }

                return response;
            };

            const originalBeacon = navigator.sendBeacon;
            if (typeof originalBeacon === 'function') {
                navigator.sendBeacon = function(url, data) {
                    const urlStr = String(url || '');
                    let dataStr = '';
                    try {
                        if (typeof data === 'string') dataStr = data;
                        else if (typeof URLSearchParams !== 'undefined' && data instanceof URLSearchParams) dataStr = data.toString();
                        else if (typeof FormData !== 'undefined' && data instanceof FormData) {
                            for (const [k, v] of data.entries()) dataStr += k + '=' + v + '&';
                        }
                    } catch (_) {}

                    const blockType = checkBlock(urlStr, dataStr);
                    if (blockType) {
                        console.log('[FocusGram Ghost] Hooked ' + blockType + ' sendBeacon: ' + urlStr);
                        return true;
                    }
                    return originalBeacon.apply(this, arguments);
                };
            }

            const originalOpen = XMLHttpRequest.prototype.open;
            const originalSend = XMLHttpRequest.prototype.send;

            XMLHttpRequest.prototype.open = function(method, url, ...rest) {
                this._url = url || '';
                return originalOpen.call(this, method, url, ...rest);
            };

            XMLHttpRequest.prototype.send = function(data) {
                const url = this._url || '';
                let dataStr = '';
                try {
                    if (typeof data === 'string') dataStr = data;
                    else if (typeof URLSearchParams !== 'undefined' && data instanceof URLSearchParams) dataStr = data.toString();
                    else if (typeof FormData !== 'undefined' && data instanceof FormData) {
                        for (const [k, v] of data.entries()) dataStr += k + '=' + v + '&';
                    }
                } catch (_) {}

                const blockType = checkBlock(url, dataStr);
                if (blockType) {
                    console.log('[FocusGram Ghost] Hooked ' + blockType + ' XHR request: ' + url);
                    const payload = createGhostPayload(blockType, url, dataStr);
                    Object.defineProperty(this, 'status', { value: 200, writable: true });
                    Object.defineProperty(this, 'readyState', { value: 4, writable: true });
                    Object.defineProperty(this, 'responseText', { value: JSON.stringify(payload), writable: true });
                    setTimeout(() => {
                        this.dispatchEvent(new Event('readystatechange'));
                        this.dispatchEvent(new Event('load'));
                    }, 10);
                    return;
                }

                return originalSend.apply(this, arguments);
            };

            // In-page SPA Navigation helper
            window.__focusgramNavigate = function(path) {
                if (!path) return;
                try {
                    let target = null;
                    if (path === '/') {
                        target = document.querySelector('a[href="/"][role="link"]') ||
                                 document.querySelector('a[href="/"]') ||
                                 document.querySelector('svg[aria-label="Home"]')?.closest('a');
                    } else if (path.includes('explore')) {
                        target = document.querySelector('a[href*="/explore"]') ||
                                 document.querySelector('svg[aria-label="Search"]')?.closest('a');
                    } else if (path.includes('reel')) {
                        target = document.querySelector('a[href*="/reels"]') ||
                                 document.querySelector('svg[aria-label="Reels"]')?.closest('a');
                    } else if (path.includes('direct')) {
                        const directPath = new URL(path, window.location.origin).pathname;
                        window.location.assign(directPath === '/direct' || directPath === '/direct/' || directPath.startsWith('/direct/inbox')
                            ? 'https://www.instagram.com/direct/inbox/'
                            : new URL(path, window.location.origin).href);
                        return true;
                    } else {
                        target = document.querySelector(\`a[href="\${path}"]\`) ||
                                 document.querySelector(\`a[href="\${path}/"]\`);
                    }

                    if (target) {
                        target.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, view: window }));
                        target.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true, view: window }));
                        target.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
                        target.click();
                        return;
                    }

                    if (window.history && typeof window.history.pushState === 'function') {
                        window.history.pushState(null, '', path);
                        window.dispatchEvent(new PopStateEvent('popstate', { state: null }));
                        return;
                    }
                } catch (e) {
                    console.warn('[FocusGram] Navigation helper fallback:', e);
                }
                window.location.href = path;
            };

            window.__focusgramOpenProfile = function() {
                try {
                    const profileLink = document.querySelector('a[href*="/profile/"]') ||
                                        document.querySelector('a[role="link"]:has(img[alt*="profile" i])') ||
                                        document.querySelector('a[role="link"]:has(img[alt*="\'s profile picture" i])') ||
                                        document.querySelector('nav a[href^="/"]:last-child') ||
                                        document.querySelector('div[role="navigation"] a[href^="/"]:last-child');
                    if (profileLink) {
                        const href = profileLink.getAttribute('href');
                        if (href && !href.includes('accounts/edit')) {
                            profileLink.click();
                            return;
                        }
                    }

                    const username = window._sharedData?.config?.viewer?.username ||
                                     window.__initialData?.data?.viewer?.username;
                    if (username) {
                        window.__focusgramNavigate(\`/\${username}/\`);
                        return;
                    }
                } catch (e) {
                    console.warn('[FocusGram] OpenProfile fallback:', e);
                }
                window.__focusgramNavigate('/');
            };

            // Intercept navigation to Suggested Accounts (/explore/people) to prevent trap when backing out of Favorites
            document.addEventListener('click', function(e) {
                const targetLink = e.target.closest('a[href*="/explore/people"]');
                if (targetLink) {
                    e.preventDefault();
                    e.stopPropagation();
                    window.__focusgramNavigate('/');
                }
            }, true);

            // Intercept clicks on in-page Back chevron in DM threads/inbox so it never pops history
            document.addEventListener('click', function(e) {
                const path = (window.location.pathname || '').toLowerCase();
                const backBtn = e.target.closest('svg[aria-label="Back"], svg[aria-label="back"], svg[aria-label="Chevron left"], [aria-label="Back"], [aria-label="back"], a[href*="/direct/inbox"], a[href*="/direct/"]')
                    ?.closest('a, button, div[role="button"]');
                if (backBtn) {
                    if (path.startsWith('/direct/t/') || path.startsWith('/direct/threads/') || (path.startsWith('/direct/') && !path.startsWith('/direct/inbox'))) {
                        e.preventDefault();
                        e.stopPropagation();
                        if (typeof window.__focusgramNavigate === 'function') {
                            window.__focusgramNavigate('/direct/inbox/');
                        } else {
                            window.location.href = '/direct/inbox/';
                        }
                        return;
                    }
                    if (path === '/direct' || path === '/direct/' || path.startsWith('/direct/inbox')) {
                        e.preventDefault();
                        e.stopPropagation();
                        if (typeof window.__focusgramNavigate === 'function') {
                            window.__focusgramNavigate('/');
                        } else {
                            window.location.href = '/';
                        }
                        return;
                    }
                }
            }, true);

            function checkBlockedRoutesAndTraps() {
                try {
                    const p = (window.location.pathname || '').toLowerCase();
                    if (p.includes('/explore/people')) {
                        window.__focusgramNavigate('/');
                        return;
                    }
                    if (currentSettings.noReels && (p.startsWith('/reel/') || p.startsWith('/reels') || p === '/reel')) {
                        window.__focusgramNavigate('/');
                        return;
                    }
                    if (currentSettings.noDMs && (p.startsWith('/direct') || p.startsWith('/messages'))) {
                        window.__focusgramNavigate('/');
                        return;
                    }
                    if (currentSettings.noStories && (p.startsWith('/stories/') || p === '/stories')) {
                        window.__focusgramNavigate('/');
                        return;
                    }
                } catch (_) {}
            }

            // Hook History API in main world context so Instagram React SPA route changes are detected
            const _origPushState = window.history.pushState;
            window.history.pushState = function() {
                const res = _origPushState.apply(this, arguments);
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                    checkBlockedRoutesAndTraps();
                } catch (_) {}
                return res;
            };

            const _origReplaceState = window.history.replaceState;
            window.history.replaceState = function() {
                const res = _origReplaceState.apply(this, arguments);
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                    checkBlockedRoutesAndTraps();
                } catch (_) {}
                return res;
            };

            // Override history.back and history.go in DMs so navigation follows:
            // user's dm -> /direct/inbox -> home screen
            // without popping previous browser history entries (which exposes locked chats).
            const _origHistoryBack = window.history.back;
            window.history.back = function() {
                const path = (window.location.pathname || '').toLowerCase();
                if (path.startsWith('/direct/t/') || path.startsWith('/direct/threads/') || (path.startsWith('/direct/') && !path.startsWith('/direct/inbox'))) {
                    if (typeof window.__focusgramNavigate === 'function') {
                        window.__focusgramNavigate('/direct/inbox/');
                    } else {
                        window.location.href = '/direct/inbox/';
                    }
                    return;
                }
                if (path === '/direct' || path === '/direct/' || path.startsWith('/direct/inbox')) {
                    if (typeof window.__focusgramNavigate === 'function') {
                        window.__focusgramNavigate('/');
                    } else {
                        window.location.href = '/';
                    }
                    return;
                }
                return _origHistoryBack.apply(this, arguments);
            };

            const _origHistoryGo = window.history.go;
            window.history.go = function(delta) {
                if (typeof delta === 'number' && delta < 0) {
                    const path = (window.location.pathname || '').toLowerCase();
                    if (path.startsWith('/direct/t/') || path.startsWith('/direct/threads/') || (path.startsWith('/direct/') && !path.startsWith('/direct/inbox'))) {
                        if (typeof window.__focusgramNavigate === 'function') {
                            window.__focusgramNavigate('/direct/inbox/');
                        } else {
                            window.location.href = '/direct/inbox/';
                        }
                        return;
                    }
                    if (path === '/direct' || path === '/direct/' || path.startsWith('/direct/inbox')) {
                        if (typeof window.__focusgramNavigate === 'function') {
                            window.__focusgramNavigate('/');
                        } else {
                            window.location.href = '/';
                        }
                        return;
                    }
                }
                return _origHistoryGo.apply(this, arguments);
            };

            window.addEventListener('popstate', function() {
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                    checkSuggestedTrap();
                } catch (_) {}
            });

            window.addEventListener('hashchange', function() {
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                    checkSuggestedTrap();
                } catch (_) {}
            });
        })();
        `;
        (document.head || document.documentElement).appendChild(script);
    }

    function syncGhostSettings() {
        const isGhostActive = !!currentSettings.ghostModeEnabled;
        window.postMessage({
            type: "GHOSTIFY_SETTINGS_UPDATE",
            source: "GHOSTIFY_EXTENSION",
            settings: {
                enabled: isGhostActive,
                hideTyping: isGhostActive && !!currentSettings.ghostHideTypingIndicator,
                hideDirectSeen: isGhostActive && !!currentSettings.ghostHideDirectSeen,
                hideStorySeen: isGhostActive && !!currentSettings.ghostHideStorySeen,
                igTyping: isGhostActive && !!currentSettings.ghostHideTypingIndicator,
                igSeen: isGhostActive && !!currentSettings.ghostHideDirectSeen,
                igStory: isGhostActive && !!currentSettings.ghostHideStorySeen
            }
        }, "*");
        window.postMessage({
            type: "FOCUSGRAM_FILTER_UPDATE",
            source: "FOCUSGRAM_EXTENSION",
            config: {
                blockAds: currentSettings.noAds !== false,
                blockSponsored: currentSettings.noAds !== false,
                blockSuggested: !!currentSettings.hideSuggestedPosts,
                blockAutoplay: currentSettings.noAutoplay !== false,
                storySearchEnabled: currentSettings.storySearchEnabled !== false,
                customBioFontsEnabled: currentSettings.customBioFontsEnabled !== false,
                sanitizeLinks: currentSettings.sanitizeLinks !== false
            }
        }, "*");
    }

    window.addEventListener("message", (event) => {
        if (event.data && event.data.type === "GHOSTIFY_SETTINGS_REQUEST") {
            syncGhostSettings();
        }
    });

    // Bottom navbar trimming and dynamic margins.
    const STYLE_ID = 'focusgram-ui-guardrails-style';

    function updateGuardrailsCSS() {
        let css = `
            /* Hide Instagram's official bottom navigation bar so only FocusGram's native island appears */
            [data-fg-hide],
            div[data-focusgram-hidden-bottom-bar="true"] {
                display: none !important;
                visibility: hidden !important;
                height: 0 !important;
                min-height: 0 !important;
                max-height: 0 !important;
                overflow: hidden !important;
                opacity: 0 !important;
                pointer-events: none !important;
            }

            /* Safety guardrail: Core application containers must ALWAYS remain visible and full-height */
            html, body, #react-root, main {
                min-height: 100% !important;
            }

            /* Block text selection and browser context menus on non-editable elements */
            *:not(input):not(textarea):not([contenteditable="true"]):not([contenteditable=""]):not([role="textbox"]) {
                -webkit-user-select: none !important;
                user-select: none !important;
                -webkit-touch-callout: none !important;
            }
            input, textarea, [contenteditable="true"], [contenteditable=""], [role="textbox"] {
                -webkit-user-select: text !important;
                user-select: text !important;
            }

            /* Whitelisted selectable surfaces: Modals, DM messages, Bio captions, Post captions & comments */
            div[role="dialog"],
            div[role="dialog"] *,
            div[aria-modal="true"],
            div[aria-modal="true"] *,
            body.focusgram-modal-open *,
            /* DM Messages */
            [role="listitem"] [dir="auto"],
            [role="listitem"] [dir="auto"] *,
            [data-testid*="message"],
            [data-testid*="message"] *,
            /* Bio Captions */
            header section [dir="auto"],
            header section [dir="auto"] *,
            header div[dir="auto"],
            header div[dir="auto"] *,
            header [dir="auto"],
            [data-fg-bio-text],
            /* Post Captions & Comments */
            article [dir="auto"],
            article [dir="auto"] *,
            [data-fg-reel-caption],
            [data-fg-reel-caption] *,
            ul[class*="comment"] [dir="auto"],
            ul[class*="comment"] [dir="auto"] * {
                -webkit-user-select: text !important;
                user-select: text !important;
                -webkit-touch-callout: default !important;
            }

            /* Compact modern modal styling for Instagram link/share/action dialogs */
            div[role="dialog"]:not([data-fg-comments-sheet]):not(:has(ul[class*="comment"])):not(:has(article)):not(:has(video)) {
                max-width: 320px !important;
                width: 88% !important;
                max-height: 70vh !important;
                border-radius: 20px !important;
                margin: auto !important;
                overflow: hidden !important;
                box-shadow: 0 12px 36px rgba(0, 0, 0, 0.5) !important;
            }

            /* Ensure Link Modal renders on top of the 3-dots action sheet */
            div[role="dialog"]:has(input[type="text"]),
            div[role="dialog"]:has(input:not([type])),
            div[role="dialog"]:has(input[readonly]),
            div[role="dialog"]:has(textarea) {
                position: fixed !important;
                top: 50% !important;
                left: 50% !important;
                transform: translate(-50%, -50%) !important;
                z-index: 2147483647 !important;
                max-width: 320px !important;
                width: 88% !important;
                max-height: 70vh !important;
                border-radius: 20px !important;
                box-shadow: 0 12px 36px rgba(0, 0, 0, 0.6) !important;
                margin: 0 !important;
                overflow: hidden !important;
            }
            div[role="presentation"]:has(div[role="dialog"] input) {
                z-index: 2147483647 !important;
            }
            body:has(div[role="dialog"] input) div[role="dialog"]:not(:has(input)) {
                display: none !important;
            }
            body:has(div[role="dialog"] input) div[aria-label*="Share" i]:not(:has(input)) {
                display: none !important;
            }

            /* Route-driven body padding: Only applied when island mode is NORMAL (feed, explore, profile) */
            html[data-fg-island="NORMAL"] body,
            html[data-fg-island="NORMAL"] #react-root,
            html[data-fg-island="NORMAL"] main {
                padding-bottom: 96px !important;
                box-sizing: border-box !important;
            }

            /* When on Reels (FLOATING), DMs/Comments (HIDDEN), or keyboard typing, remove padding completely */
            html[data-fg-island="FLOATING"] body,
            html[data-fg-island="FLOATING"] #react-root,
            html[data-fg-island="FLOATING"] main,
            html[data-fg-island="HIDDEN"] body,
            html[data-fg-island="HIDDEN"] #react-root,
            html[data-fg-island="HIDDEN"] main,
            body.focusgram-modal-open,
            body.focusgram-typing,
            body.focusgram-direct,
            body:has([role="dialog"]),
            body:has(input:focus),
            body:has(textarea:focus),
            body:has(div[contenteditable="true"]:focus) {
                padding-bottom: 0px !important;
            }

            /* Reels viewport and overlay offsets */
            :root {
                --fg-reel-bottom-offset: 16px;
                --fg-reel-scrubber-offset: 2px;
            }

            /* Reels transform swipe deck (preserve native overflow:hidden & translate3d swipe physics) */
            [data-fg-reel-deck="1"] {
                bottom: 0px !important;
                height: 100% !important;
                max-height: none !important;
            }

            /* Reels fixed scroller (higher specificity overrides FLOATING overflow lock if main/#react-root is the scroller) */
            [data-fg-reel-scroller],
            html[data-fg-island="FLOATING"] [data-fg-reel-scroller="1"] {
                bottom: 0px !important;
                height: 100% !important;
                max-height: none !important;
                overflow-y: auto !important;
                scroll-snap-type: y mandatory !important;
                scroll-snap-stop: normal !important;
                overscroll-behavior-y: contain !important;
                -webkit-overflow-scrolling: touch !important;
                touch-action: pan-y !important;
            }

            /* Relax mandatory snap only while pinned at the end of a loaded batch so pagination sentinels trigger cleanly */
            [data-fg-reel-scroller="1"][data-fg-batch-end="1"],
            html[data-fg-island="FLOATING"] [data-fg-reel-scroller="1"][data-fg-batch-end="1"] {
                scroll-snap-type: y proximity !important;
            }

            /* Container full-bleed lock for Reels */
            html[data-fg-island="FLOATING"],
            html[data-fg-island="FLOATING"] body,
            html[data-fg-island="FLOATING"] #react-root,
            html[data-fg-island="FLOATING"] main {
                height: 100% !important;
                min-height: 100% !important;
                max-height: 100% !important;
                width: 100% !important;
                margin: 0 !important;
                padding: 0 !important;
                overflow: hidden !important;
                background-color: #000000 !important;
            }

            /* Each Reel Card & Video Container: keep snap alignment on native scroll decks only */
            [data-fg-reel-card],
            [data-fg-reel] {
                min-height: 100% !important;
                width: 100% !important;
                box-sizing: border-box !important;
                background-color: #000000 !important;
            }
            [data-fg-reel-scroller="1"] [data-fg-reel-card],
            [data-fg-reel-scroller="1"] [data-fg-reel] {
                scroll-snap-align: start !important;
                scroll-snap-stop: normal !important;
            }

            /* Video scaling: edge-to-edge presentation */
            [data-fg-reel-card] video,
            [data-fg-reel] video,
            html[data-fg-island="FLOATING"] video {
                width: 100% !important;
                height: 100% !important;
                object-fit: cover !important;
                position: absolute !important;
                top: 0 !important;
                left: 0 !important;
                bottom: 0 !important;
                right: 0 !important;
            }

            /* Bottom metadata wrapper: LIFTED CLEANLY ABOVE THE FLOATING NAVBAR */
            [data-fg-reel-overlay] {
                bottom: var(--fg-reel-bottom-offset, 88px) !important;
                margin-bottom: 0px !important;
                z-index: 25 !important;
                pointer-events: auto !important;
            }

            /* Right-hand interaction rail (Like, Comment, Share, Bookmark, More, Audio disc) */
            [data-fg-reel-actions] {
                bottom: var(--fg-reel-bottom-offset, 88px) !important;
                z-index: 25 !important;
                pointer-events: auto !important;
            }

            /* Video Scrubber Progress Line: Sits right above the floating navbar */
            [data-fg-reel-scrubber],
            html[data-fg-island="FLOATING"] div[role="progressbar"],
            html[data-fg-island="FLOATING"] div[style*="bottom: 0"]:has(> div[style*="transform"]),
            html[data-fg-island="FLOATING"] div[style*="bottom: 0px"]:has(> div[style*="width"]) {
                bottom: var(--fg-reel-scrubber-offset, 76px) !important;
                z-index: 26 !important;
            }

            /* Comments bottom sheet & dialogs: Docked cleanly to viewport bottom above native navbar */
            html[data-fg-island="FLOATING"] div[role="dialog"],
            html[data-fg-island="FLOATING"] div[aria-modal="true"] {
                bottom: 0px !important;
                max-height: 80% !important;
            }

            form:has(textarea[placeholder*="comment" i]),
            form:has(input[placeholder*="comment" i]),
            div[role="dialog"] form,
            div[aria-modal="true"] form {
                padding-bottom: 8px !important;
                margin-bottom: 0px !important;
            }

            /* Full caption readability without hijacking arbitrary div[dir="auto"] containers */
            [data-fg-reel-caption],
            [data-fg-reel-overlay] span[dir="auto"] {
                color: #ffffff !important;
                text-shadow: 0 1px 4px rgba(0, 0, 0, 0.85) !important;
                word-break: break-word !important;
                line-height: 1.35 !important;
            }
            [data-fg-reel-caption] {
                max-height: 140px !important;
                overflow-y: auto !important;
            }

            /* Audio Banner / Track info */
            a[href*="/audio/"],
            a[href*="/audio/"] * {
                display: inline-flex !important;
                align-items: center !important;
                visibility: visible !important;
                opacity: 1 !important;
                color: #ffffff !important;
                font-weight: 600 !important;
                font-size: 13px !important;
                text-shadow: 0 1px 3px rgba(0, 0, 0, 0.85) !important;
            }

            /* Ensure comments sheet / input composer sits flush above keyboard without artificial gap */
            [role="dialog"] form,
            [role="dialog"] [style*="position: fixed"],
            [role="dialog"] [style*="position: absolute"],
            div._ac7o,
            div._ac76,
            div:has(> input[placeholder*="comment" i]),
            div:has(> textarea[placeholder*="comment" i]) {
                bottom: 0px !important;
            }
        `;

        if (currentSettings.dmExtendedFileUploadEnabled !== false) {
            css += `
                /* DM composer attach control for extended file uploads */
                body.focusgram-direct form:has([role="textbox"]),
                body.focusgram-direct form:has(textarea),
                body.focusgram-direct div:has(> [role="textbox"]),
                body.focusgram-direct div:has(> textarea) {
                    max-width: 100% !important;
                    overflow: visible !important;
                }
                body.focusgram-direct [data-fg-dm-composer] [role="list"],
                body.focusgram-direct form:has(input[type="file"]) [role="list"],
                body.focusgram-direct form:has(input[type="file"]) > div {
                    max-width: 100% !important;
                }
                body.focusgram-direct [data-fg-dm-attach-btn="1"] {
                    display: inline-flex !important;
                    align-items: center !important;
                    justify-content: center !important;
                    position: relative !important;
                    z-index: 50 !important;
                    width: 34px !important;
                    height: 34px !important;
                    min-width: 34px !important;
                    border-radius: 9999px !important;
                    border: none !important;
                    background: rgba(128, 128, 128, 0.14) !important;
                    color: inherit !important;
                    cursor: pointer !important;
                    flex-shrink: 0 !important;
                    margin: 0 4px !important;
                    padding: 0 !important;
                    pointer-events: auto !important;
                    transition: transform 0.12s ease, background-color 0.15s ease !important;
                    -webkit-tap-highlight-color: transparent !important;
                }
                body.focusgram-direct [data-fg-dm-attach-btn="1"]:active {
                    transform: scale(0.92) !important;
                    background: rgba(128, 128, 128, 0.28) !important;
                }
                body.focusgram-direct [data-fg-dm-attach-btn="1"] svg {
                    width: 18px !important;
                    height: 18px !important;
                    display: block !important;
                    pointer-events: none !important;
                }
            `;
        }

        /* DM attachment download buttons are independent of the upload toggle. */
        css += `
            body.focusgram-direct,
            body.focusgram-direct main [role="grid"] {
                max-width: 100vw !important;
                overflow-x: hidden !important;
            }
            body.focusgram-direct main [role="grid"],
            body.focusgram-direct main [role="row"],
            body.focusgram-direct main [role="listitem"],
            body.focusgram-direct main [data-fg-dm-file-card="1"],
            body.focusgram-direct main [data-fg-dm-dl-bound="1"] {
                max-width: 100% !important;
                min-width: 0 !important;
                box-sizing: border-box !important;
            }
            body.focusgram-direct main [data-fg-dm-file-card="1"] {
                width: auto !important;
                flex-shrink: 1 !important;
                max-width: min(76vw, 100%) !important;
                overflow: hidden !important;
            }
            body.focusgram-direct main [role="row"] div,
            body.focusgram-direct main [role="row"] span,
            body.focusgram-direct main [role="listitem"] div,
            body.focusgram-direct main [role="listitem"] span,
            body.focusgram-direct main [data-fg-dm-file-card="1"] *,
            body.focusgram-direct main [data-fg-dm-dl-bound="1"],
            body.focusgram-direct main [data-fg-dm-dl-bound="1"] * {
                max-width: 100% !important;
                min-width: 0 !important;
                flex-shrink: 1 !important;
                overflow-wrap: anywhere !important;
                word-break: break-word !important;
                white-space: normal !important;
            }
            body.focusgram-direct [data-fg-dm-file-dl="1"] {
                display: inline-flex !important;
                align-items: center !important;
                justify-content: center !important;
                width: 28px !important;
                height: 28px !important;
                min-width: 28px !important;
                border-radius: 9999px !important;
                border: 1px solid rgba(255, 255, 255, 0.22) !important;
                background: rgba(20, 20, 24, 0.78) !important;
                color: #ffffff !important;
                cursor: pointer !important;
                flex-shrink: 0 !important;
                margin: 4px 0 0 0 !important;
                padding: 0 !important;
                z-index: 20 !important;
                pointer-events: auto !important;
                box-shadow: 0 2px 8px rgba(0, 0, 0, 0.35) !important;
                transition: transform 0.12s ease !important;
                -webkit-tap-highlight-color: transparent !important;
            }
            body.focusgram-direct [data-fg-dm-file-dl="1"]:active {
                transform: scale(0.9) !important;
            }
            body.focusgram-direct [data-fg-dm-file-dl="1"] svg {
                width: 15px !important;
                height: 15px !important;
                display: block !important;
            }
        `;

        if (currentSettings.noStories) {
            css += `
                div[data-pagelet="story_tray"],
                [data-pagelet="story_tray"],
                [data-testid="story-tray"],
                [data-fg-stories-tray="true"] {
                    display: none !important;
                    visibility: hidden !important;
                    height: 0 !important;
                    min-height: 0 !important;
                    max-height: 0 !important;
                    overflow: hidden !important;
                    margin: 0 !important;
                    padding: 0 !important;
                }
            `;
        }

        if (currentSettings.noReels) {
            css += `
                a[href*="/reel"],
                a[href*="/reels"],
                div:has(> a[href*="/reel"]) {
                    display: none !important;
                }

                /* Block Reels: permanently blur feed videos & short video containers */
                html[data-fg-feed] article video,
                html[data-fg-feed] article div:has(> video),
                html[data-fg-feed] article div[data-fg-reel-container] {
                    filter: blur(24px) !important;
                    pointer-events: none !important;
                }
            `;
        }

        if (currentSettings.blurFeed) {
            css += `
                /* Feed Carousel Slides & Single Post Media - ONLY blur leaf media elements, NEVER parent wrappers! */
                article img:not(header img):not([data-fg-reveal]):not(.fg-unblurred),
                article video:not([data-fg-reveal]):not(.fg-unblurred),
                html[data-fg-feed] article img:not(header img):not([data-fg-reveal]):not(.fg-unblurred),
                html[data-fg-feed] article video:not([data-fg-reveal]):not(.fg-unblurred),
                article div[style*="aspect-ratio"]:not([data-fg-reveal]):not(.fg-unblurred),
                article div:has(> img):not(header *):not([data-fg-reveal]):not(.fg-unblurred),
                article div:has(> video):not([data-fg-reveal]):not(.fg-unblurred),
                article ul li:not([data-fg-reveal]):not(.fg-unblurred),
                article div[role="group"]:not([data-fg-reveal]):not(.fg-unblurred) {
                    filter: blur(28px) !important;
                    transition: filter 0.25s ease-in-out !important;
                }

                /* Preserve feed header avatars unblurred */
                article header img,
                article header * {
                    filter: none !important;
                }

                /* Modal dialog articles must NEVER be blurred */
                div[role="dialog"] article,
                div[role="dialog"] article * {
                    filter: none !important;
                }
            `;
        }

        if (currentSettings.blurExplore) {
            css += `
                html[data-fg-explore] main a[href*="/p/"]:not([data-fg-reveal]):not(.fg-unblurred) img,
                html[data-fg-explore] main a[href*="/reel/"]:not([data-fg-reveal]):not(.fg-unblurred) img,
                main a[href*="/explore/"]:not([data-fg-reveal]):not(.fg-unblurred) img {
                    filter: blur(24px) !important;
                    transition: filter 0.2s ease-in-out !important;
                }
            `;
        }

        if (currentSettings.blurReels) {
            css += `
                main div:has(> video):not([data-fg-reveal]):not(.fg-unblurred),
                article div:has(> video):not([data-fg-reveal]):not(.fg-unblurred),
                div[data-fg-reel-container]:not([data-fg-reveal]):not(.fg-unblurred) video {
                    filter: blur(24px) !important;
                    transition: filter 0.2s ease-in-out !important;
                }
            `;
        }

        css += `
            [data-fg-reveal],
            [data-fg-reveal] img,
            [data-fg-reveal] video,
            [data-fg-reveal] canvas,
            [data-fg-reveal] div,
            .fg-unblurred,
            .fg-unblurred img,
            .fg-unblurred video,
            .fg-unblurred canvas,
            .fg-unblurred div,
            article[data-fg-reveal] img,
            article[data-fg-reveal] video,
            article[data-fg-reveal] canvas,
            article.fg-unblurred img,
            article.fg-unblurred video,
            article.fg-unblurred canvas,
            article li[data-fg-reveal] img,
            article li[data-fg-reveal] video,
            article li.fg-unblurred img,
            article li.fg-unblurred video,
            article div[role="group"][data-fg-reveal] img,
            article div[role="group"][data-fg-reveal] video,
            article div[role="group"].fg-unblurred img,
            article div[role="group"].fg-unblurred video,
            html[data-fg-feed] article[data-fg-reveal] img,
            html[data-fg-feed] article[data-fg-reveal] video,
            html[data-fg-feed] article[data-fg-reveal] canvas,
            html[data-fg-feed] article.fg-unblurred img,
            html[data-fg-feed] article.fg-unblurred video,
            html[data-fg-feed] article.fg-unblurred canvas {
                filter: none !important;
            }

            /* Comment GIFs, sticker picker, and comment media must NEVER be blurred */
            img[src*="giphy"],
            img[src*="tenor"],
            img[alt*="GIF" i],
            img[alt*="gif" i],
            div[role="dialog"] img[src*="giphy"],
            div[aria-modal="true"] img[src*="giphy"],
            article ul img[src*="giphy"],
            ul[class*="comment" i] img,
            form img[src*="giphy"],
            form img[src*="tenor"] {
                filter: none !important;
            }
        `;

        if (currentSettings.hideLikeCounts) {
            css += `
                a[href*="/liked_by/"],
                section a[href*="/liked_by/"],
                span:has(> a[href*="/liked_by/"]),
                div:has(> a[href*="/liked_by/"]),
                section:has(svg[aria-label="Like"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)),
                section:has(svg[aria-label="Unlike"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)),
                section:has(svg[aria-label="Activity Feed"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)) {
                    display: none !important;
                }
            `;
        }

        if (currentSettings.hideFollowerCounts) {
            css += `
                a[href*="/followers/"] span,
                a[href*="/following/"] span,
                header section ul li span,
                ul li:has(a[href*="/followers/"]) span,
                ul li:has(a[href*="/following/"]) span {
                    opacity: 0 !important;
                    visibility: hidden !important;
                    pointer-events: none !important;
                }
            `;
        }

        if (currentSettings.hideShopTab) {
            css += `
                a[href*="/shop"],
                a[href*="/shopping"] {
                    display: none !important;
                }
            `;
        }

        if (currentSettings.hideNotesTray && isNotesInboxLanding()) {
            css += `
                html[data-fg-direct-inbox="true"] ul:has(li .xsnw5ke),
                html[data-fg-direct-inbox="true"] div[role="presentation"][data-interactable]:has(ul:has(li .xsnw5ke)),
                html[data-fg-direct-inbox="true"] div:has(> div > div > ul:has(li .xsnw5ke)),
                html[data-fg-direct-inbox="true"] div[data-fg-notes-tray="true"] {
                    display: none !important;
                    visibility: hidden !important;
                    height: 0 !important;
                    min-height: 0 !important;
                    max-height: 0 !important;
                    overflow: hidden !important;
                    margin: 0 !important;
                    padding: 0 !important;
                }
            `;
        }

        if (currentSettings.grayscale) {
            css += `
                html {
                    filter: grayscale(100%) !important;
                    -webkit-filter: grayscale(100%) !important;
                }
            `;
        }

        if (currentSettings.hideSuggestedPosts) {
            css += `
                div[data-testid="suggested-users"] {
                    display: none !important;
                }
                article:has(a[href*="/explore/people/"]),
                [data-fg-suggested-hidden="true"] {
                    height: 1px !important;
                    min-height: 1px !important;
                    max-height: 1px !important;
                    overflow: hidden !important;
                    opacity: 0 !important;
                    pointer-events: none !important;
                    margin: 0 !important;
                    padding: 0 !important;
                    border: none !important;
                }
            `;
        }

        if (currentSettings.hideFeedPosts || currentSettings.minimalMode) {
            css += `
                main article:not([role="dialog"] article),
                div[role="feed"] article,
                main [data-pagelet="Feed"],
                div[data-testid="feed-container"],
                section > main div:has(> article) {
                    display: none !important;
                    visibility: hidden !important;
                    height: 0 !important;
                    min-height: 0 !important;
                    max-height: 0 !important;
                    overflow: hidden !important;
                    margin: 0 !important;
                    padding: 0 !important;
                }
            `;
        }

        if (currentSettings.minimalMode) {
            css += `
                main article:not([role="dialog"] article),
                div[role="feed"] article,
                a[href*="/explore"],
                a[href*="/reels"],
                div[data-pagelet="story_tray"],
                [data-testid="story-tray"],
                [data-fg-stories-tray="true"],
                article footer section + div,
                div[data-testid="suggested-users"] {
                    display: none !important;
                    visibility: hidden !important;
                }
            `;
        }

        let styleEl = document.getElementById(STYLE_ID);
        if (!styleEl) {
            styleEl = document.createElement('style');
            styleEl.id = STYLE_ID;
            styleEl.type = 'text/css';
            const head = document.head || document.documentElement;
            if (head) head.appendChild(styleEl);
        }
        styleEl.textContent = css;
    }

    // Bottom navbar trimming.
    function hideNav() {
        try {
            if (window.location.pathname.startsWith('/direct')) return;
            // Find Instagram's bottom navigation bar by walking up from Home/Explore links to the fixed bottom container
            // Exclude direct inbox links so share sheets and chats are NEVER mistaken for bottom nav
            const homeTargets = document.querySelectorAll('a[href="/"], a[href="/?variant=home"], svg[aria-label="Home"], a[href*="/explore/"]');
            for (let i = 0; i < homeTargets.length; i++) {
                let el = homeTargets[i].closest('a') || homeTargets[i];
                while (el && el !== document.body && el !== document.documentElement) {
                    if (el.getAttribute('role') === 'dialog' || el.getAttribute('aria-modal') === 'true' || el.tagName === 'ARTICLE' || el.tagName === 'FORM' || el.tagName === 'MAIN') {
                        break;
                    }
                    const cs = window.getComputedStyle(el);
                    const rect = el.getBoundingClientRect();
                    const isFixedOrSticky = cs.position === 'fixed' || cs.position === 'sticky';
                    // A bottom nav bar is strictly <= 75px in height and docked right at the bottom edge
                    const isDockedAtBottom = (rect.height > 28 && rect.height <= 75) &&
                                             (rect.bottom >= (window.innerHeight - 8)) &&
                                             (rect.top >= (window.innerHeight - 85));

                    if (isFixedOrSticky && isDockedAtBottom) {
                        el.setAttribute('data-fg-hide', '1');
                        el.setAttribute('data-focusgram-hidden-bottom-bar', 'true');
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('visibility', 'hidden', 'important');
                        el.style.setProperty('height', '0px', 'important');
                        el.style.setProperty('pointer-events', 'none', 'important');
                        break;
                    }
                    el = el.parentElement;
                }
            }

            // Also tag any role="tablist", nav, or footer docked at bottom (strictly <= 75px height)
            document.querySelectorAll('[role="tablist"], nav, footer, div[role="navigation"]').forEach(el => {
                if (!el.closest('[role="dialog"]') && !el.closest('[aria-modal="true"]') && !el.closest('article') && !el.closest('form') && !el.closest('main')) {
                    const cs = window.getComputedStyle(el);
                    const rect = el.getBoundingClientRect();
                    const isFixedOrSticky = cs.position === 'fixed' || cs.position === 'sticky';
                    const isDockedAtBottom = (rect.height > 28 && rect.height <= 75) &&
                                             (rect.bottom >= (window.innerHeight - 8)) &&
                                             (rect.top >= (window.innerHeight - 85));
                    if (isFixedOrSticky && isDockedAtBottom && el.querySelector('a[href*="/explore"], a[href="/"], svg[aria-label="Home"]')) {
                        el.setAttribute('data-fg-hide', '1');
                        el.setAttribute('data-focusgram-hidden-bottom-bar', 'true');
                        el.style.setProperty('display', 'none', 'important');
                        el.style.setProperty('visibility', 'hidden', 'important');
                        el.style.setProperty('height', '0px', 'important');
                        el.style.setProperty('pointer-events', 'none', 'important');
                    }
                }
            });

            if (currentSettings.hideNotesTray && isNotesInboxLanding()) {
                document.querySelectorAll('div.x1c4vz4f, div[role="presentation"][data-interactable]').forEach(container => {
                    if (container.querySelector('ul') || container.querySelector('.xsnw5ke')) {
                        hideNotesTrayElement(container);
                    }
                });
            }
        } catch (_) {}
    }

    // Continuously observe DOM mutations to hide bottom navigation immediately
    try {
        let hideNavDebounceTimer = null;
        const hideNavDebounce = 100; // ms
        
        new MutationObserver(() => {
            clearTimeout(hideNavDebounceTimer);
            hideNavDebounceTimer = setTimeout(() => {
                hideNav();
            }, hideNavDebounce);
        }).observe(document.documentElement || document, { childList: true, subtree: true });
    } catch (_) {}




    // Reels interaction tracking and history recorder.
    let lastTrackedReelCode = null;
    let lastTrackedCaption = '';
    let lastTrackedAuthor = '';
    let lastTrackedVideo = null;
    let lastTrackedVideoSrc = '';
    let lastTrackedCard = null;
    let lastTrackedScrollTop = -1;
    let initialEntryVideo = null;
    let isInitialReelOnTabEntry = true;
    const harvestedReels = new Map();

    function handleReelMetaEvent(raw) {
        try {
            const data = typeof raw === 'string' ? JSON.parse(raw) : raw;
            if (data && data.code) {
                const existing = harvestedReels.get(data.code) || {};
                const updated = {
                    author: data.author || existing.author || '',
                    caption: data.caption || existing.caption || ''
                };
                harvestedReels.set(data.code, updated);

                if (lastTrackedReelCode === data.code) {
                    let changed = false;
                    if (!lastTrackedAuthor && updated.author) {
                        lastTrackedAuthor = updated.author;
                        changed = true;
                    }
                    if (!lastTrackedCaption && updated.caption) {
                        lastTrackedCaption = updated.caption;
                        changed = true;
                    }
                    if (changed) {
                        postToNative({
                            action: 'reelWatched',
                            type: 'meta',
                            code: data.code,
                            url: 'https://www.instagram.com/reel/' + data.code + '/',
                            title: lastTrackedCaption || (lastTrackedAuthor ? ('Reel by @' + lastTrackedAuthor) : ''),
                            caption: lastTrackedCaption,
                            author: lastTrackedAuthor,
                            thumbnail: ''
                        });
                    }
                }
            }
        } catch (_) {}
    }

    document.addEventListener('focusgram:reel-meta', (e) => handleReelMetaEvent(e.detail), true);
    window.addEventListener('focusgram:reel-meta', (e) => handleReelMetaEvent(e.detail), true);

    function countDistinctReelLinks(el) {
        if (!el || typeof el.querySelectorAll !== 'function') return 0;
        const seen = new Set();
        const links = el.querySelectorAll('a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"]');
        for (let i = 0; i < links.length; i++) {
            const href = links[i].getAttribute('href') || '';
            if (href.includes('/audio/')) continue;
            const m = href.match(/\/(?:reel|reels|p)\/([A-Za-z0-9_-]{4,})/);
            if (m) seen.add(m[1]);
            if (seen.size > 1) return seen.size;
        }
        return seen.size;
    }

    function isTransformReelDeck(el) {
        if (!el || !el.children || el.children.length < 2) return false;
        let transformedSlides = 0;
        for (let i = 0; i < el.children.length; i++) {
            const child = el.children[i];
            if (!child || !child.style) continue;
            const tr = child.style.transform || '';
            const pos = child.style.position || '';
            if (pos === 'absolute' && (tr.includes('translate3d(') || tr.includes('translateY(') || tr === 'none')) {
                transformedSlides++;
                if (transformedSlides >= 2) return true;
            }
        }
        return false;
    }

    function pickBestVisibleReelVideo(videos, vh) {
        let best = null;
        let bestScore = -1;
        for (let i = 0; i < videos.length; i++) {
            const v = videos[i];
            const rect = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
            if (!rect || rect.height < 100) continue;
            const visibleHeight = Math.max(0, Math.min(rect.bottom, vh) - Math.max(rect.top, 0));
            if (visibleHeight <= 0) continue;
            const centerDist = Math.abs((rect.top + rect.height / 2) - vh / 2);
            const playingBonus = (!v.paused && visibleHeight >= vh * 0.45) ? (vh * 0.25) : 0;
            const score = visibleHeight + playingBonus - centerDist * 0.25;
            if (score > bestScore) {
                bestScore = score;
                best = v;
            }
        }
        return best || videos[0] || null;
    }

    function isSingleReelCardCandidate(el, vh) {
        if (!el || el === document.body || el === document.documentElement || el.tagName === 'MAIN' || el.id === 'react-root') {
            return false;
        }
        if (el.hasAttribute('data-fg-reel-scroller') || el.hasAttribute('data-fg-reel-deck') ||
            isTransformReelDeck(el) || el.querySelectorAll('video').length > 1) {
            return false;
        }
        try {
            const cs = window.getComputedStyle(el);
            if (/(scroll|auto)/.test(cs.overflowY) && el.scrollHeight > el.clientHeight + 20) {
                return false;
            }
        } catch (_) {}
        const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        if (rect && rect.height > vh * 1.25) return false;
        if (el.scrollHeight && el.scrollHeight > vh * 1.45) return false;
        if (countDistinctReelLinks(el) > 1) return false;
        return true;
    }

    function isVideoCenteredInViewport(v, vh) {
        if (!v || !v.isConnected) return false;
        const r = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
        if (!r || r.height <= 100) return false;
        const visibleHeight = Math.max(0, Math.min(r.bottom, vh) - Math.max(r.top, 0));
        return visibleHeight >= vh * 0.45;
    }

    function isReelCardLinkElement(link) {
        if (!link) return false;
        if (link.closest('header, nav, [role="navigation"], [role="banner"]')) return false;
        const href = (link.getAttribute('href') || '').toLowerCase();
        if (!href || href.includes('applink.instagram.com') || href.includes('/audio/')) return false;
        return true;
    }

    function hasVisibleCardForCode(code, vh) {
        if (!code) return false;
        const links = document.querySelectorAll(`a[href*="/reel/${code}"], a[href*="/reels/${code}"], a[href*="/p/${code}"]`);
        for (let i = 0; i < links.length; i++) {
            const link = links[i];
            if (!isReelCardLinkElement(link)) continue;
            const card = findReelCardForVideo(link) || link;
            const r = card.getBoundingClientRect ? card.getBoundingClientRect() : null;
            if (r && r.height > 0 && r.bottom > 80 && r.top < vh - 80) {
                return true;
            }
        }
        return false;
    }

    const RESERVED_PATH_SEGMENTS = new Set([
        'home', 'explore', 'reels', 'reel', 'direct', 'stories', 'p',
        'accounts', 'legal', 'about', 'audio', 'tags', 'hashtags', 'videos', 'clips', 'instagram'
    ]);

    function sanitizeAuthorCandidate(raw) {
        const clean = String(raw || '').trim().replace(/^@+/, '');
        if (!clean || clean.startsWith('#') || /\s/.test(clean)) return '';
        if (RESERVED_PATH_SEGMENTS.has(clean.toLowerCase())) return '';
        return clean;
    }

    function isNonCaptionChromeText(raw, author) {
        const txt = String(raw || '').trim();
        if (txt.length < 2) return true;
        const lower = txt.toLowerCase();
        if (author && (lower === author.toLowerCase() || lower === '@' + author.toLowerCase())) return true;
        if (/^(?:follow|following|requested|watch\s+more|view\s+profile|sign\s+up|install\s+now|learn\s+more|shop\s+now|see\s+details|view\s+insights|boost\s+reel|more|[….]+\s*more)$/i.test(lower)) return true;
        if (lower === 'original audio' || lower.includes('· original audio')) return true;
        if (/^\d+[\d,.]*\s*[KkMmBb]?$/.test(txt)) return true;
        if (lower.startsWith('liked by ') || lower.startsWith('verified')) return true;
        if (/^(?:ad|sponsored|paid\s+partnership)$/i.test(lower)) return true;
        if (/^(?:like|likes|comment|comments|share|shares|save|remix|send|audio|music|tagged|explore|reels|reel)$/i.test(lower)) return true;
        return false;
    }

    function extractVisibleCaptionText(el) {
        if (!el) return '';
        let txt = '';
        if (typeof el.cloneNode === 'function' && el.querySelector && el.querySelector('[aria-hidden="true"]')) {
            const clone = el.cloneNode(true);
            clone.querySelectorAll('[aria-hidden="true"]').forEach(hidden => hidden.remove());
            txt = clone.textContent || '';
        } else {
            txt = el.textContent || '';
        }
        return txt.replace(/\s*(?:…|\.\.\.)\s*more\s*$/i, '').replace(/\s+/g, ' ').trim();
    }

    function extractReelAuthorFromCard(card) {
        if (!card || typeof card.querySelectorAll !== 'function') return '';
        const priorityLinks = card.querySelectorAll('a[href$="/reels/"][role="link"], a[href$="/reels/"], a[href*="/reels/"]:has(img), header a[href^="/"], a[href^="/"]:has(img[alt*="profile" i]), a[href^="/"]:has(img)');
        for (let i = 0; i < priorityLinks.length; i++) {
            const link = priorityLinks[i];
            if (link.closest('header, nav, [role="navigation"], [role="banner"]')) continue;
            const href = (link.getAttribute('href') || '').trim();
            if (!href || href.includes('applink.instagram.com') || href.includes('/audio/') || href.includes('/explore/') || href.includes('/tags/')) continue;
            const seg = href.replace(/^\/+|\/+$/g, '').split('/')[0];
            const author = sanitizeAuthorCandidate(seg);
            if (author) return author;
        }
        const links = card.querySelectorAll('a[href^="/"]:not([href*="/audio/"]):not([href*="/explore/"]):not([href*="/tags/"]):not([href*="/p/"])');
        for (let i = 0; i < links.length; i++) {
            if (links[i].closest('header, nav, [role="navigation"], [role="banner"]')) continue;
            const href = (links[i].getAttribute('href') || '').trim();
            if (href.startsWith('/reel/') || href.startsWith('/reels/')) continue;
            const seg = href.replace(/^\/+|\/+$/g, '').split('/')[0];
            const author = sanitizeAuthorCandidate(seg);
            if (author) return author;
        }
        return '';
    }

    function extractReelCaptionFromCard(card, author) {
        if (!card || typeof card.querySelectorAll !== 'function') return '';
        const tiers = [
            card.querySelectorAll('div.x1xmf6yo [dir="auto"], div.x1xmf6yo > span, div.x1xmf6yo'),
            card.querySelectorAll('h1, h2, span[dir="auto"], div[dir="auto"], p, span')
        ];
        const cleanAuthor = author ? author.toLowerCase().replace(/^@/, '') : '';
        for (let t = 0; t < tiers.length; t++) {
            const candidates = tiers[t];
            for (let i = 0; i < candidates.length; i++) {
                const el = candidates[i];
                if (el.closest('a[href*="/audio/"], a[href$="/reels/"], header, nav, [role="navigation"], [role="banner"], [data-fg-reel-actions], [aria-hidden="true"]')) continue;
                if (el.querySelector && el.querySelector('video, a[href$="/reels/"]')) continue;
                const btnParent = el.closest('button, [role="button"]');
                if (btnParent && (btnParent.tagName === 'BUTTON' || btnParent.querySelector('svg[aria-label], svg'))) continue;

                let txt = extractVisibleCaptionText(el);
                if (!txt || txt.length < 2) continue;
                if (cleanAuthor) {
                    if (txt.toLowerCase().startsWith(cleanAuthor)) {
                        txt = txt.slice(cleanAuthor.length).trim().replace(/^[:\-–—\s]+/, '').trim();
                    } else if (txt.toLowerCase().startsWith('@' + cleanAuthor)) {
                        txt = txt.slice(cleanAuthor.length + 1).trim().replace(/^[:\-–—\s]+/, '').trim();
                    }
                }
                if (isNonCaptionChromeText(txt, author)) continue;
                return txt.slice(0, 300);
            }
        }
        return '';
    }

    function getMetaTagReelInfo(code) {
        if (!code) return { author: '', caption: '' };
        try {
            const canon = document.querySelector('link[rel="canonical"]')?.getAttribute('href') || '';
            const ogUrl = document.querySelector('meta[property="og:url"]')?.getAttribute('content') || '';
            if (!canon.includes(code) && !ogUrl.includes(code)) {
                return { author: '', caption: '' };
            }
            let author = '';
            let caption = '';
            const metaDesc = document.querySelector('meta[property="og:description"], meta[name="description"]');
            if (metaDesc && metaDesc.content) {
                const m = metaDesc.content.match(/-\s*([A-Za-z0-9._]+)\s+on\s+[^:]+:\s*["“](.*?)["”]/s);
                if (m) {
                    author = sanitizeAuthorCandidate(m[1]);
                    if (m[2] && !isNonCaptionChromeText(m[2], author)) caption = m[2].trim().slice(0, 300);
                }
            }
            if ((!author || !caption) && document.title) {
                const m = document.title.match(/^([^:]+?)\s+on\s+Instagram:\s*["“](.*?)["”]/s);
                if (m) {
                    if (!author) author = sanitizeAuthorCandidate(m[1]);
                    if (!caption && m[2] && !isNonCaptionChromeText(m[2], author)) caption = m[2].trim().slice(0, 300);
                }
            }
            return { author, caption };
        } catch (_) {
            return { author: '', caption: '' };
        }
    }

    function findReelCardForVideo(v) {
        if (!v) return null;
        const vh = window.innerHeight || 800;
        const tagged = v.closest('article, [data-fg-reel-card]');
        if (tagged && isSingleReelCardCandidate(tagged, vh)) {
            const tr = tagged.getBoundingClientRect ? tagged.getBoundingClientRect() : null;
            if ((!tr || tr.height > 0) &&
                (tagged.tagName === 'ARTICLE' || tagged.querySelector('a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"], a[href*="/audio/"]'))) {
                return tagged;
            }
        }

        let p = v.parentElement;
        let best = null;
        while (p && p !== document.body && p !== document.documentElement && p.tagName !== 'MAIN') {
            if (!isSingleReelCardCandidate(p, vh)) {
                break;
            }
            const rect = p.getBoundingClientRect ? p.getBoundingClientRect() : null;
            if ((!rect || rect.height >= vh * 0.45 || rect.height === 0) &&
                (p.querySelector('a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"]') ||
                 p.querySelector('a[href*="/audio/"]') || p.querySelector('header') || p.querySelector('a[role="link"]:not([href*="/audio/"])'))) {
                best = p;
            }
            p = p.parentElement;
        }
        if (best) return best;
        if (tagged && isSingleReelCardCandidate(tagged, vh)) return tagged;
        return v.parentElement;
    }

    function getReelScrollTop() {
        const scroller = document.querySelector('[data-fg-reel-scroller="1"]');
        if (scroller && scroller !== window) return scroller.scrollTop || 0;
        return window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0;
    }

    function checkAndTrackActiveReel() {
        const path = window.location.pathname || '';
        // Only run when user is on Reels or viewing a Reel
        if (!path.startsWith('/reels') && !path.startsWith('/reel')) {
            isInitialReelOnTabEntry = true;
            lastTrackedReelCode = null;
            lastTrackedVideo = null;
            lastTrackedVideoSrc = '';
            lastTrackedCard = null;
            lastTrackedScrollTop = -1;
            initialEntryVideo = null;
            return;
        }

        let code = null;

        // 1. Direct URL check: /reel/<code> or /reels/<code>
        const urlMatch = path.match(/\/(?:reel|reels)\/([A-Za-z0-9_-]{4,})/);
        if (urlMatch && !['reels', 'reel', 'audio', 'videos', 'clips', 'explore', 'home', 'direct', 'stories'].includes(urlMatch[1].toLowerCase())) {
            code = urlMatch[1];
        }

        const vh = window.innerHeight || 800;
        const videos = Array.from(document.querySelectorAll('video'));
        const centeredVideo = pickBestVisibleReelVideo(videos, vh);
        if (isInitialReelOnTabEntry && !initialEntryVideo && centeredVideo) {
            initialEntryVideo = centeredVideo;
        }

        let activeCard = null;

        // 2. Identify the active reel card (exclude <header>/<nav>/applink links)
        if (code) {
            const codeLinks = document.querySelectorAll(`a[href*="/reel/${code}/"], a[href*="/reels/${code}/"], a[href*="/p/${code}/"]`);
            for (let i = 0; i < codeLinks.length; i++) {
                if (!isReelCardLinkElement(codeLinks[i])) continue;
                const cand = findReelCardForVideo(codeLinks[i]);
                if (cand && isSingleReelCardCandidate(cand, vh)) {
                    activeCard = cand;
                    break;
                }
            }
        }

        if (!activeCard && centeredVideo) {
            activeCard = findReelCardForVideo(centeredVideo);
        }

        let activeVideo = (activeCard && activeCard.querySelector('video')) || centeredVideo;

        if (!code && activeCard) {
            const reelLinks = Array.from(activeCard.querySelectorAll('a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"]'));
            for (const l of reelLinks) {
                const href = l.getAttribute('href') || '';
                if (href.includes('/audio/')) continue;
                const m = href.match(/\/(?:reel|reels|p)\/([A-Za-z0-9_-]{4,})/);
                if (m && !['reels', 'reel', 'audio', 'videos', 'clips', 'explore', 'home', 'direct', 'stories'].includes(m[1].toLowerCase())) {
                    code = m[1];
                    break;
                }
            }
        }

        // Bounded ancestor link search if activeCard was narrower than the link row.
        if (!code && activeVideo) {
            let p = activeVideo.parentElement;
            while (p && p !== document.body && p !== document.documentElement && p.tagName !== 'MAIN') {
                if (p.hasAttribute('data-fg-reel-scroller') || p.querySelectorAll('video').length > 1) break;
                const r = p.getBoundingClientRect ? p.getBoundingClientRect() : null;
                if (r && r.height > vh * 1.25) break;
                const reelLinks = Array.from(p.querySelectorAll('a[href*="/reel/"], a[href*="/reels/"], a[href*="/p/"]'));
                for (const l of reelLinks) {
                    const href = l.getAttribute('href') || '';
                    if (href.includes('/audio/')) continue;
                    const m = href.match(/\/(?:reel|reels|p)\/([A-Za-z0-9_-]{4,})/);
                    if (m && !['reels', 'reel', 'audio', 'videos', 'clips', 'explore', 'home', 'direct', 'stories'].includes(m[1].toLowerCase())) {
                        code = m[1];
                        break;
                    }
                }
                if (code) break;
                p = p.parentElement;
            }
        }

        // Fallback: match active video URL against harvested GraphQL/clips metadata cache.
        if (!code && activeVideo) {
            const cleanSrc = (activeVideo.currentSrc || activeVideo.src || '').split('?')[0];
            if (cleanSrc) {
                try {
                    const rawWin = window.wrappedJSObject;
                    const harvest = rawWin && rawWin.__fg_media_harvest ? rawWin.__fg_media_harvest : null;
                    if (harvest) {
                        for (const [k, item] of Object.entries(harvest)) {
                            const vUrl = item && item.videoUrl ? String(item.videoUrl).split('?')[0] : '';
                            if (vUrl && (cleanSrc.includes(vUrl) || vUrl.includes(cleanSrc))) {
                                code = k;
                                break;
                            }
                        }
                    }
                    if (!code) {
                        const cacheEl = document.getElementById('fg-meta-cache');
                        if (cacheEl) {
                            for (const attr of Array.from(cacheEl.attributes)) {
                                if (!attr.name.startsWith('data-reel-')) continue;
                                try {
                                    const entry = JSON.parse(attr.value);
                                    const vUrl = entry && entry.videoUrl ? String(entry.videoUrl).split('?')[0] : '';
                                    if (vUrl && (cleanSrc.includes(vUrl) || vUrl.includes(cleanSrc))) {
                                        code = entry.code || attr.name.slice('data-reel-'.length);
                                        break;
                                    }
                                } catch (_) {}
                            }
                        }
                    }
                } catch (_) {}
            }
        }

        // If no valid reel shortcode found, DO NOT track
        if (!code || code === 'reels' || code === 'reel' || code === 'audio') return;

        // If this reel card is confirmed as an ad, DO NOT count or log it (never block URL-based tracking on a shared container).
        if (activeCard && !activeCard.hasAttribute('data-fg-reel-scroller') && activeCard.querySelectorAll('video').length <= 1) {
            if (activeCard.hasAttribute('data-fg-reel-ad') || activeCard.getAttribute('data-fg-ad') === '1') {
                return;
            }
            if (!urlMatch) {
                const adPill = activeCard.querySelector('[aria-label="Ad"], a[href*="/ads/"], a[href*="/ad_"]');
                if (adPill) return;
            }
        }

        let author = '';
        let caption = '';

        // Source 1: Check memory cache from previous API events
        if (code && harvestedReels.has(code)) {
            const h = harvestedReels.get(code);
            if (h.author && !String(h.author).startsWith('#')) author = h.author;
            if (h.caption && !isNonCaptionChromeText(h.caption, author)) caption = h.caption.slice(0, 300);
        }

        // Source 2: Check hidden DOM cache element (#fg-meta-cache)
        if (code && (!author || !caption)) {
            const cacheEl = document.getElementById('fg-meta-cache');
            if (cacheEl && cacheEl.hasAttribute('data-reel-' + code)) {
                try {
                    const cached = JSON.parse(cacheEl.getAttribute('data-reel-' + code));
                    if (!author && cached.author && !String(cached.author).startsWith('#')) author = cached.author;
                    if (!caption && cached.caption && !isNonCaptionChromeText(cached.caption, author)) caption = cached.caption.slice(0, 300);
                } catch (_) {}
            }
        }

        // Source 3: Extract Author and Caption from the visible activeCard DOM before stale head tags
        if (!author && activeCard) {
            author = extractReelAuthorFromCard(activeCard);
        }
        if (!caption && activeCard) {
            caption = extractReelCaptionFromCard(activeCard, author);
        }

        // Source 4: Head meta tags only when canonical/og:url explicitly matches the active shortcode
        if (!caption || !author) {
            const headMeta = getMetaTagReelInfo(code);
            if (!author && headMeta.author) author = headMeta.author;
            if (!caption && headMeta.caption) caption = headMeta.caption;
        }

        // Cache whatever we resolved
        if (code && (author || caption)) {
            const existing = harvestedReels.get(code) || {};
            harvestedReels.set(code, {
                author: author || existing.author || '',
                caption: caption || existing.caption || ''
            });
        }

        const reelUrl = 'https://www.instagram.com/reel/' + code + '/';
        lastActiveMediaUrl = reelUrl;
        lastActiveMediaTimestamp = Date.now();

        const currentVideoSrc = activeVideo ? (activeVideo.currentSrc || activeVideo.src || '') : '';
        const currentScrollTop = getReelScrollTop();

        // If code hasn't changed, check if metadata or video reference became available later
        if (code === lastTrackedReelCode) {
            if (!lastTrackedVideo && activeVideo) lastTrackedVideo = activeVideo;
            if (!lastTrackedVideoSrc && currentVideoSrc) lastTrackedVideoSrc = currentVideoSrc;
            if (!lastTrackedCard && activeCard) lastTrackedCard = activeCard;
            if (lastTrackedScrollTop < 0) lastTrackedScrollTop = currentScrollTop;
            if ((!lastTrackedCaption && caption) || (!lastTrackedAuthor && author)) {
                if (caption) lastTrackedCaption = caption;
                if (author) lastTrackedAuthor = author;
                postToNative({
                    action: 'reelWatched',
                    type: 'meta',
                    code: code,
                    url: reelUrl,
                    title: lastTrackedCaption || (lastTrackedAuthor ? ('Reel by @' + lastTrackedAuthor) : ''),
                    caption: lastTrackedCaption,
                    author: lastTrackedAuthor,
                    thumbnail: ''
                });
            }
            return;
        }

        // Handle initial reel vs subsequent scrolled reels
        if (isInitialReelOnTabEntry) {
            isInitialReelOnTabEntry = false;
            const movedPastInitialVideo = Boolean(initialEntryVideo && activeVideo && activeVideo !== initialEntryVideo);
            lastTrackedReelCode = code;
            lastTrackedCaption = caption;
            lastTrackedAuthor = author;
            lastTrackedVideo = activeVideo || null;
            lastTrackedVideoSrc = currentVideoSrc;
            lastTrackedCard = activeCard || null;
            lastTrackedScrollTop = currentScrollTop;

            postToNative({
                action: 'reelWatched',
                type: movedPastInitialVideo ? 'reelViewed' : 'meta',
                code: code,
                url: reelUrl,
                title: caption || (author ? ('Reel by @' + author) : ''),
                caption: caption,
                author: author || '',
                thumbnail: ''
            });
            return;
        }

        // Guard against URL-only bumps when stuck on the exact same unmoved reel frame.
        const scrolledEnough = lastTrackedScrollTop >= 0 &&
            Math.abs(currentScrollTop - lastTrackedScrollTop) >= Math.max(80, Math.round(vh * 0.35));
        const metadataChanged = Boolean(
            (author && lastTrackedAuthor && author !== lastTrackedAuthor) ||
            (caption && lastTrackedCaption && caption !== lastTrackedCaption)
        );
        if (lastTrackedVideo &&
            activeVideo === lastTrackedVideo &&
            isVideoCenteredInViewport(activeVideo, vh) &&
            lastTrackedVideoSrc &&
            currentVideoSrc === lastTrackedVideoSrc &&
            !scrolledEnough &&
            !metadataChanged &&
            !hasVisibleCardForCode(code, vh)) {
            return;
        }

        // Subsequent reel scrolled to: fire IMMEDIATELY with zero artificial delay!
        lastTrackedReelCode = code;
        lastTrackedCaption = caption;
        lastTrackedAuthor = author;
        lastTrackedVideo = activeVideo || null;
        lastTrackedVideoSrc = currentVideoSrc;
        lastTrackedCard = activeCard || null;
        lastTrackedScrollTop = currentScrollTop;

        checkAndTriggerInfiniteScroll();

        postToNative({
            action: 'reelWatched',
            code: code,
            url: reelUrl,
            title: caption || (author ? ('Reel by @' + author) : ''),
            caption: caption,
            author: author || '',
            thumbnail: ''
        });
    }

    // Attach interaction listeners for Reels tracking without querying the DOM on every scroll frame.
    let lastReelScrollTrackMs = 0;
    let reelScrollTrackTimer = null;
    function onReelScrollTrack() {
        const now = Date.now();
        if (now - lastReelScrollTrackMs >= 100) {
            lastReelScrollTrackMs = now;
            checkAndTrackActiveReel();
            return;
        }
        if (!reelScrollTrackTimer) {
            reelScrollTrackTimer = setTimeout(() => {
                reelScrollTrackTimer = null;
                lastReelScrollTrackMs = Date.now();
                checkAndTrackActiveReel();
            }, 100);
        }
    }
    window.addEventListener('scroll', onReelScrollTrack, { passive: true });
    window.addEventListener('scrollend', checkAndTrackActiveReel, { passive: true });
    document.addEventListener('scroll', onReelScrollTrack, { capture: true, passive: true });
    document.addEventListener('scrollend', checkAndTrackActiveReel, { capture: true, passive: true });
    document.addEventListener('play', checkAndTrackActiveReel, true);
    document.addEventListener('playing', checkAndTrackActiveReel, true);
    document.addEventListener('loadeddata', checkAndTrackActiveReel, true);
    const scheduleSettledReelTrack = () => {
        checkAndTrackActiveReel();
        setTimeout(checkAndTrackActiveReel, 200);
        setTimeout(checkAndTrackActiveReel, 420);
    };
    window.addEventListener('touchend', scheduleSettledReelTrack, { passive: true });
    window.addEventListener('wheel', checkAndTrackActiveReel, { passive: true });
    window.addEventListener('keydown', (e) => {
        if (['ArrowDown', 'ArrowUp', 'PageDown', 'PageUp', 'Space'].includes(e.key)) {
            scheduleSettledReelTrack();
        }
    });
    window.addEventListener('popstate', scheduleSettledReelTrack);
    window.addEventListener('hashchange', scheduleSettledReelTrack);
    window.addEventListener('focusgram:urlchange', scheduleSettledReelTrack);

    // Event listeners above handle interactive transitions; 350ms safety poll catches translate3d transitions.
    setInterval(() => {
        if (!document.hidden) checkAndTrackActiveReel();
    }, 350);

    // Ensure clicking 'Post' or 'Story' in the Create dropdown opens file/media picker
    document.addEventListener('click', (e) => {
        const target = e.target;
        if (!target) return;

        const postOrStoryBtn = target.closest('button, div[role="button"], a[role="button"], li, div[role="menuitem"]');
        if (postOrStoryBtn) {
            const text = (postOrStoryBtn.textContent || '').trim().toLowerCase();
            if (text === 'post' || text === 'story' || text.startsWith('post\n') || text.startsWith('story\n')) {
                const fileInput = postOrStoryBtn.querySelector('input[type="file"]') ||
                                  postOrStoryBtn.parentElement?.querySelector('input[type="file"]') ||
                                  document.querySelector('form input[type="file"]') ||
                                  document.querySelector('input[type="file"]');
                if (fileInput && fileInput !== target) {
                    fileInput.click();
                }
            }
        }
    }, true);

    // Reels layout scroller and overlay positioning.
    let lastInfiniteCheck = 0;
    let infiniteScrollTimer = null;
    function syncReelBatchEndState(reelScroller) {
        if (!reelScroller || reelScroller === window) return;
        const vh = reelScroller.clientHeight || window.innerHeight || 800;
        const scrollTop = reelScroller.scrollTop || 0;
        const scrollHeight = reelScroller.scrollHeight || 0;
        const remaining = scrollHeight - (scrollTop + vh);
        const atBatchEnd = scrollTop > 0 && scrollHeight > vh * 1.5 && remaining <= Math.max(90, Math.round(vh * 0.15));
        if (atBatchEnd) {
            if (!reelScroller.hasAttribute('data-fg-batch-end')) {
                reelScroller.setAttribute('data-fg-batch-end', '1');
            }
            const hKey = String(scrollHeight);
            if (reelScroller.dataset.fgBatchNudgedHeight !== hKey) {
                reelScroller.dataset.fgBatchNudgedHeight = hKey;
                // Re-wake IntersectionObserver/scroll listeners at batch boundary without requiring spam-scrolling.
                requestAnimationFrame(() => {
                    try {
                        const prev = reelScroller.scrollTop;
                        if (prev > 2) {
                            reelScroller.scrollTop = prev - 2;
                            reelScroller.scrollTop = prev;
                        }
                        reelScroller.dispatchEvent(new Event('scroll', { bubbles: true }));
                        reelScroller.dispatchEvent(new Event('scrollend', { bubbles: true }));
                    } catch (_) {}
                });
            }
        } else if (reelScroller.hasAttribute('data-fg-batch-end')) {
            reelScroller.removeAttribute('data-fg-batch-end');
        }
    }

    function checkAndTriggerInfiniteScroll() {
        const now = Date.now();
        if (now - lastInfiniteCheck < 250) return;
        lastInfiniteCheck = now;

        try {
            const reelScroller = document.querySelector('[data-fg-reel-scroller="1"]');
            if (reelScroller) {
                syncReelBatchEndState(reelScroller);
            }
            const scrollY = reelScroller
                ? reelScroller.scrollTop
                : (window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0);
            const windowHeight = reelScroller ? (reelScroller.clientHeight || window.innerHeight) : window.innerHeight;
            const scrollHeight = reelScroller
                ? reelScroller.scrollHeight
                : (document.documentElement.scrollHeight || document.body.scrollHeight || 0);

            if (scrollY + windowHeight >= scrollHeight - Math.max(1800, Math.round(windowHeight * 2.5))) {
                if (reelScroller) {
                    reelScroller.dispatchEvent(new Event('scroll', { bubbles: true }));
                }
                window.dispatchEvent(new Event('scroll'));
                document.dispatchEvent(new Event('scroll'));

                const sentinels = document.querySelectorAll('a, button, [role="button"], div[tabindex="0"]');
                for (let i = 0; i < sentinels.length; i++) {
                    const text = (sentinels[i].textContent || '').trim().toLowerCase();
                    if (text === 'view older posts' || text === 'see older posts' || text === 'load more' || text === 'load older posts') {
                        sentinels[i].click();
                        break;
                    }
                }
            }
        } catch (_) {}
    }

    function setStyleIfChanged(el, prop, value, priority) {
        if (!el || !el.style) return;
        if (el.style.getPropertyValue(prop) !== value || (priority && el.style.getPropertyPriority(prop) !== priority)) {
            el.style.setProperty(prop, value, priority || '');
        }
    }

    function setAttrIfChanged(el, attr, value) {
        if (!el) return;
        if (el.getAttribute(attr) !== value) {
            el.setAttribute(attr, value);
        }
    }

    // Pause heavy Reels style scans mid-swipe so touch-drag frames stay on the compositor.
    let reelTouchActiveUntil = 0;
    let reelGestureEndFrame = 0;
    function isReelGestureActive() {
        if (!reelTouchActiveUntil) return false;
        const p = (window.location.pathname || '').toLowerCase();
        if (!p.startsWith('/reels') && !p.startsWith('/reel')) return false;
        return Date.now() < reelTouchActiveUntil;
    }

    document.addEventListener('touchstart', () => {
        const p = (window.location.pathname || '').toLowerCase();
        if (p.startsWith('/reels') || p.startsWith('/reel')) {
            reelTouchActiveUntil = Date.now() + 1200;
        }
    }, { capture: true, passive: true });

    ['touchend', 'touchcancel'].forEach(evt => {
        document.addEventListener(evt, () => {
            if (!reelTouchActiveUntil) return;
            reelTouchActiveUntil = 0;
            if (reelGestureEndFrame) cancelAnimationFrame(reelGestureEndFrame);
            reelGestureEndFrame = requestAnimationFrame(() => {
                reelGestureEndFrame = 0;
                fixReels();
            });
        }, { capture: true, passive: true });
    });

    function fixReels() {
        if (isReelGestureActive()) return;
        const path = window.location.pathname.toLowerCase();
        if (!path.startsWith('/reels') && !path.startsWith('/reel')) return;
        const vh = window.innerHeight;
        if (!vh) return;

        // 0. Stretch only the Reels fixed viewport wrapper; never force overflow-y:auto on a translate3d deck
        const allVideos = Array.from(document.querySelectorAll('video'));
        const seedVideo = pickBestVisibleReelVideo(allVideos, vh);
        if (seedVideo) {
            let el = seedVideo.parentElement;
            let fixedFallback = null;
            let scroller = null;
            let sawTransformDeck = false;
            while (el && el !== document.body && el !== document.documentElement) {
                if (isTransformReelDeck(el)) {
                    sawTransformDeck = true;
                }
                const cs = window.getComputedStyle(el);
                if (!sawTransformDeck && /(scroll|auto)/.test(cs.overflowY) && el.scrollHeight > el.clientHeight + 20) {
                    scroller = el;
                    break;
                }
                if (!fixedFallback && cs.position === 'fixed') {
                    const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                    if (!rect || rect.height >= vh * 0.7) fixedFallback = el;
                }
                el = el.parentElement;
            }
            if (sawTransformDeck) {
                document.querySelectorAll('[data-fg-reel-scroller="1"]').forEach(prev => {
                    prev.removeAttribute('data-fg-reel-scroller');
                    prev.removeAttribute('data-fg-batch-end');
                });
                const deckTarget = fixedFallback;
                if (deckTarget) {
                    document.querySelectorAll('[data-fg-reel-deck="1"]').forEach(prev => {
                        if (prev !== deckTarget) {
                            prev.removeAttribute('data-fg-reel-deck');
                            prev.style.removeProperty('bottom');
                            prev.style.removeProperty('height');
                            prev.style.removeProperty('max-height');
                        }
                    });
                    if (!deckTarget.hasAttribute('data-fg-reel-deck')) {
                        deckTarget.setAttribute('data-fg-reel-deck', '1');
                    }
                    setStyleIfChanged(deckTarget, 'bottom', '0px', 'important');
                    setStyleIfChanged(deckTarget, 'height', '100%', 'important');
                    setStyleIfChanged(deckTarget, 'max-height', 'none', 'important');
                }
            } else {
                const targetScroller = scroller || fixedFallback;
                if (targetScroller) {
                    document.querySelectorAll('[data-fg-reel-scroller="1"]').forEach(prev => {
                        if (prev !== targetScroller) {
                            prev.removeAttribute('data-fg-reel-scroller');
                            prev.removeAttribute('data-fg-batch-end');
                            prev.style.removeProperty('bottom');
                            prev.style.removeProperty('height');
                            prev.style.removeProperty('max-height');
                        }
                    });
                    if (!targetScroller.hasAttribute('data-fg-reel-scroller')) {
                        targetScroller.setAttribute('data-fg-reel-scroller', '1');
                    }
                    setStyleIfChanged(targetScroller, 'bottom', '0px', 'important');
                    setStyleIfChanged(targetScroller, 'height', '100%', 'important');
                    setStyleIfChanged(targetScroller, 'max-height', 'none', 'important');
                    syncReelBatchEndState(targetScroller);
                    if (targetScroller.dataset.fgScrollBound !== '1') {
                        targetScroller.dataset.fgScrollBound = '1';
                        targetScroller.addEventListener('scroll', () => {
                            checkAndTrackActiveReel();
                            checkAndTriggerInfiniteScroll();
                        }, { passive: true });
                        targetScroller.addEventListener('scrollend', () => {
                            checkAndTrackActiveReel();
                            checkAndTriggerInfiniteScroll();
                        }, { passive: true });
                    }
                }
            }
        }

        // Clear stale reel-card tags if React recycled a node into a shared multi-video/oversized wrapper.
        document.querySelectorAll('[data-fg-reel-card="1"]').forEach(prevCard => {
            if (!isSingleReelCardCandidate(prevCard, vh)) {
                prevCard.removeAttribute('data-fg-reel-card');
                prevCard.removeAttribute('data-fg-reel');
                if (prevCard.style.position === 'relative') {
                    prevCard.style.removeProperty('position');
                }
            }
        });

        // 1. Identify each reel card and ensure full bleed
        allVideos.forEach(v => {
            // Ensure video object-fit cover without unnecessary style mutations
            setStyleIfChanged(v, 'object-fit', 'cover', 'important');
            setStyleIfChanged(v, 'width', '100%', 'important');
            setStyleIfChanged(v, 'height', '100%', 'important');

            // Find closest reel card container
            let card = findReelCardForVideo(v);
            if (!card || !isSingleReelCardCandidate(card, vh)) {
                return;
            }

            setAttrIfChanged(card, 'data-fg-reel-card', '1');
            setAttrIfChanged(card, 'data-fg-reel', '1');
            if (window.getComputedStyle(card).position === 'static') {
                setStyleIfChanged(card, 'position', 'relative', 'important');
            }

            // Check if this reel is an ad / sponsored
            if (currentSettings.noAds !== false) {
                let isSponsored = !!card.querySelector('[aria-label*="Sponsored" i], [aria-label="Ad" i], [aria-label*="advertisement" i], [data-ad-preview], [data-ad-id], a[href*="/ads/"], a[href*="/ad_"], a[href*="/about/ads"], a[href*="ads.instagram.com"], a[href*="facebook.com/ads"]');

                if (!isSponsored) {
                    const strictAdCtas = ['shop now', 'install now', 'get offer'];
                    const badges = card.querySelectorAll('button:not([data-fg-x-act]):not([data-fg-download-btn]), div[role="button"]:not([data-fg-x-act]):not([data-fg-download-btn])');
                    for (let s = 0; s < badges.length; s++) {
                        const el = badges[s];
                        if (el.children.length > 2) continue;
                        const raw = (el.textContent || '').trim().toLowerCase();
                        if (!raw || raw.length > 25) continue;
                        if (/^[\u{1F300}-\u{1F9FF}\s]*ad$/iu.test(raw) || raw === 'sponsored' || raw === 'paid partnership' || raw === 'advertisement') {
                            if (!el.closest('span[dir="auto"]')) {
                                isSponsored = true;
                                break;
                            }
                        }
                        if (strictAdCtas.includes(raw) && !el.closest('span[dir="auto"]')) {
                            isSponsored = true;
                            break;
                        }
                    }
                }

                if (isSponsored) {
                    const scroller = card.closest('[data-fg-reel-scroller="1"]') || document.querySelector('[data-fg-reel-scroller="1"]');
                    const canScrollNext = !!scroller && scroller !== window && ((scroller.scrollHeight - (scroller.scrollTop + scroller.clientHeight)) >= Math.round(vh * 0.45));
                    if (canScrollNext) {
                        card.setAttribute('data-fg-reel-ad', '1');
                        card.style.setProperty('visibility', 'hidden', 'important');
                        card.style.setProperty('pointer-events', 'none', 'important');
                        v.muted = true;
                        try { v.pause(); } catch (_) {}
                        const lastSkip = parseInt(card.dataset.fgAdSkippedAt || '0', 10);
                        const nowMs = Date.now();
                        if (nowMs - lastSkip > 1500) {
                            const vr = v.getBoundingClientRect();
                            if (vr.top >= -vh * 0.4 && vr.bottom <= vh * 1.4) {
                                card.dataset.fgAdSkippedAt = String(nowMs);
                                if (scroller && scroller !== window) {
                                    try { scroller.scrollBy({ top: scroller.clientHeight || vh, behavior: 'instant' }); } catch (_) {}
                                } else {
                                    try { window.scrollBy({ top: vh, behavior: 'instant' }); } catch (_) {}
                                }
                            }
                        }
                        return;
                    }
                } else if (card.hasAttribute('data-fg-reel-ad')) {
                    // Clear stale ad hiding if React recycled this card DOM node for an organic reel.
                    card.removeAttribute('data-fg-reel-ad');
                    delete card.dataset.fgAdSkippedAt;
                    card.style.removeProperty('visibility');
                    card.style.removeProperty('pointer-events');
                }
            }

            setAttrIfChanged(card, 'data-fg-reel-card', '1');
            setAttrIfChanged(card, 'data-fg-reel', '1');

            // Fast-path cards whose overlay, action rail, and scrubber are already tagged to avoid forced layout walks.
            let overlay = card.querySelector('[data-fg-reel-overlay="1"]');
            if (!overlay) {
                const audioLink = card.querySelector('a[href*="/audio/"]');
                if (audioLink) {
                    let p = audioLink.parentElement;
                    while (p && p !== card && p !== document.body) {
                        const hasAuthorOrCaption = p.querySelector('a[role="link"]:not([href*="/audio/"])') ||
                                                   p.querySelector('span[dir="auto"]');
                        if (hasAuthorOrCaption) {
                            overlay = p;
                            let candidate = p;
                            while (candidate && candidate.parentElement && candidate.parentElement !== card) {
                                const cs = window.getComputedStyle(candidate);
                                if (cs.position === 'absolute' || cs.position === 'fixed') {
                                    overlay = candidate;
                                    break;
                                }
                                if (candidate.parentElement.querySelector('video') || candidate.parentElement.querySelector('svg[aria-label="Like"]')) {
                                    overlay = candidate;
                                    break;
                                }
                                candidate = candidate.parentElement;
                            }
                            break;
                        }
                        p = p.parentElement;
                    }
                    if (!overlay) overlay = audioLink.closest('div[style*="bottom"]') || audioLink.parentElement;
                }

                if (!overlay) {
                    const captions = card.querySelectorAll('span[dir="auto"], div[dir="auto"]');
                    for (let i = 0; i < captions.length; i++) {
                        const c = captions[i];
                        if (c.textContent && c.textContent.trim().length > 0) {
                            let p = c.closest('div');
                            while (p && p !== card && p !== document.body) {
                                const cs = window.getComputedStyle(p);
                                if (cs.position === 'absolute' || cs.position === 'fixed' || p.parentElement === card) {
                                    overlay = p;
                                    break;
                                }
                                p = p.parentElement;
                            }
                            if (overlay) break;
                        }
                    }
                }
            }

            if (overlay && overlay !== card) {
                setAttrIfChanged(overlay, 'data-fg-reel-overlay', '1');
                setStyleIfChanged(overlay, 'bottom', 'var(--fg-reel-bottom-offset, 16px)', 'important');
                if (overlay.style.getPropertyValue('padding-bottom')) {
                    overlay.style.removeProperty('padding-bottom');
                }
                setStyleIfChanged(overlay, 'margin-bottom', '0px', 'important');
                setStyleIfChanged(overlay, 'z-index', '25', 'important');
                setStyleIfChanged(overlay, 'pointer-events', 'auto', 'important');
            }

            let actionRail = card.querySelector('[data-fg-reel-actions="1"]');
            if (!actionRail) {
                const likeIcon = card.querySelector('svg[aria-label="Like"], svg[aria-label="Unlike"], svg[aria-label="Liked"]');
                if (likeIcon) {
                    actionRail = likeIcon.closest('div[role="button"]') || likeIcon.parentElement;
                    while (actionRail && actionRail !== card && actionRail !== document.body) {
                        const cs = window.getComputedStyle(actionRail);
                        if (cs.position === 'absolute' || cs.position === 'fixed' || (actionRail.parentElement === card)) {
                            break;
                        }
                        if (actionRail.parentElement && (actionRail.parentElement.querySelector('a[href*="/audio/"]') || actionRail.parentElement.querySelector('video'))) {
                            break;
                        }
                        actionRail = actionRail.parentElement;
                    }
                }
            }
            if (actionRail && actionRail !== card) {
                setAttrIfChanged(actionRail, 'data-fg-reel-actions', '1');
                setStyleIfChanged(actionRail, 'bottom', 'var(--fg-reel-bottom-offset, 16px)', 'important');
                setStyleIfChanged(actionRail, 'z-index', '25', 'important');
                setStyleIfChanged(actionRail, 'pointer-events', 'auto', 'important');
            }

            let scrubber = card.querySelector('[data-fg-reel-scrubber="1"]');
            if (!scrubber) {
                const progress = card.querySelector('[role="progressbar"], div[style*="transform"][style*="scaleX"]');
                if (progress) {
                    scrubber = progress.closest('div[style*="bottom"]') || progress.parentElement;
                }
            }
            if (scrubber && scrubber !== card) {
                setAttrIfChanged(scrubber, 'data-fg-reel-scrubber', '1');
                setStyleIfChanged(scrubber, 'bottom', 'var(--fg-reel-scrubber-offset, 2px)', 'important');
                setStyleIfChanged(scrubber, 'z-index', '26', 'important');
            }
        });
    }

    // Attach to video playback, navigation events, and settled scrolling across document
    document.addEventListener('play', fixReels, true);
    document.addEventListener('playing', fixReels, true);
    document.addEventListener('loadeddata', fixReels, true);
    document.addEventListener('canplay', fixReels, true);
    window.addEventListener('popstate', fixReels);
    window.addEventListener('focusgram:urlchange', fixReels);

    // Capture scroll events anywhere in document without blocking smooth 60/120fps compositor
    let fixReelsScrollTimer = null;
    document.addEventListener('scroll', () => {
        if (fixReelsScrollTimer) clearTimeout(fixReelsScrollTimer);
        fixReelsScrollTimer = setTimeout(fixReels, 150);
    }, { passive: true, capture: true });
    window.addEventListener('scrollend', fixReels, { passive: true });

    function isDirectInboxPath(path) {
        const p = (path || '').toLowerCase().replace(/\/+$/, '') || '/';
        return p === '/direct' || p === '/direct/inbox';
    }

    function isSafeNotesTrayContainer(el) {
        if (!el || el === document.body || el === document.documentElement) return false;
        if (/^(MAIN|NAV|HEADER|ARTICLE|FORM)$/.test(el.tagName) || el.id === 'react-root') return false;
        if (/^(main|grid|feed|tablist|banner|navigation)$/.test(el.getAttribute('role') || '')) return false;
        if (el.closest('[role="dialog"], [aria-modal="true"], article, form, [role="tablist"]')) return false;
        if (el.querySelector('main, nav, header, [role="navigation"], [role="banner"], [role="dialog"], [aria-modal="true"], article, form, [role="textbox"], textarea, input, [role="tablist"], [role="tab"], a[href*="/direct/t/"], [role="row"], [role="grid"], div[role="button"] abbr, div[role="button"] time, div[role="listitem"] span[title]')) return false;
        const rect = el.getBoundingClientRect();
        return !rect || rect.height <= 260;
    }

    const NOTES_TRAY_STYLE_KEYS = ['display', 'visibility', 'height', 'min-height', 'max-height', 'overflow', 'margin', 'padding'];

    function hideNotesTrayElement(el) {
        if (!el || !isSafeNotesTrayContainer(el)) return;
        if (el.getAttribute('data-fg-notes-tray') !== 'true') {
            const saved = NOTES_TRAY_STYLE_KEYS.map(key => [key, el.style.getPropertyValue(key), el.style.getPropertyPriority(key)]);
            el.setAttribute('data-fg-notes-tray-style', JSON.stringify(saved));
        }
        el.setAttribute('data-fg-notes-tray', 'true');
        for (const [key, value] of Object.entries({display:'none', visibility:'hidden', height:'0px', minHeight:'0px', maxHeight:'0px', overflow:'hidden', margin:'0px', padding:'0px'})) {
            el.style.setProperty(key.replace(/[A-Z]/g, m => '-' + m.toLowerCase()), value, 'important');
        }
    }

    function restoreNotesTrayElement(el) {
        if (!el) return;
        let saved = [];
        try { saved = JSON.parse(el.getAttribute('data-fg-notes-tray-style') || '[]'); } catch (_) {}
        for (const key of NOTES_TRAY_STYLE_KEYS) {
            const entry = saved.find(item => item[0] === key);
            if (!entry || !entry[1]) el.style.removeProperty(key);
            else el.style.setProperty(key, entry[1], entry[2] || '');
        }
        el.removeAttribute('data-fg-notes-tray');
        el.removeAttribute('data-fg-notes-tray-style');
    }

    function restoreNotesTray() {
        document.querySelectorAll('[data-fg-notes-tray="true"]').forEach(restoreNotesTrayElement);
    }

    function isLikelyNotesList(el) {
        if (!el || !isSafeNotesTrayContainer(el)) return false;
        if (el.querySelector('.xsnw5ke, [data-testid*="note" i], [aria-label*="note" i]')) return true;
        const items = el.querySelectorAll('li, [role="listitem"]');
        for (let i = 0; i < items.length; i++) {
            if (/^(?:your\s+note|leave\s+a\s+note|add\s+a\s+note|note\.\.\.)/i.test((items[i].textContent || '').trim())) return true;
        }
        return !!el.closest('div[role="presentation"][data-interactable]') && !!el.querySelector('img');
    }

    function isBenignNotesSibling(sibling) {
        if (!sibling) return true;
        if (sibling.querySelector('a[href], img, input, textarea, [role="row"], [role="tab"], [role="tablist"], [role="textbox"], [role="progressbar"], [aria-busy="true"], div[role="button"] abbr, div[role="button"] time, div[role="listitem"] span[title], article')) return false;
        if (sibling.children && sibling.children.length > 2) return false;
        const rect = sibling.getBoundingClientRect ? sibling.getBoundingClientRect() : null;
        if (rect && rect.height > 44) return false;
        return (sibling.textContent || '').trim().length <= 20;
    }

    function resolveNotesTrayContainer(seed) {
        if (!seed) return null;
        const presentation = seed.closest('div[role="presentation"][data-interactable]');
        let container = presentation || seed.closest('ul, [role="list"]');
        let maxClimb = presentation ? 2 : 4;
        if (!container) {
            let parent = seed.parentElement;
            while (parent && isSafeNotesTrayContainer(parent)) {
                const rect = parent.getBoundingClientRect();
                if (rect.height >= 48 && rect.height <= 250 && parent.querySelector('img')) container = parent;
                parent = parent.parentElement;
            }
            maxClimb = 2;
        }
        if (!container || !isSafeNotesTrayContainer(container)) return null;
        let climbed = 0;
        while (climbed < maxClimb && container.parentElement && isSafeNotesTrayContainer(container.parentElement)) {
            const parent = container.parentElement;
            const children = Array.from(parent.children || []);
            if (!children.every(child => child === container || isBenignNotesSibling(child))) break;
            container = parent;
            climbed++;
        }
        return container;
    }

    function cleanNotesTray() {
        try {
            const path = (window.location.pathname || '').toLowerCase();
            const inbox = isDirectInboxPath(path);
            const root = document.documentElement;
            if (path.startsWith('/direct')) root.setAttribute('data-fg-direct', 'true');
            else root.removeAttribute('data-fg-direct');
            if (inbox) root.setAttribute('data-fg-direct-inbox', 'true');
            else root.removeAttribute('data-fg-direct-inbox');
            if (!currentSettings.hideNotesTray || !inbox) { restoreNotesTray(); return; }
            document.querySelectorAll('[data-fg-notes-tray="true"]').forEach(el => {
                if (!isSafeNotesTrayContainer(el)) restoreNotesTrayElement(el);
            });
            const seen = new Set();
            const addContainer = seed => {
                const container = resolveNotesTrayContainer(seed);
                if (!container || seen.has(container)) return;
                seen.add(container);
                hideNotesTrayElement(container);
            };
            document.querySelectorAll('.xsnw5ke, [data-testid*="note" i]').forEach(addContainer);
            document.querySelectorAll('div[role="presentation"][data-interactable] ul, ul, [role="list"]').forEach(el => { if (isLikelyNotesList(el)) addContainer(el); });
            document.querySelectorAll('span, div, p').forEach(el => {
                if (el.children.length) return;
                const text = (el.textContent || '').trim();
                if (text.length <= 24 && /^(?:your\s+note|leave\s+a\s+note|add\s+a\s+note|note\.\.\.)$/i.test(text)) addContainer(el);
            });
        } catch (_) {}
    }

    const STORIES_TRAY_STYLE_KEYS = ['display', 'visibility', 'height', 'min-height', 'max-height', 'overflow', 'margin', 'padding'];

    function isHomeFeedPath() {
        const path = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
        return path === '/';
    }

    function isSafeStoriesTrayContainer(el) {
        if (!el || el === document.body || el === document.documentElement) return false;
        if (/^(MAIN|NAV|HEADER|ARTICLE|FORM|FOOTER)$/.test(el.tagName) || el.id === 'react-root') return false;
        if (/^(main|grid|feed|tablist|banner|navigation|dialog|row|gridcell)$/.test(el.getAttribute('role') || '')) return false;
        if (el.closest('[role="dialog"], [aria-modal="true"], [role="feed"], article, form, nav, [role="navigation"]')) return false;
        if (el.querySelector('main, nav, header, footer, [role="navigation"], [role="banner"], [role="dialog"], [aria-modal="true"], [role="feed"], article, form, a[href*="/p/"], a[href*="/reel/"], a[href*="/explore"]')) return false;
        const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        return !rect || (rect.height <= 220 && rect.top < (window.innerHeight || 800) * 0.5);
    }

    function hideStoriesTrayElement(el) {
        if (!el || !isSafeStoriesTrayContainer(el)) return;
        if (el.getAttribute('data-fg-stories-tray') !== 'true') {
            const saved = STORIES_TRAY_STYLE_KEYS.map(key => [key, el.style.getPropertyValue(key), el.style.getPropertyPriority(key)]);
            el.setAttribute('data-fg-stories-tray-style', JSON.stringify(saved));
        }
        el.setAttribute('data-fg-stories-tray', 'true');
        for (const [key, value] of Object.entries({display:'none', visibility:'hidden', height:'0px', minHeight:'0px', maxHeight:'0px', overflow:'hidden', margin:'0px', padding:'0px'})) {
            el.style.setProperty(key.replace(/[A-Z]/g, m => '-' + m.toLowerCase()), value, 'important');
        }
    }

    function restoreStoriesTrayElement(el) {
        if (!el) return;
        let saved = [];
        try { saved = JSON.parse(el.getAttribute('data-fg-stories-tray-style') || '[]'); } catch (_) {}
        for (const key of STORIES_TRAY_STYLE_KEYS) {
            const entry = saved.find(item => item[0] === key);
            if (!entry || !entry[1]) el.style.removeProperty(key);
            else el.style.setProperty(key, entry[1], entry[2] || '');
        }
        el.removeAttribute('data-fg-stories-tray');
        el.removeAttribute('data-fg-stories-tray-style');
    }

    function restoreStoriesTray() {
        document.querySelectorAll('[data-fg-stories-tray="true"]').forEach(restoreStoriesTrayElement);
    }

    function resolveStoriesTrayContainer(seed) {
        if (!seed || !isSafeStoriesTrayContainer(seed)) return null;
        let container = seed.closest('[data-pagelet="story_tray"], [data-testid="story-tray"], ul, [role="list"]');
        if (!container || !isSafeStoriesTrayContainer(container)) {
            container = seed;
        }
        let climbed = 0;
        while (climbed < 4 && container.parentElement && isSafeStoriesTrayContainer(container.parentElement)) {
            const parent = container.parentElement;
            const siblingsAreSafe = Array.from(parent.children || []).every(child => {
                if (child === container || child.contains(seed)) return true;
                if (child.querySelector('article, main, [role="feed"], [role="progressbar"], [aria-busy="true"], a[href*="/p/"], a[href*="/reel/"]')) return false;
                if (child.matches('[aria-label*="Story by" i], [aria-label*="Your story" i], a[href^="/stories/"]') ||
                    child.querySelector('[aria-label*="Story by" i], [aria-label*="Your story" i], a[href^="/stories/"]')) {
                    return true;
                }
                const rect = child.getBoundingClientRect ? child.getBoundingClientRect() : null;
                return !rect || rect.height <= 48;
            });
            if (!siblingsAreSafe) break;
            container = parent;
            climbed++;
        }
        return container;
    }

    function cleanStoriesTray() {
        try {
            if (!(currentSettings.noStories || currentSettings.minimalMode) || !isHomeFeedPath()) {
                restoreStoriesTray();
                return;
            }
            document.querySelectorAll('[data-fg-stories-tray="true"]').forEach(el => {
                if (!isSafeStoriesTrayContainer(el)) restoreStoriesTrayElement(el);
            });
            const seen = new Set();
            const addContainer = seed => {
                const container = resolveStoriesTrayContainer(seed);
                if (!container || seen.has(container)) return;
                seen.add(container);
                hideStoriesTrayElement(container);
            };
            document.querySelectorAll('[data-pagelet="story_tray"], [data-testid="story-tray"], [aria-label*="Story by" i], [aria-label*="Your story" i], a[href^="/stories/"]').forEach(addContainer);
        } catch (_) {}
    }

    function setupDomObservers() {
        if (redirectSplashToLoginIfNeeded()) return;
        if (!document.getElementById(STYLE_ID)) {
            updateGuardrailsCSS();
        }
        hideNav();
        cleanStoriesTray();
        cleanNotesTray();
        checkStateAndNotify();
        transformLinkModalContentScript();

        const runObserverSweep = () => {
            if (redirectSplashToLoginIfNeeded()) return;
            if (!document.getElementById(STYLE_ID)) {
                updateGuardrailsCSS();
            }
            hideNav();
            const curPath = (window.location.pathname || '').toLowerCase();
            if (!curPath.startsWith('/reels') && !curPath.startsWith('/reel')) {
                cleanStoriesTray();
                cleanNotesTray();
            }
            checkStateAndNotify();
            transformLinkModalContentScript();
        };

        let lastObserverSweepMs = 0;
        let observerSweepTimer = null;
        const observer = new MutationObserver(() => {
            if (isReelGestureActive()) return;
            const now = Date.now();
            if (now - lastObserverSweepMs >= 80) {
                lastObserverSweepMs = now;
                runObserverSweep();
                return;
            }
            if (!observerSweepTimer) {
                observerSweepTimer = setTimeout(() => {
                    observerSweepTimer = null;
                    if (isReelGestureActive()) return;
                    lastObserverSweepMs = Date.now();
                    runObserverSweep();
                }, 80);
            }
        });

        const root = document.body || document.documentElement;
        if (root) {
            observer.observe(root, { childList: true, subtree: true });
        }

        // Observe modal attributes and tree changes.
        let lastModalCheckTime = 0;
        const modalDebounceMs = 50;

        const modalObserver = new MutationObserver(() => {
            const now = Date.now();
            if (now - lastModalCheckTime >= modalDebounceMs) {
                lastModalCheckTime = now;
                checkStateAndNotify();
                transformLinkModalContentScript();
            }
        });

        if (root) {
            modalObserver.observe(root, {
                childList: true,
                subtree: true,
                attributes: true,
                attributeFilter: ["role", "aria-hidden", "aria-modal", "style"],
                attributeOldValue: false
            });
        }
    }

    function transformLinkModalContentScript() {
        try {
            const dialogs = document.querySelectorAll('div[role="dialog"]');
            if (!dialogs || dialogs.length === 0) return;

            let linkDialog = null;
            const otherDialogs = [];

            for (let i = 0; i < dialogs.length; i++) {
                const d = dialogs[i];
                const input = d.querySelector('input[type="text"], input:not([type]), input[readonly], textarea');
                const dText = (d.textContent || '').toLowerCase();
                let isLinkModal = false;
                if (input) {
                    const val = (input.value || input.getAttribute('value') || '').toLowerCase();
                    if (val.includes('instagram.com') || val.startsWith('http') || val.length > 5) {
                        isLinkModal = true;
                    }
                }
                if (!isLinkModal) {
                    if (dText.includes('select post link') || 
                        dText.includes('select profile link') || 
                        dText.includes('select link') || 
                        dText.includes('select text') || 
                        (input && (dText.includes('select') || dText.includes('auswählen') || dText.includes('seleccionar')))) {
                        isLinkModal = true;
                    }
                }
                if (!isLinkModal) {
                    const btns = d.querySelectorAll('button, [role="button"]');
                    for (let b = 0; b < btns.length; b++) {
                        const txt = (btns[b].textContent || '').toLowerCase().trim();
                        if (txt.includes('select') || txt.includes('auswählen') || txt.includes('seleccionar') || txt.includes('sélectionner')) {
                            isLinkModal = true;
                            break;
                        }
                    }
                }
                if (isLinkModal) {
                    linkDialog = d;
                } else {
                    otherDialogs.push(d);
                }
            }

            if (linkDialog) {
                // 1. Hide the background "Share to..." or 3-dots action sheet completely so it doesn't appear beside/behind it
                for (let j = 0; j < otherDialogs.length; j++) {
                    try {
                        const od = otherDialogs[j];
                        od.style.setProperty('display', 'none', 'important');
                        const pres = od.closest('[role="presentation"]');
                        if (pres && pres !== linkDialog.closest('[role="presentation"]')) {
                            pres.style.setProperty('display', 'none', 'important');
                        }
                    } catch (_) {}
                }

                // Also hide any floating share sheets or backdrops that are beside it
                const shareSheets = document.querySelectorAll('div[aria-label*="Share" i], div[aria-label*="Share to" i]');
                for (let s = 0; s < shareSheets.length; s++) {
                    const sheet = shareSheets[s];
                    if (sheet !== linkDialog && !sheet.contains(linkDialog)) {
                        sheet.style.setProperty('display', 'none', 'important');
                    }
                }

                // 2. Elevate link dialog and presentation wrapper to topmost z-index and center it
                const pres = linkDialog.closest('[role="presentation"]') || linkDialog;
                pres.style.setProperty('z-index', '2147483647', 'important');
                linkDialog.style.setProperty('position', 'fixed', 'important');
                linkDialog.style.setProperty('top', '50%', 'important');
                linkDialog.style.setProperty('left', '50%', 'important');
                linkDialog.style.setProperty('transform', 'translate(-50%, -50%)', 'important');
                linkDialog.style.setProperty('z-index', '2147483647', 'important');

                // 3. Compact modern modal styling (reduce size)
                linkDialog.style.setProperty('max-width', '320px', 'important');
                linkDialog.style.setProperty('width', '88%', 'important');
                linkDialog.style.setProperty('max-height', '70vh', 'important');
                linkDialog.style.setProperty('border-radius', '20px', 'important');
                linkDialog.style.setProperty('box-shadow', '0 12px 36px rgba(0, 0, 0, 0.6)', 'important');
                linkDialog.style.setProperty('margin', '0', 'important');

                // 4. Change "Select Post Link" / "Select text" button to "Copy" and auto-copy on click
                const btns = linkDialog.querySelectorAll('button, [role="button"]');
                for (let b = 0; b < btns.length; b++) {
                    const btn = btns[b];
                    const txt = (btn.textContent || '').toLowerCase().trim();
                    const isClose = (btn.getAttribute('aria-label') || '').toLowerCase().includes('close') || 
                                    txt === 'cancel' || txt === 'close' || txt === '✕' || txt === '×';
                    if (isClose) continue;

                    const isSelectBtn = txt.includes('select post link') ||
                                        txt.includes('select profile link') ||
                                        txt.includes('select link') ||
                                        txt.includes('select text') ||
                                        txt.includes('select') ||
                                        txt.includes('text auswählen') ||
                                        txt.includes('seleccionar texto') ||
                                        txt.includes('sélectionner') ||
                                        txt.includes('seleziona testo') ||
                                        txt.includes('auswählen') ||
                                        txt.includes('seleccionar') ||
                                        btn.getAttribute('data-fg-transformed') === 'true';

                    if (isSelectBtn && btn.getAttribute('data-fg-transformed') !== 'true') {
                        btn.setAttribute('data-fg-transformed', 'true');
                        btn.textContent = 'Copy';
                        btn.style.setProperty('font-weight', '600', 'important');
                        btn.style.setProperty('cursor', 'pointer', 'important');
                        btn.style.setProperty('background-color', '#0095f6', 'important');
                        btn.style.setProperty('color', '#ffffff', 'important');
                        btn.style.setProperty('border-radius', '8px', 'important');

                        btn.addEventListener('click', function (e) {
                            e.preventDefault();
                            e.stopPropagation();

                            let urlToCopy = extractUrlFromDialog(linkDialog);
                            if (!urlToCopy || isBareInstagramRootUrl(urlToCopy)) {
                                if (lastActiveMediaUrl && (Date.now() - lastActiveMediaTimestamp < 60000)) {
                                    urlToCopy = lastActiveMediaUrl;
                                }
                            }
                            if (!urlToCopy || isBareInstagramRootUrl(urlToCopy)) {
                                const path = window.location.pathname || '';
                                if (path.startsWith('/p/') || path.startsWith('/reel/')) {
                                    urlToCopy = window.location.href;
                                }
                            }

                            if (urlToCopy && !isBareInstagramRootUrl(urlToCopy)) {
                                postToNative({ action: 'clipboardCopy', text: urlToCopy });
                                try {
                                    window.location.href = 'focusgram-clipboard://copy?text=' + encodeURIComponent(urlToCopy);
                                } catch (_) {}
                                btn.textContent = 'Copied!';
                                btn.style.setProperty('background-color', '#10b981', 'important');
                                btn.style.setProperty('color', '#ffffff', 'important');

                                setTimeout(function () {
                                    try {
                                        const closeBtn = linkDialog.querySelector('button[aria-label="Close"], svg[aria-label="Close"]')?.closest('button');
                                        if (closeBtn) {
                                            closeBtn.click();
                                        } else {
                                            linkDialog.style.display = 'none';
                                            const p = linkDialog.closest('[role="presentation"]');
                                            if (p) p.style.display = 'none';
                                        }
                                    } catch (_) {}
                                }, 400);
                            }
                        }, true);
                    }
                }
            }
        } catch (_) {}
    }

    // SPA route and modal state observer.
    let lastReportedUrl = window.location.href;
    let lastModalState = false;
    let lastInputFocused = false;

    function isAuthRoute(path) {
        return path === '/accounts/' ||
               path === '/accounts' ||
               path.startsWith('/accounts/login') ||
               path.startsWith('/accounts/emailsignup') ||
               path.startsWith('/accounts/signup') ||
               path.startsWith('/accounts/password') ||
               path.startsWith('/accounts/onetap') ||
               path.startsWith('/accounts/account_recovery') ||
               path.startsWith('/login') ||
               path.startsWith('/signup');
    }

    // Share sheet detection (visible dialog/modal portals only; never URL substrings or Reel/Profile UI).
    let shareSheetActive = false;
    let shareSheetCheckInterval = null;
    let lastShareSheetCheckTime = 0;

    function updateShareSheetState() {
        const now = Date.now();
        if (now - lastShareSheetCheckTime < 150) return;
        lastShareSheetCheckTime = now;

        const vh = window.innerHeight || 800;
        const vw = window.innerWidth || 400;
        const shareModals = Array.from(document.querySelectorAll('[role="dialog"], [aria-modal="true"]')).filter(el => {
            if (el.getAttribute('data-fg-hide') || el.closest('[aria-hidden="true"], [inert], [data-fg-reel-card], [data-fg-reel-scroller], article')) return false;
            const cs = window.getComputedStyle(el);
            if (cs.display === 'none' || cs.visibility === 'hidden' || cs.pointerEvents === 'none' || parseFloat(cs.opacity || '1') <= 0.05) return false;
            const rect = el.getBoundingClientRect();
            const isOnScreen = rect.top < vh - 10 && rect.bottom > 10 && rect.left < vw - 10 && rect.right > 10;
            if (!isOnScreen) return false;
            return rect.width >= vw * 0.7 &&
                   rect.height >= vh * 0.25 &&
                   !!el.querySelector('input[placeholder*="Search" i], [aria-label*="Close" i], svg[aria-label*="Close" i]');
        });

        const wasActive = shareSheetActive;
        shareSheetActive = shareModals.length > 0;

        if (wasActive !== shareSheetActive) {
            console.log('[FocusGram] Share sheet state changed:', shareSheetActive);
            checkStateAndNotify();
        }
    }

    function startShareSheetMonitoring() {
        if (shareSheetCheckInterval) return;
        shareSheetCheckInterval = setInterval(() => {
            updateShareSheetState();
        }, 250);
    }

    function stopShareSheetMonitoring() {
        if (shareSheetCheckInterval) {
            clearInterval(shareSheetCheckInterval);
            shareSheetCheckInterval = null;
        }
    }

    // Unblur reveal engine (tap and 350ms hold).
    const HOLD_MS = 350, MOVE_TOL = 24;
    const root = document.documentElement;
    let timer = 0, sx = 0, sy = 0, swallowUntil = 0;

    function updateFeedFlag() {
      root.toggleAttribute("data-fg-feed", location.pathname === "/" || location.pathname === "");
      root.toggleAttribute("data-fg-explore", location.pathname.startsWith("/explore"));
    }
    updateFeedFlag();
    new MutationObserver(updateFeedFlag).observe(document, { childList: true, subtree: true });
    addEventListener("popstate", updateFeedFlag);

    function getBlurredTarget(el) {
        if (!el) return null;

        // Comment GIFs, sticker picker, and comment controls must NEVER be treated as unblur targets
        if (el.closest('img[src*="giphy"], img[src*="tenor"], img[alt*="GIF" i], img[alt*="gif" i], form, ul[class*="comment" i]')) {
            return null;
        }
        if (el.tagName === 'IMG' && (el.src?.includes('giphy') || el.src?.includes('tenor') || el.alt?.toLowerCase().includes('gif'))) {
            return null;
        }

        if (currentSettings.blurFeed) {
            // Never treat carousel next/prev arrows or navigation buttons as unblur triggers
            if (el.closest('button[aria-label="Next"], button[aria-label="Go back"], button[aria-label="Next slide"], button[aria-label="Previous slide"], button[aria-label="Chevron"]')) {
                return null;
            }

            // The reaction rail shares a section with feed media on current
            // Instagram markup. Ignore the controls, not their common section.
            if (el.closest('header, form, [role="button"][aria-label*="Like"], [role="button"][aria-label*="Comment"]')) {
                return null;
            }

            // If "Block Reels & Short Videos" is on, feed videos CANNOT be unblurred
            const isBlockReelsActive = !!currentSettings.noReels;
            const isVideo = el.tagName === 'VIDEO' || !!el.closest('video') || !!el.querySelector('video') || !!el.closest('article div:has(> video)');
            if (isBlockReelsActive && isVideo) {
                return null;
            }

            // 1. Check if clicked inside a specific carousel slide
            const carouselSlide = el.closest('article ul li, article div[role="group"]');
            if (carouselSlide) {
                if (!carouselSlide.hasAttribute('data-fg-reveal') && !carouselSlide.classList.contains('fg-unblurred')) {
                    return carouselSlide;
                }
                return null; // Already unblurred slide; pass through to native Instagram actions
            }

            // 2. Feed post media container or article
            const mediaContainer = el.closest('div[style*="aspect-ratio"], div:has(> img), div:has(> video)');
            if (mediaContainer && !mediaContainer.hasAttribute('data-fg-reveal') && !mediaContainer.classList.contains('fg-unblurred')) {
                return mediaContainer;
            }

            // 3. Fallback to single post (non-carousel)
            const feedArticle = el.closest('article');
            if (feedArticle && !feedArticle.hasAttribute('data-fg-reveal') && !feedArticle.classList.contains('fg-unblurred')) {
                return feedArticle;
            }

            // 4. Fallback to direct media element or container
            const media = el.matches('img, video, canvas') ? el : el.closest('div:has(> img), div:has(> video)');
            if (media && !media.hasAttribute('data-fg-reveal') && !media.classList.contains('fg-unblurred')) {
                return media;
            }
        }

        if (currentSettings.blurReels) {
            const reelContainer = el.closest('main div:has(> video), article div:has(> video)');
            if (reelContainer && !reelContainer.hasAttribute('data-fg-reveal') && !reelContainer.classList.contains('fg-unblurred')) {
                return reelContainer;
            }
            const video = el.closest('video');
            if (video && video.parentElement && !video.parentElement.hasAttribute('data-fg-reveal') && !video.parentElement.classList.contains('fg-unblurred')) {
                return video.parentElement;
            }
        }

        if (currentSettings.blurExplore) {
            const expLink = el.closest('main a[href*="/p/"], main a[href*="/reel/"]');
            if (expLink && !expLink.hasAttribute('data-fg-reveal') && !expLink.classList.contains('fg-unblurred')) {
                return expLink;
            }
        }
        return null;
    }

    function revealTarget(target) {
        if (!target) return;
        target.style.setProperty('filter', 'none', 'important');
        const markRevealed = function (element) {
            element.setAttribute('data-fg-reveal', '1');
            element.classList.add('fg-unblurred');
            element.style.setProperty('filter', 'none', 'important');
        };
        markRevealed(target);
        const children = target.querySelectorAll('*');
        for (let i = 0; i < children.length; i++) {
            markRevealed(children[i]);
        }
        // A feed post has several nested media wrappers, each of which may carry
        // the blur filter. Reveal matching ancestors all the way to the post.
        const art = target.closest('article');
        let ancestor = target.parentElement;
        while (ancestor && ancestor !== art) {
            if (ancestor.matches('div[style*="aspect-ratio"], div:has(> img), div:has(> video), li, div[role="group"]')) {
                markRevealed(ancestor);
            }
            ancestor = ancestor.parentElement;
        }

        // If unblurring inside a single-post article, reveal its media too.
        if (art && !target.closest('li, [role="group"]')) {
            art.setAttribute('data-fg-reveal', '1');
            markRevealed(art);
            const artChildren = art.querySelectorAll('img, video, canvas, div[style*="aspect-ratio"], div:has(> img), div:has(> video)');
            for (let i = 0; i < artChildren.length; i++) {
                markRevealed(artChildren[i]);
            }
        }
    }

    addEventListener("pointerdown", e => {
      const activeMode = currentSettings.unblurMode || (currentSettings.tapToUnblur ? "tap" : "hold");
      if (activeMode !== "hold") return;
      const target = getBlurredTarget(e.target);
      if (!target) return;
      sx = e.clientX; sy = e.clientY;
      timer = setTimeout(() => {
        revealTarget(target);
        swallowUntil = Date.now() + 450; // stop the release from clicking through
      }, HOLD_MS);
    }, true);

    addEventListener("pointermove", e => {
      if (timer && Math.hypot(e.clientX - sx, e.clientY - sy) > MOVE_TOL) {
        clearTimeout(timer); timer = 0;
      }
    }, true);

    ["pointerup", "pointercancel"].forEach(t =>
      addEventListener(t, () => { clearTimeout(timer); timer = 0; }, true));

    addEventListener("click", e => {
      if (Date.now() < swallowUntil) { e.preventDefault(); e.stopPropagation(); return; }
      const target = getBlurredTarget(e.target);
      if (!target) return;
      const activeMode = currentSettings.unblurMode || (currentSettings.tapToUnblur ? "tap" : "hold");
      if (activeMode === "tap") {
        e.preventDefault(); e.stopPropagation();
        revealTarget(target);
      }
    }, true);

    addEventListener("contextmenu", e => {
      if (getBlurredTarget(e.target)) e.preventDefault();
    }, true);

    // Block client-side link navigation when feature toggles (Block Reels, Block DMs, Hide Stories) are active
    addEventListener("click", e => {
      // If user is clicking to unblur a blurred target, do not intercept or navigate away
      if (getBlurredTarget(e.target)) return;

      const link = e.target.closest('a[href]');
      if (!link) return;
      const href = (link.getAttribute('href') || '').toLowerCase();
      if (currentSettings.noReels && (href.startsWith('/reel/') || href.startsWith('/reels') || href === '/reel')) {
        if (!e.target.closest('article')) {
          e.preventDefault(); e.stopPropagation();
          if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
          else window.location.href = '/';
          return;
        }
      }
      if (currentSettings.noDMs && (href.startsWith('/direct') || href.startsWith('/messages'))) {
        e.preventDefault(); e.stopPropagation();
        if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
        else window.location.href = '/';
        return;
      }
      if (currentSettings.noStories && (href.startsWith('/stories/') || href === '/stories')) {
        e.preventDefault(); e.stopPropagation();
        if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
        else window.location.href = '/';
        return;
      }
    }, true);

    // In-page reels metadata extractor.
    let lastExtractedReelKey = '';
    function checkAndExtractReelMetadata() {
        const url = window.location.href;
        if (!url.includes('/reel/') && !url.includes('/reels/')) return;

        const vh = window.innerHeight || 800;
        const videos = Array.from(document.querySelectorAll('video'));
        const activeVideo = pickBestVisibleReelVideo(videos, vh);

        let title = '';
        let thumbnailUrl = '';
        let author = '';
        let reelShortcode = '';

        // Prefer authoritative URL shortcode first so vertical scrolls never stick to an ancestor card's first link.
        const urlMatch = /\/(?:reel|reels)\/([A-Za-z0-9_-]{4,})/.exec(window.location.pathname);
        if (urlMatch && !['reels', 'reel', 'audio', 'videos', 'clips', 'explore', 'home', 'direct', 'stories'].includes(urlMatch[1].toLowerCase())) {
            reelShortcode = urlMatch[1];
        }

        if (activeVideo) {
            thumbnailUrl = activeVideo.getAttribute('poster') || '';
            const card = findReelCardForVideo(activeVideo);

            if (card && isSingleReelCardCandidate(card, vh)) {
                if (!reelShortcode) {
                    const link = card.querySelector('a[href*="/reel/"], a[href*="/p/"], a[href*="/reels/"]');
                    if (link && isReelCardLinkElement(link) && link.href) {
                        const lm = /\/(?:reel|reels|p)\/([A-Za-z0-9_-]{5,})/.exec(link.href);
                        if (lm) reelShortcode = lm[1];
                    }
                }

                author = extractReelAuthorFromCard(card);
                title = extractReelCaptionFromCard(card, author);
            }
        }

        if ((!title || !author) && reelShortcode) {
            const headMeta = getMetaTagReelInfo(reelShortcode);
            if (!author && headMeta.author) author = headMeta.author;
            if (!title && headMeta.caption) title = headMeta.caption;
        }

        if (!reelShortcode || (!author && !title)) return;
        const effectiveUrl = `https://www.instagram.com/reel/${reelShortcode}/`;
        const dedupeKey = `${reelShortcode}___${author}___${title}`;

        if (lastExtractedReelKey === dedupeKey) return;
        lastExtractedReelKey = dedupeKey;

        postToNative({
            action: 'reelWatched',
            type: 'meta',
            url: effectiveUrl,
            code: reelShortcode,
            title: title || '',
            author: author || '',
            thumbnailUrl: thumbnailUrl || ''
        });
        console.log('[FocusGram] In-page extracted reel metadata:', effectiveUrl);
    }

    function isBottomSheetOpen() {
        try {
            const path = window.location.pathname.toLowerCase();
            const vh = window.innerHeight;
            const vw = window.innerWidth;
            const bodyText = document.body ? (document.body.innerText || '') : '';

            // 1. Note reply sheets live under Direct.
            if (path.startsWith('/direct') && (bodyText.includes('shared a note') || bodyText.includes('shared notes'))) {
                return true;
            }

            // 2. "Send message" composer pill when in Direct inbox
            if (path.startsWith('/direct') && bodyText.includes('Send message')) {
                return true;
            }

            // 3. Check only actual on-screen overlay/sheet containers, never off-screen portals, profile sections, or reel ad cards.
            const candidates = document.querySelectorAll('[role="dialog"], [aria-modal="true"], body > div');
            for (let i = 0; i < candidates.length; i++) {
                const el = candidates[i];
                if (el.getAttribute('data-fg-hide') || el.hasAttribute('data-focusgram-hidden-bottom-bar')) continue;
                if (el.id === 'react-root' || el.tagName === 'MAIN' || el.tagName === 'BODY' || el.tagName === 'HTML') continue;
                if (el.closest('[data-fg-reel-card], [data-fg-reel-scroller], article, [aria-hidden="true"], [inert]')) continue;

                const cs = window.getComputedStyle(el);
                if (cs.display === 'none' || cs.visibility === 'hidden' || cs.pointerEvents === 'none' || parseFloat(cs.opacity || '1') < 0.1) continue;
                if (cs.position !== 'fixed') continue;

                const rect = el.getBoundingClientRect();
                if (rect.top >= 60 && rect.top < vh - 80 && rect.bottom > 80 && rect.bottom >= vh - 25 && rect.height >= 120 && rect.width >= vw * 0.70) {
                    const isExplicitModal = el.matches('[role="dialog"], [aria-modal="true"]');
                    if (isExplicitModal || el.querySelector('input, textarea, form, button, [role="button"], a[href]')) {
                        return true;
                    }
                }
            }

            // 4. Only focused inputs in the lower half of the viewport (avoids unfocused ad/search forms).
            const active = document.activeElement;
            if (active && (active.tagName === 'INPUT' || active.tagName === 'TEXTAREA' || active.isContentEditable || active.getAttribute('role') === 'textbox')) {
                const rect = active.getBoundingClientRect();
                if (rect.width > 0 && rect.height > 0 && rect.top > vh * 0.40 && rect.bottom <= vh + 80) {
                    return true;
                }
            }
        } catch (_) {}
        return false;
    }

    function isAnyModalOpen() {
        const path = window.location.pathname.toLowerCase();
        if (path.includes('/accounts/edit')) {
            return false;
        }

        // 1. Route-based detection (DM chats, stories, auth, create)
        if (isAuthRoute(path) || path.includes('/comments') || path.startsWith('/direct/t/') || path.startsWith('/stories/') || path.startsWith('/create')) {
            return true;
        }

        // 2. Bottom input or sheet (Note reply, comments sheet, composer)
        if (isBottomSheetOpen()) {
            return true;
        }

        const vh = window.innerHeight || 800;
        const vw = window.innerWidth || 400;

        // 3. Direct DOM checks for real on-screen Comments / Share dialogs (skip off-screen portals, tooltips, & ad DOM).
        const dialogs = document.querySelectorAll('[role="dialog"], [role="menu"], [aria-modal="true"]');
        let hasVisibleDialog = false;
        for (let i = 0; i < dialogs.length; i++) {
            const d = dialogs[i];
            if (d.closest('[aria-hidden="true"], [inert]')) continue;
            const cs = window.getComputedStyle(d);
            const ariaHidden = d.getAttribute('aria-hidden');
            if (cs.display === 'none' || cs.visibility === 'hidden' || cs.pointerEvents === 'none' || ariaHidden === 'true') continue;
            if (parseFloat(cs.opacity || '1') <= 0.05) continue;
            const rect = d.getBoundingClientRect();
            const isOnScreen = rect.top < vh - 10 && rect.bottom > 10 && rect.left < vw - 10 && rect.right > 10;
            if (!isOnScreen) continue;
            if ((rect.width >= 120 && rect.height >= 60) || (rect.width > 10 && rect.height > 10 && d.querySelector('input, textarea, form'))) {
                hasVisibleDialog = true;
                break;
            }
        }
        if (hasVisibleDialog) {
            return true;
        }

        try {
            const commentEls = document.querySelectorAll('[role="dialog"] input[placeholder*="comment" i], [role="dialog"] textarea[placeholder*="comment" i], [aria-modal="true"] input[placeholder*="comment" i], [aria-modal="true"] textarea[placeholder*="comment" i]');
            for (let i = 0; i < commentEls.length; i++) {
                const c = commentEls[i];
                if (c.closest('[aria-hidden="true"], [inert]')) continue;
                const cs = window.getComputedStyle(c);
                if (cs.display === 'none' || cs.visibility === 'hidden' || parseFloat(cs.opacity || '1') <= 0.05) continue;
                const r = c.getBoundingClientRect();
                if (r.width > 10 && r.height > 10 && r.top < vh && r.bottom > 0) {
                    return true;
                }
            }
        } catch (_) {}

        // 4. Share sheet API detection
        if (shareSheetActive) {
            return true;
        }

        // 5. Scroll lock on body only when paired with a visible modal backdrop/dialog (prevents random nav vanishes on Profile/Feed/Reels).
        if (!path.startsWith('/direct') && document.body) {
            if (!path.startsWith('/reel')) {
                const bodyOverflow = getComputedStyle(document.body).overflow;
                if ((bodyOverflow === "hidden" || bodyOverflow === "hidden auto") && hasVisibleDialog) {
                    return true;
                }
            }
        }

        return false;
    }

    function updateIslandModeFromUrl() {
        const path = window.location.pathname.toLowerCase();
        let mode = 'NORMAL';
        if (isAuthRoute(path) || path.startsWith('/direct') || path.startsWith('/stories/') || path.startsWith('/create')) {
            mode = 'HIDDEN';
        } else if (path.startsWith('/reels') || path.startsWith('/reel/')) {
            mode = 'FLOATING';
        } else if (isAnyModalOpen()) {
            mode = 'HIDDEN';
        }
        document.documentElement.setAttribute('data-fg-island', mode);
        return mode;
    }

    // Chat veil and inbox preview masking.
    let chatLockMode = 'individual';
    let chatLockAll = false;
    let lockedChatIds = new Set();
    const unlockedThreads = new Set();
    const threadUsernameMap = new Map();

    function syncGlobalsToWindow() {
        const targets = [window];
        if (typeof window.wrappedJSObject !== 'undefined' && window.wrappedJSObject) {
            targets.push(window.wrappedJSObject);
        }
        const lockedArray = Array.from(lockedChatIds);
        const unlockedArray = Array.from(unlockedThreads);
        const userMapObj = {};
        for (const [k, v] of threadUsernameMap.entries()) {
            userMapObj[k] = v;
        }
        const cloneVal = (v) => (typeof cloneInto === 'function' ? cloneInto(v, window) : v);

        for (const target of targets) {
            try {
                target.__fgChatLockMode = chatLockMode;
                target.__fgChatLockAll = chatLockAll;
                target.__fgLockedChatIds = cloneVal(lockedArray);
                target.__fgUnlockedThreads = cloneVal(unlockedArray);
                target.__fgThreadUsernameMap = cloneVal(userMapObj);
            } catch (_) {}
        }

        const syncDetail = {
            chatLockMode: chatLockMode,
            chatLockAll: chatLockAll,
            lockedChatIds: lockedArray,
            unlockedThreads: unlockedArray,
            threadUsernameMap: userMapObj
        };
        try {
            const detailPayload = cloneVal(syncDetail);
            window.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', { detail: detailPayload }));
            document.dispatchEvent(new CustomEvent('focusgram:chat-lock-sync', { detail: detailPayload }));
        } catch (_) {}
    }

    function syncChatLockSettings(settings) {
        if (!settings) return;
        if (typeof settings.chatLockMode !== 'undefined') {
            chatLockMode = String(settings.chatLockMode).toLowerCase();
        }
        if (typeof settings.chatLockAll !== 'undefined') {
            chatLockAll = !!settings.chatLockAll;
            if (chatLockMode === 'whole_dm') {
                chatLockAll = true;
            } else if (chatLockMode === 'off') {
                chatLockAll = false;
            }
        } else if (chatLockMode === 'whole_dm') {
            chatLockAll = true;
        } else if (chatLockMode === 'off') {
            chatLockAll = false;
        }
        if (Array.isArray(settings.lockedChatIds)) {
            lockedChatIds = new Set(settings.lockedChatIds.map(id => String(id).toLowerCase().trim().replace(/^@/, '')));
        }
        if (settings.lockedChatUsernames && typeof settings.lockedChatUsernames === 'object') {
            for (const [tid, uname] of Object.entries(settings.lockedChatUsernames)) {
                const cleanTid = String(tid).toLowerCase().trim();
                const cleanUname = String(uname).toLowerCase().trim().replace(/^@/, '');
                if (cleanTid && cleanUname) {
                    threadUsernameMap.set(cleanTid, cleanUname);
                    threadUsernameMap.set(cleanUname, cleanTid);
                    if (lockedChatIds.has(cleanTid)) lockedChatIds.add(cleanUname);
                    if (lockedChatIds.has(cleanUname)) lockedChatIds.add(cleanTid);
                }
            }
        }

        syncGlobalsToWindow();
        evaluateChatLockState();
        maskInboxChatPreviews();
    }

    const handleThreadMatched = (e) => {
        const detail = e.detail;
        if (detail && detail.threadId) {
            const cleanTid = String(detail.threadId).toLowerCase().trim();
            const cleanKey = detail.threadKey ? String(detail.threadKey).toLowerCase().trim() : '';
            if (detail.isLocked) {
                lockedChatIds.add(cleanTid);
                if (cleanKey) lockedChatIds.add(cleanKey);
            }
            if (Array.isArray(detail.usernames)) {
                for (const u of detail.usernames) {
                    const cleanUser = String(u).toLowerCase().trim().replace(/^@/, '');
                    if (cleanUser) {
                        threadUsernameMap.set(cleanTid, cleanUser);
                        threadUsernameMap.set(cleanUser, cleanTid);
                        if (cleanKey) {
                            threadUsernameMap.set(cleanKey, cleanUser);
                            threadUsernameMap.set(cleanUser, cleanKey);
                        }
                        if (lockedChatIds.has(cleanUser)) {
                            lockedChatIds.add(cleanTid);
                            if (cleanKey) lockedChatIds.add(cleanKey);
                        }
                        if (lockedChatIds.has(cleanTid) || (cleanKey && lockedChatIds.has(cleanKey))) {
                            lockedChatIds.add(cleanUser);
                        }
                    }
                }
            }
            postToNative({
                action: 'threadUsernameMapped',
                threadId: cleanTid,
                threadKey: cleanKey,
                username: (detail.usernames && detail.usernames[0]) || '',
                usernames: detail.usernames || [],
                displayName: detail.displayName || '',
                isLocked: !!detail.isLocked
            });
            syncGlobalsToWindow();
            evaluateChatLockState();
            maskInboxChatPreviews();
        }
    };
    window.addEventListener('focusgram:thread-matched', handleThreadMatched);
    document.addEventListener('focusgram:thread-matched', handleThreadMatched);

    function handleUnlockChat(threadId, isAll) {
        if (isAll) {
            unlockedThreads.add('__all__');
        }
        if (threadId) {
            const clean = String(threadId).toLowerCase().trim();
            unlockedThreads.add(clean);
            const mapped = threadUsernameMap.get(clean);
            if (mapped) unlockedThreads.add(mapped);
        }
        syncGlobalsToWindow();
        removePrivacyVeil();
        evaluateChatLockState();
        maskInboxChatPreviews();
    }

    function handleLockChat(threadId) {
        if (threadId) {
            const clean = String(threadId).toLowerCase().trim();
            unlockedThreads.delete(clean);
            const mapped = threadUsernameMap.get(clean);
            if (mapped) unlockedThreads.delete(mapped);
            lockedChatIds.add(clean);
            if (mapped) lockedChatIds.add(mapped);
        }
        syncGlobalsToWindow();
        evaluateChatLockState();
        maskInboxChatPreviews();
    }

    function extractCurrentThreadId() {
        const path = window.location.pathname.toLowerCase();
        if (!path.startsWith('/direct/t/')) return null;
        const parts = path.replace('/direct/t/', '').split('/').filter(Boolean);
        return parts[0] ? parts[0].trim() : null;
    }

    function isCurrentThreadExplicitlyLocked(threadId) {
        if (!threadId) return false;
        const cleanId = String(threadId).toLowerCase().trim();
        if (lockedChatIds.has(cleanId)) return true;
        const mappedUser = threadUsernameMap.get(cleanId);
        if (mappedUser && lockedChatIds.has(mappedUser)) return true;
        for (const lockedId of lockedChatIds) {
            if (window.location.href.toLowerCase().includes(lockedId)) return true;
        }
        return false;
    }

    function extractThreadParticipants() {
        const currentThreadId = extractCurrentThreadId();
        if (!currentThreadId) return null;

        let username = '';
        let displayName = '';

        // 1. Inspect document.title
        const docTitle = document.title || '';
        const titleMatch = docTitle.match(/@([a-zA-Z0-9_\.]+)/);
        if (titleMatch && titleMatch[1]) {
            username = titleMatch[1].trim();
        } else if (docTitle.includes('•')) {
            const candidate = docTitle.split('•')[0].trim();
            if (candidate && !['direct', 'messages', 'instagram'].includes(candidate.toLowerCase())) {
                displayName = candidate;
            }
        }

        // 2. Inspect header avatar image alt text
        if (!username) {
            const headerImgs = document.querySelectorAll('header img[alt], [role="banner"] img[alt], [role="main"] header img[alt]');
            for (const img of headerImgs) {
                const alt = img.getAttribute('alt') || '';
                const m = alt.match(/(.+?)'s profile picture/i) || alt.match(/profile picture of (.+)/i);
                if (m && m[1]) {
                    username = m[1].trim().replace(/^@/, '');
                    break;
                }
            }
        }

        // 3. Instagram header profile link inspection
        if (!username) {
            const profileLinks = document.querySelectorAll(
                'header a[aria-label*="profile page of" i], [role="banner"] a[aria-label*="profile page of" i], ' +
                '[role="main"] header a[aria-label*="profile page of" i], a[aria-label*="Open the profile page of" i], ' +
                'header a[href^="/"], [role="banner"] a[href^="/"], [role="main"] header a[href^="/"]'
            );

            for (const link of profileLinks) {
                const aria = link.getAttribute('aria-label') || '';
                const matchAria = aria.match(/profile page of (.+)/i);
                if (matchAria && matchAria[1]) {
                    username = matchAria[1].trim().replace(/^@/, '');
                    break;
                }
                const href = link.getAttribute('href') || '';
                const cleanHref = href.replace(/^https?:\/\/[^\/]+/, '');
                const matchHref = cleanHref.match(/^\/([a-zA-Z0-9_\.]+)\/?(?:\?.*)?$/);
                if (matchHref && matchHref[1]) {
                    const candidate = matchHref[1].trim();
                    const ignored = ['direct', 'explore', 'reels', 'reel', 'stories', 'home', 'accounts', 'p', 'tv'];
                    if (!ignored.includes(candidate.toLowerCase())) {
                        username = candidate;
                        break;
                    }
                }
            }
        }

        // 4. Header heading / title elements
        const headingEl = document.querySelector(
            'header [role="heading"], [role="banner"] [role="heading"], ' +
            'header h1, header h2, header h3, [role="banner"] h1, [role="banner"] h2, ' +
            'header a span, [role="banner"] a span'
        );
        if (headingEl) {
            const hText = headingEl.textContent.trim().replace(/^@/, '');
            if (!displayName) displayName = hText;
            if (!username && hText && !hText.includes(' ') && hText.length < 32) {
                username = hText;
            }
        }

        // 5. In-page bio banner at top of message scroller (View profile button)
        if (!username) {
            const viewProfileLink = document.querySelector('a[href^="/"][role="link"]:not([href*="/direct/"])');
            if (viewProfileLink && viewProfileLink.textContent.toLowerCase().includes('profile')) {
                const href = (viewProfileLink.getAttribute('href') || '').replace(/^https?:\/\/[^\/]+/, '');
                const m = href.match(/^\/([a-zA-Z0-9_\.]+)\/?/);
                if (m && m[1]) {
                    username = m[1].trim();
                }
            }
        }

        const cleanUser = username ? username.toLowerCase().trim().replace(/^@/, '') : '';
        const effectiveUser = cleanUser || (displayName ? displayName.toLowerCase().trim().replace(/^@/, '') : '');

        if (effectiveUser) {
            threadUsernameMap.set(currentThreadId, effectiveUser);
            threadUsernameMap.set(effectiveUser, currentThreadId);
            postToNative({
                action: 'threadUsernameMapped',
                threadId: currentThreadId,
                username: effectiveUser,
                usernames: [effectiveUser],
                displayName: displayName || effectiveUser
            });
            window.__fgActiveThread = { threadId: currentThreadId, username: effectiveUser, displayName: displayName || effectiveUser };
            return { username: effectiveUser, displayName: displayName || effectiveUser };
        }
        return null;
    }
    window.__fgGetThreadParticipant = extractThreadParticipants;

    function isCurrentChatLocked() {
        const path = window.location.pathname.toLowerCase();
        if (!path.startsWith('/direct')) return false;
        if (chatLockMode === 'off') return false;
        if (unlockedThreads.has('__all__')) return false;

        const currentThreadId = extractCurrentThreadId();
        if (currentThreadId) {
            if (unlockedThreads.has(currentThreadId)) return false;
            const mappedUser = threadUsernameMap.get(currentThreadId);
            if (mappedUser && unlockedThreads.has(mappedUser)) return false;

            if (chatLockMode === 'whole_dm' || chatLockAll) return true;
            if (isCurrentThreadExplicitlyLocked(currentThreadId)) return true;

            // Search header text as additional safeguard
            const header = document.querySelector('header, [role="banner"], [role="main"] header');
            if (header) {
                const headerText = header.textContent.toLowerCase();
                for (const lockedId of lockedChatIds) {
                    if (headerText.includes(lockedId)) {
                        lockedChatIds.add(currentThreadId);
                        threadUsernameMap.set(currentThreadId, lockedId);
                        postToNative({ action: 'threadUsernameMapped', threadId: currentThreadId, usernames: [lockedId], isLocked: true });
                        return true;
                    }
                }
            }
            return false;
        }

        if ((chatLockMode === 'whole_dm' || chatLockAll) && (path === '/direct' || path === '/direct/' || path.startsWith('/direct/inbox'))) {
            return !unlockedThreads.has('__all__');
        }

        return false;
    }

    function applyPrivacyVeil() {
        let veil = document.getElementById('focusgram-chat-privacy-veil');
        if (!veil) {
            veil = document.createElement('div');
            veil.id = 'focusgram-chat-privacy-veil';
            veil.style.cssText = 'position:fixed!important;top:0!important;left:0!important;width:100vw!important;height:100vh!important;background:#000000!important;z-index:2147483647!important;pointer-events:all!important;display:block!important;';
            (document.body || document.documentElement).appendChild(veil);
        }
        veil.style.display = 'block';
    }
    window.__fgApplyPrivacyVeil = applyPrivacyVeil;

    function removePrivacyVeil() {
        const veil = document.getElementById('focusgram-chat-privacy-veil');
        if (veil) {
            veil.style.display = 'none';
        }
    }
    window.__fgRemovePrivacyVeil = removePrivacyVeil;

    function evaluateChatLockState() {
        if (isCurrentChatLocked()) {
            try {
                document.body?.setAttribute('data-fg-chat-locked', 'true');
                document.documentElement?.setAttribute('data-fg-chat-locked', 'true');
            } catch (_) {}
            applyPrivacyVeil();
        } else {
            try {
                document.body?.removeAttribute('data-fg-chat-locked');
                document.documentElement?.removeAttribute('data-fg-chat-locked');
            } catch (_) {}
            removePrivacyVeil();
        }
    }

    // Capture-phase link click interception for instant pre-render black cover & blocking server queries
    document.addEventListener('click', (e) => {
        if (chatLockMode === 'off') return;
        const link = e.target.closest('a[href*="/direct/t/"]');
        if (!link) return;
        const href = (link.getAttribute('href') || '').toLowerCase();
        const match = href.match(/\/direct\/t\/([^\/\?]+)/);
        const targetThreadId = match ? match[1].trim() : '';
        if (!targetThreadId) return;

        let shouldLock = (chatLockMode === 'whole_dm' || chatLockAll);
        const mapped = threadUsernameMap.get(targetThreadId);
        if (!shouldLock) {
            if (lockedChatIds.has(targetThreadId)) shouldLock = true;
            if (mapped && lockedChatIds.has(mapped)) shouldLock = true;
            if (!shouldLock) {
                const row = link.closest('[role="listitem"], [role="button"], li') || link;
                const rowText = row.textContent.toLowerCase();
                for (const lockedId of lockedChatIds) {
                    if (rowText.includes(lockedId) || href.includes(lockedId)) {
                        shouldLock = true;
                        lockedChatIds.add(targetThreadId);
                        break;
                    }
                }
            }
        }

        const isUnlocked = unlockedThreads.has('__all__') ||
                           unlockedThreads.has(targetThreadId) ||
                           (mapped && unlockedThreads.has(mapped));

        if (shouldLock && !isUnlocked) {
            // Immediately BLOCK the browser and React router from querying the server or rendering the locked chat!
            e.preventDefault();
            e.stopPropagation();
            e.stopImmediatePropagation();

            applyPrivacyVeil();

            const mappedUser = mapped || '';
            postToNative({
                action: 'requestUnlockChat',
                threadId: targetThreadId,
                username: mappedUser,
                targetUrl: link.href || ('https://www.instagram.com/direct/t/' + targetThreadId + '/')
            });
        }
    }, true);

    function updateChatMaskCSS() {
        let style = document.getElementById('focusgram-chat-mask-style');
        if (!style) {
            style = document.createElement('style');
            style.id = 'focusgram-chat-mask-style';
            (document.head || document.documentElement).appendChild(style);
        }

        const css = `
            /* FocusGram Chat Lock Veil */
            body[data-fg-chat-locked="true"] [role="list"] [role="row"],
            body[data-fg-chat-locked="true"] div[dir="auto"],
            body[data-fg-chat-locked="true"] [data-message-id] {
                filter: blur(14px) !important;
                user-select: none !important;
                pointer-events: none !important;
            }
        `;
        style.textContent = css;
    }

    function maskInboxChatPreviews() {
        updateChatMaskCSS();

        const path = window.location.pathname.toLowerCase();
        if (!path.startsWith('/direct')) return;

        const isLockOff = (chatLockMode === 'off');

        const chatLinks = document.querySelectorAll('a[href*="/direct/t/"]');
        for (const link of chatLinks) {
            const href = (link.getAttribute('href') || '').toLowerCase();
            const match = href.match(/\/direct\/t\/([^\/\?]+)/);
            const threadId = match ? match[1].trim() : '';
            if (!threadId) continue;

            const rowContainer = link.closest('[role="listitem"], [role="button"], li') || link;

            // Strategy A: Avatar image alt inspection
            let detectedUser = '';
            let displayName = '';
            const avatarImg = rowContainer.querySelector('img[alt]');
            if (avatarImg) {
                const alt = (avatarImg.getAttribute('alt') || '').trim();
                const m = alt.match(/(.+?)'s profile picture/i) || alt.match(/profile picture of (.+)/i);
                if (m && m[1]) {
                    detectedUser = m[1].trim().replace(/^@/, '').toLowerCase();
                    displayName = m[1].trim();
                }
            }

            // Strategy B: TreeWalker text node for title element
            const walker = document.createTreeWalker(
                rowContainer,
                NodeFilter.SHOW_TEXT,
                {
                    acceptNode: function(node) {
                        const val = (node.nodeValue || '').trim();
                        if (!val || val === '🔒' || val === '•' || val === '·') {
                            return NodeFilter.FILTER_REJECT;
                        }
                        return NodeFilter.FILTER_ACCEPT;
                    }
                }
            );

            let candidateTitleEl = null;
            const firstNode = walker.nextNode();
            if (firstNode) {
                candidateTitleEl = firstNode.parentElement;
                if (!detectedUser) {
                    const txt = (firstNode.nodeValue || '').trim();
                    detectedUser = txt.replace(/^@/, '').trim().toLowerCase();
                    displayName = txt;
                }
            }

            if (detectedUser && !threadUsernameMap.has(threadId)) {
                threadUsernameMap.set(threadId, detectedUser);
                threadUsernameMap.set(detectedUser, threadId);
                postToNative({
                    action: 'threadUsernameMapped',
                    threadId: threadId,
                    username: detectedUser,
                    usernames: [detectedUser],
                    displayName: displayName || detectedUser
                });
            }

            let isLocked = false;
            if (!isLockOff) {
                if (chatLockMode === 'whole_dm' || chatLockAll) {
                    isLocked = !unlockedThreads.has('__all__');
                } else {
                    if (unlockedThreads.has(threadId)) {
                        isLocked = false;
                    } else {
                        if (lockedChatIds.has(threadId)) isLocked = true;
                        const mappedUser = threadUsernameMap.get(threadId);
                        if (mappedUser && lockedChatIds.has(mappedUser)) isLocked = true;
                        if (detectedUser && lockedChatIds.has(detectedUser)) isLocked = true;
                        if (!isLocked) {
                            const rowText = rowContainer.textContent.toLowerCase();
                            for (const lockedId of lockedChatIds) {
                                if (rowText.includes(lockedId) || href.includes(lockedId)) {
                                    isLocked = true;
                                    lockedChatIds.add(threadId);
                                    break;
                                }
                            }
                        }
                        if (mappedUser && unlockedThreads.has(mappedUser)) isLocked = false;
                        if (detectedUser && unlockedThreads.has(detectedUser)) isLocked = false;
                    }
                }
            }

            // Clean up any legacy preview masking classes or attributes
            const legacyMasked = rowContainer.querySelectorAll('.fg-masked-snippet-text, [data-fg-mask-preview]');
            for (const el of legacyMasked) {
                el.classList.remove('fg-masked-snippet-text');
                el.removeAttribute('data-fg-mask-preview');
            }

            if (isLocked) {
                link.setAttribute('data-fg-locked-chat', 'true');
                rowContainer.setAttribute('data-fg-locked-chat', 'true');

                const titleTarget = candidateTitleEl || rowContainer.querySelector('[role="heading"], h2, h3, span');
                if (titleTarget && !rowContainer.querySelector('.fg-chat-lock-badge')) {
                    const badge = document.createElement('span');
                    badge.className = 'fg-chat-lock-badge';
                    badge.style.cssText = 'margin-left: 6px; font-size: 11px; opacity: 0.85; vertical-align: middle; display: inline-block;';
                    badge.innerHTML = '<svg width="12" height="12" viewBox="0 0 24 24" fill="currentColor" style="display:inline-block;vertical-align:middle;opacity:0.85;"><path d="M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"/></svg>';
                    titleTarget.appendChild(badge);
                }
            } else {
                link.removeAttribute('data-fg-locked-chat');
                rowContainer.removeAttribute('data-fg-locked-chat');
                const badge = rowContainer.querySelector('.fg-chat-lock-badge');
                if (badge) badge.remove();
            }
        }
    }

    // Attach dynamic MutationObserver on direct messaging container to ensure previews are masked in real time
    if (!window.__fgInboxObserverInstalled) {
        window.__fgInboxObserverInstalled = true;
        const inboxObserver = new MutationObserver(() => {
            const path = window.location.pathname.toLowerCase();
            if (path.startsWith('/direct')) {
                maskInboxChatPreviews();
            }
        });
        inboxObserver.observe(document.body || document.documentElement, {
            childList: true,
            subtree: true
        });
    }

    function checkStateAndNotify() {
        if (isAuthPage()) {
            reportAuthState(false, true);
            return;
        }
        if (redirectSplashToLoginIfNeeded()) return;
        if (hasAuthenticatedDom()) {
            reportAuthState(true, false);
        }
        evaluateChatLockState();
        extractThreadParticipants();
        maskInboxChatPreviews();

        const currentUrl = window.location.href;
        if (currentUrl !== lastReportedUrl) {
            lastReportedUrl = currentUrl;
            console.log('[FocusGram] Detected URL transition:', currentUrl);
            postToNative({ action: 'urlChanged', url: currentUrl });
            try {
                window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: currentUrl }));
            } catch (_) {}
            cleanStoriesTray();
            cleanNotesTray();
            evaluateChatLockState();
            checkAndTrackActiveReel();
        }

        const lower = currentUrl.toLowerCase();
        const isInDirect = lower.includes('/direct');
        const modalActive = isAnyModalOpen();

        if (document.body) {
            document.body.classList.toggle('focusgram-direct', isInDirect);
        }

        updateIslandModeFromUrl();
        checkAndExtractReelMetadata();

        if (modalActive !== lastModalState) {
            lastModalState = modalActive;
            if (modalActive) {
                document.body.classList.add('focusgram-modal-open');
            } else {
                document.body.classList.remove('focusgram-modal-open');
            }
            postToNative({ action: 'modalOrChatActive', active: modalActive });
        }

        if (isInDirect) {
            document.body.classList.add('focusgram-direct');
        } else {
            document.body.classList.remove('focusgram-direct');
        }
        syncDmAttachmentComposerUi();

        // Active element focus check (cleans up any orphan typing state on navigation)
        const active = document.activeElement;
        const isInput = !!(active && (
            active.tagName === 'INPUT' ||
            active.tagName === 'TEXTAREA' ||
            active.isContentEditable ||
            active.getAttribute('role') === 'textbox'
        ));

        if (isInput !== lastInputFocused) {
            lastInputFocused = isInput;
            if (isInput) {
                document.body.classList.add('focusgram-typing');
            } else {
                document.body.classList.remove('focusgram-typing');
            }
            postToNative({ action: 'inputFocused', focused: isInput });
        }
    }

    window.addEventListener('focusgram:urlchange', () => {
        lastInputFocused = false;
        postToNative({ action: 'inputFocused', focused: false });
        postToNative({ action: 'bioInputFocused', focused: false });
        checkStateAndNotify();
        setTimeout(checkStateAndNotify, 100);
        setTimeout(checkStateAndNotify, 300);
        hideNav();
    });

    window.addEventListener('popstate', () => {
        lastInputFocused = false;
        postToNative({ action: 'inputFocused', focused: false });
        postToNative({ action: 'bioInputFocused', focused: false });
        checkStateAndNotify();
        setTimeout(checkStateAndNotify, 100);
        setTimeout(checkStateAndNotify, 300);
        hideNav();
    });

    window.addEventListener('hashchange', () => {
        lastInputFocused = false;
        postToNative({ action: 'inputFocused', focused: false });
        postToNative({ action: 'bioInputFocused', focused: false });
        checkStateAndNotify();
        setTimeout(checkStateAndNotify, 100);
        hideNav();
    });

    function cleanUpDynamicContent() {
        try {
            // Hide Like Counts dynamic text
            if (currentSettings.hideLikeCounts) {
                // 1. Liked by links and their parent containers
                document.querySelectorAll('a[href*="/liked_by/"]').forEach((el) => {
                    el.style.setProperty('display', 'none', 'important');
                    const parent = el.closest('div');
                    if (parent && !parent.querySelector('svg') && parent.textContent && /liked/i.test(parent.textContent)) {
                        parent.style.setProperty('display', 'none', 'important');
                    }
                });

                // 2. Feed post like counts text (e.g. "Liked by ...", "97 likes", "12 others")
                document.querySelectorAll('article section ~ div span, article section ~ div div, div[role="presentation"] span').forEach((el) => {
                    if (el.querySelector('svg') || el.closest('svg') || el.querySelector('img') || el.closest('form')) return;
                    if (el.children.length > 2) return;
                    const text = (el.textContent || '').trim();
                    if (/^(liked\s+by|[\d,.]+[KkMm]?\s+likes?|[\d,.]+\s+others|be\s+the\s+first\s+to\s+like)/i.test(text)) {
                        el.style.setProperty('display', 'none', 'important');
                    }
                });

                // 3. Standalone count buttons in feed post: <span class="..." role="button">97</span>
                document.querySelectorAll('article span[role="button"], section span[role="button"]').forEach((el) => {
                    if (el.querySelector('svg') || el.closest('svg')) return;
                    const text = (el.textContent || '').trim();
                    if (/^[\d,.]+[KkMm]?$/.test(text)) {
                        el.style.setProperty('display', 'none', 'important');
                    }
                });

                // 4. Reels like count in right interaction rail:
                // Sibling or child span with numbers/K/M (e.g. <span class="html-span ...">192K</span>)
                document.querySelectorAll('svg[aria-label="Like"], svg[aria-label="Unlike"]').forEach((svg) => {
                    const btn = svg.closest('[role="button"]') || svg.parentElement;
                    if (!btn) return;
                    const container = btn.parentElement;
                    if (container) {
                        container.querySelectorAll('span, div').forEach((child) => {
                            if (child.contains(svg) || child.querySelector('svg') || child.closest('svg')) return;
                            const text = (child.textContent || '').trim();
                            if (/^[\d,.]+[KkMm]?$/.test(text) || /^[\d,.]+[KkMm]?\s+likes?$/i.test(text)) {
                                child.style.setProperty('display', 'none', 'important');
                            }
                        });
                        let sib = btn.nextElementSibling;
                        if (sib && !sib.contains(svg) && !sib.querySelector('svg')) {
                            const text = (sib.textContent || '').trim();
                            if (/^[\d,.]+[KkMm]?$/.test(text) || /^[\d,.]+[KkMm]?\s+likes?$/i.test(text)) {
                                sib.style.setProperty('display', 'none', 'important');
                            }
                        }
                    }
                });
            }

            // Minimal mode redirect: restrict access to DMs and profile only
            if (currentSettings.minimalMode) {
                const curPath = (window.location.pathname || '').toLowerCase();
                if (curPath === '/' || curPath === '' || curPath.startsWith('/explore') || curPath.startsWith('/reels') || curPath.startsWith('/reel') || curPath.startsWith('/p/')) {
                    performNavClick('direct');
                }
            }
        } catch (_) {}
    }

    const FG_ACT_ATTR = 'data-fg-x-act';
    const FG_ACT_CLASS = 'fg-x-act-btn';
    const IG_POST_ROOT_QUERY_DOC_ID = '27852811784380813';

    function getCookie(name) {
        try {
            const value = `; ${document.cookie}`;
            const parts = value.split(`; ${name}=`);
            if (parts.length === 2) return parts.pop().split(';').shift();
        } catch (_) {}
        return '';
    }

    function getFbDtsg() {
        try {
            for (const script of document.scripts) {
                const text = script.textContent || '';
                const match = text.match(/"DTSGInitialData",\[\],\{"token":"([^"]+)"/) || text.match(/"dtsg":\s*\{\s*"token":"([^"]+)"/);
                if (match) return match[1];
            }
        } catch (_) {}
        return '';
    }

    function parseMediaItem(item, slideIndex = 0) {
        if (!item) return null;

        // 1. Carousel check: carousel_media or edge_sidecar_to_children
        if (item.carousel_media && Array.isArray(item.carousel_media) && item.carousel_media.length > 0) {
            const target = item.carousel_media[slideIndex] || item.carousel_media[0];
            const parsed = parseMediaItem(target, 0);
            if (parsed) {
                parsed.id = item.pk || item.id || parsed.id;
                parsed.code = item.code || parsed.code;
                parsed.author = item.user?.username || parsed.author;
                return parsed;
            }
        }
        if (item.edge_sidecar_to_children?.edges && Array.isArray(item.edge_sidecar_to_children.edges) && item.edge_sidecar_to_children.edges.length > 0) {
            const edge = item.edge_sidecar_to_children.edges[slideIndex] || item.edge_sidecar_to_children.edges[0];
            const target = edge?.node;
            if (target) {
                const parsed = parseMediaItem(target, 0);
                if (parsed) {
                    parsed.id = item.id || parsed.id;
                    parsed.code = item.shortcode || parsed.code;
                    parsed.author = item.owner?.username || parsed.author;
                    return parsed;
                }
            }
        }

        const isVideo = !!(item.is_video || item.media_type === 2 || (item.video_versions && item.video_versions.length > 0) || item.video_url);
        let videoUrl = item.video_url || '';
        let imageUrl = item.display_url || '';

        if (item.video_versions && Array.isArray(item.video_versions) && item.video_versions.length > 0) {
            videoUrl = item.video_versions[0]?.url || videoUrl;
        }
        if (item.image_versions2?.candidates && Array.isArray(item.image_versions2.candidates) && item.image_versions2.candidates.length > 0) {
            imageUrl = item.image_versions2.candidates[0]?.url || imageUrl;
        } else if (item.display_resources && Array.isArray(item.display_resources) && item.display_resources.length > 0) {
            imageUrl = item.display_resources[item.display_resources.length - 1]?.src || imageUrl;
        }

        return {
            isVideo: isVideo && !!videoUrl,
            url: (isVideo && videoUrl) ? videoUrl : (imageUrl || videoUrl),
            videoUrl: videoUrl,
            imageUrl: imageUrl,
            code: item.code || item.shortcode || '',
            id: item.pk || item.id || '',
            author: item.user?.username || item.owner?.username || '',
            caption: item.caption?.text || item.edge_media_to_caption?.edges?.[0]?.node?.text || ''
        };
    }

    async function fetchMediaByShortcode(shortcode, slideIndex = 0) {
        if (!shortcode) return null;

        // 1. Try GraphQL PolarisPostRootQuery (Official Instagram-Downloader technique)
        try {
            const apiURL = new URL('/graphql/query', window.location.origin);
            const headers = {
                'content-type': 'application/x-www-form-urlencoded',
                'x-fb-friendly-name': 'PolarisPostRootQuery',
                'x-ig-app-id': '936619743392459',
                'x-requested-with': 'XMLHttpRequest',
            };
            const csrfToken = getCookie('csrftoken');
            if (csrfToken) headers['x-csrftoken'] = csrfToken;

            const fbDtsg = getFbDtsg();
            const bodyParams = {
                fb_api_caller_class: 'RelayModern',
                fb_api_req_friendly_name: 'PolarisPostRootQuery',
                doc_id: IG_POST_ROOT_QUERY_DOC_ID,
                variables: JSON.stringify({
                    shortcode: shortcode,
                    __relay_internal__pv__PolarisShortDramaEnabledrelayprovider: false,
                    __relay_internal__pv__PolarisMultiCaptionCarouselEnabledrelayprovider: false,
                }),
                server_timestamps: 'true',
            };
            if (fbDtsg) bodyParams.fb_dtsg = fbDtsg;

            const res = await fetch(apiURL.href, {
                method: 'POST',
                headers: headers,
                body: new URLSearchParams(bodyParams).toString(),
                credentials: 'include'
            });

            if (res.ok) {
                const json = await res.json();
                const item = json?.data?.['xdt_api__v1__media__shortcode__web_info']?.items?.[0];
                if (item) {
                    return parseMediaItem(item, slideIndex);
                }
            }
        } catch (e) {
            console.warn('[FocusGram] GraphQL shortcode query error:', e);
        }

        // 2. Fallback to /p/{shortcode}/?__a=1&__d=dis
        try {
            const res = await fetch(`/p/${shortcode}/?__a=1&__d=dis`, {
                headers: {
                    'x-ig-app-id': '936619743392459',
                    'x-requested-with': 'XMLHttpRequest'
                },
                credentials: 'include'
            });
            if (res.ok) {
                const json = await res.json();
                const item = json?.items?.[0] || json?.graphql?.shortcode_media;
                if (item) return parseMediaItem(item, slideIndex);
            }
        } catch (_) {}

        return null;
    }

    function getActiveStreamFromPerformance() {
        try {
            const perf = (window.wrappedJSObject && window.wrappedJSObject.performance) || window.performance;
            if (!perf || typeof perf.getEntriesByType !== 'function') return null;
            const entries = perf.getEntriesByType('resource');
            for (let i = entries.length - 1; i >= 0 && i >= entries.length - 100; i--) {
                const entry = entries[i];
                const name = entry.name || '';
                if ((name.includes('cdninstagram.com') || name.includes('fbcdn.net')) &&
                    (name.includes('.mp4') || name.includes('/v/t50') || name.includes('/v/t') || name.includes('bytestart'))) {
                    if (name.startsWith('http://') || name.startsWith('https://')) {
                        try {
                            const u = new URL(name);
                            u.searchParams.delete('bytestart');
                            u.searchParams.delete('byteend');
                            return { url: u.toString(), isVideo: true };
                        } catch (_) {
                            const cleanUrl = name.replace(/[?&]bytestart=\d+/, '').replace(/[?&]byteend=\d+/, '');
                            return { url: cleanUrl, isVideo: true };
                        }
                    }
                }
            }
        } catch (_) {}
        return null;
    }

    function extractFromFiber(rawNode) {
        if (!rawNode) return null;
        try {
            const node = rawNode.wrappedJSObject || rawNode;
            const key = Object.keys(node).find(k => k.startsWith('__reactFiber') || k.startsWith('__reactProps'));
            if (!key) return null;
            let fiber = node[key];
            for (let i = 0; i < 40 && fiber; i++) {
                const props = fiber.memoizedProps || fiber.pendingProps;
                if (props) {
                    if (props.video_versions && Array.isArray(props.video_versions) && props.video_versions[0]?.url) {
                        return { url: props.video_versions[0].url, isVideo: true, code: props.code || props.shortcode || '' };
                    }
                    if (props.media?.video_versions?.[0]?.url) {
                        return { url: props.media.video_versions[0].url, isVideo: true, code: props.media.code || '' };
                    }
                    if (props.item?.video_versions?.[0]?.url) {
                        return { url: props.item.video_versions[0].url, isVideo: true, code: props.item.code || '' };
                    }
                    if (props.clip?.video_versions?.[0]?.url) {
                        return { url: props.clip.video_versions[0].url, isVideo: true, code: props.clip.code || '' };
                    }
                    if (props.post?.video_versions?.[0]?.url) {
                        return { url: props.post.video_versions[0].url, isVideo: true, code: props.post.code || '' };
                    }
                    if (props.videoUrl && typeof props.videoUrl === 'string' && props.videoUrl.startsWith('http')) {
                        return { url: props.videoUrl, isVideo: true, code: props.code || '' };
                    }
                    if (props.code && typeof props.code === 'string') {
                        return { code: props.code };
                    }
                    if (props.shortcode && typeof props.shortcode === 'string') {
                        return { code: props.shortcode };
                    }
                }
                fiber = fiber.return;
            }
        } catch (_) {}
        return null;
    }

    function extractBestDomUrl(container) {
        if (!container) return null;

        // 1. Video check
        const video = container.querySelector('video') || (container.tagName === 'VIDEO' ? container : null);
        if (video) {
            const fiberData = extractFromFiber(video) || extractFromFiber(video.parentElement) || extractFromFiber(container);
            if (fiberData && fiberData.url) {
                return fiberData;
            }

            const vSrc = video.src || video.currentSrc || '';
            if (vSrc && (vSrc.startsWith('http://') || vSrc.startsWith('https://')) && !vSrc.startsWith('blob:')) {
                return { url: vSrc, isVideo: true };
            }
            const source = video.querySelector('source');
            if (source && source.src && (source.src.startsWith('http://') || source.src.startsWith('https://')) && !source.src.startsWith('blob:')) {
                return { url: source.src, isVideo: true };
            }
        }

        const fiberContainer = extractFromFiber(container);
        if (fiberContainer && fiberContainer.url) {
            return fiberContainer;
        }

        // 2. Image check (best candidate from srcset or src)
        const imgs = Array.from(container.querySelectorAll('img')).filter(img => {
            const alt = (img.alt || '').toLowerCase();
            if (alt.includes('profile picture') || alt.includes("'s profile")) return false;
            const r = img.getBoundingClientRect();
            if (r.width > 0 && r.width < 80) return false;
            return true;
        });
        const mainImg = imgs[0];
        if (mainImg) {
            if (mainImg.srcset) {
                const parts = mainImg.srcset.split(',').map(s => s.trim().split(/\s+/));
                const best = parts[parts.length - 1]?.[0];
                if (best && (best.startsWith('http://') || best.startsWith('https://'))) {
                    return { url: best.replace(/&amp;/g, '&'), isVideo: false };
                }
            }
            const iSrc = mainImg.currentSrc || mainImg.src;
            if (iSrc && (iSrc.startsWith('http://') || iSrc.startsWith('https://'))) {
                return { url: iSrc.replace(/&amp;/g, '&'), isVideo: false };
            }
        }

        // 3. Meta og:video & og:image
        const ogVideo = document.querySelector('meta[property="og:video"], meta[property="og:video:secure_url"]');
        if (ogVideo && ogVideo.content && (ogVideo.content.startsWith('http://') || ogVideo.content.startsWith('https://'))) {
            return { url: ogVideo.content, isVideo: true };
        }
        const ogImage = document.querySelector('meta[property="og:image"]');
        if (ogImage && ogImage.content && (ogImage.content.startsWith('http://') || ogImage.content.startsWith('https://'))) {
            return { url: ogImage.content, isVideo: false };
        }

        return null;
    }

    // Note: Media downloading (Feed, Reels, Profile Avatar) is handled exclusively by media_downloader.js

    function filterFeedAds() {
        if (currentSettings.noAds === false) return;
        const SPONSORED_KW = [
            'sponsored', 'gesponsert', 'sponsorisé', 'publicidad', 
            'patrocinado', 'sponsorizzato', 'paid partnership', 'werbung', 'anuncio', 'werbeanzeige'
        ];
        const STRICT_AD_CTAS = [
            'shop now', 'install now', 'apply now', 'book now', 'order now', 'get offer'
        ];

        document.querySelectorAll('article').forEach(article => {
            if (article.dataset.fgAdFiltered) return;
            let isAd = !!article.querySelector('[data-ad-preview], a[href*="/ads/"], a[href*="/ad_"], a[href*="ads.instagram.com"]');

            if (!isAd) {
                const headerElements = article.querySelectorAll('header span, header [aria-label*="Sponsored" i], header [aria-label="Ad" i]');
                for (let i = 0; i < headerElements.length; i++) {
                    const el = headerElements[i];
                    if (el.children.length > 2) continue;
                    const txt = (el.textContent || '').trim().toLowerCase();
                    if (!txt || txt.length > 30) continue;
                    const clean = txt.replace(/[^a-z]/g, '');
                    if (clean === 'ad' || SPONSORED_KW.some(kw => txt === kw || clean === kw)) {
                        isAd = true;
                        break;
                    }
                }
            }

            if (!isAd) {
                const buttons = article.querySelectorAll('div[role="button"]:not([' + FG_ACT_ATTR + ']):not([data-fg-download-btn]), a[role="button"]:not([' + FG_ACT_ATTR + ']):not([data-fg-download-btn]), button');
                for (let k = 0; k < buttons.length; k++) {
                    const btnTxt = (buttons[k].textContent || '').trim().toLowerCase();
                    if (STRICT_AD_CTAS.some(cta => btnTxt === cta)) {
                        isAd = true;
                        break;
                    }
                }
            }

            if (isAd) {
                article.dataset.fgAdFiltered = 'true';
                article.style.setProperty('height', '1px', 'important');
                article.style.setProperty('min-height', '1px', 'important');
                article.style.setProperty('max-height', '1px', 'important');
                article.style.setProperty('overflow', 'hidden', 'important');
                article.style.setProperty('opacity', '0', 'important');
                article.style.setProperty('pointer-events', 'none', 'important');
                article.style.setProperty('margin', '0', 'important');
                article.style.setProperty('padding', '0', 'important');
            }
        });
    }

    async function downloadActiveReel() {
        if (typeof window.__fgDownloadActiveReel === 'function' && window.__fgDownloadActiveReel !== downloadActiveReel) {
            window.__fgDownloadActiveReel();
        } else {
            window.dispatchEvent(new CustomEvent('focusgram:download-reel', { bubbles: true }));
        }
    }

    // 250ms periodic heartbeat guarantees zero missed state changes during React renders
    setInterval(() => {
        if (isReelGestureActive()) return;
        checkStateAndNotify();
        hideNav();
        updateShareSheetState();
        fixReels();
        filterFeedAds();
        cleanUpDynamicContent();
    }, 250);

    // Input focus and typing bridge.
    function setupInputFocusListeners() {
        document.addEventListener('focusin', (e) => {
            const target = e.target;
            if (target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable || target.getAttribute('role') === 'textbox')) {
                document.body.classList.add('focusgram-typing');
                postToNative({ action: 'inputFocused', focused: true });
            }
        }, true);

        document.addEventListener('focusout', (e) => {
            const target = e.target;
            if (target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.isContentEditable || target.getAttribute('role') === 'textbox')) {
                setTimeout(() => {
                    const active = document.activeElement;
                    if (!active || (active.tagName !== 'INPUT' && active.tagName !== 'TEXTAREA' && !active.isContentEditable && active.getAttribute('role') !== 'textbox')) {
                        document.body.classList.remove('focusgram-typing');
                        postToNative({ action: 'inputFocused', focused: false });
                    }
                }, 100);
            }
        }, true);
    }

    // Native messaging and SPA route navigation.
    const ROUTES = {
        home: "/",
        search: "/explore/",
        reels: "/reels/",
        dm: "/direct/inbox/"
    };

    function performNavClick(target) {
        if (!target) return;
        console.log('[FocusGram] Navigating to:', target);

        if (target === 'profile') {
            const isProfileHref = (href) => {
                if (!href) return false;
                if (/^https?:\/\//i.test(href) && !/^https?:\/\/(?:www\.)?instagram\.com\//i.test(href)) return false;
                const clean = href.replace(/^https?:\/\/[^/]+/i, '').split('?')[0].split('#')[0].toLowerCase();
                if (!clean || clean === '/') return false;
                const blocked = ['/accounts', '/explore', '/reels', '/reel', '/direct', '/create', '/stories', '/notifications', '/activity', '/p'];
                return !blocked.some(path => clean === path || clean.startsWith(path + '/'));
            };
            const selectors = [
                'a[href*="/profile/"]',
                '[data-focusgram-hidden-bottom-bar] a:has(img)',
                '[data-fg-hide] a:has(img)',
                'nav a:has(img)',
                'div[role="navigation"] a:has(img)',
                'a[aria-label*="profile" i]',
                'a[role="link"]:has(img[alt*="profile" i])'
            ];
            for (const selector of selectors) {
                for (const link of document.querySelectorAll(selector)) {
                    const href = link.getAttribute('href');
                    if (isProfileHref(href)) {
                        window.location.assign(new URL(href, window.location.origin).href);
                        return;
                    }
                }
            }
            for (const selector of ['[data-focusgram-hidden-bottom-bar] a[href^="/"]', '[data-fg-hide] a[href^="/"]', 'nav a[href^="/"]', 'div[role="navigation"] a[href^="/"]']) {
                const links = document.querySelectorAll(selector);
                for (let i = links.length - 1; i >= 0; i--) {
                    if (isProfileHref(links[i].getAttribute('href'))) {
                        window.location.assign(new URL(links[i].getAttribute('href'), window.location.origin).href);
                        return;
                    }
                }
            }
            try {
                const pageWindow = window.wrappedJSObject;
                if (pageWindow && typeof pageWindow.__focusgramOpenProfile === 'function' && pageWindow.__focusgramOpenProfile() === true) return;
            } catch (_) {}
            const username = window._sharedData?.config?.viewer?.username ||
                             window.__initialData?.data?.viewer?.username ||
                             window.__viewerUsername;
            if (username) window.location.assign('/' + encodeURIComponent(username) + '/');
            return;
        }

        const path = ROUTES[target] || target;
        if (!path) return;
        const link = document.querySelector(`a[href="${path}"]`) ||
                     document.querySelector(`a[href="${path.replace(/\/$/, '')}"]`) ||
                     document.querySelector(`a[href="${path}/"]`) ||
                     document.querySelector(`[data-fg-hide] a[href="${path}"]`) ||
                     document.querySelector(`[data-fg-hide] a[href="${path.replace(/\/$/, '')}"]`);

        if (link) {
            link.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, view: window }));
            link.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true, view: window }));
            link.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window }));
            link.click();
        } else if (window.__focusgramNavigate) {
            window.__focusgramNavigate(path);
        } else {
            window.location.assign(path);
        }
    }

    function handleIncomingMessage(msg) {
        if (!msg) return;

        if (msg.revealMode) {
            currentSettings.unblurMode = msg.revealMode;
        }

        if (msg.action === 'revealMode') {
            return;
        }

        if (msg.action === 'nav' || msg.nav) {
            performNavClick(msg.nav || msg.target);
            return;
        } else if (msg.action === 'setIslandMode' || msg.island) {
            const modeVal = msg.island || msg.mode;
            if (modeVal) {
                console.log('[FocusGram] Set Island Mode:', modeVal);
                document.documentElement.setAttribute('data-fg-island', modeVal);
            }
            return;
        } else if (msg.action === 'updateSettings' && msg.settings) {
            Object.assign(currentSettings, msg.settings);
            syncDmAttachmentComposerUi();
            window.__FG_DEBUG__ = currentSettings.debugLogs === true;
            try { if (window.wrappedJSObject) window.wrappedJSObject.__FG_DEBUG__ = window.__FG_DEBUG__; } catch (_) {}
            if (msg.settings.unblurMode) {
                currentSettings.unblurMode = msg.settings.unblurMode;
            }
            if (currentSettings.storySearchEnabled === false) {
                const existing = document.getElementById('fg-story-search-card');
                if (existing) {
                    existing.remove();
                    storySearchCardEl = null;
                }
                const noRes = document.getElementById('fg-no-viewer-results');
                if (noRes) noRes.remove();
                document.querySelectorAll('div[role="dialog"] [data-fg-viewer-hidden]').forEach(el => {
                    el.style.display = '';
                    delete el.dataset.fgViewerHidden;
                });
            }
            if (currentSettings.customBioFontsEnabled === false) {
                if (bioToolbarEl) {
                    bioToolbarEl.remove();
                    bioToolbarEl = null;
                }
                const inlineBar = document.getElementById('fg-bio-inline-bar');
                if (inlineBar) inlineBar.remove();
                postToNative({ action: 'bioInputFocused', focused: false });
            }
            updateGuardrailsCSS();
            cleanStoriesTray();
            cleanNotesTray();
            syncGhostSettings();
            syncChatLockSettings(msg.settings);
            return;
        } else if (msg.action === 'followListCaptured') {
            handleFollowListBatch(msg);
            return;
        } else if (msg.action === 'followTrackerReset') {
            resetFollowTrackerRouteState(false);
            return;
        } else if (msg.action === 'followTrackerReload') {
            resetFollowTrackerRouteState(true);
            window.location.reload();
            return;
        } else if (msg.action === 'unlockChat') {
            handleUnlockChat(msg.threadId, msg.all);
            return;
        } else if (msg.action === 'lockChat') {
            handleLockChat(msg.threadId);
            return;
        } else if (msg.action === 'navigateSpa' && msg.path) {
            performNavClick(msg.path);
            return;
        } else if (msg.action === 'openProfileSpa') {
            performNavClick('profile');
            return;
        } else if (msg.action === 'triggerCreate') {
            const createBtn = document.querySelector('svg[aria-label="New post"]')?.closest('a, button, div[role="button"]') ||
                              document.querySelector('a[href*="/create/"]') ||
                              document.querySelector('svg[aria-label="Create"]')?.closest('a, button, div[role="button"]') ||
                              document.querySelector('svg[aria-label="New Post"]')?.closest('a, button, div[role="button"]');
            if (createBtn) createBtn.click();
            return;
        } else if (msg.action === 'requestReelDownload') {
            downloadActiveReel();
            return;
        }
    }

    const DM_EXTENDED_FILE_ACCEPT =
        '.docx,.json,.csv,.md,.html,.htm,.pdf,.pptx,.xlsx,.avi,.mov,.mp4,.ogg,.ogv,.wmv,.webm,' +
        '.mp3,.wav,.oga,.odt,.ods,.odp,.gif,.bin,.cff,.otf,.ttf,.sfd,.woff,.woff2,' +
        '.epub,.pdb,.snb,.lrf,.mobi,.fb2,.azw3,.cpp,.c,.test,.sql,.txt,' +
        'image/*,video/*,audio/*,application/*,text/*,*/*';

    function isDmThreadPath(path) {
        const p = (path || window.location.pathname || '').toLowerCase();
        if (p.startsWith('/direct/t/') || p.startsWith('/direct/threads/')) return true;

        // Instagram's split-view DM UI keeps an open conversation at
        // /direct/inbox/ instead of navigating to /direct/t/<thread-id>/.
        // The active conversation may expose media semantics without wrapping
        // every message in an article, especially for voice players and modals.
        const normalizedPath = p.replace(/\/+$/, '') || '/';
        if (normalizedPath !== '/direct/inbox') return false;
        if (document.querySelector('[aria-roledescription="message"], [role="article"]')) return true;

        const hasVoiceMessage = Array.from(document.querySelectorAll('[role="button"][aria-labelledby]'))
            .some((button) => /\bvoice message\b/i.test(button.textContent || '') &&
                !!button.querySelector('svg[aria-label*="Waveform"], [role="slider"][aria-label="Audio progress bar"]'));
        if (hasVoiceMessage) return true;

        return Array.from(document.querySelectorAll('[role="dialog"][aria-modal="true"] img'))
            .some((img) => !!findExpandedDmImageDialog(img));
    }

    function createPaperclipSvg() {
        const svgNs = 'http://www.w3.org/2000/svg';
        const svg = document.createElementNS(svgNs, 'svg');
        svg.setAttribute('viewBox', '0 0 24 24');
        svg.setAttribute('fill', 'none');
        svg.setAttribute('stroke', 'currentColor');
        svg.setAttribute('stroke-width', '2');
        svg.setAttribute('stroke-linecap', 'round');
        svg.setAttribute('stroke-linejoin', 'round');
        svg.style.cssText = 'display:block!important;width:20px!important;height:20px!important;flex:none!important;';
        const p = document.createElementNS(svgNs, 'path');
        p.setAttribute('d', 'M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48');
        svg.appendChild(p);
        return svg;
    }

    function patchDmFileInputElement(input) {
        if (!input || input.tagName !== 'INPUT' || input.type !== 'file') return;
        if (input.id !== 'fg-dm-hidden-file-input') return;
        if (currentSettings.dmExtendedFileUploadEnabled !== false &&
            (window.location.pathname || '').toLowerCase().startsWith('/direct')) {
            // Pass "*/*" on the bridge input so GeckoView always routes it directly to SAF ACTION_OPEN_DOCUMENT("*/*").
            if (input.getAttribute('accept') !== '*/*') {
                input.setAttribute('accept', '*/*');
            }
            input.dataset.fgDmExtendedAccept = '1';
        }
    }

    function cleanupDmAttachmentComposerUi() {
        const existingBtn = document.getElementById('fg-dm-attach-btn');
        if (existingBtn) existingBtn.remove();
        document.querySelectorAll('[data-fg-dm-file-dl]').forEach((el) => el.remove());
        document.querySelectorAll('[data-fg-dm-dl-bound]').forEach((el) => {
            delete el.dataset.fgDmDlBound;
        });
        document.querySelectorAll('[data-fg-dm-voice-bound]').forEach((el) => {
            delete el.dataset.fgDmVoiceBound;
        });
        document.querySelectorAll('[data-fg-dm-composer]').forEach((el) => {
            delete el.dataset.fgDmComposer;
        });
        if (currentSettings.dmExtendedFileUploadEnabled === false) {
            document.querySelectorAll('input[type="file"][data-fg-dm-extended-accept="1"]').forEach((input) => {
                const orig = input.dataset.fgOrigAccept || '';
                if (orig) input.setAttribute('accept', orig);
                else input.removeAttribute('accept');
                delete input.dataset.fgDmExtendedAccept;
            });
        }
    }

    const DM_DOWNLOADABLE_EXT_RE = /\.(docx?|json|csv|md|html?|pdf|pptx?|xlsx?|avi|mov|mp4|og[gva]|wmv|webm|weba|mp3|wav|m4a|aac|opus|flac|odt|ods|odp|gif|bin|cff|otf|ttf|sfd|woff2?|epub|pdb|snb|lrf|mobi|fb2|azw3|cpp|c|test|sql|txt|zip)(?:[?#].*)?$/i;

    const DM_MIME_TO_EXT = {
        'image/gif': 'gif',
        'image/png': 'png',
        'image/webp': 'webp',
        'image/jpeg': 'jpg',
        'image/jpg': 'jpg',
        'video/mp4': 'mp4',
        'video/webm': 'webm',
        'video/quicktime': 'mov',
        'audio/mp4': 'm4a',
        'audio/x-m4a': 'm4a',
        'audio/aac': 'aac',
        'audio/mpeg': 'mp3',
        'audio/ogg': 'ogg',
        'audio/opus': 'opus',
        'audio/wav': 'wav',
        'audio/webm': 'weba',
        'audio/flac': 'flac'
    };

    function applyMimeExtensionIfMissing(filename, mimeType) {
        const cleanMime = (mimeType || '').toLowerCase().split(';')[0].trim();
        const ext = DM_MIME_TO_EXT[cleanMime];
        if (!ext) return filename;
        if (!filename || filename === 'focusgram_dm_file') {
            return 'focusgram_dm_' + (Date.now() % 100000) + '.' + ext;
        }
        if (!/\.[a-z0-9]{1,8}$/i.test(filename)) {
            return filename + '.' + ext;
        }
        // DM media can be served in a different container than its visual label
        // (for example, looping GIFs are commonly MP4 videos). Keep the bytes and
        // saved extension aligned with the actual response MIME type.
        if (cleanMime.startsWith('image/') || cleanMime.startsWith('video/') || cleanMime.startsWith('audio/')) {
            const currentExt = filename.match(/\.([a-z0-9]{1,8})$/i)?.[1]?.toLowerCase();
            if (currentExt !== ext) {
                return filename.replace(/\.[a-z0-9]{1,8}$/i, '.' + ext);
            }
        }
        return filename;
    }

    function createDmDownloadSvg() {
        const svgNs = 'http://www.w3.org/2000/svg';
        const svg = document.createElementNS(svgNs, 'svg');
        svg.setAttribute('viewBox', '0 0 24 24');
        svg.setAttribute('fill', 'none');
        svg.setAttribute('stroke', 'currentColor');
        svg.setAttribute('stroke-width', '2.2');
        svg.setAttribute('stroke-linecap', 'round');
        svg.setAttribute('stroke-linejoin', 'round');
        svg.style.cssText = 'width:16px!important;height:16px!important;display:block!important;pointer-events:none!important;';
        const p1 = document.createElementNS(svgNs, 'path');
        p1.setAttribute('d', 'M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4');
        const p2 = document.createElementNS(svgNs, 'polyline');
        p2.setAttribute('points', '7 10 12 15 17 10');
        const p3 = document.createElementNS(svgNs, 'line');
        p3.setAttribute('x1', '12');
        p3.setAttribute('y1', '15');
        p3.setAttribute('x2', '12');
        p3.setAttribute('y2', '3');
        svg.appendChild(p1);
        svg.appendChild(p2);
        svg.appendChild(p3);
        return svg;
    }

    function sendDmDownloadToNative(url, filename) {
        try {
            if (/^https?:/i.test(url || '')) {
                // Let Android download remote media from its URL instead of
                // copying the media bytes into a WebExtension message.
                window.location.assign(
                    'focusgram-download://dm?url=' + encodeURIComponent(url) +
                    '&filename=' + encodeURIComponent(filename || '')
                );
                return true;
            }
            if (typeof browser !== 'undefined' && browser.runtime &&
                (browser.runtime.sendNativeMessage || browser.runtime.sendMessage)) {
                postToNative({
                    action: 'downloadMedia',
                    url: url || '',
                    filename: filename || ''
                });
                return true;
            }
        } catch (_) {}
        return false;
    }

    async function fetchDmBlobWithFallback(rawUrl) {
        try {
            const resp = await fetch(rawUrl, { credentials: 'include' });
            if (resp && resp.ok) return resp;
        } catch (_) {}
        // Signed Instagram CDN URLs sometimes reject credentialed CORS requests while allowing omit.
        if (/^https?:/i.test(rawUrl)) {
            try {
                const respAnon = await fetch(rawUrl, { credentials: 'omit' });
                if (respAnon && respAnon.ok) return respAnon;
            } catch (_) {}
        }
        return null;
    }

    async function downloadDmAttachment(rawUrl, suggestedName) {
        if (!rawUrl) {
            postToNative({ action: 'downloadMedia', url: '', error: 'Could not extract media URL' });
            return;
        }
        let filename = (suggestedName || '').trim();
        if (!filename) {
            try {
                const seg = (new URL(rawUrl, window.location.origin).pathname.split('/').pop() || '').trim();
                if (seg && seg.includes('.')) filename = decodeURIComponent(seg);
            } catch (_) {}
        }
        if (!filename) filename = 'focusgram_dm_file';

        postToNative({ action: 'downloadStarted', filename: filename });

        // Handle data: URIs immediately
        if (rawUrl.startsWith('data:')) {
            sendDmDownloadToNative(rawUrl, filename);
            return;
        }

        if (/^https?:/i.test(rawUrl)) {
            sendDmDownloadToNative(rawUrl, filename);
            return;
        }

        // Gecko-owned blob/data URLs cannot be opened by Android DownloadManager.
        // Keep the native-message route for small in-memory media only; avoid
        // silently sending oversized base64 payloads through WebExtension IPC.
        try {
            const resp = await fetchDmBlobWithFallback(rawUrl);
            if (resp && resp.ok) {
                const blob = await resp.blob();
                if (blob && blob.size > 0 && blob.size <= 512 * 1024) {
                    const mimeType = blob.type || resp.headers.get('content-type');
                    filename = applyMimeExtensionIfMissing(filename, mimeType);
                    const dataUrl = await new Promise((resolve, reject) => {
                        const reader = new FileReader();
                        reader.onload = () => resolve(reader.result);
                        reader.onerror = () => reject(new Error('FileReader failed'));
                        reader.readAsDataURL(blob);
                    });
                    if (typeof dataUrl === 'string' && sendDmDownloadToNative(dataUrl, filename)) return;
                }
            }
        } catch (_) {}
        postToNative({
            action: 'downloadMedia',
            url: '',
            error: 'Could not download this DM media'
        });
    }

    const DM_SIZE_EXT_BADGE_RE = /\b\d+(?:\.\d+)?\s*(?:bytes?|B|KB|MB|GB)\s*[·•|-]\s*([a-z0-9]{1,8})\b/i;

    function getDmBubbleTextForLink(el) {
        const directText = (el.textContent || '').trim();
        let bestCardText = '';
        let cur = el.parentElement;
        for (let depth = 0; cur && depth < 6; depth++) {
            if (cur === document.body || cur.tagName === 'MAIN') break;
            const t = (cur.textContent || '').trim();
            if (t && t.length <= 600) {
                bestCardText = t;
                if (DM_SIZE_EXT_BADGE_RE.test(t) || cur.getAttribute('role') === 'row' || cur.getAttribute('role') === 'listitem') {
                    break;
                }
            }
            cur = cur.parentElement;
        }
        return (directText + '\n' + bestCardText).trim();
    }

    function resolveHighestSrcsetUrl(img) {
        if (!img) return '';
        try {
            const srcset = img.getAttribute('srcset') || img.srcset || '';
            if (srcset) {
                let bestUrl = '';
                let bestScore = -1;
                const parts = srcset.split(',');
                for (let i = 0; i < parts.length; i++) {
                    const tokens = parts[i].trim().split(/\s+/);
                    const candidate = tokens[0];
                    if (!candidate) continue;
                    const desc = tokens[1] || '';
                    const num = parseFloat(desc) || 1;
                    if (num >= bestScore) {
                        bestScore = num;
                        bestUrl = candidate;
                    }
                }
                if (bestUrl) return bestUrl;
            }
        } catch (_) {}
        return img.currentSrc || img.getAttribute('src') || '';
    }

    function findMediaUrlInObject(obj, kind, depth) {
        if (!obj || typeof obj !== 'object' || depth > 4) return '';
        try {
            if (kind === 'audio') {
                if (typeof obj.audio_src === 'string' && obj.audio_src.startsWith('http')) return obj.audio_src;
                if (typeof obj.audio_url === 'string' && obj.audio_url.startsWith('http')) return obj.audio_url;
                if (obj.audio && typeof obj.audio.audio_src === 'string' && obj.audio.audio_src.startsWith('http')) return obj.audio.audio_src;
                if (obj.voice_media && obj.voice_media.media && obj.voice_media.media.audio && typeof obj.voice_media.media.audio.audio_src === 'string') {
                    return obj.voice_media.media.audio.audio_src;
                }
                if (typeof obj.playable_url === 'string' && obj.playable_url.startsWith('http') &&
                    /audio|\.m4a|\.aac|\.mp3|\.ogg|\.wav|\.weba/i.test(obj.playable_url)) {
                    return obj.playable_url;
                }
            } else if (kind === 'video') {
                if (Array.isArray(obj.video_versions) && obj.video_versions[0] && obj.video_versions[0].url) return obj.video_versions[0].url;
                if (typeof obj.video_url === 'string' && obj.video_url.startsWith('http')) return obj.video_url;
                if (typeof obj.playable_url_quality_hd === 'string' && obj.playable_url_quality_hd.startsWith('http')) return obj.playable_url_quality_hd;
                if (typeof obj.playable_url === 'string' && obj.playable_url.startsWith('http')) return obj.playable_url;
            } else if (kind === 'image') {
                if (obj.image_versions2 && Array.isArray(obj.image_versions2.candidates) && obj.image_versions2.candidates[0] && obj.image_versions2.candidates[0].url) {
                    return obj.image_versions2.candidates[0].url;
                }
                if (typeof obj.display_url === 'string' && obj.display_url.startsWith('http')) return obj.display_url;
            }
            if (typeof obj.fallback_src === 'string' && obj.fallback_src.startsWith('http')) return obj.fallback_src;
            if (typeof obj.src === 'string' && obj.src.startsWith('http')) {
                if (kind === 'audio' && /audio|\.m4a|\.aac|\.mp3|\.ogg|\.wav|\.weba|\.mp4/i.test(obj.src)) return obj.src;
                if (kind !== 'audio') return obj.src;
            }

            const keys = Array.isArray(obj) ? null : ['media', 'item', 'attachment', 'attachments', 'xma', 'audio', 'voice_media', 'message', 'data', 'props', 'children'];
            const iter = keys || Object.keys(obj).slice(0, 8);
            for (let i = 0; i < iter.length; i++) {
                const k = iter[i];
                const child = obj[k];
                if (child && typeof child === 'object') {
                    const hit = findMediaUrlInObject(child, kind, depth + 1);
                    if (hit) return hit;
                }
            }
        } catch (_) {}
        return '';
    }

    function extractDmMediaUrlFromFiber(el, kind) {
        if (!el) return '';
        let cur = el.wrappedJSObject || el;
        for (let up = 0; cur && up < 8; up++, cur = cur.parentElement) {
            try {
                const keys = Object.keys(cur);
                let fiber = null;
                for (let k = 0; k < keys.length; k++) {
                    if (keys[k].startsWith('__reactProps$')) {
                        const hit = findMediaUrlInObject(cur[keys[k]], kind, 0);
                        if (hit) return hit;
                    } else if (!fiber && keys[k].startsWith('__reactFiber$')) {
                        fiber = cur[keys[k]];
                    }
                }
                for (let step = 0; fiber && step < 12; step++, fiber = fiber.return) {
                    const hit = findMediaUrlInObject(fiber.memoizedProps, kind, 0) ||
                        findMediaUrlInObject(fiber.memoizedState, kind, 0);
                    if (hit) return hit;
                }
            } catch (_) {}
            if (cur.matches && cur.matches('[aria-roledescription="message"], [role="article"], [role="row"], [role="listitem"]')) break;
        }
        return '';
    }

    function resolveDmElementMediaUrl(el, kind) {
        if (!el) return '';
        if (el.tagName === 'A') {
            return el.href || el.getAttribute('href') || '';
        }
        if (el.tagName === 'IMG') {
            const fiberImg = extractDmMediaUrlFromFiber(el, 'image');
            const domImg = resolveHighestSrcsetUrl(el);
            if (domImg && !domImg.startsWith('blob:')) return domImg;
            return fiberImg || domImg;
        }
        if (el.tagName === 'VIDEO') {
            const sourceEl = el.querySelector('source');
            const domVid = el.currentSrc || el.getAttribute('src') || (sourceEl && (sourceEl.src || sourceEl.getAttribute('src'))) || '';
            if (domVid && !domVid.startsWith('blob:')) return domVid;
            const fiberVid = extractDmMediaUrlFromFiber(el, 'video');
            return fiberVid || domVid;
        }
        const message = findDmMessageContainer(el) || el;
        const audioEl = (el.tagName === 'AUDIO') ? el : message.querySelector('audio');
        if (audioEl) {
            const sourceEl = audioEl.querySelector('source');
            const domAudio = audioEl.currentSrc || audioEl.getAttribute('src') || (sourceEl && (sourceEl.src || sourceEl.getAttribute('src'))) || '';
            if (domAudio && !domAudio.startsWith('blob:')) return domAudio;
            const fiberAudio = extractDmMediaUrlFromFiber(el, 'audio');
            if (fiberAudio) return fiberAudio;
            if (domAudio) return domAudio;
        }
        const fiberAudio = extractDmMediaUrlFromFiber(el, 'audio');
        if (fiberAudio) return fiberAudio;
        const activeAudios = document.querySelectorAll('audio');
        for (let i = 0; i < activeAudios.length; i++) {
            const a = activeAudios[i];
            if (!a.paused && (a.currentSrc || a.src)) return a.currentSrc || a.src;
        }
        return '';
    }

    function inferDmAttachmentFilename(el, url, mediaKind) {
        const dlAttr = (el.getAttribute && el.getAttribute('download')) || '';
        if (dlAttr && dlAttr.includes('.')) return dlAttr.trim();
        if (el.tagName === 'A') {
            const combinedText = getDmBubbleTextForLink(el);
            const textMatch = combinedText.match(/([^\s/\\]+\.[a-z0-9]{1,8})\b/i);
            if (textMatch && DM_DOWNLOADABLE_EXT_RE.test(textMatch[1])) {
                return textMatch[1];
            }
            const badgeMatch = combinedText.match(DM_SIZE_EXT_BADGE_RE);
            if (badgeMatch && badgeMatch[1]) {
                const firstLine = combinedText.split('\n')[0].replace(/\.{3,}$/, '').replace(/[^a-zA-Z0-9._ -]/g, '_').trim().slice(0, 72);
                return (firstLine || 'focusgram_dm_file') + '.' + badgeMatch[1].toLowerCase();
            }
        }
        const lowerUrl = (url || '').toLowerCase();
        if (mediaKind === 'audio' || el.tagName === 'AUDIO') {
            if (lowerUrl.includes('.aac')) return 'dm_voice_' + (Date.now() % 100000) + '.aac';
            if (lowerUrl.includes('.mp3')) return 'dm_voice_' + (Date.now() % 100000) + '.mp3';
            if (lowerUrl.includes('.ogg') || lowerUrl.includes('.oga')) return 'dm_voice_' + (Date.now() % 100000) + '.ogg';
            if (lowerUrl.includes('.wav')) return 'dm_voice_' + (Date.now() % 100000) + '.wav';
            if (lowerUrl.includes('.webm') || lowerUrl.includes('.weba')) return 'dm_voice_' + (Date.now() % 100000) + '.weba';
            return 'dm_voice_' + (Date.now() % 100000) + '.m4a';
        }
        if (el.tagName === 'VIDEO' || mediaKind === 'video') {
            // Looping GIF-like DM clips are MP4 containers; save the original
            // format rather than labeling MP4 bytes as an image/gif.
            return 'Focusgram_dm_video_' + (Date.now() % 100000) + '.mp4';
        }
        if (mediaKind === 'gif' || lowerUrl.includes('.gif') || lowerUrl.includes('giphy')) {
            return 'dm_gif_' + (Date.now() % 100000) + '.gif';
        }
        if (mediaKind === 'image' || el.tagName === 'IMG') {
            if (lowerUrl.includes('.png')) return 'Focusgram_dm_image_' + (Date.now() % 100000) + '.png';
            if (lowerUrl.includes('.webp')) return 'Focusgram_dm_image_' + (Date.now() % 100000) + '.webp';
            return 'Focusgram_dm_image_' + (Date.now() % 100000) + '.jpg';
        }
        try {
            const u = new URL(url, window.location.origin);
            const seg = (u.pathname.split('/').pop() || '').trim();
            if (seg && seg.includes('.')) return decodeURIComponent(seg);
        } catch (_) {}
        return 'focusgram_dm_file';
    }

    function markDmFileCardWrapper(el) {
        try {
            let cur = el.parentElement;
            for (let depth = 0; cur && depth < 6; depth++) {
                if (cur === document.body || cur.tagName === 'MAIN' || cur.matches('[aria-roledescription="message"], [role="article"], [role="row"], [role="listitem"]')) {
                    break;
                }
                const txt = (cur.textContent || '').trim();
                if (txt.length > 0 && txt.length < 500) {
                    cur.dataset.fgDmFileCard = '1';
                }
                cur = cur.parentElement;
            }
        } catch (_) {}
    }

    function findDmMessageContainer(el) {
        if (!el || typeof el.closest !== 'function') return null;
        const message = el.closest('[aria-roledescription="message"], [role="article"], [role="row"], [role="listitem"]');
        if (message) return message;
        const labelledVoice = el.closest('[role="button"][aria-labelledby]');
        return labelledVoice && /\b(?:voice|audio) message\b/i.test(labelledVoice.textContent || '')
            ? labelledVoice
            : null;
    }

    function findExpandedDmImageDialog(img) {
        const dialog = img && img.closest('[role="dialog"][aria-modal="true"]');
        if (!dialog || dialog.querySelectorAll('img').length !== 1) return null;
        const rect = img.getBoundingClientRect();
        if (rect.width < 160 || rect.height < 160) return null;
        const src = img.currentSrc || img.getAttribute('src') || '';
        try {
            const host = new URL(src, window.location.origin).hostname.toLowerCase();
            if (!host.endsWith('.fbcdn.net') && !host.endsWith('.cdninstagram.com')) return null;
        } catch (_) {
            return null;
        }
        return dialog;
    }

    function isDmVisualImage(img) {
        if (!img || img.tagName !== 'IMG') return false;
        const message = findDmMessageContainer(img);
        const expandedDialog = findExpandedDmImageDialog(img);
        if (!message && !expandedDialog) return false;
        if (img.closest('[data-fg-dm-composer], nav, header, [data-testid="user-avatar"]')) return false;
        if (img.closest('[role="dialog"]') && !expandedDialog) return false;
        const rect = img.getBoundingClientRect();
        if (rect.width < 56 || rect.height < 56) return false;
        const alt = (img.getAttribute('alt') || '').toLowerCase();
        if (/profile picture|profile photo|'s profile|avatar|emoji/i.test(alt)) return false;
        const anchor = img.closest('a[href]');
        if (anchor) {
            const href = (anchor.getAttribute('href') || '').trim();
            if (/^\/[a-z0-9._]+\/?$/i.test(href)) return false;
        }
        const src = (img.currentSrc || img.getAttribute('src') || '').toLowerCase();
        if (!src || src.startsWith('data:image/svg+xml') || src.includes('/rsrc.php')) return false;
        return true;
    }

    function isDmVoiceMessageControl(btn) {
        if (!btn) return false;
        if (btn.closest('[data-fg-dm-composer], [role="dialog"], nav, header, [data-fg-dm-file-dl]')) return false;
        const message = findDmMessageContainer(btn);
        if (!message) return false;
        const aria = (btn.getAttribute('aria-label') || '').toLowerCase();
        const svgAria = (btn.querySelector('svg[aria-label]')?.getAttribute('aria-label') || '').toLowerCase();
        const label = aria || svgAria;
        const messageText = (message.textContent || '').trim();
        const hasWaveform = Array.from(message.querySelectorAll('svg[aria-label]'))
            .some((svg) => /waveform.*audio|audio.*waveform/i.test(svg.getAttribute('aria-label') || ''));
        const hasAudioProgress = !!message.querySelector('[role="slider"][aria-label="Audio progress bar"]');
        const voiceMarker = /\b(?:voice|audio) message\b/i.test(messageText) || hasWaveform || hasAudioProgress;
        if (!voiceMarker || (!/play|pause|voice|audio/i.test(label) && !hasAudioProgress)) return false;
        if (message.querySelector('video')) return false;
        const imgs = message.querySelectorAll('img');
        for (let i = 0; i < imgs.length; i++) {
            if (isDmVisualImage(imgs[i])) return false;
        }
        return !!message.querySelector('audio') || voiceMarker;
    }

    function createAndAttachDmDownloadBtn(el, mediaKind, overlayMode, resolveFn) {
        const host = el.parentElement;
        if (!host) return;
        if (overlayMode) {
            if (host.querySelector('[data-fg-dm-file-dl="1"]')) return;
            const cs = window.getComputedStyle(host);
            if (!cs || cs.position === 'static') {
                host.style.position = 'relative';
            }
        }
        el.dataset.fgDmDlBound = '1';
        const dlBtn = document.createElement('button');
        dlBtn.type = 'button';
        dlBtn.dataset.fgDmFileDl = '1';
        dlBtn.style.cssText = overlayMode
            ? 'display:inline-flex!important;align-items:center!important;justify-content:center!important;width:30px!important;height:30px!important;min-width:30px!important;padding:0!important;border:1px solid rgba(255,255,255,.32)!important;border-radius:50%!important;background:rgba(16,16,20,.82)!important;color:#fff!important;position:absolute!important;bottom:8px!important;right:8px!important;z-index:999!important;pointer-events:auto!important;backdrop-filter:blur(6px)!important;box-shadow:0 2px 6px rgba(0,0,0,.45)!important;'
            : 'display:inline-flex!important;align-items:center!important;justify-content:center!important;width:30px!important;height:30px!important;min-width:30px!important;margin:4px!important;padding:0!important;border:1px solid rgba(255,255,255,.25)!important;border-radius:50%!important;background:rgba(20,20,24,.85)!important;color:#fff!important;position:relative!important;z-index:999!important;pointer-events:auto!important;flex-shrink:0!important;';
        dlBtn.setAttribute('aria-label', 'Download DM ' + mediaKind);
        dlBtn.setAttribute('title', 'Download ' + mediaKind);
        dlBtn.appendChild(createDmDownloadSvg());

        const stopEvent = (e) => {
            try {
                e.preventDefault();
                e.stopPropagation();
                e.stopImmediatePropagation();
            } catch (_) {}
        };
        dlBtn.addEventListener('pointerdown', (e) => e.stopPropagation(), true);
        dlBtn.addEventListener('touchstart', (e) => e.stopPropagation(), true);
        dlBtn.addEventListener('click', (e) => {
            stopEvent(e);
            const resolved = resolveFn();
            downloadDmAttachment(resolved.url, resolved.filename);
        }, true);

        if (overlayMode) {
            host.appendChild(dlBtn);
        } else {
            host.insertBefore(dlBtn, el.nextSibling);
        }
    }

    function enhanceDmFileAttachments() {
        if (!isDmThreadPath()) return;
        if (document.documentElement) {
            document.documentElement.dataset.fgDmDlActive = '1';
        }
        const container = document.querySelector('main') || document.body;
        if (!container) return;

        // 1. Extra file links (PDF, DOCX, ZIP, audio files, etc.)
        const linkCandidates = container.querySelectorAll('a[href]');
        for (let i = 0; i < linkCandidates.length; i++) {
            const el = linkCandidates[i];
            if (el.dataset.fgDmDlBound === '1') continue;
            if (el.closest('[data-fg-dm-composer], [role="dialog"], nav')) continue;

            const url = el.getAttribute('href') || '';
            const normalizedUrl = url.trim().toLowerCase();
            if (!normalizedUrl || normalizedUrl.startsWith('#') || /^(?:javascript|data|vbscript):/.test(normalizedUrl)) continue;
            const lower = url.toLowerCase();
            if (lower.includes('/direct/') || lower.includes('/reel/') || lower.includes('/p/')) continue;
            const combinedText = getDmBubbleTextForLink(el);
            const hasFileSizeBadge = DM_SIZE_EXT_BADGE_RE.test(combinedText);
            const isExplicitFileLink =
                el.hasAttribute('download') ||
                lower.includes('fbsbx.com') ||
                lower.includes('lookaside') ||
                lower.startsWith('blob:') ||
                hasFileSizeBadge ||
                DM_DOWNLOADABLE_EXT_RE.test(lower) ||
                DM_DOWNLOADABLE_EXT_RE.test(combinedText);
            if (!isExplicitFileLink) continue;

            markDmFileCardWrapper(el);
            createAndAttachDmDownloadBtn(el, 'file', false, () => {
                const freshUrl = el.href || el.getAttribute('href') || url;
                return { url: freshUrl, filename: inferDmAttachmentFilename(el, freshUrl, 'file') };
            });
        }

        // 2. DM videos and looping MP4 GIFs
        const videoCandidates = document.querySelectorAll('[aria-roledescription="message"] video, [role="article"] video, [role="row"] video, [role="listitem"] video');
        for (let i = 0; i < videoCandidates.length; i++) {
            const video = videoCandidates[i];
            if (video.dataset.fgDmDlBound === '1') continue;
            if (video.closest('[data-fg-dm-composer], [role="dialog"], nav')) continue;
            const message = findDmMessageContainer(video);
            if (!message) continue;
            const rect = video.getBoundingClientRect();
            if (rect.width < 40 || rect.height < 40) continue;

            const url = resolveDmElementMediaUrl(video, 'video');
            if (!url) continue;
            const videoAriaLabel = (video.getAttribute('aria-label') || '').trim().toLowerCase();
            const videoLabel = [
                videoAriaLabel,
                video.closest('[role="button"]')?.getAttribute('aria-label') || '',
                message.textContent || ''
            ].join(' ').toLowerCase();
            const isGifVideo = !!(video.loop && !video.controls &&
                (video.muted || videoAriaLabel === 'gif' || /\bgif\b/.test(videoLabel)));
            const kind = isGifVideo ? 'gif' : 'video';
            createAndAttachDmDownloadBtn(video, kind, true, () => {
                const freshUrl = resolveDmElementMediaUrl(video, 'video') || url;
                return { url: freshUrl, filename: inferDmAttachmentFilename(video, freshUrl, kind) };
            });
        }

        // 3. DM images and GIFs
        const imgCandidates = document.querySelectorAll('[aria-roledescription="message"] img, [role="article"] img, [role="row"] img, [role="listitem"] img, [role="dialog"][aria-modal="true"] img');
        for (let i = 0; i < imgCandidates.length; i++) {
            const img = imgCandidates[i];
            if (img.dataset.fgDmDlBound === '1') continue;
            if (!isDmVisualImage(img)) continue;
            const message = findDmMessageContainer(img);
            if (message && message.querySelector('video')) {
                const vidRect = message.querySelector('video').getBoundingClientRect();
                const imgRect = img.getBoundingClientRect();
                if (Math.abs(vidRect.width - imgRect.width) < 16 && Math.abs(vidRect.height - imgRect.height) < 16) {
                    continue;
                }
            }
            const url = resolveDmElementMediaUrl(img, 'image');
            if (!url) continue;
            const alt = (img.getAttribute('alt') || '').toLowerCase();
            const isGif = /\.gif(?:[?#]|$)/i.test(url) || url.toLowerCase().includes('giphy') || alt.includes('gif');
            const kind = isGif ? 'gif' : 'image';
            createAndAttachDmDownloadBtn(img, kind, true, () => {
                const freshUrl = resolveDmElementMediaUrl(img, 'image') || url;
                return { url: freshUrl, filename: inferDmAttachmentFilename(img, freshUrl, kind) };
            });
        }

        // 4. DM voice messages (<audio> tags or voice player controls)
        const audioCandidates = document.querySelectorAll('[aria-roledescription="message"] audio, [role="article"] audio, [role="row"] audio, [role="listitem"] audio');
        for (let i = 0; i < audioCandidates.length; i++) {
            const audio = audioCandidates[i];
            if (audio.dataset.fgDmDlBound === '1') continue;
            if (audio.closest('[data-fg-dm-composer], [role="dialog"], nav')) continue;
            const message = findDmMessageContainer(audio);
            if (!message || message.dataset.fgDmVoiceBound === '1') continue;

            const rect = audio.getBoundingClientRect();
            const anchorTarget = (rect.width >= 20 && rect.height >= 20)
                ? audio
                : (message.querySelector('[role="button"], button') || audio);
            const url = resolveDmElementMediaUrl(audio, 'audio');
            if (!url && anchorTarget === audio) continue;

            message.dataset.fgDmVoiceBound = '1';
            audio.dataset.fgDmDlBound = '1';
            createAndAttachDmDownloadBtn(anchorTarget, 'voice message', false, () => {
                const freshUrl = resolveDmElementMediaUrl(audio, 'audio') || resolveDmElementMediaUrl(anchorTarget, 'audio') || url;
                return { url: freshUrl, filename: inferDmAttachmentFilename(audio, freshUrl, 'audio') };
            });
        }

        const voiceButtons = document.querySelectorAll('[aria-roledescription="message"] [role="button"], [role="article"] [role="button"], [role="row"] [role="button"], [role="listitem"] [role="button"], [aria-roledescription="message"] button, [role="article"] button, [role="row"] button, [role="listitem"] button, [role="button"][aria-labelledby], [role="button"][aria-labelledby] [role="button"]');
        for (let i = 0; i < voiceButtons.length; i++) {
            const btn = voiceButtons[i];
            if (btn.dataset.fgDmDlBound === '1') continue;
            const message = findDmMessageContainer(btn);
            if (!message || message.dataset.fgDmVoiceBound === '1' || message.querySelector('[data-fg-dm-file-dl="1"]')) continue;
            if (!isDmVoiceMessageControl(btn)) continue;

            message.dataset.fgDmVoiceBound = '1';
            createAndAttachDmDownloadBtn(btn, 'voice message', false, () => {
                const freshUrl = resolveDmElementMediaUrl(btn, 'audio');
                return { url: freshUrl, filename: inferDmAttachmentFilename(btn, freshUrl, 'audio') };
            });
        }

        // Also wrap non-anchor DM file cards (e.g. "11.1 MB · pdf") so long filenames wrap within viewport.
        const cardButtons = document.querySelectorAll('[aria-roledescription="message"] [role="button"], [role="article"] [role="button"], [role="row"] [role="button"], [role="listitem"] [role="button"]');
        for (let i = 0; i < cardButtons.length; i++) {
            const cardBtn = cardButtons[i];
            if (cardBtn.closest('[data-fg-dm-composer], [role="dialog"], nav')) continue;
            const txt = (cardBtn.textContent || '').trim();
            if (txt && (DM_SIZE_EXT_BADGE_RE.test(txt) || DM_DOWNLOADABLE_EXT_RE.test(txt))) {
                markDmFileCardWrapper(cardBtn);
            }
        }
    }

    function findDmComposerBar() {
        const inputs = document.querySelectorAll('main [role="textbox"], main textarea, [role="textbox"], textarea');
        for (let i = 0; i < inputs.length; i++) {
            const box = inputs[i];
            if (!box || box.closest('[role="dialog"], [aria-modal="true"]')) continue;
            const boxRect = box.getBoundingClientRect();
            if (boxRect.width < 40 || boxRect.height < 12) continue;

            let cur = box.parentElement;
            for (let depth = 0; cur && depth < 8; depth++) {
                if (cur === document.body || cur.tagName === 'MAIN') break;
                const r = cur.getBoundingClientRect();
                const hasControls = cur.querySelector('button, [role="button"], input[type="file"]');
                if (hasControls && r.width >= 180 && r.height >= 28 && r.height <= 190) {
                    return { composer: cur, textbox: box };
                }
                cur = cur.parentElement;
            }
        }
        return null;
    }

    function triggerDmExtendedFilePicker(composer) {
        // Trigger FocusGram's detached hidden file input in MAIN world so selected files
        // are injected into Instagram via synthetic DataTransfer drag-and-drop.
        try {
            document.dispatchEvent(new CustomEvent('focusgram:trigger-dm-file-picker'));
            if (document.getElementById('fg-dm-hidden-file-input')) {
                return;
            }
        } catch (_) {}

        const scope = (composer && composer.closest('form')) || composer;
        let fileInput = scope ? scope.querySelector('input[type="file"]') : null;
        if (!fileInput) {
            const candidates = document.querySelectorAll('main input[type="file"], input[type="file"]');
            for (let i = 0; i < candidates.length; i++) {
                const candidate = candidates[i];
                if (!candidate.closest('[role="dialog"]') && !candidate.closest('[data-pagelet*="story"]')) {
                    fileInput = candidate;
                    break;
                }
            }
        }

        if (fileInput) {
            patchDmFileInputElement(fileInput);
            fileInput.click();
        }
    }

    function dispatchDmFilesViaWrappedJsObject(rawFiles) {
        try {
            const rawWin = window.wrappedJSObject;
            if (!rawWin || !rawFiles || !rawFiles.length) return;
            console.warn('[FocusGram DM-CS] wrappedJSObject dispatcher invoked, files=' + rawFiles.length);
            if (typeof rawWin.__fgDispatchDmDropFiles === 'function') {
                rawWin.__fgDispatchDmDropFiles(rawFiles);
                return;
            }
            // CSP-immune fallback using GeckoView's Xray wrappedJSObject + cloneInto APIs.
            const rawDoc = document.wrappedJSObject || document;
            const fileArr = Array.from(rawFiles);
            const dt = new rawWin.DataTransfer();
            for (let i = 0; i < fileArr.length; i++) {
                try { dt.items.add(fileArr[i]); } catch (_) {}
            }
            const filesList = (dt.files && dt.files.length > 0) ? dt.files : cloneInto(fileArr, rawWin);

            const nodes = rawDoc.querySelectorAll('div, section, main');
            const matches = [];
            for (let i = 0; i < nodes.length; i++) {
                const el = nodes[i];
                if (!el || !el.closest) continue;
                if (el.closest('[role="textbox"], [contenteditable="true"]')) continue;
                const keys = Object.keys(el);
                let foundProps = null;
                let fiber = null;
                for (let k = 0; k < keys.length; k++) {
                    if (keys[k].startsWith('__reactProps$')) {
                        const p = el[keys[k]];
                        if (p && typeof p.onDrop === 'function') {
                            foundProps = p;
                            break;
                        }
                    } else if (keys[k].startsWith('__reactFiber$')) {
                        fiber = el[keys[k]];
                    }
                }
                if (!foundProps && fiber) {
                    let curFiber = fiber;
                    for (let step = 0; curFiber && step < 4; step++) {
                        const mp = curFiber.memoizedProps;
                        if (mp && typeof mp.onDrop === 'function') {
                            foundProps = mp;
                            break;
                        }
                        curFiber = curFiber.return;
                    }
                }
                if (foundProps) {
                    let depth = 0;
                    let c = el;
                    while (c && c.parentElement) { depth++; c = c.parentElement; }
                    matches.push({ el: el, props: foundProps, depth: depth });
                }
            }
            matches.sort(function(a, b) { return b.depth - a.depth; });
            console.warn('[FocusGram DM-CS] wrappedJSObject found ' + matches.length + ' onDrop candidate(s)');

            if (matches.length > 0 && typeof cloneInto === 'function' && typeof exportFunction === 'function') {
                const typesArr = cloneInto(['Files'], rawWin);
                const itemsArr = cloneInto(fileArr.map(function(f) {
                    return { kind: 'file', type: f.type || 'application/octet-stream' };
                }), rawWin);
                for (let idx = 0; idx < fileArr.length; idx++) {
                    (function(fileRef, itemProxy) {
                        itemProxy.getAsFile = exportFunction(function() { return fileRef; }, rawWin);
                    })(fileArr[idx], itemsArr[idx]);
                }
                const specDt = cloneInto({
                    dropEffect: 'copy',
                    effectAllowed: 'all',
                    types: typesArr
                }, rawWin);
                specDt.files = filesList;
                specDt.items = itemsArr;
                specDt.getData = exportFunction(function() { return ''; }, rawWin);
                specDt.setData = exportFunction(function() {}, rawWin);
                specDt.clearData = exportFunction(function() {}, rawWin);

                const targetInfo = matches[0];
                const makeSyn = function(typeName) {
                    const syn = cloneInto({
                        type: typeName,
                        bubbles: true,
                        cancelable: true,
                        defaultPrevented: false,
                        detail: 0,
                        button: 0,
                        buttons: 0
                    }, rawWin);
                    syn.target = targetInfo.el;
                    syn.currentTarget = targetInfo.el;
                    syn.dataTransfer = specDt;
                    syn.preventDefault = exportFunction(function() {}, rawWin);
                    syn.stopPropagation = exportFunction(function() {}, rawWin);
                    syn.persist = exportFunction(function() {}, rawWin);
                    syn.isDefaultPrevented = exportFunction(function() { return false; }, rawWin);
                    syn.isPropagationStopped = exportFunction(function() { return false; }, rawWin);
                    syn.getModifierState = exportFunction(function() { return false; }, rawWin);
                    return syn;
                };
                if (typeof targetInfo.props.onDragEnter === 'function') targetInfo.props.onDragEnter(makeSyn('dragenter'));
                if (typeof targetInfo.props.onDragOver === 'function') targetInfo.props.onDragOver(makeSyn('dragover'));
                targetInfo.props.onDrop(makeSyn('drop'));
                console.warn('[FocusGram DM-CS] wrappedJSObject invoked onDrop cleanly');
                return;
            }

            // Final DOM input fallback if no React onDrop candidate existed
            const igInput = rawDoc.querySelector('main input[type="file"]:not(#fg-dm-hidden-file-input), form input[type="file"]:not(#fg-dm-hidden-file-input), input[type="file"]:not(#fg-dm-hidden-file-input)');
            if (igInput && dt.files && dt.files.length > 0) {
                igInput.setAttribute('accept', '*/*');
                igInput.dataset.fgBypassNativeIntercept = '1';
                igInput.files = dt.files;
                igInput.dispatchEvent(new rawWin.Event('input', cloneInto({ bubbles: true }, rawWin)));
                igInput.dispatchEvent(new rawWin.Event('change', cloneInto({ bubbles: true }, rawWin)));
                setTimeout(function() {
                    try { delete igInput.dataset.fgBypassNativeIntercept; } catch (_) {}
                }, 350);
                console.warn('[FocusGram DM-CS] wrappedJSObject mirrored files to composer input[type="file"]');
            }
        } catch (err) {
            console.warn('[FocusGram DM-CS] wrappedJSObject drop threw:', err && err.message);
        }
    }

    function ensureExtensionDmHiddenInput() {
        let hiddenInput = document.getElementById('fg-dm-hidden-file-input');
        if (!hiddenInput) {
            hiddenInput = document.createElement('input');
            hiddenInput.id = 'fg-dm-hidden-file-input';
            hiddenInput.type = 'file';
            hiddenInput.multiple = true;
            hiddenInput.setAttribute('accept', '*/*');
            hiddenInput.style.cssText = 'position:fixed!important;left:0!important;top:0!important;width:1px!important;height:1px!important;opacity:0.01!important;pointer-events:none!important;z-index:-1!important;';
            const host = document.body || document.documentElement;
            if (host) host.appendChild(hiddenInput);
        } else if (hiddenInput.getAttribute('accept') !== '*/*') {
            hiddenInput.setAttribute('accept', '*/*');
        }
        if (hiddenInput.dataset.fgWrappedFallbackBound !== '1') {
            hiddenInput.dataset.fgWrappedFallbackBound = '1';
            // CSP-immune backup if neither dm_drop_bridge.js nor native_feel.js handled the selection.
            hiddenInput.addEventListener('change', function() {
                console.warn('[FocusGram DM-CS] hiddenInput change listener fired, handled=' + hiddenInput.dataset.fgHandledChange);
                setTimeout(function() {
                    if (hiddenInput.dataset.fgHandledChange === '1') return;
                    const rawInput = hiddenInput.wrappedJSObject || hiddenInput;
                    const files = rawInput.files ? Array.from(rawInput.files) : [];
                    hiddenInput.dataset.fgHandledChange = '1';
                    if (files.length > 0) {
                        dispatchDmFilesViaWrappedJsObject(files);
                    }
                    setTimeout(function() {
                        try { hiddenInput.value = ''; } catch (_) {}
                        try { delete hiddenInput.dataset.fgHandledChange; } catch (_) {}
                    }, 1500);
                }, 0);
            });
        }
        return hiddenInput;
    }

    function ensureDmDropBridgeInjected() {
        try {
            if (document.getElementById('fg-dm-drop-bridge-script')) return;
            if (typeof browser === 'undefined' || !browser.runtime || !browser.runtime.getURL) return;
            const script = document.createElement('script');
            script.id = 'fg-dm-drop-bridge-script';
            script.src = browser.runtime.getURL('dm_drop_bridge.js');
            script.async = false;
            script.onload = () => console.info('[FocusGram DM] file bridge loaded');
            script.onerror = () => console.warn('[FocusGram DM] file bridge failed to load');
            (document.head || document.documentElement).appendChild(script);
        } catch (error) {
            console.warn('[FocusGram DM] Could not inject file bridge:', error);
        }
    }

    function syncDmAttachmentComposerUi() {
        try {
            if (!isDmThreadPath()) {
                document.body?.classList.remove('focusgram-direct');
                cleanupDmAttachmentComposerUi();
                return;
            }

            document.body?.classList.add('focusgram-direct');

            enhanceDmFileAttachments();

            if (currentSettings.dmExtendedFileUploadEnabled === false) {
                const existingBtn = document.getElementById('fg-dm-attach-btn');
                if (existingBtn) existingBtn.remove();
                return;
            }

            ensureDmDropBridgeInjected();
            ensureExtensionDmHiddenInput();

            const found = findDmComposerBar();
            if (!found) return;
            const { composer, textbox } = found;
            composer.dataset.fgDmComposer = '1';

            const existingBtn = document.getElementById('fg-dm-attach-btn');
            if (existingBtn && composer.contains(existingBtn)) return;
            if (existingBtn) existingBtn.remove();

            // Use a native <label for="fg-dm-hidden-file-input"> so GeckoView opens the
            // system file picker reliably without relying on synthetic JS .click() activation.
            const btn = document.createElement('label');
            btn.id = 'fg-dm-attach-btn';
            btn.setAttribute('for', 'fg-dm-hidden-file-input');
            btn.setAttribute('role', 'button');
            btn.setAttribute('tabindex', '0');
            btn.dataset.fgDmAttachBtn = '1';
            btn.setAttribute('aria-label', 'Attach document or file');
            btn.setAttribute('title', 'Attach file (PDF, DOCX, audio, code, media & more)');
            btn.style.cssText = 'display:inline-flex!important;align-items:center!important;justify-content:center!important;position:relative!important;z-index:2147483647!important;width:36px!important;height:36px!important;min-width:36px!important;margin:0 4px!important;padding:0!important;border:0!important;border-radius:9999px!important;background:rgba(128,128,128,.18)!important;color:inherit!important;cursor:pointer!important;pointer-events:auto!important;flex-shrink:0!important;';
            btn.appendChild(createPaperclipSvg());

            const actionBtns = composer.querySelectorAll('button, [role="button"]');
            let anchorBtn = null;
            for (let i = 0; i < actionBtns.length; i++) {
                const candidate = actionBtns[i];
                if (!candidate.contains(textbox) && !textbox.contains(candidate)) {
                    anchorBtn = candidate;
                    break;
                }
            }

            if (anchorBtn && anchorBtn.parentElement) {
                anchorBtn.parentElement.insertBefore(btn, anchorBtn);
            } else {
                composer.appendChild(btn);
            }
        } catch (_) {}
    }

    let dmUiMutationTimer = null;
    try {
        const dmObserver = new MutationObserver(() => {
            if (!isDmThreadPath()) return;
            if (dmUiMutationTimer) return;
            dmUiMutationTimer = setTimeout(() => {
                dmUiMutationTimer = null;
                syncDmAttachmentComposerUi();
            }, 120);
        });
        const dmRoot = document.body || document.documentElement;
        if (dmRoot) dmObserver.observe(dmRoot, { childList: true, subtree: true });
    } catch (_) {}

    // Initialize DM controls immediately for the current route. Instagram may not
    // emit a useful DOM mutation after the content script attaches on SPA loads.
    syncDmAttachmentComposerUi();

    // Instagram can replace the composer without a useful mutation at the route
    // boundary. Keep this idempotent scan as a fallback for SPA transitions.
    setInterval(() => {
        if (isDmThreadPath()) syncDmAttachmentComposerUi();
    }, 750);


    // Listen for host postMessage events (e.g. from UserScriptManager)
    window.addEventListener('message', (event) => {
        if (!event || !event.data) return;
        if (event.data.source === 'FOCUSGRAM_HOST' && event.data.type === 'FOCUSGRAM_UPDATE') {
            const config = event.data.config || {};
            const ghost = event.data.ghost || {};
            Object.assign(currentSettings, {
                noAds: config.noAds !== undefined ? config.noAds : currentSettings.noAds,
                noStories: config.noStories !== undefined ? config.noStories : (config.hideStories !== undefined ? config.hideStories : currentSettings.noStories),
                noReels: config.noReels !== undefined ? config.noReels : (config.hideReels !== undefined ? config.hideReels : currentSettings.noReels),
                hideFeedPosts: config.hideFeedPosts !== undefined ? config.hideFeedPosts : currentSettings.hideFeedPosts,
                noAutoplay: config.noAutoplay !== undefined ? config.noAutoplay : currentSettings.noAutoplay,
                blurExplore: config.blurExplore !== undefined ? config.blurExplore : currentSettings.blurExplore,
                blurReels: config.blurReels !== undefined ? config.blurReels : currentSettings.blurReels,
                blurFeed: config.blurFeed !== undefined ? config.blurFeed : currentSettings.blurFeed,
                unblurMode: config.unblurMode || (config.tapToUnblur ? 'tap' : 'hold') || currentSettings.unblurMode,
                tapToUnblur: config.tapToUnblur !== undefined ? config.tapToUnblur : currentSettings.tapToUnblur,
                hideLikeCounts: config.hideLikeCounts !== undefined ? config.hideLikeCounts : currentSettings.hideLikeCounts,
                hideFollowerCounts: config.hideFollowerCounts !== undefined ? config.hideFollowerCounts : currentSettings.hideFollowerCounts,
                hideSuggestedPosts: config.hideSuggestedPosts !== undefined ? config.hideSuggestedPosts : currentSettings.hideSuggestedPosts,
                hideShopTab: config.hideShopTab !== undefined ? config.hideShopTab : currentSettings.hideShopTab,
                hideNotesTray: config.hideNotesTray !== undefined ? config.hideNotesTray : currentSettings.hideNotesTray,
                videoDownloadEnabled: config.videoDownloadEnabled !== undefined ? config.videoDownloadEnabled : currentSettings.videoDownloadEnabled,
                grayscale: config.grayscale !== undefined ? config.grayscale : currentSettings.grayscale,
                minimalMode: config.minimalMode !== undefined ? config.minimalMode : currentSettings.minimalMode,
                storySearchEnabled: config.storySearchEnabled !== undefined ? config.storySearchEnabled : currentSettings.storySearchEnabled,
                customBioFontsEnabled: config.customBioFontsEnabled !== undefined ? config.customBioFontsEnabled : currentSettings.customBioFontsEnabled,
                sanitizeLinks: config.sanitizeLinks !== undefined ? config.sanitizeLinks : currentSettings.sanitizeLinks,
                dmExtendedFileUploadEnabled: config.dmExtendedFileUploadEnabled !== undefined ? config.dmExtendedFileUploadEnabled : currentSettings.dmExtendedFileUploadEnabled,
                ghostModeEnabled: ghost.enabled !== undefined ? !!ghost.enabled : currentSettings.ghostModeEnabled,
                ghostHideStorySeen: ghost.hideStorySeen !== undefined ? !!ghost.hideStorySeen : (ghost.igStory !== undefined ? !!ghost.igStory : currentSettings.ghostHideStorySeen),
                ghostHideDirectSeen: ghost.hideDirectSeen !== undefined ? !!ghost.hideDirectSeen : (ghost.igSeen !== undefined ? !!ghost.igSeen : currentSettings.ghostHideDirectSeen),
                ghostHideTypingIndicator: ghost.hideTyping !== undefined ? !!ghost.hideTyping : (ghost.igTyping !== undefined ? !!ghost.igTyping : currentSettings.ghostHideTypingIndicator)
            });

            if (currentSettings.storySearchEnabled === false) {
                const existing = document.getElementById('fg-story-search-card');
                if (existing) {
                    existing.remove();
                    storySearchCardEl = null;
                }
                const noRes = document.getElementById('fg-no-viewer-results');
                if (noRes) noRes.remove();
                document.querySelectorAll('div[role="dialog"] [data-fg-viewer-hidden]').forEach(el => {
                    el.style.display = '';
                    delete el.dataset.fgViewerHidden;
                });
            }

            if (currentSettings.customBioFontsEnabled === false) {
                if (bioToolbarEl) {
                    bioToolbarEl.remove();
                    bioToolbarEl = null;
                }
                const inlineBar = document.getElementById('fg-bio-inline-bar');
                if (inlineBar) inlineBar.remove();
                const fontToolbar = document.getElementById('fg-bio-font-toolbar');
                if (fontToolbar) fontToolbar.remove();
                postToNative({ action: 'bioInputFocused', focused: false });
            }
            updateGuardrailsCSS();
            cleanStoriesTray();
            cleanNotesTray();
            syncGhostSettings();
        }

        if (event.data && event.data.type === 'FOCUSGRAM_FILTER_UPDATE' && event.data.config) {
            const cfg = event.data.config;
            if (cfg.sanitizeLinks !== undefined) currentSettings.sanitizeLinks = cfg.sanitizeLinks;
            if (cfg.storySearchEnabled !== undefined) {
                currentSettings.storySearchEnabled = cfg.storySearchEnabled;
            }
            if (cfg.customBioFontsEnabled !== undefined) {
                currentSettings.customBioFontsEnabled = cfg.customBioFontsEnabled;
            }
            if (currentSettings.storySearchEnabled === false) {
                const existing = document.getElementById('fg-story-search-card');
                if (existing) {
                    existing.remove();
                    storySearchCardEl = null;
                }
                const noRes = document.getElementById('fg-no-viewer-results');
                if (noRes) noRes.remove();
                document.querySelectorAll('div[role="dialog"] [data-fg-viewer-hidden]').forEach(el => {
                    el.style.display = '';
                    delete el.dataset.fgViewerHidden;
                });
            }
            if (currentSettings.customBioFontsEnabled === false) {
                if (bioToolbarEl) {
                    bioToolbarEl.remove();
                    bioToolbarEl = null;
                }
                const inlineBar = document.getElementById('fg-bio-inline-bar');
                if (inlineBar) inlineBar.remove();
                const fontToolbar = document.getElementById('fg-bio-font-toolbar');
                if (fontToolbar) fontToolbar.remove();
                postToNative({ action: 'bioInputFocused', focused: false });
            }
        }
    });

    // Forward Reels metadata events to native host
    window.addEventListener('focusgram:reelmetadata', (event) => {
        if (event && event.detail) {
            postToNative({
                action: 'reelViewed',
                type: 'reelViewed',
                url: event.detail.url,
                title: event.detail.title,
                author: event.detail.author,
                thumbnailUrl: event.detail.thumbnailUrl
            });
        }
    });


    // Bridge window events from external/page scripts to WebExtension native IPC
    window.addEventListener('focusgram:download-request', (e) => {
        if (!e || !e.detail) return;
        postToNative({
            action: 'downloadMedia',
            url: e.detail.url,
            filename: e.detail.filename,
            error: e.detail.error
        });
    });
    window.addEventListener('message', (e) => {
        if (e && e.data && e.data.type === 'FOCUSGRAM_DOWNLOAD_REQUEST') {
            postToNative({
                action: 'downloadMedia',
                url: e.data.url,
                filename: e.data.filename,
                error: e.data.error
            });
        }
    });

    // Detect theme state and notify native host.
    let lastSentTheme = null;
    
    function detectAndSendTheme() {
        try {
            const htmlElement = document.documentElement;
            let detectedTheme = htmlElement.getAttribute('data-theme') || (document.body && document.body.getAttribute('data-theme'));
            
            // Priority 1: Check computed background color of body (ground truth of rendered pixels)
            if (!detectedTheme && document.body) {
                const bodyBgColor = window.getComputedStyle(document.body).backgroundColor;
                if (bodyBgColor && bodyBgColor.startsWith('rgb')) {
                    const rgbMatch = bodyBgColor.match(/\d+/g);
                    if (rgbMatch && rgbMatch.length >= 3) {
                        const [r, g, b] = rgbMatch.map(Number);
                        const a = rgbMatch.length >= 4 ? parseFloat(rgbMatch[3]) : 1;
                        if (a > 0.05) {
                            const brightness = (r * 299 + g * 587 + b * 114) / 1000;
                            detectedTheme = brightness > 128 ? 'light' : 'dark';
                        }
                    }
                }
            }
            
            // Priority 2: Check computed background color of htmlElement
            if (!detectedTheme && htmlElement) {
                const htmlBgColor = window.getComputedStyle(htmlElement).backgroundColor;
                if (htmlBgColor && htmlBgColor.startsWith('rgb')) {
                    const rgbMatch = htmlBgColor.match(/\d+/g);
                    if (rgbMatch && rgbMatch.length >= 3) {
                        const [r, g, b] = rgbMatch.map(Number);
                        const a = rgbMatch.length >= 4 ? parseFloat(rgbMatch[3]) : 1;
                        if (a > 0.05) {
                            const brightness = (r * 299 + g * 587 + b * 114) / 1000;
                            detectedTheme = brightness > 128 ? 'light' : 'dark';
                        }
                    }
                }
            }

            // Priority 3: Check CSS custom properties defined by Instagram for colors
            if (!detectedTheme) {
                const igPrimary = getComputedStyle(document.documentElement).getPropertyValue('--ig-primary-background');
                if (igPrimary && igPrimary.trim()) {
                    const parts = igPrimary.split(',').map(s => parseInt(s.trim(), 10));
                    if (parts.length >= 3 && !isNaN(parts[0])) {
                        const brightness = (parts[0] * 299 + parts[1] * 587 + parts[2] * 114) / 1000;
                        detectedTheme = brightness > 128 ? 'light' : 'dark';
                    }
                }
            }

            // Priority 4: System media query fallback
            if (!detectedTheme) {
                const computedTheme = window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
                detectedTheme = computedTheme;
            }
            
            // Only send if theme actually changed
            if (detectedTheme && detectedTheme !== lastSentTheme) {
                lastSentTheme = detectedTheme;
                console.log('[FocusGram] Theme detected:', detectedTheme);
                postToNative({ action: 'themeChanged', theme: detectedTheme });
            }
        } catch (e) {
            console.warn('[FocusGram] Theme detection error:', e);
        }
    }

    // Establish persistent bidirectional connection to background script (reliable in GeckoView)
    let bgContentPort = null;
    function connectToBackgroundPort() {
        try {
            if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.connect) {
                bgContentPort = browser.runtime.connect({ name: 'focusgram-content' });
                bgContentPort.onMessage.addListener((msg) => {
                    handleIncomingMessage(msg);
                });
                bgContentPort.onDisconnect.addListener(() => {
                    bgContentPort = null;
                    setTimeout(connectToBackgroundPort, 2000);
                });
            }
        } catch (_) {}
    }
    connectToBackgroundPort();

    // Listen for relayed messages from background script as fallback
    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onMessage) {
        browser.runtime.onMessage.addListener(handleIncomingMessage);
    }

    // Query initial settings from background and native host
    const applyLoadedSettings = (response) => {
        if (response && response.settings) {
            Object.assign(currentSettings, response.settings);
            if (response.settings.unblurMode) {
                currentSettings.unblurMode = response.settings.unblurMode;
            }
            updateGuardrailsCSS();
            hideNav();
            cleanStoriesTray();
            cleanNotesTray();
            syncGhostSettings();
            syncChatLockSettings(response.settings);
        }
    };

    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.sendMessage) {
        try {
            const res = browser.runtime.sendMessage({ action: 'getSettings' }, applyLoadedSettings);
            if (res && typeof res.then === 'function') {
                res.then(applyLoadedSettings).catch(() => {});
            }
        } catch (_) {}
    }

    // Direct native messaging query as primary/fallback source
    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.sendNativeMessage) {
        try {
            browser.runtime.sendNativeMessage("focusgram", { action: "getSettings" }).then((res) => {
                if (res) applyLoadedSettings(res);
            }).catch(() => {});
        } catch (_) {}
    }

    updateIslandModeFromUrl();
    setupGhostModeInterceptors();
    updateGuardrailsCSS();
    hideNav();
    setupDomObservers();
    setupInputFocusListeners();
    
    // Detect and notify native of Instagram's theme (light/dark) with continuous polling
    detectAndSendTheme();
    
    // Theme changes are also observed below; this is only an infrequent SPA fallback.
    setInterval(() => {
        if (!document.hidden) detectAndSendTheme();
    }, 3000);
    
    // Watch for theme changes via media query
    try {
        const darkModeMediaQuery = window.matchMedia('(prefers-color-scheme: dark)');
        if (darkModeMediaQuery.addListener) {
            darkModeMediaQuery.addListener(() => {
                setTimeout(detectAndSendTheme, 100);
            });
        } else if (darkModeMediaQuery.addEventListener) {
            darkModeMediaQuery.addEventListener('change', () => {
                setTimeout(detectAndSendTheme, 100);
            });
        }
    } catch (e) {
        console.warn('[FocusGram] Media query listener error:', e);
    }
    
    // Also watch for data-theme attribute changes on html
    const themeObserver = new MutationObserver(() => {
        setTimeout(detectAndSendTheme, 100);
    });
    themeObserver.observe(document.documentElement, {
        attributes: true,
        attributeFilter: ['data-theme', 'class', 'style'],
        subtree: false
    });

    // Watch for body class/style changes that indicate theme changes (defer at document_start until body exists)
    const bodyThemeObserver = new MutationObserver(() => {
        setTimeout(detectAndSendTheme, 100);
    });
    const attachBodyThemeObserver = () => {
        if (!document.body) return;
        try {
            bodyThemeObserver.observe(document.body, {
                attributes: true,
                attributeFilter: ['class', 'style', 'data-theme'],
                subtree: false
            });
        } catch (_) {}
    };
    if (document.body) {
        attachBodyThemeObserver();
    } else {
        document.addEventListener('DOMContentLoaded', attachBodyThemeObserver, { once: true });
    }

    window.addEventListener('scroll', () => {
        if (infiniteScrollTimer) clearTimeout(infiniteScrollTimer);
        infiniteScrollTimer = setTimeout(checkAndTriggerInfiniteScroll, 180);
    }, { passive: true });
    window.addEventListener('scrollend', checkAndTriggerInfiniteScroll, { passive: true });
    window.addEventListener('focusgram:download-reel', downloadActiveReel);
    try {
        window.__fgDownloadActiveReel = downloadActiveReel;
        if (typeof window.wrappedJSObject !== 'undefined') {
            window.wrappedJSObject.__fgDownloadActiveReel = downloadActiveReel;
        }
    } catch (_) {}

    // Bio font stylist keyboard accessory and real-time input conversion.
    const BIO_FONT_MAPS = {
        normal: null,
        bold: { u: 0x1D400, l: 0x1D41A, d: 0x1D7CE },           // Mathematical Bold (Zero gaps)
        sans: { u: 0x1D5D4, l: 0x1D5EE, d: 0x1D7EC },           // Sans-Serif Bold (Zero gaps)
        sans_italic: { u: 0x1D608, l: 0x1D622, d: null },       // Sans-Serif Italic (Zero gaps)
        mono: { u: 0x1D670, l: 0x1D68A, d: 0x1D7F6 },           // Monospace (Zero gaps)
        gothic: { u: 0x1D56C, l: 0x1D586, d: null },            // Bold Fraktur/Gothic (Zero gaps)
        script: { u: 0x1D4D0, l: 0x1D4EA, d: null }             // Bold Script/Cursive (Zero gaps)
    };

    let activeBioStyle = 'bold';
    let bioToolbarEl = null;
    let activeBioTarget = null;

    function normalizeChar(char) {
        if (!char) return '';
        const cp = char.codePointAt(0);
        for (const [key, map] of Object.entries(BIO_FONT_MAPS)) {
            if (!map) continue;
            if (cp >= map.u && cp <= map.u + 25) {
                return String.fromCharCode(65 + (cp - map.u));
            }
            if (cp >= map.l && cp <= map.l + 25) {
                return String.fromCharCode(97 + (cp - map.l));
            }
            if (map.d && cp >= map.d && cp <= map.d + 9) {
                return String.fromCharCode(48 + (cp - map.d));
            }
        }
        return char;
    }

    function convertCharToStyle(char, styleKey) {
        const map = BIO_FONT_MAPS[styleKey];
        if (!map || styleKey === 'normal') return normalizeChar(char);
        const norm = normalizeChar(char);
        const cp = norm.codePointAt(0);
        if (cp >= 65 && cp <= 90) { // A-Z
            return String.fromCodePoint(map.u + (cp - 65));
        }
        if (cp >= 97 && cp <= 122) { // a-z
            return String.fromCodePoint(map.l + (cp - 97));
        }
        if (map.d && cp >= 48 && cp <= 57) { // 0-9
            return String.fromCodePoint(map.d + (cp - 48));
        }
        return norm;
    }

    function convertStringToStyle(text, styleKey) {
        if (!text) return '';
        return Array.from(text).map(ch => convertCharToStyle(ch, styleKey)).join('');
    }

    function isBioTarget(el) {
        if (!el) return false;
        if (el.id === 'pepBio') return true;
        const name = (el.name || '').toLowerCase();
        const id = (el.id || '').toLowerCase();
        const placeholder = (el.placeholder || '').toLowerCase();
        const aria = (el.getAttribute('aria-label') || '').toLowerCase();
        if (name === 'biography' || name.includes('bio') || id.includes('bio') || placeholder.includes('bio') || aria.includes('bio')) return true;
        const path = (window.location.pathname || '').toLowerCase();
        if (path.includes('/accounts/edit') && (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT')) return true;
        return false;
    }

    function updateBioToolbarPosition() {
        if (!bioToolbarEl) return;
        if (window.visualViewport) {
            const kbHeight = window.innerHeight - (window.visualViewport.offsetTop + window.visualViewport.height);
            bioToolbarEl.style.bottom = Math.max(0, Math.round(kbHeight)) + 'px';
        } else {
            bioToolbarEl.style.bottom = '0px';
        }
    }

    function createBioFontToolbar() {
        if (currentSettings.customBioFontsEnabled === false) return null;
        if (document.getElementById('fg-bio-font-toolbar')) {
            return document.getElementById('fg-bio-font-toolbar');
        }

        const toolbar = document.createElement('div');
        toolbar.id = 'fg-bio-font-toolbar';
        toolbar.style.cssText = `
            position: fixed !important;
            bottom: 0 !important;
            left: 0 !important;
            right: 0 !important;
            z-index: 2147483647 !important;
            background: rgba(18, 18, 18, 0.96) !important;
            backdrop-filter: blur(24px) !important;
            -webkit-backdrop-filter: blur(24px) !important;
            border-top: 1px solid rgba(255, 255, 255, 0.15) !important;
            padding: 8px 12px !important;
            display: none !important;
            align-items: center !important;
            justify-content: space-between !important;
            gap: 8px !important;
            box-shadow: 0 -4px 24px rgba(0, 0, 0, 0.7) !important;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif !important;
            user-select: none !important;
            -webkit-user-select: none !important;
            transition: bottom 0.15s ease-out !important;
        `;

        const chipsScroll = document.createElement('div');
        chipsScroll.style.cssText = `
            display: flex !important;
            align-items: center !important;
            gap: 6px !important;
            overflow-x: auto !important;
            scrollbar-width: none !important;
            -webkit-overflow-scrolling: touch !important;
            flex: 1 !important;
            padding: 2px 0 !important;
        `;

        const STYLES = [
            { id: 'normal', label: 'Normal' },
            { id: 'bold', label: 'Bold' },
            { id: 'sans', label: 'Sans' },
            { id: 'sans_italic', label: 'Italic' },
            { id: 'mono', label: 'Mono' },
            { id: 'gothic', label: 'Gothic' },
            { id: 'script', label: 'Script' }
        ];

        STYLES.forEach(style => {
            const chip = document.createElement('button');
            chip.type = 'button';
            chip.className = 'fg-font-chip';
            chip.dataset.styleId = style.id;
            chip.textContent = style.label;
            const isSelected = style.id === activeBioStyle;
            chip.style.cssText = `
                padding: 6px 14px !important;
                border-radius: 16px !important;
                border: 1px solid ${isSelected ? '#ffffff' : 'rgba(255, 255, 255, 0.15)'} !important;
                background: ${isSelected ? '#ffffff' : '#262626'} !important;
                color: ${isSelected ? '#000000' : '#d1d5db'} !important;
                font-size: 13px !important;
                font-weight: ${isSelected ? '600' : '500'} !important;
                white-space: nowrap !important;
                cursor: pointer !important;
                outline: none !important;
                transition: background 0.15s ease, color 0.15s ease !important;
            `;

            chip.addEventListener('click', (e) => {
                e.preventDefault();
                setBioActiveStyle(style.id);
            });

            chipsScroll.appendChild(chip);
        });

        toolbar.appendChild(chipsScroll);
        (document.body || document.documentElement).appendChild(toolbar);

        bioToolbarEl = toolbar;
        return toolbar;
    }

    function setBioActiveStyle(styleId) {
        activeBioStyle = styleId;
        if (bioToolbarEl) {
            bioToolbarEl.querySelectorAll('.fg-font-chip').forEach(c => {
                const isActive = c.dataset.styleId === activeBioStyle;
                c.style.border = `1px solid ${isActive ? '#ffffff' : 'rgba(255, 255, 255, 0.15)'}`;
                c.style.background = isActive ? '#ffffff' : '#262626';
                c.style.color = isActive ? '#000000' : '#d1d5db';
                c.style.fontWeight = isActive ? '600' : '500';
            });
        }

        const target = activeBioTarget || document.getElementById('pepBio') || document.querySelector('textarea[aria-label="Bio"]');
        if (target) {
            const val = target.value || '';
            if (val && target.selectionStart !== undefined && target.selectionEnd !== undefined && target.selectionStart !== target.selectionEnd) {
                const start = target.selectionStart;
                const end = target.selectionEnd;
                const before = val.substring(0, start);
                const selectedText = val.substring(start, end);
                const after = val.substring(end);
                const converted = convertStringToStyle(selectedText, activeBioStyle);
                try {
                    const proto = window.HTMLTextAreaElement ? window.HTMLTextAreaElement.prototype : Object.getPrototypeOf(target);
                    const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
                    if (setter) setter.call(target, before + converted + after);
                    else target.value = before + converted + after;
                    target.dispatchEvent(new Event('input', { bubbles: true }));
                } catch (_) {
                    target.value = before + converted + after;
                }
                target.setSelectionRange(start, start + converted.length);
            }
        }
    }

    window.__fgSetBioStyle = setBioActiveStyle;

    function showBioFontToolbar(target) {
        if (currentSettings.customBioFontsEnabled === false) {
            hideBioFontToolbar();
            return;
        }
        activeBioTarget = target;
        createBioFontToolbar();
        if (bioToolbarEl) {
            updateBioToolbarPosition();
            bioToolbarEl.style.display = 'flex';
        }
    }

    function hideBioFontToolbar() {
        if (bioToolbarEl) {
            bioToolbarEl.style.display = 'none';
        }
        if (currentSettings.customBioFontsEnabled === false) {
            const tb = document.getElementById('fg-bio-font-toolbar');
            if (tb) tb.remove();
            bioToolbarEl = null;
            const ib = document.getElementById('fg-bio-inline-bar');
            if (ib) ib.remove();
        }
    }

    // Intercept keystrokes on document capture level for instant Unicode glyph conversion
    document.addEventListener('beforeinput', (e) => {
        if (currentSettings.customBioFontsEnabled === false) return;
        if (!activeBioTarget || activeBioStyle === 'normal') return;
        if (e.data && e.inputType === 'insertText') {
            e.preventDefault();
            const converted = convertStringToStyle(e.data, activeBioStyle);
            document.execCommand('insertText', false, converted);
        }
    }, true);

    // Dynamic focusin detection across document
    document.addEventListener('focusin', (e) => {
        if (currentSettings.customBioFontsEnabled === false) return;
        if (isBioTarget(e.target)) {
            showBioFontToolbar(e.target);
            postToNative({ action: 'bioInputFocused', focused: true });
        }
    }, true);

    document.addEventListener('focusout', () => {
        setTimeout(() => {
            const active = document.activeElement;
            if (!isBioTarget(active) && (!bioToolbarEl || !bioToolbarEl.contains(active))) {
                hideBioFontToolbar();
                postToNative({ action: 'bioInputFocused', focused: false });
            }
        }, 250);
    }, true);

    if (window.visualViewport) {
        window.visualViewport.addEventListener('resize', updateBioToolbarPosition);
        window.visualViewport.addEventListener('scroll', updateBioToolbarPosition);
    }

    // Listen for font style changes from background or native host
    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onMessage) {
        browser.runtime.onMessage.addListener((msg) => {
            if (msg.action === 'setBioStyle' && msg.style) {
                setBioActiveStyle(msg.style);
            }
        });
    }

    // Story viewer search triggered by list_reel_media_viewer network activity.
    let storySearchCardEl = null;
    let storyViewersData = [];

    function findViewersDialog() {
        const dialogs = document.querySelectorAll('div[aria-modal="true"][role="dialog"], div[role="dialog"]');
        for (const d of dialogs) {
            const headings = Array.from(d.querySelectorAll('h2, [role="heading"], div'));
            const h2 = headings.find(el => el.textContent.trim().toLowerCase() === 'viewers' && el.children.length === 0);
            if (h2) {
                const headerRow = h2.parentElement;
                const scrollContainer = d.querySelector('div[style*="overflow"]') || 
                                        d.querySelector('div[style*="height"]') ||
                                        (headerRow ? headerRow.nextElementSibling : null);
                return { dialog: d, header: headerRow, scrollContainer: scrollContainer, h2: h2 };
            }
        }
        return null;
    }

    function ensureStorySearchCard() {
        if (document.getElementById('fg-story-search-card')) {
            return document.getElementById('fg-story-search-card');
        }

        const card = document.createElement('div');
        card.id = 'fg-story-search-card';
        card.style.cssText = `
            margin: 6px 16px 10px 16px !important;
            padding: 0 12px !important;
            height: 38px !important;
            background: #262626 !important;
            border: 1px solid rgba(255, 255, 255, 0.12) !important;
            border-radius: 8px !important;
            display: flex !important;
            align-items: center !important;
            gap: 10px !important;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif !important;
            color: #FAFAFA !important;
            box-sizing: border-box !important;
            flex-shrink: 0 !important;
        `;

        const searchIcon = document.createElement('span');
        searchIcon.style.cssText = 'display: flex; align-items: center; color: #8e8e8e;';
        searchIcon.innerHTML = `<svg aria-label="Search" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" stroke-width="2" height="15" viewBox="0 0 24 24" width="15"><circle cx="11" cy="11" r="8"></circle><line x1="21" y1="21" x2="16.65" y2="16.65"></line></svg>`;

        const searchInput = document.createElement('input');
        searchInput.id = 'fg-story-search-input';
        searchInput.type = 'text';
        searchInput.placeholder = 'Search viewers';
        searchInput.autocomplete = 'off';
        searchInput.style.cssText = `
            flex: 1 !important;
            background: transparent !important;
            border: none !important;
            color: #FAFAFA !important;
            font-size: 14px !important;
            outline: none !important;
            padding: 0 !important;
            height: 100% !important;
            font-family: inherit !important;
        `;

        const clearBtn = document.createElement('button');
        clearBtn.type = 'button';
        clearBtn.textContent = '✕';
        clearBtn.style.cssText = `
            background: transparent !important;
            border: none !important;
            color: #8e8e8e !important;
            font-size: 13px !important;
            cursor: pointer !important;
            padding: 4px !important;
            display: none !important;
            line-height: 1 !important;
        `;

        clearBtn.addEventListener('click', (e) => {
            e.preventDefault();
            searchInput.value = '';
            clearBtn.style.display = 'none';
            filterViewers('');
            searchInput.focus();
        });

        searchInput.addEventListener('input', () => {
            const val = searchInput.value;
            clearBtn.style.display = val.length > 0 ? 'block' : 'none';
            filterViewers(val.trim().toLowerCase());
        });

        card.appendChild(searchIcon);
        card.appendChild(searchInput);
        card.appendChild(clearBtn);

        const info = findViewersDialog();
        if (info && info.header) {
            info.header.after(card);
        }

        storySearchCardEl = card;
        return card;
    }

    function filterViewers(query) {
        const info = findViewersDialog();
        if (!info || !info.dialog) return;

        const scrollContainer = info.scrollContainer || 
                                info.dialog.querySelector('div[style*="overflow"]') || 
                                info.dialog.querySelector('div[style*="height"]') ||
                                info.dialog;

        const rows = scrollContainer.querySelectorAll('.x1qnrgzn, div[style*="display: flex"] > div:has(a[href^="/"]), div[style*="padding"] > div:has(a[href^="/"])');
        let matchedCount = 0;
        let totalCount = 0;

        rows.forEach(row => {
            if (row.id === 'fg-story-search-card' || row.contains(document.getElementById('fg-story-search-card'))) return;
            const links = row.querySelectorAll('a[href^="/"]');
            if (links.length === 0) return;

            totalCount++;
            if (!query) {
                row.style.display = '';
                matchedCount++;
                return;
            }

            const text = (row.textContent || '').toLowerCase();
            let matched = text.includes(query);
            for (let i = 0; i < links.length; i++) {
                const href = (links[i].getAttribute('href') || '').toLowerCase().replace(/\//g, '');
                if (href.includes(query)) {
                    matched = true;
                    break;
                }
            }

            row.style.display = matched ? '' : 'none';
            if (matched) matchedCount++;
        });

        let noResultsEl = scrollContainer.querySelector('#fg-no-viewer-results');
        if (query && matchedCount === 0 && totalCount > 0) {
            if (!noResultsEl) {
                noResultsEl = document.createElement('div');
                noResultsEl.id = 'fg-no-viewer-results';
                noResultsEl.style.cssText = 'padding: 24px; text-align: center; color: #8e8e8e; font-size: 14px;';
                noResultsEl.textContent = 'No viewers found';
                scrollContainer.appendChild(noResultsEl);
            }
            noResultsEl.style.display = 'block';
        } else if (noResultsEl) {
            noResultsEl.style.display = 'none';
        }
    }

    function checkAndMountStorySearch() {
        if (currentSettings.storySearchEnabled === false) {
            const existing = document.getElementById('fg-story-search-card');
            if (existing) {
                existing.remove();
                storySearchCardEl = null;
            }
            return;
        }

        const info = findViewersDialog();
        if (!info || !info.header) {
            const existing = document.getElementById('fg-story-search-card');
            if (existing && !document.querySelector('div[aria-modal="true"][role="dialog"]')) {
                existing.remove();
                storySearchCardEl = null;
            }
            return;
        }

        if (info.dialog.querySelector('#fg-story-search-card')) {
            return;
        }

        ensureStorySearchCard();
    }

    function handleStoryViewersDetected(detail) {
        if (!detail) return;
        if (currentSettings.storySearchEnabled === false) return;
        checkAndMountStorySearch();

        if (detail.phase === 'ready' && detail.data) {
            const data = detail.data;
            const users = data.users || [];
            const viewers = data.viewers || [];
            const userMap = new Map();
            users.forEach(u => {
                const pk = String(u.pk || u.id || '');
                if (pk) userMap.set(pk, { username: u.username || '', fullName: u.full_name || '' });
            });
            viewers.forEach(v => {
                const u = v.user || v;
                const pk = String(u.pk || u.id || '');
                if (pk) userMap.set(pk, { username: u.username || '', fullName: u.full_name || '' });
            });
            storyViewersData = Array.from(userMap.values());
            const input = document.getElementById('fg-story-search-input');
            if (input && input.value.trim()) {
                filterViewers(input.value.trim().toLowerCase());
            }
        }
    }

    // Listen to main-world fetch interceptor custom events
    window.addEventListener('focusgram:story-viewers-detected', (e) => {
        handleStoryViewersDetected(e.detail);
    });
    document.addEventListener('focusgram:story-viewers-detected', (e) => {
        handleStoryViewersDetected(e.detail);
    });

    // Listen to WebExtension background script messages
    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onMessage) {
        browser.runtime.onMessage.addListener((msg) => {
            if (msg.action === 'storyViewersDetected') {
                handleStoryViewersDetected(msg);
            }
        });
    }

    // Continuous autonomous observer for Viewers modal
    const viewersObserver = new MutationObserver(() => {
        checkAndMountStorySearch();
    });
    viewersObserver.observe(document.documentElement, { childList: true, subtree: true });
    setInterval(() => {
        if (!document.hidden) checkAndMountStorySearch();
    }, 1500);

    const FOLLOW_RESERVED_SEGMENTS = new Set([
        'accounts', 'explore', 'reels', 'reel', 'direct', 'stories', 'create', 'p', 'tv',
        'about', 'legal', 'privacy', 'developer', 'api', 'graphql', 'challenge', 'login',
        'signup', 'two_factor', 'onetap', 'notifications', 'activity', 'settings',
        'your_activity', 'nametag', 'directory', 'session'
    ]);
    let activeFollowRouteKey = '';
    let activeFollowRouteEnteredAt = Date.now();
    let sentFollowUserIds = new Set();
    let recentFollowPages = new Set();

    function parseActiveFollowRoute() {
        const parts = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '').split('/').filter(Boolean);
        if (parts.length !== 2) return null;
        const username = parts[0].trim();
        const listType = parts[1].trim();
        if (!username || FOLLOW_RESERVED_SEGMENTS.has(username) || !/^[a-z0-9._]{1,30}$/.test(username)) return null;
        if (listType !== 'followers' && listType !== 'following') return null;
        return { username, listType, key: `${username}_${listType}` };
    }

    function resetFollowTrackerRouteState(clearCache) {
        const route = parseActiveFollowRoute();
        activeFollowRouteKey = route ? route.key : '';
        activeFollowRouteEnteredAt = Date.now();
        sentFollowUserIds = new Set();
        recentFollowPages.clear();
        if (clearCache && typeof browser !== 'undefined' && browser.runtime?.sendMessage) {
            browser.runtime.sendMessage({ action: 'clearFollowListCache' }).catch(() => {});
        }
    }

    function handleFollowListBatch(detail) {
        if (!detail) {
            console.debug('[FocusGram Follow Insights] ignored empty page event');
            return;
        }
        if (currentSettings.followTrackerEnabled === false) {
            console.debug('[FocusGram Follow Insights] page event ignored: feature disabled');
            return;
        }
        const route = parseActiveFollowRoute();
        if (!route) {
            console.debug('[FocusGram Follow Insights] page event ignored: current route is not a follow list');
            return;
        }
        if (String(detail.listType || '').toLowerCase() !== route.listType) {
            console.debug('[FocusGram Follow Insights] page event ignored: list type does not match route');
            return;
        }
        if (route.key !== activeFollowRouteKey) {
            activeFollowRouteKey = route.key;
            sentFollowUserIds = new Set();
        }
        const isFirstPage = detail.fromCache
            ? sentFollowUserIds.size === 0 && !!(detail.isFirstPage || detail.hasFirstPage)
            : !!detail.isFirstPage;
        const pageUsers = Array.isArray(detail.users) ? detail.users : [];
        const signature = [route.key, String(detail.targetIgId || ''), isFirstPage ? 'first' : 'next', detail.hasMore ? 'more' : 'end',
            pageUsers.map(user => String(user && (user.userId || user.pk || user.id) || '')).join(',')].join('|');
        if (recentFollowPages.has(signature)) {
            console.debug('[FocusGram Follow Insights] duplicate page event ignored');
            return;
        }
        recentFollowPages.add(signature);
        if (recentFollowPages.size > 24) recentFollowPages.delete(recentFollowPages.values().next().value);
        if (isFirstPage) sentFollowUserIds = new Set();
        const users = [];
        for (const user of (Array.isArray(detail.users) ? detail.users : [])) {
            const userId = String(user && (user.userId || user.pk || user.id) || '').trim();
            if (!userId || sentFollowUserIds.has(userId)) continue;
            sentFollowUserIds.add(userId);
            users.push({
                userId,
                username: String(user.username || ''),
                fullName: String(user.fullName || user.full_name || ''),
                profilePicUrl: String(user.profilePicUrl || user.profile_pic_url || ''),
                isVerified: !!(user.isVerified || user.is_verified)
            });
        }
        if (detail.fromCache && !users.length && sentFollowUserIds.size) return;
        console.debug('[FocusGram Follow Insights] forwarding page to Android', {
            listType: route.listType, userCount: users.length, isFirstPage, hasMore: !!detail.hasMore
        });
        postToNative({
            action: 'followListBatch', pageUsername: route.username, listType: route.listType,
            targetIgId: String(detail.targetIgId || ''), hasMore: !!detail.hasMore,
            isFirstPage, users
        });
    }

    function hydrateFollowListFromCache() {
        const route = parseActiveFollowRoute();
        if (!route) {
            console.debug('[FocusGram Follow Insights] cache lookup skipped: not on a follow list');
            return;
        }
        if (currentSettings.followTrackerEnabled === false) {
            console.debug('[FocusGram Follow Insights] cache lookup skipped: feature disabled');
            return;
        }
        if (typeof browser === 'undefined' || !browser.runtime || typeof browser.runtime.sendMessage !== 'function') {
            console.debug('[FocusGram Follow Insights] cache lookup unavailable: runtime messaging missing');
            return;
        }
        browser.runtime.sendMessage({
            action: 'getFollowListCache', listType: route.listType, since: activeFollowRouteEnteredAt - 5000
        }).then((response) => {
            const entries = response && Array.isArray(response.entries) ? response.entries : [];
            console.debug('[FocusGram Follow Insights] cache lookup completed', { listType: route.listType, entries: entries.length });
            for (const entry of entries) {
                handleFollowListBatch(Object.assign({}, entry, { fromCache: true }));
            }
        }).catch((error) => console.debug('[FocusGram Follow Insights] cache lookup failed', String(error && error.name || 'error')));
    }

    window.addEventListener('message', (event) => {
        if (event.source !== window || event.origin !== window.location.origin || !event.data ||
            event.data.type !== 'FOCUSGRAM_FOLLOW_SCAN_PAGE' || !event.data.payload) return;
        console.debug('[FocusGram Follow Insights] received page response from in-page observer', {
            listType: event.data.payload.listType,
            userCount: Array.isArray(event.data.payload.users) ? event.data.payload.users.length : 0,
            hasMore: !!event.data.payload.hasMore
        });
        handleFollowListBatch(event.data.payload);
    });
    if (typeof browser !== 'undefined' && browser.runtime?.onMessage) {
        browser.runtime.onMessage.addListener((msg) => {
            if (!msg) return;
            if (msg.action === 'followListCaptured') {
                console.debug('[FocusGram Follow Insights] background page received', {
                    listType: msg.listType, userCount: Array.isArray(msg.users) ? msg.users.length : 0,
                    first: !!msg.isFirstPage, hasMore: !!msg.hasMore
                });
                handleFollowListBatch(msg);
            }
            else if (msg.action === 'followTrackerReset') resetFollowTrackerRouteState(false);
            else if (msg.action === 'followTrackerReload') {
                resetFollowTrackerRouteState(true);
                window.location.reload();
            }
        });
    }
    resetFollowTrackerRouteState(false);
    setTimeout(hydrateFollowListFromCache, 250);
    window.addEventListener('focusgram:urlchange', () => {
        resetFollowTrackerRouteState(true);
        setTimeout(hydrateFollowListFromCache, 250);
    });

    // Dismiss search bar on route change away from stories
    window.addEventListener('focusgram:urlchange', (e) => {
        const url = (e.detail || window.location.href).toLowerCase();
        if (!url.includes('/stories/')) {
            if (storySearchCardEl) {
                storySearchCardEl.remove();
                storySearchCardEl = null;
            }
        }
    });

})();



