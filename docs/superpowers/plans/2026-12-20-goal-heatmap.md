# 阶段目标页 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 阶段目标卡片能点开，进一页按月排的热力图，整个目标期每一天的格子一屏看全。

**Architecture:** 不加表。`domain/stats` 加纯函数 `StatsCalculator.goalMonths`，把目标期拆成一个个整月；新用例 `ObserveStageGoal` 把目标、月历和“今天”交给新的 `StageGoalViewModel`。界面加一个组件 `MonthGrid` 和一页 `StageGoalScreen`，路由 `plans/goal/{planId}`。`StageGoalCard` 加一个可选的 `onClick`，今日页和计划详情页的卡片都用它进这一页。

**Tech Stack:** 同计划（一）：Kotlin 2.5.0、Jetpack Compose（BOM 2026.12.00，Material 3 1.5.0）、Navigation 2.10.2、Room 2.8.5、Robolectric 4.18.1。

**Spec:** `docs/superpowers/specs/2026-12-20-goal-heatmap-design.md`。

## Global Constraints

与 `docs/superpowers/plans/2026-12-20-daily-progress-mvp-01-core.md` 的 Global Constraints 和“约定”完全相同。与本计划直接相关的几条（数值都是设计文档定下来的）：

- **排法**：一行 4 个月历，月历之间隔 8dp，月历行之间隔 12dp。格宽 =（可用宽度 − 24dp）÷ 28，每天占一格，四边各留 1dp 的缝再上色，圆角 2dp。月历里周一到周日是 7 列，行数 = ⌈（1 号前面空几天 + 当月天数）÷ 7⌉。
- **今天**：那一格外面加一圈 1dp、圆角 3dp 的边框（`colorScheme.onSurface`），里面留 2dp 的缝。
- **颜色**和计划详情页的热力图相同：完成 `primary`，部分完成 `primary.copy(alpha = 0.45f)`，未完成 `outlineVariant`，不计入和还没到都是 `surfaceContainerHigh`。
- **标签**都用 `labelSmall`、`onSurfaceVariant`，只写一行。月份写在月历左上角：第一个月历和每年 1 月用 `Formatting.monthLabel`（“2026年12月”），其余写“M月”；带年份的文字比 7 × 格宽 − 2dp 还宽时只写“M月”。星期只在第一行月历的上方、对着第一个月历的 7 列标一次；“一”字比一格宽时只留 一、四、日。
- **只看不记**：格子不能点；这一页没有编辑、暂停、结束、删除，也不放入口跳到计划详情页。
- **文案**只有这几句，不另写：“整个目标期的记录”、“2026年12月20日–2027年12月19日 · 共 365 天”（`Formatting.goalRange`，日期之间用 `Formatting.rangeLabel` 同款的 “–”）、“这个计划没有阶段目标”、“计划不存在”、“查看整个目标期的记录”（箭头的 `contentDescription`）。卡片左上写“阶段目标”，标题栏写计划名。
- **一屏看全**：一年的目标在这台手机上（1080×2400、440dpi，即 393×873dp；状态栏 80px 即 29dp，手势条 44px 即 16dp）不用滚动。
- **路由和标签**：`Routes.PLAN_GOAL = "plans/goal/{planId}"`、`Routes.planGoal(planId)`；页面 `page-stage-goal`，格子区 `goal-grid`，月历 `goal-month-2026-12`，格子 `goal-cell-2026-12-20`，今天 `goal-today`。这一页没有底部标签栏，和计划详情页一样。
- 路径约定：`…/` 代表 `app/src/main/java/com/dailyprogress/app/` 或 `app/src/test/java/com/dailyprogress/app/`。测试辅助在 `…/testutil/`。
- 界面测试写法同计划（一）：Robolectric + `createComposeRule()`，类上三行注解 `@RunWith(RobolectricTestRunner::class)`、`@GraphicsMode(GraphicsMode.Mode.NATIVE)`、`@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")`；方法上再写 `@Config(qualifiers = …)` 换屏幕。
- 本计划用到的几个实测结论（2026-12-20 在本机 Robolectric 下试过）：
  - `节点.captureToImage().toPixelMap()[x, y]` 能读到格子的真实颜色。半透明的颜色是叠在背景上量的：要和确定的数比，就把组件放在 `Surface(color = Color.White)` 里，期望值按 sRGB 分量线性混合算。
  - Robolectric 里没有状态栏和导航栏，页面占满整个屏幕；要按手机算，就从页面高度里减掉 29dp + 16dp。Robolectric 的文字行高比名义值高约 1/6，所以量出来的页面比手机上略高，留的余量偏保守。
  - `onAllNodes(…)` 是接口自带的成员，不要 import。

## Review Focus

设计文档隐含、但各任务的常规测试不一定会碰到的五种情况。每种在这里列一次，测试放到负责它的任务里。

1. **目标期的头尾不是月初、月末。** 第一个月和最后一个月都只有一部分日子；目标期外的格子不能画，天数也不能多算。→ 任务 1 `each month holds only the days inside the goal period`，任务 3 `every day of the goal period is drawn and nothing outside it`。
2. **有的月份占 6 周，2 月只占 4 周。** 每个月历高度不同，下一行月历要排在这一行最高的那个下面。→ 任务 3 `a six-week month pushes the next row of calendars down`。
3. **今天不在目标期里**：还没开始，或者过了截止日期。不能多画一圈“今天”，月历到截止日期为止。→ 任务 2 `after the deadline every day has a state and the calendars end at the deadline`，任务 3 `no day is ringed when today is outside the goal period`。
4. **窄屏、大字号、矮屏。** 带年份的月份标签和“一 二 三 …”放不下时要降级，不能裁掉或叠在一起；矮屏上要能滚动到最后一行。→ 任务 3 `on a narrow screen with large text the year drops out of the labels and the weekday row thins out`，任务 4 `on a short screen with large text the last month can be scrolled to`。
5. **开着这一页的时候计划变了**：去掉了阶段总量，或者计划没了。页面要说话，不能崩。→ 任务 2 `taking the stage total away while the page is open empties the page`、`a missing plan gives loaded with no data`。

---

### Task 1: 领域——把目标期拆成一个个整月

**Files:**
- Create: `…/domain/stats/GoalMonth.kt`
- Modify: `…/domain/stats/StatsCalculator.kt`（加 `goalMonths`）
- Test: `…/domain/stats/GoalMonthsTest.kt`

