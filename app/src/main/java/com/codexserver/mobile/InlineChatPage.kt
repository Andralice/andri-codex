package com.codexserver.mobile

import java.net.URI
import java.net.URLDecoder

internal const val INLINE_CHAT_ORIGIN = "https://andri-inline.invalid"
internal const val MAX_INLINE_PAGE_PROMPT = 8_000
internal const val INLINE_PAGE_INSTRUCTIONS = "聊天支持内嵌交互页面：需要在对话里展示可点击的小页面时，把完整 HTML/CSS/JavaScript 保存到当前项目 codex/ 下的 HTML 文件，并在答复中给出 Markdown 文件链接，客户端会在助手消息里直接展示本地 HTML。页面应适配手机宽度，优先使用自包含代码和同目录资源；内嵌模式不允许联网、表单提交或读取应用数据。页面可调用 sendPrompt(文字) 或使用 data-andri-prompt 属性的按钮，把用户选择填入当前对话输入框，由用户确认发送；不要声称点击后已发送。页面生成完毕再给出链接；不要为展示内嵌页面自动打开工作区。"

// A separate, sandboxed origin never shares storage or privileges with workspace browsing.
internal const val INLINE_CHAT_CSP = "sandbox allow-scripts; default-src 'none'; " +
    "script-src 'unsafe-inline' https://andri-inline.invalid; " +
    "style-src 'unsafe-inline' https://andri-inline.invalid; " +
    "img-src https://andri-inline.invalid data: blob:; " +
    "font-src https://andri-inline.invalid data:; media-src https://andri-inline.invalid data: blob:; " +
    "connect-src 'none'; frame-src 'none'; worker-src 'none'; object-src 'none'; " +
    "base-uri 'none'; form-action 'none'"

internal fun inlineChatPageUrl(target: WorkspacePreviewTarget): String {
    require(!target.remote && target.extension in workspaceHtmlExtensions)
    return INLINE_CHAT_ORIGIN + target.navigationLink
}

/** Only actual navigations from a user gesture can stage a prompt. Never auto-send. */
internal fun inlineChatPagePrompt(url: String, userGesture: Boolean): String? {
    if (!userGesture || url.length > MAX_INLINE_PAGE_PROMPT * 12 + 200) return null
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "andri-inline.invalid" ||
        uri.rawPath != "/__prompt" || uri.rawFragment != null) return null
    val query = uri.rawQuery ?: return null
    if (!query.startsWith("text=") || '&' in query) return null
    val text = runCatching { URLDecoder.decode(query.removePrefix("text="), "UTF-8") }.getOrNull()?.trim()
        ?: return null
    return text.takeIf { it.isNotBlank() && it.length <= MAX_INLINE_PAGE_PROMPT && '\u0000' !in it }
}

internal fun inlineChatPageResource(url: String, target: WorkspacePreviewTarget): String? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.rawAuthority != "andri-inline.invalid") return null
    return workspaceHtmlResource(WORKSPACE_HTML_ORIGIN + url.removePrefix(INLINE_CHAT_ORIGIN), target)
}

internal fun inlineChatPageDraft(current: String, prompt: String): String =
    if (current.isBlank()) prompt else current.trimEnd() + "\n\n" + prompt

/** The browser reparents a complete document's contents into this shell, like HTML srcdoc. */
internal fun inlineChatPageDocument(html: String): String = """<!doctype html>
<html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="referrer" content="no-referrer">
<style>
:root{color-scheme:light;width:100%;max-width:100%;overflow-x:auto}
*,*::before,*::after{box-sizing:border-box}
body{margin:0;padding:12px;width:100%;max-width:100%;min-width:0;overflow-wrap:anywhere;font-family:system-ui,sans-serif}
body>*{max-width:100%!important;min-width:0!important}
img,picture,video,svg,canvas{max-width:100%!important;height:auto}
pre,table{display:block;max-width:100%!important;overflow-x:auto;overscroll-behavior-x:contain}
pre{white-space:pre}
</style>
<script>
window.sendPrompt = function(text) {
  if (typeof text !== 'string' || !text.trim() || text.length > $MAX_INLINE_PAGE_PROMPT) return;
  window.location.href = '$INLINE_CHAT_ORIGIN/__prompt?text=' + encodeURIComponent(text);
};
document.addEventListener('click', function(event) {
  var button = event.target.closest && event.target.closest('[data-andri-prompt]');
  if (!event.isTrusted || !button || button.disabled || button.getAttribute('aria-disabled') === 'true') return;
  event.preventDefault();
  window.sendPrompt(button.getAttribute('data-andri-prompt'));
});
</script></head><body>
$html
</body></html>"""
