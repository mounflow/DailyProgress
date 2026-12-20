# 阶段目标 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让带阶段总量的计划在今日页和计划详情页有一张看得懂的进度卡片：累计了多少、离目标多远、和截止日期比走到哪儿、之后每天做多少。

**Architecture:** 不加表、不加页面。`domain/stats` 新增纯函数 `StatsCalculator.stageGoal`，把一个计划的记录和截止日期算成一个 `StageGoal`；`Formatting` 负责全部文案。`ObserveDay` 把今天进行中计划的目标带进 `DayData`，`ObservePlanDetail` 把它带进 `PlanDetailData`；两处界面用同一个 `StageGoalCard`。

**Tech Stack:** 同计划（一）：Kotlin 2.5.0、Jetpack Compose（BOM 2026.12.00，Material 3 1.5.0）、Room 2.8.5、Robolectric 4.18.1。

**Spec:** `docs/superpowers/specs/2026-12-20-stage-goal-design.md`；相关的 PRD 条目：3.2、3.6、4.2、4.3、5.2、10。

## Global Constraints

与 `docs/superpowers/plans/2026-12-20-daily-progress-mvp-01-core.md` 的 Global Constraints 和“约定”完全相同（包名、依赖方向、文案规则、构建环境、没有 git 就跳过提交步骤）。与本计划直接相关的几条：

- 文案取自设计文档第 4、6、8 条的句子，不另写。不用“落后”“失败”这类说法。
- 日期按设备本地时区计算；一周从周一开始。
- 阶段进度最多显示 100%（PRD 5.2）。
- `ui` 只调用 `domain` 的用例和纯函数；`domain` 只依赖标准库、`java.time`、`kotlinx.coroutines`。
- 每个任务结束前 `./gradlew :app:testDebugUnitTest` 全部通过。
- 路径约定：`…/` 代表 `app/src/main/java/com/dailyprogress/app/` 或 `app/src/test/java/com/dailyprogress/app/`。测试辅助在 `…/testutil/`（`Fixtures.d`、`config`、`history`、`logs`；`createTestContainer(clock)`；`MainDispatcherRule`）。
- 界面测试写法同计划（一）：Robolectric + `createComposeRule()`，类上三行注解 `@RunWith(RobolectricTestRunner::class)`、`@GraphicsMode(GraphicsMode.Mode.NATIVE)`、`@Config(sdk = [37], qualifiers = "w411dp-h891dp-xxhdpi")`。

## Review Focus

设计文档隐含、但各任务的常规测试不一定会碰到的五种情况。每种在这里列一次，测试放到负责它的任务里。

1. **暂停过一段时间。** 时间照走，暂停期间的记录不计入；恢复后数字是对的。→ 任务 1 `records are counted only on days the plan was active`。
2. **中途改了总量或截止日期。** 用今天生效的那个；之前的记录还在。→ 任务 1 `the target and deadline in force today are used`。
3. **截止日当天、过了截止日、提前达成。** 不出现负数天数、不除以零，文案都还成句。→ 任务 1 `after the deadline time stops at the deadline and the goal is finished`、`the first day is day one …`，任务 2 的 `stage goal texts say how the goal stands against the deadline`。
4. **很小或很大的数。** 每天不到 10 个要带一位小数（“1.4 个”），总量上亿也不能显示成一长串小数。→ 任务 2 `stage goal texts follow the unit and keep small or huge numbers readable`。
5. **窄屏、大字号、50 个字的计划名、以小时计的时长目标。** 卡片里的字不能被截断、不能叠在一起。→ 任务 4 `a long title and a duration goal fit on a narrow screen with large text`。

---

### Task 1: 领域模型 `StageGoal` 和 `StatsCalculator.stageGoal`

**Files:**
- Create: `…/domain/stats/StageGoal.kt`
- Modify: `…/domain/stats/StatsCalculator.kt`（新增 `stageGoal`；求和抽成私有的 `stageSum`，`stageProgress` 的规则不变）
- Test: `…/domain/stats/StageGoalTest.kt`

**Interfaces:**
- Produces:
  ```kotlin
  data class StageGoal(
      val planId: Long,
      val title: String,
      val valueType: ValueType,
      val unit: String?,              // 计划配置里的单位；显示时用 valueType.displayUnit(unit)
      val done: Double,               // 到今天为止、计划进行中的日子的记录值之和
      val target: Double,             // 今天生效的阶段总量
      val startDate: LocalDate,
      val endDate: LocalDate,
      val totalDays: Int,             // 开始日期到截止日期，含首尾，至少 1
      val elapsedDays: Int,           // 今天是第几天；过了截止日期就等于 totalDays
      val recordedDays: Int,          // 到今天为止有记录的天数
      val status: PlanStatus,         // plan.statusOn(today)
      val pendingToday: Boolean = false,   // 今天应有记录（进行中、是应做日）但还没记。算“目前每天”时今天先不算，算“之后每天”时今天还算一天
      val deadlinePassed: Boolean = false, // 今天已过截止日期。暂停中的计划过了截止日期在列表里仍是“已暂停”，对这个目标来说已经到期
  ) {
      /** 显示用的进度，最多 100%（PRD 5.2） */
      val progress: Double get() = (done / target).coerceIn(0.0, 1.0)

      /** 时间走了全程的几分之几 */
      val timeProgress: Double get() = elapsedDays.toDouble() / totalDays

      val remaining: Double get() = (target - done).coerceAtLeast(0.0)
      val remainingDays: Int get() = totalDays - elapsedDays
      val reached: Boolean get() = done >= target
      /** 到期了：已结束，或者已经过了截止日期 */
      val finished: Boolean get() = status == PlanStatus.ENDED || deadlinePassed

      /** 目前平均每天做多少；今天还等着记录时不算今天，记完今天它不变 */
      val averagePerDay: Double? get() {
          val days = elapsedDays - (if (pendingToday) 1 else 0)
          return if (days > 0) done / days else null
      }

      /** 接下来平均每天做多少才够；今天还没记时今天也算一天。已结束，或今天是最后一天且还没记时没有这个数 */
      val neededPerDay: Double? get() = when {
          finished || remainingDays <= 0 -> null
          else -> remaining / (remainingDays + (if (pendingToday) 1 else 0))
      }
  ```
  返回 null 的情形：今天没有生效的版本、没有阶段总量、阶段总量不大于 0、没有截止日期。求和范围与原来的 `stageProgress` 相同：从开始日期到今天，只数 `ScheduleRules.isActive` 的日子。
  `pendingToday = 能记今天 && ScheduleRules.isActive(history, today) && history.logs[today]?.value == null`，其中“能记今天” = 不是“每周固定星期”，或者是且今天是应做日（每周 N 次哪天都能记，和每天一样）：今天还没记时，“之后每天”的日子多算今天，“目前每天”先不算今天，这样记完今天两个数都不跳。`deadlinePassed = today.isAfter(end)`：过了截止日期就算到期，暂停中的计划也一样（它在列表里仍是“已暂停”）。