**Interfaces:**
- Produces:

  ```kotlin
  /** 目标期里的一个月：这个月里属于目标期的日子，按日期先后 */
  data class GoalMonth(val month: YearMonth, val days: List<GoalDay>)

  /** 目标期里的一天。state 是 null 表示还没到（今天之后） */
  data class GoalDay(val date: LocalDate, val state: HistoryCellState?)
  ```

  ```kotlin
  /**
   * 把目标期拆成一个个整月，从开始日期所在的月到截止日期所在的月，按时间先后。
   * 每个月只含目标期内的日子：开始日期之前、截止日期之后的日子不算。
   * cells 是 historyCells(history, goal.startDate, goal.endDate, today) 的结果：今天及之前的日子有格子，之后的日子没有，state 记成 null。
   * 截止日期早于开始日期时是空表。
   */
  fun goalMonths(goal: StageGoal, cells: List<PlanHistoryCell>): List<GoalMonth>
  ```

  写法：月份从 `YearMonth.from(goal.startDate)` 走到 `YearMonth.from(goal.endDate)`；每个月的日子从 `maxOf(当月 1 号, goal.startDate)` 走到 `minOf(当月月末, goal.endDate)`；状态从 `cells.associateBy { it.date }` 里取，取不到就是 null。

- [x] **Step 1: 写失败的测试** `GoalMonthsTest.kt`（纯 JUnit，不要 Robolectric）

  ```kotlin
  class GoalMonthsTest {
      // 2026-12-20 是周日，2027-12-19 也是周日
      private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 0.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 1, 0, PlanStatus.ACTIVE)
      private fun cells(vararg given: Pair<String, HistoryCellState>) = given.map { PlanHistoryCell(d(it.first), it.second) }

      @Test fun `a year is split into the months it touches, in order`() {
          val months = StatsCalculator.goalMonths(goal, emptyList())
          assertEquals(13, months.size)
          assertEquals(YearMonth.of(2026, 12), months.first().month)
          assertEquals((1..12).map { YearMonth.of(2027, it) }, months.drop(1).map { it.month })
      }

      @Test fun `each month holds only the days inside the goal period`() {
          val months = StatsCalculator.goalMonths(goal, emptyList()).associateBy { it.month }
          assertEquals((20..31).map { d("2026-12-%02d".format(it)) }, months.getValue(YearMonth.of(2026, 12)).days.map { it.date })
          assertEquals((1..19).map { d("2027-12-%02d".format(it)) }, months.getValue(YearMonth.of(2027, 12)).days.map { it.date })
          assertEquals(31, months.getValue(YearMonth.of(2027, 1)).days.size)
          assertEquals(365, months.values.sumOf { it.days.size })
      }

      @Test fun `days that have a cell carry its state and the rest are not yet`() {
          val months = StatsCalculator.goalMonths(goal, cells("2026-12-20" to HistoryCellState.DONE, "2026-12-21" to HistoryCellState.MISSED))
          val december = months.first().days
          assertEquals(HistoryCellState.DONE, december[0].state)
          assertEquals(HistoryCellState.MISSED, december[1].state)
          assertTrue(december.drop(2).all { it.state == null })
          assertTrue(months.drop(1).all { m -> m.days.all { it.state == null } })
      }

      @Test fun `a goal that starts and ends on one day is a single month with a single day`() {
          val oneDay = goal.copy(startDate = d("2027-02-14"), endDate = d("2027-02-14"), totalDays = 1)
          val months = StatsCalculator.goalMonths(oneDay, cells("2027-02-14" to HistoryCellState.PARTIAL))
          assertEquals(YearMonth.of(2027, 2), months.single().month)
          assertEquals(listOf(GoalDay(d("2027-02-14"), HistoryCellState.PARTIAL)), months.single().days)
      }

      @Test fun `a goal that ends before it starts has no months`() {
          assertTrue(StatsCalculator.goalMonths(goal.copy(startDate = d("2027-01-05"), endDate = d("2027-01-04")), emptyList()).isEmpty())
      }
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.GoalMonthsTest"`
  Expected: 编译失败，`Unresolved reference: goalMonths`、`GoalDay`。

- [x] **Step 3: 实现** `GoalMonth.kt` 和 `StatsCalculator.goalMonths`。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.*"`
  Expected: 全部通过。

- [x] **Step 5: 提交**

  ```bash
  git add app/src/main/java/com/dailyprogress/app/domain/stats/GoalMonth.kt app/src/main/java/com/dailyprogress/app/domain/stats/StatsCalculator.kt app/src/test/java/com/dailyprogress/app/domain/stats/GoalMonthsTest.kt
  git commit -m "阶段目标页：把目标期拆成一个个整月"
  ```

---

### Task 2: 文案、用例 `ObserveStageGoal` 和 `StageGoalViewModel`

**Files:**
- Modify: `…/domain/stats/Formatting.kt`（加 `goalRange`；`totalHint` 里拼日期的那句改用同一个私有函数）
- Create: `…/domain/usecase/plan/ObserveStageGoal.kt`
- Create: `…/ui/plans/StageGoalViewModel.kt`
- Modify: `…/di/AppContainer.kt`
- Test: `…/domain/stats/FormattingTest.kt`、`…/ui/plans/StageGoalViewModelTest.kt`

**Interfaces:**
- Consumes: `StatsCalculator.stageGoal`、`StatsCalculator.historyCells`、`StatsCalculator.goalMonths`（任务 1）。
- Produces:

  ```kotlin
  /** “2026年12月20日–2027年12月19日 · 共 365 天” */
  fun goalRange(goal: StageGoal): String
  ```

  ```kotlin
  data class StageGoalData(
      val title: String,                  // 计划名，标题栏用
      val goal: StageGoal?,               // 计划现在没有阶段目标（比如这一页开着的时候被改掉了）时是 null
      val months: List<GoalMonth>,        // 没有目标时是空表
      val today: LocalDate,
  )

  class ObserveStageGoal(
      private val planRepository: PlanRepository,
      private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
  ) {
      /** 计划不存在时发 null */
      fun observe(planId: Long, today: Flow<LocalDate>): Flow<StageGoalData?>   // 写法同 ObservePlanDetail.observe
      fun build(history: PlanHistory, today: LocalDate): StageGoalData
  }
  ```

  `build`：`goal = StatsCalculator.stageGoal(history, today)`；有目标时 `months = StatsCalculator.goalMonths(goal, StatsCalculator.historyCells(history, goal.startDate, goal.endDate, today))`。

  ```kotlin
  data class StageGoalUiState(
      val data: StageGoalData?,       // loaded 为 true 时还是 null：计划不存在；data.goal 为 null：计划没有阶段目标
      val loaded: Boolean,
  )

  class StageGoalViewModel(
      private val planId: Long,
      observeStageGoal: ObserveStageGoal,
      private val clock: Clock,
  ) : ViewModel() {
      val uiState: StateFlow<StageGoalUiState>
      fun refreshToday()
  }
  ```
  写法照 `PlanDetailViewModel` 的前 55 行：`_today` 起于 `LocalDate.now(clock)`，`init` 里订阅，收到数据就 `copy(data = …, loaded = true)`。

  `AppContainer`：`val observeStageGoal = ObserveStageGoal(planRepository, computeDispatcher)`，`fun stageGoalViewModel(planId: Long) = StageGoalViewModel(planId, observeStageGoal, clock)`。

