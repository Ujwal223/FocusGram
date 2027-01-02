/**
 * Content hider, layout adjustments, and client-side SPA routing.
 */

'use strict';

(function () {
    const STYLE_ID = 'focusgram-dynamic-guardrails-styles';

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
            if (path === '/' || path === '' || path === '/direct' || path === '/direct/' || path === '/direct/inbox' || path === '/direct/inbox/') {
                if (document.querySelector('a[href*="/accounts/login"], a[href*="/accounts/emailsignup"], a[href*="/accounts/signup"]')) return true;
                var btns = document.querySelectorAll('button, [role="button"]');
                for (var bi = 0; bi < btns.length; bi++) {
                    var bt = (btns[bi].textContent || '').trim().toLowerCase().replace(/\s+/g, ' ');
                    if (/^(?:log\s*in|sign\s*up|open\s+instagram|create\s+new\s+account)$/.test(bt)) return true;
                }
                if (!document.querySelector('svg[aria-label="New post"], svg[aria-label="Notifications"], svg[aria-label="Activity Feed"], a[href*="/direct/t/"], img[alt*="profile picture" i]')) {
                    var bodyText = (document.body && document.body.innerText ? document.body.innerText : '').trim();
                    if (/from\s+meta|share\s+everyday\s+moments/i.test(bodyText)) return true;
                }
            }
        } catch (_) {}
        return false;
    }

    if (isAuthPage()) {
        var existing = document.getElementById(STYLE_ID);
        if (existing) existing.remove();
        return; // Leave login and signup untouched.
    }

    window.__focusgramNavigate = function (path) {
        if (!path) return;
        try {
            // First try matching and clicking navigation anchors already in the DOM.
            let target = null;
            if (path === '/') {
                target = document.querySelector('a[href="/"][role="link"]') ||
                         document.querySelector('a[href="/"]') ||
                         document.querySelector('svg[aria-label="Home"]')?.closest('a');
            } else if (path.includes('explore')) {
                target = document.querySelector('a[href*="/explore"]') ||
                         document.querySelector('svg[aria-label="Search"]')?.closest('a') ||
                         document.querySelector('svg[aria-label="Explore"]')?.closest('a');
            } else if (path.includes('reel')) {
                target = document.querySelector('a[href*="/reels"]') ||
                         document.querySelector('svg[aria-label="Reels"]')?.closest('a');
            } else if (path.includes('direct')) {
                var directUrl = new URL(path, window.location.origin);
                var directPath = directUrl.pathname.toLowerCase();
                window.location.assign(directPath === '/direct' || directPath === '/direct/' || directPath.startsWith('/direct/inbox')
                    ? 'https://www.instagram.com/direct/inbox/'
                    : directUrl.href);
                return true;
            } else {
                target = document.querySelector(`a[href="${path}"]`) ||
                         document.querySelector(`a[href="${path}/"]`);
            }

            if (target) {
                target.click();
                return true;
            }

            if (window.history && typeof window.history.pushState === 'function') {
                window.history.pushState(null, '', path);
                window.dispatchEvent(new PopStateEvent('popstate', { state: null }));
                return true;
            }
        } catch (e) {
            console.warn('[FocusGram] SPA navigation error:', e);
        }

        window.location.href = path;
    };

    function isProfileHref(href) {
        if (!href) return false;
        if (/^https?:\/\//i.test(href) && !/^https?:\/\/(?:www\.)?instagram\.com\//i.test(href)) return false;
        const clean = href.replace(/^https?:\/\/[^/]+/i, '').split('?')[0].split('#')[0].toLowerCase();
        if (!clean || clean === '/') return false;
        const blocked = ['/accounts', '/explore', '/reels', '/reel', '/direct', '/create', '/stories', '/notifications', '/activity', '/p'];
        return !blocked.some(path => clean === path || clean.startsWith(path + '/'));
    }

    function findProfileNavLink() {
        const selectors = [
            'a[href*="/profile/"]',
            '[data-focusgram-hidden-bottom-bar] a:has(img)',
            '[data-fg-hide] a:has(img)',
            'nav a:has(img)',
            'div[role="navigation"] a:has(img)',
            'a[role="link"]:has(img[alt*="profile" i])'
        ];
        for (const selector of selectors) {
            for (const link of document.querySelectorAll(selector)) {
                if (isProfileHref(link.getAttribute('href'))) return link;
            }
        }
        for (const selector of ['[data-focusgram-hidden-bottom-bar] a[href^="/"]', '[data-fg-hide] a[href^="/"]', 'nav a[href^="/"]', 'div[role="navigation"] a[href^="/"]']) {
            const links = document.querySelectorAll(selector);
            for (let i = links.length - 1; i >= 0; i--) {
                if (isProfileHref(links[i].getAttribute('href'))) return links[i];
            }
        }
        return null;
    }

    window.__focusgramOpenProfile = function () {
        try {
            const link = findProfileNavLink();
            if (link) {
                const href = link.getAttribute('href');
                if (href && isProfileHref(href)) {
                    window.location.assign(new URL(href, window.location.origin).href);
                    return true;
                }
            }
            const username = window._sharedData?.config?.viewer?.username ||
                             window.__initialData?.data?.viewer?.username ||
                             window.__viewerUsername;
            if (username) {
                window.__focusgramNavigate('/' + encodeURIComponent(username) + '/');
                return true;
            }
        } catch (e) {
            console.warn('[FocusGram] Profile lookup error:', e);
        }
        return false;
    };

    function updateStyles() {
        const config = window.__FOCUSGRAM_CONFIG__ || {};
        let css = `
            /* Hide Instagram web navigation bar when it contains Explore, leaving DM headers visible. */
            nav[role="navigation"]:has(a[href*="/explore/"]),
            div[role="navigation"]:has(a[href*="/explore/"]),
            footer[role="contentinfo"]:has(a[href*="/explore/"]) {
                display: none !important;
                visibility: hidden !important;
                pointer-events: none !important;
            }
        `;

        if (config.hideStories || config.minimalMode) {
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

        if (config.hideReels || config.noReels) {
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

        if (config.hideFeedPosts || config.minimalMode) {
            css += `
                main article:not([role="dialog"] article),
                div[role="feed"] article {
                    display: none !important;
                }
            `;
        }

        if (config.blurFeed) {
            css += `
                /* Blur feed media elements without blurring parent containers. */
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

                /* Keep header avatars unblurred. */
                article header img,
                article header * {
                    filter: none !important;
                }

                /* Keep modal dialogs unblurred */
                div[role="dialog"] article,
                div[role="dialog"] article * {
                    filter: none !important;
                }
            `;
        }

        if (config.blurExplore) {
            css += `
                html[data-fg-explore] main a[href*="/p/"]:not([data-fg-reveal]):not(.fg-unblurred) img,
                html[data-fg-explore] main a[href*="/reel/"]:not([data-fg-reveal]):not(.fg-unblurred) img,
                main a[href*="/explore/"]:not([data-fg-reveal]):not(.fg-unblurred) img {
                    filter: blur(24px) !important;
                    transition: filter 0.2s ease-in-out !important;
                }
            `;
        }

        if (config.blurReels) {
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

        if (config.hideLikeCounts) {
            css += `
                a[href*="/liked_by/"],
                section a[href*="/liked_by/"],
                span:has(> a[href*="/liked_by/"]),
                div:has(> a[href*="/liked_by/"]),
                section:has(svg[aria-label="Like"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)),
                section:has(svg[aria-label="Unlike"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)),
                section:has(svg[aria-label="Activity Feed"]) + div:not(:has(form)):not(:has(input)):not(:has(svg)) {
                    display: none !important;
                    visibility: hidden !important;
                }
            `;
        }

        if (config.hideFollowerCounts) {
            css += `
                a[href*="/followers/"] span,
                a[href*="/following/"] span {
                    opacity: 0 !important;
                    pointer-events: none !important;
                }
            `;
        }

        if (config.hideShopTab) {
            css += `
                a[href*="/shop"],
                a[href*="/shopping"] {
                    display: none !important;
                }
            `;
        }


        if (config.hideNotesTray) {
            css += `
                html[data-fg-direct-inbox="true"] div.x1c4vz4f:has(.xsnw5ke),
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

        css += `
            :root {
                --fg-reel-bottom-offset: 16px;
                --fg-reel-scrubber-offset: 2px;
            }

            [data-fg-reel-scroller] {
                bottom: 0px !important;
                height: 100% !important;
                max-height: none !important;
            }

            [data-fg-reel-overlay] {
                bottom: var(--fg-reel-bottom-offset, 88px) !important;
                margin-bottom: 0px !important;
                z-index: 25 !important;
                pointer-events: auto !important;
            }

            [data-fg-reel-actions] {
                bottom: var(--fg-reel-bottom-offset, 88px) !important;
                z-index: 25 !important;
                pointer-events: auto !important;
            }

            [data-fg-reel-scrubber] {
                bottom: var(--fg-reel-scrubber-offset, 76px) !important;
                z-index: 26 !important;
            }
        `;

        if (config.noAds !== false) {
            css += `
                article:has(a[href*="/ads/"]),
                article:has(a[href*="ads.instagram.com"]),
                article:has([aria-label*="Sponsored" i]),
                article[data-fg-ad-filtered="true"] {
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
                div[data-fg-reel-ad="1"] {
                    visibility: hidden !important;
                    pointer-events: none !important;
                }
                div[data-ad-preview],
                div[data-testid="post_ad"],
                div[data-testid="suggested-users"] {
                    display: none !important;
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

    function isSafeNotesTrayCandidate(el) {
        if (!el || el === document.body || el === document.documentElement) return false;
        if (/^(MAIN|NAV|HEADER|ARTICLE|FORM)$/.test(el.tagName) || el.id === 'react-root') return false;
        if (/^(main|grid|feed|tablist|banner|navigation|dialog|row|gridcell)$/.test(el.getAttribute('role') || '')) return false;
        if (el.closest('[role="dialog"], [aria-modal="true"], article, form, [role="tablist"]')) return false;
        if (el.querySelector('main, nav, header, [role="navigation"], [role="banner"], [role="dialog"], [aria-modal="true"], article, form, [role="textbox"], textarea, input, [role="tablist"], [role="tab"], a[href*="/direct/t/"], [role="row"], [role="grid"], div[role="button"] abbr, div[role="button"] time, div[role="listitem"] span[title]')) return false;
        const rect = el.getBoundingClientRect();
        return !rect || rect.height <= 260;
    }

    function likelyNotesList(el) {
        if (!isSafeNotesTrayCandidate(el)) return false;
        if (el.querySelector('.xsnw5ke, [data-testid*="note" i], [aria-label*="note" i]')) return true;
        const items = el.querySelectorAll('li, [role="listitem"]');
        for (const item of items) {
            if (/^(?:your\s+note|leave\s+a\s+note|add\s+a\s+note|note\.\.\.)/i.test((item.textContent || '').trim())) return true;
        }
        return !!el.closest('div[role="presentation"][data-interactable]') && !!el.querySelector('img');
    }

    function resolveNotesTrayCandidate(seed) {
        if (!seed) return null;
        const presentation = seed.closest('div[role="presentation"][data-interactable]');
        let container = presentation || seed.closest('ul, [role="list"]');
        const maxClimb = presentation ? 2 : 3;
        if (!container) container = seed.closest('li, [role="listitem"]');
        if (!container || !isSafeNotesTrayCandidate(container)) return null;
        let climbed = 0;
        while (climbed < maxClimb && container.parentElement && isSafeNotesTrayCandidate(container.parentElement)) {
            const parent = container.parentElement;
            const siblingsAreNotes = Array.from(parent.children || []).every(child => {
                if (child === container || child.contains(seed)) return true;
                if (child.querySelector('a[href], img, input, textarea, [role="row"], [role="tab"], [role="tablist"], [role="textbox"], [role="progressbar"], article')) return false;
                const rect = child.getBoundingClientRect();
                return (!rect || rect.height <= 44) && (child.textContent || '').trim().length <= 20;
            });
            if (!siblingsAreNotes) break;
            container = parent;
            climbed++;
        }
        return container;
    }

    function syncNotesTrayVisibility(enabled) {
        const path = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
        const isInboxLanding = path === '/direct' || path === '/direct/inbox';
        const root = document.documentElement;
        if (isInboxLanding) root.setAttribute('data-fg-direct-inbox', 'true');
        else root.removeAttribute('data-fg-direct-inbox');
        if (path === '/direct' || path === '/direct/inbox') root.setAttribute('data-fg-direct', 'true');
        else root.removeAttribute('data-fg-direct');

        const restore = () => document.querySelectorAll('[data-fg-notes-tray="true"]').forEach(el => {
            let saved = [];
            try { saved = JSON.parse(el.getAttribute('data-fg-notes-tray-style') || '[]'); } catch (_) {}
            el.removeAttribute('data-fg-notes-tray');
            el.removeAttribute('data-fg-notes-tray-style');
            for (const [key, value, priority] of saved) {
                if (value) el.style.setProperty(key, value, priority || '');
                else el.style.removeProperty(key);
            }
        });
        if (!enabled || !isInboxLanding) { restore(); return; }

        const hidden = new Set();
        const hideCandidate = seed => {
            const target = resolveNotesTrayCandidate(seed);
            if (!target || hidden.has(target)) return;
            hidden.add(target);
            if (target.getAttribute('data-fg-notes-tray') === 'true') return;
            const saved = ['display', 'visibility', 'height', 'min-height', 'max-height', 'overflow', 'margin', 'padding']
                .map(key => [key, target.style.getPropertyValue(key), target.style.getPropertyPriority(key)]);
            target.setAttribute('data-fg-notes-tray-style', JSON.stringify(saved));
            target.setAttribute('data-fg-notes-tray', 'true');
            for (const [key, value] of Object.entries({display:'none', visibility:'hidden', height:'0px', minHeight:'0px', maxHeight:'0px', overflow:'hidden', margin:'0px', padding:'0px'})) {
                target.style.setProperty(key.replace(/[A-Z]/g, m => '-' + m.toLowerCase()), value, 'important');
            }
        };
        document.querySelectorAll('.xsnw5ke, [data-testid*="note" i], [aria-label*="note" i]').forEach(hideCandidate);
        document.querySelectorAll('span, div, p').forEach(el => {
            if (el.children.length) return;
            const text = (el.textContent || '').trim();
            if (text.length <= 24 && /^(?:your\s+note|leave\s+a\s+note|add\s+a\s+note|note\.\.\.)$/i.test(text)) hideCandidate(el);
        });
    }

    function isSafeStoriesTrayCandidate(el) {
        if (!el || el === document.body || el === document.documentElement) return false;
        if (/^(MAIN|NAV|HEADER|ARTICLE|FORM|FOOTER)$/.test(el.tagName) || el.id === 'react-root') return false;
        if (/^(main|grid|feed|tablist|banner|navigation|dialog|row|gridcell)$/.test(el.getAttribute('role') || '')) return false;
        if (el.closest('[role="dialog"], [aria-modal="true"], [role="feed"], article, form, nav, [role="navigation"]')) return false;
        if (el.querySelector('main, nav, header, footer, [role="navigation"], [role="banner"], [role="dialog"], [aria-modal="true"], [role="feed"], article, form, a[href*="/p/"], a[href*="/reel/"], a[href*="/explore"]')) return false;
        const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
        return !rect || (rect.height <= 220 && rect.top < (window.innerHeight || 800) * 0.5);
    }

    function resolveStoriesTrayCandidate(seed) {
        if (!seed || !isSafeStoriesTrayCandidate(seed)) return null;
        let container = seed.closest('[data-pagelet="story_tray"], [data-testid="story-tray"], ul, [role="list"]');
        if (!container || !isSafeStoriesTrayCandidate(container)) {
            container = seed;
        }
        let climbed = 0;
        while (climbed < 4 && container.parentElement && isSafeStoriesTrayCandidate(container.parentElement)) {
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

    function syncStoriesTrayVisibility(enabled) {
        const path = (window.location.pathname || '').toLowerCase().replace(/\/+$/, '') || '/';
        const isHomeFeed = path === '/';
        const restore = () => document.querySelectorAll('[data-fg-stories-tray="true"]').forEach(el => {
            let saved = [];
            try { saved = JSON.parse(el.getAttribute('data-fg-stories-tray-style') || '[]'); } catch (_) {}
            el.removeAttribute('data-fg-stories-tray');
            el.removeAttribute('data-fg-stories-tray-style');
            for (const [key, value, priority] of saved) {
                if (value) el.style.setProperty(key, value, priority || '');
                else el.style.removeProperty(key);
            }
        });
        if (!enabled || !isHomeFeed) { restore(); return; }

        document.querySelectorAll('[data-fg-stories-tray="true"]').forEach(el => {
            if (!isSafeStoriesTrayCandidate(el)) {
                el.removeAttribute('data-fg-stories-tray');
                el.style.removeProperty('display');
                el.style.removeProperty('visibility');
                el.style.removeProperty('height');
                el.style.removeProperty('min-height');
                el.style.removeProperty('max-height');
                el.style.removeProperty('overflow');
            }
        });

        const hidden = new Set();
        const hideCandidate = seed => {
            const target = resolveStoriesTrayCandidate(seed);
            if (!target || hidden.has(target)) return;
            hidden.add(target);
            if (target.getAttribute('data-fg-stories-tray') === 'true') return;
            const saved = ['display', 'visibility', 'height', 'min-height', 'max-height', 'overflow', 'margin', 'padding']
                .map(key => [key, target.style.getPropertyValue(key), target.style.getPropertyPriority(key)]);
            target.setAttribute('data-fg-stories-tray-style', JSON.stringify(saved));
            target.setAttribute('data-fg-stories-tray', 'true');
            for (const [key, value] of Object.entries({display:'none', visibility:'hidden', height:'0px', minHeight:'0px', maxHeight:'0px', overflow:'hidden', margin:'0px', padding:'0px'})) {
                target.style.setProperty(key.replace(/[A-Z]/g, m => '-' + m.toLowerCase()), value, 'important');
            }
        };
        document.querySelectorAll('[data-pagelet="story_tray"], [data-testid="story-tray"], [aria-label*="Story by" i], [aria-label*="Your story" i], a[href^="/stories/"]').forEach(hideCandidate);
    }

    function scanDynamicDOM() {
        const config = window.__FOCUSGRAM_CONFIG__ || {};
        try {
            syncStoriesTrayVisibility(!!(config.hideStories || config.minimalMode));
            syncNotesTrayVisibility(!!config.hideNotesTray);
            if (config.noAds !== false) {
                const SPONSORED_KW = ['sponsored', 'gesponsert', 'sponsorisé', 'sponsorise', 'publicidad', 'patrocinado', 'sponsorizzato', 'sponsrad', 'paid partnership', 'werbung', 'anuncio', 'werbeanzeige'];
                const AD_CTA = ['shop now', 'install now', 'apply now', 'book now', 'order now', 'get offer'];
                // Collapse individual articles to 1px to avoid blanking feed container wrappers.
                document.querySelectorAll('article').forEach((article) => {
                    if (article.dataset.fgAdFiltered) return;
                    let isAd = false;
                    const headerElements = article.querySelectorAll('header span, header [aria-label*="Sponsored" i], header [aria-label="Ad" i]');
                    for (let i = 0; i < headerElements.length; i++) {
                        if (headerElements[i].children.length > 2) continue;
                        const t = (headerElements[i].textContent || '').trim().toLowerCase();
                        if (!t || t.length > 30) continue;
                        const clean = t.replace(/[^a-z]/g, '');
                        if (clean === 'ad' || SPONSORED_KW.some(kw => t === kw || clean === kw)) {
                            isAd = true;
                            break;
                        }
                    }
                    if (!isAd && article.querySelector('a[href*="/ad_"], a[href*="/ads/"], a[href*="ads.instagram.com"]')) {
                        isAd = true;
                    }
                    if (!isAd) {
                        const ctaButtons = article.querySelectorAll('div[role="button"]:not([data-fg-x-act]):not([data-fg-download-btn]):not(.fg-x-act-btn), a[role="button"]:not([data-fg-x-act]):not([data-fg-download-btn]):not(.fg-x-act-btn), button');
                        for (let b = 0; b < ctaButtons.length; b++) {
                            const bText = (ctaButtons[b].textContent || '').trim().toLowerCase();
                            if (AD_CTA.some(cta => bText === cta)) {
                                isAd = true;
                                break;
                            }
                        }
                    }
                    if (isAd) {
                        article.style.setProperty('height', '1px', 'important');
                        article.style.setProperty('min-height', '1px', 'important');
                        article.style.setProperty('max-height', '1px', 'important');
                        article.style.setProperty('overflow', 'hidden', 'important');
                        article.style.setProperty('opacity', '0', 'important');
                        article.style.setProperty('pointer-events', 'none', 'important');
                        article.style.setProperty('margin', '0', 'important');
                        article.style.setProperty('padding', '0', 'important');
                        article.dataset.fgAdFiltered = 'true';
                    }
                });

                // Filter Reels video ads on reels surface without ever breaking layout
                document.querySelectorAll('video').forEach((video) => {
                    const card = video.closest('[data-fg-reel-card="1"]') || video.closest('article');
                    if (!card || card.hasAttribute('data-fg-reel-scroller') || card.querySelectorAll('video').length > 1) return;

                    let isSponsored = !!card.querySelector('a[href*="/ad_"], a[href*="/ads/"], a[href*="ads.instagram.com"], a[href*="/about/ads"]') ||
                                      !!card.querySelector('[aria-label*="Sponsored" i], [aria-label="Ad" i], [data-ad-preview]');

                    if (!isSponsored) {
                        const badges = card.querySelectorAll('div[role="button"], button');
                        for (let s = 0; s < badges.length; s++) {
                            const el = badges[s];
                            if (el.children.length > 2) continue;
                            const raw = (el.textContent || '').trim();
                            if (!raw || raw.length > 15) continue;
                            if (/^[\u{1F300}-\u{1F9FF}\s]*ad$/iu.test(raw) || /^sponsored$/i.test(raw) || /^paid\s+partnership$/i.test(raw)) {
                                if (!el.closest('span[dir="auto"]') && !el.closest('a[href*="/audio/"]')) {
                                    isSponsored = true;
                                    break;
                                }
                            }
                        }
                    }

                    if (isSponsored) {
                        const scroller = card.closest('[data-fg-reel-scroller="1"]') || document.querySelector('[data-fg-reel-scroller="1"]');
                        const vh = window.innerHeight || 800;
                        const canScrollNext = !!scroller && scroller !== window && ((scroller.scrollHeight - (scroller.scrollTop + scroller.clientHeight)) >= Math.round(vh * 0.45));
                        if (canScrollNext) {
                            video.muted = true;
                            try { video.pause(); } catch (_) {}
                            card.setAttribute('data-fg-reel-ad', '1');
                            card.dataset.fgAdFiltered = 'true';
                            card.style.setProperty('visibility', 'hidden', 'important');
                            card.style.setProperty('pointer-events', 'none', 'important');

                            const lastSkip = parseInt(card.dataset.fgAdSkippedAt || '0', 10);
                            const nowMs = Date.now();
                            if (nowMs - lastSkip > 1500) {
                                const r = card.getBoundingClientRect();
                                if (r.top >= -100 && r.top <= window.innerHeight * 0.8) {
                                    card.dataset.fgAdSkippedAt = String(nowMs);
                                    if (scroller && scroller !== window) {
                                        try { scroller.scrollBy({ top: scroller.clientHeight || window.innerHeight, behavior: 'instant' }); } catch (_) {}
                                    } else {
                                        try { window.scrollBy({ top: window.innerHeight, behavior: 'instant' }); } catch (_) {}
                                    }
                                }
                            }
                        }
                    } else if (card.hasAttribute('data-fg-reel-ad') || card.dataset.fgAdFiltered === 'true') {
                        card.removeAttribute('data-fg-reel-ad');
                        delete card.dataset.fgAdFiltered;
                        delete card.dataset.fgAdSkippedAt;
                        card.style.removeProperty('visibility');
                        card.style.removeProperty('pointer-events');
                    }
                });
            }

            if (config.hideSuggestedPosts) {
                document.querySelectorAll('article').forEach((article) => {
                    if (article.dataset.fgSuggestedHidden) return;
                    const headers = article.querySelectorAll('header span, header h2, header h3, h2, h3, h4');
                    for (let i = 0; i < headers.length; i++) {
                        const text = (headers[i].textContent || '').trim().toLowerCase();
                        if (text === 'suggested for you' || text === 'suggested posts' || text === 'suggested post' || text === 'suggestions for you') {
                            article.style.setProperty('height', '1px', 'important');
                            article.style.setProperty('min-height', '1px', 'important');
                            article.style.setProperty('max-height', '1px', 'important');
                            article.style.setProperty('overflow', 'hidden', 'important');
                            article.style.setProperty('opacity', '0', 'important');
                            article.style.setProperty('pointer-events', 'none', 'important');
                            article.style.setProperty('margin', '0', 'important');
                            article.style.setProperty('padding', '0', 'important');
                            article.dataset.fgSuggestedHidden = 'true';
                            window.dispatchEvent(new Event('scroll'));
                            break;
                        }
                    }
                });
                document.querySelectorAll('div[data-testid="suggested-users"]').forEach((el) => {
                    el.style.setProperty('display', 'none', 'important');
                });
            }

            if (config.hideLikeCounts) {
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

            if (config.hideFollowerCounts) {
                document.querySelectorAll('a[href*="/followers/"], a[href*="/following/"]').forEach((el) => {
                    el.querySelectorAll('span').forEach(s => {
                        s.style.setProperty('visibility', 'hidden', 'important');
                    });
                });
            }

            tagReelsOverlay();

            // Minimal mode redirects root/explore browsing into direct messages.
            if (config.minimalMode) {
                const curPath = (window.location.pathname || '').toLowerCase();
                if (curPath === '/' || curPath === '' || curPath.startsWith('/explore') || curPath.startsWith('/reels') || curPath.startsWith('/reel') || curPath.startsWith('/p/')) {
                    window.__focusgramNavigate('/direct/inbox/');
                }
            }
        } catch (_) {}
    }

    let fgReelTouchUntil = 0;
    function isReelsTouchActive() {
        if (!fgReelTouchUntil) return false;
        const path = (window.location.pathname || '').toLowerCase();
        if (!path.startsWith('/reels') && !path.startsWith('/reel')) return false;
        return Date.now() < fgReelTouchUntil;
    }

    function setAttrIfChanged(el, attr, value) {
        if (el && el.getAttribute(attr) !== value) {
            el.setAttribute(attr, value);
        }
    }

    function setStyleIfChanged(el, prop, value, priority) {
        if (!el || !el.style) return;
        if (el.style.getPropertyValue(prop) !== value || (priority && el.style.getPropertyPriority(prop) !== priority)) {
            el.style.setProperty(prop, value, priority || '');
        }
    }

    function tagReelsOverlay() {
        if (isReelsTouchActive()) return;
        const path = (window.location.pathname || '').toLowerCase();
        if (!path.startsWith('/reels') && !path.startsWith('/reel')) return;
        const vh = window.innerHeight;
        if (!vh) return;

        const isTransformDeck = (el) => {
            if (!el || !el.children || el.children.length < 2) return false;
            let slides = 0;
            for (let i = 0; i < el.children.length; i++) {
                const c = el.children[i];
                if (!c || !c.style) continue;
                const tr = c.style.transform || '';
                if (c.style.position === 'absolute' && (tr.includes('translate3d(') || tr.includes('translateY(') || tr === 'none')) {
                    slides++;
                    if (slides >= 2) return true;
                }
            }
            return false;
        };
        const videos = Array.from(document.querySelectorAll('video'));
        let seedVideo = videos[0];
        let bestVisible = -1;
        for (const v of videos) {
            const r = v.getBoundingClientRect ? v.getBoundingClientRect() : null;
            if (!r || r.height < 100) continue;
            const vis = Math.max(0, Math.min(r.bottom, vh) - Math.max(r.top, 0));
            if (vis > bestVisible) {
                bestVisible = vis;
                seedVideo = v;
            }
        }
        if (seedVideo) {
            let el = seedVideo.parentElement;
            let fixedFallback = null;
            let scroller = null;
            let sawDeck = false;
            while (el && el !== document.body && el !== document.documentElement) {
                if (isTransformDeck(el)) sawDeck = true;
                const cs = window.getComputedStyle(el);
                if (!sawDeck && /(scroll|auto)/.test(cs.overflowY) && el.scrollHeight > el.clientHeight + 20) {
                    scroller = el;
                    break;
                }
                if (!fixedFallback && cs.position === 'fixed') {
                    const rect = el.getBoundingClientRect ? el.getBoundingClientRect() : null;
                    if (!rect || rect.height >= vh * 0.7) fixedFallback = el;
                }
                el = el.parentElement;
            }
            if (sawDeck) {
                document.querySelectorAll('[data-fg-reel-scroller="1"]').forEach(prev => {
                    prev.removeAttribute('data-fg-reel-scroller');
                });
                if (fixedFallback) {
                    if (!fixedFallback.hasAttribute('data-fg-reel-deck')) fixedFallback.setAttribute('data-fg-reel-deck', '1');
                    if (fixedFallback.style.getPropertyValue('bottom') !== '0px') fixedFallback.style.setProperty('bottom', '0px', 'important');
                    if (fixedFallback.style.getPropertyValue('height') !== '100%') fixedFallback.style.setProperty('height', '100%', 'important');
                    if (fixedFallback.style.getPropertyValue('max-height') !== 'none') fixedFallback.style.setProperty('max-height', 'none', 'important');
                }
            } else {
                const targetScroller = scroller || fixedFallback;
                if (targetScroller) {
                    document.querySelectorAll('[data-fg-reel-scroller="1"]').forEach(prev => {
                        if (prev !== targetScroller) {
                            prev.removeAttribute('data-fg-reel-scroller');
                            prev.style.removeProperty('bottom');
                            prev.style.removeProperty('height');
                            prev.style.removeProperty('max-height');
                        }
                    });
                    if (!targetScroller.hasAttribute('data-fg-reel-scroller')) {
                        targetScroller.setAttribute('data-fg-reel-scroller', '1');
                    }
                    if (targetScroller.style.getPropertyValue('bottom') !== '0px') targetScroller.style.setProperty('bottom', '0px', 'important');
                    if (targetScroller.style.getPropertyValue('height') !== '100%') targetScroller.style.setProperty('height', '100%', 'important');
                    if (targetScroller.style.getPropertyValue('max-height') !== 'none') targetScroller.style.setProperty('max-height', 'none', 'important');
                }
            }
        }

        videos.forEach(v => {
            let card = v.closest('article, [data-fg-reel-card]');
            if (!card || card.hasAttribute('data-fg-reel-scroller') || card.querySelectorAll('video').length > 1 ||
                (card.scrollHeight && card.scrollHeight > vh * 1.45)) {
                card = v.parentElement;
            }
            while (card && card !== document.body && card !== document.documentElement) {
                if (card.hasAttribute('data-fg-reel-scroller') || card.querySelectorAll('video').length > 1) break;
                if (card.scrollHeight && card.scrollHeight > vh * 1.45) break;
                if (card.tagName === 'ARTICLE') break;
                if (card.getBoundingClientRect().height > vh * 0.5) break;
                card = card.parentElement;
            }
            if (!card || card.tagName === 'MAIN' || card.id === 'react-root' || card.hasAttribute('data-fg-reel-scroller') ||
                card.querySelectorAll('video').length > 1 || (card.scrollHeight && card.scrollHeight > vh * 1.45)) return;

            let overlay = card.querySelector('[data-fg-reel-overlay="1"]');
            if (!overlay) {
                const audioLink = card.querySelector('a[href*="/audio/"]');
                if (audioLink) {
                    let p = audioLink.parentElement;
                    while (p && p !== card && p !== document.body) {
                        const hasAuthorOrCaption = p.querySelector('a[role="link"]:not([href*="/audio/"])') || p.querySelector('span[dir="auto"]');
                        if (hasAuthorOrCaption) {
                            overlay = p;
                            let candidate = p;
                            while (candidate && candidate.parentElement && candidate.parentElement !== card) {
                                const cs = window.getComputedStyle(candidate);
                                if (cs.position === 'absolute' || cs.position === 'fixed') {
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
                        if (cs.position === 'absolute' || cs.position === 'fixed' || (actionRail.parentElement === card)) break;
                        if (actionRail.parentElement && (actionRail.parentElement.querySelector('a[href*="/audio/"]') || actionRail.parentElement.querySelector('video'))) break;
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
        });
    }

    // --- Feed Path Monitoring & Unblur Interaction Engine ---
    function updateFeedAttr() {
        const path = window.location.pathname || '';
        const isFeed = path === '/' || path === '';
        document.documentElement.toggleAttribute('data-fg-feed', isFeed);
        document.documentElement.toggleAttribute('data-fg-explore', path.startsWith('/explore'));
    }
    updateFeedAttr();
    window.addEventListener('popstate', updateFeedAttr);
    new MutationObserver(updateFeedAttr).observe(document.documentElement, { childList: true, subtree: true });

    let holdTimer = null;
    let holdStartX = 0;
    let holdStartY = 0;
    let swallowUntil = 0;

    function getBlurredTarget(el) {
        if (!el) return null;

        // Comment GIFs, sticker picker, and comment controls must NEVER be treated as unblur targets
        if (el.closest('img[src*="giphy"], img[src*="tenor"], img[alt*="GIF" i], img[alt*="gif" i], form, ul[class*="comment" i]')) {
            return null;
        }
        if (el.tagName === 'IMG' && (el.src?.includes('giphy') || el.src?.includes('tenor') || el.alt?.toLowerCase().includes('gif'))) {
            return null;
        }
        const config = window.__FOCUSGRAM_CONFIG__ || {};

        if (config.blurFeed) {
            // Ignore only the controls themselves. Instagram commonly places the
            // media and the reaction rail in the same section, so rejecting a
            // section that merely contains a Like/Comment icon also rejects every
            // home-feed photo and video inside that post.
            if (el.closest('button[aria-label="Next"], button[aria-label="Go back"], button[aria-label="Next slide"], button[aria-label="Previous slide"], button[aria-label="Chevron"], header, form, [role="button"][aria-label*="Like"], [role="button"][aria-label*="Comment"]')) {
                return null;
            }

            // If "Block Reels & Short Videos" is on, feed videos CANNOT be unblurred
            const isBlockReelsActive = !!(config.hideReels || config.noReels);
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

        if (config.blurReels) {
            const reelContainer = el.closest('main div:has(> video), article div:has(> video)');
            if (reelContainer && !reelContainer.hasAttribute('data-fg-reveal') && !reelContainer.classList.contains('fg-unblurred')) {
                return reelContainer;
            }
            const video = el.closest('video');
            if (video && video.parentElement && !video.parentElement.hasAttribute('data-fg-reveal') && !video.parentElement.classList.contains('fg-unblurred')) {
                return video.parentElement;
            }
        }

        if (config.blurExplore) {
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
        // Home-feed CSS can blur more than one nested media wrapper. Mark each
        // matching ancestor through the post so no parent filter remains active.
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

    document.addEventListener('pointerdown', (e) => {
        const config = window.__FOCUSGRAM_CONFIG__ || {};
        const mode = config.unblurMode || (config.tapToUnblur ? 'tap' : 'hold');
        if (mode !== 'hold') return;
        const target = getBlurredTarget(e.target);
        if (!target) return;
        holdStartX = e.clientX;
        holdStartY = e.clientY;
        holdTimer = setTimeout(() => {
            revealTarget(target);
            swallowUntil = Date.now() + 450;
        }, 350);
    }, true);

    document.addEventListener('pointermove', (e) => {
        if (holdTimer && Math.hypot(e.clientX - holdStartX, e.clientY - holdStartY) > 24) {
            clearTimeout(holdTimer);
            holdTimer = null;
        }
    }, true);

    ['pointerup', 'pointercancel'].forEach(evt => {
        document.addEventListener(evt, () => {
            if (holdTimer) {
                clearTimeout(holdTimer);
                holdTimer = null;
            }
        }, true);
    });

    document.addEventListener('click', (e) => {
        if (Date.now() < swallowUntil) {
            e.preventDefault();
            e.stopPropagation();
            return;
        }
        const config = window.__FOCUSGRAM_CONFIG__ || {};
        const mode = config.unblurMode || (config.tapToUnblur ? 'tap' : 'hold');
        const target = getBlurredTarget(e.target);
        if (!target) return;

        if (mode === 'tap') {
            e.preventDefault();
            e.stopPropagation();
            revealTarget(target);
        }
    }, true);

    // Block client-side link navigation when feature toggles (Block Reels, Block DMs, Hide Stories) are active
    document.addEventListener('click', (e) => {
        // If user is clicking to unblur a blurred target, do not intercept or navigate away
        if (getBlurredTarget(e.target)) return;

        const link = e.target.closest('a[href]');
        if (!link) return;
        const href = (link.getAttribute('href') || '').toLowerCase();
        const config = window.__FOCUSGRAM_CONFIG__ || {};
        if ((config.hideReels || config.noReels) && (href.startsWith('/reel/') || href.startsWith('/reels') || href === '/reel')) {
            if (!e.target.closest('article')) {
                e.preventDefault();
                e.stopPropagation();
                if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
                else window.location.href = '/';
                return;
            }
        }
        if ((config.hideDMs || config.noDMs) && (href.startsWith('/direct') || href.startsWith('/messages'))) {
            e.preventDefault();
            e.stopPropagation();
            if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
            else window.location.href = '/';
            return;
        }
        if ((config.hideStories || config.noStories) && (href.startsWith('/stories/') || href === '/stories')) {
            e.preventDefault();
            e.stopPropagation();
            if (typeof window.__focusgramNavigate === 'function') window.__focusgramNavigate('/');
            else window.location.href = '/';
            return;
        }
    }, true);

    const syncNotesForRoute = () => syncNotesTrayVisibility(!!(window.__FOCUSGRAM_CONFIG__ || {}).hideNotesTray);
    window.addEventListener('popstate', syncNotesForRoute);
    window.addEventListener('focusgram:urlchange', syncNotesForRoute);

    window.__focusgramUpdateStyles = function () {
        updateStyles();
        scanDynamicDOM();
    };

    updateStyles();
    scanDynamicDOM();

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', () => {
            updateStyles();
            scanDynamicDOM();
        });
    }

    document.addEventListener('touchstart', () => {
        const path = (window.location.pathname || '').toLowerCase();
        if (path.startsWith('/reels') || path.startsWith('/reel')) {
            fgReelTouchUntil = Date.now() + 1200;
        }
    }, { capture: true, passive: true });

    ['touchend', 'touchcancel'].forEach((evt) => {
        document.addEventListener(evt, () => {
            if (!fgReelTouchUntil) return;
            fgReelTouchUntil = 0;
            requestAnimationFrame(tagReelsOverlay);
        }, { capture: true, passive: true });
    });

    // Debounce DOM scanning to avoid thrashing on feed mutations.
    let timer = null;
    const observer = new MutationObserver(() => {
        if (isReelsTouchActive()) return;
        if (timer) clearTimeout(timer);
        timer = setTimeout(() => {
            if (!isReelsTouchActive()) scanDynamicDOM();
        }, 250);
    });

    observer.observe(document.documentElement || document.body, {
        childList: true,
        subtree: true
    });

    console.log('[FocusGram] Content Hider & SPA Navigator active.');
})();
