package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.appColors

/** 灰色小标签（记录的标签）。浅绿的那种是 [MiniTag] */
@Composable
fun GreyTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = modifier.clip(CircleShape).background(MaterialTheme.appColors.chip).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