- [x] **Step 1: 写失败的测试**

  `FormattingTest.kt` 加一个（`goal(...)` 是这个类里已有的辅助函数）：

  ```kotlin
  @Test fun `the goal range names both dates with the year and counts the days`() {
      val g = goal().copy(startDate = d("2026-12-20"), endDate = d("2027-12-19"), totalDays = 365)
      assertEquals("2026年12月20日–2027年12月19日 · 共 365 天", Formatting.goalRange(g))
  }
  ```

  `StageGoalViewModelTest.kt`（写法照 `PlanDetailViewModelTest`）：

  ```kotlin
  @RunWith(RobolectricTestRunner::class)
  class StageGoalViewModelTest {
      @get:Rule val main = MainDispatcherRule()

      // 本地时间 2026-12-20 10:00，周日
      private val clock = MutableClock(Instant.parse("2026-12-20T02:00:00Z"), ZoneId.of("Asia/Shanghai"))
      private lateinit var container: AppContainer

      @Before fun setUp() { container = createTestContainer(clock) }
      @After fun tearDown() { container.database.close() }

      private val pushup = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "pcs", targetValue = 30.0, endDate = d("2027-12-19"), totalTarget = 10000.0)

      /** 2026-12-10（周四）开始。12-10 记 47（完成），12-11 没记（未完成），12-12 记 10（部分完成） */
      private suspend fun pushupPlan(): Long {
          val id = container.planRepository.create(pushup, d("2026-12-10"))
          container.progressRepository.save(id, d("2026-12-10"), 47.0)
          container.progressRepository.save(id, d("2026-12-12"), 10.0)
          return id
      }

      @Test fun `the page carries the plan name, today, the goal, and a calendar for every month of the goal period`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          val data = vm.uiState.value.data!!
          assertTrue(vm.uiState.value.loaded)
          assertEquals("Pushup", data.title); assertEquals(d("2026-12-20"), data.today)
          assertEquals(id, data.goal!!.planId); assertEquals(57.0, data.goal!!.done, 1e-9); assertEquals(375, data.goal!!.totalDays)
          assertEquals(13, data.months.size)
          assertEquals(YearMonth.of(2026, 12), data.months.first().month); assertEquals(YearMonth.of(2027, 12), data.months.last().month)
          assertEquals(375, data.months.sumOf { it.days.size })
      }

      @Test fun `days up to today show done, partial, or missed, and the rest are not yet`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          val days = vm.uiState.value.data!!.months.first().days
          assertEquals(HistoryCellState.DONE, days.first { it.date == d("2026-12-10") }.state)
          assertEquals(HistoryCellState.MISSED, days.first { it.date == d("2026-12-11") }.state)
          assertEquals(HistoryCellState.PARTIAL, days.first { it.date == d("2026-12-12") }.state)
          assertEquals(HistoryCellState.MISSED, days.first { it.date == d("2026-12-20") }.state)      // 今天还没记
          assertNull(days.first { it.date == d("2026-12-21") }.state)
          assertTrue(vm.uiState.value.data!!.months.drop(1).all { m -> m.days.all { it.state == null } })
      }

      @Test fun `after the deadline every day has a state and the calendars end at the deadline`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          clock.advance(Duration.ofDays(400))                                                  // 2028-01-24，过了截止日期
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          val data = vm.uiState.value.data!!
          assertTrue(data.goal!!.deadlinePassed)
          assertEquals(13, data.months.size)
          assertEquals(d("2027-12-19"), data.months.last().days.last().date)
          assertTrue(data.months.all { m -> m.days.none { it.state == null } })
      }

      @Test fun `a plan without a stage goal gives data with no goal and no calendars`() = runTest(main.dispatcher) {
          val id = container.planRepository.create(PlanInput("背单词", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", targetValue = 50.0), d("2026-12-10"))
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          assertTrue(vm.uiState.value.loaded)
          assertEquals("背单词", vm.uiState.value.data!!.title)
          assertNull(vm.uiState.value.data!!.goal); assertTrue(vm.uiState.value.data!!.months.isEmpty())
      }

      @Test fun `a paused plan still has its page, and the paused days do not count`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          container.planRepository.setStatus(id, PlanStatus.PAUSED, d("2026-12-15"))
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          val days = vm.uiState.value.data!!.months.first().days
          assertEquals(PlanStatus.PAUSED, vm.uiState.value.data!!.goal!!.status)
          assertEquals(HistoryCellState.DONE, days.first { it.date == d("2026-12-10") }.state)
          assertEquals(HistoryCellState.EXCLUDED, days.first { it.date == d("2026-12-15") }.state)
          assertNull(days.first { it.date == d("2026-12-21") }.state)
      }

      @Test fun `a missing plan gives loaded with no data`() = runTest(main.dispatcher) {
          val vm = container.stageGoalViewModel(99); advanceUntilIdle()
          assertTrue(vm.uiState.value.loaded); assertNull(vm.uiState.value.data)
      }

      @Test fun `midnight rollover moves today forward after refresh`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          assertEquals(d("2026-12-20"), vm.uiState.value.data!!.today)
          clock.advance(Duration.ofHours(24)); vm.refreshToday(); advanceUntilIdle()
          assertEquals(d("2026-12-21"), vm.uiState.value.data!!.today)
          assertEquals(HistoryCellState.MISSED, vm.uiState.value.data!!.months.first().days.first { it.date == d("2026-12-21") }.state)
      }

      @Test fun `taking the stage total away while the page is open empties the page`() = runTest(main.dispatcher) {
          val id = pushupPlan()
          val vm = container.stageGoalViewModel(id); advanceUntilIdle()
          assertNotNull(vm.uiState.value.data!!.goal)
          container.planRepository.update(id, pushup.copy(totalTarget = null), d("2026-12-20"), reactivate = false); advanceUntilIdle()
          assertEquals("Pushup", vm.uiState.value.data!!.title)
          assertNull(vm.uiState.value.data!!.goal); assertTrue(vm.uiState.value.data!!.months.isEmpty())
      }
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.StageGoalViewModelTest" --tests "com.dailyprogress.app.domain.stats.FormattingTest"`
  Expected: 编译失败，`Unresolved reference: goalRange`、`stageGoalViewModel`。

