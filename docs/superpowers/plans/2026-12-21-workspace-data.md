# 工作区与数据 实现计划（二）

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 做出 PRD 第 6 节（工作区：记录、成果、搜索、可能相关、找相关记录、导出、回收站）和第 8.2、8.3、9 节（设置里的数据、关于、导出与导入），全部在“没有配置 AI”的状态下可用。

**Architecture:** 数据层加三个仓库（记录、成果、对话）和一个 DataStore 里的草稿，数据库不加表不加列（九张表早就在版本 1 里，只补 DAO）。本机匹配（搜索、相关记录打分、高亮）是 `domain/workspace` 下的纯函数，一次取出全部未删除的记录在内存里算。新页面在 `ui/workspace`、`ui/settings`，沿用“界面细化”的公共控件。可序列化的类型放新的纯 Kotlin 模块 `:model`。AI 的部分（对话、整理、复盘、服务商设置、AI 入口）不在这份计划里，在计划（三）。

**Tech Stack:** 同以前，另外加：Kotlin 序列化运行库 1.13.0、`org.jetbrains.kotlin.jvm` 和 `org.jetbrains.kotlin.plugin.serialization`（都是 2.5.0，只用在 `:model`）、`androidx.datastore:datastore-preferences` 1.3.0。2026-12-21 在一次性工程里验证过这些在本机镜像下能解析、能编译运行。

**Spec:** `docs/superpowers/specs/2026-12-21-workspace-ai-design.md`（下面叫“设计文档”；本计划用到第 1、3、4、5 节和决定 7、8、11–14、16、17、23）。

## Global Constraints

- **PRD 第 6、8.2、8.3、9 节是硬规则**：文案原样照抄（下面各任务里引号里的字），数量和上限一个不改。
- **数据库不动。** 不加表、不加列、版本还是 1；`app/schemas/com.dailyprogress.app.data.db.AppDatabase/1.json` 一个字节都不能变（任务 2 结束时 `git diff --stat` 确认）。AI 提取的关键词不落库。
- **`@Serializable` 只能出现在 `:model`**（`model/src/main/kotlin/com/dailyprogress/app/model/`）。`:app` 不应用序列化插件，只用运行库：简单的字符串列表用 `ListSerializer(String.serializer())`，`Attachment` 这类类型用 `:model` 里生成的 `serializer()`。
- **包的依赖方向**（`ArchitectureBoundaryTest` 守着）：`ui` 不 import `data`；`domain` 只 import `kotlin.`、`kotlinx.coroutines.`、`java.`、`javax.`、自己的包和 `com.dailyprogress.app.model.`（任务 2 把这一条加进测试）；`data` 不 import `ui`、`di`。
- **颜色、字号、圆角、尺寸只用令牌**；页面里不写十六进制色值。可点的东西触摸区不小于 48dp。装饰性的图标 `contentDescription = null`。
- **本机匹配不写 SQL**：全部在 Kotlin 里对 `List<WorkspaceEntry>` 做，在 `computeDispatcher` 上算。界面输入后 200 毫秒再搜，草稿输入后 500 毫秒再存。
- **真机上只看不改**：手机里是用户的真实数据，不在上面造记录。有数据的页面用 Robolectric 渲染成图片来看。
- 路径约定：`…/` 代表 `app/src/main/java/com/dailyprogress/app/` 或 `app/src/test/java/com/dailyprogress/app/`。测试辅助在 `…/testutil/`（`Fixtures.d("2026-12-19")`、`MutableClock`、`MainDispatcherRule`、`createTestContainer(clock)`）。
- 界面测试的写法同以前的计划：Robolectric + `createComposeRule()`，类上「注解三行」：

  ```kotlin
  @RunWith(RobolectricTestRunner::class)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  @Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
  ```

  ViewModel 测试：类上 `@RunWith(RobolectricTestRunner::class)`，`@get:Rule val main = MainDispatcherRule()`，测试体 `runTest(main.dispatcher)`，虚拟时间里用 `advanceTimeBy(毫秒)` 推进防抖。判断文字完整显示用 `assertTextWhole` / `fitsOnOneLine`（`…/ui/Pixels.kt`）。本计划没写 import；按现有测试的写法补。
- **命令**（都在 `/home/lxk/DailyProgress` 下，一定套 `timeout`，输出重定向到文件）：

  「单类命令」（`<匹配>` 可以写多个 `--tests`）：

  ```bash
  cd /home/lxk/DailyProgress && timeout 900 ./gradlew :app:testDebugUnitTest --tests "<匹配>" --rerun > /tmp/wsd.log 2>&1; echo "exit=$?"; grep -E '^e: |FAILED|tests completed|BUILD ' /tmp/wsd.log | sed 's/^e: file:\/\/\/home\/lxk\/DailyProgress\///' | cut -c1-230 | sort -u | head -30; python3 /tmp/show.py <类名…>
  ```

  「全套命令」（`:model` 和 `:app` 一起）：

  ```bash
  cd /home/lxk/DailyProgress && timeout 900 ./gradlew :model:test :app:testDebugUnitTest --rerun > /tmp/wsd-all.log 2>&1; echo "exit=$?"; python3 /tmp/show.py | tail -3
  ```

  起点：54 个类、408 个用例、0 失败。每个任务结束时 `failed=0`。
- **提交**：每个任务一个提交，说明用中文（如“工作区：记录的数据层”）。没有远程，不推送。
- **RED 的做法**：新类型的测试第一次跑是编译失败（找不到符号），这就算红；写完变绿以后，对有分支的逻辑（校验、打分、截断、回滚）做一次临时改动（把判断反过来）确认测试真的会红，再还原。
- 每个任务的步骤都是同一个样子，下面只在任务里写它特有的东西：

  - [ ] 写这个任务的测试 → 用单类命令跑，确认红
  - [ ] 实现 → 单类命令变绿；有分支的逻辑做一次临时改动确认测试会红
  - [ ] 全套命令全绿 → 台账记一行 → 提交

## Review Focus

1. **标题只有空白、正文开头是空行**（PRD 6.2“用正文第一行代替”）：显示用的标题要取第一行有字的行，保存时空白标题存空 → `EntryRulesTest`（任务 1）。
2. **搜索框里只有空白，或关键词里有 `(`
   `[` `%` `*` 这类符号**：空白等于没搜；符号当普通文字 → `EntryMatcherTest`（任务 3）。
3. **导入的文件结构对、但里面的引用是断的，或写一半出错**：前者“文件无法识别”，后者整体回滚，两种情况下原有数据都不变 → `BackupCodecTest`、`BackupUseCasesTest`（任务 10）。
4. **删除时间恰好 30 天**：这次不清，再早一点就清；启动时清理出错不能拖垮启动 → `TrashUseCasesTest`（任务 9）。
5. **1.3 倍字体下工作区一行里的标题、日期、“成果 n”**：标题用省略号，日期和“成果 n”不裁字 → `WorkspaceScreenTest`（任务 5）。

## File Structure

| 位置 | 负责什么 |
|---|---|
| `model/`（新模块，包 `com.dailyprogress.app.model`） | 可序列化的类型：`Attachment`（任务 2）、`EntryDraft`（任务 4）、备份的 `BackupData` 和八个行类型（任务 10） |
| `…/domain/model/Workspace.kt`、`Artifact.kt` | 记录、成果、对话、消息的领域模型和记录的规则 |
| `…/domain/workspace/` | 纯函数：技术词、本机匹配（`Terms`、`EntryMatcher`）、Markdown 模板（`EntryMarkdown`、`WorkspaceMarkdown`） |
| `…/domain/repository/` | `WorkspaceRepository`、`ArtifactRepository`、`ConversationRepository`、`AppSettingsRepository` |
| `…/domain/usecase/workspace/`、`…/usecase/settings/` | 观察和操作的用例 |
| `…/data/db/dao/WorkspaceDao.kt`、`AiDao.kt`，`…/data/repository/`、`…/data/prefs/`、`…/data/export/` | 仓库实现、DataStore、备份的读写 |
| `…/ui/workspace/` | 工作区首页、快速记录、记录详情、找相关记录、成果详情 |
| `…/ui/settings/` | 设置首页、数据、关于、回收站 |
| `…/ui/components/` 新增 | `HighlightedText`、`FilterSheet`、`ChoiceChips`；`PillButton`、`ControlledTextField`、`EmptyState` 各加一个参数 |

