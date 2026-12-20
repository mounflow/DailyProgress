package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.ui.theme.Dimens
import com.dailyprogress.app.ui.theme.appColors

/**
 * 表单里的一项：上面是小标签（labelMedium、次要色），下面是内容。两项之间是一道细分隔线；最后一项传 last = true 不画。
 * error 时标签变红。分隔线下面那一点空隙由外面那一列的 spacedBy(10.dp) 留，这样线上下各 10dp。
 */
@Composable
fun FormRow(
    label: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    last: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (error) scheme.error else scheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        content()
        if (!last) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(Modifier.fillMaxWidth(), 1.dp, MaterialTheme.appColors.hairline)
        }
    }
}

/**
 * 表单的输入框：高 48dp、圆角 listRowRadius、track 色的底；内容是 bodyMedium、竖直居中；suffix（单位）跟在内容后面靠右。
 * error 时加一圈 1dp 的 error 描边。value 空时显示 placeholder（弱文字）。
 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    suffix: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    error: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val shape = RoundedCornerShape(Dimens.listRowRadius)
    // 这里的值由外面管（view model）：输入框里改了要报上去，外面改了要跟下来
    val field = rememberTextFieldState(value)
    val latest by rememberUpdatedState(value)
    LaunchedEffect(value) {
        val current = field.text.toString()
        if (current != value) field.edit { replace(0, current.length, value) }
    }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.collect { text -> if (text != latest) onValueChange(text) }
    }
    // 输入框本身只有一行字高；外面这个盒子给它 48dp 的高度、底色和描边，字和单位在盒子里竖直居中
    Box(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(app.track)
            .then(if (error) Modifier.border(1.dp, scheme.error, shape) else Modifier)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty() && placeholder.isNotEmpty()) {
            Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = app.muted, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicTextField(
                state = field,
                modifier = Modifier.weight(1f),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W500, color = scheme.onSurface),
                keyboardOptions = keyboardOptions,
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(scheme.primary),
            )
            if (suffix.isNotEmpty()) {
                Text(
                    suffix,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}
