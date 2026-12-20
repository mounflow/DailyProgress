package com.dailyprogress.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dailyprogress.app.ui.navigation.AppShell
import com.dailyprogress.app.ui.theme.DailyProgressTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // 沉浸式：页面画到状态栏和导航栏后面，由各页面的顶栏、底部标签栏自己让位。
        // 不这样做时状态栏是框架主题的灰条，和页面底色对不上；Android 15 起系统本来也会强制这样。
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as DailyProgressApp).container
        setContent { DailyProgressTheme { AppShell(container) } }
    }
}