## Task 1: 记录的数据层

**Files:**
- Create: `…/domain/model/Workspace.kt`、`…/domain/repository/WorkspaceRepository.kt`、`…/data/db/dao/WorkspaceDao.kt`、`…/data/db/WorkspaceMappers.kt`、`…/data/repository/WorkspaceRepositoryImpl.kt`
- Modify: `…/data/db/AppDatabase.kt`（加 `abstract fun workspaceDao(): WorkspaceDao`）、`…/di/AppContainer.kt`（加 `val workspaceRepository`）
- Test: `…/domain/model/EntryRulesTest.kt`（JVM）、`…/data/repository/WorkspaceRepositoryImplTest.kt`（Robolectric）

**Interfaces:**
- Produces:

```kotlin
data class WorkspaceEntry(
    val id: Long = 0, val title: String?, val content: String, val category: String?, val tags: List<String>,
    val createdAt: Instant, val updatedAt: Instant, val deletedAt: Instant? = null,
)
enum class EntryProblem { EMPTY_CONTENT }

object EntryRules {
    const val MAX_CONTENT = 20000; const val MAX_TITLE = 100
    const val MAX_CATEGORY = 20; const val MAX_TAGS = 10; const val MAX_TAG_LENGTH = 20
    const val NO_TITLE = "（无标题）"
    fun limit(raw: String, max: Int): String        // 超过 max 个字（码点，用现有的 String.charCount）的部分不要
    fun cleanLine(raw: String): String?             // 去首尾空白；空了返回 null
    fun cleanTags(raw: List<String>): List<String>  // 去首尾空白、去空的、重复的只留第一个、最多 10 个
    fun problem(content: String): EntryProblem?     // 去掉首尾空白后没有字 → EMPTY_CONTENT
    fun displayName(title: String?, content: String): String
    fun excerpt(content: String): String            // 前两行有字的行，用换行连起来
}

interface WorkspaceRepository {
    fun observeEntries(): Flow<List<WorkspaceEntry>>        // 不含回收站；创建时间新的在前，同时间 id 大的在前
    fun observeTrash(): Flow<List<WorkspaceEntry>>          // 删除时间新的在前
    fun observeEntry(id: Long): Flow<WorkspaceEntry?>
    fun observeCategories(): Flow<List<String>>             // 不在回收站里的记录的分类，去重，按文字排
    fun observeTags(): Flow<List<String>>
    suspend fun get(id: Long): WorkspaceEntry?
    suspend fun save(entry: WorkspaceEntry): Long           // id 为 0 是新建（创建、更新时间都是现在）；否则只改标题、正文、分类、标签和更新时间
    suspend fun moveToTrash(id: Long)
    suspend fun restore(id: Long)
    suspend fun destroy(id: Long)                           // 物理删除
    suspend fun destroyOlderThan(before: Instant): Int      // 物理删除 deletedAt 早于 before 的，返回删了几条
    suspend fun destroyAllTrash()
}
```

- `tags` 列是 JSON 数组文本，读写用 `ListSerializer(String.serializer())`。`save` 时正文不过关抛 `IllegalArgumentException("写点内容再保存")`；标题、分类、标签先过 `cleanLine` / `cleanTags`。

**Tests:**
- `EntryRulesTest`
  - `a blank content is the only thing that cannot be saved`：`problem("  \n\t ")` 是 `EMPTY_CONTENT`，`problem("a")` 是 null。
  - `the name falls back to the first line that has text`：`displayName(null, "\n\n  第二行有字  \n第三行")` 等于 `"第二行有字"`；`displayName("标题", …)` 等于 `"标题"`；`displayName(null, " \n ")` 等于 `"（无标题）"`。
  - `titles, categories and tags are cleaned and capped`：`cleanLine("  ")` 是 null；`cleanTags(listOf(" a ", "", "a", "b"))` 等于 `[a, b]`；11 个不同的标签只剩 10 个。
  - `the limits count characters not bytes`：`limit("😀😀😀", 2)` 等于 `"😀😀"`；20000 个 `😀` 的正文 `limit(…, 20000)` 不变。
  - `the excerpt is the first two lines that have text`：`excerpt("\n\n第一行\n\n第二行\n第三行")` 等于 `"第一行\n第二行"`。
- `WorkspaceRepositoryImplTest`（内存数据库，`MutableClock`）
  - `a new entry is stored with its tags and listed newest first`
  - `editing keeps the created time and moves the updated time`（时钟往前拨后再存）
  - `a deleted entry leaves the lists, waits in the trash, and comes back when restored`
  - `blank content is rejected and nothing is written`
  - `purging removes only what was deleted before the cutoff`：删除时间恰好等于 `before` 的留着，早 1 毫秒的删掉；不在回收站里的不动；返回值是删掉的条数。
  - `categories and tags come from entries that are not in the trash`

## Task 2: 成果和对话的仓库，`:model` 模块

**Files:**
- Create: `settings.gradle.kts` 之外的新文件 `model/build.gradle.kts`、`model/src/main/kotlin/com/dailyprogress/app/model/Attachment.kt`、`…/domain/model/Artifact.kt`、`…/domain/repository/ArtifactRepository.kt`、`…/domain/repository/ConversationRepository.kt`、`…/data/db/dao/AiDao.kt`、`…/data/repository/ArtifactRepositoryImpl.kt`、`…/data/repository/ConversationRepositoryImpl.kt`（映射函数加在 `…/data/db/WorkspaceMappers.kt`）
- Modify: `settings.gradle.kts`（`include(":model")`）、`gradle/libs.versions.toml`、`build.gradle.kts`（根）、`app/build.gradle.kts`、`…/data/db/AppDatabase.kt`（`aiDao()`）、`…/di/AppContainer.kt`、`…/ArchitectureBoundaryTest.kt`
- Test: `…/data/repository/ArtifactRepositoryImplTest.kt`、`…/data/repository/ConversationRepositoryImplTest.kt`

**Interfaces:**
- Produces:

```kotlin
// :model
@Serializable
data class Attachment(
    val type: String, val id: Long? = null, val title: String? = null, val chars: Int? = null, val truncated: Boolean? = null,
    val note: String? = null, val date: String? = null, val from: String? = null, val to: String? = null,
)

enum class ArtifactType(val label: String) {
    TECH_NOTE("技术笔记"), PROBLEM_ANALYSIS("问题分析与解决方案"), LEARNING_SUMMARY("学习总结"), KEY_POINTS("核心观点"),
    OPEN_QUESTIONS("待研究问题"), STAGE_REFLECTION("阶段性思考总结"), DAILY_REVIEW("每日复盘"), WEEKLY_REVIEW("每周复盘");
}
data class Artifact(
    val id: Long = 0, val title: String, val content: String, val type: ArtifactType,
    val sourceEntryIds: List<Long> = emptyList(), val sourceStart: LocalDate? = null, val sourceEnd: LocalDate? = null,
    val conversationId: Long? = null, val createdAt: Instant, val updatedAt: Instant, val deletedAt: Instant? = null,
)
enum class ConversationKind { ENTRY_DISCUSSION, ORGANIZE, DAILY_REVIEW, WEEKLY_REVIEW, COACH }
data class Conversation(
    val id: Long = 0, val kind: ConversationKind, val title: String, val entryId: Long? = null, val refDate: LocalDate? = null,
    val createdAt: Instant, val updatedAt: Instant,
)
enum class MessageRole { USER, ASSISTANT }
enum class MessageStatus { OK, INTERRUPTED }
data class ChatMessage(
    val id: Long = 0, val conversationId: Long, val role: MessageRole, val content: String,
    val attachments: List<Attachment> = emptyList(), val status: MessageStatus = MessageStatus.OK, val createdAt: Instant,
)
data class ConversationSummary(val conversation: Conversation, val messageCount: Int)

interface ArtifactRepository {
    fun observeArtifacts(): Flow<List<Artifact>>        // 不含回收站；创建时间新的在前
    fun observeTrash(): Flow<List<Artifact>>
    fun observeArtifact(id: Long): Flow<Artifact?>
    fun artifactsOf(entryId: Long): Flow<List<Artifact>>   // 来源里有这条记录的，不含回收站
    suspend fun save(artifact: Artifact): Long         // 标题去掉首尾空白后必须有字，否则抛 IllegalArgumentException("成果要有个标题")
    suspend fun moveToTrash(id: Long); suspend fun restore(id: Long); suspend fun destroy(id: Long)
    suspend fun destroyOlderThan(before: Instant): Int; suspend fun destroyAllTrash()
}
interface ConversationRepository {
    fun conversationsOf(entryId: Long): Flow<List<ConversationSummary>>   // 更新时间新的在前
}
```

