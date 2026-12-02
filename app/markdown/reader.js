import MarkdownIt from 'markdown-it';
import footnote from 'markdown-it-footnote';
import deflist from 'markdown-it-deflist';
import mark from 'markdown-it-mark';
import sub from 'markdown-it-sub';
import sup from 'markdown-it-sup';
import tasks from 'markdown-it-task-lists';
import DOMPurify from 'dompurify';
import hljs from 'highlight.js/lib/common';
import themes from './theme.json';
import {installReader} from './reader-runtime.js';

const host = (type, value) => window.MarkdownHost?.post(JSON.stringify({type, value}));
const esc = value => String(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const md = new MarkdownIt({html: true, linkify: true, typographer: false, breaks: false})
  .use(footnote).use(deflist).use(mark).use(sub).use(sup).use(tasks, {enabled: false, label: true});
// Workspace links are resolved and checked by Android, never loaded as file:// resources.
md.validateLink = url => !/^(?:javascript|vbscript|data):/i.test(url.trim()) || /^data:image\//i.test(url);

function mathPlugin(parser) {
  parser.inline.ruler.before('escape', 'andri_math', (state, silent) => {
    const at = state.pos, input = state.src;
    const slash = input.startsWith('\\(', at);
    const dollars = input[at] === '$' && input[at + 1] !== '$';
    if (!slash && !dollars) return false;
    const open = slash ? '\\(' : '$', close = slash ? '\\)' : '$';
    const start = at + open.length;
    // Do not treat ordinary prices ($20 and $30) as formulas.
    if (!slash && (/\s/.test(input[start] || '') || /\d/.test(input[at - 1] || ''))) return false;
    let end = input.indexOf(close, start);
    while (end >= 0 && input[end - 1] === '\\' && !slash) end = input.indexOf(close, end + 1);
    if (end < 0) {
      if (!state.env.streaming || (!slash && /^\d/.test(input.slice(start)))) return false;
      if (!silent) {
        const token = state.push('code_inline', 'code', 0);
        token.content = input.slice(at); token.meta = {pendingMath: true};
      }
      state.pos = input.length;
      return true;
    }
    if (input.slice(start, end).includes('\n') || !input.slice(start, end).trim()) return false;
    if (!slash && (/\s/.test(input[end - 1]) || /\d/.test(input[end + 1] || ''))) return false;
    if (!silent) {
      const token = state.push('andri_math', 'span', 0);
      token.content = input.slice(start, end);
      token.meta = {raw:input.slice(at, end + close.length)};
    }
    state.pos = end + close.length;
    return true;
  });
  parser.block.ruler.before('fence', 'andri_math_block', (state, start, end, silent) => {
    const pos = state.bMarks[start] + state.tShift[start];
    if (state.sCount[start] - state.blkIndent >= 4) return false;
    const first = state.src.slice(pos, state.eMarks[start]).trim();
    const open = first.startsWith('$$') ? '$$' : first.startsWith('\\[') ? '\\[' : null;
    if (!open) return false;
    const close = open === '$$' ? '$$' : '\\]';
    let body = first.slice(open.length), next = start + 1, closed = false;
    if (body.endsWith(close)) { body = body.slice(0, -close.length); closed = true; }
    else {
      const lines = [body];
      for (; next < end; next++) {
        const line = state.src.slice(state.bMarks[next] + state.tShift[next], state.eMarks[next]);
        if (line.trimEnd().endsWith(close)) {
          lines.push(line.trimEnd().slice(0, -close.length)); next++; closed = true; break;
        }
        lines.push(line);
      }
      body = lines.join('\n');
    }
    if (silent) return true;
    const token = state.push(closed ? 'andri_math_block' : 'fence', 'div', 0);
    token.block = true; token.content = closed ? body.trim() : open + body;
    token.info = closed ? '' : 'latex';
    token.meta = {closed, raw:state.src.slice(pos, state.eMarks[next - 1])};
    token.map = [start, next]; state.line = next;
    return true;
  }, {alt: ['paragraph', 'reference', 'blockquote', 'list']});
  parser.renderer.rules.andri_math = (tokens, i) => `<span class="math-inline" data-math-source="${esc(tokens[i].meta.raw)}">${esc(tokens[i].content)}</span>`;
  parser.renderer.rules.andri_math_block = (tokens, i) => `<div class="math-block" data-math-source="${esc(tokens[i].meta.raw)}">${esc(tokens[i].content)}</div>\n`;
}
md.use(mathPlugin);
// Read the fence parser's own closing line while container indentation is still active.
const originalFence = md.block.ruler.__rules__.find(rule => rule.name === 'fence').fn;
md.block.ruler.at('fence', (state, start, end, silent) => {
  const result = originalFence(state, start, end, silent);
  if (result && !silent) {
    const token = state.tokens[state.tokens.length - 1], last = state.line - 1;
    const line = state.src.slice(state.bMarks[last] + state.tShift[last], state.eMarks[last]).trim();
    token.meta = {closed: last > start && line.length >= token.markup.length &&
      [...line].every(char => char === token.markup[0])};
  }
  return result;
}, {alt: ['paragraph', 'reference', 'blockquote', 'list']});

// Complete only unmatched emphasis delimiters identified by markdown-it itself.
// Code, escaped markers and complete/nested pairs retain CommonMark's own tokenization.
md.inline.ruler2.before('emphasis', 'complete_stream_pairs', state => {
  if (!state.env.streaming) return;
  const openers = state.delimiters.filter(delimiter =>
    (delimiter.marker === 0x2A || delimiter.marker === 0x5F) && delimiter.open && delimiter.end === -1);
  for (const opener of openers.reverse()) {
    const token = new state.Token('text', '', 0);
    token.content = String.fromCharCode(opener.marker);
    const closer = {marker:opener.marker, length:opener.length, token:state.tokens.length,
      end:-1, open:false, close:true};
    opener.end = state.delimiters.length; opener.close = false;
    state.tokens.push(token); state.delimiters.push(closer);
  }
});
// GFM's tag filter escapes prohibited HTML tags in raw HTML nodes, never in code tokens.
const tagFilter = value => value.replace(/<\/?(?:title|textarea|style|xmp|iframe|noembed|noframes|script|plaintext)(?=[\s/>])[^>]*>/gi, tag => esc(tag));
md.renderer.rules.html_inline = (tokens, index) => tagFilter(tokens[index].content);
md.renderer.rules.html_block = (tokens, index) => tagFilter(tokens[index].content);
md.renderer.rules.fence = (tokens, index) => {
  const token = tokens[index], lang = token.info.trim().split(/\s+/)[0].toLowerCase();
  if (lang === 'mermaid' && token.meta?.closed !== false)
    return `<div class="diagram"><pre class="mermaid-source">${esc(token.content)}</pre></div>\n`;
  let highlighted = esc(token.content);
  if (lang && token.content.length <= 64_000 && hljs.getLanguage(lang)) {
    try { highlighted = hljs.highlight(token.content, {language: lang, ignoreIllegals: true}).value; } catch (_) {}
  }
  return `<section class="code-block"><div class="code-toolbar"><span>${esc(lang || '代码')}</span>` +
    '<button type="button" data-action="wrap" aria-label="切换代码换行" aria-pressed="false">换行</button>' +
    '<button type="button" data-action="copy" aria-label="复制代码">复制</button></div>' +
    `<pre tabindex="0" aria-label="代码，可横向滚动"><code class="hljs">${highlighted}</code></pre></section>\n`;
};
md.renderer.rules.code_block = (tokens, index) => md.renderer.rules.fence(tokens, index);


installReader({md, esc, sanitize:DOMPurify.sanitize.bind(DOMPurify), themes});
