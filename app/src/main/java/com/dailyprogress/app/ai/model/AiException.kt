package com.dailyprogress.app.ai.model

/** 出错的种类。界面按它给文案（设计文档 6.6）。消息里只有种类，不带服务商回的原文：那里面可能有用户的数据 */
enum class AiErrorKind { NOT_CONFIGURED, NETWORK, AUTH, RATE_LIMITED, NOT_FOUND, TOO_LONG, SERVER, EMPTY, PARSE }

class AiException(val kind: AiErrorKind) : Exception(kind.name)
