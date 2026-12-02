// Browser regression checks for the exact offline assets bundled in Android.
// npm ci --prefix codex/markdown-renderer (copy app/markdown/package*.json there first)
import {createRequire} from 'node:module';
import {fileURLToPath} from 'node:url';
import fs from 'node:fs/promises';
import path from 'node:path';
import assert from 'node:assert/strict';
const repo = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const require = createRequire(path.join(repo, 'codex/markdown-renderer/package.json'));
const {chromium} = require('playwright');
const browser = await chromium.launch({headless: true, ...(process.env.CHROMIUM_PATH ? {executablePath: process.env.CHROMIUM_PATH} : {}), args:['--no-sandbox']});
const page = await browser.newPage({viewport:{width:360,height:780}, deviceScaleFactor:1});
const failures = [], requests = [], errors = [];
let holdImages = false, releaseImage;
const imageGate = new Promise(resolve => { releaseImage = resolve; });
page.on('pageerror', e => errors.push(e.message));
await page.addInitScript(() => { window.events = []; window.MarkdownHost = {post: payload => window.events.push(JSON.parse(payload))}; });
await page.route('**/*', async route => {
  const url = new URL(route.request().url()); requests.push(url.href);
  if (url.origin !== 'https://andri-markdown.invalid') { failures.push(url.href); await route.abort(); return; }
  if (url.pathname === '/reader') {
    await route.fulfill({contentType:'text/html', headers:{'Content-Security-Policy':"default-src 'none'; script-src https://andri-markdown.invalid; style-src 'unsafe-inline' https://andri-markdown.invalid; img-src https://andri-markdown.invalid data: blob:; font-src https://andri-markdown.invalid; connect-src 'none'; frame-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'"}, body:await fs.readFile(path.join(repo,'app/src/main/assets/markdown/index.html'))});
  } else if (url.pathname.startsWith('/asset/')) {
    const filename = path.join(repo,'app/src/main/assets/markdown',url.pathname.slice('/asset/'.length));
    const mime = filename.endsWith('.js')?'application/javascript':filename.endsWith('.css')?'text/css':'font/woff2';
    try { await route.fulfill({contentType:mime, body:await fs.readFile(filename)}); } catch (_) { await route.fulfill({status:404,body:''}); }
  } else if (url.pathname === '/font/body') {
    await route.fulfill({contentType:'font/ttf',body:await fs.readFile(path.join(repo,'app/src/main/res/font/chat_sans_regular.ttf'))});
  } else if (url.pathname === '/image') {
    if (holdImages) await imageGate;
    if ((url.searchParams.get('ref') || '').endsWith('acceptance-image.svg')) {
      await route.fulfill({contentType:'image/svg+xml',body:await fs.readFile(path.join(repo,'codex/markdown-renderer/acceptance/acceptance-image.svg'))});
    } else await route.fulfill({contentType:'image/png',body:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl6ikwAAAAASUVORK5CYII=','base64')});
  } else await route.fulfill({status:403,body:''});
});
await page.goto('https://andri-markdown.invalid/reader');
await page.waitForFunction(() => Boolean(window.AndriMarkdown));
async function render(source, options = {}) {
  await page.evaluate(({source,options}) => window.AndriMarkdown.update({source,options}), {source,options});
}
async function check(name, run) { await run(); console.log('PASS '+name); }
const folder = path.join(repo, 'codex/markdown-renderer/acceptance');
const mainSource = await fs.readFile(path.join(folder,'验收样本.md'),'utf8');
const meta = JSON.parse(await fs.readFile(path.join(repo,'codex/markdown-renderer/bundle-meta.json'),'utf8'));
const deferredEntries = Object.entries(meta.outputs).filter(([,v]) => /(?:katex\/dist\/katex\.mjs|mermaid\/dist\/mermaid\.core\.mjs)$/.test(v.entryPoint || ''))
  .map(([file]) => path.basename(file));
const loadedExtras = () => requests.filter(url => deferredEntries.some(file => url.endsWith('/' + file)));
const screenshots = process.env.MARKDOWN_SCREENSHOT_DIR || path.join(folder,'screenshots');
await fs.mkdir(screenshots,{recursive:true});
try {
  await check('lazy libraries and incomplete Mermaid do not load early', async () => {
    await render('# 普通标题\n\n普通正文', {streaming:true});
    assert.equal(loadedExtras().length,0);
    await render('```mermaid\nflowchart LR\n A[开始] --> B[结束]', {streaming:true});
    assert.equal(await page.locator('.diagram').count(),0);
    assert.equal(await page.locator('.code-block code').textContent(),'flowchart LR\n A[开始] --> B[结束]');
    assert.equal(loadedExtras().length,0);
    await render('```mermaid\nflowchart LR\n A[开始] --> B[结束]\n```', {streaming:true});
    await page.waitForSelector('.diagram svg');
    assert.ok(loadedExtras().length);
  });
  await check('all required syntax, three-level nesting and read-only tasks', async () => {
    await render(mainSource);
    for (const selector of ['h1','h2','h3','strong','em','s','p code','a','blockquote','hr','ul ul ul','ol ol ol',
      '.task-list-item .task-list-item .task-list-item','input[disabled]','table td strong','table td em',
      'table td s','table td code','table td a','.code-toolbar','img','.toc']) {
      assert.ok(await page.locator(selector).count(),selector);
    }
    assert.equal(await page.locator('input:not([disabled])').count(),0);
    assert.equal(await page.locator('.toc[open]').count(),0);
    assert.ok((await page.locator('#markdown').textContent()).includes('ACCEPTANCE_END'));
  });
  await check('specified typography, spacing and code surfaces', async () => {
    const values = await page.evaluate(() => {
      const css = selector => getComputedStyle(document.querySelector(selector));
      return {body:css('body').fontSize,line:css('body').lineHeight,h1:css('h1').fontSize,
        h2:css('h2').fontSize,h3:css('h3').fontSize,p:css('p').marginBottom,
        indent:css('ul').paddingInlineStart,quote:css('blockquote').borderInlineStartWidth,
        quoteInset:css('blockquote').paddingInlineStart,pre:css('.code-block pre').fontSize,
        radius:css('.code-block').borderRadius,bg:css('.code-block').backgroundColor,
        inline:css('p code').backgroundColor};
    });
    assert.equal(values.body,'16px'); assert.equal(values.line,'26.4px');
    assert.equal(values.h1,'22px'); assert.equal(values.h2,'18px'); assert.equal(values.h3,'17px');
    assert.equal(values.p,'12px'); assert.equal(values.indent,'16px');
    assert.equal(values.quote,'3px'); assert.equal(values.quoteInset,'13px');
    assert.equal(values.pre,'13px'); assert.equal(values.radius,'8px'); assert.notEqual(values.bg,values.inline);
  });
  await check('first table column stays fixed and column widths do not change', async () => {
    const table = page.locator('.table-scroll');
    await table.scrollIntoViewIfNeeded();
    const before = await table.evaluate(el => ({x:el.querySelector('td').getBoundingClientRect().x,
      next:el.querySelector('td:nth-child(2)').getBoundingClientRect().x,
      widths:[...el.querySelectorAll('tbody tr:first-child td')].map(td=>td.getBoundingClientRect().width)}));
    await table.evaluate(el => { el.scrollLeft = 350; });
    const after = await table.evaluate(el => ({x:el.querySelector('td').getBoundingClientRect().x,
      next:el.querySelector('td:nth-child(2)').getBoundingClientRect().x,
      widths:[...el.querySelectorAll('tbody tr:first-child td')].map(td=>td.getBoundingClientRect().width)}));
    assert.ok(Math.abs(before.x-after.x)<1); assert.ok(after.next<before.next-300);
    assert.deepEqual(before.widths,after.widths);
    assert.ok(await table.locator('td').first().evaluate(el => getComputedStyle(el).backgroundColor !== 'rgba(0, 0, 0, 0)'));
    assert.equal(await table.locator('td').first().evaluate(el => getComputedStyle(el).borderLeftWidth),'0px');
  });
  await check('image placeholder reserves space and full-width preview stays bounded', async () => {
    holdImages = true;
    await render('![加载检查](codex/slow-unique.png)');
    await page.locator('.image-frame').scrollIntoViewIfNeeded();
    assert.ok(await page.locator('.image-placeholder').isVisible());
    const initial = await page.locator('.image-frame').boundingBox();
    assert.ok(initial.height<=320 && initial.width>=359);
    holdImages = false; releaseImage();
    await page.waitForSelector('.image-loaded');
    const loaded = await page.locator('.image-frame').boundingBox();
    assert.equal(initial.height,loaded.height);
    await page.getByRole('link',{name:'放大图片：加载检查'}).click();
    assert.equal(await page.evaluate(()=>window.events.filter(event=>event.type==='link').at(-1).value),'codex/slow-unique.png');
  });
  await check('unclosed math/code retain source, closing math renders, malformed blocks isolate errors', async () => {
    for (const file of ['未闭合代码.md','未闭合公式.md','未闭合mermaid.md']) {
      const source = await fs.readFile(path.join(folder,file),'utf8');
      await render(source,{streaming:true});
      assert.ok(await page.locator('.code-block code').count(),file);
      assert.equal(await page.locator('.diagram svg,.katex').count(),0,file);
    }
    await render('$$\n\\frac{1}{2}',{streaming:true});
    assert.ok((await page.locator('.code-block code').textContent()).startsWith('$$'));
    await render('$$\n\\frac{1}{2}\n$$',{streaming:true});
    await page.waitForSelector('.katex .mfrac');
    await render('$$\n\\frac{1}{\n$$\n\n后续正文\n\n```mermaid\nflowchart bad ->\n```\n\n正常公式 $x^2$');
    await page.waitForSelector('.math-error .render-note'); await page.waitForSelector('.diagram-error');
    assert.ok((await page.locator('.math-error code').textContent()).includes('\\frac{1}{'));
    assert.ok((await page.locator('#markdown').textContent()).includes('后续正文'));
    assert.ok(await page.locator('.katex').count());
  });
  await check('streaming emphasis completion excludes code literals', async () => {
    for (const [source,selector,expected] of [['**未完成粗体','strong','未完成粗体'],['*未完成斜体','em','未完成斜体']]) {
      await render(source,{streaming:true}); assert.equal(await page.locator(selector).textContent(),expected);
      await render(source+(selector==='strong'?'**':'*'),{streaming:true});
      assert.equal(await page.locator(selector).textContent(),expected);
    }
    await render('```text\n**not closed *literally\n```',{streaming:true});
    assert.equal(await page.locator('.code-block code').textContent(),'**not closed *literally\n');
    await render('行内 $\\frac{1}',{streaming:true});
    assert.ok((await page.locator('p code').textContent()).startsWith('$'));
    await render('**粗体里有 `*literal*` 和 *已闭合斜体*',{streaming:true});
    assert.equal(await page.locator('strong code').textContent(),'*literal*');
    assert.equal(await page.locator('strong em').textContent(),'已闭合斜体');
    await render('\\*转义标记 与 `**代码`',{streaming:true});
    assert.equal(await page.locator('strong,em').count(),0);
  });
  await check('stable blocks preserve DOM identity, code wrap and horizontal scroll during streaming', async () => {
    const prefix = '# 稳定标题\n\n```text\n'+'x'.repeat(2000)+'\n```\n\n| A | B | C | D |\n|---|---|---|---|\n| 1 | 2 | 3 | 4 |\n\n';
    await render(prefix+'尾部开始',{streaming:true});
    await page.getByRole('button',{name:'切换代码换行'}).click();
    await page.locator('.table-scroll').evaluate(el => { el.scrollLeft = 140; });
    await page.evaluate(() => {
      window.retainedHeading = document.querySelector('h1');
      window.retainedCode = document.querySelector('.code-block');
      window.retainedTable = document.querySelector('.table-scroll');
      window.initialParsed = window.AndriMarkdown.diagnostics.parsedCharacters;
    });
    for (let i=1;i<=24;i++) await render(prefix+'尾部开始'+ '更新内容'.repeat(i),{streaming:true});
    assert.ok(await page.evaluate(() => window.retainedHeading === document.querySelector('h1') &&
      window.retainedCode === document.querySelector('.code-block') && window.retainedTable === document.querySelector('.table-scroll')));
    assert.ok(await page.locator('.wrap-code').count());
    assert.equal(await page.locator('.table-scroll').evaluate(el=>el.scrollLeft),140);
    const parsed = await page.evaluate(()=>window.AndriMarkdown.diagnostics.parsedCharacters-window.initialParsed);
    assert.ok(parsed<prefix.length*2,'Stream reparsed stable prefix: '+parsed);
  });
  await check('late reference definitions update only affected blocks', async () => {
    await render('# 保留标题\n\n[稍后引用][ref]\n\n尾部',{streaming:true});
    await page.evaluate(()=>{ window.referenceHeading = document.querySelector('h1'); });
    await render('# 保留标题\n\n[稍后引用][ref]\n\n尾部\n\n[ref]: https://example.com/later',{streaming:true});
    assert.equal(await page.getByRole('link',{name:'稍后引用'}).getAttribute('href'),'https://example.com/later');
    assert.ok(await page.evaluate(()=>window.referenceHeading === document.querySelector('h1')));
  });
  await check('bridge delta transfer, final-state changes and theme-only updates', async () => {
    await page.evaluate(() => {
      window.AndriMarkdown.begin({streaming:true},0); window.AndriMarkdown.append('**流式内容'); window.AndriMarkdown.finish();
    });
    assert.equal(await page.locator('strong').textContent(),'流式内容');
    await page.evaluate(() => { window.AndriMarkdown.begin({streaming:false,theme:'dark'},6); window.AndriMarkdown.finish(); });
    assert.equal(await page.locator('strong').count(),0);
    assert.equal(await page.locator('html').evaluate(el=>getComputedStyle(el).colorScheme),'dark');
    await page.evaluate(() => { window.AndriMarkdown.begin({theme:'light'},0); window.AndriMarkdown.append('短文'); window.AndriMarkdown.finish(); });
    assert.equal(await page.locator('html').evaluate(el=>getComputedStyle(el).colorScheme),'light');
  });
  await check('reading anchor stays stable when blocks above it change', async () => {
    const tail = Array.from({length:100},(_,i)=>'段落 '+i+'\n\n').join('');
    await render('# 锚点\n\n前段\n\n'+tail);
    const anchor = page.getByText('段落 40',{exact:true}); await anchor.scrollIntoViewIfNeeded();
    const before = await anchor.boundingBox();
    await render('# 锚点\n\n前段\n\n'+ '新增内容，增加高度。\n\n'.repeat(8)+tail);
    await page.waitForTimeout(100);
    const after = await anchor.boundingBox();
    assert.ok(Math.abs(before.y-after.y)<2,`Anchor moved ${after.y-before.y}px`);
  });
  await check('long document uses block layout deferral and tail updates stay bounded', async () => {
    const source = '# 长文性能\n\n'+Array.from({length:1500},(_,i)=>'第 '+i+' 段：独立内容用于检查长文滚动。\n\n').join('');
    const start = Date.now(); await render(source,{streaming:true}); const initialMs = Date.now()-start;
    assert.ok(await page.locator('.long-document').count());
    assert.equal(await page.locator('.markdown-block').nth(500).evaluate(el=>getComputedStyle(el).contentVisibility),'auto');
    await page.locator('.markdown-block').nth(900).scrollIntoViewIfNeeded();
    const startUpdate = Date.now(); await render(source+'追加尾段',{streaming:true}); const updateMs = Date.now()-startUpdate;
    assert.ok((await page.locator('#markdown').textContent()).trimEnd().endsWith('追加尾段'));
    console.log('PERF '+JSON.stringify({blocks:1501,initialMs,updateMs}));
    assert.ok(updateMs<1500,'Tail update too slow: '+updateMs);
  });
  await check('native clipped viewport reports anchor correction and long streams follow only at bottom', async () => {
    const tail = Array.from({length:80},(_,i)=>'原生视口段落 '+i+'\n\n').join('');
    await page.setViewportSize({width:360,height:6000});
    await render('# 原生锚点\n\n'+tail);
    await page.evaluate(()=>{ window.scrollTo(0,0); window.AndriMarkdown.setViewport(900,1500,false); });
    const eventsBefore = await page.evaluate(()=>window.events.filter(event=>event.type==='layout').length);
    await render('# 原生锚点\n\n新插入段落\n\n'+tail);
    const corrections = await page.evaluate(()=>window.events.filter(event=>event.type==='layout'));
    assert.ok(corrections.length>eventsBefore && corrections.at(-1).value>0);
    await page.setViewportSize({width:360,height:640});
    await render(tail,{streaming:true});
    await page.evaluate(()=>window.AndriMarkdown.setViewport(0,640,true,true));
    await render(tail+'尾部新增\n\n'.repeat(8),{streaming:true});
    await page.waitForTimeout(100);
    assert.ok(await page.evaluate(()=>document.documentElement.scrollHeight-window.innerHeight-window.scrollY<4));
    await page.evaluate(()=>{ window.AndriMarkdown.setViewport(0,640,false,true); window.scrollTo(0,600); });
    const position = await page.evaluate(()=>window.scrollY);
    await render(tail+'尾部新增\n\n'.repeat(16),{streaming:true});
    assert.ok(Math.abs(await page.evaluate(()=>window.scrollY)-position)<2);
    await page.setViewportSize({width:360,height:780});
    await page.evaluate(()=>{ window.AndriMarkdown.setViewport(0,780,false); window.scrollTo(0,0); });
  });
  await check('light/dark previews, narrow width, larger fonts and no new external requests', async () => {
    for (const theme of ['light','dark']) {
      await render(mainSource,{theme});
      await page.evaluate(() => { document.documentElement.style.background = 'var(--page)'; });
      const diagram = page.locator('.diagram').first(); await diagram.scrollIntoViewIfNeeded();
      await page.waitForSelector('.diagram svg');
      assert.ok(await diagram.evaluate(el=>el.scrollWidth>el.clientWidth),'Wide diagram must scroll instead of shrinking labels');
      await page.locator('.math-block').first().scrollIntoViewIfNeeded();
      await page.waitForSelector('.math-block .katex');
      await page.evaluate(()=>window.scrollTo(0,0));
      await page.screenshot({path:path.join(screenshots,'markdown-'+theme+'-360.png'),fullPage:true});
      await page.screenshot({path:path.join(screenshots,'markdown-'+theme+'-first-screen.png')});
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=360));
    }
    await page.setViewportSize({width:320,height:780});
    await render(mainSource,{theme:'dark',fontSize:22,fontScale:1.375});
    assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=320));
    assert.ok(await page.locator('.code-toolbar').first().evaluate(el=>el.scrollWidth<=el.clientWidth));
    await render('# 只有一个标题'); assert.equal(await page.locator('.toc').count(),0);
    assert.deepEqual(failures,[]); assert.deepEqual(errors,[]);
  });
  console.log('All Markdown acceptance checks passed.');
} finally { await browser.close(); }
