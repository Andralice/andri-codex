// A small DOM reconciler around markdown-it; no UI framework or executable message HTML.
export function installReader({md, esc, sanitize, themes}) {
  const root = document.getElementById('markdown');
  const host = (type, value) => window.MarkdownHost?.post(JSON.stringify({type, value}));
  const slug = text => text.toLowerCase().trim().replace(/[^\p{L}\p{N}\p{M}_\-\s]/gu, '').replace(/\s/g, '-');
  const imageExtension = /\.(?:png|jpe?g|gif|webp|bmp|svg|avif|heic|heif)(?:[?#]|$)/i;
  const allowed = {
    ALLOWED_TAGS: ['p','br','hr','strong','em','s','del','blockquote','ul','ol','li','h1','h2','h3','h4','h5','h6','a','img','pre','code','span','div','section','button','table','thead','tbody','tfoot','tr','th','td','details','summary','sup','sub','mark','dl','dt','dd','input','label'],
    ALLOWED_ATTR: ['href','src','alt','title','class','id','type','disabled','checked','start','align','colspan','rowspan','tabindex','aria-label','aria-pressed','data-action','data-math-source'],
    ALLOW_DATA_ATTR: false, ALLOW_UNKNOWN_PROTOCOLS: false,
    ALLOWED_URI_REGEXP: /^(?:(?:https?|file):|[^a-z]|[a-z+.\-]+(?:[^a-z+.\-:]|$))/i,
  };
  let options = {}, currentSource = '', configured = false, previousStreaming = false;
  let blocks = [], serial = 0, pendingChunks = [], transferPrefix = '', transferOptions = {};
  let katexPromise, mermaidPromise, mermaidQueue = Promise.resolve(), mathCssPromise;
  let toc, tocSignature = '', paletteSignature = '', themeRevision = 0;
  let nativeViewport, readingAnchor, sizeFrame = 0, previousHeight = -1;
  let paintNotified = false, bodyFontRequested = false, bodyFontReady = false;
  const pendingExtras = new Set();
  const diagnostics = {parsedCharacters:0, createdBlocks:0, reusedBlocks:0};
  const renderCache = new Map();

  function codeHtml(source, language = '') {
    return md.renderer.rules.fence([{content:source, info:language, meta:{closed:false}}], 0);
  }
  function safeRender(tokens, environment) {
    try {
      const html = md.renderer.render(tokens, md.options, environment);
      if (renderCache.has(html)) return renderCache.get(html);
      const safe = sanitize(html, allowed);
      if (renderCache.size >= 256) renderCache.delete(renderCache.keys().next().value);
      renderCache.set(html, safe);
      return safe;
    }
    catch (_) {
      return codeHtml(tokens.map(token => token.content || '').join('\n')) +
        '<span class="render-note">这一段暂时无法排版，已保留源码。</span>';
    }
  }
  function prepareTokens(tokens) {
    for (const token of tokens) {
      const children = token.children;
      if (!children) continue;
      for (let i = 0; i < children.length; i++) {
        if (children[i].type !== 'link_open') continue;
        const href = children[i].attrGet('href');
        if (!href || !imageExtension.test(href)) continue;
        let end = i + 1;
        while (end < children.length && children[end].type !== 'link_close') end++;
        if (end >= children.length || children.slice(i + 1, end).some(child => child.type === 'image')) continue;
        const image = new token.constructor('image', 'img', 0);
        image.attrs = [['src', href], ['alt', '图片预览']]; image.children = []; image.content = '图片预览';
        children.splice(end + 1, 0, image); i = end + 1;
      }
    }
  }
  function parseBlocks(source, offset = 0) {
    const environment = {streaming:options.streaming === true};
    diagnostics.parsedCharacters += source.length;
    const tokens = md.parse(source, environment);
    prepareTokens(tokens);
    const offsets = [0];
    for (let i = 0; i < source.length; i++) if (source[i] === '\n') offsets.push(i + 1);
    const result = [];
    let group = [], depth = 0;
    for (const token of tokens) {
      group.push(token); depth += token.nesting;
      if (depth !== 0) continue;
      const map = group.find(item => item.map)?.map;
      result.push({html:safeRender(group, environment), offset:offset + (offsets[map?.[0]] || 0)});
      group = [];
    }
    if (group.length) result.push({html:safeRender(group, environment), offset});
    return result;
  }
  function configure(next) {
    options = next;
    const theme = themes[options.theme === 'dark' ? 'dark' : 'light'];
    const signature = JSON.stringify([theme, options.colors]);
    const themeChanged = signature !== paletteSignature;
    if (themeChanged) {
      paletteSignature = signature; themeRevision++;
      for (const [name, fallback] of Object.entries(theme)) {
        const supplied = options.colors?.[name];
        root.ownerDocument.documentElement.style.setProperty('--' + name,
          /^#[0-9a-f]{6}$/i.test(supplied || '') ? supplied : fallback);
      }
      document.documentElement.style.colorScheme = options.theme === 'dark' ? 'dark' : 'light';
    }
    const style = document.documentElement.style;
    style.setProperty('--text-size', `${options.fontSize || 16}px`);
    style.setProperty('--font-scale', options.fontScale || (options.fontSize || 16) / 16);
    style.setProperty('--line-height', options.lineSpacing || 1.65);
    document.body.classList.toggle('no-selection', options.selectable === false);
    return themeChanged;
  }
  function prepareBlock(block, reusableImages = new Map()) {
    const node = block.node;
    node.querySelectorAll('input').forEach(input => { input.type = 'checkbox'; input.disabled = true; });
    node.querySelectorAll('table').forEach(table => {
      const scroll = document.createElement('div'); scroll.className = 'table-scroll'; scroll.tabIndex = 0;
      scroll.setAttribute('role', 'region'); scroll.setAttribute('aria-label', '表格，可横向滚动');
      table.before(scroll); scroll.append(table);
      // Explicit columns keep widths unchanged while horizontally scrolling and pinning column one.
      const count = Math.max(...[...table.rows].map(row => row.cells.length), 1);
      table.style.width = `${count * 160}px`;
    });
    node.querySelectorAll('a').forEach(link => { link.removeAttribute('target'); link.rel = 'noreferrer'; });
    node.querySelectorAll('img').forEach(img => {
      const original = img.getAttribute('src') || '';
      // A streaming delta may replace a paragraph containing both an image and prose.
      // Move its existing media frame instead of restarting the image request/placeholder.
      // Only frames from removed blocks enter this pool; stable blocks keep their own nodes.
      const reused = reusableImages.get(original)?.shift();
      if (reused) {
        const retainedImage = reused.querySelector('img');
        retainedImage.alt = img.alt;
        reused.setAttribute('aria-label', img.alt || '图片');
        img.replaceWith(reused);
        if (!reused.closest('a')) {
          const link = document.createElement('a'); link.href = original;
          link.setAttribute('aria-label', retainedImage.alt ? '放大图片：' + retainedImage.alt : '放大图片');
          reused.before(link); link.append(reused);
        }
        return;
      }
      img.removeAttribute('src'); img.removeAttribute('srcset'); img.removeAttribute('width'); img.removeAttribute('height');
      const frame = document.createElement('span'); frame.className = 'image-frame';
      frame.setAttribute('role', 'img'); frame.setAttribute('aria-label', img.alt || '图片');
      const placeholder = document.createElement('span'); placeholder.className = 'image-placeholder';
      placeholder.textContent = '图片加载中'; frame.append(placeholder);
      img.before(frame); frame.append(img);
      if (!img.closest('a')) {
        const link = document.createElement('a'); link.href = original;
        link.setAttribute('aria-label', img.alt ? '放大图片：' + img.alt : '放大图片');
        frame.before(link); link.append(frame);
      }
      img.dataset.original = original;
      const target = '/image?ref=' + encodeURIComponent(original);
      img.decoding = 'async'; img.loading = 'lazy';
      img.addEventListener('load', () => { frame.classList.add('image-loaded'); reportSize(); });
      img.addEventListener('error', () => {
        if (frame.querySelector('.image-retry')) return;
        placeholder.textContent = '';
        const button = document.createElement('button'); button.className = 'image-retry';
        button.type = 'button'; button.textContent = '图片暂时无法加载，点击重试';
        button.addEventListener('click', event => {
          event.preventDefault(); event.stopPropagation(); button.remove();
          placeholder.textContent = '图片加载中'; img.src = target + '&retry=' + Date.now();
        });
        frame.append(button);
      });
      img.src = target;
    });
    node.querySelectorAll('.math-inline,.math-block').forEach(math => {
      math._source = math.textContent; math._raw = math.getAttribute('data-math-source') || math._source;
      math.removeAttribute('data-math-source');
    });
    node.querySelectorAll('.diagram').forEach(diagram => { diagram._source = diagram.textContent; });
    if (node.querySelector('.math-inline,.math-block,.diagram')) pendingExtras.add(block);
  }
  function prepareHeadings() {
    const used = new Set(), headings = [...root.querySelectorAll('h1,h2,h3,h4,h5,h6')];
    for (const heading of headings) {
      const base = slug(heading.textContent) || 'section';
      let id = base, n = 1;
      while (used.has(id)) id = `${base}-${n++}`;
      heading.id = id; used.add(id);
    }
    const signature = JSON.stringify(headings.map(heading => [heading.id, heading.textContent, heading.tagName]));
    if (signature === tocSignature) return;
    tocSignature = signature;
    if (headings.length < 3) { toc?.remove(); toc = null; return; }
    if (!toc) {
      toc = document.createElement('details'); toc.className = 'toc';
      const title = document.createElement('summary'); title.textContent = '目录'; toc.append(title);
      root.prepend(toc);
    }
    const nav = document.createElement('nav'); nav.setAttribute('aria-label', '文档目录');
    for (const heading of headings) {
      const link = document.createElement('a'); link.href = '#' + encodeURIComponent(heading.id);
      link.textContent = heading.textContent;
      link.style.paddingInlineStart = `${(Number(heading.tagName[1]) - 1) * 16}px`;
      nav.append(link);
    }
    toc.querySelector('nav')?.remove(); toc.append(nav);
  }
  function captureAnchor() {
    if (!blocks.length) return null;
    const top = nativeViewport?.top || 0;
    let lo = 0, hi = blocks.length - 1;
    while (lo < hi) {
      const mid = (lo + hi) >> 1;
      if (blocks[mid].node.getBoundingClientRect().bottom <= top) lo = mid + 1;
      else hi = mid;
    }
    const node = blocks[lo].node;
    return {node, y:node.getBoundingClientRect().top};
  }
  function restoreAnchor(anchor) {
    if (!anchor?.node.isConnected) { readingAnchor = captureAnchor(); return; }
    const delta = anchor.node.getBoundingClientRect().top - anchor.y;
    if (Math.abs(delta) > .5) {
      if (nativeViewport && !nativeViewport.scrollable) {
        host('layout', delta);
      } else window.scrollBy(0, delta);
    }
    readingAnchor = captureAnchor();
  }
  function update(payload) {
    const source = String(payload.source ?? ''), previousSource = currentSource;
    const previousOptions = JSON.stringify(options);
    const nextOptions = payload.options || {};
    if (configured && source === currentSource && previousOptions === JSON.stringify(nextOptions)) return;
    const anchor = captureAnchor(), streamingChanged = previousStreaming !== (nextOptions.streaming === true);
    const themeChanged = configure(nextOptions);
    // Reference/footnote definitions can affect earlier blocks; reparse them while still reusing DOM.
    const references = /(^|\n) {0,3}\[[^\]]+\]:|\[\^/;
    let prefix = [];
    if (configured && source.startsWith(previousSource) && !streamingChanged &&
        !references.test(source) && blocks.length > 1) prefix = blocks.slice(0, -1);
    let candidates;
    if (configured && source === previousSource && !streamingChanged) candidates = blocks;
    else {
      const offset = prefix.length ? blocks[blocks.length - 1].offset : 0;
      try { candidates = [...prefix, ...parseBlocks(source.slice(offset), offset)]; }
      catch (_) { candidates = [{html:codeHtml(source) + '<span class="render-note">暂时显示原文。</span>', offset:0}]; }
    }
    const available = new Map();
    for (const block of blocks) {
      const queue = available.get(block.html) || {items:[],index:0}; queue.items.push(block); available.set(block.html, queue);
    }
    let cursor = toc ? toc.nextSibling : root.firstChild;
    const nextBlocks = [];
    const freshBlocks = [];
    for (const candidate of candidates) {
      const queue = available.get(candidate.html);
      let block = queue?.items[queue.index++];
      if (block) { block.offset = candidate.offset; diagnostics.reusedBlocks++; }
      else {
        const node = document.createElement('div'); node.className = 'markdown-block';
        node.dataset.block = String(++serial); node.innerHTML = candidate.html;
        block = {...candidate, node}; freshBlocks.push(block); diagnostics.createdBlocks++;
      }
      if (block.node !== cursor) root.insertBefore(block.node, cursor);
      cursor = block.node.nextSibling;
      nextBlocks.push(block);
    }
    const retained = new Set(nextBlocks);
    const reusableImages = new Map();
    for (const block of blocks) if (!retained.has(block)) {
      for (const frame of block.node.querySelectorAll('.image-frame')) {
        const original = frame.querySelector('img')?.dataset.original;
        if (!original) continue;
        const queue = reusableImages.get(original) || [];
        queue.push(frame); reusableImages.set(original, queue);
      }
    }
    for (const block of freshBlocks) prepareBlock(block, reusableImages);
    for (const block of blocks) if (!retained.has(block)) { pendingExtras.delete(block); block.node.remove(); }
    blocks = nextBlocks; currentSource = source; previousStreaming = options.streaming === true; configured = true;
    root.classList.toggle('long-document', blocks.length > 200);
    if (themeChanged) {
      for (const block of blocks) if (block.node.querySelector('.diagram')) {
        block.node.querySelectorAll('.diagram').forEach(diagram => {
          diagram._epoch = (diagram._epoch || 0) + 1; diagram._done = false;
        });
        pendingExtras.add(block);
      }
    }
    prepareHeadings();
    restoreAnchor(anchor); reportSize(); scheduleExtras();
  }
  function nearby(block) {
    const rect = block.node.getBoundingClientRect();
    const top = nativeViewport?.top || 0, bottom = nativeViewport?.bottom || window.innerHeight;
    return rect.bottom >= top - 700 && rect.top <= bottom + 700;
  }
  function mathCss() {
    mathCssPromise ||= new Promise((resolve, reject) => {
      const link = document.createElement('link'); link.rel = 'stylesheet'; link.href = '/asset/katex.min.css';
      link.onload = resolve; link.onerror = reject; document.head.append(link);
    }).catch(error => { mathCssPromise = null; throw error; });
    return mathCssPromise;
  }
  function note(node, text, className = 'render-note') {
    const hint = document.createElement('span'); hint.className = className; hint.textContent = text; node.append(hint);
  }
  async function renderMath(block) {
    const nodes = [...block.node.querySelectorAll('.math-inline,.math-block')].filter(node => !node._done);
    if (!nodes.length) return;
    let katex;
    try {
      katexPromise ||= import('katex').then(module => module.default).catch(error => { katexPromise = null; throw error; });
      [katex] = await Promise.all([katexPromise, mathCss()]);
    } catch (_) { /* Every node below falls back independently if the bundle cannot load. */ }
    for (const node of nodes) {
      if (!node.isConnected) continue;
      const anchor = captureAnchor(), source = node._source;
      try {
        if (!katex) throw Error('Library unavailable');
        katex.render(source, node, {displayMode:node.classList.contains('math-block'), throwOnError:true,
          strict:'ignore', trust:false, output:'htmlAndMathml', maxExpand:1000, maxSize:20});
      } catch (_) {
        node.classList.add('math-error');
        if (node.classList.contains('math-block')) node.innerHTML = codeHtml(node._raw, 'latex');
        else { node.replaceChildren(); const code = document.createElement('code'); code.textContent = node._raw; node.append(code); }
        note(node, '公式暂时无法解析，已保留源码。');
      }
      node._done = true; restoreAnchor(anchor); reportSize();
    }
  }
  function mermaidTheme() {
    const palette = getComputedStyle(document.documentElement), color = name => palette.getPropertyValue('--' + name).trim();
    return {startOnLoad:false, securityLevel:'strict', theme:'base', htmlLabels:false, darkMode:options.theme === 'dark',
      maxTextSize:50000, suppressErrorRendering:true, flowchart:{htmlLabels:false},
      themeVariables:{darkMode:options.theme === 'dark', fontFamily:'Andri, system-ui, sans-serif', fontSize:'14px',
        background:color('page'), textColor:color('text'), primaryColor:color('surface'),
        primaryTextColor:color('text'), primaryBorderColor:color('rule'), lineColor:color('secondary'),
        secondaryColor:color('bubble'), secondaryTextColor:color('text'), secondaryBorderColor:color('rule'),
        tertiaryColor:color('stripe'), tertiaryTextColor:color('text'), tertiaryBorderColor:color('rule'),
        mainBkg:color('surface'), nodeBorder:color('rule'), clusterBkg:color('bubble'), clusterBorder:color('rule'),
        titleColor:color('text'), edgeLabelBackground:color('page'), noteBkgColor:color('bubble'),
        noteTextColor:color('text'), noteBorderColor:color('rule'), actorTextColor:color('text'),
        actorBkg:color('surface'), actorBorder:color('rule'), signalColor:color('secondary'),
        signalTextColor:color('text'), pieStrokeColor:color('rule'), pieOuterStrokeColor:color('rule')}};
  }
  function renderDiagrams(block) {
    for (const diagram of block.node.querySelectorAll('.diagram')) {
      if (diagram._done || diagram._queued) continue;
      diagram._queued = true;
      const epoch = diagram._epoch || 0, theme = themeRevision;
      mermaidQueue = mermaidQueue.catch(() => {}).then(async () => {
        try {
          if (!diagram.isConnected || theme !== themeRevision || epoch !== (diagram._epoch || 0)) return;
          mermaidPromise ||= import('mermaid').then(module => module.default).catch(error => { mermaidPromise = null; throw error; });
          const mermaid = await mermaidPromise;
          await document.fonts?.ready;
          mermaid.initialize(mermaidTheme());
          const result = await mermaid.render('andri-diagram-' + (++serial), diagram._source);
          if (!diagram.isConnected || theme !== themeRevision || epoch !== (diagram._epoch || 0)) return;
          const anchor = captureAnchor();
          diagram.innerHTML = sanitize(result.svg, {USE_PROFILES:{svg:true,svgFilters:true},
            FORBID_TAGS:['foreignObject','a','image','use']});
          const svg = diagram.querySelector('svg'), width = svg?.viewBox?.baseVal?.width;
          if (width > 0 && width < 100_000) {
            // Mermaid emits width=100%; preserve readable labels and scroll wide diagrams instead.
            svg.style.width = width + 'px'; svg.style.maxWidth = 'none';
          }
          restoreAnchor(anchor); diagram._done = true;
        } catch (_) {
          if (!diagram.isConnected || theme !== themeRevision || epoch !== (diagram._epoch || 0)) return;
          const anchor = captureAnchor();
          diagram.innerHTML = codeHtml(diagram._source, 'mermaid');
          note(diagram, '图表暂时无法解析，已保留源码。', 'diagram-error');
          diagram._done = true; restoreAnchor(anchor);
        } finally {
          diagram._queued = false; reportSize();
          if (diagram.isConnected && !diagram._done) { pendingExtras.add(block); scheduleExtras(); }
        }
      });
    }
  }
  function scheduleExtras() {
    for (const block of pendingExtras) {
      if (!block.node.isConnected) { pendingExtras.delete(block); continue; }
      if (!nearby(block)) continue;
      pendingExtras.delete(block);
      renderMath(block); renderDiagrams(block);
    }
  }
  function reportSize() {
    // The empty shell is not message content. Reporting its 4px height collapses a restored
    // native row before the first content transfer and repeatedly throws off list anchors.
    if (!configured) return;
    if (sizeFrame) return;
    sizeFrame = requestAnimationFrame(() => {
      sizeFrame = 0;
      followStreamBottom();
      const height = Math.ceil(root.getBoundingClientRect().height);
      if (height !== previousHeight) { previousHeight = height; host('height', height); }
      // Do not expose a system-font frame and then swap it for the bundled chat font.
      // Native shows this document only after this signal and a committed WebView frame.
      if (!bodyFontRequested) {
        bodyFontRequested = true;
        Promise.resolve(document.fonts?.load(`${options.fontSize || 16}px Andri`))
          .catch(() => {})
          .then(() => { bodyFontReady = true; reportSize(); });
      }
      if (bodyFontReady && !paintNotified) { paintNotified = true; host('painted', true); }
    });
  }
  function followStreamBottom() {
    // Normal readers expand to content height; only the native list owns their scroll.
    // The browser may still have the previous (smaller) viewport during asynchronous resize.
    if (options.streaming && nativeViewport?.scrollable && nativeViewport.followBottom && root.scrollHeight > window.innerHeight + 4)
      window.scrollTo(0, root.scrollHeight);
    else if (nativeViewport && !nativeViewport.scrollable && window.scrollY !== 0)
      window.scrollTo(0, 0);
  }
  document.addEventListener('click', event => {
    const action = event.target.closest('[data-action]');
    if (action && event.isTrusted) {
      const block = action.closest('.code-block'); if (!block) return;
      if (action.dataset.action === 'copy') {
        host('copy', block.querySelector('code').textContent); action.textContent = '已复制';
        setTimeout(() => { if (action.isConnected) action.textContent = '复制'; }, 1500);
      } else if (action.dataset.action === 'wrap') {
        const anchor = captureAnchor(), wrapped = block.classList.toggle('wrap-code');
        action.setAttribute('aria-pressed', String(wrapped)); restoreAnchor(anchor); reportSize();
      }
      event.preventDefault(); return;
    }
    const link = event.target.closest('a');
    if (!link) return;
    event.preventDefault(); if (!event.isTrusted) return;
    const href = link.getAttribute('href') || '';
    if (href.startsWith('#')) {
      let id; try { id = decodeURIComponent(href.slice(1)); } catch (_) { return; }
      const target = document.getElementById(id);
      if (target) {
        target.scrollIntoView({block:'start'});
        host('anchor', target.getBoundingClientRect().top + window.scrollY);
        scheduleExtras();
      }
      return;
    }
    host('link', href);
  });
  document.addEventListener('touchstart', event => {
    const target = event.target.closest('.table-scroll,pre,.diagram,.math-block');
    if (target && target.scrollWidth > target.clientWidth) host('horizontal', true);
  }, {passive:true});
  for (const type of ['touchend','touchcancel']) document.addEventListener(type, () => host('horizontal', false), {passive:true});
  document.addEventListener('toggle', () => { reportSize(); scheduleExtras(); }, true);
  window.addEventListener('scroll', () => { readingAnchor = captureAnchor(); scheduleExtras(); }, {passive:true});
  window.addEventListener('resize', () => { reportSize(); scheduleExtras(); });
  new ResizeObserver(() => { restoreAnchor(readingAnchor); reportSize(); scheduleExtras(); }).observe(root);
  document.fonts?.ready.then(reportSize);
  configure({});
  window.AndriMarkdown = {
    update, diagnostics,
    begin: (config, prefix = 0) => { transferOptions = config; transferPrefix = currentSource.slice(0, prefix); pendingChunks = []; },
    append: chunk => pendingChunks.push(chunk),
    finish: () => { const source = transferPrefix + pendingChunks.join(''); pendingChunks = []; update({source,options:transferOptions}); },
    setViewport: (top, bottom, followBottom = false, scrollable = false) => {
      nativeViewport = {top,bottom,followBottom,scrollable}; followStreamBottom(); readingAnchor = captureAnchor(); scheduleExtras();
    },
  };
  host('ready', true);
}