- [x] **Step 1: 写失败的测试** `StageGoalTest.kt`

  ```kotlin
  class StageGoalTest {
      private val start = d("2026-01-01")
      private val end = d("2026-12-31")
      private val stage = config(valueType = ValueType.COUNT, unit = "个", targetValue = 50.0, endDate = end, totalTarget = 10000.0)

      /** 前 50 天每天 47 个，共 2350 */
      private fun fiftyDays() = logs(1, *(0 until 50).map { start.plusDays(it.toLong()) to 47.0 }.toTypedArray())
      private fun plan(logs: Map<LocalDate, ProgressLog> = fiftyDays()) =
          history(start to stage, title = "俯卧撑", startDate = start, logs = logs)

      @Test fun `a stage goal sums the records up to today and measures time against the deadline`() {
          val g = StatsCalculator.stageGoal(plan(), d("2026-03-11"))!!          // 第 70 天
          assertEquals(1L, g.planId); assertEquals("俯卧撑", g.title)
          assertEquals(ValueType.COUNT, g.valueType); assertEquals("个", g.unit)
          assertEquals(2350.0, g.done, 1e-9); assertEquals(10000.0, g.target, 1e-9)
          assertEquals(start, g.startDate); assertEquals(end, g.endDate)
          assertEquals(365, g.totalDays); assertEquals(70, g.elapsedDays); assertEquals(50, g.recordedDays)
          assertEquals(0.235, g.progress, 1e-9); assertEquals(70.0 / 365, g.timeProgress, 1e-9)
          assertEquals(7650.0, g.remaining, 1e-9); assertEquals(295, g.remainingDays)
          assertEquals(2350.0 / 69, g.averagePerDay!!, 1e-9)                     // 今天（第 70 天）还没记，不拉低平均
          assertEquals(7650.0 / 296, g.neededPerDay!!, 1e-9)                      // 今天和之后的 295 天都还能做
          assertTrue(g.pendingToday)
          assertFalse(g.reached); assertFalse(g.finished); assertEquals(PlanStatus.ACTIVE, g.status)
      }

      @Test fun `records are counted only on days the plan was active`() {
          val h = history(
              start to stage,
              d("2026-02-01") to stage.copy(status = PlanStatus.PAUSED),
              d("2026-02-05") to stage,
              title = "俯卧撑", startDate = start,
              logs = logs(1, d("2026-01-01") to 10.0, d("2026-02-02") to 99.0, d("2026-02-05") to 10.0),
          )
          val g = StatsCalculator.stageGoal(h, d("2026-02-10"))!!
          assertEquals(20.0, g.done, 1e-9); assertEquals(2, g.recordedDays)
          assertEquals(41, g.elapsedDays)                                     // 暂停不停表
      }

      @Test fun `the target and deadline in force today are used`() {
          val h = history(
              start to stage,
              d("2026-04-01") to config(valueType = ValueType.COUNT, unit = "个", endDate = d("2027-06-30"), totalTarget = 20000.0),
              startDate = start, logs = logs(1, d("2026-01-05") to 100.0),
          )
          val g = StatsCalculator.stageGoal(h, d("2026-05-01"))!!
          assertEquals(20000.0, g.target, 1e-9); assertEquals(d("2027-06-30"), g.endDate)
          assertEquals(546, g.totalDays); assertEquals(121, g.elapsedDays)
          assertEquals(100.0, g.done, 1e-9)
      }

      @Test fun `a plan without a usable stage total has no goal`() {
          val noTotal = history(start to config(valueType = ValueType.COUNT, unit = "个", endDate = end), startDate = start)
          assertNull(StatsCalculator.stageGoal(noTotal, start))
          assertNull(StatsCalculator.stageGoal(history(start to stage.copy(totalTarget = 0.0), startDate = start), start))
          assertNull(StatsCalculator.stageGoal(history(start to stage.copy(endDate = null), startDate = start), start))
      }

      @Test fun `after the deadline time stops at the deadline and the goal is finished`() {
          val g = StatsCalculator.stageGoal(plan(), d("2027-01-05"))!!
          assertEquals(365, g.elapsedDays); assertEquals(0, g.remainingDays); assertEquals(1.0, g.timeProgress, 1e-9)
          assertTrue(g.finished); assertEquals(PlanStatus.ENDED, g.status)
          assertNull(g.neededPerDay); assertEquals(2350.0 / 365, g.averagePerDay!!, 1e-9)
      }

      @Test fun `the first day is day one and a one-day goal has one day`() {
          val g = StatsCalculator.stageGoal(plan(), start)!!
          assertEquals(1, g.elapsedDays); assertEquals(364, g.remainingDays)
          assertEquals(47.0, g.done, 1e-9); assertEquals(47.0, g.averagePerDay!!, 1e-9)      // 第一天只数得到当天的记录
          val oneDay = StatsCalculator.stageGoal(history(start to stage.copy(endDate = start), startDate = start), start)!!
          assertEquals(1, oneDay.totalDays); assertEquals(1, oneDay.elapsedDays); assertEquals(0, oneDay.remainingDays)
          assertFalse(oneDay.finished); assertNull(oneDay.neededPerDay)
      }

      @Test fun `going past the target caps the shown progress but keeps the real total`() {
          val g = StatsCalculator.stageGoal(plan(fiftyDays().mapValues { it.value.copy(value = 210.0) }), d("2026-03-11"))!!
          assertEquals(10500.0, g.done, 1e-9); assertEquals(1.0, g.progress, 1e-9)
          assertTrue(g.reached); assertEquals(0.0, g.remaining, 1e-9); assertEquals(0.0, g.neededPerDay!!, 1e-9)
      }

      @Test fun `records dated after today are not counted`() {
          val g = StatsCalculator.stageGoal(plan(fiftyDays() + logs(1, d("2026-03-12") to 999.0)), d("2026-03-11"))!!
          assertEquals(2350.0, g.done, 1e-9)
      }

      @Test fun `today waits for its record only while the plan expects one today`() {
          val sixtyNine = logs(1, *(0 until 69).map { start.plusDays(it.toLong()) to 47.0 }.toTypedArray())   // 第 70 天（星期三）还没记
          val pending = StatsCalculator.stageGoal(plan(sixtyNine), d("2026-03-11"))!!
          assertTrue(pending.pendingToday)
          assertEquals(47.0, pending.averagePerDay!!, 1e-9)
          assertEquals(6757.0 / 296, pending.neededPerDay!!, 1e-9)
          // 记了今天：今天算进“目前”，不再算进“之后”
          val recorded = StatsCalculator.stageGoal(plan(sixtyNine + logs(1, d("2026-03-11") to 47.0)), d("2026-03-11"))!!
          assertFalse(recorded.pendingToday)
          assertEquals(47.0, recorded.averagePerDay!!, 1e-9)                           // 69×47 + 47 = 3290，除以 70 天
          assertEquals(6710.0 / 295, recorded.neededPerDay!!, 1e-9)
          // 今天不是应做日、或计划今天暂停：不等记录
          val twoDays = history(start to stage.copy(scheduleType = ScheduleType.WEEKLY_DAYS, weekDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)), startDate = start, logs = sixtyNine)
          assertFalse(StatsCalculator.stageGoal(twoDays, d("2026-03-11"))!!.pendingToday)
          val paused = history(start to stage, d("2026-03-11") to stage.copy(status = PlanStatus.PAUSED), startDate = start, logs = sixtyNine)
          assertFalse(StatsCalculator.stageGoal(paused, d("2026-03-11"))!!.pendingToday)
          // 第一天、还没记：只看“之后”
          val first = StatsCalculator.stageGoal(plan(emptyMap()), start)!!
          assertTrue(first.pendingToday)
          assertNull(first.averagePerDay)
          assertEquals(10000.0 / 365, first.neededPerDay!!, 1e-9)
      }

      @Test fun `a paused plan whose deadline has passed counts as finished`() {
          // statusOn 只把“进行中且过了截止日期”转成已结束，暂停的一直是暂停
          val closing = stage.copy(endDate = d("2026-12-19"))
          val h = history(start to closing, d("2026-12-01") to closing.copy(status = PlanStatus.PAUSED), title = "俯卧撑", startDate = start, logs = fiftyDays())
          val g = StatsCalculator.stageGoal(h, d("2026-12-20"))!!
          assertEquals(PlanStatus.PAUSED, g.status)
          assertTrue(g.deadlinePassed); assertTrue(g.finished)
          assertFalse(g.pendingToday)
          assertNull(g.neededPerDay); assertEquals(0, g.remainingDays); assertEquals(2350.0, g.done, 1e-9)
          // 截止日当天还没过
          val lastDay = StatsCalculator.stageGoal(h, d("2026-12-19"))!!
          assertFalse(lastDay.deadlinePassed); assertFalse(lastDay.finished)
      }

      @Test fun `a weekly-times plan waits for today's record like a daily one`() {
          // 每周 N 次没有固定的应做日，哪天都能记：今天还没记就算等着记
          val weekly = history(start to stage.copy(scheduleType = ScheduleType.WEEKLY_TIMES, timesPerWeek = 3), title = "俯卧撑", startDate = start)
          val g = StatsCalculator.stageGoal(weekly, start)!!
          assertTrue(g.pendingToday)
          assertEquals(10000.0 / 365, g.neededPerDay!!, 1e-9)
      }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.StageGoalTest"`
  Expected: 编译失败，`Unresolved reference 'StageGoal'`、`stageGoal`。

