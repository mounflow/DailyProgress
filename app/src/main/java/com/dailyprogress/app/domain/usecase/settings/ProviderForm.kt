package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.domain.model.ProviderPreset

/** 编辑服务商的哪一项 */
enum class ProviderField { NAME, BASE_URL, API_KEY, MODELS }

/**
 * 编辑服务商的表单（设计 4.10）。界面只拿着这一次新填的密钥 [apiKey]：空白表示不改。
 * 新建的一家、或者原来存的密钥已经解不开（[storedKeyUsable] = false，换机恢复以后），必须重新填。
 */
data class ProviderForm(
    val name: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val models: List<String> = emptyList(),
    val defaultModel: String? = null,
    val isNew: Boolean = true,
    val storedKeyUsable: Boolean = false,
) {
    /** 哪一项不对、怎么说，按表单从上到下的顺序 */
    fun problems(): List<Pair<ProviderField, String>> = buildList {
        if (name.isBlank()) add(ProviderField.NAME to "名称不能为空")
        if (!isHttps(baseUrl)) add(ProviderField.BASE_URL to "Base URL 必须以 https:// 开头")
        if (apiKey.isBlank() && (isNew || !storedKeyUsable)) add(ProviderField.API_KEY to "请填写 API Key")
        if (models.isEmpty()) add(ProviderField.MODELS to "至少添加一个模型")
    }

    val valid: Boolean get() = problems().isEmpty()

    /** 地址正好是哪一家的预设（末尾多一个斜杠、首尾的空白都不算） */
    val preset: ProviderPreset? get() = ProviderPreset.entries.firstOrNull { it.baseUrl == baseUrl.trim().trimEnd('/') }

    companion object {
        private const val HTTPS = "https://"
        val HOST_LABEL = Regex("^[\\p{L}\\p{N}]([\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?$")
        val IPV6 = Regex("^\\[[0-9A-Fa-f:.]+]$")

        /**
         * 必须以 https:// 开头，后面还得是一个完整的地址：主机名（或 [IPv6]）、可选的端口、可选的路径。
         * 空白、控制字符、问号、井号、用户名都不行：后面还要拼上 /chat/completions 交给 OkHttp，
         * 不拦下来它会在测试连接时抛 IllegalArgumentException。错误提示和原来一样。
         */
        fun isHttps(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith(HTTPS)) return false
            if (trimmed.any { it <= ' ' || it == '\u007f' || it == '?' || it == '#' }) return false
            val authority = trimmed.substring(HTTPS.length).substringBefore('/')
            if (authority.isEmpty() || '@' in authority) return false
            val host: String
            val port: String?
            if (authority.startsWith("[")) {
                val close = authority.indexOf(']')
                if (close < 0) return false
                host = authority.substring(0, close + 1)
                val after = authority.substring(close + 1)
                port = when {
                    after.isEmpty() -> null
                    after.startsWith(":") -> after.substring(1)
                    else -> return false
                }
            } else {
                val colon = authority.indexOf(':')
                host = if (colon < 0) authority else authority.substring(0, colon)
                port = if (colon < 0) null else authority.substring(colon + 1)
            }
            val hostOk = if (host.startsWith("[")) IPV6.matches(host) else host.isNotEmpty() && host.split('.').all { HOST_LABEL.matches(it) }
            if (!hostOk) return false
            if (port != null) {
                if (port.isEmpty() || port.length > 5 || !port.all { it in '0'..'9' }) return false
                val number = port.toIntOrNull() ?: return false
                if (number !in 1..65535) return false
            }
            return true
        }
    }
}

object ProviderForms {
    /**
     * 选了一个预设：名称和地址是空的、或者还是另一家预设的，才换成这一家的。
     * 用户自己起的名称、自己填的地址留着；密钥和模型不动。
     */
    fun choosePreset(form: ProviderForm, preset: ProviderPreset): ProviderForm {
        val others = ProviderPreset.entries - preset
        val name = form.name.trim().takeIf { it.isNotEmpty() && others.none { other -> other.label == it } } ?: preset.label
        val baseUrl = form.baseUrl.trim().takeIf { it.isNotEmpty() && others.none { other -> other.baseUrl == it } } ?: preset.baseUrl
        return form.copy(name = name, baseUrl = baseUrl)
    }

    /** 去掉首尾空白；空的、重复的不要；第一个加的就是默认模型 */
    fun addModel(form: ProviderForm, name: String): ProviderForm {
        val clean = name.trim()
        if (clean.isEmpty() || clean in form.models) return form
        val models = form.models + clean
        return form.copy(models = models, defaultModel = form.defaultModel?.takeIf { it in models } ?: clean)
    }

    /** 把已在列表里的一个模型设为默认模型；不在列表里的不动 */
    fun setDefaultModel(form: ProviderForm, name: String): ProviderForm =
        if (name in form.models) form.copy(defaultModel = name) else form

    /** 删掉的是默认模型时，剩下的第一个当默认；删光了就没有默认模型 */
    fun removeModel(form: ProviderForm, name: String): ProviderForm {
        val left = form.models - name
        return form.copy(models = left, defaultModel = form.defaultModel?.takeIf { it in left } ?: left.firstOrNull())
    }
}
