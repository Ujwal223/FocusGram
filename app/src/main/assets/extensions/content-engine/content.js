/**
 * Cosmetic filtering and scriptlet injections.
 * Collapses sponsored cards, hides ad banners, and skips sponsored reel units.
 */

'use strict';

(function () {
    // Skip entirely in the headless background direct message session to eliminate
    // 300ms cosmetic filtering intervals and preserve battery in the background.
    try {
        const href = (window.location.href || '').toLowerCase();
        if (href.includes('focusgram_bg_dm=1')) {
            return;
        }
    } catch (_) {}

    const COSMETIC_STYLE_ID = 'focusgram-cosmetic-filters';
    let adBlockingEnabled = true;

    function isAuthPage() {
        try {
            const host = (window.location.hostname || '').toLowerCase();
            if (host.includes('facebook.com') || host.includes('accountscenter.') || host.includes('meta.com')) {
                return true;
            }
            const path = (window.location.pathname || '').toLowerCase();
            if (path.includes('/accounts/edit')) {
                return false;
            }
            if (path.startsWith('/accounts') || path.startsWith('/login') || path.startsWith('/signup') ||
                path.startsWith('/two_factor') || path.startsWith('/challenge') || path.startsWith('/onetap') ||
                path.startsWith('/privacy')) {
                return true;
            }
            if (document.getElementById('loginForm') ||
                document.querySelector('form[action*="login"], form[action*="signup"], form input[type="password"], input[name="password"]')) {
                return true;
            }
        } catch (_) {}
        return false;
    }

    if (isAuthPage()) {
        const existing = document.getElementById(COSMETIC_STYLE_ID);
        if (existing) existing.remove();
        return;
    }

    const CSS_RULES = `
        /* Maintain 1px height so IntersectionObserver viewport triggers continue firing for infinite scroll */
        div[data-ad-preview],
        div[data-testid="post_ad"],
        article:has(a[href*="/ads/"]),
        article:has(a[href*="ads.instagram.com"]),
        article[data-ad-filtered="true"] {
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
        a[href*="/ads/"],
        a[href*="ads.instagram.com"] {
            display: none !important;
        }
    `;

    function updateCosmeticFilters() {
        const existing = document.getElementById(COSMETIC_STYLE_ID);
        if (adBlockingEnabled) {
            if (!existing) {
                const style = document.createElement('style');
                style.id = COSMETIC_STYLE_ID;
                style.type = 'text/css';
                style.appendChild(document.createTextNode(CSS_RULES));
                const target = document.head || document.documentElement;
                if (target) target.appendChild(style);
            }
            filterDynamicSponsoredPosts();
        } else {
            if (existing) {
                existing.remove();
            }
        }
    }

    const SPONSORED_KEYWORDS = [
        'sponsored', 'gesponsert', 'sponsorisé', 'sponsorise',
        'publicidad', 'patrocinado', 'sponsorizzato', 'sponsrad',
        'paid partnership', 'werbung', 'anuncio', 'werbeanzeige', 'publicité'
    ];

    const STRICT_AD_CTAS = [
        'shop now', 'install now', 'apply now',
        'book now', 'order now', 'get offer', 'learn more'
    ];

    function findReelCardForVideo(video) {
        if (!video) return null;
        const direct = video.closest('[data-fg-reel-card="1"], article');
        if (direct && !direct.hasAttribute('data-fg-reel-scroller') && direct.querySelectorAll('video').length <= 1) {
            return direct;
        }
        return null;
    }

    function filterDynamicSponsoredPosts() {
        if (!adBlockingEnabled) return;
        const articles = document.querySelectorAll('article');
        for (let i = 0; i < articles.length; i++) {
            const article = articles[i];
            if (article.dataset.adFiltered) continue;

            let isAd = false;

            const headerElements = article.querySelectorAll('header span, header [aria-label*="Sponsored" i], header [aria-label="Ad" i]');
            for (let j = 0; j < headerElements.length; j++) {
                if (headerElements[j].children.length > 2) continue;
                const text = (headerElements[j].textContent || '').trim().toLowerCase();
                if (!text || text.length > 30) continue;
                const clean = text.replace(/[^a-z]/g, '');
                if (clean === 'ad' || SPONSORED_KEYWORDS.some(kw => text === kw || clean === kw)) {
                    isAd = true;
                    break;
                }
            }

            if (!isAd) {
                const buttons = article.querySelectorAll('div[role="button"]:not([data-fg-x-act]):not([data-fg-download-btn]):not(.fg-x-act-btn), a[role="button"]:not([data-fg-x-act]):not([data-fg-download-btn]):not(.fg-x-act-btn), button');
                for (let k = 0; k < buttons.length; k++) {
                    const btnText = (buttons[k].textContent || '').trim().toLowerCase();
                    if (STRICT_AD_CTAS.some(cta => btnText === cta)) {
                        isAd = true;
                        break;
                    }
                }
            }

            if (!isAd) {
                if (article.querySelector('a[href*="/ads/"], a[href*="/ad_"], a[href*="ads.instagram.com"]')) {
                    isAd = true;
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
                article.dataset.adFiltered = 'true';
            }
        }

        const videos = document.querySelectorAll('video');
        for (let i = 0; i < videos.length; i++) {
            const video = videos[i];
            const card = findReelCardForVideo(video);
            if (!card) continue;

            let isSponsored = !!card.querySelector('a[href*="/ads/"], a[href*="/ad_"], a[href*="ads.instagram.com"], a[href*="/about/ads"], a[href*="facebook.com/ads"]') ||
                              !!card.querySelector('[aria-label*="Sponsored" i], [aria-label="Ad" i], [aria-label*="advertisement" i], [data-ad-preview], [data-ad-id]');

            if (!isSponsored) {
                const badges = card.querySelectorAll('div[role="button"], button');
                for (let s = 0; s < badges.length; s++) {
                    const el = badges[s];
                    if (el.children.length > 2) continue;
                    const raw = (el.textContent || '').trim().toLowerCase();
                    if (!raw || raw.length > 25) continue;
                    if (/^[\u{1F300}-\u{1F9FF}\s]*ad$/iu.test(raw) || raw === 'sponsored' || raw === 'paid partnership' || raw === 'advertisement') {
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
                    card.dataset.adFiltered = 'true';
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
            } else if (card.hasAttribute('data-fg-reel-ad') || card.dataset.adFiltered === 'true') {
                // Clear stale ad flags when React recycles virtualized reel cards.
                card.removeAttribute('data-fg-reel-ad');
                delete card.dataset.adFiltered;
                delete card.dataset.fgAdSkippedAt;
                card.style.removeProperty('visibility');
                card.style.removeProperty('pointer-events');
            }
        }
    }

    const observer = new MutationObserver(() => {
        if (adBlockingEnabled) {
            filterDynamicSponsoredPosts();
        }
    });

    setInterval(() => {
        if (adBlockingEnabled && !document.hidden) {
            filterDynamicSponsoredPosts();
        }
    }, 1000);

    function init() {
        updateCosmeticFilters();
        const root = document.body || document.documentElement;
        if (root) {
            observer.observe(root, { childList: true, subtree: true });
        }
    }

    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', init);
    } else {
        init();
    }

    if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onMessage) {
        browser.runtime.onMessage.addListener((msg) => {
            if (msg && msg.action === 'updateSettings' && msg.settings) {
                adBlockingEnabled = msg.settings.noAds !== false;
                updateCosmeticFilters();
            }
        });

        browser.runtime.sendMessage({ action: 'getSettings' }, (response) => {
            if (response && response.settings) {
                adBlockingEnabled = response.settings.noAds !== false;
                updateCosmeticFilters();
            }
        });
    }
})();
