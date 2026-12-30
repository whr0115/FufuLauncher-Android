package com.fufu.launcher.ui

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import com.fufu.launcher.R
import com.fufu.launcher.data.Preferences
import com.fufu.launcher.services.ShizukuBridge

/**
 * 手机横屏「主机模式」：在手机竖屏版里点「启动游戏 / 云·原神」后，
 * 先把界面切到全屏横屏，并继续显示启动中状态，等《原神》真正盖上来。
 * 这样用户看到的是横屏主机界面 → 原神横屏游戏，中间不再有竖屏闪一下。
 */
@Composable
fun PhoneLandscapeHost(prefs: Preferences, onExit: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var launching by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val pkg = prefs.selectedGamePackage
    val label = com.fufu.launcher.data.GamePackages.labelOf(pkg)

    // 切成横屏后自动拉起游戏：用户点的是「启动游戏」，不需要再点一次
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!launching) {
            launching = true
            val r = ShizukuBridge.launchGame(pkg)
            status = r.fold(
                { "已发送启动指令，正在打开 $label …" },
                { "自动启动失败：${it.message}（可点下方按钮重试）" }
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(FufuGlass.BgMid)
    ) {
        Image(
            painter = painterResource(R.drawable.bg),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        FufuBackdrop(Modifier.fillMaxSize())

        Column(
            Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            FufuCard(Modifier.fillMaxWidth(0.72f)) {
                Column(
                    Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        if (launching) "正在启动 $label …" else "手机横屏模式",
                        style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "已切换到横屏，游戏将以横屏启动；启动完成后可直接玩。",
                        fontSize = 11.sp, color = FufuGlass.SoftText
                    )
                    ShizukuBridge.statusVersion.intValue
                    Text(
                        when {
                            ShizukuBridge.hasPermission() -> "ADB 已接管，可自动拉起游戏"
                            ShizukuBridge.isAvailable() -> "ADB 未授权，请返回竖屏版点「授权」"
                            else -> "ADB 未连接，需在设置里连接 Shizuku / Axeron"
                        },
                        fontSize = 11.sp,
                        color = if (ShizukuBridge.hasPermission()) FufuColors.StatusOk else FufuColors.StatusBad
                    )
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(FufuGlass.AccentStart)
                            .clickable {
                                if (!launching) {
                                    launching = true
                                    val r = ShizukuBridge.launchGame(pkg)
                                    status = r.fold(
                                        { "已发送启动指令，正在打开 $label" },
                                        { "启动失败：${it.message}" }
                                    )
                                }
                            }
                            .padding(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text(
                            if (launching) "已发送启动指令" else "启动 $label",
                            color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp
                        )
                    }
                    if (status.isNotBlank()) Text(status, fontSize = 11.sp, color = FufuGlass.SoftText)
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(FufuColors.CardButton)
                            .clickable { onExit() }
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) { Text("返回竖屏", fontSize = 12.sp, color = FufuColors.OnSurfaceText) }
                }
            }
        }
    }
}

/** 把 Activity 切到横屏（手机竖屏版点启动、或直接进入横屏时调用）。 */
fun forceLandscape(context: android.content.Context) {
    runCatching {
        context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }
}

/** 当前配置是否为手机（smallestWidth < 600dp）。 */
@Composable
fun isPhoneLayout(): Boolean =
    LocalConfiguration.current.smallestScreenWidthDp < FUFU_TABLET_SHORT_SIDE

/** 当前方向是否为竖屏。 */
@Composable
fun isPortraitNow(): Boolean =
    LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

/** 手机竖屏里点了「启动游戏」：先把 Activity 切横屏并记住横屏主机状态。 */
fun enterPhoneLandscapeHost(context: android.content.Context, prefs: Preferences) {
    prefs.phoneLandscapeHost = true
    forceLandscape(context)
}
