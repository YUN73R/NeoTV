package com.neotv.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neotv.app.theme.Accent
import com.neotv.app.theme.NovaDimens

/** 跳过片头 / 片尾可选秒数：0 表示关闭 */
internal val SkipSecondsOptions = listOf(0, 15, 30, 45, 60, 90)

/**
 * 跳过片头片尾浮层：与播放器其它浮层同款透明遮罩 + 两行胶囊卡片（片头 / 片尾）。
 * 选择后不关闭面板，方便一次把片头和片尾都设好；返回键 / 菜单键关闭。
 * 当前选择由外层状态驱动，选中项挂载 requester 供打开面板时定位焦点。
 */
@Composable
internal fun PlayerSkipPanel(
    introSeconds: Int,
    outroSeconds: Int,
    introRequester: FocusRequester,
    outroRequester: FocusRequester,
    onSelectIntro: (Int) -> Unit,
    onSelectOutro: (Int) -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .pointerInput(Unit) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(modifier = Modifier.width(760.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.width(4.dp).height(16.dp)
                        .clip(NovaDimens.ShapeBadge).background(Accent),
                )
                Spacer(Modifier.width(9.dp))
                Text("跳过片头片尾", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(
                    "按影片记住 · 菜单 / 返回关闭",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            SkipOptionRow(
                label = "片头",
                selectedSeconds = introSeconds,
                requester = introRequester,
                topRow = true,
                onSelect = onSelectIntro,
            )
            Spacer(Modifier.height(10.dp))
            SkipOptionRow(
                label = "片尾",
                selectedSeconds = outroSeconds,
                requester = outroRequester,
                topRow = false,
                onSelect = onSelectOutro,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "片头：起播时自动跳到设定秒数；片尾：剩余时间到达设定秒数时自动结束并返回",
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun SkipOptionRow(
    label: String,
    selectedSeconds: Int,
    requester: FocusRequester,
    topRow: Boolean,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(36.dp),
        )
        SkipSecondsOptions.forEachIndexed { index, seconds ->
            val isSelected = seconds == selectedSeconds
            FocusableItem(
                isFocusTarget = false,
                leftBoundary = index == 0,
                rightBoundary = index == SkipSecondsOptions.lastIndex,
                upBoundary = topRow,
                downBoundary = !topRow,
                onFocused = {},
                onClick = { onSelect(seconds) },
                requester = if (isSelected) requester else null,
                shape = NovaDimens.ShapeControl,
                backgroundColor = if (isSelected) {
                    Accent.copy(alpha = 0.22f)
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                focusedBackgroundColor = Accent,
                focusColor = Color.White,
                focusBorderEnabled = false,
                focusScale = 1f,
                modifier = Modifier.weight(1f).height(44.dp),
            ) { active ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (seconds == 0) "关闭" else "${seconds}s",
                        color = if (active) Color.White
                        else if (isSelected) Accent
                        else Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