- [x] **Step 3: 实现** `Formatting.goalRange`、`ObserveStageGoal`、`StageGoalViewModel`、`AppContainer` 的两处。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.*" --tests "com.dailyprogress.app.domain.stats.*"`
  Expected: 全部通过。

- [x] **Step 5: 提交**

  ```bash
  git add app/src/main/java/com/dailyprogress/app/domain/stats/Formatting.kt app/src/main/java/com/dailyprogress/app/domain/usecase/plan/ObserveStageGoal.kt app/src/main/java/com/dailyprogress/app/ui/plans/StageGoalViewModel.kt app/src/main/java/com/dailyprogress/app/di/AppContainer.kt app/src/test/java/com/dailyprogress/app/domain/stats/FormattingTest.kt app/src/test/java/com/dailyprogress/app/ui/plans/StageGoalViewModelTest.kt
  git commit -m "阶段目标页：用例和状态"
  ```

---

### Task 3: 组件 `MonthGrid`

**Files:**
- Create: `…/ui/components/MonthGrid.kt`
- Test: `…/ui/components/MonthGridTest.kt`

**Interfaces:**
- Consumes: `GoalMonth`、`GoalDay`（任务 1），`Formatting.monthLabel`。
- Produces:

  ```kotlin
  /** 整个目标期的热力图，按月排：一行 4 个月历，周一到周日 7 列。只看，不能点。 */
  @Composable
  fun MonthGrid(months: List<GoalMonth>, today: LocalDate, modifier: Modifier = Modifier)
  ```

  内部结构（都按 Global Constraints 的数值）：
  - 外层 `BoxWithConstraints`，带标签 `goal-grid`；`pitch = (maxWidth - 8.dp * 3) / 28`。
  - 一个 `Column`，行距 12dp：第一行是星期标签，宽 `pitch * 7`；后面 `months.chunked(4)` 每一行是一个 `Row`，月历之间隔 8dp，顶边对齐。
  - 一个月历是一个宽 `pitch * 7` 的 `Column`，标签 `goal-month-$month`：月份标签在上，下面每周一个 `Row`，每天一格。某个位置算出来不是目标期里的日子（上个月或下个月的、开始日期之前的、截止日期之后的）就放一个 `pitch` 宽的空位。
    位置到日期：`当月 1 号.plusDays(row * 7 + column - leading)`，`leading = 1 号的星期 - 1`；再在 `month.days.associateBy { it.date }` 里找这一天。
  - 一格（标签 `goal-cell-$date`）是 `pitch` 见方的 `Box`：今天的话里面先放一个铺满、带边框的 `Box`（标签 `goal-today`），再放上色的那一层，今天留 2dp 的缝，其余留 1dp。
  - 月份标签和星期标签的降级规则各用 `rememberTextMeasurer` 量一次文字宽度再决定。