- `sourceEntryIds` 是 JSON 数组文本，`attachments` 是 `Attachment` 列表的 JSON（`Json.encodeToString(ListSerializer(Attachment.serializer()), list)`）。
- 构建：`model/build.gradle.kts` 应用 `kotlin("jvm")` 和 `kotlin("plugin.serialization")`（版本写在 `libs.versions.toml`），依赖 `api(libs.kotlinx.serialization.json)`，测试依赖 `libs.junit` 和 `libs.kotlin.test`，不写 `repositories { }`（settings 里已经统一配好，模块里再写会报错）。`app` 依赖 `implementation(project(":model"))` 和 `implementation(libs.kotlinx.serialization.json)`。Kotlin 的 JVM 目标和 `:app` 对齐（构建时如果报 JVM 目标不一致，就在 `:model` 里写 `kotlin { compilerOptions { jvmTarget = … } }`，取 `:app` 实际用的那个）。
- `AiDao` 本任务只要读成果、读对话和消息数的方法；写的方法留给计划（三）。

**Tests:**
- `ArtifactRepositoryImplTest`：`artifacts are listed newest first and keep their sources`；`deleting an entry does not touch its artifacts, and the artifact still points to it`；`an artifact without a title is rejected`；`trash, restore and purge work like entries`。
- `ConversationRepositoryImplTest`：`conversations of an entry come newest first with their message counts`（两个对话各 2、0 条消息）；`other entries' conversations are not listed`。
- `ArchitectureBoundaryTest` 原有的 `domain` 那一条放行 `com.dailyprogress.app.model.`；新加一条 `` `the model module has no dependencies on the app` ``：扫 `model/src/main/java` 的 import，只允许 `kotlin.`、`kotlinx.serialization.`、`java.`、`javax.` 和 `com.dailyprogress.app.model.`。
- `:model` 自己的测试：`model/src/test/kotlin/…/AttachmentTest.kt`，`attachments round trip through json`（`{"type":"entry","id":42,"truncated":true}` 编码再解码相等；少了 `id` 也能解码）。命令：`timeout 900 ./gradlew :model:test --rerun`。

## Task 3: 本机匹配

**Files:**
- Create: `…/domain/workspace/Terms.kt`、`…/domain/workspace/EntryMatcher.kt`
- Test: `…/domain/workspace/TermsTest.kt`、`…/domain/workspace/EntryMatcherTest.kt`（都是 JVM）

**Interfaces:**
- Produces:

```kotlin
object Terms {
    fun technicalTerms(text: String): List<String>   // 小写、去停用词、去重、最多 12 个
}
data class EntryFilters(val category: String? = null, val tags: Set<String> = emptySet(), val from: LocalDate? = null, val to: LocalDate? = null) {
    val isEmpty: Boolean
}
data class EntryHits(val tags: List<String> = emptyList(), val category: String? = null, val terms: List<String> = emptyList(), val keywords: List<String> = emptyList())
data class RelatedEntry(val entry: WorkspaceEntry, val score: Int, val hits: EntryHits)
object EntryMatcher {
    fun splitQuery(query: String): List<String>                                                  // 按空白切开
    fun search(entries: List<WorkspaceEntry>, query: String, filters: EntryFilters = EntryFilters()): List<WorkspaceEntry>
    fun related(current: WorkspaceEntry, entries: List<WorkspaceEntry>, aiKeywords: List<String> = emptyList(), limit: Int = 8): List<RelatedEntry>
    fun possiblyRelated(current: WorkspaceEntry, entries: List<WorkspaceEntry>): List<RelatedEntry>
    fun highlight(text: String, terms: List<String>): List<IntRange>                              // 合并重叠，按先后排
}
```

- 技术词：正则 `[A-Za-z_][A-Za-z0-9_.-]+`，转小写，去掉结尾的 `.` `_` `-`，去掉停用词（常见英文虚词和代词，至少有 a an the and or of to in on for is are be this that with from by at as it its if not but so we you i he she they do does did have has had will can could would should was were been than then when what which how all any each more most other some such only also just very about after before between over under www http https com html），至少两个字母。排序：出现的次数多的在前，一样多时长的在前，再一样时先出现的在前；取前 12 个。
- 搜索：每个关键词（不分英文大小写）要在标题、正文、某个标签、分类的任意一处里包含；所有关键词都中才算。再按筛选：分类相等、标签有任意一个相同、创建日期在起止之间（两头都算）。返回时保持原来的顺序。
- 打分：相同的标签每个 4 分；分类相同 1 分；相同的技术词每个 1–3 分（这个词在全部记录——含当前这条——里出现在不超过 2 条里是 3 分，不超过 10 条是 2 分，否则 1 分）；AI 关键词在对方的标题、正文、标签、分类里出现，每个 2 分。只留 2 分以上的，按分数从高到低、同分按更新时间新的在前，最多 `limit` 条。候选里不含当前记录，也不含回收站里的记录。
- 可能相关：只看标签和技术词，有相同的标签、或者至少两个相同的技术词才算，最多 3 条。
- 高亮：`indexOf(…, ignoreCase = true)` 找每一处，区间是 UTF-16 下标，重叠的并成一个。

**Tests:**
- `TermsTest`
  - `technical terms are lower-cased identifiers with punctuation trimmed`：`"用 valgrind 和 RT-Thread 跟踪 malloc. 还有 _ptr1"` → `[rt-thread, valgrind, malloc, _ptr1]`（都出现一次，长的在前）。
  - `stop words and single letters are dropped`：`"The C language and the runtime of this module"` → `[language, runtime, module]`。
  - `a record keeps at most twelve terms, the most frequent first`：15 个不同的词，其中一个出现 3 次 → 它排第一，一共 12 个。
- `EntryMatcherTest`
  - `every keyword must appear somewhere, regardless of english case`
  - `a query of only blanks, or no query, matches everything`
  - `regex characters and wildcards are plain text`：正文含 `"(a)[b].*%_"` 的记录能被 `"[b].*%_"` 搜到，不含的搜不到。
  - `filters narrow the result by category, any tag, and creation date`
  - `related entries score tags, category, shared terms and ai keywords`：造四条记录，断言各自的分数和命中的标签、词、关键词。
  - `only entries scoring two or more are candidates, at most eight, strongest first`
  - `the entry itself and trashed entries are never candidates`
  - `possibly related needs a shared tag or two shared terms, at most three`
  - `highlight ranges ignore case and merge overlaps`：`highlight("Malloc 和 malloc", listOf("malloc", "alloc"))` 是 `[0..5, 9..14]`。
- 临时改动：把“只留 2 分以上”改成“1 分以上”和把排序反过来，各确认一条测试变红。

## Task 4: 快速记录、编辑记录和草稿

**Files:**
- Create: `model/src/main/kotlin/com/dailyprogress/app/model/EntryDraft.kt`、`…/domain/repository/AppSettingsRepository.kt`、`…/data/prefs/AppSettingsStore.kt`、`…/ui/workspace/EntryEditorViewModel.kt`、`…/ui/workspace/EntryEditorScreen.kt`
- Modify: `app/build.gradle.kts`（DataStore）、`libs.versions.toml`、`…/di/AppContainer.kt`、`…/DailyProgressApp.kt`、`…/ui/navigation/Routes.kt`、`…/ui/navigation/AppNavHost.kt`、`…/ui/components/PillButton.kt`（加 `enabled: Boolean = true`、`icon: ImageVector? = null`）、`…/ui/components/ControlledTextField.kt`（加 `singleLine: Boolean = true`）、`…/testutil/TestEnv.kt`
- Test: `…/ui/workspace/EntryEditorViewModelTest.kt`、`…/ui/workspace/EntryEditorScreenTest.kt`、`…/ui/AppShellTest.kt`（加一条）、`…/ui/components/PillButtonTest.kt`（加一条）

**Interfaces:**
- Consumes: `WorkspaceRepository`、`EntryRules`（任务 1）
- Produces:

```kotlin
// :model
@Serializable
data class EntryDraft(val title: String = "", val content: String = "", val category: String? = null, val tags: List<String> = emptyList())

interface AppSettingsRepository {
    fun observeDraft(): Flow<EntryDraft>
    suspend fun setDraft(draft: EntryDraft)
    suspend fun clearDraft()
}

data class EntryEditorUiState(
    val entryId: Long? = null, val loading: Boolean = false, val notFound: Boolean = false,
    val title: String = "", val content: String = "", val category: String? = null, val tags: List<String> = emptyList(),
    val categories: List<String> = emptyList(), val allTags: List<String> = emptyList(),
    val draftRestored: Boolean = false, val problem: String? = null,
    val picker: EntryPicker? = null,                 // 分类弹层、标签弹层
    val confirm: EntryEditorConfirm? = null,         // 丢弃草稿前、离开没保存的修改前
)
enum class EntryPicker { CATEGORY, TAGS }
enum class EntryEditorConfirm { DISCARD_DRAFT, LEAVE_EDITED }
    val saved: Boolean = false,
)
class EntryEditorViewModel(entryId: Long?, workspace: WorkspaceRepository, settings: AppSettingsRepository, clock: Clock) : ViewModel() {
    val uiState: StateFlow<EntryEditorUiState>
    fun onTitleChange(text: String); fun onContentChange(text: String)
    fun openPicker(picker: EntryPicker); fun closePicker()
    fun setCategory(name: String); fun clearCategory(); fun addCategory(text: String)    // 超过 20 字的部分不要
    fun toggleTag(tag: String); fun addTag(text: String)
    fun save(); fun discardDraft()
    fun requestLeave(); fun confirm(); fun cancelConfirm()
    fun noticeShown()          // “写点内容再保存”显示过以后清掉
}
```

- 路由：`ENTRY_NEW = "workspace/edit"`、`ENTRY_EDIT = "workspace/edit/{entryId}"`，`fun entryEdit(id: Long? = null) = if (id == null) ENTRY_NEW else "workspace/edit/$id"`。页面 `page-entry-editor`。
- `AppContainer` 最后加一个参数 `settings: AppSettingsRepository`，加 `entryEditorViewModel(entryId)`。生产里 `DailyProgressApp` 用 `AppSettingsStore.dataStore(context)`（一个 `object` 里的 `lazy`，保证同一个文件只有一个实例）。测试里 `createTestContainer` 用 `PreferenceDataStoreFactory.create(scope) { 临时文件 }` 建一个，返回的容器的 `close()` 负责取消 scope（测试的 `@After` 里调）。
- 草稿：新建时有任何改动就取消上一次的定时、500 毫秒后 `setDraft`（内容全空就不存）。`save` 成功和 `discardDraft` 都 `clearDraft`。进入新建页时读一次草稿：标题、正文、分类、标签有任何一样就不空 → 填进去，`draftRestored = true`。编辑已有记录不读也不写草稿。
- 输入上限：正文过了 `MAX_CONTENT` 的部分不要；标题 100；分类 20；标签 20；标签满 10 个后 `addTag`/`toggleTag` 不再加。
- `save`：`problem(content)` 不为空 → `problem = "写点内容再保存"`，不保存。否则 `save(WorkspaceEntry(...))`，`saved = true`。
- `requestLeave`（返回键）：新建 → 直接走；编辑且和打开时不一样 → `confirm = LEAVE_EDITED`。`confirm()`：`LEAVE_EDITED` → `saved = true`（页面照常关掉）；`DISCARD_DRAFT` → 清空四个字段并 `clearDraft`，`draftRestored = false`。
- 页面（设计文档 4.3）：`Scaffold(topBar = AppTopBar(标题, onBack, actions = 丢弃草稿按钮))`。标题栏的字：新建是“记录”，编辑是“编辑记录”。丢弃按钮是 `RoundIconButton(Icons.Filled.Delete, "丢弃草稿")`，只在新建并且有内容时出现，`testTag("entry-discard")`。`draftRestored` 时标题栏下面一行小字“已恢复上次没写完的记录”（`app.notice` 底、`entry-draft-notice`）。标题输入框 `FormTextField`，占位“标题（可选）”，`testTag("entry-title")`。正文是多行输入框（`ControlledTextField(singleLine = false)` 自己画底），占位“写点什么……”，`testTag("entry-content")`，`weight(1f)` 占满。字数达到 18000 起在下面显示 `"n / 20000"`（`entry-count`）。`problem` 非空时正文下面一行红字。底部一排（键盘弹出时在键盘上方）：`PillButton(分类名 ?: "分类")`、`PillButton(if (tags.isEmpty()) "标签" else "标签 · ${tags.size}")`、`PillButton("保存", kind = SOLID)`；标签 `entry-category`、`entry-tags`、`entry-save`。打开时光标在正文、键盘弹出（`LaunchedEffect(Unit)` 里 `requestFocus` 和 `keyboardController?.show()`）。
- 分类弹层和标签弹层用 `ModalBottomSheet`（写法和 `ValueSheet` 一样）。分类弹层：标题“分类”；已有的分类一行一行（`ListRow`，`category-{名称}`，选中的打勾）；输入框“新分类”加“添加”按钮（`category-add`）；已经选了分类时最下面红色“清除分类”。标签弹层：标题“标签”；已有的标签是一排可多选的小标签（`ChoiceChips`，`tag-{名称}`）；输入框“新标签”加“添加”（`tag-add`）；满了 10 个以后“添加”置灰，下面写“最多 10 个标签”。
- `PillButton` 的新参数：`enabled = false` 时点了没反应、整体透明度 0.4（`Modifier.alpha`）；`icon` 画在字的左边，中间隔 6dp，`contentDescription = null`。`ControlledTextField` 加 `singleLine`。
- 导航：两个路由都接 `EntryEditorScreen`，`onDone = popBackStack()`。

**Tests:**
- `PillButtonTest` 加：`a disabled pill ignores clicks and is dimmed`；`a pill can carry an icon before its label`。
- `EntryEditorViewModelTest`
  - `a new entry restores the draft and says so`
  - `typing stores the draft half a second later, and saving clears it`（`advanceTimeBy(600)`）
  - `nothing is stored while the user keeps typing`（每 400 毫秒输入一次，共三次，`advanceTimeBy(399)` 后草稿还是旧的）
  - `blank content cannot be saved and says why`（`problem` 等于“写点内容再保存”，仓库里没有记录）
  - `a valid new entry is saved with cleaned fields`
  - `discarding the draft empties the form and the draft`
  - `editing loads the entry and never touches the draft`
  - `leaving an edited entry asks first, and confirming closes it`
  - `input is capped at the limits`（20001 个字的正文存下来是 20000；第 11 个标签加不进去）
- `EntryEditorScreenTest`
  - `a new entry shows the optional title, the body and the three bottom buttons`
  - `the body placeholder and the counter near the limit`（17999 个字没有字数，18000 个字有“18000 / 20000”）
  - `a blank entry cannot be saved and shows the reason under the body`
  - `a restored draft shows a notice`；`the discard button only appears once there is something to discard`
  - `the category picker lists existing categories and adds a new one`
  - `the tag picker caps at ten`
  - `an existing entry is titled 编辑记录`

## Task 5: 工作区首页（记录分页）

**Files:**
- Create: `…/domain/usecase/workspace/ObserveWorkspace.kt`、`…/domain/usecase/workspace/WorkspaceFilter.kt`、`…/ui/workspace/WorkspaceViewModel.kt`、`…/ui/workspace/WorkspaceScreen.kt`、`…/ui/components/HighlightedText.kt`
- Modify: `…/di/AppContainer.kt`、`…/ui/navigation/AppNavHost.kt`（工作区标签换成真页面）
- Test: `…/domain/usecase/workspace/ObserveWorkspaceTest.kt`、`WorkspaceFilterTest.kt`、`…/ui/workspace/WorkspaceViewModelTest.kt`、`…/ui/workspace/WorkspaceScreenTest.kt`

**Interfaces:**
- Consumes: `WorkspaceRepository`、`ArtifactRepository`、`EntryMatcher`（任务 1–3）
- Produces:

