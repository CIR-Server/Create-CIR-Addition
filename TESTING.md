# Compatibility regression checks

## 3.7.0 发布前复测

- 在隔离存档中发起 `/cir forceCleanup`，倒计时结束前退出，随即打开另一个有测试掉落物的存档。确认旧倒计时未继续，掉落物保留，MSPT 监控重新采样。
- 让物流桥进入待机后，分别关闭 `create` 和 `stockBridgeOptimization`。在两轮测试中各改变一次库存，核对正常轮询与取货，随后恢复原配置。
- 备份后启用实验性休眠和 `/cir hideIdle true`。在机器休眠后缩短视距，再恢复视距并靠近。核对模型、离合器复位和机器转动，检查是否有残留的隐藏部件。登录摘要每行最多两项，名称与 `true` 或 `false` 之间应有一个空格。
- 用下方的 `MachineSoundRegression` 检查合并后钻头敲击、石块破碎各自保持原音量，锅炉排气仍保留增益上限。实机分别对比单个钻头、轴承钻阵与包壳后的钻阵，保持听音位置不变，切换 `/cir liteCobble true` 和 `/cir liteCobble false`，检查敲击与破碎的相对音量。再单独切换 `/cir liteBoiler` 核对排气声。

## 3.7.0-rc3 机器休眠与登录提示

在隔离测试存档运行 `tools/stockbridge-regression/gameTest/NoticeGameTests.java`，保留默认的铁路优化和物流桥选项。分别测试新建配置和旧版配置中已设置 `extremeOptimizer = true` 的情况，核对两种配置生成的中文与英文实验性功能警告。第二组启动参数添加 `-Dcir.test.sleep=true`。

使用测试玩家直接调用登录监听器，核对 1 级玩家不接收、2 级管理员收到三种语言的对应提示。临时翻转配置后，休眠状态仍应以启动时的值为准。未启动时只标黄，已启动时标绿并单独发送品红色备份警告。两组各通过 36 项 GameTest。单人存档房主的显示仍需在客户端内确认。

## 3.7.0-rc3 客户端音效

- 用 JDK 21 将 `tools/extreme-regression/client/MachineSoundRegression.java` 单独编译到测试目录，类路径使用当前 CIR JAR 和客户端编译依赖。运行 `com.cirserver.createciraddition.client.MachineSoundRegression`，检查缺省值、旧设置、同刻合并、最近声源、音量上限、组数溢出和跨刻清空。
- 使用 NeoForge 21.1.267、Create 6.0.10、Sodium 0.8.13、Create Better FPS 1.1.5 和 Sound Physics Remastered 1.5.5，在无窗口环境下核对锅炉、网络包、方块破碎和轴承的客户端注入。另用模拟播放接口检查同刻相邻的 36 对锅炉音效保留两层，32 组固定钻头敲击与破碎声各保留一次。以上只统计播放调用。
- 实机复测时固定视角、音量和资源包，分别切换 `/cir liteBoiler` 和 `/cir liteCobble`。测试单台、成片机器和分离的机器，核对方向与听感。再对照自行挖石头、列车、背罐、暂停和切换维度。下文近距离渲染对照为此前的渲染测试，不代表本次音效优化的帧率收益。

## 量子环登记与升级

在隔离存档中运行 `QuantumStructureGameTests` 和 `QuantumProtocolGameTests`。后者会重设基地并模拟跨存档登记表，不能在正式服执行。

- 使用实际 AE2 量子环验证完整结构登记、断环、重新组装及卸载保护。独立中心和带物品 ID 的告示牌不应登记。
- 用管理员和低权限来源检查两个命令别名，核对三语预警、设置基地、取消、停用及登记表标识。逐次调用游戏刻处理器，验证 12,000 刻间隔和第 144,000 刻才启用。测试没有等待现实两小时。
- 旧版升级测试使用启用了 `quantumLimiterEnabled` 的旧配置和旧版 `create_cir_addition_home.dat`，启动参数加 `-Dcir.verifyLegacyRing=true`。确认旧版不自动执行限制，管理员可用 `disable` 关闭迁移提醒。