- [x] **Step 1: 写失败的测试** `MonthGridTest.kt`

  ```kotlin
  @RunWith(RobolectricTestRunner::class)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  @Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
  class MonthGridTest {
      @get:Rule val compose = createComposeRule()

      // 2026-12-20 是周日。12 月 1 日是周二，所以 20 日在 12 月月历的第 3 行第 7 列
      private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 0.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 3, 0, PlanStatus.ACTIVE)
      private val today = d("2026-12-22")

      /** 没给格子的日子都还在“还没到”那边 */
      private fun months(vararg cells: Pair<String, HistoryCellState>) =
          StatsCalculator.goalMonths(goal, cells.map { PlanHistoryCell(d(it.first), it.second) })

      /** 宽 360dp 时格宽正好 12dp，一个月历 84dp 宽 */
      private fun show(m: List<GoalMonth> = months(), width: Dp = 360.dp, onWhite: Boolean = false, date: LocalDate = today) {
          compose.setContent {
              DailyProgressTheme {
                  val grid = @Composable { MonthGrid(m, date, Modifier.width(width)) }
                  if (onWhite) Surface(color = Color.White) { grid() } else grid()
              }
          }
      }
      private fun block(month: String) = compose.onNodeWithTag("goal-month-$month").getUnclippedBoundsInRoot()
      private fun cell(date: String) = compose.onNodeWithTag("goal-cell-$date").getUnclippedBoundsInRoot()
      private fun assertDp(expected: Float, actual: Dp) = assertEquals(expected, actual.value, 0.01f)

      @Test fun `calendars run four to a row, in order, with the year on the first one and on January`() {
          show()
          val labels = compose.onAllNodes(hasText("月", substring = true)).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }
          assertEquals(listOf("2026年12月", "2027年1月", "2月", "3月", "4月", "5月", "6月", "7月", "8月", "9月", "10月", "11月", "12月"), labels)
          val dec = block("2026-12")
          assertDp(84f, dec.right - dec.left)
          // 第一行：1、2、3 月和 12 月顶边对齐，左边依次差 92dp（84 + 8）
          listOf("2027-01", "2027-02", "2027-03").forEachIndexed { i, m ->
              assertDp(dec.top.value, block(m).top)
              assertDp(((i + 1) * 92).toFloat(), block(m).left - dec.left)
          }
          // 第二行从头开始，在第一行最高的月历下面 12dp
          assertDp(0f, block("2027-04").left - dec.left)
          assertDp((dec.bottom - dec.top + 12.dp).value, block("2027-04").top - dec.top)
          // 第 13 个月历自己占第四行
          assertDp(0f, block("2027-12").left - dec.left)
          assertTrue((block("2027-12").top - block("2027-11").bottom) >= 12.dp)
          // 星期只在第一行月历的上方标一次
          listOf("一", "二", "三", "四", "五", "六", "日").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
          assertTrue((dec.top - compose.onNodeWithText("一").getBoundsInRoot().bottom) >= 0.dp)
      }

      @Test fun `a day sits in the column of its weekday and the row of its week`() {
          show()
          val dec = block("2026-12"); val jan = block("2027-01")
          assertDp(12f, cell("2026-12-20").right - cell("2026-12-20").left)        // 一天占一格
          assertDp(72f, cell("2026-12-20").left - dec.left)                          // 周日：第 7 列
          assertDp(0f, cell("2026-12-21").left - dec.left)                           // 周一：第 1 列
          assertDp(12f, cell("2026-12-21").top - cell("2026-12-20").top)            // 下一周
          assertDp(48f, cell("2027-01-01").left - jan.left)                          // 2027-01-01 是周五：第 5 列
          assertTrue((cell("2027-01-01").top - jan.top) in 8.dp..32.dp)              // 第一周紧贴在月份标签下面
      }

      @Test fun `a six-week month pushes the next row of calendars down`() {
          show()
          val may = block("2027-05")
          assertDp(60f, cell("2027-05-31").top - cell("2027-05-01").top)           // 2027-05-01 是周六，在第 1 行；31 日在第 6 行
          assertDp(0f, cell("2027-05-31").left - may.left)                           // 周一
          assertDp(12f, may.bottom - block("2027-04").bottom)                       // 同一行里比 4 月（5 行）高一行
          assertDp(12f, block("2027-08").top - may.bottom)                           // 下一行在它下面 12dp
      }

      @Test fun `every day of the goal period is drawn and nothing outside it`() {
          show()
          listOf("2026-12-20", "2027-12-19").forEach { compose.onNodeWithTag("goal-cell-$it").assertExists() }
          listOf("2026-12-19", "2027-12-20").forEach { compose.onNodeWithTag("goal-cell-$it").assertDoesNotExist() }
          val tags = mutableListOf<String>()
          fun walk(node: SemanticsNode) { node.config.getOrNull(SemanticsProperties.TestTag)?.let(tags::add); node.children.forEach(::walk) }
          walk(compose.onNodeWithTag("goal-grid").fetchSemanticsNode())
          assertEquals(365, tags.count { it.startsWith("goal-cell-") })
      }

      @Test fun `cell colours follow the state, and days not yet reached look like days that do not count`() {
          show(
              months("2026-12-20" to HistoryCellState.DONE, "2026-12-21" to HistoryCellState.PARTIAL,
                  "2026-12-22" to HistoryCellState.MISSED, "2026-12-23" to HistoryCellState.EXCLUDED),
              onWhite = true,
          )
          val primary = LightColors.primary
          assertColour(primary, "goal-cell-2026-12-20")
          assertColour(blend(primary, 0.45f), "goal-cell-2026-12-21")
          assertColour(LightColors.outlineVariant, "goal-cell-2026-12-22")
          assertColour(LightColors.surfaceContainerHigh, "goal-cell-2026-12-23")
          assertColour(LightColors.surfaceContainerHigh, "goal-cell-2026-12-24")            // 还没到
      }

      /** 白底上按 sRGB 分量混合出来的颜色 */
      private fun blend(fg: Color, alpha: Float) = Color(
          Color.White.red + (fg.red - Color.White.red) * alpha,
          Color.White.green + (fg.green - Color.White.green) * alpha,
          Color.White.blue + (fg.blue - Color.White.blue) * alpha,
      )

      private fun assertColour(expected: Color, tag: String) {
          val bitmap = compose.onNodeWithTag(tag).captureToImage()
          val actual = bitmap.toPixelMap()[bitmap.width / 2, bitmap.height / 2]
          assertTrue("$tag 的颜色是 $actual，应该是 $expected",
              abs(expected.red - actual.red) < 0.01f && abs(expected.green - actual.green) < 0.01f && abs(expected.blue - actual.blue) < 0.01f)
      }

      @Test fun `today is ringed once, around today's cell`() {
          show()
          compose.onAllNodesWithTag("goal-today").assertCountEquals(1)
          assertEquals(compose.onNodeWithTag("goal-cell-2026-12-22").getUnclippedBoundsInRoot(), compose.onNodeWithTag("goal-today").getUnclippedBoundsInRoot())
      }

      @Test fun `no day is ringed when today is outside the goal period`() {
          show(date = d("2027-12-20"))
          compose.onAllNodesWithTag("goal-today").assertCountEquals(0)
      }

      @Test fun `cells cannot be tapped`() {
          show()
          compose.onNodeWithTag("goal-cell-2026-12-20").assertHasNoClickAction()
          compose.onNodeWithTag("goal-grid").assertHasNoClickAction()
      }

      @Test fun `the row of calendars fills the width it is given`() {
          show(width = 300.dp)
          val dec = block("2026-12")
          assertDp(300f, block("2027-03").right - dec.left)
          assertDp(69f, dec.right - dec.left)
          assertDp(8f, block("2027-01").left - dec.right)
      }

      @Test
      @Config(qualifiers = "w360dp-h891dp-xxhdpi")
      fun `on a narrow screen with large text the year drops out of the labels and the weekday row thins out`() {
          val density = compose.density.density
          compose.setContent {
              CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                  DailyProgressTheme { MonthGrid(months(), today, Modifier.width(328.dp)) }       // 360 − 16×2，格宽约 10.9dp
              }
          }
          compose.onNodeWithText("2026年12月").assertDoesNotExist()
          compose.onAllNodesWithText("12月").assertCountEquals(2)
          listOf("一", "四", "日").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
          listOf("二", "三", "五", "六").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
          // 13 个月份标签都是一行、没被裁；同一行的相邻两个不叠在一起
          val labels = compose.onAllNodes(hasText("月", substring = true)).fetchSemanticsNodes()
          assertEquals(13, labels.size)
          labels.forEach { whole(it) }
          labels.zipWithNext().forEach { (a, b) ->
              if (a.boundsInRoot.top == b.boundsInRoot.top) assertTrue("月份标签叠在一起: ${a.boundsInRoot} / ${b.boundsInRoot}", a.boundsInRoot.right <= b.boundsInRoot.left)
          }
      }

      /** 这行字只有一行、没有被省略，也没有比自己的位置宽 */
      private fun whole(node: SemanticsNode) {
          val results = mutableListOf<TextLayoutResult>()
          node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
          val layout = results.single()
          assertTrue("折行了", layout.lineCount == 1)
          assertTrue("被省略了", !layout.isLineEllipsized(0))
          assertTrue("比自己的位置宽，伸出去的部分会被裁: ${layout.size.width} > ${node.size.width}", layout.size.width <= node.size.width + 1)
      }
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.components.MonthGridTest"`
  Expected: 编译失败，`Unresolved reference: MonthGrid`。

- [x] **Step 3: 实现** `MonthGrid.kt`。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.components.*"`
  Expected: 全部通过。

