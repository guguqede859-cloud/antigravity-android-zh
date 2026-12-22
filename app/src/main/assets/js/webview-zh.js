(function () {
  'use strict';

  var SKIP_TAGS = {
    SCRIPT: true,
    STYLE: true,
    CODE: true,
    PRE: true,
    INPUT: true,
    TEXTAREA: true,
    SVG: true,
    NOSCRIPT: true,
    KBD: true,
    SAMP: true,
    MATH: true,
    CANVAS: true
  };

  var LATIN_RE = /[A-Za-z]/;
  var PROTECTED_RE = /^(https?:\/\/|file:\/\/|data:|blob:|mailto:|\/[^\s]*$|[a-zA-Z]:\\)/i;
  var CODE_HINT_RE = /(\bfunction\s*\(|\bconst\s+\w+\s*=|\blet\s+\w+\s*=|\bimport\s+.*from\s+|=>\s*\{)/;

  var exactMap = Object.create(null);
  var lowerMap = Object.create(null);
  var observer = null;
  var isMutating = false;
  var scanTimer = null;
  var pendingNodes = [];

  function mergeDict(dict) {
    if (!dict || typeof dict !== 'object') return;
    var keys = Object.keys(dict);
    for (var i = 0; i < keys.length; i++) {
      var k = keys[i];
      var v = dict[k];
      if (typeof k === 'string' && typeof v === 'string' && k.length > 0 && v.length > 0) {
        exactMap[k] = v;
        if (k.length <= 64) {
          lowerMap[k.toLowerCase()] = v;
        }
      }
    }
  }

  function isSkippedElement(el) {
    var cur = el;
    while (cur && cur.nodeType === 1) {
      var tag = cur.nodeName ? cur.nodeName.toUpperCase() : '';
      if (SKIP_TAGS[tag]) return true;
      if (cur.isContentEditable) return true;
      cur = cur.parentNode;
    }
    return false;
  }

  function lookupTranslation(trimmed) {
    if (!trimmed || trimmed.length > 320) return null;
    if (!LATIN_RE.test(trimmed)) return null;
    if (PROTECTED_RE.test(trimmed)) return null;
    if (CODE_HINT_RE.test(trimmed)) return null;

    if (exactMap[trimmed]) {
      return exactMap[trimmed];
    }
    if (trimmed.length <= 64) {
      var lower = trimmed.toLowerCase();
      if (lowerMap[lower]) {
        return lowerMap[lower];
      }
    }
    return null;
  }

  function translateTextNode(node) {
    if (!node || node.nodeType !== 3) return;
    var parent = node.parentNode;
    if (!parent || isSkippedElement(parent)) return;

    var raw = node.nodeValue;
    if (!raw || raw.length === 0) return;

    var trimmed = raw.trim();
    if (!trimmed) return;

    var translated = lookupTranslation(trimmed);
    if (!translated || translated === trimmed) return;

    var startIdx = raw.indexOf(trimmed);
    var prefix = startIdx > 0 ? raw.slice(0, startIdx) : '';
    var suffix = raw.slice(startIdx + trimmed.length);
    var nextVal = prefix + translated + suffix;
    if (nextVal !== raw) {
      isMutating = true;
      try {
        node.nodeValue = nextVal;
      } finally {
        isMutating = false;
      }
    }
  }

  function scanRoot(root) {
    if (!root) return;
    if (root.nodeType === 3) {
      translateTextNode(root);
      return;
    }
    if (root.nodeType !== 1 && root.nodeType !== 9 && root.nodeType !== 11) return;
    if (root.nodeType === 1 && isSkippedElement(root)) return;

    try {
      var walker = document.createTreeWalker(root, NodeFilter.SHOW_TEXT, null, false);
      var current;
      var processed = 0;
      while ((current = walker.nextNode()) && processed < 4000) {
        processed++;
        translateTextNode(current);
      }
    } catch (e) {
      // Ignore detached or restricted DOM subtrees.
    }
  }

  function scheduleFlush() {
    if (scanTimer !== null) return;
    scanTimer = setTimeout(function () {
      scanTimer = null;
      var batch = pendingNodes;
      pendingNodes = [];
      if (batch.length > 64) {
        scanRoot(document.body || document.documentElement);
        return;
      }
      for (var i = 0; i < batch.length; i++) {
        scanRoot(batch[i]);
      }
    }, 60);
  }

  function ensureObserver() {
    if (observer || typeof MutationObserver === 'undefined') return;
    var target = document.documentElement || document.body;
    if (!target) return;

    observer = new MutationObserver(function (mutations) {
      if (isMutating) return;
      for (var i = 0; i < mutations.length; i++) {
        var m = mutations[i];
        if (m.type === 'characterData' && m.target) {
          pendingNodes.push(m.target);
        } else if (m.type === 'childList' && m.addedNodes) {
          for (var j = 0; j < m.addedNodes.length; j++) {
            pendingNodes.push(m.addedNodes[j]);
          }
        }
      }
      if (pendingNodes.length > 0) {
        scheduleFlush();
      }
    });

    observer.observe(target, {
      childList: true,
      subtree: true,
      characterData: true
    });
  }

  window.__AG_ZH_INSTALL__ = function (baseDict, mobileDict, customDict) {
    exactMap = Object.create(null);
    lowerMap = Object.create(null);
    mergeDict(baseDict);
    mergeDict(mobileDict);
    mergeDict(customDict);
    scanRoot(document.body || document.documentElement);
    ensureObserver();
  };
})();
