/**
 * Background script routing ad/telemetry blocking, native host messaging,
 * and content script coordination for web requests and settings updates.
 */

'use strict';

const _rawConsole = globalThis.console;
const console = {
    log: function () { if (cachedSettings && cachedSettings.debugLogs === true && _rawConsole.log) _rawConsole.log.apply(_rawConsole, arguments); },
    debug: function () { if (cachedSettings && cachedSettings.debugLogs === true && _rawConsole.debug) _rawConsole.debug.apply(_rawConsole, arguments); },
    info: function () { if (cachedSettings && cachedSettings.debugLogs === true && _rawConsole.info) _rawConsole.info.apply(_rawConsole, arguments); },
    warn: function () { if (_rawConsole.warn) _rawConsole.warn.apply(_rawConsole, arguments); },
    error: function () { if (_rawConsole.error) _rawConsole.error.apply(_rawConsole, arguments); }
};

let cachedSettings = {
    noAds: true,
    noStories: false,
    noReels: false,
    blurExplore: false,
    hideLikeCounts: false,
    hideFollowerCounts: false,
    hideSuggestedPosts: false,
    hideShopTab: false,
    hideNotesTray: false,
    noAutoplay: false,
    grayscale: false,
    minimalMode: false,
    ghostModeEnabled: false,
    ghostHideStorySeen: true,
    ghostHideDirectSeen: true,
    ghostHideTypingIndicator: true,
    unblurMode: 'tap',
    videoDownloadEnabled: false,
    storySearchEnabled: true,
    customBioFontsEnabled: true,
    followTrackerEnabled: true,
    debugLogs: false,
    chatLockMode: 'individual',
    chatLockAll: false,
    lockedChatIds: [],
    lockedChatUsernames: {}
};

let userIsAuthenticated = false;

const BLOCKED_URL_PATTERNS = [
    "*://*.instagram.com/logging_client_events*",
    "*://*.instagram.com/ajax/bz*",
    "*://graph.instagram.com/*",
    "*://*.instagram.com/api/v1/ads/*",
    "*://*.instagram.com/api/v1/ad_*",
    "*://*.instagram.com/api/v1/feed/saved/ads*",
    "*://*.instagram.com/api/v1/feed/reels_tray/ads*",
    "*://*.instagram.com/api/v1/stories/tray/ads*",
    "*://*.instagram.com/api/v1/stories/ads*",
    "*://*.instagram.com/api/v1/feed/timeline/ads*",
    "*://*.instagram.com/api/v1/clips/home/ads*",
    "*://*.instagram.com/api/v1/clips/ads*",
    "*://*.instagram.com/api/v1/clips/stream/ads*",
    "*://*.facebook.com/tr/*",
    "*://*.facebook.com/tr?*",
    "*://*.facebook.net/*",
    "*://connect.facebook.net/*",
    "*://*.meta.com/telemetry*",
    "*://*.doubleclick.net/*",
    "*://*.googleadservices.com/*",
    "*://*.googlesyndication.com/*",
    "*://*.adservice.google.*/*",
    "*://*.cdninstagram.com/v/t51.2885-15/e35/*_ad*"
];

const GHOST_BLOCKED_URL_PATTERNS = [
    "*://*.instagram.com/api/v1/stories/reel/seen*",
    "*://*.instagram.com/stories/reel/seen*",
    "*://*.instagram.com/api/v1/stories/update_seen*",
    "*://*.instagram.com/api/v1/direct_v2/threads/*/items/*/seen*",
    "*://*.instagram.com/api/v1/direct_v2/threads/broadcast/typing*",
    "*://*.instagram.com/api/v1/direct_v2/threads/typing*",
    "*://*.instagram.com/api/v1/direct_v2/threads/seen*",
    "*://*.instagram.com/api/v1/direct_v2/threads/*/seen*",
    "*://*.instagram.com/api/v1/direct_v2/threads/*/mark_seen*",
    "*://*.instagram.com/api/v1/direct_v2/threads/*/mark_read*"
];

