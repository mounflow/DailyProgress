package com.dailyprogress.app.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.dailyprogress.app.ai.AiService
import com.dailyprogress.app.ai.AiServiceImpl
import com.dailyprogress.app.ai.provider.OpenAiCompatAdapter
import com.dailyprogress.app.data.db.AppDatabase
import com.dailyprogress.app.data.export.BackupCodec
import com.dailyprogress.app.data.export.BackupStoreImpl
import com.dailyprogress.app.data.sync.LanSync
import com.dailyprogress.app.data.prefs.AppSettingsRepositoryImpl
import com.dailyprogress.app.data.repository.AiConfigRepositoryImpl
import com.dailyprogress.app.data.security.ApiKeyCipher
import com.dailyprogress.app.data.security.KeyProvider
import com.dailyprogress.app.data.security.KeystoreKeyProvider
import com.dailyprogress.app.data.repository.ArtifactRepositoryImpl
import com.dailyprogress.app.data.repository.ConversationRepositoryImpl
import com.dailyprogress.app.data.repository.PlanRepositoryImpl
import com.dailyprogress.app.data.repository.ProgressRepositoryImpl
import com.dailyprogress.app.data.repository.TaskRepositoryImpl
import com.dailyprogress.app.data.repository.WorkspaceRepositoryImpl
import com.dailyprogress.app.domain.repository.AiConfigRepository
import com.dailyprogress.app.domain.repository.AppSettingsRepository
import com.dailyprogress.app.domain.repository.ArtifactRepository
import com.dailyprogress.app.domain.repository.ConversationRepository
import com.dailyprogress.app.domain.repository.PlanRepository
import com.dailyprogress.app.domain.repository.ProgressRepository
import com.dailyprogress.app.domain.repository.TaskRepository
import com.dailyprogress.app.domain.repository.WorkspaceRepository
import com.dailyprogress.app.domain.usecase.plan.ObservePlanDetail
import com.dailyprogress.app.domain.usecase.plan.ObservePlanList
import com.dailyprogress.app.domain.usecase.plan.PlanSuggestionSlot
import com.dailyprogress.app.domain.usecase.plan.ObserveStageGoal
import com.dailyprogress.app.domain.usecase.plan.PlanUseCases
import com.dailyprogress.app.domain.usecase.stats.ObserveStats
import com.dailyprogress.app.domain.usecase.today.ManageTasks
import com.dailyprogress.app.domain.usecase.workspace.ExportWorkspace
import com.dailyprogress.app.domain.usecase.workspace.FindRelated
import com.dailyprogress.app.domain.usecase.workspace.ObserveArtifactDetail
import com.dailyprogress.app.domain.usecase.workspace.ObserveEntryDetail
import com.dailyprogress.app.domain.usecase.workspace.ObserveWorkspace
import com.dailyprogress.app.domain.usecase.settings.BackupUseCases
import com.dailyprogress.app.domain.usecase.sync.SyncUseCases
import com.dailyprogress.app.domain.usecase.today.ObserveDay
import com.dailyprogress.app.domain.usecase.today.RecordProgress
import com.dailyprogress.app.domain.usecase.ai.AttachmentSource
import com.dailyprogress.app.domain.usecase.ai.ChatUseCases
import com.dailyprogress.app.domain.usecase.ai.DataEngine
import com.dailyprogress.app.domain.usecase.ai.ExtractKeywords
import com.dailyprogress.app.domain.usecase.ai.RelatedKeywords
import com.dailyprogress.app.domain.usecase.ai.SaveArtifact
import com.dailyprogress.app.domain.usecase.ai.ConversationStart
import com.dailyprogress.app.domain.usecase.ai.StartConversation
import com.dailyprogress.app.domain.usecase.ai.SuggestPlan
import com.dailyprogress.app.domain.usecase.ai.FetchModels
import com.dailyprogress.app.domain.usecase.ai.TestConnection
import com.dailyprogress.app.domain.usecase.workspace.TrashUseCases
import com.dailyprogress.app.ui.plans.PlanAssistViewModel
import com.dailyprogress.app.ui.plans.PlanDetailViewModel
import com.dailyprogress.app.ui.plans.PlanEditorViewModel
import com.dailyprogress.app.ui.plans.PlanListViewModel
import com.dailyprogress.app.ui.plans.StageGoalViewModel
import com.dailyprogress.app.ui.workspace.ArtifactEditorViewModel
import com.dailyprogress.app.ui.workspace.ArtifactViewModel
import com.dailyprogress.app.ui.stats.StatsViewModel
import com.dailyprogress.app.ui.today.TodayViewModel
import com.dailyprogress.app.ui.workspace.EntryDetailViewModel
import com.dailyprogress.app.ui.ai.ChatHistoryViewModel
import com.dailyprogress.app.ui.ai.ChatViewModel
import com.dailyprogress.app.ui.settings.AiSettingsViewModel
import com.dailyprogress.app.ui.settings.DataViewModel
import com.dailyprogress.app.ui.settings.ProviderEditorViewModel
import com.dailyprogress.app.ui.settings.SettingsViewModel
import com.dailyprogress.app.ui.settings.TrashViewModel
import com.dailyprogress.app.ui.sync.SyncViewModel
import com.dailyprogress.app.ui.workspace.EntryEditorViewModel
import com.dailyprogress.app.ui.workspace.RelatedViewModel
import com.dailyprogress.app.ui.workspace.WorkspaceViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

