# 第一条联调流程 · 从课件原页到下一次复习

目标是让同学用自己的课件完成两轮学习。两个构建变体都从「今天」进入。自主回忆无需登录、模型、麦克风和通知权限。新增的原文练习、AI 出题及复习队列见 [本地模型与练习](local-model.md)。开发版「设置 → 体验样例学习流程」保留 D01 的作业和客观题测试，独立存储。

## 先跑一次

使用 JDK 17、Android SDK 35 和 API 29 以上设备。在仓库根目录运行以下 PowerShell 命令。第一条用合成输入跑接口测试，无需设备。第二条需要已连接的测试设备。

```powershell
.\gradlew.bat :app:testDevDebugUnitTest --tests "*PageRecallTest"
.\gradlew.bat :app:installDevDebug
```

添加课程，选择任意能阅读的 PDF 或图片。进入「今天」，读一页，在课件预览上方，点「自由回忆第 N 页」。写下一个要点，点「对照原页」，在原页下方自评。回到页面上方查看复习日期，点「再次回忆第 N 页」进入第二轮。可以提前复习。

## 分工与交付

先读 [公共类型和接口](../core/contract/src/main/kotlin/com/team/learning/core/contract/Recall.kt)，再看自己的一行。每个功能模块只依赖公共契约和 UI。新实现放在本模块，由应用层组装。以下最后一列是可以并行认领的后续工作。

| 方向 | 实现入口 | 本轮职责 | 下一份 PR 及验收 |
| --- | --- | --- | --- |
| 资料 | [DocumentPages](../feature/bucket/src/main/kotlin/com/team/learning/feature/bucket/DocumentPages.kt) | 校验课程、资料和页码，生成来源引用 | 增加页级来源测试，覆盖图片、末页和越界。准备多文件 ID 映射，禁止跨课程串页 |
| 推荐 | [PageCoach](../feature/coach/src/main/kotlin/com/team/learning/feature/coach/PageCoach.kt) | 给指定页生成回忆指令，保留来源 | 增加适合概念页、例题页的提示模板。无可靠分类时保留通用提示 |
| 会话 | [PageSessions](../feature/session/src/main/kotlin/com/team/learning/feature/session/PageSessions.kt) | 开始、校验草稿、进入核对 | 补齐暂停和恢复用例，恢复后页码、文本与阶段一致 |
| 评估 | [PageAssessment](../feature/assessment/src/main/kotlin/com/team/learning/feature/assessment/PageAssessment.kt) | 记录自评，拒绝跳过核对 | 设计自评历史与客观作答的隔离测试，不能将自评写成正确率 |
| 规划 | [PagePlanner](../feature/planner/src/main/kotlin/com/team/learning/feature/planner/PagePlanner.kt) | 根据自评计算下个本地日期 | 增加多页到期排序测试，过期优先，明确同日顺序 |
| 集成 | [PageRecall](../app/src/main/kotlin/com/team/learning/PageRecall.kt) · [阅读器](../app/src/main/kotlin/com/team/learning/OutlinePreview.kt) | 读取文件、保存状态、展示错误和组装各模块 | 扩展多页计划为多文件索引并提供迁移测试 |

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

- 当前一门课程只有一份文件，所以应用暂用课程 UUID 充当资料 ID。模块仍须分别传递两者。界面、Ref 和计划使用 1 基页码，只有渲染器和阅读进度使用 0 基索引。URI 只由应用持有。
- 每门课保留一个未结束草稿，每页保留一条最近计划。草稿保存页码、题目、摘录、回答和阶段。核对阶段锁定原页，文件无法打开则不显示自评按钮。放弃草稿保留旧计划。完成自评会清空草稿并更新该页计划。删除课程清理两者。
- 自评、手动打卡和 D01 客观题评分彼此独立。固定时间通知汇总所有课程已到期的页数。1 天和 3 天是首轮联调参数，尚未验证学习效果。
- 本轮不包含知识点自动提取、自动判题、跨课排序、完整历史和云端同步。需要新增字段或状态时，先在公共契约 PR 里给出输入、失败示例、兼容策略和契约测试。

## 合并前验收

1. 用图片测试第 1 页，用 PDF 测试中间页。写作时原页隐藏，空白不能提交。核对时不可翻到另一页。
2. 输入一半切换课程再返回，草稿仍在。第二门课看不到第一门课的回答。核对时重启应用，仍能打开对应原页。
3. 先选「还需练习」，观察次日日期。再次回忆并选「能讲清楚」，观察三日后日期。原来的计划只在新自评成功后更新。
4. 使用临时文件验证授权失效或文件移走时无法评分。移除测试课程，确认原文件仍在。不要把课件、录音、个人截图或签名提交到 Git。
5. 从最新 main 建 feature 分支，提交自己模块与测试。PR 写清输入、期望输出、实际结果和未测设备。改动公共接口时同步检查两个变体和 D01。

```powershell
.\gradlew.bat :app:assembleDevDebug :app:assembleDeviceDebug :app:testDevDebugUnitTest :app:lintDevDebug
```
