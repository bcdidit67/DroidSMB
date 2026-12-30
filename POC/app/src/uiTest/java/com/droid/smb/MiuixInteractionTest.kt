// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import top.yukonga.miuix.kmp.basic.Scaffold

/** Tests only Compose UI in a disposable Android sandbox. No rootfs or running shell required. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h780dp")
class MiuixInteractionTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private val vm = PocViewModel()
    private val active = mutableStateOf(true)

    @Test fun launcherAndPickerLoadWithoutBitmapAssets() {
        assertTrue(ui.activity.getDrawable(R.mipmap.ic_launcher) is AdaptiveIconDrawable)
        val icons = listOf(
            R.drawable.ic_fm_folder, R.drawable.ic_fm_pictures, R.drawable.ic_fm_downloads,
            R.drawable.ic_fm_documents, R.drawable.ic_fm_music, R.drawable.ic_fm_videos,
            R.drawable.ic_fm_network, R.drawable.ic_fm_text, R.drawable.ic_fm_image,
            R.drawable.ic_fm_audio, R.drawable.ic_fm_video, R.drawable.ic_fm_program,
            R.drawable.ic_fm_config, R.drawable.ic_fm_file,
        )
        ui.setContent { Box { icons.forEach { Image(painterResource(it), "icon-$it") } } }
        icons.forEach { ui.onNodeWithContentDescription("icon-$it").assertExists() }
    }

    private fun showMenu(ready: Boolean) {
        val session = vm.shell(ui.activity)
        ui.setContent {
            MiuixApp {
                Scaffold { insets ->
                    Box(Modifier.fillMaxSize().padding(insets), contentAlignment = Alignment.TopEnd) {
                        TerminalMenu(vm, session, running = false, ready = ready, active = active.value)
                    }
                }
            }
        }
        ui.onNodeWithText("快捷").performClick()
    }

    @Test fun scrollLastShortcutOnlyPrefillsAndDismisses() {
        val commands = List(TerminalCommand.LIMIT) { TerminalCommand("快捷命令 ${it + 1}", "echo ${it + 1}") }
        vm.saveCommands(ui.activity, commands)
        vm.terminalInput = "draft"
        showMenu(ready = true)
        ui.onNodeWithText("Ctrl+C").assertIsNotEnabled()
        ui.onNodeWithText(commands.last().label).performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithText("清屏").assertDoesNotExist()
        assertEquals(commands.last().line, vm.terminalPrefill)
        assertEquals("draft", vm.terminalInput)
        assertFalse(vm.shell(ui.activity).running.value)
    }

    @Test fun unavailableTerminalStillAllowsManagementAndResetsOnTabChange() {
        showMenu(ready = false)
        ui.onNodeWithText("启动终端").assertIsNotEnabled()
        ui.onNodeWithText(vm.commands.first().label).assertIsNotEnabled()
        ui.runOnIdle { active.value = false }
        ui.onNodeWithText("清屏").assertDoesNotExist()
        ui.runOnIdle { active.value = true }
        ui.onNodeWithText("快捷").performClick()
        ui.onNodeWithText("管理快捷命令").performClick()
        ui.onNodeWithText("清屏").assertDoesNotExist()
        assertEquals(SettingsSection.TERMINAL, vm.settingsSection)
    }

    @Test @Config(qualifiers = "w640dp-h320dp-land-night")
    fun emptyMenuScrollsInLandscapeAndBackDismissesOnlyPopup() {
        vm.saveCommands(ui.activity, emptyList())
        showMenu(ready = true)
        ui.onNodeWithText("管理快捷命令").performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("下方命令仅填入，不执行").assertDoesNotExist()
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("清屏").assertDoesNotExist()
        ui.onNodeWithText("快捷").assertIsDisplayed()
        assertFalse(ui.activity.isFinishing)
    }

    @Test fun terminalToSettingsUsesAppBarAndReturnsToIndex() {
        vm.applyRootfsState(false, true, EngineController.Preflight.NO_ROOTFS)
        AppThemeState.load(ui.activity)
        ui.setContent { MiuixApp { PocApp(vm) } }
        ui.onNodeWithText("稍后继续").performClick()
        ui.runOnIdle { vm.requestTab(2) }
        ui.onNodeWithText("快捷").assertIsDisplayed().performClick()
        ui.onNodeWithText("管理快捷命令").performScrollTo().performClick()
        ui.onNodeWithText("添加快捷命令").assertIsDisplayed()
        ui.onNodeWithContentDescription("返回设置").assertIsDisplayed().performClick()
        ui.onNodeWithText("连接").assertIsDisplayed()
        ui.onNodeWithContentDescription("返回设置").assertDoesNotExist()
    }

    @Test fun allSettingsPagesHaveElasticTopEdgeAndSystemBack() {
        ui.setContent { MiuixApp { Scaffold { SettingsPage(vm, it, active = true) } } }
        checkElasticEdge("连接")
        val anchors = mapOf(
            SettingsSection.ACCOUNT to "用户名",
            SettingsSection.SSH to "前往 Debian 环境",
            SettingsSection.TERMINAL to "跟随输出",
            SettingsSection.DEBIAN to "下载镜像",
            SettingsSection.APPEARANCE to "主题模式",
        )
        for ((section, anchor) in anchors) {
            ui.onNodeWithText(section.title).performScrollTo().performClick()
            ui.onNodeWithText(anchor).assertIsDisplayed()
            checkElasticEdge(anchor)
            ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
            ui.onNodeWithText("连接").assertExists()
            assertEquals(SettingsSection.INDEX, vm.settingsSection)
        }
    }

    private fun checkElasticEdge(label: String) {
        val anchor = ui.onNodeWithText(label)
        val start = anchor.getUnclippedBoundsInRoot().top
        ui.mainClock.autoAdvance = false
        ui.onRoot().performTouchInput {
            down(center)
            repeat(5) { moveBy(Offset(0f, height * 0.04f)) }
        }
        ui.mainClock.advanceTimeBy(48)
        val dragged = anchor.getUnclippedBoundsInRoot().top
        ui.onRoot().performTouchInput { up() }
        ui.mainClock.autoAdvance = true
        ui.mainClock.advanceTimeBy(1200)
        val settled = anchor.getUnclippedBoundsInRoot().top
        assertTrue("$label: $start -> $dragged", dragged > start + 1.dp)
        assertEquals("$label returned", start.value, settled.value, 1f)
    }

    @Test fun detailMovesInAndReversesOnBack() {
        ui.setContent { MiuixApp { Scaffold { SettingsPage(vm, it, active = true) } } }
        val link = ui.onNodeWithText("外观与显示").performScrollTo()
        val detail = ui.onNodeWithText("主题模式")
        ui.mainClock.autoAdvance = false
        link.performClick()
        ui.mainClock.advanceTimeBy(80)
        val entering = detail.getUnclippedBoundsInRoot().left
        ui.mainClock.advanceTimeBy(700)
        val end = detail.getUnclippedBoundsInRoot().left
        assertTrue("enter: $entering -> $end", entering > end + 1.dp)
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.waitForIdle()
        assertEquals(SettingsSection.INDEX, vm.settingsSection)
        ui.mainClock.advanceTimeByFrame()
        ui.mainClock.advanceTimeBy(80)
        val exiting = detail.getUnclippedBoundsInRoot().left
        assertTrue("exit: $end -> $exiting", exiting > end + 1.dp)
        ui.mainClock.autoAdvance = true
        link.assertIsDisplayed()
        detail.assertDoesNotExist()
    }
}