- [x] **Step 3: 实现** `StageGoal.kt`（按上面的 Interfaces）和 `StatsCalculator.stageGoal`。

  `stageGoal` 的步骤：取 `ScheduleRules.effective(history, today)?.config`；没有 `totalTarget`（且大于 0）或没有 `endDate` 就返回 null；`totalDays = (DAYS.between(start, end) + 1).coerceAtLeast(1)`；`elapsedDays = (DAYS.between(start, minOf(today, end)) + 1).coerceIn(0, totalDays)`；从开始日期数到今天，只在 `isActive` 的日子累加 `logs[day]?.value`；再按 Interfaces 里的式子算出 `pendingToday`。求和的部分抽成私有的 `stageSum(history, today): Pair<Double, Int>`，`stageProgress` 和 `stageGoal` 共用；`stageProgress` 本身的规则不变（不要求有截止日期）。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.*"`
  Expected: `StageGoalTest` 12/12；`PeriodStatsTest` 里原有的阶段进度用例照常通过。

- [x] **Step 5: 提交** — 没有 git，跳过。

---

### Task 2: 文案 `Formatting.stage*` 和 `totalHint`

**Files:**
- Modify: `…/domain/stats/Formatting.kt`
- Test: `…/domain/stats/FormattingTest.kt`

