package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

data class AppTab(val route: String, val label: String, val icon: ImageVector, val tag: String)

/**
 * 底部标签栏：白色，上面两个角 tabBarRadius；每个标签高 tabBarHeight；选中的图标后面是 tabPillWidth × tabPillHeight 的浅绿胶囊。
 * 白底一直铺到屏幕底边，末尾给系统导航栏让位。每个标签是一个 Tab 角色、可选中、带 tag 的节点
 */
@Composable
fun AppTabBar(selected: String, tabs: List<AppTab>, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val shape = RoundedCornerShape(topStart = Dimens.tabBarRadius, topEnd = Dimens.tabBarRadius)
    Surface(modifier.fillMaxWidth(), shape = shape, color = app.card, shadowElevation = 4.dp) {
        Column {
            Row(Modifier.fillMaxWidth()) {
                tabs.forEach { tab ->
                    val on = tab.route == selected
                    Column(
                        Modifier.weight(1f).height(Dimens.tabBarHeight).testTag(tab.tag)
                            .selectable(selected = on, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = ripple()) { onSelect(tab.route) }
                            .padding(top = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(Dimens.tabPillWidth, Dimens.tabPillHeight).clip(CircleShape).background(if (on) app.tint else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(tab.icon, contentDescription = null, tint = if (on) app.onTint else scheme.onSurfaceVariant, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (on) FontWeight.W700 else FontWeight.W500),
                            color = if (on) app.onTint else scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}
