# Third-Party Licenses & Corpus Attribution

This project (**Antigravity Android ZH**) builds upon MIT-licensed Chinese localization dictionaries and portable dynamic translation rules from the open-source community project below.

## 1. Antigravity Chinese Localization (Windows / Desktop Community Corpus)

- **Repository**: https://github.com/antigravity-cn-community/Antigravity-Chinese-Localization
- **License**: MIT License
- **Synced Version**: `2.42.0`
- **Synced Commit**: `ba43abe3275b036cd9de41e9e698771e0e1da38a`
- **Files Consumed (MIT-licensed source files ONLY)**:
  - `LICENSE`
  - `package.json`
  - `src/dictionary.js` → transformed into `app/src/main/assets/dict/windows-base-zh-CN.json` and merged into `app/src/main/assets/dict/core-words.json`
  - `src/dom-translator.js` → portable regex rules extracted into `app/src/main/assets/dict/dynamic-rules.json`
- **Clean-room notice**: No proprietary application binaries, `extracted/` dumps, or `app.asar.ready` archives are downloaded, referenced, or bundled.

### Verbatim Upstream License

```text
MIT License

Copyright (c) 2026 aabbWei
Copyright (c) 2026 antigravity-cn-community contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 2. Original Android Localization Assets

The following assets and extensions were authored specifically for **Antigravity Android ZH** (`com.antigravity.zh`) targeting Google Antigravity for Android (`com.google.android.apps.antigravity`):

- `app/src/main/assets/dict/mobile-zh-CN.json` (832 Android-tailored entries & full-English UI overrides)
- Curated Android UI vocabulary expansion in `app/src/main/assets/dict/core-words.json` (698 total entries after excluding short/ambiguous keywords)
- Curated mobile & desktop parameterized rules in `app/src/main/assets/dict/dynamic-rules.json` (156 curated + 625 portable upstream rules = 781 total)