- [x] **Step 5: 证明颜色测试是真的在测颜色**：把 `MonthGrid` 里未完成的颜色临时改成 `primary`，只跑 `cell colours follow the state …`，应当失败在 12-22 那一格；改回来，`git diff` 确认没有残留。

- [x] **Step 6: 提交**

  ```bash
  git add app/src/main/java/com/dailyprogress/app/ui/components/MonthGrid.kt app/src/test/java/com/dailyprogress/app/ui/components/MonthGridTest.kt
  git commit -m "阶段目标页：按月排的格子"
  ```

---

### Task 4: 页面 `StageGoalScreen`

**Files:**
- Create: `…/ui/plans/StageGoalScreen.kt`
- Test: `…/ui/plans/StageGoalScreenTest.kt`

**Interfaces:**
- Consumes: `StageGoalUiState`（任务 2）、`MonthGrid`（任务 3）、`StageGoalCard`、`Formatting.goalRange`。
- Produces:

  ```kotlin
  data class StageGoalActions(val onBack: () -> Unit = {})

  @Composable
  fun StageGoalScreen(viewModel: StageGoalViewModel, onBack: () -> Unit)     // 照 PlanDetailScreen：收状态、回到前台 refreshToday
  @Composable
  fun StageGoalContent(state: StageGoalUiState, actions: StageGoalActions)
  ```

  `StageGoalContent`：
  - `Scaffold`，标签 `page-stage-goal`；顶栏标题是 `state.data?.title ?: "阶段目标"`，左边是返回（`contentDescription` “返回”）。
  - `data == null` 且 `loaded`：居中一行“计划不存在”（内边距 24dp），和计划详情页一样。
  - `data.goal == null`：“这个计划没有阶段目标”。
  - 其余：一个可上下滚动、内边距 16dp 的 `Column`：`StageGoalCard(goal, heading = "阶段目标")`（不传 `onClick`）；16dp；“整个目标期的记录”（`titleSmall`）；`Formatting.goalRange(goal)`（`labelMedium`、`onSurfaceVariant`）；8dp；`MonthGrid(data.months, data.today, Modifier.fillMaxWidth())`。

- [x] **Step 1: 写失败的测试** `StageGoalScreenTest.kt`

  ```kotlin
  @RunWith(RobolectricTestRunner::class)
  @GraphicsMode(GraphicsMode.Mode.NATIVE)
  @Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")
  class StageGoalScreenTest {
      @get:Rule val compose = createComposeRule()

      // 2026-12-20 开始，2027-12-19 截止，共 365 天。今天 2026-12-22；12-20、12-21 各记了 47，今天还没记
      private val today = d("2026-12-22")
      private val goal = StageGoal(1, "Pushup", ValueType.COUNT, "pcs", 94.0, 10000.0, d("2026-12-20"), d("2027-12-19"), 365, 3, 2, PlanStatus.ACTIVE)
      private fun data() = StageGoalData(
          title = "Pushup", goal = goal, today = today,
          months = StatsCalculator.goalMonths(
              goal, listOf(PlanHistoryCell(d("2026-12-20"), HistoryCellState.DONE), PlanHistoryCell(d("2026-12-21"), HistoryCellState.DONE), PlanHistoryCell(d("2026-12-22"), HistoryCellState.MISSED)),
          ),
      )
      private fun show(data: StageGoalData? = data(), actions: StageGoalActions = StageGoalActions()) {
          compose.setContent { DailyProgressTheme { StageGoalContent(StageGoalUiState(data = data, loaded = true), actions) } }
      }

      @Test fun `the page shows the plan name, the card, the range of the goal, and the grid`() {
          var backed = 0
          show(actions = StageGoalActions(onBack = { backed++ }))
          compose.onNodeWithText("Pushup").assertIsDisplayed()
          compose.onNodeWithText("阶段目标").assertIsDisplayed()
          compose.onNodeWithText("94 / 10000 pcs").assertIsDisplayed()
          compose.onNodeWithText("整个目标期的记录").assertIsDisplayed()
          compose.onNodeWithText("2026年12月20日–2027年12月19日 · 共 365 天").assertIsDisplayed()
          compose.onNodeWithTag("goal-grid").assertIsDisplayed()
          compose.onNodeWithTag("goal-today").assertIsDisplayed()
          compose.onNodeWithContentDescription("返回").performClick()
          assertEquals(1, backed)
      }

      @Test fun `the card here opens nothing, and the page offers no plan actions`() {
          show()
          compose.onNodeWithTag("stage-card").assertHasNoClickAction()
          compose.onNodeWithContentDescription("查看整个目标期的记录").assertDoesNotExist()
          listOf("编辑", "暂停", "结束", "删除").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
      }

      @Test fun `a plan without a stage goal says so`() {
          show(data = data().copy(goal = null, months = emptyList()))
          compose.onNodeWithText("这个计划没有阶段目标").assertIsDisplayed()
          compose.onNodeWithTag("goal-grid").assertDoesNotExist()
      }

      @Test fun `a missing plan says so`() {
          show(data = null)
          compose.onNodeWithText("计划不存在").assertIsDisplayed()
      }

      @Test
      @Config(qualifiers = "w393dp-h873dp-xxhdpi")
      fun `a year fits on the phone without scrolling`() {
          // 这台手机是 393×873dp；状态栏 80px（29dp）、手势条 44px（16dp），Robolectric 里没有这两条，所以从页面高度里减掉
          show()
          val page = compose.onNodeWithTag("page-stage-goal").getBoundsInRoot()
          val grid = compose.onNodeWithTag("goal-grid")
          assertEquals(grid.getUnclippedBoundsInRoot().bottom.value, grid.getBoundsInRoot().bottom.value, 0.01f)   // 没被滚动区裁掉
          val spare = page.bottom - 29.dp - 16.dp - grid.getBoundsInRoot().bottom
          assertTrue("最后一行月历离手机屏幕底只剩 $spare，要滚动才看得全", spare >= 48.dp)
      }

      @Test
      @Config(qualifiers = "w360dp-h640dp-xxhdpi")
      fun `on a short screen with large text the last month can be scrolled to`() {
          val density = compose.density.density
          compose.setContent {
              CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 1.3f)) {
                  DailyProgressTheme { StageGoalContent(StageGoalUiState(data = data(), loaded = true), StageGoalActions()) }
              }
          }
          compose.onNodeWithTag("goal-month-2027-12").performScrollTo().assertIsDisplayed()
          compose.onNodeWithTag("goal-cell-2027-12-19").assertIsDisplayed()
      }
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.StageGoalScreenTest"`
  Expected: 编译失败，`Unresolved reference: StageGoalContent`。

