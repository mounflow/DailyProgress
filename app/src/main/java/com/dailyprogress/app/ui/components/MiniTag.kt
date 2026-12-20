package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.appColors

/** 浅绿底的小标签（“阶段 45%”） */
@Composable
fun MiniTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.W700),
        color = MaterialTheme.appColors.onTint,
        maxLines = 1,
        modifier = modifier.clip(CircleShape).background(MaterialTheme.appColors.tint).padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
