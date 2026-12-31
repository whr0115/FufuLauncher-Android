package com.fufu.launcher.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.R
import com.fufu.launcher.data.FeedItem
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.FeedService
import com.fufu.launcher.services.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 手机竖屏首页（参考三月七小助手手机版式）：
 * 顶部状态胶囊 → 大圆角 Hero 卡（品牌 + 状态）→ 双列小卡（ADB / 当前任务）
 * → 粉紫渐变主按钮「启动游戏」→ 兑换码 / 官方资讯玻璃卡片。
 */
@Composable
fun PhoneHomeScreen(prefs: Preferences) {
    val context = LocalContext.current
    val feed = remember { FeedService() }
    var items by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var codes by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("正在获取官方资讯…") }

    LaunchedEffect(prefs.useOversea) {
        withContext(Dispatchers.IO) {
            val a = feed.fetchGameContent(prefs.useOversea)
            val b = feed.fetchAnnouncements(prefs.useOversea)
            val c = feed.fetchRedeemCodes(prefs.useOversea)
            items = a.getOrDefault(emptyList()) + b.getOrDefault(emptyList())
            codes = c.getOrDefault(emptyList())
            val errors = listOfNotNull(a.exceptionOrNull(), b.exceptionOrNull(), c.exceptionOrNull())
            status = when {
                items.isEmpty() && errors.size == 3 -> "官方接口未响应，请检查网络"
                items.isEmpty() && errors.isNotEmpty() -> "官方内容获取失败"
                items.isEmpty() -> "官方内容暂时为空"
                errors.isNotEmpty() -> "共 ${items.size} 条官方内容 · 部分未响应"
                else -> "共 ${items.size} 条官方内容 · 已联网"
            }
        }
    }

    val banners = items.filter { it.banner.startsWith("http") }.take(6)
    var bannerIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(banners.size) {
        if (banners.size > 1) {
            while (true) {
                delay(6000)
                bannerIdx = (bannerIdx + 1) % banners.size
            }
        }
    }

    // 只观察 Shizuku 状态版本号，Binder 掉线 / 恢复时自动刷新
    ShizukuBridge.statusVersion.intValue
    val adbOk = ShizukuBridge.hasPermission()
    val adbAvailable = ShizukuBridge.isAvailable()
    val pkg = prefs.selectedGamePackage
    val label = GamePackages.labelOf(pkg)
    var launchMsg by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp
        )
    ) {
        // 1) 顶部状态胶囊
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.icon),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Text("芙芙启动器", fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium, color = FufuColors.OnSurfaceText)
                Spacer(Modifier.weight(1f))
                StatusPill(
                    when {
                        adbOk -> "ADB 已连接"
                        adbAvailable -> "ADB 未授权"
                        else -> "ADB 未连接"
                    },
                    adbOk
                )
            }
        }

        // 2) Hero 卡：品牌 + 状态 + 说明
        item {
            GlassCard(Modifier.fillMaxWidth(), color = Color(0xFFF6EEFF)) {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when {
                                adbOk -> "准备就绪"
                                adbAvailable -> "ADB 未授权"
                                else -> "ADB 未连接"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = FufuColors.OnSurfaceText
                        )
                        Text(
                            when {
                                adbOk -> "已通过 Shizuku 接管，点下方主按钮即可启动 $label"
                                adbAvailable -> "到「设置」授权 Shizuku，即可自动拉起游戏"
                                else -> "先到「设置」连接 Shizuku / Axeron，再启动游戏"
                            },
                            fontSize = 11.sp, color = FufuGlass.SoftText
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.icon),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
                    )
                }
            }
        }

        // 3) 双列小卡：权限方式 / 当前任务
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("权限方式", fontSize = 10.sp, color = FufuGlass.SoftText)
                        Text(
                            if (adbOk) "Shizuku" else "未授权",
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = FufuColors.OnSurfaceText
                        )
                        Text(
                            if (adbOk) "已就绪" else "点此去授权",
                            fontSize = 10.sp,
                            color = if (adbOk) FufuColors.StatusOk else FufuColors.StatusBad
                        )
                    }
                }
                GlassCard(Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("当前任务", fontSize = 10.sp, color = FufuGlass.SoftText)
                        Text(
                            "启动 $label",
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            color = FufuColors.OnSurfaceText, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(pkg, fontSize = 10.sp, color = FufuGlass.SoftText, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 4) 主按钮：粉紫渐变「启动游戏」（手机版核心操作）
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(FufuGlass.AccentStart, FufuGlass.AccentEnd)))
                    .clickable {
                        // 方向跟随物理方向，不强制切换；直接拉起游戏（原神自己会横屏）
                        val r = ShizukuBridge.launchGame(pkg)
                        launchMsg = r.fold({ "已发送启动指令：正在打开 $label" }, { "启动失败：${it.message}" })
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "▶  启动 $label",
                    color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp
                )
            }
            Spacer(Modifier.height(4.dp))
            if (launchMsg.isNotBlank()) {
                Text(launchMsg, fontSize = 11.sp, color = FufuColors.Accent)
                Spacer(Modifier.height(4.dp))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(FufuGlass.SoftLavender)
                        .clickable {
                            ShizukuBridge.keepAlive(context, listOf(pkg))
                        }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text("后台保活", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = FufuColors.OnSurfaceText) }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(FufuGlass.SoftPink)
                    .clickable {
                        // 复制当前兑换码到剪贴板
                        val text = codes.take(6).joinToString(" ")
                        runCatching {
                            val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                                as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("兑换码", text))
                        }
                    }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text("兑换码", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    color = FufuColors.OnSurfaceText) }
            }
        }

        // 5) 轮播 Banner（有官方资讯图时显示）
        if (banners.isNotEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(150.dp)) {
                        val current = banners.getOrNull(bannerIdx % maxOf(1, banners.size))
                        val bmp = rememberNetworkBitmap(current?.banner)
                        if (bmp != null) {
                            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Image(painterResource(R.drawable.bg), null, Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop)
                        }
                        Box(Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0x00000000), Color(0xCC000000)))
                        ))
                        Column(
                            Modifier.align(Alignment.BottomStart).padding(12.dp)
                        ) {
                            Text("官方资讯 · 轮播", fontSize = 10.sp, color = FufuColors.Accent,
                                fontWeight = FontWeight.Bold)
                            Text(
                                current?.title ?: "芙芙启动器 Android 版",
                                color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (banners.size > 1) {
                            Row(
                                Modifier.align(Alignment.TopEnd).padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x88000000))
                                    .clickable { bannerIdx = (bannerIdx - 1 + banners.size) % banners.size },
                                    contentAlignment = Alignment.Center) { Text("‹", color = Color.White, fontSize = 18.sp) }
                                Box(Modifier.size(26.dp).clip(CircleShape).background(Color(0x88000000))
                                    .clickable { bannerIdx = (bannerIdx + 1) % banners.size },
                                    contentAlignment = Alignment.Center) { Text("›", color = Color.White, fontSize = 18.sp) }
                            }
                        }
                    }
                }
            }
        }

        // 6) 兑换码
        if (codes.isNotEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("当前兑换码", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                                color = FufuColors.Accent)
                            Spacer(Modifier.weight(1f))
                            Text(status, fontSize = 10.sp, color = FufuGlass.SoftText)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(codes.take(6).joinToString("   "), fontSize = 12.sp,
                            color = FufuColors.OnSurfaceText)
                    }
                }
            }
        }

        // 7) 官方资讯列表
        items(items.take(12)) { item ->
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(item.title, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        color = FufuColors.OnSurfaceText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(item.subtitle, fontSize = 11.sp, color = FufuGlass.SoftText,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberNetworkBitmap(url: String?): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, url) {
        if (url.isNullOrBlank()) return@produceState
        value = withContext(Dispatchers.IO) {
            runCatching {
                val client = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
                val res = client.newCall(Request.Builder().url(url).build()).execute()
                if (res.isSuccessful) {
                    val bytes = res.body?.bytes() ?: byteArrayOf()
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } else null
            }.getOrNull()
        }
    }
    return bitmap
}
