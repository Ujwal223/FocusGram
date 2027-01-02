(function () {
function isAuthPage() {
  try {
    const host = (location.hostname || '').toLowerCase();
    if (host.includes('facebook.com') || host.includes('accountscenter.') || host.includes('meta.com')) return true;
    const path = (location.pathname || '').toLowerCase();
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

const DWELL_MS = 200;
const REEL_RE = /^\/reels?\/([A-Za-z0-9_-]{8,})\/?/;
const CODE_RE = /^[A-Za-z0-9_.-]{3,}$/;

// Injected into page context to intercept fetch and XMLHttpRequest responses across isolated worlds.
(function injectApiHook() {
  const SCRIPT_ID = 'fg-reel-api-hook';
  if (document.getElementById(SCRIPT_ID)) return;
  const s = document.createElement('script');
  s.id = SCRIPT_ID;
  s.textContent = `
    (function() {
      const CODE_RE = /^[A-Za-z0-9_-]{8,}$/;
      window.__fg_media_cache = window.__fg_media_cache || new Map();

      function harvest(obj, depth) {
        if (!obj || typeof obj !== 'object' || depth > 14) return;
        if (Array.isArray(obj)) { for (const x of obj) harvest(x, depth + 1); return; }
        const code = obj.code || obj.shortcode;
        if (typeof code === 'string' && CODE_RE.test(code)) {
          let cap = '';
          if (typeof obj.caption === 'string') cap = obj.caption;
          else if (obj.caption && typeof obj.caption.text === 'string') cap = obj.caption.text;
          else if (obj.edge_media_to_caption?.edges?.[0]?.node?.text) cap = obj.edge_media_to_caption.edges[0].node.text;
          const author = (obj.user && typeof obj.user.username === 'string' ? obj.user.username : '') ||
                         (obj.owner && typeof obj.owner.username === 'string' ? obj.owner.username : '');
          
          let videoUrl = '';
          if (Array.isArray(obj.video_versions) && obj.video_versions.length > 0) {
            videoUrl = obj.video_versions[0].url || '';
          }
          let imageUrl = '';
          if (obj.image_versions2 && Array.isArray(obj.image_versions2.candidates) && obj.image_versions2.candidates.length > 0) {
            imageUrl = obj.image_versions2.candidates[0].url || '';
          }

          if (videoUrl || imageUrl) {
            window.__fg_media_cache.set(code, {
              code: code,
              videoUrl: videoUrl,
              imageUrl: imageUrl,
              isVideo: !!videoUrl,
              author: author,
              caption: cap.slice(0, 300)
            });
            while (window.__fg_media_cache.size > 200) {
              window.__fg_media_cache.delete(window.__fg_media_cache.keys().next().value);
            }
          }

          if (author) {
            window.dispatchEvent(new CustomEvent('fg-api-reel', {
              detail: { code: code, author: author, caption: cap.slice(0, 300) }
            }));
          }
        }
        for (const k in obj) harvest(obj[k], depth + 1);
      }

      function remember(text) {
        if (typeof text !== 'string') return;
        const clean = text.replace(/^for\s*\(\s*;\s*;\s*\)\s*;\s*/, '').trim();
        if (!clean) return;
        try {
          harvest(JSON.parse(clean), 0);
          return;
        } catch (_) {}
        const parts = clean.split('\n');
        for (let i = 0; i < parts.length; i++) {
          const p = parts[i].trim();
          if (!p || !p.startsWith('{')) continue;
          try { harvest(JSON.parse(p), 0); } catch (_) {}
        }
      }

      window.__fg_fetch_post_media = async function(shortcode) {
        if (!shortcode) return null;
        if (window.__fg_media_cache && window.__fg_media_cache.has(shortcode)) {
          return window.__fg_media_cache.get(shortcode);
        }
        try {
          const apiURL = new URL('/graphql/query', window.location.origin);
          const params = new URLSearchParams({
            fb_api_caller_class: 'RelayModern',
            fb_api_req_friendly_name: 'PolarisPostRootQuery',
            doc_id: '27852811784380813',
            variables: JSON.stringify({
              shortcode: shortcode,
              __relay_internal__pv__PolarisShortDramaEnabledrelayprovider: false,
              __relay_internal__pv__PolarisMultiCaptionCarouselEnabledrelayprovider: false,
            }),
            server_timestamps: 'true',
          });
          const res = await window.fetch(apiURL.href, {
            method: 'POST',
            headers: {
              'content-type': 'application/x-www-form-urlencoded',
              'x-fb-friendly-name': 'PolarisPostRootQuery',
              'x-ig-app-id': '936619743392459',
              'x-requested-with': 'XMLHttpRequest',
            },
            body: params.toString(),
            credentials: 'include'
          });
          if (res.ok) {
            const data = await res.json();
            const item = data?.data?.xdt_api__v1__media__shortcode__web_info?.items?.[0];
            if (item) {
              let videoUrl = (item.video_versions && item.video_versions[0]?.url) || '';
              let imageUrl = (item.image_versions2?.candidates && item.image_versions2.candidates[0]?.url) || '';
              const result = {
                code: shortcode,
                videoUrl: videoUrl,
                imageUrl: imageUrl,
                isVideo: !!videoUrl,
                author: item.user?.username || '',
                caption: item.caption?.text || ''
              };
              window.__fg_media_cache.set(shortcode, result);
              return result;
            }
          }
        } catch (_) {}
        return null;
      };

      window.addEventListener('fg-request-media', async (e) => {
        const code = e?.detail?.code;
        const reqId = e?.detail?.reqId;
        if (!code || !reqId) return;
        let media = window.__fg_media_cache && window.__fg_media_cache.get(code);
        if (!media && typeof window.__fg_fetch_post_media === 'function') {
          media = await window.__fg_fetch_post_media(code);
        }
        window.dispatchEvent(new CustomEvent('fg-response-media-' + reqId, {
          detail: media || null
        }));
      });

      const isApi = (u) => typeof u === 'string' && (u.includes('graphql') || u.includes('/api/v1/') || u.includes('/clips/'));

      const origFetch = window.fetch;
      if (origFetch) {
        window.fetch = async function(input, init) {
          const p = origFetch.apply(this, arguments);
          try {
            const url = typeof input === 'string' ? input : (input && input.url) || '';
            if (isApi(url)) {
              p.then(res => {
                try { res.clone().text().then(remember).catch(() => {}); } catch (_) {}
              }).catch(() => {});
            }
          } catch (_) {}
          return p;
        };
      }

      const XP = window.XMLHttpRequest && window.XMLHttpRequest.prototype;
      if (XP) {
        const origOpen = XP.open;
        const origSend = XP.send;
        XP.open = function(method, url) {
          this.__fg_url = String(url);
          return origOpen.apply(this, arguments);
        };
        XP.send = function() {
          try {
            if (this.__fg_url && isApi(this.__fg_url)) {
              this.addEventListener('load', function() {
                try {
                  if (!this.responseType || this.responseType === 'text') remember(this.responseText);
                } catch (_) {}
              });
            }
          } catch (_) {}
          return origSend.apply(this, arguments);
        };
      }
    })();
  `;
  (document.head || document.documentElement).appendChild(s);
})();

const apiMeta = new Map();
const authorToCode = new Map();

window.addEventListener('fg-api-reel', (e) => {
  if (e && e.detail) {
    const d = e.detail;
    apiMeta.set(d.code, { author: d.author, caption: d.caption });
    if (d.author) authorToCode.set(d.author.toLowerCase(), d.code);
    while (apiMeta.size > 400) apiMeta.delete(apiMeta.keys().next().value);
  }
});

function fromHead(code) {
  const get = (sel, attr) => {
    const e = document.querySelector(sel);
    return e ? (e.getAttribute(attr) || '') : '';
  };
  const canon = get('link[rel="canonical"]', 'href');
  const ogUrl = get('meta[property="og:url"]', 'content');
  const alUrl = get('meta[property="al:android:url"]', 'content');
  if (![canon, ogUrl, alUrl].some((u) => u.includes(code))) return null;

  let author = '';
  let m = new RegExp('instagram\\.com/([A-Za-z0-9._]+)/reels?/' + code).exec(ogUrl);
  if (m) author = m[1];
  if (!author) {
    m = /\(@([A-Za-z0-9._]+)\)/.exec(get('meta[name="twitter:title"]', 'content'));
    if (m) author = m[1];
  }
  m = /^[\s\S]*? on Instagram: "([\s\S]*)"\s*$/.exec(get('meta[property="og:title"]', 'content'));
  const caption = m ? m[1].slice(0, 300) : '';
  return author || caption ? { author, caption } : null;
}

const RESERVED_AUTHOR_SEGMENTS = new Set([
  'home', 'explore', 'reels', 'reel', 'direct', 'stories', 'p',
  'accounts', 'legal', 'about', 'audio', 'tags', 'hashtags', 'videos', 'clips', 'instagram'
]);

function sanitizeAuthorText(raw) {
  const clean = String(raw || '').trim().replace(/^@+/, '');
  if (!clean || clean.startsWith('#') || /\s/.test(clean)) return '';
  if (RESERVED_AUTHOR_SEGMENTS.has(clean.toLowerCase())) return '';
  return clean;
}

function isNonCaptionText(raw, author) {
  const txt = String(raw || '').trim();
  if (txt.length < 2) return true;
  const lower = txt.toLowerCase();
  if (author && (lower === author.toLowerCase() || lower === '@' + author.toLowerCase())) return true;
  if (/^(?:follow|following|requested|watch\s+more|view\s+profile|sign\s+up|install\s+now|learn\s+more|shop\s+now|see\s+details|view\s+insights|boost\s+reel|more|[….]+\s*more)$/i.test(lower)) return true;
  if (lower.includes('original audio') || lower.startsWith('liked by ') || lower.startsWith('verified')) return true;
  if (/^\d+[\d,.]*\s*[KkMmBb]?$/.test(txt)) return true;
  if (/^(?:like|likes|comment|comments|share|shares|save|remix|send|audio|music|tagged|ad|sponsored|paid\s+partnership)$/i.test(lower)) return true;
  return false;
}

function extractVisibleCaptionText(el) {
  if (!el) return '';
  let txt = '';
  if (typeof el.cloneNode === 'function' && el.querySelector && el.querySelector('[aria-hidden="true"]')) {
    const clone = el.cloneNode(true);
    clone.querySelectorAll('[aria-hidden="true"]').forEach((hidden) => hidden.remove());
    txt = clone.textContent || '';
  } else {
    txt = el.textContent || '';
  }
  return txt.replace(/\s*(?:…|\.\.\.)\s*more\s*$/i, '').replace(/\s+/g, ' ').trim();
}

// Resolve metadata from harvested API responses, visible active card, and matching head tags.
function lookup(code) {
  const a = apiMeta.get(code) || {};
  let author = sanitizeAuthorText(a.author || '');
  let caption = isNonCaptionText(a.caption || '', author) ? '' : String(a.caption || '').slice(0, 300);

  if (!author || !caption) {
    const activeVideo = getVisibleActiveVideo();
    let targetCard = null;

    if (code) {
      const codeLinks = document.querySelectorAll('a[href*="/reel/' + code + '"], a[href*="/reels/' + code + '"], a[href*="/p/' + code + '"]');
      for (let i = 0; i < codeLinks.length; i++) {
        if (codeLinks[i].closest('header, nav, [role="navigation"], [role="banner"]')) continue;
        const href = (codeLinks[i].getAttribute('href') || '').toLowerCase();
        if (href.includes('applink.instagram.com')) continue;
        targetCard = codeLinks[i].closest('article, [data-fg-reel-card]') || codeLinks[i].parentElement;
        if (targetCard) break;
      }
    }

    if (!targetCard && activeVideo) {
      const vh = window.innerHeight || 800;
      let c = activeVideo.closest('article, [data-fg-reel-card]');
      if (!c || c.querySelectorAll('video').length > 1 || c.hasAttribute('data-fg-reel-scroller') || c.hasAttribute('data-fg-reel-deck') || c.scrollHeight > vh * 1.65) {
        c = activeVideo.parentElement;
        let best = null;
        while (c && c !== document.body && c !== document.documentElement && c.tagName !== 'MAIN') {
          if (c.querySelectorAll('video').length > 1 || c.hasAttribute('data-fg-reel-scroller') || c.hasAttribute('data-fg-reel-deck') || c.scrollHeight > vh * 1.65) {
            break;
          }
          if (c.querySelector('a[href$="/reels/"], a[href*="/audio/"], div.x1xmf6yo')) {
            best = c;
          }
          c = c.parentElement;
        }
        c = best;
      }
      targetCard = c || activeVideo.parentElement;
    }

    if (targetCard && targetCard.querySelectorAll('video').length <= 1 && !targetCard.hasAttribute('data-fg-reel-scroller')) {
      if (!author) {
        const authorLinks = targetCard.querySelectorAll('a[href$="/reels/"][role="link"], a[href$="/reels/"], a[href*="/reels/"]:has(img), header a[href^="/"], a[href^="/"]:has(img)');
        for (let i = 0; i < authorLinks.length; i++) {
          if (authorLinks[i].closest('header, nav, [role="navigation"], [role="banner"]')) continue;
          const href = (authorLinks[i].getAttribute('href') || '').trim();
          if (!href || href.includes('applink.instagram.com') || href.includes('/audio/') || href.includes('/explore/') || href.includes('/tags/')) continue;
          const seg = href.replace(/^\/+|\/+$/g, '').split('/')[0];
          const cand = sanitizeAuthorText(seg);
          if (cand) {
            author = cand;
            break;
          }
        }
      }
      if (!caption) {
        const tiers = [
          Array.from(targetCard.querySelectorAll('div.x1xmf6yo [dir="auto"], div.x1xmf6yo > span, div.x1xmf6yo')),
          Array.from(targetCard.querySelectorAll('h1, h2, span[dir="auto"], div[dir="auto"]'))
        ];
        for (const textCandidates of tiers) {
          for (const el of textCandidates) {
            if (el.closest('a[href*="/audio/"], a[href$="/reels/"], header, nav, [role="navigation"], [role="banner"], [data-fg-reel-actions], [aria-hidden="true"]')) continue;
            if (el.querySelector && el.querySelector('video, a[href$="/reels/"]')) continue;
            const btnParent = el.closest('button, [role="button"]');
            if (btnParent && (btnParent.tagName === 'BUTTON' || btnParent.querySelector('svg[aria-label], svg'))) continue;
            const txt = extractVisibleCaptionText(el);
            if (!isNonCaptionText(txt, author)) {
              caption = txt.slice(0, 300);
              break;
            }
          }
          if (caption) break;
        }
      }
    }
  }

  if (!author || !caption) {
    const h = fromHead(code) || {};
    if (!author) author = sanitizeAuthorText(h.author || '');
    if (!caption && h.caption && !isNonCaptionText(h.caption, author)) caption = h.caption;
  }

  if (!author && code.startsWith('reel_')) {
    author = sanitizeAuthorText(code.replace(/^reel_/, ''));
  }
  return { author: author || '', caption: caption || '' };
}

let cur = null;
let timer = null;
let isInitialReelMount = true;
let lastVideoEl = null;
let lastVideoSrc = '';
let lastScrollTop = -1;
let lastAuthor = '';
let lastCaption = '';
let initialEntryVideo = null;
const unfilled = new Set();

function getScrollerTop() {
  const scroller = document.querySelector('[data-fg-reel-scroller="1"]');
  if (scroller && scroller !== window) return scroller.scrollTop || 0;
  return window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0;
}

function getVisibleActiveVideo() {
  const vh = window.innerHeight || 800;
  const videos = Array.from(document.querySelectorAll('video'));
  let best = null;
  let bestScore = -1;
  for (let i = 0; i < videos.length; i++) {
    const v = videos[i];
    const r = v.getBoundingClientRect();
    if (r.height < 100) continue;
    const visibleHeight = Math.max(0, Math.min(r.bottom, vh) - Math.max(r.top, 0));
    if (visibleHeight <= 0) continue;
    const centerDist = Math.abs((r.top + r.height / 2) - vh / 2);
    const playingBonus = (!v.paused && visibleHeight >= vh * 0.45) ? (vh * 0.25) : 0;
    const score = visibleHeight + playingBonus - centerDist * 0.25;
    if (score > bestScore) {
      bestScore = score;
      best = v;
    }
  }
  return best || videos[0] || null;
}

function isVideoCentered(v) {
  if (!v || !v.isConnected) return false;
  const vh = window.innerHeight || 800;
  const r = v.getBoundingClientRect();
  if (!r || r.height <= 100) return false;
  return Math.max(0, Math.min(r.bottom, vh) - Math.max(r.top, 0)) >= vh * 0.45;
}

function hasVisibleCodeCard(code) {
  if (!code) return false;
  const vh = window.innerHeight || 800;
  const links = document.querySelectorAll('a[href*="/reel/' + code + '"], a[href*="/reels/' + code + '"], a[href*="/p/' + code + '"]');
  for (let i = 0; i < links.length; i++) {
    if (links[i].closest('header, nav, [role="navigation"], [role="banner"]')) continue;
    const href = (links[i].getAttribute('href') || '').toLowerCase();
    if (href.includes('applink.instagram.com') || href.includes('/audio/')) continue;
    const r = links[i].getBoundingClientRect ? links[i].getBoundingClientRect() : null;
    if (r && r.height > 0 && r.bottom > 80 && r.top < vh - 80) return true;
  }
  return false;
}

function report(type, code) {
  const m = lookup(code);
  browser.runtime.sendMessage({
    t: 'fg-watched', type, code, author: m.author, caption: m.caption,
  }).catch(() => {});
  return m;
}

function getActiveReelCode() {
  // Prefer authoritative URL shortcode first so vertical scroll URL changes count reliably.
  const urlMatch = /^\/reels?\/([A-Za-z0-9_-]{4,})\/?/.exec(location.pathname);
  if (urlMatch && !['reels', 'reel', 'audio', 'videos', 'clips', 'explore', 'home', 'direct', 'stories'].includes(urlMatch[1].toLowerCase())) {
    return urlMatch[1];
  }
  const strictMatch = REEL_RE.exec(location.pathname);
  if (strictMatch) return strictMatch[1];

  const activeVideo = getVisibleActiveVideo();

  if (activeVideo) {
    const cleanSrc = (activeVideo.currentSrc || activeVideo.src || '').split('?')[0];
    if (cleanSrc) {
      try {
        const caches = [];
        if (window.__fg_media_cache) caches.push(window.__fg_media_cache);
        const rawWin = window.wrappedJSObject;
        if (rawWin) {
          if (rawWin.__fg_media_cache) caches.push(rawWin.__fg_media_cache);
          if (rawWin.__fg_media_harvest) caches.push(rawWin.__fg_media_harvest);
        }
        for (const cache of caches) {
          const entries = typeof cache.entries === 'function' ? cache.entries() : Object.entries(cache);
          for (const [code, item] of entries) {
            const vUrl = item && item.videoUrl ? String(item.videoUrl).split('?')[0] : '';
            if (vUrl && (cleanSrc.includes(vUrl) || vUrl.includes(cleanSrc))) {
              return code;
            }
          }
        }
      } catch (_) {}
    }

    let card = activeVideo.closest('article, [data-fg-reel-card]');
    const cardHeight = card && card.getBoundingClientRect ? card.getBoundingClientRect().height : 0;
    if (!card || card.querySelectorAll('video').length > 1 || card.hasAttribute('data-fg-reel-scroller') ||
        (cardHeight > window.innerHeight * 1.25) || (card.scrollHeight > window.innerHeight * 1.45) ||
        !card.querySelector('a[href*="/reel/"], a[href*="/p/"], a[href*="/reels/"]')) {
      card = activeVideo.parentElement;
      while (card && card !== document.body && card !== document.documentElement) {
        if (card.querySelectorAll('video').length > 1 || card.hasAttribute('data-fg-reel-scroller')) {
          card = null;
          break;
        }
        try {
          const cs = window.getComputedStyle(card);
          if (/(scroll|auto)/.test(cs.overflowY) && card.scrollHeight > card.clientHeight + 20) {
            card = null;
            break;
          }
        } catch (_) {}
        const r = card.getBoundingClientRect();
        if ((r && r.height > window.innerHeight * 1.25) || (card.scrollHeight > window.innerHeight * 1.45)) {
          card = null;
          break;
        }
        if (card.querySelector('a[href*="/reel/"], a[href*="/p/"], a[href*="/reels/"]')) break;
        card = card.parentElement;
      }
    }
    if (card && card.querySelectorAll('video').length <= 1 && !card.hasAttribute('data-fg-reel-scroller')) {
      const link = card.querySelector('a[href*="/reel/"], a[href*="/p/"], a[href*="/reels/"]');
      if (link && link.href) {
        const lm = /\/(?:reel|reels|p)\/([A-Za-z0-9_-]{5,})/.exec(link.href);
        if (lm) return lm[1];
      }
    }
  }

  return null;
}

function tick() {
  if (!location.pathname.startsWith('/reel')) {
    isInitialReelMount = true;
    cur = null;
    lastVideoEl = null;
    lastVideoSrc = '';
    lastScrollTop = -1;
    lastAuthor = '';
    lastCaption = '';
    initialEntryVideo = null;
    clearTimeout(timer);
    return;
  }
  const activeVideo = getVisibleActiveVideo();
  if (isInitialReelMount && !initialEntryVideo && activeVideo) {
    initialEntryVideo = activeVideo;
  }
  const code = getActiveReelCode();
  if (!code) return;
  const activeSrc = activeVideo ? (activeVideo.currentSrc || activeVideo.src || '') : '';
  const scrollTopNow = getScrollerTop();
  const vh = window.innerHeight || 800;
  if (code === cur) {
    if (!lastVideoEl && activeVideo) lastVideoEl = activeVideo;
    if (!lastVideoSrc && activeSrc) lastVideoSrc = activeSrc;
    if (lastScrollTop < 0) lastScrollTop = scrollTopNow;
    return;
  }
  const metaNow = lookup(code);
  const scrolledEnough = lastScrollTop >= 0 && Math.abs(scrollTopNow - lastScrollTop) >= Math.max(80, Math.round(vh * 0.35));
  const metaChanged = Boolean(
    (metaNow.author && lastAuthor && metaNow.author !== lastAuthor) ||
    (metaNow.caption && lastCaption && metaNow.caption !== lastCaption)
  );
  if (!isInitialReelMount &&
      lastVideoEl &&
      activeVideo === lastVideoEl &&
      isVideoCentered(activeVideo) &&
      lastVideoSrc &&
      activeSrc === lastVideoSrc &&
      !scrolledEnough &&
      !metaChanged &&
      !hasVisibleCodeCard(code)) {
    return;
  }
  cur = code;
  lastVideoEl = activeVideo;
  lastVideoSrc = activeSrc;
  lastScrollTop = scrollTopNow;
  lastAuthor = metaNow.author || '';
  lastCaption = metaNow.caption || '';
  clearTimeout(timer);
  if (isInitialReelMount) {
    isInitialReelMount = false;
    const movedPastInitialVideo = Boolean(initialEntryVideo && activeVideo && activeVideo !== initialEntryVideo);
    const found = report(movedPastInitialVideo ? 'watched' : 'meta', code);
    if (!found.author || !found.caption) unfilled.add(code);
    return;
  }
  const found = report('watched', code);
  if (found.author) lastAuthor = found.author;
  if (found.caption) lastCaption = found.caption;
  if (!found.author || !found.caption) unfilled.add(code);
}

function fill() {
  unfilled.forEach((code) => {
    const m = lookup(code);
    if (m.author || m.caption) {
      report('meta', code);
      if (m.author && m.caption) unfilled.delete(code);
    }
  });
  if (unfilled.size > 50) unfilled.delete(unfilled.values().next().value);
}

window.addEventListener('popstate', tick);
window.addEventListener('hashchange', tick);
window.addEventListener('focusgram:urlchange', tick);
window.addEventListener('touchend', () => setTimeout(tick, 60), { passive: true });
document.addEventListener('scroll', () => { if (location.pathname.startsWith('/reel')) tick(); }, { passive: true, capture: true });
setInterval(tick, 300);
setInterval(fill, 1000);
})();
