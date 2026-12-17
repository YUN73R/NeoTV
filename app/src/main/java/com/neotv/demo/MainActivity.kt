package com.neotv.demo

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.neotv.demo.data.AppStore
import com.neotv.demo.focus.FocusBoundaryState
import com.neotv.demo.theme.NovaTheme
import com.neotv.demo.theme.NeoTVTheme
import com.neotv.demo.ui.NeoTVApp

class MainActivity : ComponentActivity() {
    /** 开屏展示期间屏蔽方向键/确认键，避免误操作背后的首页 */
    private var splashBlocking = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // TV 沉浸式全屏：隐藏状态栏/导航栏，内容从屏幕顶部开始，不被系统栏压住
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        // 启动时先套用上次保存的主题，避免首帧闪回默认配色
        NovaTheme.select(AppStore(this).themeId)
        setContent {
            NeoTVTheme {
                NeoTVApp(
                    modifier = Modifier.fillMaxSize(),
                    onSplashDone = { splashBlocking = false },
                )
            }
        }
    }

    /**
     * 所有按键的必经入口。越界方向键在这里直接消费，焦点原地不动。
     * 这是最底层、最确定的拦截点，不依赖 Compose 的焦点搜索行为。
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (splashBlocking) return true
        if (event.action == KeyEvent.ACTION_DOWN && FocusBoundaryState.shouldConsume(event.keyCode)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}
