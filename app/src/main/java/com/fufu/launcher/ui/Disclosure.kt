/*
 * 首次启动公告页：完整展开免责声明，只有「我同意」与「退出程序」两个选择。
 * 同意之前不进行任何组件检测、更新检查、Root 提示与权限申请。
 * 文案抽成共享常量，首次公告与设置页永远一致。
 */
package com.fufu.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object DisclosureText {
    const val TITLE = "公告与免责声明"

    const val BODY = "本应用是第三方非官方工具，与米哈游及《原神》官方没有任何隶属、合作或授权关系。\n\n" +
        "本应用不会、也不引导用户进行以下行为：添加个人账户或输入账号密码、登录他人账号、" +
        "解包或修改游戏安装包、破解或绕过官方付费内容、使用外挂或任何影响游戏平衡的功能。" +
        "本应用不收集、不上传用户的游戏账号信息，游玩时长、偏好设置等数据只保存在本机。\n\n" +
        "本应用的部分功能需要用户自行开启系统权限或借助第三方工具才能使用，包括但不限于：" +
        "Root、Bootloader 解锁、Magisk / KernelSU / LSPosed 等框架与帧率模块、无障碍服务、" +
        "Shizuku / Axeron / 无线 ADB 授权、米游社网页登录（仅在你主动登录时）。" +
        "是否开启、是否继续使用，完全由你自己自愿决定，本应用不做任何强制。\n\n" +
        "请充分了解这些操作可能带来的风险：解锁 Bootloader 或获取 Root 可能导致设备保修失效、" +
        "数据被清空、系统无法正常更新，部分应用（含游戏）可能无法通过安全检测；" +
        "第三方模块与第三方下载镜像由第三方维护，本应用无法保证其内容的安全性与完整性；" +
        "使用帧率解锁等修改可能违反游戏用户协议，存在账号被警告、封禁的风险。" +
        "以上后果均由使用者自行承担，本应用及开发者不承担任何责任。\n\n" +
        "如果你不认同以上内容，请立即停止使用并卸载本应用。"
}

@Composable
fun DisclosureScreen(onAgree: () -> Unit, onExit: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(FufuGlass.BgTop, FufuGlass.BgMid, FufuGlass.BgBottom))
            ),
        contentAlignment = Alignment.Center
    ) {
        FufuCard(
            Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 980.dp)
                .fillMaxHeight(0.94f)
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 20.dp)) {
                Text(
                    DisclosureText.TITLE,
                    fontSize = 26.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = FufuColors.Accent
                )
                Spacer(Modifier.height(10.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        DisclosureText.BODY,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                        color = FufuColors.OnSurfaceText
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "点击「我同意」后才会开始组件检测与相关授权；不同意请直接退出程序。",
                    fontSize = 12.sp,
                    color = FufuColors.OnSurfaceSub
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f)) {
                        Text("退出程序", fontSize = 15.sp)
                    }
                    Button(onClick = onAgree, modifier = Modifier.weight(1f)) {
                        Text("我同意", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