**Interfaces:**
- Consumes: 任务 1 的 `StageGoal`。
- Produces:
  ```kotlin
  fun Formatting.stageNumbers(goal: StageGoal): String   // “2350 / 10000 个”“45 小时 20 分钟 / 100 小时”；没有单位是 “2350 / 10000”
  fun Formatting.stagePercent(goal: StageGoal): String   // “23.5%”“14%”；reached 时一律 “100%”，没达成最多到 99.9%
  fun Formatting.stageTime(goal: StageGoal): String      // 见下；没有可说的返回 ""
  fun Formatting.stagePace(goal: StageGoal): List<String>  // 一句一行，见下；没有可说的返回空表
  fun Formatting.totalHint(total: Double, unit: String, start: LocalDate, end: LocalDate): String
  ```
  `stageTime`：
  - 未到期、未达成、还剩 days > 0：“按时间应到 N% · 还剩 D 天”（N 是 `timeProgress` 四舍五入到整数）
  - 未到期、未达成、还剩 0 天：“今天是最后一天”
  - 未到期、已达成：“目标已达成，比截止日期早 D 天”；D 为 0 时只有“目标已达成”
  - 已到期（已结束或已过截止日期）且未达成：""

  `stagePace`：
  - 未到期、未达成、还剩 days > 0：目前平均 A、之后需要 N。N ≤ A：两行“目前每天 A”“之后每天 N 就能完成”；N > A：第二行是“之后每天要 N”。
    A 不存在（还没有记录、还没开始、平均下来是 0）时只有“之后每天 N 就能完成”一行，不写“目前每天 0 个”
  - 未到期、未达成、还剩 0 天：“还差 R”（R 是 `remaining` 带单位）
  - 已到期且未达成：“共完成 X，是目标的 P%”（P 四舍五入到整数，没达成最多到 99）
  - 其余：空表

  每天的量：单位是“分钟”时取整到分钟、走 `duration`；否则数值 ≥ 10 取整数，< 10 保留一位小数；“之后每天”的量向上取整（按它做，到最后一定够），“目前每天”的量四舍五入。单位照 `value` 的写法，没有单位只有数字。单位是拉丁字母（如 pcs）时，它和“就能完成”之间留一个空格，中文单位不留。

  `totalHint`：共 n 天 = 开始日期到截止日期含首尾；每天的量同“之后每天”的取法，所以和卡片上是同一个数。

- [x] **Step 1: 写失败的测试**（加到 `FormattingTest`）

  ```kotlin
      private fun goal(
          done: Double = 2350.0, elapsed: Int = 70, status: PlanStatus = PlanStatus.ACTIVE,
          valueType: ValueType = ValueType.COUNT, unit: String? = "个", target: Double = 10000.0, deadlinePassed: Boolean = false,
      ) = StageGoal(1, "俯卧撑", valueType, unit, done, target, d("2026-01-01"), d("2026-12-31"), 365, elapsed, 50, status, deadlinePassed = deadlinePassed)

      @Test fun `stage goal texts say how the goal stands against the deadline`() {
          assertEquals("2350 / 10000 个", Formatting.stageNumbers(goal()))
          assertEquals("23.5%", Formatting.stagePercent(goal()))
          assertEquals("按时间应到 19% · 还剩 295 天", Formatting.stageTime(goal()))
          assertEquals(listOf("目前每天 34 个", "之后每天 26 个就能完成"), Formatting.stagePace(goal()))   // 2350/70=33.6；7650/295=25.9
          assertEquals("14%", Formatting.stagePercent(goal(done = 1400.0)))
          assertEquals(listOf("目前每天 20 个", "之后每天要 30 个"), Formatting.stagePace(goal(done = 1400.0))) // 8600/295=29.2
          assertEquals("今天是最后一天", Formatting.stageTime(goal(elapsed = 365)))
          assertEquals(listOf("还差 7650 个"), Formatting.stagePace(goal(elapsed = 365)))
          assertEquals("100%", Formatting.stagePercent(goal(done = 10000.0)))
          assertEquals("目标已达成，比截止日期早 295 天", Formatting.stageTime(goal(done = 10000.0)))
          assertEquals(emptyList<String>(), Formatting.stagePace(goal(done = 10000.0)))
          assertEquals("目标已达成", Formatting.stageTime(goal(done = 10000.0, elapsed = 365)))
          val ended = goal(done = 9200.0, elapsed = 365, status = PlanStatus.ENDED)
          assertEquals("", Formatting.stageTime(ended))
          assertEquals(listOf("共完成 9200 个，是目标的 92%"), Formatting.stagePace(ended))
          // 暂停中的计划过了截止日期：不说“今天是最后一天”，和到期一样交代结果
          val expired = goal(elapsed = 365, status = PlanStatus.PAUSED, deadlinePassed = true)
          assertEquals("", Formatting.stageTime(expired))
          assertEquals(listOf("共完成 2350 个，是目标的 24%"), Formatting.stagePace(expired))
          assertEquals("目标已达成", Formatting.stageTime(goal(done = 10500.0, elapsed = 365, status = PlanStatus.ENDED)))
          assertEquals(emptyList<String>(), Formatting.stagePace(goal(done = 10500.0, elapsed = 365, status = PlanStatus.ENDED)))
      }

      @Test fun `stage goal texts follow the unit and keep small or huge numbers readable`() {
          val minutes = goal(valueType = ValueType.DURATION, unit = null, done = 2720.0, target = 6000.0)
          assertEquals("45 小时 20 分钟 / 100 小时", Formatting.stageNumbers(minutes))
          assertEquals(listOf("目前每天 39 分钟", "之后每天 12 分钟就能完成"), Formatting.stagePace(minutes))    // 2720/70=38.9；3280/295=11.1
          assertEquals("2350 / 10000 次", Formatting.stageNumbers(goal(unit = null)))   // 数量没填单位时沿用 “次”
          assertEquals(listOf("目前每天 1.4 个", "之后每天要 34 个"), Formatting.stagePace(goal(done = 100.0)))  // 100/70=1.4；9900/295=33.6
          assertEquals(listOf("目前每天 34 pcs", "之后每天 26 pcs 就能完成"), Formatting.stagePace(goal(unit = "pcs")))   // 拉丁字母单位和后面的字之间留一个空格
          assertEquals(listOf("目前每天 2000000 个", "之后每天 2000000 个就能完成"), Formatting.stagePace(goal(done = 140000000.0, target = 730000000.0)))
          assertEquals(listOf("之后每天 34 个就能完成"), Formatting.stagePace(goal(done = 0.0)))   // 还没有记录：不写“目前每天 0 个”
          assertEquals(listOf("之后每天 28 个就能完成"), Formatting.stagePace(goal(done = 0.0, elapsed = 0)))   // 还没开始：10000/365=27.4
      }

      @Test fun `what the card asks for per day is always enough, and it never claims a goal is done before it is`() {
          // “之后每天 N 就能完成”：按 N 做，到最后一定够。不足 10 的数保留一位小数，同样向上取整
          assertEquals(listOf("之后每天 2.8 个就能完成"), Formatting.stagePace(goal(done = 0.0, target = 1000.0, elapsed = 0)))       // 1000/365=2.74
          assertEquals(listOf("目前每天 143 个", "之后每天 0.1 个就能完成"), Formatting.stagePace(goal(done = 9986.0)))   // 还差 14 个、还有 295 天：14/295=0.05
          // 没达成就不显示 100%
          assertEquals("99.9%", Formatting.stagePercent(goal(done = 9996.0)))
          assertEquals(listOf("共完成 9999 个，是目标的 99%"), Formatting.stagePace(goal(done = 9999.0, elapsed = 365, status = PlanStatus.ENDED)))
          // 平均下来是 0 时不写“目前每天 0 分钟”
          assertEquals(listOf("之后每天 21 分钟就能完成"), Formatting.stagePace(goal(valueType = ValueType.DURATION, unit = null, done = 1.0, target = 6000.0)))   // 70 天共 1 分钟；5999/295=20.3
      }

      @Test fun `the editor hint works the total out per day`() {
          // 和卡片上 “之后每天 N 就能完成” 用同一个数：按这个数做，到最后一定够
          assertEquals("到 2027年12月19日 共 365 天，平均每天约 28 个", Formatting.totalHint(10000.0, "个", d("2026-12-20"), d("2027-12-19")))
          assertEquals("到 2027年12月19日 共 365 天，平均每天约 17 分钟", Formatting.totalHint(6000.0, "分钟", d("2026-12-20"), d("2027-12-19")))
          assertEquals("到 2026年12月20日 共 1 天，平均每天约 50", Formatting.totalHint(50.0, "", d("2026-12-20"), d("2026-12-20")))
          assertEquals("到 2027年12月19日 共 365 天，平均每天约 2.8 个", Formatting.totalHint(1000.0, "个", d("2026-12-20"), d("2027-12-19")))
      }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.FormattingTest"`
  Expected: 编译失败，`Unresolved reference 'stageNumbers'` 等。