if (typeof browser !== 'undefined' && browser.webRequest && browser.webRequest.onBeforeRequest) {
    browser.webRequest.onBeforeRequest.addListener(
        function (details) {
            // Strictly do nothing until authentication has succeeded and user is in the app.
            if (cachedSettings.noAds === false || !userIsAuthenticated) {
                return { cancel: false };
            }
            const url = (details.url || '').toLowerCase();
            // Preserve all auth flows, login scripts, Facebook SDKs, telemetry, and challenge endpoints without interception.
            if (url.includes('/accounts/') || url.includes('/login') || url.includes('/signup') ||
                url.includes('/two_factor') || url.includes('/challenge') || url.includes('/onetap') ||
                url.includes('facebook.net') || url.includes('facebook.com') || url.includes('accountscenter.') ||
                url.includes('/ajax/bz') || url.includes('/api/v1/web/accounts/') || url.includes('/api/v1/accounts/')) {
                return { cancel: false };
            }
            console.log('[Content Blocker] Intercepted and blocked network ad request:', details.url);
            return { cancel: true };
        },
        { urls: BLOCKED_URL_PATTERNS },
        ["blocking"]
    );
    console.log('[Content Blocker] Network interception active across', BLOCKED_URL_PATTERNS.length, 'patterns.');

    browser.webRequest.onBeforeRequest.addListener(
        function (details) {
            if (!userIsAuthenticated || !cachedSettings.ghostModeEnabled) return { cancel: false };
            const url = (details.url || '').toLowerCase();
            if (url.includes('/accounts/') || url.includes('/login') || url.includes('/signup')) {
                return { cancel: false };
            }
            if (url.includes('/broadcast/text') || url.includes('/broadcast/media')) {
                return { cancel: false };
            }
            if (cachedSettings.ghostHideStorySeen && (url.includes('stories/reel/seen') || url.includes('story/seen') || url.includes('update_seen'))) {
                console.log('[Ghost Mode] Blocked story seen network call:', details.url);
                return { cancel: true };
            }
            if (cachedSettings.ghostHideDirectSeen && (url.includes('/seen') || url.includes('mark_seen') || url.includes('mark_read'))) {
                console.log('[Ghost Mode] Blocked direct seen network call:', details.url);
                return { cancel: true };
            }
            if (cachedSettings.ghostHideTypingIndicator && url.includes('/typing')) {
                console.log('[Ghost Mode] Blocked direct typing network call:', details.url);
                return { cancel: true };
            }
            return { cancel: false };
        },
        { urls: GHOST_BLOCKED_URL_PATTERNS },
        ["blocking"]
    );

    // Suppress heavy subresources (images, video streams, audio, and web fonts)
    // exclusively for the background headless DM notification session to preserve battery and RAM.
    const bgDmTabIds = new Set();

    if (typeof browser !== 'undefined' && browser.tabs && browser.tabs.onRemoved) {
        browser.tabs.onRemoved.addListener((tabId) => {
            bgDmTabIds.delete(tabId);
        });
    }

    browser.webRequest.onBeforeRequest.addListener(
        function (details) {
            const origin = (details.originUrl || details.documentUrl || '').toLowerCase();
            const targetUrl = (details.url || '').toLowerCase();
            const hasValidTab = typeof details.tabId === 'number' && details.tabId >= 0;
            const isBgDmSession = (hasValidTab && bgDmTabIds.has(details.tabId)) ||
                origin.includes('focusgram_bg_dm=1') ||
                targetUrl.includes('focusgram_bg_dm=1');

            if (isBgDmSession) {
                if (hasValidTab) {
                    bgDmTabIds.add(details.tabId);
                }
                const type = details.type;
                if (type === 'image' || type === 'media' || type === 'font') {
                    return { cancel: true };
                }
            }
            return { cancel: false };
        },
        { urls: ["<all_urls>"] },
        ["blocking"]
    );

    // Passively capture viewers list responses without issuing external requests.
    const storyViewersCache = new Map();

    browser.webRequest.onBeforeRequest.addListener(
        function (details) {
            if (!userIsAuthenticated) return;
            const url = details.url || '';
            const match = url.match(/\/api\/v1\/media\/(\d+)\/list_reel_media_viewer\//);
            if (!match) return;

            const mediaId = match[1];

            // Broadcast early phase so UI surfaces the search bar before payload arrives.
            broadcastToTabs({
                action: 'storyViewersDetected',
                phase: 'loading',
                mediaId: mediaId,
                url: url
            });

            if (typeof browser.webRequest.filterResponseData === 'function') {
                try {
                    const filter = browser.webRequest.filterResponseData(details.requestId);
                    const chunks = [];

                    filter.ondata = function (event) {
                        chunks.push(event.data);
                        filter.write(event.data);
                    };

                    filter.onstop = async function () {
                        filter.close();
                        try {
                            const blob = new Blob(chunks);
                            const text = await blob.text();
                            const json = JSON.parse(text);
                            const users = json.users || [];
                            const rawViewers = json.viewers || [];

                            const existing = storyViewersCache.get(mediaId) || [];
                            const userMap = new Map(existing.map(u => [String(u.pk || u.id), u]));

                            users.forEach(u => {
                                const pk = String(u.pk || u.id);
                                if (!pk) return;
                                userMap.set(pk, {
                                    pk: pk,
                                    username: u.username || '',
                                    fullName: u.full_name || '',
                                    avatar: u.profile_pic_url || '',
                                    isVerified: !!u.is_verified,
                                    hasLiked: false
                                });
                            });

                            rawViewers.forEach(v => {
                                const u = v.user || v;
                                const pk = String(u.pk || u.id);
                                if (!pk) return;
                                const existingEntry = userMap.get(pk) || {};
                                userMap.set(pk, {
                                    pk: pk,
                                    username: u.username || existingEntry.username || '',
                                    fullName: u.full_name || existingEntry.fullName || '',
                                    avatar: u.profile_pic_url || existingEntry.avatar || '',
                                    isVerified: !!(u.is_verified || existingEntry.isVerified),
                                    hasLiked: !!(v.has_liked || existingEntry.hasLiked)
                                });
                            });

                            const viewerList = Array.from(userMap.values());
                            storyViewersCache.set(mediaId, viewerList);
                            console.log(`[FocusGram] Story viewers captured for ${mediaId}: ${viewerList.length} users`);

                            // Broadcast captured viewers to active tabs
                            broadcastToTabs({
                                action: 'storyViewersDetected',
                                phase: 'ready',
                                mediaId: mediaId,
                                viewers: viewerList
                            });
                            broadcastToTabs({
                                action: 'storyViewersCaptured',
                                mediaId: mediaId,
                                viewers: viewerList
                            });
                        } catch (e) {
                            console.warn('[FocusGram] Error parsing story viewers payload:', e);
                        }
                    };
                } catch (err) {
                    console.warn('[FocusGram] filterResponseData error:', err);
                }
            }
        },
        { urls: ["*://*.instagram.com/api/v1/media/*/list_reel_media_viewer/*"] },
        ["blocking"]
    );
}

// Cache only the follower/following pages the user opens. These local batches let
// Follow Insights collect pagination pages in the content script without Kotlin HTTP.
const followListCache = new Map();
if (typeof browser !== 'undefined' && browser.webRequest && browser.webRequest.onBeforeRequest &&
    typeof browser.webRequest.filterResponseData === 'function') {
    browser.webRequest.onBeforeRequest.addListener((details) => {
        if (cachedSettings.followTrackerEnabled === false) {
            console.debug('[FocusGram Follow Insights] background capture skipped: feature disabled');
            return;
        }
        const docUrl = (details.documentUrl || details.originUrl || '').toLowerCase();
        if (/\/(?:accounts\/login|accounts\/signup|two_factor|challenge)/.test(docUrl)) return;
        const url = details.url || '';
        if (/[?&]query=[^&]+/i.test(url)) return;
        const match = url.match(/\/api\/v1\/friendships\/(\d+)\/(followers|following)\b/i);
        if (!match) return;

        const targetIgId = match[1];
        const listType = match[2].toLowerCase();
        const pageMatch = docUrl.match(/^https?:\/\/(?:www\.)?instagram\.com\/([a-z0-9._]{1,30})\/(followers|following)(?:[/?#]|$)/i);
        const pageUsername = pageMatch && pageMatch[2].toLowerCase() === listType ? pageMatch[1] : '';
        console.debug('[FocusGram Follow Insights] background observed list request', { listType });
        const isFirstPage = !/[?&]max_id=[^&]+/i.test(url);
        const cacheKey = `${targetIgId}_${listType}`;
        try {
            const filter = browser.webRequest.filterResponseData(details.requestId);
            const chunks = [];
            filter.ondata = (event) => {
                chunks.push(event.data);
                filter.write(event.data);
            };
            filter.onstop = async () => {
                filter.close();
                try {
                    const json = JSON.parse((await new Blob(chunks).text()).replace(/^for\s*\(\s*;\s*;\s*\)\s*;\s*/, ''));
                    const rawUsers = Array.isArray(json.users) ? json.users : [];
                    const users = rawUsers.map((u) => ({
                        userId: String(u && (u.pk || u.pk_id || u.id) || '').trim(),
                        username: String(u && u.username || ''),
                        fullName: String(u && u.full_name || ''),
                        profilePicUrl: String(u && u.profile_pic_url || ''),
                        isVerified: !!(u && u.is_verified)
                    })).filter((u) => u.userId);
                    const existing = isFirstPage ? null : followListCache.get(cacheKey);
                    const userMap = new Map((existing ? existing.users : []).map((u) => [u.userId, u]));
                    users.forEach((u) => userMap.set(u.userId, u));
                    const hasMore = (json.next_max_id != null && String(json.next_max_id).length > 0) || json.has_more === true || json.more_available === true;
                    followListCache.set(cacheKey, {
                        targetIgId, listType, users: Array.from(userMap.values()), hasMore,
                        isFirstPage, hasFirstPage: !!(isFirstPage || (existing && existing.hasFirstPage)),
                        capturedAt: Date.now()
                    });
                    while (followListCache.size > 5) followListCache.delete(followListCache.keys().next().value);
                    console.debug('[FocusGram Follow Insights] background parsed list page', { listType, userCount: users.length, hasMore, isFirstPage });
                    if (pageUsername) {
                        const sent = sendToNative({ action: 'followListBatch', pageUsername, targetIgId, listType, users, hasMore, isFirstPage });
                        console.debug(sent ? '[FocusGram Follow Insights] page sent through native port' : '[FocusGram Follow Insights] page queued for native port', { listType, userCount: users.length, hasMore, isFirstPage });
                    } else {
                        console.debug('[FocusGram Follow Insights] Android forwarding skipped: document is not the matching profile list route', { listType });
                    }
                } catch (error) {
                    console.warn('[FocusGram Follow Insights] background response parse failed', error && error.name || 'error');
                }
            };
        } catch (error) {
            console.warn('[FocusGram Follow Insights] response observer setup failed', error && error.name || 'error');
        }
    }, { urls: ["*://*.instagram.com/api/v1/friendships/*/followers*", "*://*.instagram.com/api/v1/friendships/*/following*"] }, ["blocking"]);
}

let nativePort = null;
const pendingNativeMessages = [];

function sendToNative(msg) {
    if (!msg) return false;
    if (nativePort) {
        try {
            nativePort.postMessage(msg);
            console.log('[FocusGram Background] Forwarded action to native host:', msg.action || msg.type || 'unknown');
            return true;
        } catch (e) {
            console.warn('[FocusGram Background] postMessage failed, queueing message:', e);
            nativePort = null;
        }
    }
    pendingNativeMessages.push(msg);
    if (pendingNativeMessages.length > 50) pendingNativeMessages.shift();
    connectNativePort();
    return false;
}

let isConnectingPort = false;

function flushPendingMessages() {
    if (!nativePort) return;
    while (pendingNativeMessages.length > 0) {
        const msg = pendingNativeMessages.shift();
        try {
            nativePort.postMessage(msg);
            console.log('[FocusGram Background] Flushed queued action to native host:', msg.action || msg.type || 'unknown');
        } catch (e) {
            console.error('[FocusGram Background] Error flushing queued message, discarding poisoned entry:', e);
            nativePort = null;
            setTimeout(connectNativePort, 3000);
            break;
        }
    }
}

function connectNativePort() {
    if (isConnectingPort || nativePort) return;
    isConnectingPort = true;
    try {
        if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.connectNative) {
            nativePort = browser.runtime.connectNative("focusgram");
            console.log('[FocusGram Background] Connected to native host "focusgram"');
            isConnectingPort = false;

            nativePort.onMessage.addListener((msg) => {
                console.log('[FocusGram Background] Message from Android host:', msg);
                if (!msg) return;

                if (msg.action === 'updateSettings' && msg.settings) {
                    Object.assign(cachedSettings, msg.settings);
                }
                if (msg.action === 'hydrateFollowAvatars' && Array.isArray(msg.items)) {
                    hydrateFollowAvatars(msg.targetKey || '', msg.checkedAt || 0, msg.items);
                    return;
                }
                if (msg.action === 'followTrackerReset' || msg.action === 'followTrackerReload') {
                    followListCache.clear();
                }
                if (msg.revealMode) {
                    cachedSettings.unblurMode = msg.revealMode;
                }
                broadcastToTabs(msg);
            });

            nativePort.onDisconnect.addListener((p) => {
                console.warn('[FocusGram Background] Native port disconnected, will retry...');
                nativePort = null;
                isConnectingPort = false;
                setTimeout(connectNativePort, 3000);
            });

            flushPendingMessages();
        } else {
            isConnectingPort = false;
        }
    } catch (e) {
        console.error('[FocusGram Background] Error connecting native port:', e);
        nativePort = null;
        isConnectingPort = false;
        setTimeout(connectNativePort, 3000);
    }
}

connectNativePort();

const connectedContentPorts = new Set();
if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onConnect) {
    browser.runtime.onConnect.addListener((port) => {
        if (port.name === 'focusgram-content') {
            connectedContentPorts.add(port);
            // Immediately send current cached settings to the connected content script
            try {
                port.postMessage({
                    action: 'updateSettings',
                    settings: cachedSettings,
                    revealMode: cachedSettings.unblurMode
                });
            } catch (_) {}
            port.onDisconnect.addListener(() => {
                connectedContentPorts.delete(port);
            });
        }
    });
}

function broadcastToTabs(message) {
    // 1. Dispatch directly to connected content script ports (reliable in GeckoView)
    for (const port of connectedContentPorts) {
        try {
            port.postMessage(message);
        } catch (_) {}
    }
    // 2. Also attempt browser.tabs query as fallback
    if (typeof browser !== 'undefined' && browser.tabs && browser.tabs.query) {
        try {
            browser.tabs.query({}, (tabs) => {
                if (tabs && tabs.length > 0) {
                    for (const tab of tabs) {
                        try {
                            browser.tabs.sendMessage(tab.id, message).catch(() => {});
                        } catch (_) {}
                    }
                }
            });
        } catch (_) {}
    }
}

if (typeof browser !== 'undefined' && browser.runtime && browser.runtime.onMessage) {
    browser.runtime.onMessage.addListener((message, sender, sendResponse) => {
        if (!message) return false;

        if (message.action === 'authStateChanged') {
            const senderUrl = (sender && sender.url) || '';
            if (!senderUrl.includes('focusgram_bg_dm=1')) {
                userIsAuthenticated = !!message.isAuthenticated;
            }
        }

        if (message.action === 'getSettings') {
            if (typeof sendResponse === 'function') {
                sendResponse({ settings: cachedSettings });
            }
            return false;
        }

        if (message.action === 'getStoryViewers') {
            const mediaId = message.mediaId;
            const viewers = mediaId ? (storyViewersCache.get(mediaId) || []) : [];
            if (typeof sendResponse === 'function') {
                sendResponse({ viewers: viewers });
            }
            return false;
        }

        if (message.action === 'getFollowListCache') {
            const type = String(message.listType || '').toLowerCase();
            const since = Number(message.since || 0);
            const entries = Array.from(followListCache.values()).filter((entry) =>
                (!type || entry.listType === type) && entry.capturedAt >= since
            );
            if (typeof sendResponse === 'function') sendResponse({ entries });
            return false;
        }

        if (message.action === 'clearFollowListCache') {
            followListCache.clear();
            if (typeof sendResponse === 'function') sendResponse({ status: 'cleared' });
            return false;
        }

        if (message.action === 'broadcastToTabs' && message.payload) {
            broadcastToTabs(message.payload);
            if (typeof sendResponse === 'function') {
                sendResponse({ status: 'broadcasted' });
            }
            return false;
        }

        if (message.type === 'ReelMetadata' || message.action === 'reelViewed' || message.action === 'reelWatched') {
            const payload = message.payload || message.data || message.reel || message;
            sendToNative({
                action: 'reelViewed',
                type: message.type || 'reelViewed',
                code: payload.code || message.code || '',
                url: payload.url || message.url || '',
                title: payload.caption || payload.title || message.caption || message.title || '',
                caption: payload.caption || message.caption || '',
                author: payload.author || message.author || '',
                thumbnailUrl: payload.thumbnailUrl || message.thumbnailUrl || ''
            });
        } else {
            sendToNative(message);
        }

        if (typeof sendResponse === 'function') {
            sendResponse({ status: 'forwarded' });
        }
        return false;
    });
}

async function hydrateFollowAvatars(targetKey, checkedAt, items) {
    const hydrated = {};
    for (const item of items.slice(0, 40)) {
        if (!item || !item.userId || !item.url) continue;
        try {
            const url = new URL(item.url);
            if (!/(^|\.)cdninstagram\.com$|(^|\.)fbcdn\.net$/.test(url.hostname)) continue;
            const response = await fetch(url.href, { cache: 'force-cache', credentials: 'omit' });
            if (!response.ok) continue;
            const blob = await response.blob();
            if (!blob.size || blob.size > 512 * 1024) continue;
            const dataUrl = await new Promise((resolve) => {
                const reader = new FileReader();
                reader.onloadend = () => resolve(typeof reader.result === 'string' ? reader.result : '');
                reader.onerror = () => resolve('');
                reader.readAsDataURL(blob);
            });
            if (dataUrl) hydrated[item.userId] = dataUrl;
        } catch (_) {}
    }
    if (Object.keys(hydrated).length) sendToNative({ action: 'followAvatarsHydrated', targetKey, checkedAt, avatars: hydrated });
}