## 世界生成与铁路调度回归

仅在隔离的全新测试存档中运行。Java 21、Minecraft 1.21.1、NeoForge 21.1.267、Create 6.0.10 和 NeoForge Carpet。使用 `tools/stockbridge-regression/gameTest` 下的 `RailRoutingGameTests`、`TrackingViewGameTests` 和 `ChunkPreparationGameTests`，测试模组沿用 `stockbridge_test` 命名空间和 `hopper_counter` 模板。可同时加入 `RedstoneP2PGameTests`、AE2 19.2.20 与 GuideME。测试类不会随模组加载。

- 铁路使用 Create 的轨道图和时刻表。四条平行线跨 2048 格，设 32 组各 4 个同名站台、5 组岔道和 16 辆列车。逐次切换优化，比较选中的站台对象、正反向距离、代价和每个岔道。还检查反向驾驶、手动驾驶、无目标、改名、通配符、显示屏、取送包裹及强制红灯。测试覆盖静态调度和一次信号扫描，未模拟列车长时间实际运行。
- 视距测试比较原版和优化的完整增删事件序列，含半径 2 至 32、对角移动、负坐标、视距切换及传送。队列测试检查 25 格/秒边界、持续过载和恢复、近场优先、取消和释放、非目标队列隔离。空区块段测试覆盖并行交接、上限、存档命中以及读新区块时切换配置。
- 若需对比地形，使用 `-Dcir.verifyTerrain=true -Dmax.bg.threads=1`，两次分别从全新 GameTest 世界启动，保持相同模组和种子，只切换 `prepareChunkSections`。逐阶段比较日志中 `Nether 3x3` 的方块状态、生物群系指纹及非空气方块数。单线程参数仅用于控制对照实验。多线程生成时即使两次均关闭预构造也可能得到不同的装饰结果。
- 实服评估应记录同种子、同路线、同飞行速度下的 P95 MSPT、区块到达时间和后台线程负载。另测两名玩家同时进服、传送及飞行的情况。若远景跟不上，保持 `terrainBackpressure = false`。

### 本机隔离测试记录

加入 Create Threaded Trains 1.0.0、Create Railways Navigator 0.10.1-beta 和 Create Power Loader 2.0.5。以下使用正常后台线程数量，在 4 个新进程中分别取批次中位数，再对 4 次结果取中位数。铁路每轮交替开关，其他项直接比较两种实现。

| 测量内容 | 对照 | 优化 |
|---|---:|---:|
| 16 车各选路一次 | 5.09 ms | 2.96 ms |
| 视距 10 的一次差分 | 2.78 µs | 0.54 µs |
| 视距 32 的一次差分 | 21.31 µs | 1.41 µs |
| 已备好空区块段时的单次主线程构造 | 1.67 µs | 0.54 µs |

差分计时不含网络发送，构造计时不含后台准备、地形计算或实际存档 I/O。这些结果只适用于表中所列操作。

两次最终对照均通过 11 项 GameTest，包含 3 项 AE2 红石 P2P 回归。种子 0 的下界按固定顺序生成 5×5 区块，比较中央 3×3 区块。外围一圈用于控制跨区块装饰写入顺序。预构造开启和关闭时，噪声、地表、洞穴、装饰和完整区块五个阶段的方块与生物群系指纹逐阶段一致。保存后再读取中央 9 个区块，方块状态差异为 0。

## Create 6.0.10 machine tests

### 休眠与唤醒

使用 Java 21、Minecraft 1.21.1 和 NeoForge 21.1.267。在隔离环境将 `tools/extreme-regression/gameTest` 中的测试类加入 NeoForge Carpet 的 `gameTest` 测试模组，沿用 `neoforge_carpet_test` 命名空间和 `hopper_counter` 模板。仅在全新测试世界运行，这些用例会在模板范围以外搭建机器。生产模组不加载这两个类。

