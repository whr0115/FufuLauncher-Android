package com.fufu.launcher.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

/**
 * 米游社网页登录。
 *
 * 官方登录页 user.mihoyo.com/login-platform 是给 App 弹窗用的混合页：
 *  - 页面根节点是透明背景（background-color: transparent），登录成功后通过 postMessage
 *    把 login-platform:login-success 发给宿主，然后由宿主关闭弹窗；
 *  - 直接把它当普通网页打开，没有宿主接住回调，登录完就只剩一张透明页 → 白屏。
 *
 * 这里做三件事：
 *  1. 注入 JS 把 postMessage / window.close 桥接回原生（FufuLoginBridge）；
 *  2. 每 600ms 轮询 CookieManager，兼容新旧 Cookie 名（cookie_token_v2 / account_id_v2 /
 *     ltoken_v2 / ltuid_v2），一拿到有效 Cookie 立刻回调并关闭；
 *  3. 顶部给「返回 / 我已登录，读取 Cookie」兜底按钮 + 加载/失败/超时提示，
 *     任何情况下都不会卡死在白屏。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginWebView(onCookies: (String) -> Unit, onClose: () -> Unit) {
    var webRef by remember { mutableStateOf<WebView?>(null) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(0) }
    var errorText by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("正在打开米游社登录页…") }
    var finished by remember { mutableStateOf(false) }

    fun collectCookies(): String {
        val cm = CookieManager.getInstance()
        // 米游社 / mihoyo 各域名都看一遍，新版 Cookie 名带 _v2 后缀
        val urls = listOf(
            "https://mihoyo.com/",
            "https://sdk-static.mihoyo.com/",
            "https://user.mihoyo.com/",
            "https://passport-api.mihoyo.com/",
            "https://www.miyoushe.com/",
            "https://bbs-api.miyoushe.com/",
            "https://api-takumi.mihoyo.com/",
            "https://api-takumi-record.mihoyo.com/",
            "https://act-api-takumi.mihoyo.com/",
            "https://webstatic.mihoyo.com/",
        )
        val all = LinkedHashMap<String, String>()
        urls.forEach { u ->
            cm.getCookie(u).orEmpty().split(';').forEach { part ->
                val kv = part.trim()
                if (kv.isNotEmpty() && kv.contains('=')) {
                    val k = kv.substringBefore('=').trim()
                    if (k.isNotBlank()) all[k] = kv
                }
            }
        }
        fun pick(vararg keys: String): String? =
            keys.firstNotNullOfOrNull { all[it]?.substringAfter('=')?.takeIf { v -> v.isNotBlank() } }

        val cookieToken = pick("cookie_token_v2", "cookie_token")
        val accountId = pick("account_id_v2", "account_id", "ltuid_v2", "ltuid")
        val ltoken = pick("ltoken_v2", "ltoken")
        val ltuid = pick("ltuid_v2", "ltuid", "account_id_v2", "account_id")
        if (cookieToken.isNullOrBlank() || accountId.isNullOrBlank()) return ""

        // 接口层（账号 / 签到 / 便笺）只认 cookie_token / account_id，这里补回老名字
        val sb = StringBuilder()
        sb.append("cookie_token=").append(cookieToken).append("; ")
        sb.append("account_id=").append(accountId).append("; ")
        if (!ltoken.isNullOrBlank()) sb.append("ltoken=").append(ltoken).append("; ")
        if (!ltuid.isNullOrBlank()) sb.append("ltuid=").append(ltuid).append("; ")
        sb.append("mid=").append(pick("mid") ?: accountId).append("; ")
        sb.append("login_ticket=").append(pick("login_ticket") ?: "").append("; ")
        sb.append("_MHYUUID=").append(pick("_HYUUID", "_MHYUUID") ?: "")
        return sb.toString()
    }

    fun tryFinish() {
        if (finished) return
        val c = collectCookies()
        if (c.isNotBlank()) {
            finished = true
            onCookies(c)
        }
    }

    // 兜底轮询：每 600ms 看一次 Cookie，最多等 3 分钟
    LaunchedEffect(Unit) {
        var ticks = 0
        while (ticks < 300 && !finished) {
            delay(600)
            ticks++
            tryFinish()
            if (ticks == 150 && errorText.isBlank()) {
                hint = "还没拿到 Cookie：登录成功后请点右上角「我已登录」"
            }
        }
        if (!finished && ticks >= 300) {
            hint = "等待超时，请点右上角「我已登录」读取 Cookie，或返回重试"
        }
    }

    Box(Modifier.fillMaxSize().background(FufuColors.BackgroundLight)) {
        Column(Modifier.fillMaxSize()) {
            // 顶部操作栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FufuColors.SurfaceLight)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(onClick = onClose) { Text("← 返回") }
                Text(
                    "米游社网页登录", fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.weight(1f))
                Button(onClick = {
                    hint = "正在读取 Cookie…"
                    tryFinish()
                    if (!finished) hint = "还没检测到登录 Cookie，请确认已登录成功"
                }) { Text("我已登录，读取 Cookie") }
            }
            if (loading) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                )
            }
            // 状态 / 错误提示条
            if (errorText.isNotBlank() || hint.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (errorText.isNotBlank()) MaterialTheme.colorScheme.errorContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = errorText.ifBlank { hint },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (errorText.isNotBlank()) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // WebView 本体
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    CookieManager.getInstance().setAcceptCookie(true)
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#FFF3F0FA"))
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            loadsImagesAutomatically = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            // 带 miHoYoBBS 标记，让官方页面走移动端布局
                            userAgentString =
                                "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 " +
                                    "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36 miHoYoBBS/2.93.1"
                        }
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?, request: WebResourceRequest?
                            ): Boolean {
                                val u = request?.url?.toString() ?: return false
                                val host = runCatching { Uri.parse(u).host }.getOrNull().orEmpty()
                                // 白名单域名留在 WebView 内，其它（第三方登录 / 唤起 App）拦掉，避免跳出登录页后白屏
                                val keep = host.contains("mihoyo.com") || host.contains("miyoushe.com") ||
                                    host.contains("hoyoverse.com") || host.contains("hoyolab.com") ||
                                    host.contains("geetest.com")
                                if (!keep) {
                                    hint = "已拦截页面跳转：$host（请用账号密码登录，勿点第三方跳转）"
                                    return true
                                }
                                loading = true
                                progress = 0
                                errorText = ""
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                loading = true
                                progress = 0
                                errorText = ""
                                hint = "页面加载中…"
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                hint = "页面已切换：请在下方完成登录"
                            }



                            override fun onPageFinished(view: WebView?, url: String?) {
                                loading = false
                                hint = "请在下方完成登录，成功后会自动保存"
                                // 注入桥接脚本：接住官方 postMessage 回调 + 把 window.close 转成原生关闭
                                view?.evaluateJavascript(BRIDGE_JS, null)
                                // 官方页面是 SPA：根路径 #/ 是空路由（什么都不渲染，看着像白屏），
                                // 这里检测到没渲染出表单时自动切到 #/login 路由。
                                view?.evaluateJavascript(
                                    """
                                    (function(){
                                      if (window.__fufuRouteChecked) return;
                                      window.__fufuRouteChecked = true;
                                      setTimeout(function(){
                                        try {
                                          var app = document.getElementById('app');
                                          var txt = (document.body && document.body.innerText || '').trim();
                                          if (!txt || (app && app.innerHTML.indexOf('login') < 0 && txt.length < 10)) {
                                            if (location.hash.indexOf('/login') < 0) {
                                              location.hash = '#/login';
                                            }
                                          }
                                        } catch (e) {}
                                      }, 2500);
                                    })();
                                    """.trimIndent(), null
                                )
                                tryFinish()
                            }

                            override fun onReceivedError(
                                view: WebView?, request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    loading = false
                                    errorText = "页面加载失败：${error?.description ?: "网络错误"}，请返回重试"
                                }
                            }
                        }
                        addJavascriptInterface(LoginBridge {
                            errorText = ""
                            hint = "收到登录成功回调，正在读取 Cookie…"
                            tryFinish()
                        }, "FufuLoginBridge")
                        webRef = this
                        loadUrl(
                            "https://user.mihoyo.com/login-platform/index.html" +
                                "?app_id=dw9y09jqjpxc&theme=passport&token_type=4&game_biz=plat_cn" +
                                "&st=" + System.currentTimeMillis() +
                                "&message_origin=" + Uri.encode("https://user.mihoyo.com") +
                                "&succ_back_type=" + Uri.encode("message:login-platform:login-success") +
                                "&fail_back_type=" + Uri.encode("message:login-platform:login-fail") +
                                "&ux_mode=popup#/login/password"
                        )
                    }
                },
                update = { view ->
                    if (view !== webRef) webRef = view
                }
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webRef?.apply {
                stopLoading()
                destroy()
            }
            webRef = null
        }
    }
}

/** 原生桥：官方 JS 回调 → App */
class LoginBridge(private val onLoginSuccess: () -> Unit) {
    @JavascriptInterface
    fun onLoginSuccess() {
        onLoginSuccess()
    }
}

