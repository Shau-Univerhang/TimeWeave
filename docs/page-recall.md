# 第一条联调流程 · 从课件原页到下一次复习

两个构建变体都使用 [真实课程库](field-guide.md)。开发版「我的 → 体验样例学习流程」保留 D01 作业与客观题测试，独立存储。

## 先跑一次

使用 JDK 17、Android SDK 35 和 API 29 以上设备。在仓库根目录运行以下 PowerShell 命令。第一条用合成输入跑接口测试，无需设备。第二条需要已连接的测试设备。

```powershell
.\gradlew.bat :app:testDevDebugUnitTest --tests "*PageRecallTest"
.\gradlew.bat :app:installDevDebug
```

添加课程，选择任意能阅读的 PDF 或图片。在「学习」读一页，在预览上方点「自由回忆第 N 页」或「回忆第 N 页」。写下一个要点，点「对照原页」，在原页下方自评。回到页面上方查看复习日期，点「再次回忆第 N 页」进入第二轮。可以提前复习。

## 分工与交付

| 方向 | 实现入口与边界 |
| --- | --- |
| 资料 | feature/bucket 的 DocumentPages 检查页码，应用层的 OutlinePreview 与 Dashboard 读取所选文件 |
| 推荐 | feature/coach 的 PageCoach 提供通用提示，应用层 Agenda 按草稿、作业、复习与场景排序 |
| 会话 | feature/session 的 PageSessions 校验状态，应用层 PageRecall 保存草稿、原词与提示记录 |
| 评估 | feature/assessment 的 PageAssessment 校验自评，updateMastery 用于首次独立原词题 |
| 规划 | feature/planner 的 PagePlanner 保留首轮基线。实际多轮排期调用 Agenda.nextDays |
| 集成 | core/data 的 LibraryDatabase 与应用层 LibraryStore 处理存储、迁移与清理 |

## 接口约定

本轮是进程内 Kotlin 调用。以 [Recall.kt](../core/contract/src/main/kotlin/com/team/learning/core/contract/Recall.kt) 为准。沿用 [Contract.kt](../core/contract/src/main/kotlin/com/team/learning/core/contract/Contract.kt) 的 Id、Ref、Reply、Code。调用都是同步纯计算，文件解码由应用异步处理。将来引入 OCR 或模型时，应另行约定异步接口及取消行为，避免阻塞 UI。

| 调用顺序 | 输入 | 成功输出 | 调用方如何处理失败 |
| --- | --- | --- | --- |
| PageSource.locate | courseId、materialId、从 1 开始的 page、实际 pageCount | Reply.Ok(RecallPage)，Ref 的两个音频时间为空 | 空白 ID 返回 INVALID，越界返回 NO_SOURCE，不开始会话 |
| RecallCoach.prompt | RecallPage | RecallPrompt，原样保留 page | 当前始终有通用提示 |
| RecallSessions.start | RecallPrompt | WRITING 阶段，答案为空 | 每次新开清空上轮答案 |
| RecallSessions.check | 写入 answer 的 RecallSession 副本 | Reply.Ok，去掉首尾空白，进入 CHECKING | 空白返回 INVALID，重复核对返回 CONFLICT |
| SelfAssessment.rate | 已核对的会话、AGAIN 或 CLEAR | Reply.Ok(RecallResult)，保留来源 | 未核对返回 CONFLICT，空白返回 INVALID。失败不改计划 |
| RecallPlanner.plan | RecallResult、设备本地 LocalDate | RecallPlan，含完成日与到期日 | 当前按自然日加 1 或 3 天，没有时间戳换算 |

例如输入课程 course、资料 doc、第 3 页、共 30 页。12 月 31 日选择 AGAIN，下一次为 1 月 1 日。当天再选 CLEAR，下一次为 1 月 4 日。两轮都必须指向 doc 第 3 页。可复制 [PageRecallTest](../app/src/test/kotlin/com/team/learning/PageRecallTest.kt) 的输入，不需要复制真实课件。

### 状态归属与限制

- 课程和资料分别传递 ID，每门课可以有多份文件。界面、Ref 和计划使用 1 基页码，渲染器和阅读进度使用 0 基索引。
- 每份资料保留一个未结束草稿，每页最新记录决定当前计划。草稿保存页码、题目、摘录、回答和阶段。核对阶段锁定原页，文件无法打开则不显示自评按钮。放弃草稿保留旧计划。完成自评会清空草稿并更新该页计划。删除课程清理两者。
- 自评、手动打卡和 D01 客观题评分彼此独立。固定时间通知汇总所有课程已到期的页数。1 天和 3 天是首轮联调参数，尚未验证学习效果。
- 持久化、历史与跨课推荐的边界见 [本地试用与验收](field-guide.md)。

## 合并前验收

1. 用图片测试第 1 页，用 PDF 测试中间页。写作时原页隐藏，空白不能提交。核对时不可翻到另一页。
2. 输入一半切换课程再返回，草稿仍在。第二门课看不到第一门课的回答。核对时重启应用，仍能打开对应原页。
3. 先选「还需练习」，观察次日日期。再次回忆并选「能讲清楚」，观察三日后日期。原来的计划只在新自评成功后更新。
4. 使用临时文件验证授权失效或文件移走时无法评分。移除测试课程，确认原文件仍在。不要把课件、录音、个人截图或签名提交到 Git。
5. 从最新 main 建 feature 分支，提交自己模块与测试。PR 写清输入、期望输出、实际结果和未测设备。改动公共接口时同步检查两个变体和 D01。

```powershell
.\gradlew.bat :app:assembleDevDebug :app:assembleDeviceDebug :app:testDevDebugUnitTest :app:lintDevDebug
```