1. 两端使用同一份 CIR。先用默认配置运行，再在测试服务端 `config/create_cir_addition.toml` 顶层写入 `extremeOptimizer = true` 并重启。服务端无需 Sodium。
2. 检查单动力源、离合器、32 根轴与磨石。断开不足 1200 刻时不能休眠。库存实写应唤醒，恢复供能后检查转速和库存。空传送带的输入也应唤醒机器。
3. 分别检查跨区块、独立第二动力源、周期脉冲、轴承和起重机。它们均应保持正常更新。待机后进入区块、增删方块、新增动力源或使离合器复位均应解除休眠。快速脉冲结束时可能跳过最后一次断开，直到下次有效断开前仍按 Create 原逻辑运行。
4. 运行同步包编解码、距离和帧率边界用例。另用实际客户端检查已休眠轴的 Flywheel 模型。实测距离 4 个区块时模型移除，回到 3 个区块显示。再次离开并恢复供能，客户端从暂停状态恢复正常方块实体更新，轴转速从 0 恢复到 16 RPM，模型可见。

独立运行 Carpet 通过 166 项。额外加载 Create、CIR、Sable、航空学、飞控学、柴油动力、灾变、警卫村民及其他测试依赖，加入机器用例和 Carpet 的 CMS 475 回归用例，开启和关闭机器休眠与轴承碰撞优化各通过 176 项。两套蓝图的简化碰撞体从 196 个降到 169 个，保留了 168 个动力钻头。在前后两段采样区间，每台分别产出 14,788 和 3,808 个圆石。两段长度不同，只与关闭优化时的对应区间对照。

### 近距离渲染对照

隔离客户端加载 Create 6.0.10、Flywheel 1.0.6、Sodium 0.8.13 和 Create Better FPS 1.1.5。每个场景固定相机，在渲染帧结束时记录相邻帧时间差，每档 160 个游戏刻，约 8 秒。第一轮先开后关，复测加入 Sable 2.0.6，先关后开。数值单位为毫秒，越低越好。

