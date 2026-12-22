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

    private companion object {
        const val HTTPS = "https://"

        /** 必须以 https:// 开头，后面还得有主机名（"https://"、"https:///v1" 都不算地址） */
        fun isHttps(url: String): Boolean {
            val trimmed = url.trim()
            if (!trimmed.startsWith(HTTPS)) return false
            val first = trimmed.getOrNull(HTTPS.length) ?: return false
            return first != '/' && !first.isWhitespace()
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

    /** 删掉的是默认模型时，剩下的第一个当默认；删光了就没有默认模型 */
    fun removeModel(form: ProviderForm, name: String): ProviderForm {
        val left = form.models - name
        return form.copy(models = left, defaultModel = form.defaultModel?.takeIf { it in left } ?: left.firstOrNull())
    }
}