- [x] **Step 3: 实现** 五个函数。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.domain.stats.FormattingTest"`
  Expected: 全部通过（原 12 个 + 新 4 个）。

- [x] **Step 5: 提交** — 跳过。

---

### Task 3: 用例带出目标（`DayData.stageGoals`、`PlanDetailData.stage`）

**Files:**
- Modify: `…/domain/usecase/today/ObserveDay.kt`、`…/domain/usecase/plan/ObservePlanDetail.kt`、`…/ui/today/TodayViewModel.kt`（`buildState` 先把数据放进状态，界面在任务 5 接）
- Test: `…/ui/today/TodayViewModelTest.kt`、`…/ui/plans/PlanDetailViewModelTest.kt`

**Interfaces:**
- Produces: `DayData` 多一个字段 `val stageGoals: List<StageGoal>`（今天进行中、有阶段目标的计划，按创建顺序）；`PlanDetailData.stage` 的类型从 `String?` 改成 `StageGoal?`；`TodayUiState` 多一个字段 `val stageGoals: List<StageGoal> = emptyList()`（只在所选日期是今天时有内容）。

- [x] **Step 1: 写失败的测试**

  `TodayViewModelTest`：
  ```kotlin
  @Test fun `the today page carries the stage goals of active plans`() = runTest(main.dispatcher) {
      val pushup = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0)
      val id = container.planRepository.create(pushup, today.minusDays(2))
      container.planRepository.create(count50(), today)                              // 没有阶段总量
      container.progressRepository.save(id, today.minusDays(2), 40.0)
      container.progressRepository.save(id, today.minusDays(1), 47.0)
      advanceUntilIdle()
      val goal = state().stageGoals.single()
      assertEquals(id, goal.planId); assertEquals("Pushup", goal.title)
      assertEquals(87.0, goal.done, 1e-9); assertEquals(3, goal.elapsedDays); assertEquals(2, goal.recordedDays)
      assertEquals(PlanStatus.ACTIVE, goal.status)
      // 翻到别的日期就不带目标卡片
      vm.previousDay(); advanceUntilIdle()
      assertTrue(state().stageGoals.isEmpty())
  }

  @Test fun `a paused plan has no goal card on the today page`() = runTest(main.dispatcher) {
      val id = container.planRepository.create(PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0), today)
      container.planRepository.setStatus(id, PlanStatus.PAUSED, today)
      advanceUntilIdle()
      assertTrue(state().stageGoals.isEmpty())
  }
  ```
  `PlanDetailViewModelTest`（沿用类里已有的 `container`、`vm` 的建法）：
  ```kotlin
  @Test fun `the detail page carries the stage goal`() = runTest(main.dispatcher) {
      val id = container.planRepository.create(PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0), today)
      container.progressRepository.save(id, today, 47.0)
      advanceUntilIdle()
      val goal = vm.uiState.value.data!!.stage!!
      assertEquals(47.0, goal.done, 1e-9); assertEquals(1, goal.elapsedDays); assertEquals(366, goal.totalDays)
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.today.TodayViewModelTest" --tests "com.dailyprogress.app.ui.plans.PlanDetailViewModelTest"`
  Expected: 编译失败，`stageGoals`、`stage` 类型不符等。

- [x] **Step 3: 实现**

  `ObserveDay`：`histories.mapNotNull { StatsCalculator.stageGoal(it, today) }.filter { it.status == PlanStatus.ACTIVE }` 放进 `DayData`。
  `ObservePlanDetail.build`：`stage = StatsCalculator.stageGoal(history, today)`。
  `TodayViewModel.buildState`：`stageGoals = if (date == today) data.stageGoals else emptyList()`。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.today.*" --tests "com.dailyprogress.app.ui.plans.*" --tests "com.dailyprogress.app.domain.usecase.*"`
  Expected: 全部通过。

- [x] **Step 5: 提交** — 跳过。

---

### Task 4: 组件 `StageGoalCard`

**Files:**
- Create: `…/ui/components/StageGoalCard.kt`
- Test: `…/ui/components/StageGoalCardTest.kt`