```kotlin
data class EntryRow(val entry: WorkspaceEntry, val name: String, val excerpt: String, val artifactCount: Int)
data class ArtifactRow(val artifact: Artifact, val sourceCount: Int)
data class WorkspacePickers(val categories: List<String>, val tags: List<String>)
class ObserveWorkspace(workspace: WorkspaceRepository, artifacts: ArtifactRepository, computeDispatcher: CoroutineDispatcher = Dispatchers.Default) {
    fun entries(): Flow<List<EntryRow>>          // 全部不在回收站里的记录行，创建时间新的在前
    fun artifacts(): Flow<List<ArtifactRow>>     // 全部不在回收站里的成果行，创建时间新的在前
    fun pickers(): Flow<WorkspacePickers>
}
object WorkspaceFilter {
    fun entries(rows: List<EntryRow>, query: String, filters: EntryFilters): List<EntryRow>
    fun artifacts(rows: List<ArtifactRow>, query: String, type: ArtifactType?): List<ArtifactRow>   // 标题或正文包含每个关键词
}
enum class WorkspaceTab { ENTRIES, ARTIFACTS }
data class WorkspaceUiState(
    val tab: WorkspaceTab = WorkspaceTab.ENTRIES, val query: String = "", val filters: EntryFilters = EntryFilters(),
    val rows: List<EntryRow> = emptyList(), val artifacts: List<ArtifactRow> = emptyList(), val type: ArtifactType? = null,
    val total: Int = 0,                         // 不在回收站里的记录数，决定空状态还是“没有找到”
    val categories: List<String> = emptyList(), val tags: List<String> = emptyList(),
    val filterOpen: Boolean = false,
)
class WorkspaceViewModel(observe: ObserveWorkspace, clock: Clock, computeDispatcher: CoroutineDispatcher = Dispatchers.Default) : ViewModel() {
    val uiState: StateFlow<WorkspaceUiState>
    fun onTabChange(tab: WorkspaceTab); fun onQueryChange(text: String)
    fun openFilter(); fun closeFilter(); fun setFilter(filters: EntryFilters)
    fun clearFilters()                          // 清关键词、筛选和类型
    fun setType(type: ArtifactType?)
}
```

- 搜索：`query` 变化后 200 毫秒才重新筛（`debounce`），筛在 `computeDispatcher` 上。等待的这 200 毫秒里列表不变。
- 日期：同年写“12月19日”（`Formatting.dateLabel`），不同年写“2025年12月19日”（`Formatting.entryDate(date, today)`，加在 `Formatting` 里）。
- 页面（设计文档 4.1，页面标签 `page-workspace`）：`Scaffold(topBar = AppTopBar("工作区", actions = 齿轮 RoundIconButton(Icons.Filled.Settings, "设置")) , floatingActionButton = PillButton("记录", icon = Icons.Filled.Edit, kind = SOLID, Modifier.padding(Dimens.pagePadding).testTag("workspace-new")))`。标题下面 `SegmentedControl`（“记录”`workspace-tab-entries`、“成果”`workspace-tab-artifacts`）。搜索一行：白色圆角输入框（`FormTextField`，占位在记录分页是“搜索标题、正文、标签、分类”，成果分页是“搜索成果”，`workspace-search`），右边圆的筛选按钮（`Icons.Filled.FilterList`，“筛选”，`workspace-filter`；有筛选条件时按钮右上角有一个 6dp 的主色圆点 `workspace-filter-on`）。列表是一张 `AppCard`，里面是 `LazyColumn`，行之间一条 `hairline`。一行：名字（`bodyLarge` 700，一行，省略号）；摘要（`bodyMedium`、次要色、两行，省略号）；一行小字：分类（`labelMedium`、主色）、各个标签（`MiniTag`）、日期（`labelMedium`、次要色）；右边“成果 n”（`bodyMedium` 700、主色）。搜索命中关键词的地方用主色粗体（`HighlightedText`）。标签：`entry-row-{id}`、`entry-name-{id}`、`entry-artifacts-{id}`。
- 空状态：记录分页且 `total == 0` → `EmptyState("还没有记录。想到什么，随手记一条。", "记一条", onNewEntry)`；`total > 0` 但没有结果 → `EmptyState("没有找到匹配的记录", "清除筛选", onClearFilters)`。成果分页为空（本任务先写记录分页的，成果分页的文案在任务 6 加）。
- `HighlightedText(text: String, ranges: List<IntRange>, style, color, maxLines, overflow, modifier)`：区间里的字加粗、用 `accent` 色。
- 导航：`Routes.WORKSPACE` 接 `WorkspaceScreen(viewModel, onNewEntry, onOpenSettings)`；齿轮进 `Routes.SETTINGS`（现在还是占位页，任务 10 换）。

**Tests:**
- `ObserveWorkspaceTest`：`each entry carries the number of its artifacts`（一条有 2 个成果、一条有 1 个、一条在回收站里的成果不算）；`trashed entries are not rows`。
- `WorkspaceFilterTest`：`artifacts match on title or content in any case`；`the type filter keeps one type`；`entries are searched and filtered together`。
- `WorkspaceViewModelTest`
  - `without a query every entry is listed newest first`
  - `the list follows a change in the database`（新建一条以后出现）
  - `searching waits 200 milliseconds`（输入后不推进时间列表不变；`advanceTimeBy(250)` 后只剩命中的）
  - `filters and clear filters work`；`switching tabs shows artifacts`
- `WorkspaceScreenTest`
  - `the page has its title, the gear, two tabs and the search box`
  - `a row shows the name, two lines of the body, the category, tags, date and artifact count`（没有成果的行没有“成果 0”）
  - `an entry without a title is named after its first line`
  - `an empty workspace invites a first entry`（“记一条”点了回调）
  - `no results offers to clear the filters`
  - `search hits are highlighted`（命中处的字是主色 `LightColors.primary`，没命中的是正文色）
  - `with large text the name shrinks to an ellipsis and the date and count stay whole`（`w360dp`，1.3 倍：名字 `isLineEllipsized(0)`；日期和“成果 1” `fitsOnOneLine`）
  - `the record button and the gear call back`
- `AppShellTest` 加 `the workspace tab opens the new entry page and back returns to the workspace`。

## Task 6: 成果分页和筛选

**Files:**
- Create: `…/ui/components/ChoiceChips.kt`（一排可多选或单选的小标签，`selected: Set<String>`，`onToggle(name)`，`tagFor(name)`；单选用 `FlowRow`，多了换行）
- Modify: `…/ui/workspace/WorkspaceViewModel.kt`、`WorkspaceScreen.kt`、`…/ui/components/EmptyState.kt`（`actionLabel` 和 `onAction` 可以为空）
- Test: `…/ui/components/ChoiceChipsTest.kt`、`…/ui/workspace/WorkspaceScreenTest.kt`（加）、`WorkspaceViewModelTest.kt`（加）

**Interfaces:**
- Consumes: 任务 5 的 `WorkspaceUiState`（`type`、`filterOpen`）、`WorkspaceFilter`。
- 页面：
  - 成果分页：搜索一行同上（占位“搜索成果”）。下面一排可横向滑动的类型筛选（`LazyRow`：“全部”和八种类型，`ChoiceChips` 的单选版，`artifact-type-{类型名}`）。列表卡片里一行：标题（一行，省略号）、小字“{类型} · {保存日期}”、小字“来源 n 条记录”（没有来源记录时不显示这一句）；标签 `artifact-row-{id}`。为空：`EmptyState("还没有成果。和 AI 讨论或整理后的内容可以存成成果。")`，没有按钮；搜不到：“没有找到匹配的记录”+“清除筛选”。
  - 筛选弹层（`FilterSheet`，写在 `WorkspaceScreen.kt` 里）：标题“筛选”；“分类”一排单选（第一个是“全部”）；“标签”一排多选；“创建日期”两个 `DatePickerField`（`filter-from`、`filter-to`，`clearable = true`）；底部“清除筛选”（`filter-clear`）和“完成”（`filter-done`，实心）。只在记录分页有用；成果分页不显示筛选按钮。
  - 有筛选条件（关键词不算）时筛选按钮上才有圆点。