- [x] **Step 3: 实现** `StageGoalScreen.kt`。这一页还不能从界面上进来，路由在任务 5 里接。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.*"`
  Expected: 全部通过。

- [x] **Step 5: 提交**

  ```bash
  git add app/src/main/java/com/dailyprogress/app/ui/plans/StageGoalScreen.kt app/src/test/java/com/dailyprogress/app/ui/plans/StageGoalScreenTest.kt
  git commit -m "阶段目标页：页面"
  ```

---

### Task 5: 卡片能点，两处入口，路由

**Files:**
- Modify: `…/ui/components/StageGoalCard.kt`
- Modify: `…/ui/today/TodayScreen.kt`
- Modify: `…/ui/plans/PlanDetailScreen.kt`
- Modify: `…/ui/navigation/Routes.kt`、`…/ui/navigation/AppNavHost.kt`
- Modify: `docs/superpowers/specs/2026-12-20-stage-goal-design.md`（下面 Step 6）
- Test: `…/ui/components/StageGoalCardTest.kt`、`…/ui/today/TodayScreenTest.kt`、`…/ui/plans/PlanDetailScreenTest.kt`、`…/ui/AppShellTest.kt`

**Interfaces:**
- Consumes: `StageGoalScreen`（任务 4）、`AppContainer.stageGoalViewModel`（任务 2）。
- Produces:

  ```kotlin
  @Composable
  fun StageGoalCard(
      goal: StageGoal,
      modifier: Modifier = Modifier,
      heading: String = goal.title,
      onClick: (() -> Unit)? = null,      // 传了就能点：第一行百分比后面多一个箭头“›”
  )
  ```

  ```kotlin
  fun TodayScreen(viewModel: TodayViewModel, onOpenSettings: () -> Unit, onNewPlan: () -> Unit, onOpenGoal: (Long) -> Unit)
  // TodayActions 加 onOpenGoal: (Long) -> Unit = {}；StageGoalRow 里每张卡片传 onClick = { onOpenGoal(goal.planId) }

  fun PlanDetailScreen(viewModel: PlanDetailViewModel, onEdit: () -> Unit, onBack: () -> Unit, onDeleted: () -> Unit, onOpenGoal: () -> Unit)
  // PlanDetailActions 加 onOpenGoal: () -> Unit = {}；卡片传 onClick = actions.onOpenGoal

  // Routes
  const val PLAN_GOAL = "plans/goal/{planId}"      // 参数 planId: Long
  fun planGoal(planId: Long): String = "plans/goal/$planId"
  ```

  `AppNavHost` 里照 `Routes.PLAN_DETAIL` 那一段再加一个 `composable(Routes.PLAN_GOAL, arguments = …)`，取 `planId`，建 `container.stageGoalViewModel(planId)`，`StageGoalScreen(vm, onBack = { navController.popBackStack() })`。今日页传 `onOpenGoal = { navController.navigate(Routes.planGoal(it)) }`，计划详情页传 `onOpenGoal = { navController.navigate(Routes.planGoal(planId)) }`。

- [x] **Step 1: 写失败的测试**

  `StageGoalCardTest.kt`。能点的卡片在语义上会合并成一点，卡片里自己的文字、进度条的标签、箭头都只存在于没合并的那棵语义树里（`useUnmergedTree = true`）。所以先把两个显示函数改成能点的，再加三个取节点的辅助函数（真实的卡片都能点，排版测试要在能点的卡片上做）：

  ```kotlin
  private fun show(g: StageGoal, onClick: (() -> Unit)? = {}) {
      compose.setContent { DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp), onClick = onClick) } }
  }
  // showLarge 同样加参数 onClick: (() -> Unit)? = {} 并传给卡片
  private fun text(text: String) = compose.onNode(hasText(text), useUnmergedTree = true)
  private fun tag(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
  private fun chevron() = compose.onNode(hasContentDescription("查看整个目标期的记录"), useUnmergedTree = true)
  // 这个类里取文字都用 text(…)，取 stage-card / stage-fill / stage-bar / stage-marker / stage-time / stage-pace 都用 tag(…)
  // （`onNodeWithText("…", useUnmergedTree = true)`、`onNodeWithTag("…", useUnmergedTree = true)` 这样的写法在这里同样能用）
  ```

  再加三个测试：

  ```kotlin
  @Test fun `a card that can open the goal page shows a chevron and calls back`() {
      var opened = 0
      show(goal, onClick = { opened++ })
      chevron().assertIsDisplayed()
      tag("stage-card").assertHasClickAction().performClick()
      assertEquals(1, opened)
  }

  @Test fun `a card that opens nothing has no chevron and cannot be tapped`() {
      show(goal, onClick = null)
      chevron().assertDoesNotExist()
      tag("stage-card").assertHasNoClickAction()
  }

  @Test
  @Config(qualifiers = "w360dp-h891dp-xxhdpi")
  fun `the chevron sits right of the percentage and stays inside the card`() {
      showLarge(goal, 272.dp)                                  // 今日页有两张卡片时每张的宽度
      assertWholeInside("23.5%")
      val percent = text("23.5%").getBoundsInRoot()
      val chevron = chevron().getUnclippedBoundsInRoot()
      assertTrue("箭头没有排在百分比右边: $percent / $chevron", chevron.left >= percent.right && chevron.right <= tag("stage-card").getBoundsInRoot().right)
  }
  ```

  `TodayScreenTest.kt` 加一个（`goal`、`goalState` 是这个类里已有的）：

  ```kotlin
  @Test fun `tapping a goal card opens that goal`() {
      val opened = mutableListOf<Long>()
      val second = goal.copy(planId = 2, title = "背单词")
      compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal, second)), TodayActions(onOpenGoal = { opened += it })) } }
      // 两张卡片各有一个箭头；第二张在屏幕外，只露出左边一角
      val chevrons = compose.onAllNodesWithContentDescription("查看整个目标期的记录")
      assertEquals(2, chevrons.fetchSemanticsNodes().size)
      chevrons[0].assertIsDisplayed()
      compose.onAllNodesWithTag("stage-card")[0].performClick()
      assertEquals(listOf(1L), opened)
      compose.onAllNodesWithTag("stage-card")[1].performClick()
      assertEquals(listOf(1L, 2L), opened)
  }
  ```

  `PlanDetailScreenTest.kt`：已有的 `a plan with a stage total leads with the goal card` 里，两处 `compose.onAllNodesWithText("阶段", substring = true)` 改成 `compose.onAllNodes(hasText("阶段", substring = true), useUnmergedTree = true)`（卡片能点以后在语义上合并成一点，合并的那棵树里找不到卡片里自己的文字）：。再加一个：

  ```kotlin
  @Test fun `tapping the goal card opens the goal page`() {
      var opened = 0
      val g = StageGoal(1, "背单词", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
      compose.setContent { DailyProgressTheme { PlanDetailContent(state().copy(data = data(PlanStatus.ACTIVE).copy(stage = g)), PlanDetailActions(onOpenGoal = { opened++ })) } }
      compose.onNodeWithTag("stage-card").performClick()
      assertEquals(1, opened)
  }
  ```

  `AppShellTest.kt` 加一个（整条路径：今日页的卡片、计划详情页的卡片、返回、这一页没有底部标签栏）：

  ```kotlin
  @Test fun `a goal card opens the stage goal page, from the today page and from the plan detail`() {
      val container = (compose.activity.application as DailyProgressApp).container
      val today = LocalDate.now()
      val id = runBlocking {
          container.planRepository.create(
              PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "pcs", targetValue = 30.0, endDate = today.plusYears(1), totalTarget = 10000.0), today,
          )
      }
      compose.waitUntil(5_000) { compose.onAllNodesWithTag("stage-card").fetchSemanticsNodes().isNotEmpty() }
      compose.onNodeWithTag("stage-card").performClick()
      compose.waitUntil(5_000) { compose.onAllNodesWithTag("goal-grid").fetchSemanticsNodes().isNotEmpty() }
      compose.onNodeWithTag("page-stage-goal").assertIsDisplayed()
      compose.onNodeWithTag("tab-plans").assertDoesNotExist()              // 这一页没有底部标签栏，和计划详情页一样
      compose.onNodeWithContentDescription("返回").performClick()
      compose.onNodeWithTag("page-today").assertIsDisplayed()

      compose.onNodeWithTag("tab-plans").performClick()
      compose.onNodeWithTag("plan-row-$id").performClick()
      compose.onNodeWithTag("page-plan-detail").assertIsDisplayed()
      compose.onNodeWithTag("stage-card").performClick()
      compose.onNodeWithTag("page-stage-goal").assertIsDisplayed()
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.components.StageGoalCardTest" --tests "com.dailyprogress.app.ui.today.TodayScreenTest" --tests "com.dailyprogress.app.ui.plans.PlanDetailScreenTest" --tests "com.dailyprogress.app.ui.AppShellTest"`
  Expected: 编译失败（`onClick` 是多余的命名参数、`onOpenGoal` 没有这个参数）。