| 运行场景 | 关闭时中位数 | 开启时中位数 | 关闭时 P95 | 开启时 P95 |
|---|---:|---:|---:|---:|
| [475 号刷石机](https://www.creativemechanicserver.com/detail/475/) 无外壳版，168 个钻头，`liteCobble` | 2.35 | 1.45 | 13.22 | 3.70 |
| 同一刷石机，加入 Sable | 4.18 | 1.74 | 17.14 | 4.31 |
| 8 台锅炉，72 个超级加热燃烧室，144 台引擎，`liteBoiler` | 2.34 | 1.81 | 15.02 | 11.41 |
| 同一锅炉阵列，加入 Sable | 2.23 | 1.91 | 15.40 | 12.65 |

刷石机下半部浸水，五个工作盆各装 1 B 岩浆。锅炉使用创造模式持续供热，未模拟乙醇吸管供料。开启后钻头自转和引擎连杆的动画最多每游戏刻更新一次，粒子更少。实际收益随视角、光影和模组组合变化。帧时间只反映该客户端场景，无法据此推算生产服 MSPT。服务端用例检查休眠期间正常方块实体更新是否停止及唤醒行为，未测量整服负载。

Sable 2.0.6 可能在删除 Flywheel 实例后保留按位置查询的旧引用。复测时同时检查活动实例和位置索引，两者都应在距离 4 区块时消失，回到 3 区块或机器恢复供能后重建。

### 物流桥、传动轮和存储回归

- 使用 Create 6.0.10、Stock Bridge 0.2.0、AE2 19.2.20 和 `tools/stockbridge-regression/gameTest`。编译可选存储测试时加入 NeoEcoAE 21.3.1。用 `-Dstockbridge.beforePullFix=true` 对照 3.6.1，或禁用 `stockBridgeOptimization` 并加 `-Dstockbridge.baseline=true` 检验关闭路径。
- `tools/stockbridge-regression/src/StockBridgeCraftingCompatibility.java` 可在 Java 21 下单独运行。将 CIR、NeoForge 加载器、Log4j、ASM、AE2 和 Stock Bridge 放入类路径，运行 `com.cirserver.createciraddition.compat.StockBridgeCraftingCompatibility`。它读取真实类文件，在内存中逐项模拟接口变化，验证合成优先补丁会跳过不兼容的接口，不改动 JAR。
- `craftBeforePartialRemoteStock` 将 23 个铁锭放入机械动力仓库，在 ME 盘中放 64 个粗铁和 18 个铁锭，给物流桥高于处理样板的优先级。使用 AE2 的异步合成规划，核对样板次数和占用的材料，并确认未发生实际发货或扣料。
  - 请求合成 64 个铁锭时，默认合成 64 个。关闭 `stockBridgePreferCrafting` 或 `stockBridgeOptimization` 后，恢复为调取 23 个、合成 41 个。仅 2 级及以上能查询和切换，切换结果写入配置文件。
  - 请求 16 或 23 个时全部调货。请求 80 个时合成 64 个、调货 16 个。请求 100 个并允许少做时，总数为 87 个。移除处理样板后仍可单独调货。
  - 请求 4 或 8 个铁块时，先使用 ME 已有的 18 个铁锭，余下需求分别为调货 18 个、合成 54 个。
- 在测试环境安装矿石开掘 1.6.8 后，双向用例使用实际的 `createoreexcavation:raw_diamond`，未安装则使用钻石。模拟 ME 每 20 刻向同一物流桥提交一组需求，持续 6 组，轮询在每组到达后 10 刻执行。对照 3.7.0 得到 6 包各 64 个，修复后应为 1 包 384 个。反向用红石请求器从 ME 盘一次下单 384 个也应为 1 包。两个用例均将实际产出的包裹放入锁链末段，验证蛙港收到的地址、物品、数量以及剩余库存。
- 用红石请求器请求 1600 圆石。普通盘在修改前后均发 576、576、448。测试货源模拟时报告全部可用数量，提交时每次最多返回 64。原有逻辑发出 25 包，修复后发出 3 包。允许部分发货时，首个脉冲只有 23 个可发，补货后再触发一次应发 576、576、425。验证地址、库存、打包机缓冲与发货总量。
- 如需追查现场的单组拆包，在服务端 Java 启动参数中加入 `-Dcir.traceStockBridge=true`，按 `[CIR] ME to Create` 查看订单号、未完成数量、包裹可用容量、实际提取量和是否走补取路径。排查后移除此参数。反向查找 `[CIR] Create to ME` 可核对物流桥坐标、待发、请求与发出数量。多次脉冲或多个货源可能产生独立的单组请求。
- 加入合成优先测试后，装有 NeoEcoAE 的启用组和关闭 `stockBridgeOptimization` 的对照组均通过 22 项必需 GameTest。NeoEcoAE 存储测试仅在启用且装有联动模组的测试组运行。静态回归使用相同 Java 21 编译参数下的修改前源码作为比较基准，1,089 项通过。
- 传动轮测试覆盖空路由表、出口角度、地址不匹配、下游满载及恢复、在途不重新选路、到站交接、反转和直链青蛙港收件。工作盆测试会在两次输出之间替换容器，挂载存储测试检查 8、20、40 刻倒计时均可归零。
- 基础 ME 存储元件测试检查空闲与模拟提取不会重复列举，实写、取出、等量换物、清空与换盘均会更新列表。飞控学搭配 Sable 时，地面高度控制器必须保持无物理结构状态。

## Static regression harnesses

`tools/compatibility-regression/src/CompatibilityRegression.java` is a standalone Java 21 static regression harness. It reads class files with ASM and does not launch Minecraft or execute third-party mod classes. Both standalone harnesses live outside Gradle's JUnit source set because they require explicitly supplied mod JARs and are invoked manually; a successful Gradle build does not mean these harnesses were run.

Compile it with the project's runtime dependencies (ASM core/tree/analysis/util included) and compiled main classes on the classpath. Run:

```text
java -cp "<dependencies;main classes;test classes>" CompatibilityRegression <throughput-quest.jar> <ae2.jar> <neoforge-universal.jar> <patched-class-output>
```

Tested inputs for 3.4.8: ThroughputQuest 1.21.1-1.0.0, AE2 19.2.20, NeoForge 21.1.267. Checks cover both server/client accessor sites, unchanged surrounding instructions, idempotence, ASM stack/structure verification, the equivalent public AE2 APIs, missing optional mods, exact Create version gating, and the CIR protocol allowlist. All 2,301 assertions passed.

Historical 3.4.8 runtime checks from CONTRIBUTING.md included the following cases.

- Start a client and dedicated server; inspect mixin and payload registration logs.
- Enter a test world, configure a ThroughputQuest monitor, watch its item count, and confirm its client renderer works.
- With Create 6.0.10, remove a basin while its press is running and confirm there is no empty-stack disconnect.
- Confirm a 3.4.8 server accepts protocol 3.4.7 and 3.4.8 clients and rejects earlier protocols. A 3.4.8 client is not expected to connect to an unmodified 3.4.7 server.
- Check a setup without ThroughputQuest/AE2 and a Create version other than 6.0.10: optional patches must be skipped in the log.

Static checks cannot establish that runtime mixin application or a live connection succeeds. The 3.4.8 local build has not yet completed these runtime checks.

## 3.6.0 release checks

- Ran the packaged 3.6.0 and NeoForge Carpet 1.2.0 JARs with Create 6.0.10, Stock Bridge 0.2.0, AE2 19.2.20, Applied Flux, Applied Generators and Create Diesel Generators on NeoForge 21.1.267. All 144 required GameTests passed, including the shared Carpet suite, depot transfer after a redstone lock, funnel invalidation and bridge routing.
- NeoForge rejected Carpet 1.2.0-rc2 at dependency resolution. The dedicated server requires Carpet 1.2.0 stable or later. CIR protocol 3.5.5 is unchanged.
- Both load banners and versions appeared once. The login test checked a single delayed Create message with a clickable link. These checks do not exercise the graphical mod menu.

## RollingGate startup regression

Four live thread snapshots on 2026-11-20 showed RollingGate 1.1.0+build.66's configuration-loading worker stuck in `GLFW.glfwSetWindowAttrib`, while the render thread waited for that worker through `ModLoader.waitForFuture`. GLFW permits this window call only on the main thread.

`tools/rollinggate-regression/src` is an isolated test harness using fake Minecraft/GLFW endpoints. Compile it separately, then put its output directory first on the classpath, followed by compiled CIR classes and ASM dependencies. Run `RollingGateRegression <rolling-gate.jar>`. Never package these test doubles in the mod JAR.

All 14 assertions passed: the loading worker returns without waiting, no off-thread native call occurs, queued updates preserve handles/values/order, main-thread updates work, other/missing versions skip the patch, and both real target calls match the redirect descriptor. The original 2,301 regression assertions also passed again.

Runtime acceptance: start the previously hanging client, confirm the version-gated patch enables and the loading screen reaches the main menu, then enter a test world and verify ThroughputQuest. Recheck logs for mixin errors. A dedicated server must not load `MixinRollingGateWindow` or its client helper.

## Observed client runtime result (2026-11-20)

The repaired client loaded MixinRollingGateWindow at 20:54:56, registered CIR payload handlers at 20:55:24, started an integrated server at 20:55:52, and applied MixinNetworkComponentNegotiator at 20:55:59. The player entered the world successfully. The user then confirmed that placing/configuring the ThroughputQuest monitor produced correct counts and rendering. Startup, world entry, protocol 3.4.8 local connection and the reported ThroughputQuest reproduction now pass.

Dedicated-server startup, live protocol 3.4.7 client compatibility, and the full optional-mod/version runtime matrix have not been performed. No remote deployment has occurred. GitHub release v3.4.8 was subsequently published at the user's request with these validation limits documented in its release notes.

## 3.5.5 session verification

After running the local packaging harness, run the offline checks with JDK 21.

```powershell
.\tools\session-regression\check.ps1 -JdkHome 'C:\Program Files\Java\jdk-21'
```

The script reads the compile harness classpath from `build/compile-cache/classpath.txt` and the packaged JAR for `mod_version`. Use `-GameJar`, `-ModJar` or `-ClasspathFile` to override paths. Tests live outside the shipped source set and make no network requests.

- SessionRegression injects temporary failures, invalid sessions, delayed results, cancellation and worker saturation. Only a profile returned by the original verifier may succeed.
- LoginMixinCheck applies the packaged server entry with Sponge Mixin and MixinExtras to the actual 1.21.1 login worker. It checks the call counts and verifies the resulting methods with ASM. A separate client run must leave the worker untouched.
- On an isolated dedicated server with Create 6.0.x, NeoForge Carpet 1.2.0-rc1 or later and a matching CIR 3.5.5 client, verify online login, a rejected invalid session, and the original behavior with `authRetryEnabled=false`. These are separate live tests. The isolated transformer does not run the full mod list.

## 3.6.1 spatial anchors and protocol

The local Java 21 build passed 2,314 compatibility assertions, 1,088 Stock Bridge checks and 91 session verification checks. Offline Mixin transformation of AE2 19.2.20 confirmed the hooks on `forceChunk` and `validateTickets`. A simulated world tested the transformed service with mixed tickets and the guard disabled. NeoForge 21.1.267 config correction preserved an explicit opt-out and added the new default to an existing config. The save stall and client login still need in-game verification.

- Test the packaged 3.6.1 JAR with both protocol arguments set to `3.6.1`. Reject `3.5.5` (used by both 3.6.0 and 3.5.5), `3.5.0`, malformed versions and missing versions in either direction. Other namespaces retain their normal equality checks.

- Check the optional mixin gate with neither mod, either mod alone, then both. Only the last combination should apply `MixinSableSpatialAnchor`. An existing config without `sableAnchorGuard` should gain a top-level Boolean set to true. An explicit false should survive config correction.
- On a disposable copy with AE2 19.2.20, Sable 2.0.6 and NeoForge 21.1.267, connect one spatial anchor to nodes in ordinary chunks and in a Sable plot. Compare against the container's chunk bounds in that world. Check that an ordinary request succeeds, a plot request returns false, and releasing a previous ticket still works.
- Restart with a mixture of saved tickets. Only the plot ticking tickets from AE2 should disappear from both the persisted ticket set and the anchor's restored chunks. Check a second restart for repeated removals. Verify that Sable and other controllers retain their tickets.
- On the test copy, run `save-all flush` with the structure loaded and review save completion and server tick times. Repeat from the original snapshot with `sableAnchorGuard = false` and check that both new requests and ticket restoration follow AE2's original behavior. Use an isolated world for this comparison because the original stall can recur.

## 3.5.5 Carpet compatibility and Create diagnostics

- Tested the release JAR on NeoForge 21.1.267 with Create 6.0.10. Carpet 1.2.0-rc1 and 1.2.0-rc2 each passed four diagnostics GameTests. The RC2 run included Sable, Create Aeronautics and Power Loader.
- The dedicated server rejected Carpet 1.2.0beta and a missing Carpet installation. The Maven range also accepts 1.2.0-rc3, 1.2.0-rc10, 1.2.0-rc100 and 1.2.0 stable.
- Run `/profile create 200` while a machine is active, then check the report for timings and coordinates. Use `/profile create chunkloads minecraft:overworld` to inspect overlapping tickets separately.
