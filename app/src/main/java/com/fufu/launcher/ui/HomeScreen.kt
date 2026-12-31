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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fufu.launcher.R
import com.fufu.launcher.data.FeedItem
import com.fufu.launcher.data.GamePackages
import com.fufu.launcher.data.RedeemCodeEntry
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.FeedService
import com.fufu.launcher.services.ShizukuBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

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

@Composable
fun HomeScreen(prefs: Preferences) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val feed = remember { FeedService() }
    var items by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var codes by remember { mutableStateOf<List<RedeemCodeEntry>>(emptyList()) }
    var status by remember { mutableStateOf("正在获取官方资讯…") }

    LaunchedEffect(prefs.useOversea) {
        withContext(Dispatchers.IO) {
            val a = feed.fetchGameContent(prefs.useOversea)
            val b = feed.fetchAnnouncements(prefs.useOversea)
            val c = feed.fetchRedeemCodeEntries(prefs.useOversea)
            items = a.getOrDefault(emptyList()) + b.getOrDefault(emptyList())
            codes = c.getOrDefault(emptyList())
            val errors = listOfNotNull(a.exceptionOrNull(), b.exceptionOrNull(), c.exceptionOrNull())
            val listCount = items.count { !it.isBanner }
            status = when {
                items.isEmpty() && errors.size == 3 ->
                    "无法连接官方接口，请检查网络（${errors.first().javaClass.simpleName}）"
                items.isEmpty() && errors.isNotEmpty() ->
                    "官方内容获取失败（${errors.first().javaClass.simpleName}）"
                items.isEmpty() -> "官方内容暂时为空"
                errors.isNotEmpty() -> "共 $listCount 条官方资讯 · 部分接口未响应"
                else -> "共 $listCount 条官方资讯 · 已联网"
            }
        }
    }

    // 轮播 banner 只用于顶部轮播，不再混进资讯列表产生一堆空白「官方活动」卡片
    val banners = items.filter { it.isBanner && it.banner.startsWith("http") }.take(6)
    val listItems = items.filter { !it.isBanner }
    var bannerIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(banners.size) {
        if (banners.size > 1) {
            while (true) {
                delay(6000)
                bannerIdx = (bannerIdx + 1) % banners.size
            }
        }
    }

    // 窄屏（手机横屏逻辑宽度约 800dp）改单栏纵向滚动，宽屏保持左右双栏
    val compact = LocalConfiguration.current.screenWidthDp < 720
    if (compact) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeBanner(banners, bannerIdx, { bannerIdx = it }, context)
            HomeQuickCard(prefs, status)
            HomeCodesCard(codes)
            listItems.forEach { item -> HomeItemCard(item) }
            Spacer(Modifier.height(8.dp))
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 左栏：轮播 Banner + 快捷启动
        Column(Modifier.weight(1.12f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeBanner(banners, bannerIdx, { bannerIdx = it }, context)
            HomeQuickCard(prefs, status)
        }

        // 右栏：兑换码 + 官方公告列表
        Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeCodesCard(codes)
            LazyColumn(
                modifier = Modifier.fillMaxSize().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(listItems) { item -> HomeItemCard(item) }
            }
        }
    }
}

@Composable
private fun HomeBanner(
    banners: List<FeedItem>,
    bannerIdx: Int,
    onIdx: (Int) -> Unit,
    context: android.content.Context
) {
    val current = banners.getOrNull(bannerIdx % maxOf(1, banners.size))
    val bannerBitmap = rememberNetworkBitmap(current?.banner)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                val link = current?.url
                if (!link.isNullOrBlank() && link.startsWith("http")) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse(link))
                        )
                    }
                }
            }
    ) {
        if (bannerBitmap != null) {
            Image(bannerBitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Image(
                painterResource(R.drawable.bg), null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0x00000000), Color(0xAA000000), Color(0xDD000000))
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("官方资讯 · 轮播", fontSize = 11.sp, color = FufuColors.Accent,
                fontWeight = FontWeight.Bold)
            Text(
                current?.title?.takeIf { it.isNotBlank() }
                    ?: banners.firstOrNull()?.title?.takeIf { it.isNotBlank() }
                    ?: "官方资讯 · 轮播",
                color = Color.White, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge, maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (banners.size > 1) {
            Row(
                Modifier.align(Alignment.TopEnd).padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(28.dp).clip(CircleShape)
                    .background(Color(0x88000000)).clickable {
                        onIdx((bannerIdx - 1 + banners.size) % banners.size)
                    }, contentAlignment = Alignment.Center) {
                    Text("‹", color = Color.White, fontSize = 20.sp)
                }
                Box(Modifier.size(28.dp).clip(CircleShape)
                    .background(Color(0x88000000)).clickable {
                        onIdx((bannerIdx + 1) % banners.size)
                    }, contentAlignment = Alignment.Center) {
                    Text("›", color = Color.White, fontSize = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun HomeQuickCard(prefs: Preferences, status: String = "") {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("快捷启动", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                ShizukuBridge.statusVersion.intValue
                Text(
                    if (ShizukuBridge.hasPermission()) "ADB 已接管" else "未连接 ADB",
                    fontSize = 11.sp,
                    color = if (ShizukuBridge.hasPermission()) FufuColors.StatusOk else FufuColors.StatusBad
                )
            }
            Text("目标游戏：${GamePackages.labelOf(prefs.selectedGamePackage)}（${prefs.selectedGamePackage}）",
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (status.isNotBlank()) {
                Text(status, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { ShizukuBridge.launchGame(prefs.selectedGamePackage) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FufuColors.Primary,
                        contentColor = Color(0xFF101016)
                    )
                ) { Text("启动游戏") }
                Button(
                    onClick = {
                        ShizukuBridge.keepAlive(ctx, listOf(prefs.selectedGamePackage))
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FufuColors.CardButton,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) { Text("后台保活") }
            }
        }
    }
}

@Composable
private fun HomeCodesCard(codes: List<RedeemCodeEntry>) {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Text("当前兑换码（仅显示未过期）", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, color = FufuColors.Accent)
            Spacer(Modifier.height(6.dp))
            if (codes.isEmpty()) {
                Text("暂无有效兑换码", fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                codes.take(6).forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(entry.code, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f))
                        if (entry.valid.isNotBlank()) {
                            Text("有效至 ${entry.valid}", fontSize = 10.sp,
                                color = FufuColors.OnSurfaceSub)
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                }
            }
        }
    }
}

@Composable
private fun HomeItemCard(item: FeedItem) {
    FufuCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (item.subtitle.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(item.subtitle, fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