**Tests:**
- `ChoiceChipsTest`：`chips wrap onto a new line when they do not fit`（窄屏上 6 个标签占两行）；`a selected chip is selected and toggles`（`assertIsSelected`）。
- `WorkspaceViewModelTest` 加：`artifact search matches title and content`；`the type filter keeps one type`；`picking a category narrows entries and clearing brings them back`。
- `WorkspaceScreenTest` 加：
  - `the artifacts tab lists artifacts with type, date and source count`
  - `the artifacts tab has an empty state without a button`
  - `type chips filter the artifact list`
  - `the filter sheet picks a category, tags and dates`（选了分类点“完成”以后列表只剩那一类，按钮上有圆点）
  - `the filter button shows a dot only while a filter is set`
  - `clearing from the empty state also clears the search text`

## Task 7: 记录详情、可能相关、导出一条

**Files:**
- Create: `…/domain/usecase/workspace/ObserveEntryDetail.kt`、`…/domain/workspace/EntryMarkdown.kt`、`…/ui/workspace/EntryDetailViewModel.kt`、`…/ui/workspace/EntryDetailScreen.kt`
- Modify: `…/ui/navigation/Routes.kt`（`ENTRY_DETAIL = "workspace/entry/{entryId}"`、`fun entryDetail(id)`）、`…/ui/navigation/AppNavHost.kt`、`…/di/AppContainer.kt`
- Test: `…/domain/usecase/workspace/ObserveEntryDetailTest.kt`、`…/domain/workspace/EntryMarkdownTest.kt`、`…/ui/workspace/EntryDetailViewModelTest.kt`、`…/ui/workspace/EntryDetailScreenTest.kt`

**Interfaces:**
- Consumes: `WorkspaceRepository`、`ArtifactRepository`、`ConversationRepository`、`EntryMatcher.possiblyRelated`、`Formatting.entryDate`
- Produces:

```kotlin
data class EntryDetailData(
    val entry: WorkspaceEntry, val related: List<RelatedEntry>, val artifacts: List<Artifact>, val conversations: List<ConversationSummary>,
)
class ObserveEntryDetail(workspace, artifacts, conversations, computeDispatcher = Dispatchers.Default) {
    fun observe(entryId: Long): Flow<EntryDetailData?>       // 记录不在（含在回收站里）时是 null
}
object EntryMarkdown {
    fun render(entry: WorkspaceEntry, artifacts: List<Artifact>): String
    fun fileName(entry: WorkspaceEntry): String
}
data class EntryDetailUiState(
    val data: EntryDetailData? = null, val loading: Boolean = true, val confirmDelete: Boolean = false,
)
class EntryDetailViewModel(entryId: Long, observe: ObserveEntryDetail, workspace: WorkspaceRepository, clock: Clock) : ViewModel() {
    val uiState: StateFlow<EntryDetailUiState>
    fun requestDelete(); fun cancelDelete(); fun delete()      // 删完 saved = true
    suspend fun exportTo(stream: OutputStream)                 // 写 EntryMarkdown.render 的结果，UTF-8
}
```

- `EntryMarkdown.render` 的样子（没有的行不写）：

  ```
  # 显示用的标题

  创建时间：2026-12-19 21:04
  更新时间：2026-12-19 21:30
  分类：技术
  标签：C语言、Linux

  正文原样

  ---

  ## 技术笔记：成果的标题

  成果的正文
  ```

  成果按创建时间从旧到新，每一条之间空一行。时间按设备时区写“yyyy-MM-dd HH:mm”。
- `fileName`：`"2026-12-19 标题.md"`（创建日期、空格、显示用的标题），去掉 `\ / : * ? " < > |`、换行和首尾的点和空格；没有标题用 `"记录 {id}"`。
- 页面（设计文档 4.4，`page-entry-detail`）：`AppTopBar("记录", onBack)`。卡片：名字（`titleLarge`）；小字“12月19日 21:04 创建 · 21:30 更新”（不是同一天时更新时间前面带日期：“… · 12月21日 09:10 更新”）；分类和标签的 `MiniTag`；正文（纯文本，原样）。
  “可能相关”区块：`SectionTitle("可能相关", trailing = "本机匹配")`，一张卡片里每条一行（`related-{id}`）：标题一行省略号，下面命中的小标签——每个命中的标签一个 `MiniTag("标签 · X")`、分类一个 `MiniTag("分类 · X")`、每个技术词一个 `MiniTag("词 · X")`——右边箭头。没有够格的就不显示这一栏。
  “成果 n”区块（`SectionTitle`）：卡片里一行标题 + 小字“{类型} · {日期}”，`detail-artifact-{id}`，点开成果详情（任务 11 之前先不接跳转）。
  “对话 n”区块：卡片里一行标题 + 小字“12月19日 · 6 条消息”，`detail-conversation-{id}`（计划（三）接跳转）。没有就不显示。
  底部一排三个胶囊：编辑（`detail-edit`）、导出（`detail-export`）、删除（`detail-delete`，`PillKind.DANGER`）。删除确认：`ConfirmDialog("删除这条记录？", "30 天内可以在回收站恢复。", "删除", …, destructive = true)`。
  记录不在了：页面中间一句“这条记录不在了”，只有返回键。
- 导出：`EntryDetailScreen` 里用 `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown"))`，文件名用 `EntryMarkdown.fileName`；拿到流的回调里让 ViewModel 写。`EntryDetailContent(state, actions)` 拿到的 `onExport` 是一个回调，测试里不碰系统文件选择器。

**Tests:**
- `EntryMarkdownTest`
  - `the file has a title, times, category, tags, the body and every artifact in order`
  - `missing category and tags leave no empty lines`
  - `file names drop characters a file name cannot have`
- `ObserveEntryDetailTest`：`related entries, artifacts and conversations are loaded together`；`a trashed entry is not found`。
- `EntryDetailViewModelTest`：`deleting moves the entry to the trash and closes the page`；`export writes the markdown to the stream`。
- `EntryDetailScreenTest`
  - `the card shows the name, times, chips and the body as plain text`（正文里有 `# 标题` 和 `**粗体**` 时原样显示）
  - `times on different days carry the date of the update`
  - `possibly related entries show why they match and open on tap`
  - `no strong match means no related section`
  - `artifacts and conversations are listed with counts in the section titles`
  - `delete asks first`（“删除这条记录？”出现，取消不留痕；确认回调一次）
  - `a missing entry says so`
  - `with large text the three actions stay whole`（`w360dp`、1.3 倍：三个胶囊的字 `fitsOnOneLine`）
- `AppShellTest` 加 `a workspace row opens its entry`（先建一条记录，点行进详情，返回）。

## Task 8: 找相关记录页

**Files:**
- Create: `…/domain/usecase/workspace/FindRelated.kt`、`…/ui/workspace/RelatedViewModel.kt`、`…/ui/workspace/RelatedScreen.kt`
- Modify: `…/ui/navigation/Routes.kt`（`ENTRY_RELATED = "workspace/related/{entryId}"`、`fun entryRelated(id)`）、`…/ui/navigation/AppNavHost.kt`（记录详情的“找相关记录”胶囊接到这里；胶囊本任务先只放这一个，另外两个留给计划（三））、`…/di/AppContainer.kt`
- Test: `…/ui/workspace/RelatedViewModelTest.kt`、`…/ui/workspace/RelatedScreenTest.kt`

**Interfaces:**
- Produces:

```kotlin
data class RelatedResult(val current: WorkspaceEntry, val candidates: List<RelatedEntry>)
class FindRelated(workspace: WorkspaceRepository, computeDispatcher = Dispatchers.Default) {
    suspend fun find(entryId: Long): RelatedResult?       // 只做本机检索；记录不在了返回 null
}
data class RelatedUiState(
    val result: RelatedResult? = null, val checked: Set<Long> = emptySet(), val loading: Boolean = true,
) { val full: Boolean get() = checked.size >= 4 }
class RelatedViewModel(entryId: Long, find: FindRelated) : ViewModel() {
    val uiState: StateFlow<RelatedUiState>
    fun toggle(id: Long)          // 勾满 4 个以后没勾的勾不上，已经勾的可以取消
}
```

- 页面（设计文档 4.5，`page-related`）：`AppTopBar("找相关记录", onBack)`。标题下面一行小字：没有候选时“没有在本机找到相关的记录”；有候选时“找到 n 条相关记录 · 最多一起讨论 4 条”。卡片里一行一条（`related-candidate-{id}`）：左边一个勾选框（40dp 的圆角方框，勾上是主色底加对勾；勾满后没勾的置灰；`related-check-{id}`），中间标题一行省略号，下面命中的小标签（同任务 7），右边箭头。点标题或箭头进那条记录。没有候选时页面中间一句“没有找到相关的记录”。“一起讨论”按钮留给计划（三）。

