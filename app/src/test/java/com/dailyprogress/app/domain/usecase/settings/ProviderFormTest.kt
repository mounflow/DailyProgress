package com.dailyprogress.app.domain.usecase.settings

import com.dailyprogress.app.domain.model.ProviderPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 编辑服务商的表单：哪些没填对、预设怎么换、模型怎么加减（纯函数） */
class ProviderFormTest {
    @Test fun `a new provider needs a name, an https address, a key and a model`() {
        val empty = ProviderForm()
        assertEquals(
            listOf(
                ProviderField.NAME to "名称不能为空", ProviderField.BASE_URL to "Base URL 必须以 https:// 开头", ProviderField.API_KEY to "请填写 API Key", ProviderField.MODELS to "至少添加一个模型",
            ),
            empty.problems(),
        )
        assertFalse(empty.valid)
        // 名称只有空白也是没填
        assertEquals(ProviderField.NAME to "名称不能为空", ProviderForm(name = "  ", baseUrl = "https://a.example/v1", apiKey = "sk-test-1", models = listOf("m1")).problems().first())
        // 只有 http 的不行；地址前后有空格先去掉再判
        assertEquals(listOf(ProviderField.BASE_URL to "Base URL 必须以 https:// 开头"), ProviderForm(name = "甲", baseUrl = "http://a.example/v1", apiKey = "sk-test-1", models = listOf("m1")).problems())
        assertEquals(listOf(ProviderField.BASE_URL to "Base URL 必须以 https:// 开头"), ProviderForm(name = "甲", baseUrl = "  ", apiKey = "sk-test-1", models = listOf("m1")).problems())
        // https:// 后面什么都没有的也不行
        assertEquals(listOf(ProviderField.BASE_URL to "Base URL 必须以 https:// 开头"), ProviderForm(name = "甲", baseUrl = "https://", apiKey = "sk-test-1", models = listOf("m1")).problems())
        assertEquals(listOf(ProviderField.BASE_URL to "Base URL 必须以 https:// 开头"), ProviderForm(name = "甲", baseUrl = "https:///v1", apiKey = "sk-test-1", models = listOf("m1")).problems())
        assertTrue(ProviderForm(name = "甲", baseUrl = " https://a.example/v1 ", apiKey = " sk-test-1 ", models = listOf("m1")).valid)
        // 密钥只有空白不算填了
        assertEquals(listOf(ProviderField.API_KEY to "请填写 API Key"), ProviderForm(name = "甲", baseUrl = "https://a.example/v1", apiKey = "  ", models = listOf("m1")).problems())
    }

    @Test fun `an existing provider keeps its stored key when the field is left empty`() {
        val existing = ProviderForm(name = "甲", baseUrl = "https://a.example/v1", models = listOf("m1"), isNew = false, storedKeyUsable = true)
        assertTrue(existing.valid)
        // 想换密钥就填一个新的，照样可以
        assertTrue(existing.copy(apiKey = "sk-test-new").valid)
    }

    @Test fun `a stored key that cannot be read any more has to be entered again`() {
        // Review Focus 5：换机恢复以后密钥解不开
        val broken = ProviderForm(name = "甲", baseUrl = "https://a.example/v1", models = listOf("m1"), isNew = false, storedKeyUsable = false)
        assertEquals(listOf(ProviderField.API_KEY to "请填写 API Key"), broken.problems())
        assertTrue(broken.copy(apiKey = "sk-test-new").valid)
    }

    @Test fun `choosing a preset fills the name and address`() {
        // 都是空的：换过来
        val fresh = ProviderForm(apiKey = "sk-test-1")
        assertEquals(fresh.copy(name = "DeepSeek", baseUrl = "https://api.deepseek.com"), ProviderForms.choosePreset(fresh, ProviderPreset.DEEPSEEK))
        // 名称已经是自己的：名称留着，只换地址
        val own = ProviderForm(name = "我的中转", baseUrl = "https://api.minimaxi.com/v1", apiKey = "sk-test-1", models = listOf("m1"))
        assertEquals(own.copy(baseUrl = "https://api.deepseek.com"), ProviderForms.choosePreset(own, ProviderPreset.DEEPSEEK))
        // 名称还是另一家预设的：跟着换成这一家
        val other = ProviderForm(name = "MiniMax", baseUrl = "", apiKey = "sk-test-1")
        assertEquals(other.copy(name = "DeepSeek", baseUrl = "https://api.deepseek.com"), ProviderForms.choosePreset(other, ProviderPreset.DEEPSEEK))
        // 换到一半再换：名称和地址都还是上一家的
        val moved = ProviderForms.choosePreset(fresh, ProviderPreset.MINIMAX)
        assertEquals(moved.copy(name = "智谱 GLM", baseUrl = "https://open.bigmodel.cn/api/paas/v4"), ProviderForms.choosePreset(moved, ProviderPreset.ZHIPU))
    }

