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
let releaseBodyFont;
const bodyFontGate = new Promise(resolve => { releaseBodyFont = resolve; });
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
    await bodyFontGate;
    await route.fulfill({contentType:'font/ttf',body:await fs.readFile(path.join(repo,'app/src/main/res/font/chat_sans_regular.ttf'))});
  } else if (url.pathname === '/image') {
    await route.fulfill({contentType:'image/png',body:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAusB9Wl6ikwAAAAASUVORK5CYII=','base64')});
  } else await route.fulfill({status:403,body:''});
});
await page.goto('https://andri-markdown.invalid/reader');
await page.waitForFunction(() => Boolean(window.AndriMarkdown));
async function render(source, options = {}) {
  await page.evaluate(({source,options}) => window.AndriMarkdown.update({source,options}), {source,options});
}
async function check(name, run) { await run(); console.log('PASS '+name); }
try {
  await check('a fresh reader does not collapse a restored native row to the empty shell height', async () => {
    await page.waitForTimeout(100);
    assert.equal(await page.evaluate(() => window.events.filter(event => event.type === 'height').length),0);
    assert.equal(await page.evaluate(() => window.events.filter(event => event.type === 'painted').length),0);
  });
  await check('bubble canvas stays transparent and first paint waits for the bundled font', async () => {
    await render('那你开始做吧');
    await page.waitForFunction(() => window.events.some(event => event.type === 'height'));
    assert.deepEqual(await page.evaluate(() => [document.documentElement, document.body, document.querySelector('#markdown')]
      .map(node => getComputedStyle(node).backgroundColor)), ['rgba(0, 0, 0, 0)', 'rgba(0, 0, 0, 0)', 'rgba(0, 0, 0, 0)']);
    await page.waitForTimeout(100);
    assert.equal(await page.evaluate(() => window.events.filter(event => event.type === 'painted').length), 0,
      'System-font frames must remain hidden while the bundled font is loading');
    releaseBodyFont();
    await page.waitForFunction(() => window.events.some(event => event.type === 'painted'));
    assert.ok(await page.evaluate(() => document.fonts.check('16px Andri')));
  });
  await check('native chat owns scrolling while a streamed summary grows and completes', async () => {
    const summary = '# 最终总结\n\n' + '已经完成的工作与验证结果。\n\n'.repeat(35);
    await render(summary, {streaming:true});
    await page.evaluate(() => { window.scrollTo(0,0); window.AndriMarkdown.setViewport(0,780,true,false); });
    await render(summary + '最后一项结果。\n\n', {streaming:true});
    await page.waitForTimeout(120);
    assert.equal(await page.evaluate(() => window.events.filter(event => event.type === 'painted').length),1,
      'First-paint readiness must follow real content and must not repeat for each delta');
    assert.equal(await page.evaluate(() => window.scrollY),0,'Auto-sized readers must not scroll inside the native chat row');
    await page.evaluate(() => { window.summaryNode = document.querySelector('h1'); });
    await render(summary + '最后一项结果。\n\n', {streaming:false,selectable:true});
    await page.waitForTimeout(120);
    assert.equal(await page.evaluate(() => window.scrollY),0);
    assert.ok(await page.evaluate(() => window.summaryNode === document.querySelector('h1')));
    assert.ok((await page.locator('#markdown').textContent()).includes('最后一项结果。'));
    await page.evaluate(() => { window.events = []; window.AndriMarkdown.setViewport(400,780,false,false); });
    await render('前面补充的说明。\n\n' + summary, {streaming:false});
    await page.waitForTimeout(80);
    assert.equal(await page.evaluate(() => window.scrollY),0,'Anchor correction also belongs to the native list during asynchronous resize');
    assert.ok(await page.evaluate(() => window.events.some(event => event.type === 'layout' && event.value > 0)));
    await render(summary, {streaming:true});
    await page.evaluate(() => window.AndriMarkdown.setViewport(0,780,true,true));
    await page.waitForTimeout(80);
    assert.ok(await page.evaluate(() => window.scrollY > 0),'Bounded long-document readers can follow their own tail');
    await page.evaluate(() => window.AndriMarkdown.setViewport(0,780,false,false));
    assert.equal(await page.evaluate(() => window.scrollY),0,'Returning to an auto-sized row must clear an old inner scroll offset');
  });
  await check('code literals, highlighter, exact copying, wrap toggle, wide inline code', async () => {
    const code = 'const value = "**text. **next <script>literal</script>";\n' + 'x'.repeat(400) + '\n';
    await render('行内：`**text. **next`\n\n```javascript\n'+code+'```\n\n`'+ '/long/path'.repeat(100)+'`');
    assert.equal(await page.locator('p code').first().textContent(), '**text. **next');
    assert.equal(await page.locator('.code-block code').textContent(), code);
    assert.ok(await page.locator('.hljs-keyword').count());
    assert.ok(await page.locator('.code-block pre').evaluate(el => el.scrollWidth > el.clientWidth));
    await page.getByRole('button',{name:'复制代码',exact:true}).click();
    assert.equal(await page.evaluate(() => window.events.filter(e=>e.type==='copy').at(-1).value),code);
    await page.getByRole('button',{name:'切换代码换行'}).click();
    assert.ok(await page.locator('.wrap-code').count());
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= 360));
  });
  await check('an image stays mounted while text in the same streamed paragraph changes', async () => {
    const source = '![场景](codex/scene.png) 正在检查';
    await render(source, {streaming:true});
    await page.evaluate(() => {
      window.originalImage = document.querySelector('#markdown img');
      window.originalFrame = document.querySelector('#markdown .image-frame');
      // Stand in for a completed image response; a later text delta must not reset it.
      window.originalFrame.classList.add('image-loaded');
    });
    for (let index = 1; index <= 12; index++) {
      await render(source + '细节'.repeat(index), {streaming:true});
      assert.ok(await page.evaluate(() => window.originalImage === document.querySelector('#markdown img')),
        'A text delta must not recreate the image and restart its request');
      assert.ok(await page.evaluate(() => window.originalFrame.classList.contains('image-loaded')));
    }
    await render(source + '细节'.repeat(12), {streaming:false});
    assert.ok(await page.evaluate(() => window.originalImage === document.querySelector('#markdown img')));
    await render('![重复一](codex/scene.png) 文字\n\n![重复二](codex/scene.png) 文字', {streaming:true});
    await render('![重复一](codex/scene.png) 新文字\n\n![重复二](codex/scene.png) 文字', {streaming:true});
    assert.equal(await page.locator('#markdown img').count(),2,'Media reuse must preserve intentional duplicates');
  });
  await check('images keep their position and repeated sources', async () => {
    await render('说明 A\n\n![A](codex/a.png)\n\n说明 B\n\n![B](codex/b.png)\n\n![再看 A](codex/a.png)');
    assert.equal(await page.locator('#markdown img').count(),3);
    const order = await page.locator('#markdown>.markdown-block>p').evaluateAll(nodes => nodes.map(n => n.querySelector('img')?.alt || n.textContent));
    assert.deepEqual(order,['说明 A','A','说明 B','B','再看 A']);
    assert.ok((await page.locator('img').first().getAttribute('src')).includes('/image?ref='));
    await render('[原图](codex/a.png)\n\n[![封面](codex/b.png)](https://example.org/page)');
    assert.equal(await page.locator('img').count(),2);
    await page.locator('a[href="https://example.org/page"]').click();
    assert.equal(await page.evaluate(() => window.events.filter(e=>e.type==='link').at(-1).value),'https://example.org/page');
  });
  await check('wide tables scroll and cell links work', async () => {
    await render('| A | B | C | D | E |\n|---|---|---|---|---|\n| [打开](codex/doc.md) | **加粗** | `代码` | 很长的一列 | 最后一列 |');
    assert.ok(await page.locator('.table-scroll').evaluate(el=>el.scrollWidth>el.clientWidth));
    await page.getByRole('link',{name:'打开',exact:true}).click();
    assert.equal(await page.evaluate(() => window.events.filter(e=>e.type==='link').at(-1).value),'codex/doc.md');
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= 360));
  });
  await check('math, Mermaid and error fallback are offline', async () => {
    await render('公式 $x^2+y^2$ 与 \\(\\sqrt{2}\\)\n\n$$\n\\frac{1}{2}\n$$\n\n```mermaid\nflowchart LR\n A[开始] --> B[结束]\n```');
    await page.waitForSelector('.katex'); await page.waitForSelector('.diagram svg');
    assert.equal(await page.locator('.katex').count(),3);
    assert.ok(await page.locator('.katex .mfrac').count());
    assert.ok((await page.locator('.diagram').textContent()).includes('开始'), await page.locator('.diagram').innerHTML());
    for (const [diagram, label] of [
      ['sequenceDiagram\n甲->>乙: 消息', '消息'],
      ['classDiagram\nclass Example {\n +String name\n}', 'Example'],
      ['stateDiagram-v2\n[*] --> Ready\nReady --> [*]', 'Ready'],
      ['pie title 分类\n"类型甲" : 3\n"类型乙" : 2', '类型甲'],
      ['mindmap\n  root((中心))\n    分支甲\n    分支乙', '分支甲'],
    ]) {
      await render('```mermaid\n' + diagram + '\n```');
      await page.waitForSelector('.diagram svg');
      assert.ok((await page.locator('.diagram').textContent()).includes(label), 'Missing diagram label: '+label);
    }
    await render('```mermaid\nflowchart not valid ->\n```');
    await page.waitForSelector('.diagram-error');
    assert.ok((await page.locator('.diagram pre').textContent()).includes('flowchart not valid'));
  });
  await check('HTML subset, footnotes, definitions, emphasis and task lists', async () => {
    await render('上标 x^2^，下标 H~2~O，==高亮==，~~删除~~，***粗斜体***。\n\n词语\n: 定义内容\n\n脚注[^1]\n\n[^1]: 注释内容\n\n- [x] 完成\n- [ ] 待办\n\n<details><summary>展开</summary>内容<br>下一行</details>');
    for (const selector of ['sup','sub','mark','s','strong em,em strong','dl dd','.footnotes','input[disabled]','details summary','br']) assert.ok(await page.locator(selector).count(),selector);
    await page.getByText('展开',{exact:true}).click();
    assert.ok(await page.locator('details[open]').count());
    await page.locator('.footnote-ref a').click();
    assert.ok(await page.evaluate(() => window.events.some(e=>e.type==='anchor')));
  });
  await check('Unicode duplicate headings, TOC and anchor navigation', async () => {
    await render('# 开始\n\n## 章节一\n\n内容\n\n## 章节一\n\n[去第二个](#章节一-1)');
    assert.deepEqual(await page.locator('h1,h2').evaluateAll(nodes=>nodes.map(n=>n.id)),['开始','章节一','章节一-1']);
    assert.equal(await page.locator('.toc nav a').count(),3);
    await page.getByRole('link',{name:'去第二个'}).click();
    assert.ok(await page.evaluate(() => window.events.filter(e=>e.type==='anchor').at(-1).value>=0));
  });
  await check('long text, streamed incomplete fences and shrinking height', async () => {
    await render('# 长文\n\n' + '一段内容。\n\n'.repeat(12000) + 'THE_END');
    assert.ok((await page.locator('#markdown').textContent()).trimEnd().endsWith('THE_END'));
    assert.ok((await page.locator('#markdown').textContent()).length>48000);
    const previous = await page.evaluate(()=>window.events.filter(e=>e.type==='height').at(-1).value);
    await render('```python\nprint("**text. **next")');
    assert.ok((await page.locator('.code-block code').textContent()).includes('**text. **next'));
    await render('短文本'); await page.waitForTimeout(80);
    assert.ok(await page.evaluate(previous=>window.events.filter(e=>e.type==='height').at(-1).value<previous,previous));
  });
  await check('HTML cannot run scripts, navigate, fetch or call the host', async () => {
    await render('<script>window.pwned=1;MarkdownHost.post(\'{"type":"copy","value":"bad"}\')</script>\n\n<img src="codex/a.png" onerror="window.pwned=2">\n\n<iframe src="https://evil.example"></iframe>\n\n<a href="javascript:alert(1)">坏链接</a><style>body{display:none}</style><form action="https://evil.example"><input></form>');
    await page.waitForTimeout(100);
    assert.equal(await page.evaluate(()=>window.pwned),undefined);
    assert.equal(await page.locator('#markdown script,#markdown iframe,#markdown style,#markdown form').count(),0);
    assert.equal(await page.locator('a[href^="javascript:"]').count(),0);
    assert.deepEqual(failures,[]);
    assert.deepEqual(errors,[]);
  });
  await check('chat styling remains readable at narrow widths and larger text', async () => {
    await page.setViewportSize({width:320,height:780});
    await render('# 阅读与执行\n\n> 引用内容与聊天卡片保持一致。\n\n- [x] 已完成\n- [ ] 待处理\n\n```kotlin\nval message = "阅读与执行"\n```\n\n| 内容 | 状态 | 说明 |\n|---|---|---|\n| 大字号 | 正常 | 可以横向滚动 |', {fontSize:22,lineSpacing:1.6});
    assert.ok(await page.evaluate(() => document.documentElement.scrollWidth <= 320));
    assert.ok(await page.locator('.code-toolbar').evaluate(el => el.scrollWidth <= el.clientWidth));
    assert.equal(await page.locator('blockquote').evaluate(el => getComputedStyle(el).borderInlineStartWidth), '3px');
    assert.ok(await page.locator('input:checked').isChecked());
    await page.setViewportSize({width:360,height:780});
  });
  if (process.env.MARKDOWN_SCREENSHOT_DIR) {
    await render('# Markdown 阅读\n\n' +
      '**粗体**、*斜体*、~~删除线~~ 和 `可以折行的行内代码`。\n\n' +
      '> 让阅读、代码和图表，都融入 Andri 的聊天界面。\n\n' +
      '- [x] 统一配色与卡片\n- [ ] 继续下一步\n\n## 表格与代码\n\n' +
      '| 格式 | 支持情况 | 交互 |\n|---|---|---|\n| 表格 | 保持列宽 | [打开文档](codex/doc.md) |\n\n' +
      '```javascript\nconst message = "代码内容保持原样";\nconsole.log(message);\n```\n\n' +
      '## 数学公式\n\n$$\n\\frac{a^2+b^2}{c^2} = 1\n$$\n\n## 图表\n\n```mermaid\nflowchart LR\n A[开始] --> B[完成]\n```');
    await page.waitForSelector('.diagram svg');
    await fs.mkdir(process.env.MARKDOWN_SCREENSHOT_DIR, {recursive:true});
    await page.screenshot({path:path.join(process.env.MARKDOWN_SCREENSHOT_DIR,'markdown-reader-360.png'),fullPage:true});
  }
  console.log('All Markdown reader browser checks passed at 360 px.');
} finally { await browser.close(); }
