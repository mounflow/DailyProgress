package com.dailyprogress.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/** 顶栏第二行（[AppTopBar] 的 subtitle）的 testTag */
const val TOP_BAR_SUBTITLE = "top-bar-subtitle"

/**
 * 页面顶栏：高 topBarHeight（状态栏另算，自己让位）。有 onBack 时左边是返回键、标题用 titleMedium；没有时标题用 titleLarge。
 * 标题只写一行，放不下用省略号。actions 排在右边。
 *
 * 有 [subtitle] 时标题下面多一行绿的小字（“附带 n 条记录”）：两行放得下 [Dimens.topBarHeight] 就不变高，字放大了放不下才变高。
 * 给了 [onSubtitle] 这一行就能点：字只有一行高，能点的范围是当中 48dp 高的一块（上下各伸出字十几个 dp）。
 * [titleTag]、[subtitle] 的 testTag 分别是给的值和 [TOP_BAR_SUBTITLE]。
 */
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    subtitle: String? = null,
    onSubtitle: (() -> Unit)? = null,
    titleTag: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val start = if (onBack != null) 8.dp else Dimens.pagePadding
    val titleStart = if (onBack != null) 4.dp else 0.dp
    val tagged = if (titleTag == null) Modifier else Modifier.testTag(titleTag)
    Row(
        modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            // 两行的时候给上下各留一点；内容比最小高度高了就跟着长
            .then(if (subtitle == null) Modifier.height(Dimens.topBarHeight) else Modifier.heightIn(min = Dimens.topBarHeight).padding(vertical = 6.dp))
            .padding(start = start, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        onBack?.let { BackButton(it) }
        if (subtitle == null) {
            Title(title, onBack != null, Modifier.weight(1f).padding(start = titleStart).then(tagged))
        } else {
            Column(Modifier.weight(1f).padding(start = titleStart)) {
                Title(title, onBack != null, Modifier.fillMaxWidth().then(tagged))
                Subtitle(subtitle, onSubtitle)
            }
        }
        actions()
    }
}

@Composable
private fun Title(text: String, small: Boolean, modifier: Modifier) = Text(
    text,
    style = if (small) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
    color = MaterialTheme.colorScheme.onSurface,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
)

/**
 * 标题下面的一行小字，这一行自己只有字那么高。
 * 能点的时候：能点的范围是当中 48dp 高的一块（上下各伸出字十几 dp），排在字后面、不占地方，也看不出来；
 * 读屏把这一块读成这行字（testTag 在这一块上，量出来是 48dp 高）
 */
@Composable
private fun Subtitle(text: String, onClick: (() -> Unit)?) {
    Box {
        if (onClick != null) {
            Box(
                Modifier.matchParentSize().requiredHeight(48.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onClick)
                    .semantics { contentDescription = text }.testTag(TOP_BAR_SUBTITLE),
            )
        }
        Row(
            Modifier.then(if (onClick == null) Modifier.testTag(TOP_BAR_SUBTITLE) else Modifier.clearAndSetSemantics { }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Attach, contentDescription = null, tint = MaterialTheme.appColors.onTint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(3.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W700),
                color = MaterialTheme.appColors.onTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
