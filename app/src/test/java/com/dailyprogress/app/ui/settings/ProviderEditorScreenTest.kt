package com.dailyprogress.app.ui.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.dailyprogress.app.domain.model.ProviderPreset
import com.dailyprogress.app.domain.usecase.settings.ProviderForm
import com.dailyprogress.app.ui.assertColour
import com.dailyprogress.app.ui.textColorOf
import com.dailyprogress.app.ui.theme.DailyProgressTheme
import com.dailyprogress.app.ui.theme.LightColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
class ProviderEditorScreenTest {
    @get:Rule val compose = createComposeRule()

    private class Recorder {
        var back = 0
        var toggleKey = 0
        var startAdding = 0
        var added = 0
        var test = 0
        var save = 0
        var requestDelete = 0
        var cancelDelete = 0
        var delete = 0
        val presets = mutableListOf<ProviderPreset>()
        val names = mutableListOf<String>()
        val urls = mutableListOf<String>()
        val keys = mutableListOf<String>()
        val newModels = mutableListOf<String>()
        val removed = mutableListOf<String>()
        var fetchModels = 0
        val selectedDefault = mutableListOf<String>()
        val fetchedAdded = mutableListOf<String>()
        var closeModels = 0
    }

    /**
     * 把界面画出来。外面改 [holder] 里的 state，界面跟着变；输入进去的字记在 [recorder] 里，也照实写回去
     * （和真的 view model 一样，不然输入框发现字没进去，会再回调一次把它清掉）
     */
    private inner class Shown(initial: ProviderEditorUiState) {
        val holder = mutableStateOf(initial)
        val state: ProviderEditorUiState get() = holder.value
        val recorder = Recorder()
        fun echo(form: ProviderForm) { holder.value = holder.value.copy(form = form) }
        fun set(state: ProviderEditorUiState) { holder.value = state }
        fun actions() = ProviderEditorActions(
            onBack = { recorder.back++ }, onPreset = { recorder.presets += it },
            onNameChange = { recorder.names += it; echo(state.form.copy(name = it)) },
            onBaseUrlChange = { recorder.urls += it; echo(state.form.copy(baseUrl = it)) },
            onKeyChange = { recorder.keys += it; echo(state.form.copy(apiKey = it)) },
            onToggleKey = { recorder.toggleKey++ },
            onNewModelChange = { recorder.newModels += it; holder.value = holder.value.copy(newModel = it) },
            onStartAddingModel = { recorder.startAdding++ }, onAddModel = { recorder.added++ },
            onRemoveModel = { recorder.removed += it },
            onSelectDefaultModel = { recorder.selectedDefault += it },
            onFetchModels = { recorder.fetchModels++ }, onAddFetchedModel = { recorder.fetchedAdded += it },
            onCloseModels = { recorder.closeModels++ }, onTest = { recorder.test++ }, onSave = { recorder.save++ },
            onRequestDelete = { recorder.requestDelete++ }, onCancelDelete = { recorder.cancelDelete++ }, onDelete = { recorder.delete++ },
        )
    }

    private fun show(shown: Shown) {
        compose.setContent { DailyProgressTheme { ProviderEditorContent(shown.holder.value, shown.actions()) } }
    }

    private fun newPage() = Shown(ProviderEditorUiState(loading = false)).also { show(it) }