**Interfaces:**
- Consumes: 任务 1、2。
- Produces: `@Composable fun StageGoalCard(goal: StageGoal, modifier: Modifier = Modifier, heading: String = goal.title)`（标题一行左边；计划详情页传 “阶段目标”，见任务 6）。节点标签：卡片 `stage-card`、进度条 `stage-bar`、已填充部分 `stage-fill`、时间竖线 `stage-marker`、时间一行 `stage-time`、每天一行 `stage-pace`。

  排版（从上到下）：标题（titleMedium，超出一行省略）和百分比（titleMedium，主色）一行；累计 / 目标（headlineSmall）；进度条高 10dp、圆角，底色 `surfaceContainerHighest`，填充主色，竖线宽 2dp、高 14dp、颜色 `onSurfaceVariant`，左边缘位置 = (条宽 − 2dp) × timeProgress；时间一行（labelMedium，`onSurfaceVariant`）；“目前每天 …”“之后每天 …”各占一行（bodyMedium），卡片变窄（同时有几个目标）时也不会折行后剩一个字掉到下一行。文案为空的行不放。卡片底色 `surfaceContainerHigh`、圆角 16dp、内边距 16dp。

- [x] **Step 1: 写失败的测试**

  ```kotlin
  class StageGoalCardTest {
      @get:Rule val compose = createComposeRule()

      private val goal = StageGoal(1, "俯卧撑", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
      private val longName = "每天坚持做俯卧撑锻炼上肢力量争取一年之内完成一万 个".padEnd(50, '好')
      private val reading = StageGoal(1, longName, ValueType.DURATION, null, 2720.0, 6000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)

      private fun show(g: StageGoal) {
          compose.setContent { DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp)) } }
      }

      /** 大字号下显示一张给定宽度的卡片 */
      private fun showLarge(g: StageGoal, cardWidth: androidx.compose.ui.unit.Dp) {
          compose.setContent {
              CompositionLocalProvider(LocalDensity provides Density(compose.density.density, fontScale = 1.3f)) {
                  DailyProgressTheme { StageGoalCard(g, Modifier.padding(16.dp).width(cardWidth)) }
              }
          }
      }

      private fun layoutOf(text: String): TextLayoutResult {
          val results = mutableListOf<TextLayoutResult>()
          compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
          return results.single()
      }

      private fun SemanticsNodeInteraction.width() = getBoundsInRoot().let { it.right - it.left }

      /**
       * 这行字完整显示，而且整个落在卡片里。
       * 不用 hasVisualOverflow：它拿文字自己的宽度和排版时可用的最大宽度比，单行文字永远算“溢出”，测不出真被裁的情况。
       * 这里看的是每一行的两端都在文字自己的范围里、没有被省略、行数没被高度截掉；
       * 再量没被裁的边界（getBoundsInRoot 会被卡片的圆角裁掉，量出来永远在卡片里）。
       */
      private fun assertWholeInside(text: String) {
          val layout = layoutOf(text)
          assertFalse("$text 高度不够，行被截掉了", layout.didOverflowHeight)
          for (i in 0 until layout.lineCount) {
              assertFalse("$text 第 $i 行被省略了", layout.isLineEllipsized(i))
              assertTrue("$text 第 $i 行伸出了自己的范围: ${layout.getLineRight(i)} > ${layout.size.width}", layout.getLineRight(i) <= layout.size.width + 0.5f)
              assertTrue("$text 第 $i 行伸到了左边外面", layout.getLineLeft(i) >= -0.5f)
          }
          // 文字自己的宽度不能比它在屏幕上占的位置宽，宽出去的部分会被裁（比如被外面的小格子挤掉）
          val node = compose.onNodeWithText(text).getBoundsInRoot()
          val nodeWidth = with(compose.density) { (node.right - node.left).toPx() }
          assertTrue("$text 比自己的位置宽，伸出去的部分会被裁: ${layout.size.width} > $nodeWidth", layout.size.width <= nodeWidth + 1f)
          val b = compose.onNodeWithText(text).getUnclippedBoundsInRoot()
          val card = compose.onNodeWithTag("stage-card").getBoundsInRoot()
          assertTrue("$text 被挤出卡片: $b / $card", b.left >= card.left && b.right <= card.right && b.bottom <= card.bottom && b.top >= card.top)
      }

      @Test fun `the card shows the goal, where it stands, and how much per day`() {
          show(goal)
          listOf("俯卧撑", "23.5%", "2350 / 10000 个", "按时间应到 19% · 还剩 295 天", "目前每天 34 个", "之后每天 26 个就能完成").forEach {
              compose.onNodeWithText(it).assertIsDisplayed()
          }
      }

      @Test fun `the bar fills to the progress and marks where time says it should be`() {
          show(goal)
          assertEquals(0.235f, (compose.onNodeWithTag("stage-fill").width() / compose.onNodeWithTag("stage-bar").width()), 0.01f)
          val bar = compose.onNodeWithTag("stage-bar").getBoundsInRoot()
          val marker = compose.onNodeWithTag("stage-marker").getBoundsInRoot()
          assertEquals((70.0 / 365).toFloat(), (((marker.left + marker.right) / 2 - bar.left) / (bar.right - bar.left)), 0.01f)
      }

      @Test fun `a finished goal that fell short shows the result and nothing about time`() {
          show(goal.copy(done = 9200.0, elapsedDays = 365, status = PlanStatus.ENDED))
          compose.onNodeWithText("共完成 9200 个，是目标的 92%").assertIsDisplayed()
          compose.onNodeWithTag("stage-time").assertDoesNotExist()
          compose.onNodeWithText("92%").assertIsDisplayed()
      }

      @Test fun `a goal that expired while paused reads like a finished one`() {
          show(goal.copy(elapsedDays = 365, status = PlanStatus.PAUSED, deadlinePassed = true))
          compose.onNodeWithText("今天是最后一天").assertDoesNotExist()
          compose.onNodeWithText("共完成 2350 个，是目标的 24%").assertIsDisplayed()
      }

      @Test fun `a finished goal that was reached says so`() {
          show(goal.copy(done = 10000.0, elapsedDays = 365, status = PlanStatus.ENDED))
          compose.onNodeWithText("目标已达成").assertIsDisplayed()
          compose.onNodeWithText("100%").assertIsDisplayed()
          compose.onNodeWithTag("stage-pace").assertDoesNotExist()
      }

      @Test fun `a card can take a heading in place of the plan title`() {
          // 计划详情页的标题栏已经写着计划名
          compose.setContent { DailyProgressTheme { StageGoalCard(goal, Modifier.padding(16.dp), heading = "阶段目标") } }
          compose.onNodeWithText("阶段目标").assertIsDisplayed()
          compose.onNodeWithText("俯卧撑").assertDoesNotExist()
          compose.onNodeWithText("23.5%").assertIsDisplayed()
      }

      @Test
      @Config(qualifiers = "w360dp-h891dp-xxhdpi")
      fun `a long title and a duration goal fit on a narrow screen with large text`() {
          showLarge(reading, 328.dp)                                        // 360 − 16×2：只有一张卡片时的宽度
          compose.onNodeWithTag("stage-card").assertIsDisplayed()
          listOf("45 小时 20 分钟 / 100 小时", "按时间应到 19% · 还剩 295 天", "目前每天 39 分钟", "之后每天 12 分钟就能完成", "45.3%").forEach {
              compose.onNodeWithText(it).assertIsDisplayed()
              assertWholeInside(it)
          }
          // 标题只有一行，放不下就省略
          val title = compose.onNodeWithText(longName)
          assertEquals(1, layoutOf(longName).lineCount)
          assertTrue(layoutOf(longName).hasVisualOverflow)                 // 50 个字，确实被省略了
          assertWholeInside("45.3%")
          title.getBoundsInRoot()
      }

      @Test
      @Config(qualifiers = "w360dp-h891dp-xxhdpi")
      fun `each pace sentence keeps its own line in a card of the width used when there are several goals`() {
          // 今日页有两张卡片时每张 272dp 宽（360 − 16×2 − 56）
          showLarge(goal, 272.dp)
          // 两句各占一行，不会折行后剩一个字掉到下一行
          listOf("目前每天 34 个", "之后每天 26 个就能完成", "按时间应到 19% · 还剩 295 天").forEach {
              assertEquals("$it 折行了", 1, layoutOf(it).lineCount)
              assertWholeInside(it)
          }
          compose.onNodeWithTag("stage-pace").assertIsDisplayed()
      }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.components.StageGoalCardTest"`
  Expected: 编译失败，`Unresolved reference 'StageGoalCard'`。

