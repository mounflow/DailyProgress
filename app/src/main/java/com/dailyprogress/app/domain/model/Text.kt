package com.dailyprogress.app.domain.model

/** 按码点计数 */
fun String.charCount(): Int = codePointCount(0, length)
