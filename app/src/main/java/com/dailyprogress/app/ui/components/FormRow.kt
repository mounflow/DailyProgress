package com.dailyprogress.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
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
 * error 时加一圈 1dp 的 error 描边。value 空时显示 placeholder（弱文字）。enabled = false 时不能点、不能输入，整个框淡到四成。
 * 调用方给的 modifier（testTag）就在输入框这个节点上：它量出来是整个 48dp 的框，也能直接往里输入。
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
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val app = MaterialTheme.appColors
    val shape = RoundedCornerShape(Dimens.listRowRadius)
    ControlledTextField(
        value,
        onValueChange,
        // 左右的 12dp 留白画在里面（decorationBox），不放修饰符里：这样带 testTag 的节点就是整个 48dp 的框
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(app.track)
            .then(if (error) Modifier.border(1.dp, scheme.error, shape) else Modifier)
            .then(if (enabled) Modifier else Modifier.alpha(0.4f)),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.W500, color = scheme.onSurface),
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        enabled = enabled,
        decorationBox = { innerTextField ->
            Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = app.muted, maxLines = 1)
                    }
                    innerTextField()
                }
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
        },
    )
}