- [x] **Step 3: 实现** `StageGoalCard.kt`。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.components.*"`
  Expected: `StageGoalCardTest` 8/8。

- [x] **Step 5: 提交** — 跳过。

---

### Task 5: 今日页放目标卡片

**Files:**
- Modify: `…/ui/today/TodayScreen.kt`
- Test: `…/ui/today/TodayScreenTest.kt`

**Interfaces:**
- Consumes: `TodayUiState.stageGoals`（任务 3）、`StageGoalCard`（任务 4）。
- Produces: 今日页里 `stageGoals` 非空时，在日期下面、当日清单上面显示标题“阶段目标”和一行横向排列的卡片（“x/y 已完成”那一行跟着清单滚动，所以卡片在它的上面）（容器 `stage-goal-row`）。只有一张卡片时占满宽度（左右各留 16dp）；多张时每张宽度 = 可用宽度 − 56dp，让下一张露出一角。目标行固定在清单上方，不随清单滚动。清单为空时，空状态显示在目标行下面。

- [x] **Step 1: 写失败的测试**

  ```kotlin
  private val goal = StageGoal(1, "俯卧撑", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
  private fun goalState(goals: List<StageGoal>, date: java.time.LocalDate = day) = TodayUiState(
      date = date, today = day, dayTitle = "今天 · 12月19日 周六", isToday = date == day, isFuture = false,
      summary = "", items = emptyList(), weeklyGoals = emptyList(), sheet = null, taskForm = null, undoTask = null, stageGoals = goals,
  )

  @Test fun `stage goals sit above the list, and only when looking at today`() {
      compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal)), TodayActions()) } }
      compose.onNodeWithText("阶段目标").assertIsDisplayed()
      compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
      compose.onNodeWithTag("stage-goal-row").assertIsDisplayed()
      // 清单为空：空状态在目标行下面
      val empty = compose.onNodeWithText("这一天没有要做的事。").getBoundsInRoot()
      assertTrue(compose.onNodeWithTag("stage-goal-row").getBoundsInRoot().bottom <= empty.top)
  }
  ```
  ```kotlin
  @Test fun `other days have no goal row`() {
      compose.setContent { DailyProgressTheme { TodayContent(goalState(listOf(goal), date = day.minusDays(1)), TodayActions()) } }
      compose.onNodeWithTag("stage-goal-row").assertDoesNotExist()
      compose.onNodeWithText("2350 / 10000 个").assertDoesNotExist()
  }

  @Test fun `with no stage goals the page looks as before`() {
      compose.setContent { DailyProgressTheme { TodayContent(goalState(emptyList()), TodayActions()) } }
      compose.onNodeWithText("阶段目标").assertDoesNotExist()
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.today.TodayScreenTest"`
  Expected: `stage goals sit above the list …` 失败，找不到“阶段目标”。

- [x] **Step 3: 实现** `TodayContent` 里的目标行。

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.today.*"`
  Expected: 全部通过。

- [x] **Step 5: 提交** — 跳过。

---

### Task 6: 计划详情页放目标卡片

**Files:**
- Modify: `…/ui/plans/PlanDetailScreen.kt`
- Test: `…/ui/plans/PlanDetailScreenTest.kt`

**Interfaces:**
- Consumes: `PlanDetailData.stage: StageGoal?`（任务 3）、`StageGoalCard`。
- Produces: `stage` 非空时，卡片在可滚动内容的最上面，原来的“阶段 x%”文字行去掉；`scheduleSummary`、`targetSummary`、`weekProgress` 照旧在卡片下面。卡片不重复标题栏里的计划名：`heading` 传 “阶段目标”。