    @Test fun `models are unique and the first one is the default`() {
        var form = ProviderForms.addModel(ProviderForm(), "  m2 ")
        assertEquals(listOf("m2"), form.models)
        assertEquals("m2", form.defaultModel)
        form = ProviderForms.addModel(form, "m1")
        assertEquals(listOf("m2", "m1"), form.models)
        assertEquals("第一个加的是默认模型", "m2", form.defaultModel)
        assertEquals("重复的不要", form, ProviderForms.addModel(form, " m1 "))
        assertEquals("空白的不要", form, ProviderForms.addModel(form, "   "))
        // 删空了以后再加：新的是默认
        form = ProviderForms.removeModel(ProviderForms.removeModel(form, "m2"), "m1")
        assertEquals(emptyList<String>(), form.models)
        assertNull(form.defaultModel)
        form = ProviderForms.addModel(form, "m3")
        assertEquals("m3", form.defaultModel)
    }

    @Test fun `removing the default model passes it to the next one`() {
        val first = ProviderForms.removeModel(ProviderForm(models = listOf("a", "b", "c"), defaultModel = "a"), "a")
        assertEquals(listOf("b", "c"), first.models)
        assertEquals("b", first.defaultModel)
        val other = ProviderForms.removeModel(ProviderForm(models = listOf("a", "b", "c"), defaultModel = "b"), "a")
        assertEquals(listOf("b", "c"), other.models)
        assertEquals("b", other.defaultModel)
        // 删到没有为止
        val gone = ProviderForms.removeModel(ProviderForm(models = listOf("b"), defaultModel = "b"), "b")
        assertEquals(emptyList<String>(), gone.models)
        assertNull(gone.defaultModel)
    }

    @Test fun `the preset is recognised from the address`() {
        assertEquals(ProviderPreset.DEEPSEEK, ProviderForm(name = "随便叫什么都行", baseUrl = "https://api.deepseek.com").preset)
        assertEquals(ProviderPreset.ZHIPU, ProviderForm(baseUrl = " https://open.bigmodel.cn/api/paas/v4/ ").preset)
        assertNull(ProviderForm(baseUrl = "https://api.deepseek.com/v1").preset)
        assertNull(ProviderForm(baseUrl = "").preset)
    }

    @Test fun `an address with a space, a broken host or port, or a query is not an https address`() {
        fun baseUrl(url: String) = ProviderForm(name = "甲", baseUrl = url, apiKey = "sk-test-1", models = listOf("m1")).problems()
        val message = ProviderField.BASE_URL to "Base URL 必须以 https:// 开头"
        val wrong = listOf(
            "https://a b/v1", "https://a.example/v 1", "https://a.exa\nmple/v1", "https://a.example:abc/v1",
            "https://a.example:/v1", "https://a.example:0/v1", "https://a.example:99999/v1", "https://[::1/v1",
            "https://[::1]x/v1", "https://-a.example/v1", "https://a..example/v1", "https://a_b.example/v1",
            "https://a.example/v1?x=1", "https://a.example/v1#top", "https://user@a.example/v1",
        )
        for (url in wrong) assertEquals(url, listOf(message), baseUrl(url))
        val right = listOf(
            "https://a.example/v1", "https://a.example", "https://a.example:8443/v1", "https://[::1]:8443/v1",
            "https://localhost:11434/v1", "https://api.x-y.example.com/v1", "https://例子.测试/v1",
        )
        for (url in right) assertEquals(url, emptyList<Pair<ProviderField, String>>(), baseUrl(url))
    }

    @Test fun `a model in the list can be made the default, one that is not is ignored`() {
        val form = ProviderForm(name = "甲", baseUrl = "https://a.example/v1", apiKey = "sk-test-1", models = listOf("m1", "m2"), defaultModel = "m1")
        assertEquals("m2", ProviderForms.setDefaultModel(form, "m2").defaultModel)
        assertEquals(form, ProviderForms.setDefaultModel(form, "m3"))
    }
}
