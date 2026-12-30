// SPDX-License-Identifier: GPL-2.0-or-later
package com.droid.smb

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

// Keep the insets inside the scrollable area so content can pass under the blurred bars.
@Composable
internal fun PageList(
    paddings: PaddingValues,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize().scrollEndHaptic().overScrollVertical().padding(horizontal = 12.dp),
        contentPadding = paddings,
        overscrollEffect = null,
    ) {
        item { Spacer(Modifier.height(12.dp)) }
        content()
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
internal fun PreferenceIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, tint = MiuixTheme.colorScheme.onBackground,
        modifier = Modifier.padding(end = 8.dp).size(24.dp))
}

/** The title and body use the same direction, including system back and RTL layouts. */
@Composable
internal fun SettingsTransition(
    section: SettingsSection,
    modifier: Modifier = Modifier,
    content: @Composable (SettingsSection) -> Unit,
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    AnimatedContent(
        targetState = section,
        modifier = modifier.clipToBounds(),
        transitionSpec = {
            val back = targetState == SettingsSection.INDEX
            val motion = folmeSpring<IntOffset>(damping = 0.84f, response = 0.36f)
            val enter = slideInHorizontally(motion) { direction * (if (back) -it / 5 else it / 2) } +
                fadeIn(folmeSpring(damping = 1f, response = 0.28f))
            val exit = slideOutHorizontally(motion) { direction * (if (back) it / 2 else -it / 5) } +
                fadeOut(folmeSpring(damping = 1f, response = 0.20f))
            enter togetherWith exit
        },
        label = "settings-section",
    ) { page -> content(page) }
}