- [x] **Step 1: 写失败的测试**

  ```kotlin
  @Test fun `a plan with a stage total leads with the goal card`() {
      val g = StageGoal(1, "背单词", ValueType.COUNT, "个", 2350.0, 10000.0, d("2026-01-01"), d("2026-12-31"), 365, 70, 50, PlanStatus.ACTIVE)
      compose.setContent { DailyProgressTheme { PlanDetailContent(state().copy(data = data(PlanStatus.ACTIVE).copy(stage = g)), PlanDetailActions()) } }
      compose.onNodeWithText("2350 / 10000 个").assertIsDisplayed()
      val card = compose.onNodeWithTag("stage-card").getBoundsInRoot()
      val summary = compose.onNodeWithText("每天 · 50 个").getBoundsInRoot()
      assertTrue(card.bottom <= summary.top)
      // 标题栏已经写着计划名，卡片不再重复一遍；原来 “阶段 x%” 那行文字去掉了
      compose.onAllNodesWithText("背单词").assertCountEquals(1)
      compose.onAllNodesWithText("阶段", substring = true).assertCountEquals(1)
      compose.onAllNodesWithText("阶段", substring = true)[0].assertTextEquals("阶段目标")
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.PlanDetailScreenTest"`
  Expected: 失败，找不到文字“2350 / 10000 个”。

- [x] **Step 3: 实现**

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.PlanDetailScreenTest"`
  Expected: 全部通过。

- [x] **Step 5: 提交** — 跳过。

---

### Task 7: 计划编辑页提示“平均每天约多少”

**Files:**
- Modify: `…/ui/plans/PlanEditorViewModel.kt`、`…/ui/plans/PlanEditorScreen.kt`
- Test: `…/ui/plans/PlanEditorViewModelTest.kt`、`…/ui/plans/PlanEditorScreenTest.kt`

**Interfaces:**
- Produces: `PlanEditorUiState` 多一个字段 `val totalHint: String? = null`；状态每次变化后重算：截止日期、阶段总量都是合法的正数、记录方式不是“仅打卡”时，且截止日期不早于开始日期时，等于 `Formatting.totalHint(总量, 显示单位, 开始日期, 截止日期)`，否则 null。开始日期：新建是今天，编辑已有计划是 `plan.startDate`。界面在“阶段总量”输入框的错误提示下面显示这一句（标签 `editor-total-hint`，bodySmall，`onSurfaceVariant`）。

- [x] **Step 1: 写失败的测试**

  `PlanEditorViewModelTest`：
  ```kotlin
  @Test fun `the form says how much the stage total is per day`() = runTest(main.dispatcher) {
      vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个")
      assertTrue(vm.uiState.value.totalHint == null)                                   // 还没填截止日期
      vm.onEndDateChange(today.plusDays(364))
      assertTrue(vm.uiState.value.totalHint == null)                                   // 还没填总量
      vm.onTotalTargetChange("10000")
      assertEquals("到 ${today.plusDays(364).year}年${today.plusDays(364).monthValue}月${today.plusDays(364).dayOfMonth}日 共 365 天，平均每天约 28 个", vm.uiState.value.totalHint)
      vm.onTotalTargetChange("-5")
      assertNull(vm.uiState.value.totalHint)                                          // 总量要是正数
      vm.onTotalTargetChange("10000")
      vm.onValueTypeChange(ValueType.NONE); assertNull(vm.uiState.value.totalHint)      // 仅打卡没有阶段总量
      vm.onValueTypeChange(ValueType.COUNT); vm.onUnitChange("个")
      vm.onTotalTargetChange("10000")
      vm.onTotalTargetChange("abc")
      assertNull(vm.uiState.value.totalHint)
      vm.onTotalTargetChange("10000"); vm.onEndDateChange(null)
      assertNull(vm.uiState.value.totalHint)
  }
  ```
  ```kotlin
  @Test fun `editing a plan works the hint out from the plan's own start date`() = runTest(main.dispatcher) {
      val today = d("2026-12-19")
      val input = PlanInput("Pushup", ScheduleType.DAILY, valueType = ValueType.COUNT, unit = "个", endDate = today.plusYears(1), totalTarget = 10000.0)
      val id = container.planRepository.create(input, d("2026-12-01"))
      val vm = container.planEditorViewModel(id); advanceUntilIdle()
      assertEquals("到 2027年12月19日 共 384 天，平均每天约 27 个", vm.uiState.value.totalHint)   // 10000/384=26.04
      vm.onValueTypeChange(ValueType.DURATION)
      assertEquals("到 2027年12月19日 共 384 天，平均每天约 27 分钟", vm.uiState.value.totalHint)
  }
  ```
  `PlanEditorScreenTest`：
  ```kotlin
  @Test fun `the stage total field says how much that is per day`() {
      val s = state(valueType = ValueType.COUNT, endDate = d("2027-01-31")).copy(totalTarget = "10000", totalHint = "到 2027年1月31日 共 44 天，平均每天约 227 个")
      compose.setContent { DailyProgressTheme { PlanEditorContent(s, PlanEditorActions()) } }
      compose.onNodeWithTag("editor-total-hint").assertIsDisplayed()
  }
  ```

- [x] **Step 2: 运行，确认失败**

  Run: `./gradlew :app:testDebugUnitTest --tests "com.dailyprogress.app.ui.plans.PlanEditor*"`
  Expected: 编译失败，`totalHint` 找不到。

- [x] **Step 3: 实现**

- [x] **Step 4: 运行，确认通过**

  Run: `./gradlew :app:testDebugUnitTest` 和 `./gradlew :app:assembleDebug`
  Expected: 全部通过，构建成功。

- [x] **Step 5: 提交** — 跳过。

---

### Task 8: 真机验证

**Files:** 截图放 `docs/screenshots/12-*.png`。

- [x] **Step 1:** 安装：`~/Android/Sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk`。
- [x] **Step 2:** 新建计划 Pushup：每天、数量、单位 pcs、每次目标 30、截止日期一年后、阶段总量 10000。确认编辑页出现“到 … 共 … 天，平均每天约 … pcs”。截图 `12a-editor-hint`。
- [x] **Step 3:** 记 47，回到今日页：目标卡片出现在完成情况下面。截图 `12b-today-goal`。
- [x] **Step 4:** 进计划详情：卡片在最上面。截图 `12c-detail-goal`。
- [x] **Step 5:** 深色模式再看一遍今日页。截图 `12d-dark-today-goal`；看完把手机恢复浅色（`adb shell cmd uimode night no`）。
- [x] **Step 6:** 检查 logcat 没有 `FATAL EXCEPTION`。
