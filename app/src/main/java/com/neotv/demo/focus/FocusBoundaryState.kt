package com.neotv.demo.focus

import android.view.KeyEvent

/**
 * 焦点边界状态：Compose 层与 Activity 层之间的桥接。
 *
 * 背景：Compose 的 D-pad 焦点搜索在完全没有目标时会清除焦点。Modifier 层的
 * focusProperties / onKeyEvent 在部分模拟器上拦不住系统的方向键分发。
 * 因此改在 Activity.dispatchKeyEvent（所有按键的必经入口）拦截：
 * Compose 层在卡片聚焦时写入「当前卡片哪些方向到了边界」，Activity 读到越界方向键
 * 就直接消费（返回 true），焦点原地不动。
 */
object FocusBoundaryState {
    @Volatile
    var canLeft: Boolean = true

    @Volatile
    var canRight: Boolean = true

    @Volatile
    var canUp: Boolean = true

    @Volatile
    var canDown: Boolean = true

    /** 由聚焦的卡片更新：把四个方向的可用性写进来 */
    fun update(left: Boolean, right: Boolean, up: Boolean, down: Boolean) {
        canLeft = left
        canRight = right
        canUp = up
        canDown = down
    }

    /** 由 Activity 调用：该方向越界返回 true 表示消费按键（焦点不动） */
    fun shouldConsume(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> !canLeft
        KeyEvent.KEYCODE_DPAD_RIGHT -> !canRight
        KeyEvent.KEYCODE_DPAD_UP -> !canUp
        KeyEvent.KEYCODE_DPAD_DOWN -> !canDown
        else -> false
    }
}
