/**
 * FocusGram DM Drop Bridge (MAIN WORLD web_accessible_resource)
 *
 * Loaded via browser.runtime.getURL('dm_drop_bridge.js') rather than an inline
 * <script> tag because instagram.com's strict CSP blocks inline scripts in Firefox.
 * Handles #fg-dm-hidden-file-input selections and injects them into Instagram Web's
 * React DM dropzone via React prop callbacks first, with DOM DragEvent & input fallbacks.
 */
(function () {
    'use strict';

    const _rawConsole = window.console;
    const debugWarn = function () {
        if (window.__FG_DEBUG__ === true && _rawConsole && _rawConsole.warn) {
            _rawConsole.warn.apply(_rawConsole, arguments);
        }
    };

    if (window.__fgDmDropBridgeInstalled) return;
    window.__fgDmDropBridgeInstalled = true;

    try {
        if (document.documentElement) {
            document.documentElement.dataset.fgDropBridgeReady = '1';
        }
        debugWarn('[FocusGram DM] dm_drop_bridge.js active in MAIN WORLD on ' + window.location.pathname);
    } catch (_) {}

    // Mirror History API pushState/replaceState and DM history.back in MAIN WORLD (CSP-safe)
    // because inline <script> wrappers in setupGhostModeInterceptors are blocked by instagram.com CSP.
    try {
        const origPushState = window.history.pushState;
        if (typeof origPushState === 'function') {
            window.history.pushState = function () {
                const res = origPushState.apply(this, arguments);
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                } catch (_) {}
                return res;
            };
        }
        const origReplaceState = window.history.replaceState;
        if (typeof origReplaceState === 'function') {
            window.history.replaceState = function () {
                const res = origReplaceState.apply(this, arguments);
                try {
                    window.dispatchEvent(new CustomEvent('focusgram:urlchange', { detail: window.location.href }));
                } catch (_) {}
                return res;
            };
        }
        const origBack = window.history.back;
        window.history.back = function () {
            const p = (window.location.pathname || '').toLowerCase();
            if (p.startsWith('/direct/t/') || p.startsWith('/direct/threads/') || (p.startsWith('/direct/') && !p.startsWith('/direct/inbox'))) {
                window.location.assign('https://www.instagram.com/direct/inbox/');
                return;
            }
            if (p === '/direct' || p === '/direct/' || p.startsWith('/direct/inbox')) {
                window.location.assign('https://www.instagram.com/');
                return;
            }
            return origBack.apply(this, arguments);
        };
        const origGo = window.history.go;
        window.history.go = function (delta) {
            if (typeof delta === 'number' && delta < 0) {
                const p = (window.location.pathname || '').toLowerCase();
                if (p.startsWith('/direct/t/') || p.startsWith('/direct/threads/') || (p.startsWith('/direct/') && !p.startsWith('/direct/inbox'))) {
                    window.location.assign('https://www.instagram.com/direct/inbox/');
                    return;
                }
                if (p === '/direct' || p === '/direct/' || p.startsWith('/direct/inbox')) {
                    window.location.assign('https://www.instagram.com/');
                    return;
                }
            }
            return origGo.apply(this, arguments);
        };
    } catch (_) {}

    function getDomDepth(el) {
        let depth = 0;
        let cur = el;
        while (cur && cur.parentElement) {
            depth++;
            cur = cur.parentElement;
        }
        return depth;
    }

    function isEditableOrHiddenOverlay(el) {
        if (!el || !el.closest) return true;
        if (el.isContentEditable || el.tagName === 'TEXTAREA' || el.tagName === 'INPUT') return true;
        if (el.getAttribute('role') === 'textbox') return true;
        if (el.closest('[role="textbox"], [contenteditable="true"]')) return true;
        return false;
    }

    function findHandlersOnPropsObj(props) {
        if (!props || typeof props !== 'object') return null;
        if (
            typeof props.onDrop === 'function' ||
            typeof props.onDragEnter === 'function' ||
            typeof props.onDragOver === 'function'
        ) {
            return {
                props: props,
                hasOnDrop: typeof props.onDrop === 'function'
            };
        }
        return null;
    }

    function extractReactDropInfo(el) {
        try {
            const keys = Object.keys(el);
            let propsMatch = null;
            let fiberEl = null;
            for (let i = 0; i < keys.length; i++) {
                const key = keys[i];
                if (!propsMatch && key.startsWith('__reactProps$')) {
                    const hit = findHandlersOnPropsObj(el[key]);
                    if (hit) propsMatch = hit;
                } else if (!fiberEl && key.startsWith('__reactFiber$')) {
                    fiberEl = el[key];
                }
            }
            if (propsMatch) {
                return {
                    el: el,
                    props: propsMatch.props,
                    hasOnDrop: propsMatch.hasOnDrop,
                    depth: getDomDepth(el)
                };
            }
            // Fallback: check own fiber & up to 4 ancestor fibers sharing this host node
            let fiber = fiberEl;
            for (let step = 0; fiber && step < 4; step++) {
                const hit = findHandlersOnPropsObj(fiber.memoizedProps);
                if (hit) {
                    return {
                        el: el,
                        props: hit.props,
                        hasOnDrop: hit.hasOnDrop,
                        depth: getDomDepth(el)
                    };
                }
                fiber = fiber.return;
            }
        } catch (_) {}
        return null;
    }

    function findReactDropCandidates() {
        const matches = [];
        const seenEl = new Set();
        const seenProps = new Set();
        // Scan all layout containers across the page (not only <main> / legacy #react-root).
        const scanList = document.querySelectorAll('div, section, main');
        for (let i = 0; i < scanList.length; i++) {
            const el = scanList[i];
            if (!el || seenEl.has(el) || isEditableOrHiddenOverlay(el)) continue;
            const info = extractReactDropInfo(el);
            if (info && !seenProps.has(info.props)) {
                seenEl.add(el);
                seenProps.add(info.props);
                matches.push(info);
            }
        }
        matches.sort(function (a, b) {
            if (a.hasOnDrop !== b.hasOnDrop) return a.hasOnDrop ? -1 : 1;
            return b.depth - a.depth;
        });
        return matches;
    }

    function buildCenterCoords(targetEl) {
        let cx = Math.round(window.innerWidth / 2);
        let cy = Math.round(window.innerHeight / 2);
        try {
            if (targetEl && targetEl.getBoundingClientRect) {
                const r = targetEl.getBoundingClientRect();
                if (r.width > 0 && r.height > 0) {
                    cx = Math.round(r.left + r.width / 2);
                    cy = Math.round(r.top + r.height / 2);
                }
            }
        } catch (_) {}
        return { x: cx, y: cy };
    }

    function buildSpecDataTransfer(dt, fileArray) {
        // Real native FileList from DataTransfer works for Array.from / indexing;
        // provide plain types + items so Firefox DragEvent Protected Mode never zeroes files.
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

    function makeDragEvent(type, dt, targetEl) {
        const coords = buildCenterCoords(targetEl);
        let evt;
        try {
            evt = new DragEvent(type, {
                bubbles: true,
                cancelable: true,
                composed: true,
                view: window,
                clientX: coords.x,
                clientY: coords.y,
                dataTransfer: dt
            });
        } catch (_) {
            evt = document.createEvent('Event');
            evt.initEvent(type, true, true);
        }
        try {
            if (!evt.dataTransfer || !evt.dataTransfer.files || evt.dataTransfer.files.length === 0) {
                Object.defineProperty(evt, 'dataTransfer', { value: dt, configurable: true });
            }
        } catch (_) {}
        return evt;
    }

    function makeSyntheticReactDragEvent(type, specDt, nativeDt, currentTarget, targetEl) {
        const resolvedTarget = targetEl || currentTarget;
        const nativeEvt = makeDragEvent(type, nativeDt, resolvedTarget);
        let defaultPrevented = false;
        let propagationStopped = false;
        const coords = buildCenterCoords(resolvedTarget);
        return {
            type: type,
            bubbles: true,
            cancelable: true,
            defaultPrevented: false,
            eventPhase: 3,
            timeStamp: Date.now(),
            clientX: coords.x,
            clientY: coords.y,
            screenX: coords.x,
            screenY: coords.y,
            pageX: coords.x,
            pageY: coords.y,
            movementX: 0,
            movementY: 0,
            altKey: false,
            ctrlKey: false,
            metaKey: false,
            shiftKey: false,
            button: 0,
            buttons: 0,
            detail: 0,
            view: window,
            relatedTarget: null,
            target: resolvedTarget,
            currentTarget: currentTarget,
            nativeEvent: nativeEvt,
            dataTransfer: specDt,
            getModifierState: function () { return false; },
            isDefaultPrevented: function () { return defaultPrevented; },
            isPropagationStopped: function () { return propagationStopped; },
            preventDefault: function () {
                defaultPrevented = true;
                this.defaultPrevented = true;
                try { nativeEvt.preventDefault(); } catch (_) {}
            },
            stopPropagation: function () {
                propagationStopped = true;
                try { nativeEvt.stopPropagation(); } catch (_) {}
            },
            persist: function () {}
        };
    }

    function tryDirectReactDrop(candidates, specDt, nativeDt, fallbackTarget, onDone) {
        let onDropCount = 0;
        for (let i = 0; i < candidates.length; i++) {
            if (candidates[i].hasOnDrop) onDropCount++;
        }
        debugWarn('[FocusGram DM] React drop scan: total=' + candidates.length + ', withOnDrop=' + onDropCount);

        // Nudge any enter/over-only wrappers first so dynamic drop overlays mount if needed.
        for (let i = 0; i < Math.min(candidates.length, 4); i++) {
            const c = candidates[i];
            if (!c.hasOnDrop && typeof c.props.onDragEnter === 'function') {
                try {
                    c.props.onDragEnter(makeSyntheticReactDragEvent('dragenter', specDt, nativeDt, c.el, c.el));
                } catch (_) {}
            }
        }

        const primary = candidates.find(function (c) { return c.hasOnDrop; });
        if (!primary) {
            onDone(false);
            return;
        }

        try {
            if (typeof primary.props.onDragEnter === 'function') {
                primary.props.onDragEnter(makeSyntheticReactDragEvent('dragenter', specDt, nativeDt, primary.el, primary.el));
            }
            if (typeof primary.props.onDragOver === 'function') {
                primary.props.onDragOver(makeSyntheticReactDragEvent('dragover', specDt, nativeDt, primary.el, primary.el));
            }
        } catch (errPre) {
            debugWarn('[FocusGram DM] React onDragEnter/Over threw:', errPre && errPre.message);
        }

        setTimeout(function () {
            let invoked = false;
            const refreshed = findReactDropCandidates().filter(function (c) { return c.hasOnDrop; });
            const toTry = refreshed.length > 0 ? refreshed : candidates.filter(function (c) { return c.hasOnDrop; });
            for (let i = 0; i < Math.min(toTry.length, 3); i++) {
                const candidate = toTry[i];
                try {
                    if (typeof candidate.props.onDragOver === 'function') {
                        candidate.props.onDragOver(makeSyntheticReactDragEvent('dragover', specDt, nativeDt, candidate.el, candidate.el));
                    }
                    const synDrop = makeSyntheticReactDragEvent('drop', specDt, nativeDt, candidate.el, candidate.el);
                    candidate.props.onDrop(synDrop);
                    debugWarn('[FocusGram DM] Invoked React onDrop #' + i + ' on <' + candidate.el.tagName + '> defaultPrevented=' + synDrop.isDefaultPrevented());
                    invoked = true;
                    try {
                        if (typeof candidate.props.onDragLeave === 'function') {
                            candidate.props.onDragLeave(makeSyntheticReactDragEvent('dragleave', specDt, nativeDt, candidate.el, candidate.el));
                        }
                    } catch (_) {}
                    break;
                } catch (errDrop) {
                    debugWarn('[FocusGram DM] React onDrop #' + i + ' threw:', errDrop && errDrop.message);
                }
            }
            onDone(invoked);
        }, 45);
    }

    function dispatchDomAndFallbackSequence(dt, candidates, fallbackTarget, fileArray) {
        const hitPointEl = (function () {
            try {
                return document.elementFromPoint(Math.round(window.innerWidth / 2), Math.round(window.innerHeight * 0.45));
            } catch (_) { return null; }
        })();
        const dropTarget = (candidates[0] && candidates[0].el) || hitPointEl || fallbackTarget || document.body;
        debugWarn('[FocusGram DM] Running DOM DragEvent fallback on <' + (dropTarget ? dropTarget.tagName : 'none') + '>');

        try {
            if (dropTarget) {
                dropTarget.dispatchEvent(makeDragEvent('dragenter', dt, dropTarget));
                dropTarget.dispatchEvent(makeDragEvent('dragover', dt, dropTarget));
            }
        } catch (_) {}

        setTimeout(function () {
            let handled = false;
            const targets = [dropTarget, fallbackTarget, document, window].filter(Boolean);
            for (let i = 0; i < targets.length && !handled; i++) {
                const t = targets[i];
                try {
                    t.dispatchEvent(makeDragEvent('dragenter', dt, dropTarget));
                    t.dispatchEvent(makeDragEvent('dragover', dt, dropTarget));
                    const dropEvt = makeDragEvent('drop', dt, dropTarget);
                    handled = !t.dispatchEvent(dropEvt) || dropEvt.defaultPrevented;
                    if (handled) {
                        debugWarn('[FocusGram DM] DOM DragEvent drop handled at level ' + i);
                    }
                } catch (errDom) {
                    debugWarn('[FocusGram DM] DOM DragEvent threw:', errDom && errDom.message);
                }
            }

            if (!handled) {
                try {
                    const textbox = document.querySelector('main [role="textbox"], [role="textbox"], main textarea');
                    if (textbox) {
                        const pasteEvt = new ClipboardEvent('paste', {
                            bubbles: true,
                            cancelable: true,
                            clipboardData: dt
                        });
                        handled = !textbox.dispatchEvent(pasteEvt) || pasteEvt.defaultPrevented;
                        debugWarn('[FocusGram DM] Clipboard paste dispatch handled=' + handled);
                    }
                } catch (errPaste) {
                    debugWarn('[FocusGram DM] Clipboard paste threw:', errPaste && errPaste.message);
                }
            }

            if (!handled) {
                try {
                    const igInput = document.querySelector('main input[type="file"]:not(#fg-dm-hidden-file-input), form input[type="file"]:not(#fg-dm-hidden-file-input), input[type="file"]:not(#fg-dm-hidden-file-input)');
                    if (igInput) {
                        const inputDt = new DataTransfer();
                        for (let i = 0; i < fileArray.length; i++) {
                            inputDt.items.add(fileArray[i]);
                        }
                        igInput.files = inputDt.files;
                        igInput.dispatchEvent(new Event('change', { bubbles: true }));
                        debugWarn('[FocusGram DM] Mirrored ' + fileArray.length + ' file(s) to composer input[type="file"]');
                    } else {
                        debugWarn('[FocusGram DM] No composer input[type="file"] found for final fallback.');
                    }
                } catch (errInput) {
                    debugWarn('[FocusGram DM] Composer input mirror threw:', errInput && errInput.message);
                }
            }
        }, 65);
    }

    window.__fgDispatchDmDropFiles = function (fileList) {
        if (!fileList || !fileList.length) return;
        const fileArray = Array.from(fileList);
        const dt = new DataTransfer();
        for (let i = 0; i < fileArray.length; i++) {
            try { dt.items.add(fileArray[i]); } catch (_) {}
        }
        const specDt = buildSpecDataTransfer(dt, fileArray);
        debugWarn('[FocusGram DM] Dispatching ' + fileArray.length + ' file(s): ' + fileArray.map(function (f) { return f.name + ' (' + (f.type || 'unknown') + ', ' + f.size + 'B)'; }).join(', '));

        const candidates = findReactDropCandidates();
        const fallbackTarget = document.querySelector('main [role="grid"], div[role="main"], main') || document.body;

        tryDirectReactDrop(candidates, specDt, dt, fallbackTarget, function (directInvoked) {
            if (!directInvoked) {
                dispatchDomAndFallbackSequence(dt, candidates, fallbackTarget, fileArray);
            }
        });
    };

    document.addEventListener('change', function (e) {
        const target = e.target;
        if (!target || target.id !== 'fg-dm-hidden-file-input') return;
        const files = target.files ? Array.from(target.files) : [];
        debugWarn('[FocusGram DM] #fg-dm-hidden-file-input change (dm_drop_bridge.js), files=' + files.length);
        target.dataset.fgHandledChange = '1';
        if (files.length > 0) {
            window.__fgDispatchDmDropFiles(files);
        }
        setTimeout(function () {
            try { target.value = ''; } catch (_) {}
            try { delete target.dataset.fgHandledChange; } catch (_) {}
        }, 250);
    }, true);
})();
