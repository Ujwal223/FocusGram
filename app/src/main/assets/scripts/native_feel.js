/**
 * Native touch physics, keyboard resize adaptation, file input enhancement,
 * and live bio font styling.
 */

'use strict';

(function () {
    function isAuthPage() {
        try {
            var host = (window.location.hostname || '').toLowerCase();
            if (host.includes('facebook.com') || host.includes('accountscenter.') || host.includes('meta.com')) return true;
            var path = (window.location.pathname || '').toLowerCase();
            if (path.includes('/accounts/edit')) return false;
            if (path.startsWith('/accounts') || path.startsWith('/login') || path.startsWith('/signup') ||
                path.startsWith('/two_factor') || path.startsWith('/challenge') || path.startsWith('/onetap') ||
                path.startsWith('/privacy')) return true;
            if (document.getElementById('loginForm') ||
                document.querySelector('form[action*="login"], form[action*="signup"], form input[type="password"], input[name="password"]')) return true;
        } catch (_) {}
        return false;
    }

    if (isAuthPage()) return;

    if (window.__fgNativeFeelInitialized) return;
    window.__fgNativeFeelInitialized = true;

    // Clipboard bridging: forward web page navigator.clipboard.writeText and execCommand to FocusGram
    try {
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

        function getProfileUrlIfOnProfilePage() {
            try {
                const path = (window.location.pathname || '').trim();
                if (!path || path === '/' || path.length < 2) return '';
                const nonProfilePrefixes = [
                    '/p/', '/reel/', '/reels/', '/direct/', '/explore/', '/stories/',
                    '/accounts/', '/developer/', '/about/', '/legal/', '/privacy/'
                ];
                const lowerPath = path.toLowerCase();
                for (let i = 0; i < nonProfilePrefixes.length; i++) {
                    if (lowerPath.startsWith(nonProfilePrefixes[i])) return '';
                }
                const segments = path.split('/').filter(Boolean);
                if (segments.length === 1) {
                    return window.location.origin + '/' + segments[0] + '/';
                }
            } catch (_) {}
            return '';
        }

        let lastActivePostUrl = '';
        let lastActivePostTimestamp = 0;

        function trackActivePost(target) {
            if (!target) return;
            try {
                const article = target.closest('article, [role="article"], div[data-testid*="post"]');
                if (article) {
                    const link = article.querySelector('a[href*="/p/"], a[href*="/reel/"], a[href*="/reels/"]');
                    if (link && link.href) {
                        const cleanHref = link.href.split('?')[0].replace(/\/comments\/?.*$/, '/');
                        if (!isBareInstagramRootUrl(cleanHref)) {
                            lastActivePostUrl = cleanHref;
                            lastActivePostTimestamp = Date.now();
                            return;
                        }
                    }
                }
                const dialog = target.closest('div[role="dialog"]');
                if (dialog) {
                    const extracted = extractUrlFromDialog(dialog);
                    if (extracted) {
                        lastActivePostUrl = extracted;
                        lastActivePostTimestamp = Date.now();
                        return;
                    }
                }
                const path = window.location.pathname || '';
                const m = path.match(/\/(?:p|reel|reels)\/([A-Za-z0-9_-]+)/);
                if (m && m[1]) {
                    lastActivePostUrl = window.location.origin + '/' + (path.includes('/reel') ? 'reel' : 'p') + '/' + m[1] + '/';
                    lastActivePostTimestamp = Date.now();
                }
            } catch (_) {}
        }

        let lastDispatchedText = '';
        let lastDispatchedTime = 0;
        const dispatchCopyEvent = function (text) {
            if (!text) return;
            const cleanText = sanitizeUrlsInText(String(text));
            const trimmed = cleanText.trim();
            if (!trimmed || isBareInstagramRootUrl(trimmed)) return;
            const now = Date.now();
            if (trimmed === lastDispatchedText && (now - lastDispatchedTime) < 1000) {
                return;
            }
            lastDispatchedText = trimmed;
            lastDispatchedTime = now;
            window.dispatchEvent(new CustomEvent('focusgram_clipboard_copy', { detail: { text: trimmed } }));
            document.dispatchEvent(new CustomEvent('focusgram_clipboard_copy', { detail: { text: trimmed } }));
            try {
                window.postMessage({ type: 'focusgram_clipboard_copy', text: trimmed }, '*');
                window.postMessage({ type: 'focusgram:page-clipboard-copy', text: trimmed }, '*');
            } catch (_) {}
            // Custom URI scheme: delivers directly to FocusGramNavigationDelegate without depending on WebExtension port
            try {
                const navUrl = 'focusgram-clipboard://copy?text=' + encodeURIComponent(trimmed);
                const iframe = document.createElement('iframe');
                iframe.style.cssText = 'position: absolute; width: 1px; height: 1px; left: -9999px; top: -9999px; display: none;';
                iframe.src = navUrl;
                (document.body || document.documentElement).appendChild(iframe);
                setTimeout(function () {
                    try { iframe.remove(); } catch (_) {}
                }, 200);
            } catch (_) {
                try {
                    window.location.href = 'focusgram-clipboard://copy?text=' + encodeURIComponent(trimmed);
                } catch (_) {}
            }
        };

        // Instagram's own Copy buttons call Clipboard.writeText. Patch the prototype
        // first (the WebIDL method can be read-only on the clipboard instance), then
        // fall back to an instance override only when the prototype cannot be patched.
        try {
            const origClipboard = navigator.clipboard;
            if (origClipboard) {
                const patchWriteText = function (target) {
                    if (!target) return false;
                    try { if (target.__focusgramClipboardPatched) return true; } catch (_) {}
                    let originalWriteText;
                    try { originalWriteText = target.writeText; } catch (_) { return false; }
                    if (typeof originalWriteText !== 'function') return false;
                    const bridgedWriteText = function (text) {
                        try { dispatchCopyEvent(text); } catch (_) {}
                        // Native FocusGram writes the sanitized text. Do not let the page
                        // overwrite it with Instagram's original tracking URL afterward.
                        return Promise.resolve();
                    };
                    try {
                        Object.defineProperty(target, 'writeText', {
                            value: bridgedWriteText,
                            configurable: true,
                            writable: true
                        });
                        Object.defineProperty(target, '__focusgramClipboardPatched', { value: true });
                        return target.writeText === bridgedWriteText;
                    } catch (_) {
                        try {
                            target.writeText = bridgedWriteText;
                            return target.writeText === bridgedWriteText;
                        } catch (_) { return false; }
                    }
                };
                const clipboardPrototype = window.Clipboard && window.Clipboard.prototype;
                if (!patchWriteText(clipboardPrototype)) patchWriteText(origClipboard);
            }
        } catch (_) {}

        try {
            if (typeof document.execCommand === 'function') {
                const origExec = document.execCommand;
                document.execCommand = function (cmd) {
                    if (String(cmd).toLowerCase() === 'copy') {
                        try {
                            let text = '';
                            if (window.getSelection) {
                                const sel = window.getSelection();
                                if (sel) text = sel.toString();
                            }
                            if (!text && document.activeElement && (document.activeElement.tagName === 'INPUT' || document.activeElement.tagName === 'TEXTAREA')) {
                                text = document.activeElement.value || '';
                            }
                            if (text) dispatchCopyEvent(text);
                        } catch (_) {}
                        return true;
                    }
                    return origExec.apply(this, arguments);
                };
            }
        } catch (_) {}

        try {
            if (window.DataTransfer && window.DataTransfer.prototype && window.DataTransfer.prototype.setData) {
                const origSetData = window.DataTransfer.prototype.setData;
                window.DataTransfer.prototype.setData = function (format, data) {
                    try {
                        if (data && (!format || String(format).toLowerCase().includes('text'))) {
                            dispatchCopyEvent(data);
                        }
                    } catch (_) {}
                    return origSetData.apply(this, arguments);
                };
            }
        } catch (_) {}

        try {
            if (navigator && typeof navigator.share === 'function') {
                const origShare = navigator.share;
                navigator.share = function (data) {
                    try {
                        if (data) {
                            const val = data.url || data.text || '';
                            if (val) dispatchCopyEvent(val);
                        }
                    } catch (_) {}
                    return origShare.apply(this, arguments);
                };
            }
        } catch (_) {}

        let lastTappedDmText = '';
        let lastTappedDmTimestamp = 0;

        function isMenuOrDialogElement(el) {
            if (!el) return false;
            return !!el.closest('[role="dialog"], [role="menu"], [role="menuitem"], [aria-modal="true"], ul[role="menu"]');
        }

        function extractMessageTextFromTarget(target) {
            if (!target || isMenuOrDialogElement(target)) return '';
            const dirAuto = target.closest('[dir="auto"]');
            if (dirAuto) {
                const txt = (dirAuto.innerText || dirAuto.textContent || '').trim();
                const lower = txt.toLowerCase();
                const EXCLUDED = ['copy', 'copy text', 'copy message', 'reply', 'forward', 'report', 'like', 'delete', 'cancel', 'seen', 'delivered'];
                if (txt.length > 0 && !EXCLUDED.includes(lower) && !lower.startsWith('active ') && !lower.startsWith('seen ')) {
                    return txt;
                }
            }
            const row = target.closest('[role="listitem"], [role="row"], [data-testid*="message"], [data-testid*="incoming"], [data-testid*="outgoing"]');
            if (row) {
                const nodes = row.querySelectorAll('[dir="auto"]');
                for (let i = 0; i < nodes.length; i++) {
                    const txt = (nodes[i].innerText || nodes[i].textContent || '').trim();
                    const lower = txt.toLowerCase();
                    const EXCLUDED = ['copy', 'copy text', 'copy message', 'reply', 'forward', 'report', 'like', 'delete', 'cancel', 'seen', 'delivered'];
                    if (txt.length > 0 && !EXCLUDED.includes(lower) && !lower.startsWith('active ') && !lower.startsWith('seen ')) {
                        return txt;
                    }
                }
            }
            return '';
        }

        ['pointerdown', 'touchstart', 'mousedown'].forEach(function (evt) {
            document.addEventListener(evt, function (e) {
                try {
                    trackActivePost(e.target);
                    const text = extractMessageTextFromTarget(e.target);
                    if (text) {
                        lastTappedDmText = text;
                        lastTappedDmTimestamp = Date.now();
                    }
                } catch (_) {}
            }, { capture: true, passive: true });
        });

        window.addEventListener('copy', function (e) {
            try {
                if (e && e.clipboardData && typeof e.clipboardData.setData === 'function') {
                    const origSet = e.clipboardData.setData;
                    e.clipboardData.setData = function (format, data) {
                        try {
                            if (data && (!format || String(format).toLowerCase().includes('text'))) {
                                dispatchCopyEvent(data);
                            }
                        } catch (_) {}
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
                if (!text && lastTappedDmText && (Date.now() - lastTappedDmTimestamp < 30000)) {
                    text = lastTappedDmText;
                }
                if (text) dispatchCopyEvent(text);
            } catch (_) {}
        }, true);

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
                                    if (lastActivePostUrl && (Date.now() - lastActivePostTimestamp < 60000)) {
                                        urlToCopy = lastActivePostUrl;
                                    }
                                }
                                if (!urlToCopy || isBareInstagramRootUrl(urlToCopy)) {
                                    const path = window.location.pathname || '';
                                    if (path.startsWith('/p/') || path.startsWith('/reel/')) {
                                        urlToCopy = window.location.href;
                                    } else {
                                        const prof = getProfileUrlIfOnProfilePage();
                                        if (prof) urlToCopy = prof;
                                    }
                                }

                                if (urlToCopy && !isBareInstagramRootUrl(urlToCopy)) {
                                    dispatchCopyEvent(urlToCopy);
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

        document.addEventListener('click', function (e) {
            try {
                const target = e.target;
                if (!target) return;
                trackActivePost(target);

                const btn = target.closest('button, [role="button"], [role="menuitem"], a, li, div[tabindex]');
                if (!btn) return;

                const rawLabel = (btn.innerText || btn.textContent || btn.getAttribute('aria-label') || '').trim();
                const cleanLabel = rawLabel.toLowerCase();

                // 1. Copy button in DMs or Comments
                const isCopyBtn = cleanLabel === 'copy' ||
                                  cleanLabel === 'copy text' ||
                                  cleanLabel === 'copy message' ||
                                  cleanLabel === 'kopieren' ||
                                  cleanLabel === 'copiar' ||
                                  cleanLabel === 'copier' ||
                                  cleanLabel === 'copia' ||
                                  cleanLabel.includes('copy text') ||
                                  cleanLabel.includes('copy message') ||
                                  cleanLabel.includes('text kopieren') ||
                                  cleanLabel.includes('copiar mensaje') ||
                                  cleanLabel.includes('copiar texto');

                if (isCopyBtn) {
                    let textToCopy = '';
                    if (lastTappedDmText && (Date.now() - lastTappedDmTimestamp < 30000)) {
                        textToCopy = lastTappedDmText;
                    }
                    if (!textToCopy && window.getSelection) {
                        const sel = window.getSelection().toString();
                        if (sel && sel.trim()) textToCopy = sel.trim();
                    }
                    if (textToCopy) {
                        dispatchCopyEvent(textToCopy);
                    }
                    return;
                }

                // 2. Profile Link Copy: ONLY when explicitly copying a profile
                const isExplicitProfileCopy = cleanLabel.includes('copy profile') ||
                                              cleanLabel.includes('profil-link') ||
                                              cleanLabel.includes('enlace del perfil') ||
                                              cleanLabel.includes('lien du profil') ||
                                              cleanLabel.includes('profil-url');

                const profileUrl = getProfileUrlIfOnProfilePage();
                const isHeaderProfileBtn = profileUrl && (btn.closest('header, [role="banner"]') || !btn.closest('article'));

                if (isExplicitProfileCopy || (cleanLabel.includes('copy link') && isHeaderProfileBtn && !lastActivePostUrl)) {
                    if (profileUrl) {
                        dispatchCopyEvent(profileUrl);
                        setTimeout(transformLinkModal, 50);
                        setTimeout(transformLinkModal, 150);
                        setTimeout(transformLinkModal, 300);
                        return;
                    }
                }

                // 3. Post / Reel Link Copy: when clicking "Copy Link" on a post or reel
                if (cleanLabel.includes('copy link') || cleanLabel.includes('link kopieren') || cleanLabel.includes('copiar enlace') || cleanLabel.includes('copier le lien') || cleanLabel.includes('copia link')) {
                    let postUrlToCopy = '';
                    const openDialog = target.closest('div[role="dialog"]') || document.querySelector('div[role="dialog"]');
                    if (openDialog) {
                        postUrlToCopy = extractUrlFromDialog(openDialog);
                    }
                    if (!postUrlToCopy && lastActivePostUrl && (Date.now() - lastActivePostTimestamp < 60000)) {
                        postUrlToCopy = lastActivePostUrl;
                    }
                    if (!postUrlToCopy) {
                        const path = window.location.pathname || '';
                        if (path.startsWith('/p/') || path.startsWith('/reel/')) {
                            postUrlToCopy = window.location.href;
                        }
                    }

                    // Only dispatch if we found an actual post/reel URL! NEVER dispatch bare root
                    if (postUrlToCopy && !isBareInstagramRootUrl(postUrlToCopy)) {
                        dispatchCopyEvent(postUrlToCopy);
                    }
                    setTimeout(transformLinkModal, 50);
                    setTimeout(transformLinkModal, 150);
                    setTimeout(transformLinkModal, 300);
                    return;
                }

                // 4. "Select Post Link" button in link modal
                if (cleanLabel.includes('select post link') || cleanLabel.includes('select profile link') || cleanLabel.includes('select link') || cleanLabel.includes('select text')) {
                    setTimeout(function () {
                        const dialog = target.closest('[role="dialog"]') || document.querySelector('div[role="dialog"]');
                        if (dialog) {
                            let url = extractUrlFromDialog(dialog);
                            if (!url || isBareInstagramRootUrl(url)) {
                                if (lastActivePostUrl && (Date.now() - lastActivePostTimestamp < 60000)) {
                                    url = lastActivePostUrl;
                                }
                            }
                            if (url && !isBareInstagramRootUrl(url)) {
                                dispatchCopyEvent(url);
                            }
                        }
                        transformLinkModal();
                    }, 50);
                }
            } catch (_) {}
        }, true);

        try {
            let modalCheckTimer = null;
            const scheduleLinkModalCheck = function () {
                if (modalCheckTimer) return;
                modalCheckTimer = setTimeout(function () {
                    modalCheckTimer = null;
                    transformLinkModal();
                }, 80);
            };
            const observer = new MutationObserver(function(mutations) {
                for (let i = 0; i < mutations.length; i++) {
                    const added = mutations[i].addedNodes;
                    for (let j = 0; j < added.length; j++) {
                        const node = added[j];
                        if (node && node.nodeType === 1) {
                            const role = node.getAttribute && node.getAttribute('role');
                            if (role === 'dialog' || role === 'presentation' || (node.querySelector && node.querySelector('[role="dialog"]'))) {
                                scheduleLinkModalCheck();
                                return;
                            }
                        }
                    }
                }
            });
            const root = document.body || document.documentElement;
            if (root) {
                observer.observe(root, { childList: true, subtree: true });
            }
        } catch (_) {}
    } catch (_) {}

    const STYLE_ID = 'focusgram-native-feel-styles';

    const CSS_RULES = `
        * {
            -ms-overflow-style: none !important;
            scrollbar-width: none !important;
        }
        *::-webkit-scrollbar {
            display: none !important;
            width: 0 !important;
            height: 0 !important;
        }

        * {
            -webkit-tap-highlight-color: transparent !important;
            -webkit-touch-callout: none !important;
        }

        /* Restrict selection to editable surfaces so non-editable elements cannot be selected or trigger browser menus. */
        *:not(input):not(textarea):not([contenteditable="true"]):not([contenteditable=""]):not([role="textbox"]) {
            -webkit-user-select: none !important;
            user-select: none !important;
            -webkit-touch-callout: none !important;
        }
        input, textarea, [contenteditable="true"], [contenteditable=""], [role="textbox"] {
            -webkit-user-select: text !important;
            user-select: text !important;
        }

        /* Scoped selection surfaces only active when explicit text selection is allowed */
        body.focusgram-selection-enabled div[role="dialog"],
        body.focusgram-selection-enabled [role="listitem"] [dir="auto"],
        body.focusgram-selection-enabled header section [dir="auto"] {
            -webkit-user-select: text !important;
            user-select: text !important;
        }

        /* Center and elevate the Link modal so it never sits beside the share sheet */
        div[role="dialog"]:has(input) {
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
        /* When link dialog is open, hide any background Share-to sheets or action sheets */
        body:has(div[role="dialog"] input) div[role="dialog"]:not(:has(input)) {
            display: none !important;
        }
        body:has(div[role="dialog"] input) div[aria-label*="Share" i]:not(:has(input)) {
            display: none !important;
        }

        /* Compact modern modal styling for general Instagram dialogs */
        div[role="dialog"]:not([data-fg-comments-sheet]):not(:has(ul[class*="comment"])):not(:has(article)):not(:has(video)):not(:has(input)) {
            max-width: 320px !important;
            width: 88% !important;
            max-height: 70vh !important;
            border-radius: 20px !important;
            margin: auto !important;
            overflow: hidden !important;
            box-shadow: 0 12px 36px rgba(0, 0, 0, 0.5) !important;
        }

        html, body, [data-fg-reel-scroller], div[style*="overflow"], main {
            -webkit-overflow-scrolling: touch !important;
        }

        *:focus, *:focus-visible {
            outline: none !important;
        }
    `;

    function injectNativeStyles() {
        if (document.getElementById(STYLE_ID)) return;
        const style = document.createElement('style');
        style.id = STYLE_ID;
        style.type = 'text/css';
        style.appendChild(document.createTextNode(CSS_RULES));
        const head = document.head || document.documentElement;
        if (head) {
            head.appendChild(style);
        }
    }

    function applyScrollSmoothing() {
        try {
            document.documentElement.style.setProperty('-webkit-overflow-scrolling', 'touch');
            document.documentElement.style.setProperty('overflow-scrolling', 'touch');
            document.documentElement.style.scrollBehavior = 'auto';
        } catch (_) {}
    }

    function setupKeyboardViewportFix() {
        // Debounce resize events to nudge Instagram layout system on Android IME opening without re-triggering ourselves.
        let resizeTimer = null;
        let isDispatchingResizeNudge = false;
        function nudgeLayout() {
            if (isDispatchingResizeNudge) return;
            clearTimeout(resizeTimer);
            resizeTimer = setTimeout(() => {
                try {
                    isDispatchingResizeNudge = true;
                    window.dispatchEvent(new Event('resize'));
                } catch (_) {
                } finally {
                    isDispatchingResizeNudge = false;
                }
            }, 80);
        }

        window.addEventListener('resize', nudgeLayout, { passive: true });

        if (window.visualViewport) {
            window.visualViewport.addEventListener('resize', nudgeLayout, { passive: true });
        }
    }

    const DM_EXTENDED_FILE_ACCEPT =
        '.docx,.json,.csv,.md,.html,.htm,.pdf,.pptx,.xlsx,.avi,.mov,.mp4,.ogg,.ogv,.wmv,.webm,' +
        '.mp3,.wav,.oga,.odt,.ods,.odp,.gif,.bin,.cff,.otf,.ttf,.sfd,.woff,.woff2,' +
        '.epub,.pdb,.snb,.lrf,.mobi,.fb2,.azw3,.cpp,.c,.test,.sql,.txt,' +
        'image/*,video/*,audio/*,application/*,text/*,*/*';

    function isDirectChatRoute() {
        try {
            const path = (window.location.pathname || '').toLowerCase();
            return path === '/direct' || path.startsWith('/direct/');
        } catch (_) {
            return false;
        }
    }

    function isDmExtendedFileUploadEnabled() {
        if (window.__fgFilterConfig && typeof window.__fgFilterConfig.dmExtendedFileUploadEnabled === 'boolean') {
            return window.__fgFilterConfig.dmExtendedFileUploadEnabled;
        }
        if (window.__FOCUSGRAM_CONFIG__ && typeof window.__FOCUSGRAM_CONFIG__.dmExtendedFileUploadEnabled === 'boolean') {
            return window.__FOCUSGRAM_CONFIG__.dmExtendedFileUploadEnabled;
        }
        return true;
    }

    function enhanceFileInputsForVideoSupport() {
        function patchInput(input) {
            if (!input || input.tagName !== 'INPUT' || input.type !== 'file') return;
            if (input.id === 'fg-dm-hidden-file-input') {
                if (input.getAttribute('accept') !== '*/*') {
                    input.setAttribute('accept', '*/*');
                }
                return;
            }
            // Never patch profile avatar uploads
            const path = (window.location.pathname || '').toLowerCase();
            if (path.includes('/accounts/edit')) return;

            const currentAccept = input.getAttribute('accept') || '';
            if (currentAccept && currentAccept.includes('image') && !currentAccept.includes('video')) {
                // Broaden accept attribute to allow video formats (MP4, MOV, WebM, etc.)
                input.setAttribute('accept', currentAccept + ',video/mp4,video/quicktime,video/webm,video/*');
            } else if (!currentAccept) {
                input.setAttribute('accept', 'image/*,video/*');
            }
        }

        window.__fgPatchDmFileInputs = function () {
            try {
                document.querySelectorAll('input[type="file"]').forEach(patchInput);
            } catch (_) {}
        };

        function createSyntheticDragEvent(type, dt, targetEl) {
            let cx = Math.round(window.innerWidth / 2);
            let cy = Math.round(window.innerHeight / 2);
            try {
                if (targetEl && targetEl.getBoundingClientRect) {
                    const rect = targetEl.getBoundingClientRect();
                    if (rect.width > 0 && rect.height > 0) {
                        cx = Math.round(rect.left + rect.width / 2);
                        cy = Math.round(rect.top + rect.height / 2);
                    }
                }
            } catch (_) {}
            let evt;
            try {
                evt = new DragEvent(type, {
                    bubbles: true,
                    cancelable: true,
                    composed: true,
                    view: window,
                    clientX: cx,
                    clientY: cy,
                    dataTransfer: dt
                });
            } catch (_) {
                evt = document.createEvent('Event');
                evt.initEvent(type, true, true);
            }
            if (!evt.dataTransfer) {
                try {
                    Object.defineProperty(evt, 'dataTransfer', { value: dt, configurable: true });
                } catch (_) {}
            }
            return evt;
        }

        function findReactDropTargets() {
            const matches = [];
            const seenEl = new Set();
            const seenProps = new Set();
            const nodes = document.querySelectorAll('div, section, main');
            for (let i = 0; i < nodes.length; i++) {
                const el = nodes[i];
                if (!el || seenEl.has(el) || el.closest('[role="textbox"], [contenteditable="true"]')) {
                    continue;
                }
                try {
                    const keys = Object.keys(el);
                    let props = null;
                    let fiber = null;
                    for (let k = 0; k < keys.length; k++) {
                        if (!props && keys[k].startsWith('__reactProps$')) {
                            const cand = el[keys[k]];
                            if (cand && (typeof cand.onDrop === 'function' || typeof cand.onDragEnter === 'function' || typeof cand.onDragOver === 'function')) {
                                props = cand;
                            }
                        } else if (!fiber && keys[k].startsWith('__reactFiber$')) {
                            fiber = el[keys[k]];
                        }
                    }
                    if (!props && fiber) {
                        let curFiber = fiber;
                        for (let step = 0; curFiber && step < 4; step++) {
                            const mp = curFiber.memoizedProps;
                            if (mp && (typeof mp.onDrop === 'function' || typeof mp.onDragEnter === 'function' || typeof mp.onDragOver === 'function')) {
                                props = mp;
                                break;
                            }
                            curFiber = curFiber.return;
                        }
                    }
                    if (props && !seenProps.has(props)) {
                        seenEl.add(el);
                        seenProps.add(props);
                        let depth = 0;
                        let cur = el;
                        while (cur && cur.parentElement) { depth++; cur = cur.parentElement; }
                        matches.push({ el: el, props: props, hasOnDrop: typeof props.onDrop === 'function', depth: depth });
                    }
                } catch (_) {}
            }
            matches.sort(function (a, b) {
                if (a.hasOnDrop !== b.hasOnDrop) return a.hasOnDrop ? -1 : 1;
                return b.depth - a.depth;
            });
            return matches;
        }

        function findDmDropTarget() {
            const reactCandidates = findReactDropTargets();
            if (reactCandidates.length > 0) return reactCandidates[0].el;
            // Fallback: DM message thread container (never Lexical [role="textbox"]).
            const selectors = [
                'main [role="grid"]',
                'main [role="list"]',
                'div[role="main"] [role="grid"]',
                'div[role="main"]',
                'main section',
                'main'
            ];
            for (let i = 0; i < selectors.length; i++) {
                const el = document.querySelector(selectors[i]);
                if (el && !el.closest('[role="dialog"], [aria-modal="true"]')) {
                    const r = el.getBoundingClientRect();
                    if (r.width > 80 && r.height > 80) return el;
                }
            }
            return document.querySelector('main') || document.body;
        }

        function buildSpecDropDataTransfer(dt, fileArray) {
            const filesObj = (dt && dt.files && dt.files.length > 0) ? dt.files : fileArray;
            const itemsList = fileArray.map(function (f) {
                return {
                    kind: 'file',
                    type: f.type || 'application/octet-stream',
                    getAsFile: function () { return f; },
                    webkitGetAsEntry: function () { return null; }
                };
            });
            const typesArr = ['Files'];
            typesArr.contains = function (v) { return typesArr.indexOf(v) !== -1; };
            return {
                files: filesObj,
                items: itemsList,
                types: typesArr,
                dropEffect: 'copy',
                effectAllowed: 'all',
                getData: function () { return ''; },
                setData: function () {},
                clearData: function () {},
                setDragImage: function () {}
            };
        }

        function makeSyntheticReactDropEvent(type, specDt, nativeDt, currentTarget) {
            const nativeEvt = createSyntheticDragEvent(type, nativeDt, currentTarget);
            let prevented = false;
            let stopped = false;
            return {
                type: type,
                bubbles: true,
                cancelable: true,
                defaultPrevented: false,
                eventPhase: 3,
                timeStamp: Date.now(),
                detail: 0,
                button: 0,
                buttons: 0,
                altKey: false,
                ctrlKey: false,
                metaKey: false,
                shiftKey: false,
                view: window,
                relatedTarget: null,
                target: currentTarget,
                currentTarget: currentTarget,
                nativeEvent: nativeEvt,
                dataTransfer: specDt,
                getModifierState: function () { return false; },
                isDefaultPrevented: function () { return prevented; },
                isPropagationStopped: function () { return stopped; },
                preventDefault: function () { prevented = true; this.defaultPrevented = true; try { nativeEvt.preventDefault(); } catch (_) {} },
                stopPropagation: function () { stopped = true; try { nativeEvt.stopPropagation(); } catch (_) {} },
                persist: function () {}
            };
        }

        function findDmTextboxEl() {
            const fields = document.querySelectorAll('main [role="textbox"], main [contenteditable="true"], main textarea, [role="textbox"], [contenteditable="true"], textarea');
            for (let i = 0; i < fields.length; i++) {
                const f = fields[i];
                if (!f || f.closest('[role="dialog"], [aria-modal="true"]')) continue;
                const r = f.getBoundingClientRect();
                if (r.width >= 40 && r.height >= 12) return f;
            }
            return null;
        }

        function snapshotNativeDmUi() {
            const main = document.querySelector('main, [role="main"]') || document.body;
            const composerInfo = findNativeDmComposer();
            const composer = composerInfo ? composerInfo.composer : null;
            return {
                rows: main ? main.querySelectorAll('[role="row"], [role="listitem"]').length : 0,
                indicators: main ? main.querySelectorAll('img, video, audio, [role="progressbar"], [aria-label*="Remove" i], [aria-label*="Send" i]').length : 0,
                composerLen: composer ? composer.innerHTML.length : 0
            };
        }

        function hasNativeDmUiChanged(before) {
            if (!before) return false;
            const after = snapshotNativeDmUi();
            return after.rows !== before.rows ||
                after.indicators !== before.indicators ||
                Math.abs(after.composerLen - before.composerLen) > 20;
        }

        function tryNativePasteAndInputFallback(dt, specDt, baseline) {
            const textbox = findDmTextboxEl();
            if (textbox) {
                try {
                    let pasteEvt;
                    try {
                        pasteEvt = new ClipboardEvent('paste', {
                            bubbles: true,
                            cancelable: true,
                            composed: true,
                            clipboardData: dt
                        });
                    } catch (_) {
                        pasteEvt = document.createEvent('Event');
                        pasteEvt.initEvent('paste', true, true);
                    }
                    if (!pasteEvt.clipboardData || !pasteEvt.clipboardData.files || pasteEvt.clipboardData.files.length === 0) {
                        try { Object.defineProperty(pasteEvt, 'clipboardData', { value: specDt, configurable: true }); } catch (_) {}
                    }
                    textbox.dispatchEvent(pasteEvt);
                } catch (_) {}
            }

            setTimeout(function () {
                if (hasNativeDmUiChanged(baseline)) return;
                const igInput = document.querySelector('main input[type="file"]:not(#fg-dm-hidden-file-input), form input[type="file"]:not(#fg-dm-hidden-file-input), input[type="file"]:not(#fg-dm-hidden-file-input)');
                if (igInput && dt && dt.files && dt.files.length > 0) {
                    const origAccept = igInput.getAttribute('accept');
                    try {
                        igInput.setAttribute('accept', '*/*');
                        igInput.dataset.fgBypassNativeIntercept = '1';
                        igInput.files = dt.files;
                        igInput.dispatchEvent(new Event('input', { bubbles: true }));
                        igInput.dispatchEvent(new Event('change', { bubbles: true }));
                    } catch (_) {}
                    setTimeout(function () {
                        try { delete igInput.dataset.fgBypassNativeIntercept; } catch (_) {}
                        try {
                            if (origAccept) igInput.setAttribute('accept', origAccept);
                            else igInput.removeAttribute('accept');
                        } catch (_) {}
                    }, 350);
                }
                setTimeout(function () {
                    if (!hasNativeDmUiChanged(baseline)) {
                        dispatchNativeDmDomDrop(dt, findDmDropTarget());
                    }
                }, 220);
            }, 220);
        }

        function dispatchDmDropFiles(fileList) {
            if (!fileList || !fileList.length) return;
            const fileArray = Array.from(fileList);

            const dt = new DataTransfer();
            for (let i = 0; i < fileArray.length; i++) {
                try {
                    dt.items.add(fileArray[i]);
                } catch (_) {}
            }
            const specDt = buildSpecDropDataTransfer(dt, fileArray);
            const baseline = snapshotNativeDmUi();
            const reactCandidates = findReactDropTargets();
            const onDropCandidates = reactCandidates.filter(function (c) { return c.hasOnDrop; });
            console.warn('[FocusGram DM-NF] dispatchDmDropFiles files=' + fileArray.length + ', reactCandidates=' + reactCandidates.length + ', onDrop=' + onDropCandidates.length);

            if (onDropCandidates.length > 0) {
                const candidate = onDropCandidates[0];
                try {
                    if (typeof candidate.props.onDragEnter === 'function') {
                        candidate.props.onDragEnter(makeSyntheticReactDropEvent('dragenter', specDt, dt, candidate.el));
                    }
                    if (typeof candidate.props.onDragOver === 'function') {
                        candidate.props.onDragOver(makeSyntheticReactDropEvent('dragover', specDt, dt, candidate.el));
                    }
                    setTimeout(function () {
                        try {
                            const refreshed = findReactDropTargets().filter(function (c) { return c.hasOnDrop; })[0] || candidate;
                            if (typeof refreshed.props.onDragOver === 'function') {
                                refreshed.props.onDragOver(makeSyntheticReactDropEvent('dragover', specDt, dt, refreshed.el));
                            }
                            const reactDrop = makeSyntheticReactDropEvent('drop', specDt, dt, refreshed.el);
                            refreshed.props.onDrop(reactDrop);
                            const accepted = reactDrop.defaultPrevented || reactDrop.isDefaultPrevented();
                            console.warn('[FocusGram DM-NF] React onDrop accepted=' + accepted);
                            if (typeof refreshed.props.onDragLeave === 'function') {
                                refreshed.props.onDragLeave(makeSyntheticReactDropEvent('dragleave', specDt, dt, refreshed.el));
                            }
                            setTimeout(function () {
                                if (!hasNativeDmUiChanged(baseline)) {
                                    tryNativePasteAndInputFallback(dt, specDt, baseline);
                                }
                            }, accepted ? 260 : 120);
                        } catch (errD) {
                            console.warn('[FocusGram DM-NF] React onDrop threw:', errD && errD.message);
                            tryNativePasteAndInputFallback(dt, specDt, baseline);
                        }
                    }, 90);
                    return;
                } catch (errE) {
                    console.warn('[FocusGram DM-NF] React onDragEnter/Over threw:', errE && errE.message);
                }
            }

            tryNativePasteAndInputFallback(dt, specDt, baseline);
        }

        function dispatchNativeDmDomDrop(dt, target) {
            const primary = target || findDmDropTarget();
            const main = document.querySelector('main') || document.body;
            const targets = [primary, main, document].filter(function (node, index, all) {
                return node && all.indexOf(node) === index;
            });
            let handled = false;
            for (let i = 0; i < targets.length && !handled; i++) {
                const dropTarget = targets[i];
                try {
                    dropTarget.dispatchEvent(createSyntheticDragEvent('dragenter', dt, primary || dropTarget));
                    dropTarget.dispatchEvent(createSyntheticDragEvent('dragover', dt, primary || dropTarget));
                    const dropEvent = createSyntheticDragEvent('drop', dt, primary || dropTarget);
                    handled = !dropTarget.dispatchEvent(dropEvent) || dropEvent.defaultPrevented;
                } catch (error) {
                    console.warn('[FocusGram DM-NF] DOM drag/drop fallback failed:', error && error.message);
                }
            }
            console.warn('[FocusGram DM-NF] DOM drag/drop fallback handled=' + handled);
        }

        if (typeof window.__fgDispatchDmDropFiles !== 'function') {
            window.__fgDispatchDmDropFiles = dispatchDmDropFiles;
        }

        function ensureDmHiddenFileInput() {
            let hiddenInput = document.getElementById('fg-dm-hidden-file-input');
            if (hiddenInput) {
                if (hiddenInput.getAttribute('accept') !== '*/*') {
                    hiddenInput.setAttribute('accept', '*/*');
                }
                return hiddenInput;
            }
            hiddenInput = document.createElement('input');
            hiddenInput.id = 'fg-dm-hidden-file-input';
            hiddenInput.type = 'file';
            hiddenInput.multiple = true;
            hiddenInput.setAttribute('accept', '*/*');
            hiddenInput.style.cssText = 'position:fixed!important;left:0!important;top:0!important;width:1px!important;height:1px!important;opacity:0.01!important;pointer-events:none!important;z-index:-1!important;';
            const host = document.body || document.documentElement;
            if (host) host.appendChild(hiddenInput);
            return hiddenInput;
        }

        function findNativeDmComposer() {
            const fields = document.querySelectorAll('main [role="textbox"], main textarea, main [contenteditable="true"], [role="textbox"], textarea, [contenteditable="true"]');
            for (const field of fields) {
                if (!field || field.closest('[role="dialog"], [aria-modal="true"]')) continue;
                const fr = field.getBoundingClientRect();
                if (fr.width < 40 || fr.height < 12) continue;
                let node = field.parentElement;
                let fallback = null;
                for (let depth = 0; node && depth < 12 && node !== document.body && node.tagName !== 'MAIN'; depth++, node = node.parentElement) {
                    const r = node.getBoundingClientRect();
                    if (r.width >= 180 && r.height >= 28 && r.height <= 190) {
                        if (!fallback) fallback = node;
                        if (node.querySelector('button, [role="button"], input[type="file"]')) return { composer: node, field };
                    }
                }
                if (fallback) return { composer: fallback, field };
            }
            return null;
        }

        function createNativeDmPaperclip() {
            const ns = 'http://www.w3.org/2000/svg';
            const svg = document.createElementNS(ns, 'svg');
            svg.setAttribute('viewBox', '0 0 24 24');
            svg.setAttribute('fill', 'none');
            svg.setAttribute('stroke', 'currentColor');
            svg.setAttribute('stroke-width', '2');
            svg.setAttribute('stroke-linecap', 'round');
            svg.setAttribute('stroke-linejoin', 'round');
            svg.style.cssText = 'display:block!important;width:20px!important;height:20px!important;flex:none!important;';
            const path = document.createElementNS(ns, 'path');
            path.setAttribute('d', 'M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48');
            svg.appendChild(path);
            return svg;
        }

        function syncNativeDmAttachmentControls() {
            if (!isDirectChatRoute() || !isDmExtendedFileUploadEnabled()) return;
            const found = findNativeDmComposer();
            if (found && !document.getElementById('fg-dm-attach-btn')) {
                const { composer, field } = found;
                const button = document.createElement('label');
                button.id = 'fg-dm-attach-btn';
                button.setAttribute('for', 'fg-dm-hidden-file-input');
                button.setAttribute('role', 'button');
                button.setAttribute('tabindex', '0');
                button.setAttribute('aria-label', 'Attach document or file');
                button.setAttribute('title', 'Attach file');
                button.dataset.fgDmAttachBtn = '1';
                button.style.cssText = 'display:inline-flex!important;align-items:center!important;justify-content:center!important;position:relative!important;z-index:2147483647!important;width:36px!important;height:36px!important;min-width:36px!important;margin:0 4px!important;padding:0!important;border:0!important;border-radius:9999px!important;background:rgba(128,128,128,.18)!important;color:inherit!important;cursor:pointer!important;pointer-events:auto!important;flex-shrink:0!important;';
                button.appendChild(createNativeDmPaperclip());
                const actions = composer.querySelectorAll('button, [role="button"]');
                let anchor = null;
                for (const candidate of actions) {
                    if (!candidate.contains(field) && !field.contains(candidate)) { anchor = candidate; break; }
                }
                if (anchor && anchor.parentElement) anchor.parentElement.insertBefore(button, anchor);
                else composer.appendChild(button);
            }

            if (document.documentElement && document.documentElement.dataset.fgDmDlActive === '1') return;
            const main = document.querySelector('main') || document.body;
            if (!main) return;
            const extension = /\.(docx?|json|csv|md|html?|pdf|pptx?|xlsx?|avi|mov|mp4|og[gva]|wmv|webm|mp3|wav|odt|ods|odp|gif|bin|cff|otf|ttf|sfd|woff2?|epub|pdb|snb|lrf|mobi|fb2|azw3|cpp|c|test|sql|txt|zip)(?:[?#].*)?$/i;
            for (const link of main.querySelectorAll('a[href]')) {
                if (link.closest('[data-fg-dm-composer], [role="dialog"], nav')) continue;
                if (link.dataset.fgDmDlBound === '1' && link.nextElementSibling?.matches('[data-fg-dm-file-dl="1"]')) continue;
                const href = link.getAttribute('href') || '';
                const text = (link.textContent || '').trim();
                const normalizedHref = href.trim().toLowerCase();
                if (!normalizedHref || normalizedHref.startsWith('#') || /^(?:javascript|data|vbscript):/.test(normalizedHref) || normalizedHref.includes('/direct/')) continue;
                if (!(link.hasAttribute('download') || /fbsbx\.com|lookaside/i.test(href) || extension.test(href) || extension.test(text))) continue;

                link.dataset.fgDmDlBound = '1';
                const button = document.createElement('button');
                button.type = 'button';
                button.dataset.fgDmFileDl = '1';
                button.setAttribute('aria-label', 'Download DM attachment');
                button.setAttribute('title', 'Download file');
                button.style.cssText = 'display:inline-flex!important;align-items:center!important;justify-content:center!important;width:30px!important;height:30px!important;min-width:30px!important;margin:4px!important;padding:0!important;border:1px solid rgba(255,255,255,.25)!important;border-radius:50%!important;background:rgba(20,20,24,.85)!important;color:#fff!important;position:relative!important;z-index:999!important;pointer-events:auto!important;';
                const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
                svg.setAttribute('viewBox', '0 0 24 24');
                svg.setAttribute('fill', 'none');
                svg.setAttribute('stroke', 'currentColor');
                svg.setAttribute('stroke-width', '2.2');
                svg.setAttribute('stroke-linecap', 'round');
                svg.setAttribute('stroke-linejoin', 'round');
                svg.style.cssText = 'width:16px!important;height:16px!important;display:block!important;';
                const p1 = document.createElementNS('http://www.w3.org/2000/svg', 'path');
                p1.setAttribute('d', 'M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4');
                const p2 = document.createElementNS('http://www.w3.org/2000/svg', 'polyline');
                p2.setAttribute('points', '7 10 12 15 17 10');
                const p3 = document.createElementNS('http://www.w3.org/2000/svg', 'line');
                p3.setAttribute('x1', '12'); p3.setAttribute('y1', '15'); p3.setAttribute('x2', '12'); p3.setAttribute('y2', '3');
                svg.append(p1, p2, p3);
                button.appendChild(svg);
                button.addEventListener('click', function (event) {
                    event.preventDefault();
                    event.stopPropagation();
                    const mediaUrl = link.href || href;
                    let name = (link.getAttribute('download') || '').trim();
                    if (!name) {
                        try { name = decodeURIComponent(new URL(mediaUrl, window.location.origin).pathname.split('/').pop() || ''); } catch (_) {}
                    }
                    if (!name) name = 'focusgram_dm_file';
                    window.location.assign('focusgram-download://dm?url=' + encodeURIComponent(mediaUrl) + '&filename=' + encodeURIComponent(name));
                });
                if (link.parentElement) link.parentElement.insertBefore(button, link.nextSibling);
            }
        }

        ensureDmHiddenFileInput();
        syncNativeDmAttachmentControls();
        const dmAttachmentObserver = new MutationObserver(function () { syncNativeDmAttachmentControls(); });
        dmAttachmentObserver.observe(document.documentElement, { childList: true, subtree: true });
        setInterval(syncNativeDmAttachmentControls, 1000);

        window.__fgTriggerDmDropPicker = function () {
            if (!isDirectChatRoute() || !isDmExtendedFileUploadEnabled()) return false;
            const hiddenInput = ensureDmHiddenFileInput();
            if (!hiddenInput) return false;
            hiddenInput.value = '';
            hiddenInput.click();
            return true;
        };

        ensureDmHiddenFileInput();

        // Defer #fg-dm-attach-btn clicks cleanly to native <label for="fg-dm-hidden-file-input">
        // or fallback programmatically only when clicked element is not a <label>.
        document.addEventListener('click', function (e) {
            const target = e.target;
            const attachBtn = target && target.closest ? target.closest('#fg-dm-attach-btn, [data-fg-dm-attach-btn="1"]') : null;
            if (!attachBtn || attachBtn.tagName === 'LABEL') return;
            e.preventDefault();
            e.stopImmediatePropagation();
            window.__fgTriggerDmDropPicker();
        }, true);

        document.addEventListener('focusgram:trigger-dm-file-picker', function () {
            window.__fgTriggerDmDropPicker();
        });

        // Fallback handler only if focusgram_content's MAIN-WORLD drop dispatcher hasn't handled it
        document.addEventListener('change', function (e) {
            const target = e.target;
            if (!target || target.tagName !== 'INPUT' || target.type !== 'file') return;
            if (target.dataset && target.dataset.fgBypassNativeIntercept === '1') return;
            if (target.id === 'fg-dm-hidden-file-input') {
                if (target.dataset.fgHandledChange === '1') return;
                const hiddenFiles = target.files ? Array.from(target.files) : [];
                console.warn('[FocusGram DM-NF] #fg-dm-hidden-file-input change caught in native_feel.js, files=' + hiddenFiles.length);
                target.dataset.fgHandledChange = '1';
                if (hiddenFiles.length > 0) {
                    if (typeof window.__fgDispatchDmDropFiles === 'function') {
                        window.__fgDispatchDmDropFiles(hiddenFiles);
                    } else {
                        dispatchDmDropFiles(hiddenFiles);
                    }
                }
                setTimeout(function () {
                    try { target.value = ''; } catch (_) {}
                    try { delete target.dataset.fgHandledChange; } catch (_) {}
                }, 1500);
                return;
            }
            if (!isDirectChatRoute() || !isDmExtendedFileUploadEnabled()) return;
            const files = target.files ? Array.from(target.files) : [];
            if (!files.length) return;
            const hasNonVisual = files.some(function (f) {
                const t = (f.type || '').toLowerCase();
                return !t || (!t.startsWith('image/') && !t.startsWith('video/'));
            });
            if (hasNonVisual) {
                e.stopImmediatePropagation();
                e.preventDefault();
                try { target.value = ''; } catch (_) {}
                if (typeof window.__fgDispatchDmDropFiles === 'function') {
                    window.__fgDispatchDmDropFiles(files);
                } else {
                    dispatchDmDropFiles(files);
                }
            }
        }, true);

        // Patch any existing inputs immediately
        window.__fgPatchDmFileInputs();

        if (window.__fgFileInputsEnhanced) return;
        window.__fgFileInputsEnhanced = true;

        // Intercept pointer/click before it triggers onFilePrompt to guarantee accept attribute is expanded
        document.addEventListener('pointerdown', function(e) {
            const target = e.target;
            if (!target) return;
            const trigger = target.closest('button, [role="button"], a, div[role="menuitem"], label');
            const ownForm = trigger ? trigger.closest('form') : null;
            const formInput = (ownForm && ownForm.querySelectorAll('button, [role="button"], a[href]').length <= 1)
                ? ownForm.querySelector('input[type="file"]')
                : null;
            const fileInput = (target.tagName === 'INPUT' && target.type === 'file') ? target :
                              (trigger ? (trigger.querySelector('input[type="file"]') || formInput) : null);
            if (fileInput) {
                patchInput(fileInput);
            }
        }, { capture: true, passive: true });

        // Observe dynamically created upload dialogs (e.g. DM media buttons, Story camera, New Post)
        const observer = new MutationObserver(function(mutations) {
            for (let i = 0; i < mutations.length; i++) {
                const added = mutations[i].addedNodes;
                for (let j = 0; j < added.length; j++) {
                    const node = added[j];
                    if (node.nodeType === 1) {
                        if (node.tagName === 'INPUT' && node.type === 'file') {
                            patchInput(node);
                        } else if (node.querySelectorAll) {
                            node.querySelectorAll('input[type="file"]').forEach(patchInput);
                        }
                    }
                }
            }
        });
        observer.observe(document.documentElement, { childList: true, subtree: true });
    }

    function setupMediaUploadBridge() {
        if (window.__fgMediaUploadBridgeInitialized) return;
        window.__fgMediaUploadBridgeInitialized = true;

        // Only forward taps to an input[type="file"] owned by the tapped upload control.
        // Never walk up to trigger.parentElement: the home Stories tray places "Your story"'s
        // file input inside the shared tray parent, so checking siblings hijacks taps on
        // other users' stories into the upload picker.
        document.addEventListener('click', function(e) {
            const target = e.target;
            if (!target) return;
            if (target.tagName === 'INPUT' && target.type === 'file') return;

            const trigger = target.closest('button, [role="button"], a, div[role="menuitem"], label');
            if (!trigger || trigger.tagName === 'LABEL') return;

            const ariaLabel = trigger.getAttribute('aria-label') || '';
            if (trigger.matches('a[href*="/stories/"]') ||
                trigger.querySelector('a[href*="/stories/"], [aria-label*="Story by" i]') ||
                /story\s+by/i.test(ariaLabel)) {
                return;
            }
            if (trigger.querySelectorAll('button, [role="button"], a[href]').length > 1) {
                return;
            }

            let fileInput = trigger.querySelector('input[type="file"]');
            if (!fileInput) {
                const ownForm = trigger.closest('form');
                if (ownForm &&
                    ownForm.querySelectorAll('button, [role="button"], a[href]').length <= 1 &&
                    !ownForm.querySelector('a[href*="/stories/"], [aria-label*="Story by" i]')) {
                    fileInput = ownForm.querySelector('input[type="file"]');
                }
            }

            if (fileInput && fileInput !== target) {
                try {
                    fileInput.click();
                } catch (_) {}
            }
        }, { capture: true, passive: true });
    }

    function preventLandscapeOrientationLock() {
        // Blocks web pages / HTML5 video players from forcing device orientation into landscape
        // when portrait-only mode is active in FocusGram settings.
        try {
            if (screen.orientation && typeof screen.orientation.lock === 'function') {
                const origLock = screen.orientation.lock.bind(screen.orientation);
                screen.orientation.lock = function(orientation) {
                    const isPortraitOnly = !window.__FOCUSGRAM_CONFIG__ || window.__FOCUSGRAM_CONFIG__.portraitOnly !== false;
                    if (isPortraitOnly && orientation && typeof orientation === 'string' && orientation.includes('landscape')) {
                        return Promise.resolve();
                    }
                    return origLock(orientation);
                };
            }
        } catch (_) {}
    }

    // Unicode mathematical alphanumeric font mapping offsets for the bio styler.
    const BIO_FONT_MAPS = {
        normal: null,
        bold: { u: 0x1D400, l: 0x1D41A, d: 0x1D7CE },
        sans: { u: 0x1D5D4, l: 0x1D5EE, d: 0x1D7EC },
        sans_italic: { u: 0x1D608, l: 0x1D622, d: null },
        mono: { u: 0x1D670, l: 0x1D68A, d: 0x1D7F6 },
        gothic: { u: 0x1D56C, l: 0x1D586, d: null },
        script: { u: 0x1D4D0, l: 0x1D4EA, d: null }
    };

    let activeBioStyle = 'bold';
    let activeBioTarget = null;
    let bioInlineBarEl = null;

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
        const placeholder = (el.placeholder || '').toLowerCase();
        const aria = (el.getAttribute('aria-label') || '').toLowerCase();
        if (name === 'biography' || name === 'bio' || placeholder === 'bio' || aria === 'bio') return true;
        const path = (window.location.pathname || '').toLowerCase();
        if (path.includes('/accounts/edit') && (el.tagName === 'TEXTAREA' || el.tagName === 'INPUT')) return true;
        return false;
    }

    function updateBioCharCounter(target) {
        const el = target || activeBioTarget || document.getElementById('pepBio');
        const counter = document.getElementById('fg-bio-counter');
        if (!el || !counter) return;

        const text = el.value || el.textContent || '';
        const codePoints = Array.from(text).length;

        counter.textContent = `${codePoints} / 150`;
        if (codePoints > 140) {
            counter.style.color = '#ef4444';
        } else if (codePoints > 120) {
            counter.style.color = '#f59e0b';
        } else {
            counter.style.color = '#8e8e8e';
        }
    }

    function setReactInputValue(input, val) {
        if (!input) return;
        try {
            const proto = window.HTMLTextAreaElement ? window.HTMLTextAreaElement.prototype : Object.getPrototypeOf(input);
            const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
            if (setter) {
                setter.call(input, val);
            } else {
                input.value = val;
            }
            input.dispatchEvent(new Event('input', { bubbles: true }));
            input.dispatchEvent(new Event('change', { bubbles: true }));
        } catch (_) {
            input.value = val;
        }
    }

    function applyBioStyleToTarget(styleId) {
        activeBioStyle = styleId;
        const target = activeBioTarget || document.getElementById('pepBio') || document.querySelector('textarea[aria-label="Bio"]');

        // Update inline chip states (native Instagram Stories pill style)
        document.querySelectorAll('.fg-bio-chip').forEach(c => {
            const isSelected = c.dataset.styleId === activeBioStyle;
            c.style.background = isSelected ? '#ffffff' : '#262626';
            c.style.borderColor = isSelected ? '#ffffff' : 'rgba(255, 255, 255, 0.15)';
            c.style.color = isSelected ? '#000000' : '#d1d5db';
            c.style.fontWeight = isSelected ? '600' : '500';
        });

        if (!target) return;

        // Apply style to active text selection if present; otherwise subsequent typing uses this style.
        const val = target.value || '';
        if (val && target.selectionStart !== undefined && target.selectionEnd !== undefined && target.selectionStart !== target.selectionEnd) {
            const start = target.selectionStart;
            const end = target.selectionEnd;
            const before = val.substring(0, start);
            const selected = val.substring(start, end);
            const after = val.substring(end);
            const converted = convertStringToStyle(selected, activeBioStyle);
            setReactInputValue(target, before + converted + after);
            target.setSelectionRange(start, start + converted.length);
        }
        updateBioCharCounter(target);
    }

    window.__fgSetBioStyle = applyBioStyleToTarget;

    function notifyBioFocus(focused) {
        try {
            window.postMessage({ type: 'FOCUSGRAM_BIO_FOCUSED', focused: focused }, '*');
            document.dispatchEvent(new CustomEvent('focusgram:bio-focused', { detail: { focused: focused } }));
            if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.sendMessage) {
                browser.runtime.sendMessage({ action: 'bioInputFocused', focused: focused }).catch(() => {});
            }
        } catch (_) {}
    }

    function mountBioInlineBar(textarea) {
        if (!textarea) return null;
        if (document.getElementById('fg-bio-inline-bar')) {
            return document.getElementById('fg-bio-inline-bar');
        }

        const bar = document.createElement('div');
        bar.id = 'fg-bio-inline-bar';
        bar.style.cssText = `
            margin: 10px 0 6px 0 !important;
            padding: 8px 10px !important;
            background: #18181c !important;
            border: 1px solid rgba(255, 255, 255, 0.15) !important;
            border-radius: 12px !important;
            display: flex !important;
            flex-direction: column !important;
            gap: 6px !important;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif !important;
            box-sizing: border-box !important;
            user-select: none !important;
            -webkit-user-select: none !important;
        `;

        const topRow = document.createElement('div');
        topRow.style.cssText = `
            display: flex !important;
            align-items: center !important;
            justify-content: space-between !important;
            font-size: 12px !important;
            color: #d1d5db !important;
        `;

        const titleSpan = document.createElement('span');
        titleSpan.innerHTML = `<span style="font-size: 12px; font-weight: 600; color: #8e8e8e; letter-spacing: 0.3px; text-transform: uppercase;">Bio Font</span>`;

        const counterSpan = document.createElement('span');
        counterSpan.id = 'fg-bio-counter';
        counterSpan.style.cssText = `
            font-size: 11px !important;
            font-weight: 600 !important;
            color: #8e8e8e !important;
            background: rgba(255, 255, 255, 0.06) !important;
            padding: 2px 8px !important;
            border-radius: 10px !important;
        `;
        counterSpan.textContent = '0 / 150';

        topRow.appendChild(titleSpan);
        topRow.appendChild(counterSpan);

        const chipsRow = document.createElement('div');
        chipsRow.style.cssText = `
            display: flex !important;
            align-items: center !important;
            gap: 6px !important;
            overflow-x: auto !important;
            scrollbar-width: none !important;
            -webkit-overflow-scrolling: touch !important;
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

        STYLES.forEach(st => {
            const chip = document.createElement('button');
            chip.type = 'button';
            chip.className = 'fg-bio-chip';
            chip.dataset.styleId = st.id;
            chip.textContent = st.label;
            const isSelected = st.id === activeBioStyle;
            chip.style.cssText = `
                padding: 5px 12px !important;
                border-radius: 14px !important;
                border: 1px solid ${isSelected ? '#ffffff' : 'rgba(255, 255, 255, 0.15)'} !important;
                background: ${isSelected ? '#ffffff' : '#262626'} !important;
                color: ${isSelected ? '#000000' : '#d1d5db'} !important;
                font-size: 12px !important;
                font-weight: ${isSelected ? '600' : '500'} !important;
                white-space: nowrap !important;
                cursor: pointer !important;
                outline: none !important;
                transition: background 0.15s ease, color 0.15s ease !important;
            `;

            chip.addEventListener('click', (e) => {
                e.preventDefault();
                applyBioStyleToTarget(st.id);
                if (textarea) textarea.focus();
            });

            chipsRow.appendChild(chip);
        });

        bar.appendChild(topRow);
        bar.appendChild(chipsRow);

        if (textarea.parentElement) {
            textarea.parentElement.insertBefore(bar, textarea);
        } else {
            textarea.before(bar);
        }

        bioInlineBarEl = bar;
        updateBioCharCounter(textarea);
        return bar;
    }

    function isBioFontsEnabled() {
        if (window.__fgFilterConfig && typeof window.__fgFilterConfig.customBioFontsEnabled === 'boolean') {
            return window.__fgFilterConfig.customBioFontsEnabled;
        }
        if (window.__FOCUSGRAM_CONFIG__ && typeof window.__FOCUSGRAM_CONFIG__.customBioFontsEnabled === 'boolean') {
            return window.__FOCUSGRAM_CONFIG__.customBioFontsEnabled;
        }
        return false;
    }

    function cleanupBioStylist() {
        const existing = document.getElementById('fg-bio-inline-bar');
        if (existing) existing.remove();
        bioInlineBarEl = null;
        notifyBioFocus(false);
    }

    function checkAndMountBioStylist() {
        if (!isBioFontsEnabled()) {
            cleanupBioStylist();
            return;
        }

        const bioEl = document.getElementById('pepBio') || 
                      document.querySelector('textarea[aria-label="Bio"]') || 
                      document.querySelector('textarea[placeholder="Bio"]') ||
                      document.querySelector('textarea[name="biography"]');

        if (bioEl) {
            activeBioTarget = bioEl;
            mountBioInlineBar(bioEl);
        }
    }

    // Intercept keystrokes for real-time live typing transformation
    document.addEventListener('beforeinput', (e) => {
        if (!isBioFontsEnabled()) return;
        if (!isBioTarget(e.target) || activeBioStyle === 'normal') return;
        if (e.data && e.inputType === 'insertText') {
            e.preventDefault();
            const converted = convertStringToStyle(e.data, activeBioStyle);
            document.execCommand('insertText', false, converted);
            updateBioCharCounter(e.target);
        }
    }, true);

    document.addEventListener('input', (e) => {
        if (!isBioTarget(e.target)) return;
        updateBioCharCounter(e.target);
    }, true);

    document.addEventListener('focusin', (e) => {
        if (!isBioFontsEnabled()) return;
        if (isBioTarget(e.target)) {
            activeBioTarget = e.target;
            mountBioInlineBar(e.target);
            notifyBioFocus(true);
            updateBioCharCounter(e.target);
        }
    }, true);

    document.addEventListener('focusout', (e) => {
        if (isBioTarget(e.target)) {
            setTimeout(() => {
                const active = document.activeElement;
                if (!isBioTarget(active)) {
                    notifyBioFocus(false);
                }
            }, 200);
        }
    }, true);

    // Detect bio textarea mount during SPA transitions on /accounts/edit/.
    const bioObserver = new MutationObserver(() => {
        checkAndMountBioStylist();
    });
    bioObserver.observe(document.documentElement, { childList: true, subtree: true });
    setInterval(checkAndMountBioStylist, 500);

    function handleBioConfigUpdate(cfg) {
        if (!cfg) return;
        if (!window.__fgFilterConfig) window.__fgFilterConfig = {};
        Object.assign(window.__fgFilterConfig, cfg);
        if (cfg.customBioFontsEnabled === false) {
            cleanupBioStylist();
        } else if (cfg.customBioFontsEnabled === true) {
            checkAndMountBioStylist();
        }
        if (typeof window.__fgPatchDmFileInputs === 'function') {
            window.__fgPatchDmFileInputs();
        }
    }

    window.addEventListener('message', (e) => {
        if (e.data && e.data.type === 'FOCUSGRAM_FILTER_UPDATE' && e.data.config) {
            handleBioConfigUpdate(e.data.config);
        }
    });
    window.addEventListener('focusgram:filter-config-update', (e) => {
        handleBioConfigUpdate(e.detail);
    });
    document.addEventListener('focusgram:filter-config-update', (e) => {
        handleBioConfigUpdate(e.detail);
    });

    const prevNativeSetFilter = window.__fgSetFilterConfig;
    window.__fgSetFilterConfig = function (cfg) {
        if (typeof prevNativeSetFilter === 'function') prevNativeSetFilter(cfg);
        handleBioConfigUpdate(cfg);
    };

    injectNativeStyles();
    applyScrollSmoothing();
    setupKeyboardViewportFix();
    setupMediaUploadBridge();
    enhanceFileInputsForVideoSupport();
    preventLandscapeOrientationLock();
    checkAndMountBioStylist();

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => {
            injectNativeStyles();
            applyScrollSmoothing();
            setupMediaUploadBridge();
            enhanceFileInputsForVideoSupport();
            preventLandscapeOrientationLock();
            checkAndMountBioStylist();
        });
    }

    console.log('[FocusGram] Native Feel, Bio Font Stylist & Video Support active.');
})();
