# Offline Markdown reader

The application is Kotlin/Jetpack Compose. Chat messages use a stable, bundled WebView reader
from their first streamed character; the older native Markwon helper remains for compatibility.
No UI framework or runtime CDN is added. Existing markdown-it, highlight.js, DOMPurify, KaTeX
and Mermaid dependencies are reused. KaTeX (including CSS) and Mermaid import only on demand.

## Rendering contract

- CommonMark/GFM headings, inline formatting, links, quotes, nested lists and read-only tasks.
- Full-width, bounded-height image frames reserve space while loading and retry on failure.
  Clicks return to native link/preview handling; workspace/cache/image limits remain enforced.
- Tables retain explicit column widths, horizontally scroll and pin the first column. Cells
  preserve inline formatting and links. Fine horizontal rules and subdued alternating rows.
- Code stays literal, defaults to horizontal scrolling and offers language, wrap and copy controls.
  Highlighting is bounded for large blocks. Font size is 13sp with an 8dp corner radius.
- Inline/block LaTeX and Mermaid are isolated per block. Failed parsing retains source plus a
  muted explanation. Open fences/math stay code until complete. Formula and diagram containers
  scroll horizontally; wide diagrams retain readable labels instead of shrinking to fit.
- Three or more headings generate a closed contents list. Unicode/duplicate anchors work.

`theme.json` owns all rendering colors for light and dark modes. Kotlin reads the same bundled
file and supplies local chat colors; CSS only references tokens. Chat follows system darkness
without changing other screens' theme. Body is 16sp, line height 1.65, paragraph gap 12dp;
heading sizes are 22/18/17sp. Font scaling is passed explicitly from Android.

## Streaming and large documents

Native updates are conflated to at most about 11 per second and transfer only the changed suffix
in surrogate-safe UTF-16 chunks. The renderer reparses the changing trailing block. Reference and
footnote definitions invalidate parsing as needed, while DOM reconciliation retains identical
blocks, table scroll positions, wrap controls and already-rendered diagrams.

Streaming emphasis completion uses markdown-it's unmatched delimiter records, preserving code
and escaped markers. It never changes the original message or code copy payload.

Visible block anchors are captured and restored across layout changes. A native clipped-viewport
bridge reports the reading range and requests correction in the Compose reverse list. Following
the bottom is explicit, including within the bounded viewport of very tall messages. Reading
history does not enable bottom-following. Long documents use browser block layout deferral;
expensive formula and diagram rendering is scheduled near the actual visible range.

The dedicated reader origin permits only bundled assets, an app font, and bounded rasterized
image responses. HTML is sanitized; raw scripts, frames, forms and networking are blocked.
Mermaid runs in strict mode and generated SVG is sanitized separately. Native callbacks use
current closures and instances are destroyed with their Compose/lifecycle owner.

## Build and verify

From the repository root:

```sh
mkdir -p codex/markdown-renderer
cp app/markdown/package.json app/markdown/package-lock.json codex/markdown-renderer/
npm ci --prefix codex/markdown-renderer
node app/markdown/build.mjs
node codex/checks/MarkdownReaderCheck.mjs
node codex/checks/MarkdownAcceptanceCheck.mjs
```

`CHROMIUM_PATH` selects Chromium when necessary. The generated Android assets include dependency
notices; Gradle does not require npm. Tests, fixtures, screenshots and logs live under `codex/`.
The detailed acceptance document and report are in `codex/markdown-renderer/acceptance/`.
Browser checks do not substitute for Android device checks of gestures, selection, dialogs and
Compose/WebView scroll coordination.