class AppContainer(
    val database: AppDatabase,
    val clock: Clock = Clock.systemDefaultZone(),
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
    settingsStore: DataStore<Preferences>,
    keyProvider: KeyProvider = KeystoreKeyProvider,
    aiService: AiService = AiServiceImpl(OpenAiCompatAdapter()),
    /** 这个容器关掉时要跟着收掉的东西（测试里是设置文件的写入协程）。应用里不用关，所以是空的 */
    private val release: () -> Unit = {},
) {
    /** 本机的设置文件：草稿和 AI 的配置（当前服务商、当前模型、关键词开关）共用这一个 */
    val settings: AppSettingsRepository = AppSettingsRepositoryImpl(settingsStore)
    val aiConfigRepository: AiConfigRepository = AiConfigRepositoryImpl(database.aiDao(), ApiKeyCipher(keyProvider), settingsStore, computeDispatcher, clock)
    val aiService: AiService = aiService

    val planRepository: PlanRepository = PlanRepositoryImpl(database, clock)
    val progressRepository: ProgressRepository = ProgressRepositoryImpl(database.progressDao(), database.planDao(), database.syncDao(), clock)
    val taskRepository: TaskRepository = TaskRepositoryImpl(database.taskDao(), database.syncDao(), clock)
    val workspaceRepository: WorkspaceRepository = WorkspaceRepositoryImpl(database.workspaceDao(), database.syncDao(), clock)
    val artifactRepository: ArtifactRepository = ArtifactRepositoryImpl(database.aiDao(), database.syncDao(), clock)
    val conversationRepository: ConversationRepository = ConversationRepositoryImpl(database.aiDao(), database.syncDao(), clock)

    val observeDay = ObserveDay(planRepository, taskRepository, computeDispatcher)
    val recordProgress = RecordProgress(progressRepository)
    val manageTasks = ManageTasks(taskRepository)

    val observePlanList = ObservePlanList(planRepository, computeDispatcher)
    val observePlanDetail = ObservePlanDetail(planRepository, computeDispatcher)
    val observeStageGoal = ObserveStageGoal(planRepository, computeDispatcher)
    val planUseCases = PlanUseCases(planRepository)
    val observeStats = ObserveStats(planRepository, taskRepository, computeDispatcher)
    val observeWorkspace = ObserveWorkspace(workspaceRepository, artifactRepository, computeDispatcher)
    val observeEntryDetail = ObserveEntryDetail(workspaceRepository, artifactRepository, conversationRepository, computeDispatcher)

    fun todayViewModel(): TodayViewModel = TodayViewModel(observeDay, recordProgress, manageTasks, clock, aiConfigRepository)
    fun planListViewModel(): PlanListViewModel = PlanListViewModel(observePlanList, clock)
    fun planEditorViewModel(planId: Long?): PlanEditorViewModel = PlanEditorViewModel(planId, planUseCases, clock, planSuggestionSlot)
    fun planDetailViewModel(planId: Long): PlanDetailViewModel = PlanDetailViewModel(planId, observePlanDetail, planUseCases, recordProgress, clock)
    fun statsViewModel(): StatsViewModel = StatsViewModel(observeStats, clock, aiConfigRepository)
    fun stageGoalViewModel(planId: Long): StageGoalViewModel = StageGoalViewModel(planId, observeStageGoal, clock)
    fun entryEditorViewModel(entryId: Long?): EntryEditorViewModel = EntryEditorViewModel(entryId, workspaceRepository, settings, clock)
    fun workspaceViewModel(): WorkspaceViewModel = WorkspaceViewModel(observeWorkspace, clock)
    fun entryDetailViewModel(entryId: Long): EntryDetailViewModel = EntryDetailViewModel(entryId, observeEntryDetail, workspaceRepository, clock, aiConfigRepository)
    val findRelated = FindRelated(workspaceRepository, computeDispatcher)
    fun relatedViewModel(entryId: Long): RelatedViewModel = RelatedViewModel(entryId, findRelated, relatedKeywords)

    val observeArtifactDetail = ObserveArtifactDetail(artifactRepository, workspaceRepository)
    val exportWorkspace = ExportWorkspace(workspaceRepository, artifactRepository)

    val trashUseCases = TrashUseCases(workspaceRepository, artifactRepository, clock)
    fun trashViewModel(): TrashViewModel = TrashViewModel(trashUseCases)

    val backupStore = BackupStoreImpl(database, clock)
    val backupUseCases = BackupUseCases(backupStore, BackupCodec)
    val syncUseCases = SyncUseCases(LanSync(backupStore, BackupCodec, clock))
    fun dataViewModel(): DataViewModel = DataViewModel(backupUseCases, exportWorkspace)
    fun syncViewModel(): SyncViewModel = SyncViewModel(syncUseCases)
    fun settingsViewModel(): SettingsViewModel = SettingsViewModel(aiConfigRepository)
    fun aiSettingsViewModel(): AiSettingsViewModel = AiSettingsViewModel(aiConfigRepository)
    fun chatViewModel(conversationId: Long?, start: ConversationStart?): ChatViewModel =
        ChatViewModel(conversationId, start, chatUseCases, startConversation, saveArtifact, attachmentSource, aiConfigRepository, clock)
    fun chatHistoryViewModel(): ChatHistoryViewModel = ChatHistoryViewModel(conversationRepository, clock)
    fun providerEditorViewModel(providerId: Long?): ProviderEditorViewModel = ProviderEditorViewModel(providerId, aiConfigRepository, testConnection, fetchModels, clock)
    fun artifactViewModel(artifactId: Long): ArtifactViewModel = ArtifactViewModel(artifactId, observeArtifactDetail, artifactRepository, clock)
    fun artifactEditorViewModel(artifactId: Long): ArtifactEditorViewModel = ArtifactEditorViewModel(artifactId, artifactRepository, clock)

    // AI（计划三）：附带资料从哪来、怎么开一个对话、怎么发和存、几个一次性的请求
    val attachmentSource = AttachmentSource(workspaceRepository, planRepository, taskRepository, clock, computeDispatcher)
    val dataEngine = DataEngine(workspaceRepository, planRepository, taskRepository, progressRepository, artifactRepository, clock)
    val startConversation = StartConversation(conversationRepository, workspaceRepository, clock)
    val chatUseCases = ChatUseCases(conversationRepository, aiConfigRepository, attachmentSource, aiService, clock, dataEngine)
    val saveArtifact = SaveArtifact(artifactRepository, conversationRepository)
    val extractKeywords = ExtractKeywords(aiConfigRepository, aiService)
    val relatedKeywords = RelatedKeywords(aiConfigRepository, extractKeywords)
    val suggestPlan = SuggestPlan(aiConfigRepository, aiService, clock)
    /** “AI 帮我制定”交给新建计划页的那份建议：只在内存里，取一次就没了 */
    val planSuggestionSlot = PlanSuggestionSlot()
    fun planAssistViewModel(): PlanAssistViewModel = PlanAssistViewModel(aiConfigRepository, suggestPlan, planSuggestionSlot, clock)
    val testConnection = TestConnection(aiService)
    val fetchModels = FetchModels(aiService)

    /** 应用一启动就要做、又不该挡着界面的事在这里跑。一个任务出错不带塌别的任务 */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 启动时把回收站里过期的东西清掉（PRD 6.10）。出错只吞掉：不能因为清理失败让应用起不来 */
    fun purgeTrashOnStart() {
        appScope.launch { runCatching { trashUseCases.purgeExpired() } }
    }

    /** 测试建出来的容器用完以后调。应用进程活着的时候容器一直活着，不调 */
    fun close() = release()
}