    /** 空的输入框 */
    private fun assertEmpty(tag: String) = compose.onNodeWithTag(tag).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))

    private fun valid() = ProviderEditorUiState(
        form = ProviderForm(
            name = "DeepSeek", baseUrl = "https://api.deepseek.com", apiKey = "sk-test-123", models = listOf("deepseek-chat", "deepseek-reasoner"), defaultModel = "deepseek-chat",
        ),
        loading = false,
    )

    /** 已经存过的一家：密钥框是空的，库里那个还能用 */
    private fun existing() = valid().copy(form = valid().form.copy(apiKey = "", isNew = false, storedKeyUsable = true))

    @Test fun `a new provider shows the presets, the fields and a disabled save`() {
        val page = newPage()
        compose.onNodeWithTag("page-provider-editor").assertIsDisplayed()
        compose.onNodeWithText("编辑服务商").assertIsDisplayed()
        for (preset in ProviderPreset.entries) {
            compose.onNodeWithTag("provider-preset-${preset.name}").assertIsDisplayed().assertIsNotSelected()
            compose.onNodeWithText(preset.label, substring = false).assertIsDisplayed()
        }
        for (tag in listOf("provider-name", "provider-base-url", "provider-key")) {
            compose.onNodeWithTag(tag).assertIsDisplayed()
            assertEmpty(tag)
        }
        compose.onNodeWithText("API Key · 加密保存").assertIsDisplayed()
        compose.onNodeWithText("模型 · 星号是默认模型").assertIsDisplayed()
        compose.onNodeWithText("只会保存在这台手机上").assertIsDisplayed()
        compose.onNodeWithText("已保存，不改动就留空").assertDoesNotExist()
        compose.onNodeWithTag("provider-add-model").assertIsDisplayed()
        compose.onNodeWithTag("provider-model-input").assertDoesNotExist()
        compose.onNodeWithTag("provider-save").assertIsNotEnabled()
        compose.onNodeWithTag("provider-delete").assertDoesNotExist()
        // 能点的小标签：看着 36dp 高，能点的地方不小于 48dp
        for (tag in listOf("provider-preset-ZHIPU", "provider-add-model")) {
            val area = compose.onNodeWithTag(tag).getBoundsInRoot()
            assertTrue("$tag 的触摸区不到 48dp：$area", area.right - area.left >= 48.dp - 0.5.dp && area.bottom - area.top >= 48.dp - 0.5.dp)
        }
        compose.onNodeWithTag("provider-test").assertIsNotEnabled()
        compose.onNodeWithTag("provider-test-result").assertDoesNotExist()
        // 输进去的字、点的按钮都交给外面
        compose.onNodeWithTag("provider-preset-ZHIPU").performClick()
        compose.onNodeWithTag("provider-name").performTextInput("甲")
        compose.onNodeWithTag("provider-base-url").performTextInput("https://a.example/v1")
        compose.onNodeWithTag("provider-key").performTextInput("sk-test-1")
        compose.onNodeWithTag("provider-key-eye").performClick()
        compose.onNodeWithTag("provider-add-model").performClick()
        compose.onNodeWithContentDescription("返回").performClick()
        val r = page.recorder
        assertEquals(listOf(ProviderPreset.ZHIPU), r.presets)
        assertEquals(listOf("甲"), r.names)
        assertEquals(listOf("https://a.example/v1"), r.urls)
        assertEquals(listOf("sk-test-1"), r.keys)
        assertEquals(1, r.toggleKey)
        assertEquals(1, r.startAdding)
        assertEquals(1, r.back)
        // 输入框里看得到输进去的字；密钥是遮盖着的
        compose.onNodeWithTag("provider-name").assertTextEquals("甲")
        compose.onNodeWithTag("provider-key").assertTextEquals("•".repeat("sk-test-1".length))
    }

    @Test fun `errors appear under their fields`() {
        val page = newPage()
        for ((field, text) in listOf(
            "NAME" to "名称不能为空", "BASE_URL" to "Base URL 必须以 https:// 开头", "API_KEY" to "请填写 API Key", "MODELS" to "至少添加一个模型",
        )) {
            val line = compose.onNodeWithTag("provider-error-$field")
            line.assertIsDisplayed().assertTextEquals(text)
            assertColour(LightColors.error, textColorOf(line), text)
        }
        // 那一项的标签也是红的
        for (label in listOf("名称", "Base URL", "API Key · 加密保存", "模型 · 星号是默认模型")) {
            assertColour(LightColors.error, textColorOf(compose.onNodeWithText(label, substring = false)), label)
        }
        // 填好一项，那一项的红字就没有了，标签也不再是红的
        page.set(page.state.copy(form = page.state.form.copy(name = "DeepSeek", baseUrl = "https://api.deepseek.com/")))
        compose.onNodeWithTag("provider-error-NAME").assertDoesNotExist()
        compose.onNodeWithTag("provider-error-BASE_URL").assertDoesNotExist()
        compose.onNodeWithTag("provider-error-API_KEY").assertIsDisplayed()
        assertColour(LightColors.onSurfaceVariant, textColorOf(compose.onNodeWithText("名称", substring = false)), "名称")
        // 地址正好是一家的预设（末尾多一个斜杠也算）：那一个小标签是选中的
        compose.onNodeWithTag("provider-preset-DEEPSEEK").assertIsSelected()
        compose.onNodeWithTag("provider-preset-MINIMAX").assertIsNotSelected()
        compose.onNodeWithTag("provider-save").assertIsNotEnabled()
    }

    @Test fun `the key can be shown and hidden`() {
        val page = Shown(valid()).also { show(it) }
        // 默认遮盖着
        compose.onNodeWithTag("provider-key").assertTextEquals("•".repeat("sk-test-123".length))
        compose.onNodeWithTag("provider-key-eye").assertTextEquals("显示").performClick()
        assertEquals(1, page.recorder.toggleKey)
        page.set(page.state.copy(showKey = true))
        compose.onNodeWithTag("provider-key").assertTextEquals("sk-test-123")
        compose.onNodeWithTag("provider-key-eye").assertTextEquals("隐藏")
        // 遮盖不遮盖都照常能输入
        compose.onNodeWithTag("provider-key").performTextReplacement("sk-test-new")
        assertEquals(listOf("sk-test-new"), page.recorder.keys)
        compose.onNodeWithTag("provider-key").assertTextEquals("sk-test-new")
    }

    @Test fun `models can be added and removed and the first is the default`() {
        val page = Shown(valid().copy(addingModel = false)).also { show(it) }
        val isDefault = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "默认模型")
        compose.onNodeWithTag("provider-model-deepseek-chat").assertIsDisplayed().assert(isDefault).assertTextEquals("deepseek-chat")
        compose.onNodeWithTag("provider-model-deepseek-reasoner").assertIsDisplayed().assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        // 移除的叉：读屏听得出是移除哪一个，能点的地方不小于 48dp
        compose.onNodeWithTag("provider-model-remove-deepseek-reasoner").assertContentDescriptionEquals("移除deepseek-reasoner").performClick()
        assertEquals(listOf("deepseek-reasoner"), page.recorder.removed)
        val remove = compose.onNodeWithTag("provider-model-remove-deepseek-chat").getBoundsInRoot()
        assertTrue("移除的叉触摸区不到 48dp：$remove", remove.right - remove.left >= 48.dp - 0.5.dp && remove.bottom - remove.top >= 48.dp - 0.5.dp)
        // 加模型：先点“添加模型”，输入框和“添加”才出来
        compose.onNodeWithTag("provider-model-input").assertDoesNotExist()
        compose.onNodeWithTag("provider-add-model").assertIsDisplayed().performClick()
        assertEquals(1, page.recorder.startAdding)
        compose.onNodeWithTag("provider-model-input").assertDoesNotExist()
        page.set(page.state.copy(addingModel = true, form = page.state.form.copy(models = listOf("deepseek-chat"))))
        compose.onNodeWithTag("provider-model-deepseek-reasoner").assertDoesNotExist()
        compose.onNodeWithTag("provider-model-add").assertIsNotEnabled()
        compose.onNodeWithTag("provider-model-input").performTextInput(" gpt ")
        compose.onNodeWithTag("provider-model-add").assertIsEnabled().performClick()
        assertEquals(listOf(" gpt "), page.recorder.newModels)
        assertEquals(1, page.recorder.added)
    }

    @Test fun `the test result is shown in the right colour`() {
        val page = Shown(valid().copy(testResult = "连接成功，用时 1.2 秒")).also { show(it) }
        val ok = compose.onNodeWithTag("provider-test-result")
        ok.assertTextEquals("连接成功，用时 1.2 秒")
        assertColour(LightColors.primary, textColorOf(ok), "连接成功")
        compose.onNodeWithTag("provider-test").assertIsEnabled().performClick()
        assertEquals(1, page.recorder.test)
        page.set(page.state.copy(testResult = "API Key 无效", testFailed = true))
        val failed = compose.onNodeWithTag("provider-test-result")
        failed.assertTextEquals("API Key 无效")
        assertColour(LightColors.error, textColorOf(failed), "出错")
        // 测试进行中：按钮点不了，也不存
        page.set(page.state.copy(testResult = null, testing = true))
        compose.onNodeWithText("正在测试…").assertIsDisplayed()
        compose.onNodeWithTag("provider-test-result").assertDoesNotExist()
        compose.onNodeWithTag("provider-test").assertIsNotEnabled()
        compose.onNodeWithTag("provider-save").assertIsNotEnabled()
        // 表单没填全：不能测
        page.set(valid().copy(form = valid().form.copy(apiKey = "")))
        compose.onNodeWithText("正在测试…").assertDoesNotExist()
        compose.onNodeWithTag("provider-test").assertIsNotEnabled()
    }

    @Test fun `deleting asks first`() {
        val page = Shown(existing()).also { show(it) }
        compose.onNodeWithTag("confirm-dialog").assertDoesNotExist()
        compose.onNodeWithTag("provider-delete").assertIsEnabled().performClick()
        assertEquals(1, page.recorder.requestDelete)
        page.set(page.state.copy(confirmDelete = true))
        compose.onNodeWithText("删除这个服务商？").assertIsDisplayed()
        compose.onNodeWithText("删除后不能恢复。").assertIsDisplayed()
        compose.onNodeWithTag("confirm-ok").assertTextEquals("删除")
        assertColour(LightColors.error, textColorOf(compose.onNodeWithTag("confirm-ok")), "删除是红字")
        compose.onNodeWithTag("confirm-cancel").performClick()
        assertEquals(1, page.recorder.cancelDelete)
        compose.onNodeWithTag("confirm-ok").performClick()
        assertEquals(1, page.recorder.delete)
    }

    @Test fun `an existing provider has a delete button and no key`() {
        val page = Shown(existing()).also { show(it) }
        compose.onNodeWithText("已保存，不改动就留空").assertIsDisplayed()
        assertEmpty("provider-key")
        compose.onNodeWithTag("provider-error-API_KEY").assertDoesNotExist()
        compose.onNodeWithText("只会保存在这台手机上").assertDoesNotExist()
        compose.onNodeWithTag("provider-delete").assertIsDisplayed()
        compose.onNodeWithTag("provider-save").assertIsEnabled().performClick()
        assertEquals(1, page.recorder.save)
        // 密钥解不开了（Review Focus 5）：要重新填，存不了
        page.set(page.state.copy(form = page.state.form.copy(storedKeyUsable = false)))
        compose.onNodeWithText("密钥读不出来，请重新输入").assertIsDisplayed()
        compose.onNodeWithTag("provider-error-API_KEY").assertIsDisplayed()
        compose.onNodeWithText("已保存，不改动就留空").assertDoesNotExist()
        compose.onNodeWithTag("provider-save").assertIsNotEnabled()
    }

    @Test fun `models offered by the provider can be fetched and added from a sheet`() {
        val page = Shown(valid()).also { show(it) }
        compose.onNodeWithTag("provider-fetch-models").assertIsDisplayed().performClick()
        assertEquals(1, page.recorder.fetchModels)
        // 正在获取：按钮换成一句话
        page.set(page.state.copy(fetchingModels = true))
        compose.onNodeWithText("正在获取…").assertIsDisplayed()
        compose.onNodeWithTag("provider-fetch-models").assertDoesNotExist()
        // 没成：红字在模型那一行下面
        page.set(page.state.copy(fetchingModels = false, modelsProblem = "网络连接失败"))
        compose.onNodeWithTag("provider-models-problem").assertTextEquals("网络连接失败")
        // 拿到了：弹层里列出服务商的模型；表单里已经有的标“已添加”、点不动，别的点一下加进来
        page.set(page.state.copy(modelsProblem = null, fetchedModels = listOf("deepseek-chat", "deepseek-v4-pro")))
        compose.onNodeWithTag("provider-models-sheet-title").assertTextEquals("服务商的模型")
        compose.onNodeWithTag("provider-fetched-deepseek-chat").assertIsDisplayed().assertIsNotEnabled().performClick()
        assertTrue(page.recorder.fetchedAdded.isEmpty())
        compose.onNodeWithTag("provider-fetched-deepseek-v4-pro").assertIsEnabled().performClick()
        assertEquals(listOf("deepseek-v4-pro"), page.recorder.fetchedAdded)
        compose.onNodeWithText("已添加").assertIsDisplayed()
    }

    @Test fun `tapping a model chip makes it the default`() {
        val page = Shown(valid()).also { show(it) }
        val isDefault = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "默认模型")
        compose.onNodeWithTag("provider-model-deepseek-reasoner").assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(listOf("deepseek-reasoner"), page.recorder.selectedDefault)
        // 已经是默认的那颗再点不重复设
        compose.onNodeWithTag("provider-model-deepseek-chat").performClick()
        assertEquals(listOf("deepseek-reasoner"), page.recorder.selectedDefault)
        // 整颗标签能点的地方有 48dp 高
        val bounds = compose.onNodeWithTag("provider-model-deepseek-reasoner").getBoundsInRoot()
        assertTrue("标签触摸区不到 48dp：$bounds", bounds.bottom - bounds.top >= 48.dp - 0.5.dp)
        // 换了默认以后星号跟着走
        page.set(page.state.copy(form = page.state.form.copy(defaultModel = "deepseek-reasoner")))
        compose.onNodeWithTag("provider-model-deepseek-reasoner").assert(isDefault)
        compose.onNodeWithTag("provider-model-deepseek-chat").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
        // 点移除的叉还是只移除，不当成设为默认
        compose.onNodeWithTag("provider-model-remove-deepseek-chat").performClick()
        assertEquals(listOf("deepseek-chat"), page.recorder.removed)
        assertEquals(listOf("deepseek-reasoner"), page.recorder.selectedDefault)
    }
}
