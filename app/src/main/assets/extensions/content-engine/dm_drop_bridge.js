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
            typeof props.onDropCapture === 'function' ||
            typeof props.onDragEnter === 'function' ||
            typeof props.onDragOver === 'function'
        ) {
            return {
                props: props,
                hasOnDrop: typeof props.onDrop === 'function' || typeof props.onDropCapture === 'function'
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
            const inMainScope = !!(el.closest && el.closest('main, [role="main"], [role="grid"]'));
            if (propsMatch) {
                return {
                    el: el,
                    props: propsMatch.props,
                    hasOnDrop: propsMatch.hasOnDrop,
                    inMainScope: inMainScope,
                    depth: getDomDepth(el)
                };
            }
            // Meta's Comet components often nest several context/layout fibers above the host node.
            let fiber = fiberEl;
            for (let step = 0; fiber && step < 12; step++) {
                const hit = findHandlersOnPropsObj(fiber.memoizedProps);
                if (hit) {
                    return {
                        el: el,
                        props: hit.props,
                        hasOnDrop: hit.hasOnDrop,
                        inMainScope: inMainScope,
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
        const scanList = document.querySelectorAll('div, section, main, form, article, [role="presentation"], [role="region"], [role="main"]');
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
            if (a.inMainScope !== b.inMainScope) return a.inMainScope ? -1 : 1;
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
        itemsList.item = function (idx) { return itemsList[idx] || null; };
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

    function findDmTextbox() {
        const boxes = document.querySelectorAll('main [role="textbox"], main [contenteditable="true"], main textarea, [role="textbox"], [contenteditable="true"], textarea');
        for (let i = 0; i < boxes.length; i++) {
            const box = boxes[i];
            if (!box || box.closest('[role="dialog"], [aria-modal="true"]')) continue;
            const r = box.getBoundingClientRect();
            if (r.width >= 40 && r.height >= 12) return box;
        }
        return null;
    }

    function findDmComposerScope() {
        const box = findDmTextbox();
        if (!box) return null;
        let cur = box.parentElement;
        let best = null;
        for (let depth = 0; cur && depth < 10 && cur !== document.body && cur.tagName !== 'MAIN'; depth++) {
            const r = cur.getBoundingClientRect();
            if (r.width >= 180 && r.height >= 28 && r.height <= 320) {
                best = cur;
            }
            cur = cur.parentElement;
        }
        return best || box.parentElement;
    }

    function snapshotDmUi() {
        const main = document.querySelector('main, [role="main"]') || document.body;
        const composer = findDmComposerScope();
        const rows = main ? main.querySelectorAll('[role="row"], [role="listitem"]').length : 0;
        const indicators = main
            ? main.querySelectorAll('img, video, audio, [role="progressbar"], [aria-label*="Remove" i], [aria-label*="Send" i], [aria-label*="Cancel" i]').length
            : 0;
        const composerLen = composer ? composer.innerHTML.length : 0;
        return { rows: rows, indicators: indicators, composerLen: composerLen };
    }

    function hasDmUiChanged(before) {
        if (!before) return false;
        const after = snapshotDmUi();
        return after.rows !== before.rows ||
            after.indicators !== before.indicators ||
            Math.abs(after.composerLen - before.composerLen) > 20;
    }

    function tryDirectReactDrop(candidates, specDt, nativeDt, fallbackTarget, onDone) {
        let onDropCount = 0;
        for (let i = 0; i < candidates.length; i++) {
            if (candidates[i].hasOnDrop) onDropCount++;
        }
        debugWarn('[FocusGram DM] React drop scan: total=' + candidates.length + ', withOnDrop=' + onDropCount);

        // Nudge enter/over wrappers and DOM dragenter so dynamic drop overlays mount if needed.
        for (let i = 0; i < Math.min(candidates.length, 4); i++) {
            const c = candidates[i];
            if (!c.hasOnDrop && typeof c.props.onDragEnter === 'function') {
                try {
                    c.props.onDragEnter(makeSyntheticReactDragEvent('dragenter', specDt, nativeDt, c.el, c.el));
                } catch (_) {}
            }
        }
        try {
            if (fallbackTarget) {
                fallbackTarget.dispatchEvent(makeDragEvent('dragenter', nativeDt, fallbackTarget));
            }
            document.dispatchEvent(makeDragEvent('dragenter', nativeDt, fallbackTarget || document.body));
        } catch (_) {}

        const primary = candidates.find(function (c) { return c.hasOnDrop; });
        if (!primary) {
            onDone(false, false);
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
            let acceptedInMain = false;
            const refreshed = findReactDropCandidates().filter(function (c) { return c.hasOnDrop; });
            const toTry = refreshed.length > 0 ? refreshed : candidates.filter(function (c) { return c.hasOnDrop; });
            for (let i = 0; i < Math.min(toTry.length, 4); i++) {
                const candidate = toTry[i];
                try {
                    if (typeof candidate.props.onDragOver === 'function') {
                        candidate.props.onDragOver(makeSyntheticReactDragEvent('dragover', specDt, nativeDt, candidate.el, candidate.el));
                    }
                    const synDrop = makeSyntheticReactDragEvent('drop', specDt, nativeDt, candidate.el, candidate.el);
                    if (typeof candidate.props.onDropCapture === 'function') {
                        candidate.props.onDropCapture(synDrop);
                    }
                    if (typeof candidate.props.onDrop === 'function') {
                        candidate.props.onDrop(synDrop);
                    }
                    debugWarn('[FocusGram DM] Invoked React onDrop #' + i + ' on <' + candidate.el.tagName + '> defaultPrevented=' + synDrop.isDefaultPrevented());
                    invoked = true;
                    const accepted = synDrop.isDefaultPrevented();
                    try {
                        if (typeof candidate.props.onDragLeave === 'function') {
                            candidate.props.onDragLeave(makeSyntheticReactDragEvent('dragleave', specDt, nativeDt, candidate.el, candidate.el));
                        }
                    } catch (_) {}
                    if (accepted && candidate.inMainScope) {
                        acceptedInMain = true;
                        break;
                    }
                } catch (errDrop) {
                    debugWarn('[FocusGram DM] React onDrop #' + i + ' threw:', errDrop && errDrop.message);
                }
            }
            onDone(invoked, acceptedInMain);
        }, 90);
    }

    function findReactOnPasteTarget(textbox) {
        let cur = textbox;
        for (let depth = 0; cur && depth < 8; depth++, cur = cur.parentElement) {
            try {
                const keys = Object.keys(cur);
                let fiber = null;
                for (let k = 0; k < keys.length; k++) {
                    if (keys[k].startsWith('__reactProps$')) {
                        const p = cur[keys[k]];
                        if (p && typeof p.onPaste === 'function') return { el: cur, props: p };
                    } else if (!fiber && keys[k].startsWith('__reactFiber$')) {
                        fiber = cur[keys[k]];
                    }
                }
                for (let step = 0; fiber && step < 10; step++, fiber = fiber.return) {
                    if (fiber.memoizedProps && typeof fiber.memoizedProps.onPaste === 'function') {
                        return { el: cur, props: fiber.memoizedProps };
                    }
                }
            } catch (_) {}
        }
        return null;
    }

    function tryPasteOnDmTextbox(dt, specDt) {
        const textbox = findDmTextbox();
        if (!textbox) return false;
        let handled = false;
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
            handled = !textbox.dispatchEvent(pasteEvt) || pasteEvt.defaultPrevented;
        } catch (errPaste) {
            debugWarn('[FocusGram DM] DOM paste fallback threw:', errPaste && errPaste.message);
        }

        const reactPaste = findReactOnPasteTarget(textbox);
        if (reactPaste) {
            try {
                const synPaste = makeSyntheticReactDragEvent('paste', specDt, dt, reactPaste.el, textbox);
                synPaste.clipboardData = specDt;
                reactPaste.props.onPaste(synPaste);
                if (synPaste.isDefaultPrevented()) handled = true;
                debugWarn('[FocusGram DM] Invoked React onPaste on <' + reactPaste.el.tagName + '> defaultPrevented=' + synPaste.isDefaultPrevented());
            } catch (errReactPaste) {
                debugWarn('[FocusGram DM] React onPaste threw:', errReactPaste && errReactPaste.message);
            }
        }
        return handled;
    }

    function findInstagramComposerFileInput() {
        const composer = findDmComposerScope();
        if (composer) {
            const scoped = composer.querySelector('input[type="file"]:not(#fg-dm-hidden-file-input)');
            if (scoped) return scoped;
        }
        const candidates = document.querySelectorAll('main input[type="file"]:not(#fg-dm-hidden-file-input), form input[type="file"]:not(#fg-dm-hidden-file-input), input[type="file"]:not(#fg-dm-hidden-file-input)');
        for (let i = 0; i < candidates.length; i++) {
            const c = candidates[i];
            if (!c.closest('[role="dialog"]') && !c.closest('[data-pagelet*="story"]')) {
                return c;
            }
        }
        return null;
    }

    function findReactOnChangeHandler(inputEl) {
        try {
            const keys = Object.keys(inputEl);
            let fiber = null;
            for (let i = 0; i < keys.length; i++) {
                if (keys[i].startsWith('__reactProps$')) {
                    const p = inputEl[keys[i]];
                    if (p && typeof p.onChange === 'function') return p.onChange;
                } else if (!fiber && keys[i].startsWith('__reactFiber$')) {
                    fiber = inputEl[keys[i]];
                }
            }
            for (let step = 0; fiber && step < 8; step++, fiber = fiber.return) {
                if (fiber.memoizedProps && typeof fiber.memoizedProps.onChange === 'function') {
                    return fiber.memoizedProps.onChange;
                }
            }
        } catch (_) {}
        return null;
    }

    function tryInstagramComposerFileInput(dt, baseline) {
        const igInput = findInstagramComposerFileInput();
        if (!igInput || !dt || !dt.files || dt.files.length === 0) return false;
        const origAccept = igInput.getAttribute('accept');
        try {
            if (origAccept !== '*/*') {
                igInput.setAttribute('accept', '*/*');
            }
            // Prevent native_feel.js from cancelling our own fallback injection on igInput.
            igInput.dataset.fgBypassNativeIntercept = '1';
            igInput.files = dt.files;
            igInput.dispatchEvent(new Event('input', { bubbles: true }));
            const changeEvt = new Event('change', { bubbles: true });
            igInput.dispatchEvent(changeEvt);
            debugWarn('[FocusGram DM] Dispatched files to Instagram composer input[type="file"]');

            setTimeout(function () {
                if (!hasDmUiChanged(baseline)) {
                    const reactOnChange = findReactOnChangeHandler(igInput);
                    if (reactOnChange) {
                        try {
                            reactOnChange({
                                type: 'change',
                                bubbles: true,
                                cancelable: false,
                                defaultPrevented: false,
                                target: igInput,
                                currentTarget: igInput,
                                nativeEvent: changeEvt,
                                preventDefault: function () {},
                                stopPropagation: function () {},
                                persist: function () {},
                                isDefaultPrevented: function () { return false; },
                                isPropagationStopped: function () { return false; }
                            });
                            debugWarn('[FocusGram DM] Invoked React onChange directly on composer input[type="file"]');
                        } catch (errReactChange) {
                            debugWarn('[FocusGram DM] React onChange threw:', errReactChange && errReactChange.message);
                        }
                    }
                }
                setTimeout(function () {
                    try { delete igInput.dataset.fgBypassNativeIntercept; } catch (_) {}
                    try {
                        if (origAccept) igInput.setAttribute('accept', origAccept);
                        else igInput.removeAttribute('accept');
                    } catch (_) {}
                }, 250);
            }, 120);
            return true;
        } catch (errInput) {
            try { delete igInput.dataset.fgBypassNativeIntercept; } catch (_) {}
            debugWarn('[FocusGram DM] Instagram input[type="file"] fallback threw:', errInput && errInput.message);
            return false;
        }
    }

    function dispatchDomAndFallbackSequence(dt, candidates, fallbackTarget) {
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

            debugWarn('[FocusGram DM] Drag/drop fallback handled=' + handled);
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

        const baseline = snapshotDmUi();
        const candidates = findReactDropCandidates();
        const fallbackTarget = document.querySelector('main [role="grid"], div[role="main"], main') || document.body;

        tryDirectReactDrop(candidates, specDt, dt, fallbackTarget, function (directInvoked, acceptedInMain) {
            setTimeout(function () {
                if (hasDmUiChanged(baseline)) {
                    debugWarn('[FocusGram DM] React onDrop updated DM UI; skipping fallbacks.');
                    return;
                }
                debugWarn('[FocusGram DM] React onDrop did not update DM UI (invoked=' + directInvoked + ', acceptedInMain=' + acceptedInMain + '); trying paste.');
                tryPasteOnDmTextbox(dt, specDt);

                setTimeout(function () {
                    if (hasDmUiChanged(baseline)) {
                        debugWarn('[FocusGram DM] Paste updated DM UI; skipping remaining fallbacks.');
                        return;
                    }
                    debugWarn('[FocusGram DM] Paste did not update DM UI; trying Instagram composer input[type="file"].');
                    tryInstagramComposerFileInput(dt, baseline);

                    setTimeout(function () {
                        if (!hasDmUiChanged(baseline)) {
                            dispatchDomAndFallbackSequence(dt, candidates, fallbackTarget);
                        }
                    }, 280);
                }, 220);
            }, acceptedInMain ? 280 : 120);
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
        }, 1500);
    }, true);
})();
