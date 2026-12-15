# 织时有序 · TimeWeave

**让零碎有序，让成长连续**<br>
*Weave time into growth*

[![Android 构建与测试](https://github.com/Shau-Univerhang/TimeWeave/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Shau-Univerhang/TimeWeave/actions/workflows/android.yml)

织时有序是一款端侧优先的 Android 学习应用，帮助学生利用零碎时间安排练习、中断后续学，并根据作答情况安排复习。

当前为本地试用版。真实课程与 D01 教学样例分别存储。开发基线为 2026-12-13《软件详细设计说明书》V1.0 第 2–4、9、11 节。暂用包名 `com.team.learning`。设备版保持离线，开发版可在用户确认后通过 ADB 调用电脑本地模型。详见 [本地模型部署与课件练习](docs/local-model.md)。

## 团队开发入口

先读 [试用步骤、数据模型与验收](docs/field-guide.md) 和 [原页回忆接口](docs/page-recall.md)。两个版本均可从课件原页开始回忆、对照自评、安排下一次复习。组员可按模块独立运行契约测试。下方 D01 用于单独回归样例作业流程。

## 第一次运行

先克隆仓库并进入工程目录。

```shell
git clone https://github.com/Shau-Univerhang/TimeWeave.git
cd TimeWeave
```

用 Android Studio 打开含 `settings.gradle.kts` 的目录。将 Gradle JDK 指向 JDK 17，安装 Android SDK Platform 35 和 Build Tools 35.0.0，选择 app 的 **devDebug**，运行到 API 29 及以上的模拟器或测试机。首次构建要下载 Maven、Google 和 Gradle 依赖。命令行也可直接使用 Wrapper，先设置本机 JAVA_HOME、ANDROID_HOME。

```powershell
.\gradlew.bat :app:assembleDevDebug :app:testDevDebugUnitTest :app:lintDevDebug
.\gradlew.bat :app:assembleDeviceDebug
```

开发 APK 位于 `app/build/outputs/apk/dev/debug/app-dev-debug.apk`。有已授权的测试机时可用 `.\gradlew.bat :app:installDevDebug`。不同电脑的调试签名可能不同，安装前先核对版本和本机已有数据。

| 变体 | 包名 | 范围 |
| --- | --- | --- |
| devDebug | com.team.learning.dev | 内置 D01，固定日期和模拟识别，Room 独立保存进度，可重置 |
| deviceDebug | com.team.learning | 支持本地课程及设备能力检查，未集成 OPPO SDK，不打包 testing |

## 本地课程

在「资料」添加课程，同一门课可加入多份图片或 PDF。打开文件，从具体页添加作业、记笔记、回忆或练习。在「计划」维护课表、改期、确认提交。在「资料」也可一次选择整个课程目录，预览分组后批量归档。在「今天」直接打开系统建议的原页，或点「换个学习方式」逐步调整时间和纸笔条件。在「我的」查看学习足迹、关闭学习建议、设置每日提醒。系统通知可能延迟，在上课时段送达的每日提醒会跳过。

两个版本都可离线使用。Android 15 起支持文本 PDF 检索和原文练习，图片及没有文本层的页面可手动回忆。设备版未接入 OPPO AIUnit。开发版仅在确认后将选定摘录和问题交给本机模型。详见[模型联调](docs/local-model.md)。

## 用 D01 联调

在开发版的「我的」中打开「体验样例学习流程」。

1. 打开资料，点击识别样例通知。核对或手填 `2026-12-18 18:00` 后加入计划。输入限上海时间。样例是内置文字与题目，未实现外部截图或 PDF 解析。
2. 在计划里推迟 30 分钟，作业截止不变。打开学习，选 5 分钟、无纸笔。3 分钟只读原页，15 分钟且可书写时选择解释活动。
3. 页号 2 选 5，首次独立正确的演示估计为 77.5%。选 2 时约为 16.9%。看提示再答不更新估计。点击暂停后再继续，检查原答与解释。解释在点暂停或完成时保存，不自动评分。
4. 完成练习，检查计划里的作业仍待提交。演示时钟按计划当天晚上 20:10 或更晚的计划时刻计算完成时间。初学后隔天复习，第二题独立选对 7 升一档。两题用完可回看原页。
5. 进入设置重置，切换无结果、权限不足、超时，返回资料页重试。手填仍可用。重置只删除开发版样例记录。

## 组内分工

每项开发从最新的 main 新建分支，例如 `feature/planner-reminders`。提交 PR 时说明修改了哪些接口、怎样复现和验证、哪些设备行为还没测。向 main 推送或提交 PR 后，GitHub Actions 会构建两个调试版，运行开发版单测和 Lint。公开仓库只使用脱敏样例。

| 负责人方向 | 可直接修改 | 先看哪些接口 | 下一步 |
| --- | --- | --- | --- |
| 资料 | feature/bucket | Bucket、LocalAi | 文件指纹去重、来源核对、持久化全文索引 |
| 规划 | feature/planner | Planner、Reminders | 多任务自动重排、跨时区与提醒实测 |
| 推荐 | feature/coach | Coach | 根据反馈调整候选，验证推荐理由与用户偏好 |
| 会话 | feature/session | Sessions | 计时、异常恢复、结束事件 |
| 评估 | feature/assessment | Assessment、AnswerKey | 多技能参数、撤销后重算计划、题库校验 |
| 公共工程 | app、core/*、testing | StudyStore、Event、LocalAi | 资料库迁移、事件消费、真机适配、平台通知和权限 |

- [契约原文](core/contract/src/main/kotlin/com/team/learning/core/contract/Contract.kt) 与说明书 §3 一致。[会话与联调模型](core/contract/src/main/kotlin/com/team/learning/core/contract/Study.kt) 和 [设备端口](core/contract/src/main/kotlin/com/team/learning/core/contract/Device.kt) 是本轮补充，合并前共同复核。ID 为 UUID，时间为 UTC 毫秒，显示用 IANA 时区，页码从 1 开始。
- 每个 feature 仅依赖 contract 和 ui。D01 由 [Wiring](app/src/dev/kotlin/com/team/learning/Wiring.kt) 组装。真实课程使用 [LibraryModel](app/src/main/kotlin/com/team/learning/LibraryStore.kt) 协调数据库写入，排序与排期规则在 [Agenda](app/src/main/kotlin/com/team/learning/Agenda.kt)。改动公共类型时同一变更更新实现、夹具和 [跨模块测试](app/src/testDev/kotlin/com/team/learning/WorkflowTest.kt)。避免多人同时改导航和注入文件。
- [D01](testing/src/main/kotlin/com/team/learning/testing/D01.kt) 是唯一共享样例。仅 dev 引用。设备不可用时保留错误状态，不用模拟结果冒充 AI。
- [本地库](core/data/src/main/kotlin/com/team/learning/core/data/StudyDatabase.kt) 仅用于 D01，存单课快照、最近会话和作答，原页由样例提供。作业与学习共用快照版本，排期只处理当前一项，尚未实现 §4 多表、事件回放、完整撤销重排。迁移保留历史，禁止破坏性重建。只读原件或测试数据不提交用户隐私。
- 真实课程存储参见 [LibraryDatabase](core/data/src/main/kotlin/com/team/learning/core/data/LibraryDatabase.kt)。当前 JVM 测试验证业务规则。Room 事务、杀进程恢复、系统提醒、断网与 AIUnit 需要另做设备测试。接入前核实正式包名、签名、SDK 版本、机型、ColorOS 和授权范围。
- 依赖版本在 gradle/libs.versions.toml。升级时用上述任务加 `--write-locks` 同步锁文件，检查差异。不要提交 local.properties、构建目录或密钥。