**Tests:**
- `RelatedViewModelTest`：`candidates come from the local match without the entry itself`；`at most four can be checked`（第 5 个勾不上；取消一个以后能勾另一个）。
- `RelatedScreenTest`：`candidates show their title and why they match`；`tapping a candidate opens it`；`a full selection greys out the unchecked boxes`；`no candidates says so`；`the header counts the candidates`。

## Task 9: 回收站和启动清理

**Files:**
- Create: `…/domain/usecase/workspace/TrashUseCases.kt`、`…/ui/settings/TrashViewModel.kt`、`…/ui/settings/TrashScreen.kt`
- Modify: `…/ui/navigation/Routes.kt`（`TRASH = "settings/recycle-bin"`）、`…/ui/navigation/AppNavHost.kt`、`…/di/AppContainer.kt`、`…/DailyProgressApp.kt`（启动时清理）
- Test: `…/domain/usecase/workspace/TrashUseCasesTest.kt`、`…/ui/settings/TrashViewModelTest.kt`、`…/ui/settings/TrashScreenTest.kt`

**Interfaces:**
- Produces:

```kotlin
data class TrashState(val entries: List<WorkspaceEntry>, val artifacts: List<Artifact>, val now: Instant)
class TrashUseCases(workspace: WorkspaceRepository, artifacts: ArtifactRepository, clock: Clock) {
    fun observe(): Flow<TrashState>
    suspend fun restoreEntry(id: Long); suspend fun restoreArtifact(id: Long)
    suspend fun destroyEntry(id: Long); suspend fun destroyArtifact(id: Long)
    suspend fun clear()
    suspend fun purgeExpired(): Int             // 删除时间早于“现在减 30 天”的，记录和成果都清
    companion object { fun daysLeft(deletedAt: Instant, now: Instant): Int }   // 30 减去过了几天（不满一天算一天），最小 0
}
```

- 启动清理：`DailyProgressApp.onCreate` 里起一个 `SupervisorJob() + Dispatchers.IO` 的作用域，调 `container.trashUseCases.purgeExpired()`，出错只吞掉（不能因为清理失败让应用起不来）。作用域挂在容器上，方便测试里等它跑完：`container.appScope`。
- 页面（设计文档 4.8，`page-trash`）：`AppTopBar("回收站", onBack, actions = PillButton("清空", kind = DANGER))`。两组：`SectionTitle("记录")`、`SectionTitle("成果")`，每组一张卡片，一行：标题一行省略号，小字“还有 n 天清除”，右边“恢复”“彻底删除”两个文字按钮（`trash-restore-{id}`、`trash-destroy-{id}`）。确认框：彻底删除是 `("彻底删除？", "删除后不能恢复。", "删除")`；清空是 `("清空回收站？", "清空后不能恢复。", "清空")`。空的：页面中间一句“回收站是空的”。
- 导航：`Routes.TRASH` 接页面（入口在任务 10 的数据页里接上）。

**Tests:**
- `TrashUseCasesTest`
  - `deleted entries and artifacts are listed until restored`
  - `destroying removes them for good`
  - `purging removes what was deleted more than thirty days ago and keeps the rest`（恰好 30 天的留着，早 1 毫秒的删掉；返回条数）
  - `days left counts a partial day as a day and never goes below zero`（删了 1 分钟 → 30；删了 29 天 1 小时 → 1；删了 40 天 → 0）
- `TrashViewModelTest`：`restore and destroy update the list`；`clear empties both lists`。
- `…/di/AppStartUpTest.kt`：`trash is purged when the app starts`；`a failing purge does not break start-up`（换一个 `destroyOlderThan` 会抛异常的 `WorkspaceRepository`，`purgeTrashOnStart()` 不抛、作用域里的任务正常结束）。清理的入口是 `AppContainer.purgeTrashOnStart()`，`DailyProgressApp.onCreate` 调它。
- `TrashScreenTest`：`entries and artifacts are grouped with days left`；`destroy asks first`；`clear asks first`；`an empty trash says so`。

## Task 10: 设置首页、数据页、关于页，JSON 的导出和导入

**Files:**
- Create: `model/src/main/kotlin/com/dailyprogress/app/model/Backup.kt`、`…/domain/usecase/settings/BackupValidation.kt`、`…/domain/usecase/settings/BackupUseCases.kt`、`…/data/export/BackupCodec.kt`、`…/data/export/BackupStoreImpl.kt`、`…/ui/settings/SettingsScreen.kt`、`…/ui/settings/DataViewModel.kt`、`…/ui/settings/DataScreen.kt`、`…/ui/settings/AboutScreen.kt`
- Modify: 各个 DAO（整表读、整表删、整表插入）、`…/data/db/AppDatabase.kt`、`…/di/AppContainer.kt`、`…/ui/navigation/Routes.kt`（`SETTINGS_DATA = "settings/data"`、`SETTINGS_ABOUT = "settings/about"`）、`…/ui/navigation/AppNavHost.kt`（设置占位页换成真页面）、删掉 `…/ui/placeholder/PlaceholderScreen.kt`
- Test: `model/src/test/kotlin/…/BackupTest.kt`、`…/domain/usecase/settings/BackupValidationTest.kt`、`…/data/export/BackupCodecTest.kt`、`…/data/export/BackupStoreImplTest.kt`、`…/ui/settings/DataViewModelTest.kt`、`…/ui/settings/SettingsScreenTest.kt`、`DataScreenTest.kt`、`AboutScreenTest.kt`

**Interfaces:**
- Produces:

```kotlin
// :model
@Serializable
data class BackupData(
    val app: String, val schemaVersion: Int, val exportedAt: String,
    val plans: List<BackupPlan> = emptyList(), val planRevisions: List<BackupPlanRevision> = emptyList(),
    val progressLogs: List<BackupProgressLog> = emptyList(), val tasks: List<BackupTask> = emptyList(),
    val entries: List<BackupEntry> = emptyList(), val artifacts: List<BackupArtifact> = emptyList(),
    val conversations: List<BackupConversation> = emptyList(), val messages: List<BackupMessage> = emptyList(),
)
// 八个行类型的字段和实体一一对应（日期 epoch day、时间 epoch 毫秒；tags、sourceEntryIds、attachments 是数组）：
BackupPlan(id, title, startDate, createdAt, updatedAt, config: BackupConfig)
BackupConfig(scheduleType, weekDays: Int, timesPerWeek: Int? , valueType, unit?, targetValue?, endDate?, totalTarget?, status)
BackupPlanRevision(id, planId, effectiveFrom, config)
BackupProgressLog(planId, date, value?, updatedAt)
BackupTask(id, title, date, doneAt?, createdAt, position)
BackupEntry(id, title?, content, category?, tags, createdAt, updatedAt, deletedAt?)
BackupArtifact(id, title, content, artifactType, sourceEntryIds, sourceStart?, sourceEnd?, conversationId?, createdAt, updatedAt, deletedAt?)
BackupConversation(id, kind, title, entryId?, refDate?, createdAt, updatedAt)
BackupMessage(id, conversationId, role, content, attachments, status, createdAt)

fun BackupData.problems(): List<String>          // BackupValidation.kt（domain）。空列表就是合格
enum class ImportResult { DONE, UNRECOGNISED, FAILED }
interface BackupStore {                            // 实现在 data
    suspend fun readAll(): BackupData
    suspend fun replaceAll(data: BackupData)       // 一个事务：先清空八张用户表，再按顺序写入
}
class BackupUseCases(store: BackupStore, clock: Clock) {
    suspend fun exportJson(out: OutputStream)
    suspend fun importJson(input: InputStream): ImportResult
}
```

