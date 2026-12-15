# 从 PDF 到本地练习

## 两种运行方式

- 两个变体均可断网运行。Android 15 及以上用 PdfRenderer 读取 PDF 文字层。目录按页码定位，关键词匹配前 300 页每页前 4000 个字符，索引只在阅读期间留在内存。原文填空按定义词与句长挑选摘录，属于规则生成。图片、扫描件、提取失败或旧系统仍可浏览、按页码跳转和自主回忆。
- devDebug 额外支持电脑本地推理。手机或模拟器通过 ADB reverse 连接电脑的 llama.cpp。只有确认发送弹窗中显示的文本后才发起请求。从资料检索结果提问时也会发送你确认的问题。没有自动上传全文、作答、录音或文件地址的流程。deviceDebug 不包含 HTTP 客户端实现及 INTERNET 权限，OPPO 推理尚未接入。

## Windows 联调

准备 JDK 17、Android SDK 35、平台工具和已授权的 Android 15 设备。仅在自己的测试设备和可信电脑使用。模型和二进制请放在仓库外。

1. 在 [Qwen 官方仓库](https://huggingface.co/Qwen/Qwen3-0.6B-GGUF/tree/main) 下载 Qwen3-0.6B-Q8_0.gguf，重命名为 qwen.gguf。启动脚本会校验 SHA-256。
2. 在 [llama.cpp b13171](https://github.com/ggml-org/llama.cpp/releases/tag/b13171) 下载 Windows CPU x64 压缩包，校验发布哈希，将可执行文件与 DLL 一起解压到同级 cpu 目录。目录结构为 qwen.gguf 和 cpu/llama-server.exe。
3. 在仓库根目录运行下列 PowerShell 命令。根据实际目录、adb devices 输出修改参数。脚本只绑定 127.0.0.1，使用 2048 token 上下文、6 线程、单并发。启动前确保 18765 未被其他服务占用。

```powershell
.\gradlew.bat :app:installDevDebug
$params = @{ ModelDir = 'D:\Models\TimeWeave'; Serial = 'emulator-5580'; Adb = 'adb.exe' }
.\scripts\start-local-model.ps1 @params
```

4. 在「资料」打开文本 PDF 的定义页，选择「本地 AI 出题」。确认摘录无敏感内容再发送。回答后检查题目、摘录和原页是否一致。小模型可能沿用英文、偏题或误解原文，不能充当自动评分依据。
5. 在「资料」搜索关键词，点命中页下的「用摘录提问或总结」，预览问题与最多 480 字的摘录后发送。只使用这一项来源。回答请对照原页确认，尤其注意跨语言术语歧义。
6. 设备断开后需要重新运行脚本。结束联调执行下列命令，移除转发并关闭此目录的专用模型服务。该 HTTP 服务没有身份认证，请勿暴露到局域网。

```powershell
.\scripts\start-local-model.ps1 @params -Stop
```

## 模块边界与测试

- [Practice.kt](../app/src/main/kotlin/com/team/learning/Practice.kt) 定义 QuestionModel.ask、摘录规则、原词小测与旧计划解码。当前作为应用层试验接口。后续模型适配器仅接收用户确认过的摘录，返回一个问题或一段回答，保留摘录用于核对。禁止用生成内容替代资料原文。
- [开发版实现](../app/src/dev/kotlin/com/team/learning/Model.kt) 请求本机 /v1/chat/completions，限制 JSON 结构为 question 或 answer 字符串，不跟随重定向。连接超时 2.5 秒，读取超时 30 秒。失败后原文练习和自主回忆仍可用。
- 每次练习写入 Room。每份资料每一页的最新自评决定下次复查日，原问题与摘录可离线复用。详见 [数据边界](field-guide.md)。
- 运行 ` .\gradlew.bat :app:testDevDebugUnitTest --tests "*PracticeTest" ` 检查文本提取后的摘录选择和计划更新。Android PDF 渲染、模型响应及通知需要另行设备测试。