- [x] **Step 3: 实现** `StageGoalCard` 的 `onClick` 和箭头（`Icons.AutoMirrored.Filled.KeyboardArrowRight`，18dp，`onSurfaceVariant`）。卡片文件头上的说明“只读，不点”改掉。

- [x] **Step 4: 实现** 两处入口和路由。

- [x] **Step 5: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest :app:assembleDebug`
  Expected: 全部通过。

- [x] **Step 6: 改上一份设计里和这件事矛盾的两句话** `docs/superpowers/specs/2026-12-20-stage-goal-design.md`
  - 第 2 条里的“卡片只读，不能点进去：今日页只负责记录（PRD 4.3），完整的计划详情照旧从计划页、统计页进。”改成“卡片能点，点开是阶段目标页——整个目标期的热力图，只看不记（见 `2026-12-20-goal-heatmap-design.md`）。今日页仍然只负责记录（PRD 4.3），完整的计划详情照旧从计划页、统计页进。”
  - “考虑过、没选的做法”里的“**卡片可点，跳到计划详情。** 违反“今日页只负责记录”；卡片已经把要看的都放上了，没必要跳。”后面补一句“后来用户要卡片能点、看整个目标期的热力图，点开的改成单独的阶段目标页，不是计划详情。”

- [x] **Step 7: 提交**

  ```bash
  git add app/src/main/java/com/dailyprogress/app/ui/components/StageGoalCard.kt app/src/main/java/com/dailyprogress/app/ui/today/TodayScreen.kt app/src/main/java/com/dailyprogress/app/ui/plans/PlanDetailScreen.kt app/src/main/java/com/dailyprogress/app/ui/navigation/Routes.kt app/src/main/java/com/dailyprogress/app/ui/navigation/AppNavHost.kt app/src/test/java/com/dailyprogress/app/ui/components/StageGoalCardTest.kt app/src/test/java/com/dailyprogress/app/ui/today/TodayScreenTest.kt app/src/test/java/com/dailyprogress/app/ui/plans/PlanDetailScreenTest.kt app/src/test/java/com/dailyprogress/app/ui/AppShellTest.kt docs/superpowers/specs/2026-12-20-stage-goal-design.md
  git commit -m "目标卡片能点开了：今日页和计划详情页都进阶段目标页"
  ```

---

### Task 6: 真机验证

**Files:** 截图放 `docs/screenshots/13-*.png`。

手机上留着的演示计划 Pushup（10000 pcs，截止 2027-12-19）正好是一年的目标。手机锁着就请用户解锁，别自己试。

- [x] **Step 1:** 安装：`~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`。
- [x] **Step 2:** 今日页：卡片百分比右边有箭头。截图 `13a-today-card-arrow`。
- [x] **Step 3:** 点卡片，进阶段目标页。核对：卡片左上写“阶段目标”；“整个目标期的记录”和起止日期那一行；13 个月历排成 4 行，铺满宽度；今天那一格有一圈边框；不用滚动就看得全，最后一行离手势条还有余量。截图 `13b-goal-page`。
- [x] **Step 4:** 点返回，回到今日页。底部“计划”→ Pushup → 计划详情 → 点卡片，进的是同一页；返回回到计划详情。
- [x] **Step 5:** 深色模式再看一遍这一页。截图 `13c-dark-goal-page`；看完恢复浅色（`adb shell cmd uimode night no`）。
- [x] **Step 6:** 检查 logcat 没有 `FATAL EXCEPTION`。
- [x] **Step 7:** 把这份计划改成做完的样子（勾上步骤；代码和最终实现不一样的地方按最终实现改）；截图和计划一起提交。

  ```bash
  git add docs/screenshots/13a-today-card-arrow.png docs/screenshots/13b-goal-page.png docs/screenshots/13c-dark-goal-page.png docs/superpowers/plans/2026-12-20-goal-heatmap.md
  git commit -m "截图：阶段目标页；计划改成做完的样子"
  ```