/**
 * 注入到登录页里的桥接脚本。
 * 官方页面用 window.postMessage({type:'login-platform:login-success', payload}) 通知宿主；
 * WebView 里没有 opener，这里把消息接管下来转给原生桥。
 */
private const val BRIDGE_JS = """
(function () {
  if (window.__fufuBridgeInstalled) return;
  window.__fufuBridgeInstalled = true;
  var origPost = window.postMessage ? window.postMessage.bind(window) : null;
  window.postMessage = function (data, targetOrigin, transfer) {
    try {
      var type = data && (data.type || data.event || data.eventType) || '';
      if (String(type).indexOf('login-success') >= 0) {
        if (window.FufuLoginBridge) window.FufuLoginBridge.onLoginSuccess();
        return;
      }
    } catch (e) {}
    if (origPost) { try { return origPost(data, targetOrigin, transfer); } catch (e) {} }
  };
  var origClose = window.close ? window.close.bind(window) : null;
  window.close = function () {
    try { if (window.FufuLoginBridge) window.FufuLoginBridge.onLoginSuccess(); } catch (e) {}
    if (origClose) { try { return origClose(); } catch (e) {} }
  };
  window.addEventListener('login-platform:login-success', function () {
    try { if (window.FufuLoginBridge) window.FufuLoginBridge.onLoginSuccess(); } catch (e) {}
  }, true);
  document.addEventListener('login-platform:login-success', function () {
    try { if (window.FufuLoginBridge) window.FufuLoginBridge.onLoginSuccess(); } catch (e) {}
  }, true);
})();
"""
