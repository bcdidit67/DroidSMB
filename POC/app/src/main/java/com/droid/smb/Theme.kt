/*
 * DroidSMB - SMB server for Android
 * Copyright (C) 2026  DroidSMB contributors
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, see <https://www.gnu.org/licenses/old-licenses/gpl-2.0.html>
 */
package com.droid.smb

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowInsetsControllerCompat
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

/** 主题与界面行为状态（KSU AppSettings 的 POC 简化版，SharedPreferences 持久化）。 */
object AppThemeState {
    // 0=跟随系统 1=浅色 2=深色
    var themeMode by mutableIntStateOf(0)
    var monet by mutableStateOf(false)              // 默认关闭（要求：不自动取色）
    // 界面行为（对齐 KSU 主题设置页）
    var enableBlur by mutableStateOf(true)          // 顶栏模糊（默认开启）
    var floatingBottomBar by mutableStateOf(false)  // 悬浮底栏（默认关闭）
    var glassEffect by mutableStateOf(false)        // 液态玻璃（默认关闭）
    var pageScale by mutableStateOf(1.0f)           // 界面缩放 80%~110%

    /**
     * 当前设备是否支持实时模糊（miuix-blur 需要 API 33 + RenderEffect）。
     * 低版本设备自动为 false：此时模糊/液态玻璃强制关闭，设置页对应开关禁用。
     */
    var blurSupported by mutableStateOf(true)
        private set

    /**
     * 当前设备是否支持 Monet 动态取色（dynamicColorScheme 需要 API 31+）。
     * 低版本自动关闭，设置页开关禁用。
     */
    var monetSupported by mutableStateOf(true)
        private set

    private const val PREFS = "smb_poc_settings"
    private const val KEY_MODE = "theme_mode"
    private const val KEY_MONET = "monet"
    private const val KEY_BLUR = "enable_blur"
    private const val KEY_FLOAT = "floating_bar"
    private const val KEY_GLASS = "glass_effect"
    private const val KEY_SCALE = "page_scale"

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        themeMode = p.getInt(KEY_MODE, 0)
        monet = p.getBoolean(KEY_MONET, false)
        enableBlur = p.getBoolean(KEY_BLUR, true)
        floatingBottomBar = p.getBoolean(KEY_FLOAT, false)
        glassEffect = p.getBoolean(KEY_GLASS, false)
        pageScale = p.getFloat(KEY_SCALE, 1.0f)
        applyBlurCapability()
    }

    /** 检测能力支持性；不支持时强制关闭依赖特性（不落盘，仅运行时）。 */
    fun applyBlurCapability() {
        val blurOk = android.os.Build.VERSION.SDK_INT >= 33 &&
            runCatching { top.yukonga.miuix.kmp.shader.isRenderEffectSupported() }.getOrDefault(false)
        blurSupported = blurOk
        if (!blurOk) {
            enableBlur = false
            glassEffect = false
        }

        // dynamicColorScheme 是 API 31+ 才有的 API，低版本调用会崩溃
        val monetOk = android.os.Build.VERSION.SDK_INT >= 31
        monetSupported = monetOk
        if (!monetOk) monet = false
    }

    fun save(ctx: Context) {
        p(ctx).edit()
            .putInt(KEY_MODE, themeMode)
            .putBoolean(KEY_MONET, monet)
            .putBoolean(KEY_BLUR, enableBlur)
            .putBoolean(KEY_FLOAT, floatingBottomBar)
            .putBoolean(KEY_GLASS, glassEffect)
            .putFloat(KEY_SCALE, pageScale)
            .apply()
    }

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

/** 是否深色（综合主题模式与系统）。 */
@Composable
fun isAppDarkTheme(): Boolean = when (AppThemeState.themeMode) {
    0 -> isSystemInDarkTheme()
    1 -> false
    else -> true
}

/**
 * 应用主题：Miuix + Monet 动态取色（可关）。
 * 写法对齐 KernelSU 的 MiuixTheme.kt（ThemeController），主题模式/Monet 开关由 AppThemeState 驱动。
 */
@Composable
fun MiuixApp(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isAppDarkTheme()

    val keyColor = if (AppThemeState.monet && AppThemeState.monetSupported) {
        // dynamicColorScheme 仅 API 31+ 可用；低版本走静态 Miuix 配色
        if (dark) dynamicDarkColorScheme(context).primary
        else dynamicLightColorScheme(context).primary
    } else null

    val monetOn = AppThemeState.monet && AppThemeState.monetSupported
    val mode = when {
        monetOn && AppThemeState.themeMode == 0 -> ColorSchemeMode.MonetSystem
        monetOn && AppThemeState.themeMode == 1 -> ColorSchemeMode.MonetLight
        monetOn -> ColorSchemeMode.MonetDark
        AppThemeState.themeMode == 0 -> ColorSchemeMode.System
        AppThemeState.themeMode == 1 -> ColorSchemeMode.Light
        else -> ColorSchemeMode.Dark
    }

    val controller = ThemeController(
        mode,
        keyColor = keyColor,
        isDark = dark,
        paletteStyle = ThemePaletteStyle.TonalSpot,
        colorSpec = ThemeColorSpec.Spec2021,
    )

    MiuixTheme(
        controller = controller,
        content = {
            LaunchedEffect(dark) {
                (context as? Activity)?.window?.let { w ->
                    WindowInsetsControllerCompat(w, w.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
            }
            content()
        }
    )
}