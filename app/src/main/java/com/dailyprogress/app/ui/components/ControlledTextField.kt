package com.dailyprogress.app.ui.components

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation

/**
 * 输入框，内容归外面管（view model 里是一个 String）：按 String 传值的 BasicTextField。默认单行；正文这类要多行写的传 singleLine = false。
 * Compose 1.13 把这个重载标成了弃用（要用 TextFieldState 版），但它的 onValueChange 是同步回调的：
 * TextFieldState 版只能用 snapshotFlow 事后同步，晚一帧，输入法和“外面改了要跟下来”之间还多一层状态。
 * 这里是有意留着旧的：弃用提示只压在这一处，以后迁移只改这个函数。
 * [modifier] 给输入框本身，外面的底色、描边、占位提示由调用它的地方用 [decorationBox] 画。
 * [keyboardActions]：键盘上的那个键（发送、完成）按下时做什么。
 */
@Suppress("DEPRECATION")
@Composable
internal fun ControlledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle,
    singleLine: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    decorationBox: (@Composable (innerTextField: @Composable () -> Unit) -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    enabled: Boolean = true,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        textStyle = textStyle,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        enabled = enabled,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = decorationBox ?: { innerTextField -> innerTextField() },
    )
}