- `problems()` 查：`app` 是 `DailyProgress`、`schemaVersion` 在 1 以内；每张表里 id 大于 0 且不重复（`progress_log` 看 `(planId, date)`）；必填的文字不是空白（计划的标题、记录的正文、成果的标题、对话的标题、消息的内容）；枚举都认识（排期类型、值的类型、状态、成果类型、对话类型、角色、消息状态）；引用都对得上（版本和记录指向存在的计划，消息指向存在的对话，成果的 `conversationId` 要么空要么存在）。
- `BackupCodec`：`encode` 输出缩进的 JSON（`prettyPrint = true`），`decode` 用 `ignoreUnknownKeys = true`，解析不了返回“无法识别”。
- `importJson`：解析 → `problems()` 非空 → `UNRECOGNISED`；`replaceAll` 抛异常 → `FAILED`（事务已经回滚）；否则 `DONE`。
- `replaceAll` 的顺序：计划、版本、记录、临时任务、对话、消息、记录条目、成果。导出含回收站里的记录和成果，不含 `ai_provider`。
- 设置首页（`page-settings`）：`AppTopBar("设置", onBack)`，一张卡片三行：`ListRow("AI 服务", subtitle = "还没有配置")`（计划（三）换成当前模型）、“数据”、“关于”。标签 `settings-ai`、`settings-data`、`settings-about`。
- 数据页（`page-data`）：`AppTopBar("数据", onBack)`，四行：`data-export-json` “导出全部数据”、`data-export-markdown` “导出工作区 Markdown”（任务 11 接上，本任务置灰）、`data-import` “导入数据”、`data-trash` “回收站”。页面顶部有 `message` 时一条提示（`app.notice` 底，红字，`data-message`）：
  - “已导出”
  - “文件无法识别”
  - “导入完成”
  - “导入没有完成，原来的数据没有变，请重试”
- 导入：选完文件先弹 `ConfirmDialog("导入数据？", "将覆盖当前所有数据，建议先导出备份", "导入", destructive = true)`，确认了才读。
- 关于页（`page-about`）：`AppTopBar("关于", onBack)`，一张卡片：应用名“日拱一卒”（大字）、“版本 {BuildConfig.VERSION_NAME}”、一段“数据全部保存在本机。只有你使用 AI 功能时，才会把你选中的内容发给你配置的服务商。”
- 文件选择器只在 `DataScreen` 里（`CreateDocument("application/json")`、`OpenDocument()`），`DataContent(state, actions)` 不碰它。

**Tests:**
- `BackupTest`（`:model`）：`a backup round trips through json`；`unknown fields are ignored`。
- `BackupValidationTest`：`a fresh export has no problems`；`a wrong app name or a newer schema is a problem`；`duplicate ids are a problem`；`dangling references are problems`；`an unknown enum value is a problem`。
- `BackupCodecTest`：`encode is indented and decode reads it back`；`broken json is unrecognised`。
- `BackupStoreImplTest`：`everything comes back after a replace`（先造齐八张表的数据，含回收站里的；读出来、清库、写回去，逐表比对条数和几个字段，含 tags 和 attachments 的 JSON）；`a replace that fails halfway leaves the data as it was`（校验放过去的重复 `(planId, date)` 记录让插入失败）。
- `DataViewModelTest`：`export writes a json file to the stream`（开头是 `{"app": "DailyProgress"`…）；`a good file imports and says so`；`an unrecognised file says so and changes nothing`；`a failed import says to retry`。
- `SettingsScreenTest`：`three rows lead to ai, data and about`。
- `DataScreenTest`：`four rows and the messages`；`import asks first and cancel does nothing`。
- `AboutScreenTest`：`shows the app name, version and the privacy note`。
- `AppShellTest`：把原来齿轮进设置的断言改成看到 `page-settings`；加 `settings leads to data and about and back`。

## Task 11: 工作区 Markdown、成果详情

**Files:**
- Create: `…/domain/workspace/WorkspaceMarkdown.kt`、`…/domain/usecase/workspace/ObserveArtifactDetail.kt`、`…/ui/workspace/ArtifactViewModel.kt`、`…/ui/workspace/ArtifactScreen.kt`
- Modify: `…/ui/settings/DataScreen.kt`、`DataViewModel.kt`（接上“导出工作区 Markdown”）、`…/ui/navigation/Routes.kt`（`ARTIFACT_DETAIL = "workspace/artifact/{artifactId}"`、`fun artifactDetail(id)`）、`…/ui/navigation/AppNavHost.kt`、`…/di/AppContainer.kt`
- Test: `…/domain/workspace/WorkspaceMarkdownTest.kt`、`…/ui/workspace/ArtifactViewModelTest.kt`、`…/ui/workspace/ArtifactScreenTest.kt`、`…/ui/settings/DataViewModelTest.kt`（加）

**Interfaces:**
- Produces:

```kotlin
object WorkspaceMarkdown {
    fun files(entries: List<WorkspaceEntry>, artifacts: List<Artifact>): List<Pair<String, String>>   // 文件名 → 内容
    fun writeZip(files: List<Pair<String, String>>, out: OutputStream)
    fun artifact(artifact: Artifact): String
    fun artifactFileName(artifact: Artifact): String     // “{保存日期} {类型}：{标题}.md”
}
data class ArtifactDetail(val artifact: Artifact, val sources: List<Pair<Long, String?>>)   // 来源记录的 id 和现在的标题（没有了是 null）
class ObserveArtifactDetail(artifacts: ArtifactRepository, workspace: WorkspaceRepository) { fun observe(id: Long): Flow<ArtifactDetail?> }
class ArtifactViewModel(artifactId: Long, observe: ObserveArtifactDetail, artifacts: ArtifactRepository) : ViewModel() {
    val uiState: StateFlow<ArtifactDetailUiState>        // detail、loading、confirmDelete、saved
    fun requestDelete(); fun cancelDelete(); fun delete()
    suspend fun exportTo(stream: OutputStream)
}
```

- `files()`：每条不在回收站里的记录一个文件（内容同 `EntryMarkdown.render`，带着它的成果）；不属于任何一条导出记录的成果（来源记录都找不到了，或者本来就没有来源记录）各自一个文件。文件名重复时在后面加 ` (2)`、` (3)`。
- 成果页（设计文档 4.7，`page-artifact`，本任务正文先按纯文本显示，Markdown 渲染和“编辑”留给计划（三））：`AppTopBar("成果", onBack)`。卡片：标题；小字“{类型} · {保存日期}”；“来源：n 条记录”（没有来源记录时不显示）下面每条一行（`artifact-source-{id}`），点回原记录；记录没有了显示“来源记录已删除”并且不能点；正文。底部：导出（`artifact-export`）、删除（`artifact-delete`，确认“删除这个成果？”、“30 天内可以在回收站恢复。”）。

**Tests:**
- `WorkspaceMarkdownTest`
  - `one file per entry, each carrying its own artifacts`
  - `artifacts without an exported entry get a file of their own`
  - `names lose illegal characters and duplicates get a number`
  - `a zip holds every file with its name`
- `ArtifactViewModelTest`：`sources resolve to their current titles`（来源改了名字以后跟着变；删掉了是空）；`delete moves the artifact to the trash`；`export writes the artifact file`。
- `ArtifactScreenTest`：`the card shows the title, type, date and body`；`sources open their entries and a deleted source says so`；`no sources means no source line`；`delete asks first`。
- `DataViewModelTest` 加 `exporting markdown writes a zip with one file per entry`。
- `AppShellTest` 加 `an artifact row opens the artifact`。

## Task 12: 出图检查和真机只读检查

**Files:**
- Create: `docs/screenshots/15a-…` 起的截图
- Modify: 任务 1–11 里看出问题的地方（改行为的地方照常先写测试）
- Test: 一次性的 `TmpRendersTest`（不提交）

- [ ] 写一个临时的 `TmpRendersTest`：用 fixture 数据把新页面各渲染一张（`w393dp-h873dp-xxhdpi`，`drawPage()` 存成 PNG 到 `/tmp/renders/`）：工作区（有记录、有筛选圆点）、成果分页、筛选弹层、快速记录（有内容、带字数）、分类弹层、记录详情（有相关、成果、对话）、找相关记录（勾了两条）、回收站（两类都有）、设置、数据、关于、成果详情。浅色和深色各一套，另加工作区和记录详情的 1.3 倍字体。一个测试方法只 `setContent` 一次。
- [ ] 逐张看：和设计文档第 4 节、样式图对不对得上，有没有挤、挡、裁字、颜色不对。
- [ ] 真机（只看不改）：装上以后截空状态——工作区、新的记录页（不输入，直接返回）、设置、数据、关于、回收站。补拍上一轮审查建议的两张：1.3 倍字体的计划列表、时长计划的详情页。屏幕锁着就跳过，在汇报里说明。看完恢复手机设置，退回桌面。
- [ ] 截图放进 `docs/screenshots/`（`15a` 起），提交。
