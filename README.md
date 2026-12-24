# Create CIR Addition

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-green)](https://www.minecraft.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1%2B-orange)](https://neoforged.net/)
[![Create](https://img.shields.io/badge/Create-6.0.x-blue)](https://modrinth.com/mod/create)
[![License: CC BY-SA 4.0](https://img.shields.io/badge/License-CC%20BY--SA%204.0-lightgrey)](https://creativecommons.org/licenses/by-sa/4.0/)

面向机械动力整合包和服务器，提供**性能优化、兼容修复、管理工具与可配置的模组联动**。

**Performance optimizations, compatibility fixes, administration tools and configurable integrations** for Create-based modpacks and servers.

点击查看**中文**介绍视频：https://www.bilibili.com/video/BV1vHy2zSEVa

Tap to watch introduction video in **English**: https://youtu.be/kJ3f6Zn2YAQ

[Download 3.7.1 / 下载正式版](https://github.com/CIR-Server/Create-CIR-Addition/releases/tag/v3.7.1) · [Changelog / 更新日志](CHANGELOG.md) · [简体中文](#中文) · [English](#english)

> **3.7.1** · 使用 Create 6.0.x，双端安装同一版本的 CIR Addition。专用服务端必装 [NeoForge Carpet](https://github.com/CIR-Server/NeoForge-Carpet/releases) 1.2.0 正式版或更高版本，客户端必装 Sodium 0.8 或更高版本。
>
> Use Create 6.0.x and install the same CIR Addition build on both sides. **Dedicated servers require NeoForge Carpet 1.2.0 stable or later. Clients require Sodium 0.8 or later.**

支持简体中文、繁体中文与英文 / Available in Simplified Chinese, Traditional Chinese and English.

Boss Guard is available in NeoForge Carpet through `/carpet apotheosis bossGuard`. The previous CIR implementation is archived.
Boss Guard 由 NeoForge Carpet 的 `/carpet apotheosis bossGuard` 接管。旧 CIR 实现已归档。

---

# 中文

Create CIR Addition 最初为 CIR 服务器开发，为机械动力整合包提供性能优化、兼容修复、管理工具和可选联动。

> **3.7.1** · 升级前请备份存档，先在副本上测试。建议双端同步升级。网络协议沿用 `3.7.0`。请先核对[前置与安装](#前置与安装)。

专用服务端加载完成后，可在游戏日志中查看 CIR ADDITION 横幅、版本和已启用的配置。升级旧存档时，量子环限制将保持关闭，需重新登记。

[机械动力优化](#机械动力优化) · [机械动力修复](#机械动力修复) · [新增功能](#新增功能) · [模组联动](#模组联动) · [注册指令](#注册指令) · [配置文件](#配置文件) · [前置与安装](#前置与安装)

## 机械动力优化

### 断电机器休眠与客户端显示

以下优化针对 Create 6.0.10。联机时两端都需要安装相同的 CIR 构建，Sodium 只装在客户端。专用服务器仍需要 NeoForge Carpet，客户端可不安装 Carpet。

> **警告：无转速机器休眠是实验性功能，稳定性尚未得到保证。启用前务必备份存档。**
>
> 登录时，2 级及以上管理员和单人存档房主会收到服务端机械动力优化摘要。每行最多两项，名称后显示 `true` 或 `false`。休眠未启动时标黄，已启动时标绿。仅在休眠已启动时显示品红色备份警告。

在服务端或单人存档的 `config/create_cir_addition.toml` 顶层设置 `extremeOptimizer = true` 后重启。默认关闭，没有运行时指令。离合器受红石充能切断传动时，CIR 会核对原有传动网络。连续停稳 1200 刻且没有物品进出，才暂停下游方块实体的更新。客户端收到休眠通知后跟随暂停。方块实体与库存原地保留，离合器和动力源继续工作。

- 支持单一水车、大型水车或创造马达驱动的固定传动件、空水平传送带与磨石。跨区块、贴边、额外动力源、轴承、起重机、活动结构、物理结构和未知传动件都沿用原逻辑。网络最多 256 个节点，所在区块最多 512 个方块实体。
- 玩家进入本区块、方块增删、添加动力源、离合器复位或动力连接变化会唤醒。实际物品进出会重新计时。快速重复信号跳过网络快照。区块重载或机器改建后需要再次观察到有效的断开过程。
- 客户端默认开启 `liteCobble` 和 `liteBoiler`，`hideIdle` 仍默认关闭。各项独立保存在 `config/create_cir_render.properties`，升级时保留已有的设置。切换时刷新 Sodium，跨区块移动只调整受影响的 Flywheel 模型。

| 客户端指令 | 效果 |
|---|---|
| `/cir hideIdle true` | 只隐藏距离超过 3 个区块、已被服务器确认休眠的机器活动部件。开启后每次进入世界有提示。关闭时，帧率连续低于 60 FPS 超过 5 秒，每次连接提示一次。 |
| `/cir liteCobble true` | 轴承上至少 16 个动力钻头时，钻头自转每客户端刻最多更新一次，Flywheel 接管的钻头跳过重复绘制回调。每座机器的旋转范围内每刻保留一批石头或圆石破碎粒子。固定钻头和这类轴承上的钻头会合并附近重复的石质敲击声，以及能与敲击匹配的石头、圆石破碎声。 |
| `/cir liteBoiler true` | 固定蒸汽引擎在视野外可跳过连杆动画，开启光影时保留视野外更新。连杆每客户端刻最多更新一次，保留约四分之一的引擎喷汽与流体储罐下燃烧室粒子。相邻引擎的排气声分两层合并，保留各自的音量分类。 |

后两项只影响客户端，动画可能略显不连贯。每个客户端刻内，附近的同类声音合并后从最近的实际声源播放。钻头敲击声与方块破碎声分别保留原音量。锅炉排气声根据声源数量最多放大到原音量的 3 倍，音量达到 1 时停止放大。使用 `/cir liteCobble false` 或 `/cir liteBoiler false` 可单独恢复原有画面和声音。机器转速、流体、产量和碰撞保持不变。

### 机械运行与库存同步

| 目标 | 优化内容 |
|---|---|
| `SmartBlockEntity` | 每 3 次 `sendData` 调用放行 1 次，保持 Create 原有的 `lazyTick` 周期 |
| `MountedStorageManager` | 发出挂载库存更新包后设置一次同步冷却，倒计时结束后恢复物品与流体同步 |
| `BeltBlockEntity` | 空传送带跳过空物品循环和空乘客列表分配，保留入带、反转和实体运输 |
| `ChainConveyorBlockEntity` | 包裹经过轮上出口时检查下游容量和路线。没有通路时继续绕轮，进入直链后暂停选路，保留沿途青蛙港收件 |
| `BasinBlockEntity` | 使用原有溢出处理频率，单次输出共用同一出口的方块实体查询结果 |
| `FunnelBlockEntity` | 库存版本未变时复用已确认的前导空槽范围，保留筛选、槽位优先级和定量提取 |
| 动力臂与黄铜隧道 | 减少动力臂向漏斗投递时的重复查询，跳过空闲黄铜隧道对传送带的无效查找 |
| `PumpBlockEntity` | 仅当泵两侧都不需要重新计算压力时跳过空回调 |

仅固定在世界中的漏斗共享同一库存的空槽记录。输入、直接改写保险库槽位和重组会让记录失效。没有可靠版本号的容器、已移除的漏斗和动态结构仍由 Create 处理。检查只读当前漏斗和目标库存，不搜索邻近的输入输出设备。

支持的联动版本下，NeoEcoAE 21.3.1 能按变更版本读取 AE2 19.2.20 的基础存储元件。飞控学 0.9.0 搭配 Sable 2.0.6 时，控制器与耦合器复用查询方法，每次刷新仍重新确认所在的物理结构。

### 红石信号终端优化

缓存 `LinkBehaviour.isAlive()` 的查询结果（按游戏 tick 粒度）。

同一刻内多次更新同频率网络时，Create 会重复查询每个红石终端的状态。网络规模越大，重复查询越多。

每次仍检查节点是否已移除或卸载，同刻只复用当前世界里存活节点的查询结果。信号强度始终实时读取。

可用 `/cir redstoneLinkOptimization true|false` 热切换。

### 网络压缩

客户端与服务端之间的 Create 同步包会按大小自动选择 LZ4 或 Zstd 压缩，小包直接放行避免因压缩反而变大。

## 机械动力修复

### 动力冲压机与工作盆空粒子修复

动力冲压机运行时，如果下方工作盆恰好被拆除，同步数据可能包含数量为 0 的物品。客户端用空物品创建粒子时会抛出：

```text
java.lang.IllegalArgumentException: Empty stacks are not allowed
```

玩家看到的通常是“网络协议错误”并掉线。补丁会在创建粒子前过滤空物品。

**此修复仅在 Create `6.0.10` 上启用。** 该补丁最初加入于 3.4.7fix，从 3.4.8 起按 Create 版本启用。

## 新增功能

### 正版登录验证重试

专用服向 Mojang 验证玩家身份时，如果验证服务临时不可用，默认等待半秒再试一次。首次查询、等待和重试合计最多 15 秒。遇到无效会话会直接拒绝登录。服务器不会复用历史身份、缓存验证结果或自动切换离线模式。

该功能只处理登录时的 `hasJoinedServer` 调用。它沿用原版验证服务和参数，不改变客户端登录、其他模组的网络请求或 Authlib 自身的连接和读取超时。若两次请求都失败，玩家仍会看到原版错误提示。

### MSPT 预警

每 30 秒采样一次服务器 MSPT，四档：**40 / 45 / 50 / 70**（颜色：白 → 黄 → 金 → 红）。

**读到超线不会立刻报，要等 3 秒复检一次。**

- 第二次仍在**同一档位或更高** → 根据第二次的读数和档位触发全局播报
- 第二次数值下降 → 保持完全静默

重复确认为避免自动保存或偶然的卡顿误触报警的操作，只有持续性负载才会报出来。

`≥ 70` 时每次确认都会触发广播，直到mspt不再高于该值。

> 前两档仍有每 tick 余量，50 MSPT 刚好占满维持 20 TPS 的预算，这些档位用于告知负载趋势。70MSPT已经可以导致明显可见的卡顿。

### 清扫与垃圾桶

**没有定时扫地。** 触发方式只有两种：

- MSPT ≥ 70（红色档位确认后）自动触发清理
- 管理员执行扫地命令 `/cir cleanup`，或使用MCDR，KubeJS等外部包装方法间接执行该指令

普通清理收集的物品会进入垃圾桶，**有效期 1 小时**。玩家用 `/cir trashBin` 或点击聊天栏的垃圾桶文字提示打开界面取回。

手动执行 `/cir cleanup` 时，这条提示会全服广播，附带可点击的「打开垃圾桶」按钮。

带自定义名称的物品默认受保护（可在配置里关闭）。

#### 常规清扫会跳过哪些东西

为了避免垃圾桶在编码物品时造成客户端被踢下线，下列物品**不会被清理**，留在地面等玩家自行拾取：

| 跳过 | 原因 |
|---|---|
| 所有旗帜 | 图案是静态注册表条目，两端未必一致 |
| 17 种原版潜影盒 | 内部物品表随物品走 |
| **不可堆叠且带附魔的物品** | 避免重载后失效的附魔引用造成编码错误 |

可堆叠的物品（石头、圆木这类）不做上述检查，直接清理。

普通清理还会尝试编码准备放入垃圾桶的物品；编码失败的物品会被销毁并记录日志，因此不能保证所有被清理物品都能找回。

#### 强制清扫 `/cir forceCleanup`

常规清扫指令无法缓解服务器压力时的最终解决办法：

- 全服播报 **20 / 10 / 5 / 3 / 2 / 1** 秒倒计时
- 倒计时结束后**清空所有掉落物**
- 倒计时期间关服或退出单人存档会取消本次清扫

**通过本方法清空的掉落物无法收入垃圾桶**

清空完成后，全服广播「强制清扫执行完毕」（红色加粗）。

### 兑换码系统

面向公益服务器的非商业兑换码功能。所有兑换码对全体玩家开放，**每人每个码限兑一次**，不支持按人发放或一次性码。

- `/cir giftCode` —— 打开兑换界面（无权限要求）
- `/cir manageGiftCode` —— 打开管理界面，权限 4

兑换码可配置物品、经验值和状态效果。管理界面支持新建、作废、删除；作废后视同过期，删除会连同兑换记录一起清掉。

配置保存在 `config/create_cir_addition/gift_codes.json`，首次运行自动生成。兑换记录存在世界存档里。

两个界面打开前都会先弹出免责声明，说明本系统不支持任何商业性质的兑换码。



### 公共基地坐标

首次进入新地图时，世界出生点被自动设为基地。可用 `/cir setHome` 更改（需要管理员权限）。

**全世界只有一个基地**，只在主世界生效，同维度才有豁免。

## 模组联动

### AE2 限制与发电管理

#### 量子环数量与密度限制

需要 AE2，默认关闭。每个存档独立保存启用阶段、剩余时间和量子环坐标。以下管理指令需要 4 级权限，也可将 `/cir quantumRing` 写作 `/cir quantum`。Carpet 的 `cirQuantumScan` 规则只调整两个别名下的 `scan` 权限。

1. 执行 `/cir quantumRing enable` 开始登记。CIR 会持续扫描各维度已加载、已成型的 ME 量子环，此时不会限制新环。请让玩家加载已有的量子环。
2. 使用 `/cir setHome <x> <y> <z>` 手动设置主世界基地，并检查 `config/create_cir_addition.toml` 中的半径和数量上限。默认出生点不能代替手动设置。
3. 执行 `/cir quantumRing initialized` 开始预警。服务器立即向所有在线玩家广播基地坐标、豁免半径和剩余时间，之后每 12,000 游戏刻提醒一次。预警期间仍会登记旧环。移动基地或更改豁免半径会重新开始完整预警并立即通知玩家。
4. 经过 144,000 游戏刻且待处理的扫描全部完成后，正式限制新环。正常 20 TPS 下约为两小时，每十分钟提醒一次。调速会改变实际等待时间，停服期间暂停计时，重启后继续。

用 `/cir quantumRing status` 查看阶段和剩余时间。预警期间执行 `/cir quantumRing cancel` 可取消倒计时并继续登记，再次确认时重新计时。执行 `/cir quantumRing disable` 会停用自动登记和限制，保留已登记的坐标。`/cir quantum scan` 可手动补登记当前维度已加载的环并查看统计。

默认设置在主世界基地半径 256 格内豁免，基地外需同时满足半径 1,024 格内最多 2 座、4,096 格内最多 4 座。其他维度各限 4 座。CIR 在多方块结构成型时核对持久化登记表。超限的新环会被拆除，原地留下黑曜石并出现一道纯视觉闪电。**未在预警结束前加载登记的旧环可能被视为新环。**

#### 空间锚与 Sable 移动结构

同时安装 AE2 和 Sable 时，默认阻止空间锚强加载 Sable 预留的虚拟区块。启动世界时只清理指向该区域的 AE2 空间锚运算票，保留同一空间锚加载的普通区块。不会禁用无线收发器或替代 Sable 对飞行器的加载管理。

在 `config/create_cir_addition.toml` 顶层设置 `sableAnchorGuard = false` 并重启即可关闭。关闭后由 AE2 重新申请所需的票。修复在服务端执行。

#### AE2 发电机调节迁移

从 CIR 3.5.5 起，使用 NeoForge Carpet 的 [/carpet ae2 generators](https://github.com/CIR-Server/NeoForge-Carpet#rules-ae2) 管理水晶谐振发电机和谐振仓。

升级前请备份 `config/create_cir_addition.toml`。如果旧版已保存发电基准，可将对应的快照键复制到 `<世界>/serverconfig/neoforge_carpet-ae2.toml` 的 `[ae2]` 段。去掉键名开头的 `ae2` 并将下一字母改成小写。例如 `ae2VibrationSnapshotValid` 对应 `vibrationSnapshotValid`。如果 Carpet 已有有效的快照，保留它。AE2 的 `config/ae2-common.toml` 仍保存当前发电参数。

### 彩虹物品名称

- **彩虹名称**：需要 Apotheosis 与 KubeJS。可在配置的 `perfectRainbowItems` 列表中指定物品，让名称使用神化的 PERFECT 彩虹颜色；默认列表为空，目标物品不存在或取色失败时保留原名称。

### 其他模组兼容性修复

相关补丁在启动时检查对应模组及版本；缺少依赖或不符合条件时，在解析目标类之前跳过。启动日志会记录检测结果，可选模组不会变成必装前置。

| 修复 | 自动启用条件 | 作用范围 |
|---|---|---|
| ME 吞吐量检测任务（ThroughputQuest）旧访问器异常 | 同时安装 `throughput_quest` 与 `ae2` | 修复服务端检测与客户端渲染；针对 1.0.0 的旧调用验证，只替换明确匹配的访问器调用，新版没有这些调用时不替换 |
| 卷帘门（RollingGate）加载配置时卡死 | **客户端**的 `rolling_gate` 版本严格为 **`1.1.0+build.66`** | 将窗口属性更新交给游戏主线程，避免加载线程调用窗口接口；专用服务器不加载此补丁 |

ThroughputQuest 补丁用 AE2 公开 getter 替换已移除的 AdvancedAE 私有访问器调用，不需要修改第三方 JAR，也不整体替换其他版本的模组逻辑。

#### 库存桥接优化

库存缓存补丁需要 Create: AE2 Stock Bridge（`createstockbridge`）**0.2.0**、Create 和 AE2。每台桥接器独立缓存库存，跳过无变化的重新挂载。预约物品只扣除实际预约数量。

Create 6.0.10 下，空闲物流桥自动跳过空输入槽扫描。未挂单且库存版本、连接和网络均未变化时，复用库存摘要。保留原来的 20 刻检查，普通箱子、其他桥接器和无法提供变更版本的库存照常轮询。

`/cir stockBridgePreferNearby` 查询就近补货状态，追加 `true` 或 `false` 可立即修改并保存。默认关闭。开启后，优先使用请求器所在区块及东南西北四个邻区块内、红石优先级不低于远端 ME 桥的库存链接。斜角不算，不加载区块。保留库存去重、缺货回退、红石请求器的分次和一次发齐模式。

`/cir stockBridgePreferCrafting` 查询合成优先设置。默认开启，查询和修改均需 2 级权限。追加 `true` 或 `false` 即可切换并保存。开启 `create` 和 `stockBridgeOptimization` 后生效。此项不限定 Create、Stock Bridge 或 AE2 的具体版本。启动时检查 AE2 合成逻辑和桥接样板接口，缺少模组或接口不兼容时跳过此项，命令会提示功能不可用。

ME 规划合成时，若机械动力库存不足以满足当前物品的剩余需求，AE2 会先尝试其他合成或处理样板。材料不够时，物流桥仍可补足差额。库存够用或只有物流桥样板时沿用原有顺序。此设置也适用于中间材料，已提交给合成 CPU 的任务保持原计划。

- 使用 **Create 6.0.10** 时，AE2 连续从 Create 仓库请求的相同物品会合并发货。桥接器每 20 刻检查一次。整组物品等到连续 21 刻没有新请求再发，零头仍等 8 刻。装满一包或达到等待上限时，在当次轮询直接尝试发货。普通物品每包最多 9 组。
- 缺货、打包机拥堵时保留未发数量。不同货源、物品组件或包裹容量限制仍可能导致拆包。
- 保留 Create 红石请求器的“允许发送多次”和“必须一次发送全部”。一次发齐的订单可以包含多个包裹。
- 红石请求器从 ME 取货时，部分货源在模拟提取时报告整批可用，实际每次只返回一组。CIR 会继续提取，直到当前包裹装满、请求满足或货源无法再供货。测试中，同一订单的 1600 个圆石由 25 个单组包裹变成 3 包（576、576、448）。普通 ME 存储盘在修复前后均为 3 包。不同订单、货源和脉冲仍可分别发货。

排查拆包时，可临时在服务端 Java 启动参数中加入 `-Dcir.traceStockBridge=true`，在日志中搜索 `[CIR] ME to Create`，核对订单号、包裹剩余容量与实际提取量。详见[测试记录](TESTING.md)。

## 注册指令

管理指令位于 `/cir`，机械动力耗时和区块票据查询位于 `/profile create`。

> **3.4.6 起所有命令改为驼峰命名**，旧名（`forcecleanup`、`trashbin`、`redstonelinkoptimization` 等）不再可用。

| 命令 | 权限 | 说明 |
|---|---|---|
| `/cir setHome <x> <y> <z>` | 4 | 设置主基地（固定落在主世界） |
| `/cir home` | 0 | 查看当前基地坐标（**所有玩家可用**） |
| `/profile create [ticks]` | 2 | 按维度和坐标报告机械动力动力传播、方块实体、动态结构及 Sable 的耗时。默认 100 刻，可设为 20–1200 刻。 |
| `/profile create chunkloads [维度]` | 2 | 按维度查看直接持票的区块数、重叠热点和来源。可识别 Power Loader 列车及 Sable 结构。 |
| `/cir quantumRing enable` | 4 | 开始登记各维度已加载的量子环，需要 AE2 |
| `/cir quantumRing initialized` | 4 | 确认已手动设定基地，启动两小时预警 |
| `/cir quantumRing status` | 4 | 查看当前阶段和预警剩余时间 |
| `/cir quantumRing cancel` | 4 | 取消当前预警，回到登记阶段 |
| `/cir quantumRing disable` | 4 | 停止自动登记和限制，保留坐标，也可关闭旧版迁移提示 |
| `/cir quantum scan` | 4 | 补登记当前维度已加载的量子环，查看统计 |
| `/cir cleanup` | 4 | 立即清理地面掉落物（旗帜、潜影盒、附魔物品会跳过） |
| `/cir forceCleanup` | 4 | 强制清扫：倒计时后清空所有掉落物，不进垃圾桶 |
| `/cir trashBin` | 0 | 打开垃圾桶（**所有玩家可用**） |
| `/cir giftCode` | 0 | 打开兑换码界面（**所有玩家可用**） |
| `/cir manageGiftCode` | 4 | 打开兑换码管理界面 |
| `/cir redstoneLinkOptimization <true\|false>` | 4 | 热切换红石终端优化 |
| `/cir stockBridgePreferNearby [true\|false]` | 4 | 查看或切换物流桥就近补货，默认关闭 |
| `/cir stockBridgePreferCrafting [true\|false]` | 2 | 查看或切换机械动力库存不足时优先合成，默认开启 |
| `/cir hideIdle <true\|false>` | 客户端 | 隐藏远处休眠机器的活动部件 |
| `/cir liteCobble <true\|false>` | 客户端 | 精简刷石机动画和粒子，合并钻头音效，默认开启 |
| `/cir liteBoiler <true\|false>` | 客户端 | 精简锅炉动画和粒子，合并排气音效，默认开启 |

机器运转时执行 `/profile create 200`。在 20 TPS 下，约 10 秒后聊天栏会列出每组总耗时最高的 5 项。优先看每刻毫秒数，偶发卡顿看单次峰值。`/profile create chunkloads minecraft:overworld` 会立即列出主世界的强加载来源与重叠区块。

单个 Sable 结构的 Java tick 按世界坐标显示。Rapier 求解按整维度统计。各组为包含式耗时，同一段工作可能出现在多个分组。安装 Carpet 时，其 `/profile` 根命令权限也适用。

强加载查询默认汇总各维度的直接票据。同一来源以两种运算模式持有同一区块时只计一次。查询覆盖原版 `/forceload`、NeoForge 持久票据和 Sable 的物理保活票据。

## 配置文件

主配置：`config/create_cir_addition.toml`。下面按功能顺序列出常用项目；具体默认值和全部项目以运行后生成的配置为准。

### 模块开关

```toml
network = true    # 网络压缩
create  = true    # Create 优化 mixin 总开关
```

### 正版验证（专用服）

| 配置项 | 默认值 | 作用 |
|---|---|---|
| `authRetryEnabled` | `true` | 关闭后恢复原版单次验证，停用本模组的总时限和重试 |
| `authTimeoutMs` | `15000` | 整次验证时限，可设 5000 至 20000 毫秒 |
| `authRetries` | `1` | 最多额外请求 0 至 2 次，设为 0 时仍保留总时限 |
| `authBackoffMs` | `500` | 首次重试前等待 100 至 2000 毫秒。第二次等待为此值的两倍 |

配置在每次新登录时读取，与网络压缩开关独立。验证任务最多并行 32 个，超出时拒绝本次验证。临时不可用和部分 5xx 错误可以重试。返回空会话、断线、超时或线程中断后不再重试。日志只记录尝试序号、用时、可用的 HTTP 状态和重试决定，不记录验证请求内容。

### 性能

```toml
extremeOptimizer = false  # 断电机器休眠，修改后重启
mountedStorageSyncCooldown = 20
```

### 红石终端

```toml
redstoneLinkOptimization = true    # 支持 /cir 指令热切换
```

### 扫地

```toml
cleanupIgnoreNamed = true     # 保护带自定义名称的物品
cleanupOnHighMspt = true      # MSPT 到红色档（≥ 70）时自动清理
```

### 预警

```toml
msptWarnEnabled = true
```

### 量子环

```toml
quantumLimitNear = 2
quantumRadiusNear = 1024
quantumLimitFar = 4
quantumRadiusFar = 4096
otherDimensionLimit = 4
homeRadius = 256
quantumLimiterEnabled = false    # 仅用于识别旧版配置
```

启用阶段由存档保存，使用 `/cir quantumRing` 管理。

### 彩虹名称

```toml
# 默认空列表，按需填写实际存在的物品 ID
perfectRainbowItems = []
```

彩虹名称需要 Apotheosis 和 KubeJS。修改列表后重启游戏。

### 世界生成与铁路调度

在 `config/create_cir_addition.toml` 顶层配置。无需开启 Carpet 的高速移动刷怪规则。

| 配置 | 默认值 | 作用 |
|---|---|---|
| `prepareChunkSections` | `true` | 确认没有存档数据后，在已有后台线程上准备空区块段。每个维度最多暂存 32 份，主线程拿不到时直接按原版创建。 |
| `fastFlightTracking` | `true` | 对空中移动达到每秒 25 格的玩家，按视距边界变化计算需要增减的区块。保持原版视距、回调顺序和发包逻辑。 |
| `terrainBackpressure` | `false` | 持续生成新区块且服务器超出每刻预算时，暂时减少该维度远处玩家区块请求的并发数。可能延迟远景加载。 |
| `railwayOptimizations` | `true` | 在 Create 6.0.10 上复用站名和地址匹配器，跳过无目标和无法驾驶方向的寻路，减少信号探路时重复移动路径数据的开销。受 `create` 总开关控制。 |

**限流边界**　每 10 刻取样。连续两次每次至少创建 8 个新区块，且平滑 MSPT 达到目标刻时，远处玩家加载队列的并发上限从 4 降为 3。所有玩家连续两次均在高速飞行，或单人所在维度的服务器刻时达到预算的 135% 时，可降至 2。距最近玩家 3 区块内保留原版上限。新区块数不足或负载连续两次低于预算的 85% 时，恢复原版上限。限流由同维度的玩家共享，预生成也会计入新区块数。强加载票据、其他队列和已有区块的模拟逻辑保持原样。检测到 C2ME 或 Moonrise 会跳过世界生成和视距补丁。

**站台选择**　多个包裹指向同一个站台时只提交一次候选。同名的不同站台都保留，仍由 Create 依据当前轨道、占用和信号选路。列车运行与信号检测频率不变。

### AE2 红石 P2P

配置文件 `config/create_cir_addition.toml` 顶层的 `redstoneP2PSampleOnPlacement` 默认开启。放置或调谐出红石 P2P 输入端时，服务端立即采样正面的信号。即使 ME 网络尚未就绪，输入端也会缓存读数。后续更新仍由 AE2 处理。设置为 `false` 可恢复 AE2 默认行为。

### AE2 空间锚与 Sable

```toml
sableAnchorGuard = true
```

### 库存桥接设置

```toml
stockBridgeOptimization = true
stockBridgePreferNearby = false
stockBridgePreferCrafting = true
stockBridgeBatchMaxWaitTicks = 200
```

`create` 和 `stockBridgeOptimization` 需同时启用。关闭任一项后，物流桥恢复正常库存轮询。`stockBridgeBatchMaxWaitTicks` 只控制 AE 向 Create 仓库请求物品时的合并等待。设为 **0** 可恢复该方向的原版发货逻辑，保留库存缓存、按量预扣和反向取货的包裹补取。设为 **1–1200** 时，达到等待上限后将在下一次 20 刻轮询时尝试发货。缺货或打包机拥堵仍会延迟发货。

### 兑换码数据

文件：`config/create_cir_addition/gift_codes.json`。首次使用时生成，兑换记录保存在世界存档中，日常管理可使用游戏内界面。

## 前置与安装

| 依赖 | 必需性 | 版本 |
|---|---|---|
| Minecraft | **必需** | 1.21.1 |
| Java | **必需** | 21 |
| NeoForge | **必需** | 21.1+ |
| Create | **必需** | 6.0.x，推荐 6.0.10 |
| Sodium | **仅客户端必需** | ≥ 0.8，验证版本为 0.8.13 |
| [NeoForge Carpet](https://github.com/CIR-Server/NeoForge-Carpet) | **专用服务端必需**，客户端可选 | 最低 1.2.0 正式版，推荐 1.3.0 |
| AE2 | 可选 | 19+（用于量子环限制等联动） |
| Apotheosis | 可选 | 彩虹名称联动所需 |
| KubeJS | 可选 | 彩虹名称联动所需 |
| ThroughputQuest | 可选 | 仅对下述兼容范围启用修复 |

### 安装步骤

1. 将同一版本的 CIR JAR 放入客户端和服务端的 `mods/` 目录。[发行页面](https://github.com/CIR-Server/Create-CIR-Addition/releases)提供已发布的版本。客户端需安装 Sodium，专用服务端需安装 NeoForge Carpet。
2. 启动一次，生成主配置。
3. 按需调整配置。启动时读取的设置会在下次启动时生效。

AE2、Apotheosis 等均为可选联动。客户端未安装 NeoForge Carpet 也能加入服务器。

## 升级与版本兼容

**3.7.1 沿用 `3.7.0` 网络协议。** 即使关闭网络优化也会检查版本。请同步更新客户端和服务端并重启，3.6.1 及更早版本无法连接。

升级前请备份世界，移除旧版 CIR Addition JAR。首次加载世界时，若同时安装了 AE2 和 Sable，默认会清理指向 Sable 预留区块的空间锚运算票。若需保留这些票，请在首次启动前关闭 `sableAnchorGuard`。

### 量子环登记迁移

旧配置中的 `quantumLimiterEnabled = true` 只用于识别旧版曾启用的限制。升级后限制默认关闭，管理员登录时会看到迁移提示。请依次执行 `/cir quantumRing enable`、`/cir setHome <x> <y> <z>` 和 `/cir quantumRing initialized`，并提醒玩家及时加载各维度的旧环。若要保持关闭，执行 `/cir quantumRing disable` 即可取消迁移提示。

## 更新记录

README 按功能组织，逐版本的改动集中在 [CHANGELOG.md](CHANGELOG.md)；下载见[发行页面](https://github.com/CIR-Server/Create-CIR-Addition/releases)。

## AI 使用披露

该项目由 CIR 服务器成员于 2025 年立项进行，后续因成员变动本项目被搁置，2026 年 11 月通过 DeepSeek v4.1 Flash 1017 模型结合此前开发计划和已完成代码补全，因此部分 JAVA 代码由 AI 生成。

## 许可

本项目采用 **[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)**（署名—相同方式共享 4.0 国际）。

你可以自由地：

- **共享** —— 以任何媒介或格式复制、发行本作品
- **演绎** —— 修改、转换或以本作品为基础进行创作

但必须遵守以下条款：

- **署名** —— 必须给出适当的署名，提供指向本许可协议的链接，并说明是否作了修改。可以以任何合理的方式署名，但不得暗示作者为你或你的使用背书
- **相同方式共享** —— 如果你再混合、转换或以本作品为基础进行创作，必须基于与原作品相同的许可协议分发你的作品

完整法律条款见 [LICENSE](LICENSE)。

---

# English

Originally built for the CIR server, Create CIR Addition provides performance improvements, compatibility fixes, administration tools and optional integrations for Create modpacks.

> **3.7.1** · Back up your world and test on a copy before upgrading. We recommend updating both clients and servers. The network protocol remains `3.7.0`. Check the [installation requirements](#requirements-and-installation) first.

After startup, the dedicated server writes the CIR ADDITION banner, version and enabled settings to the game log. Quantum ring limits stay off on upgraded worlds until you register existing rings and complete the warning period.

[Create optimization](#create-optimization) · [Create fixes](#create-fixes) · [New features](#new-features) · [Mod integrations](#mod-integrations) · [Commands](#commands) · [Configuration](#configuration) · [Requirements and installation](#requirements-and-installation)

## Create optimization

### Disconnected machines and client rendering

These options target Create 6.0.10. Use matching CIR builds on both sides. Sodium is required only on the client. NeoForge Carpet is required on dedicated servers and optional on clients.

> **Warning: Machine sleep is experimental and may be unstable. Back up your world before enabling it.**
>
> Operators with permission level 2 or higher and single-player world owners receive a summary of server-side Create optimizations on login. Each row lists up to two settings with a `true` or `false` value. Machine sleep appears in yellow when disabled and green when enabled. The magenta backup warning appears only when machine sleep is enabled.

Set `extremeOptimizer = true` at the top of `config/create_cir_addition.toml` on the server or in single player and restart. This setting defaults to off and has no command. CIR records the powered network when a redstone signal cuts the clutch. After 1200 consecutive stopped ticks without item transfers, it suspends downstream block entity updates and signals watching clients. The original block entities and inventories remain in place. The drive and clutch keep ticking.

- Supported machines use a single water wheel, large water wheel or creative motor with fixed transmission parts, empty horizontal belts or millstones. Machines at chunk edges, extra sources, bearings, gantries, moving structures, physics plots and unrecognized components keep normal updates. Limits are 256 network members and 512 block entities per chunk.
- A player entering the chunk, block placement or removal, another source, clutch release or a kinetic change wakes the machine. Actual transfers restart the timer. Rapid pulses skip repeated snapshots. After a reload or rebuild, a fresh clutch cut is needed.
- Client options persist independently in `config/create_cir_render.properties`. Both `liteCobble` and `liteBoiler` default to on. Existing settings take precedence. The `hideIdle` option still defaults to off. Changes reload Sodium. Moving between chunks only updates the affected Flywheel instances.

| Client command | Effect |
|---|---|
| `/cir hideIdle true` | Hide moving parts of confirmed sleeping machines beyond three chunks. Shows a notice on join. When off, more than five continuous seconds below 60 FPS trigger one hint per connection. |
| `/cir liteCobble true` | For bearings with at least 16 drills, skip redundant Flywheel callbacks, update drill head rotation at most once per client tick and retain one stone or cobblestone particle burst per rotor per tick. Group nearby stone hits from fixed drills and these rotors, along with matching stone and cobblestone breaks. |
| `/cir liteBoiler true` | Skip off-screen linkage animation on stationary engines when shaders are off. Update linkages once per client tick and keep about one quarter of steam jets and burner particles below tanks. Group nearby exhaust sounds separately for each of the two sound layers. |

The last two options only affect the client. Animation can look less smooth. Each client tick, nearby matching sounds play from the closest actual source. Drill hits and block breaks each keep their original volume. Boiler exhaust scales with the number of sources up to 3× its original volume. The boost stops at volume 1. Use `/cir liteCobble false` or `/cir liteBoiler false` to restore the original visuals and audio independently. Speed, fluids, production and collision behavior stay unchanged.

### Machinery ticks and storage synchronization

| Target | What it does |
|---|---|
| `SmartBlockEntity` | Forward every third `sendData` call and keep Create’s native `lazyTick` interval |
| `MountedStorageManager` | Schedule the cooldown once after a sync so later item and fluid changes still reach clients |
| `BeltBlockEntity` | Skip empty transport loops and empty passenger lists after insertions and reversals |
| `ChainConveyorBlockEntity` | Check downstream capacity at wheel exits. Undeliverable parcels keep circling. Chain spans retain inline frogport delivery without picking a new route |
| `BasinBlockEntity` | Reuse the outlet within each overflow attempt and keep Create’s normal transfer timing |
| `FunnelBlockEntity` | Skip known empty leading slots in versioned inventories while preserving filters, slot order and exact amounts |
| Mechanical arms and brass tunnels | Avoid repeated lookups during arm deliveries to funnels and skip redundant belt lookups for idle brass tunnels |
| `PumpBlockEntity` | Skip empty pressure callbacks when both pump sides are clean |

Only stationary funnels share a hint about empty slots on the same versioned inventory. Inputs, direct vault edits and rebuilds invalidate it. Unversioned inventories, removed funnels and mounted storage use Create’s original logic. Validation never searches for neighbouring machines.

With NeoEcoAE 21.3.1 and AE2 19.2.20, unchanged basic cells can reuse their listings. Flight Control 0.9.0 with Sable 2.0.6 reuses telemetry lookup methods while checking the current physics body on each refresh.

### Redstone link optimization

Caches `LinkBehaviour.isAlive()` results per game tick.

When a network updates several times in one tick, Create repeats the same checks for each link on the frequency. Larger networks amplify that cost.

Removed and unloaded nodes are checked on each call. Only positive results in the same server level and tick are cached. The transmitted signal is always read live.

Toggle at runtime with `/cir redstoneLinkOptimization true|false`.

### Network compression

Create sync packets between client and server pick LZ4 or Zstd by size. Small packets pass through untouched, so compression cannot make them larger.

## Create fixes

### Empty mechanical-press / basin particles

If the basin beneath a running press is removed at the wrong moment, its sync data can contain an item with count 0. Building particles from that empty stack throws:

```text
java.lang.IllegalArgumentException: Empty stacks are not allowed
```

Players typically see a "network protocol error" disconnect. The patch filters empty stacks before creating particles.

**Enabled only on Create `6.0.10`.** This patch first appeared in 3.4.7fix. CIR has checked the Create version before applying it since 3.4.8.

## New features

### Online login verification

When the session service is temporarily unavailable, dedicated servers wait half a second and retry once by default. The first request, delay and retry share a 15-second deadline. Invalid sessions are rejected immediately. No cached profile, previous login or offline identity can grant access.

Only the server login call to `hasJoinedServer` is wrapped. The original service and arguments, client login flow, Authlib socket timeouts and other mods' network calls are unchanged. If verification still fails, Minecraft handles the error as usual.

### MSPT warnings

Samples server MSPT every 30 seconds, four tiers: **40 / 45 / 50 / 70** (white → yellow → gold → red).

**A reading above the line does not broadcast immediately** — it waits 3 seconds and samples again:

- Second reading still in the **same tier or higher** → broadcast using the second reading's value and tier
- Second reading fell back → complete silence

The repeat sample exists so that an autosave or an incidental hitch does not trip the alarm; only sustained load gets reported.

At `≥ 70` every confirmed reading broadcasts until MSPT drops back below it.

> The first two tiers still leave headroom within the tick budget; 50 MSPT uses the full budget for 20 TPS. These tiers surface the load trend. At 70 MSPT stutter is already plainly visible.

### Item cleanup and trash bin

**No timer-based cleanup.** Two triggers only:

- Automatic, once MSPT reaches the red tier (≥ 70) and is confirmed
- Manual, via `/cir cleanup`, or invoked indirectly through external wrappers such as MCDR or KubeJS

Items collected by regular cleanup go into a trash bin valid for **1 hour**. Players reclaim them with `/cir trashBin`, or by clicking the trash-bin link in chat.

When `/cir cleanup` is run manually, this message is broadcast to the whole server with a clickable trash bin button.

Items carrying a custom name are protected by default (configurable).

#### What the regular cleanup skips

To avoid the trash bin getting a client kicked while encoding items, the following are **not cleaned up at all** — they stay on the ground for players to pick up themselves:

| Skipped | Reason |
|---|---|
| All banners | Patterns are static registry entries that may differ between client and server |
| The 17 vanilla shulker boxes | Their contents travel with the item |
| **Non-stackable enchanted items** | Avoid encoding errors from stale enchantment references after a reload |

Stackable items (stone, logs and the like) skip all these checks and are cleared directly.

Regular cleanup also checks whether collected items can be encoded for the trash bin. An item that fails this check is destroyed and logged, so recovery is not guaranteed for every removed item.

#### Force cleanup `/cir forceCleanup`

The final recourse when the regular cleanup command can no longer relieve server load:

- Broadcasts a countdown at **20 / 10 / 5 / 3 / 2 / 1** seconds
- When it reaches zero, **every dropped item is cleared**
- Stopping the server or leaving a single-player world cancels a pending countdown

**Dropped items cleared this way cannot be retrieved from the trash bin.**

Once the clear is done, "Force cleanup complete." is broadcast to the whole server in bold red.

### Gift code system

A non-commercial gift code feature for community servers. Every code is open to all players and **can be redeemed once per player**; per-player or single-use codes are not supported.

- `/cir giftCode` — open the redeem screen (no permission needed)
- `/cir manageGiftCode` — open the management screen (permission 4)

A code can grant items, experience and status effects. The management screen supports creating, disabling and deleting codes; a disabled code counts as expired, and deleting removes its redemption records too.

Codes live in `config/create_cir_addition/gift_codes.json`, generated on first launch. Redemption records are stored in the world save.

Both screens show a disclaimer first, stating that this system does not support gift codes of any commercial nature.



### Shared base coordinates

On first world load the spawn point becomes the base. Change it with `/cir setHome` (admin permission required).

**There is exactly one base in the world.** It lives in the Overworld, and only rings in the same dimension benefit from the exemption.

## Mod integrations

### AE2 limits and generator management

#### Quantum ring limits

Requires AE2 and defaults to off. Each world saves its activation phase, remaining time and ring positions. These commands require permission level 4. Both `/cir quantumRing` and `/cir quantum` accept the same subcommands. Carpet’s `cirQuantumScan` rule changes permissions only for `scan` under either alias.

1. Run `/cir quantumRing enable` to start registration. CIR keeps scanning all dimensions for loaded, formed ME rings. Limits remain off. Ask players to load their existing rings.
2. Set the Overworld base with `/cir setHome <x> <y> <z>` and check the radii and limits in `config/create_cir_addition.toml`. The default spawn point does not count as an explicit base.
3. Run `/cir quantumRing initialized` to start the warning period. The server broadcasts the base coordinates, exemption radius and remaining time immediately, then every 12,000 game ticks. Registration continues. Moving the base or changing its exemption radius restarts the full warning period and sends a new notice.
4. Limits take effect after 144,000 game ticks and completion of pending scans. At 20 TPS this gives players two hours with a reminder every ten minutes. Tick rate changes affect real time. The countdown pauses during downtime and resumes after restart.

Use `/cir quantumRing status` to check the phase and remaining time. During the warning period, `/cir quantumRing cancel` returns to registration. Confirming again starts a full countdown. Use `/cir quantumRing disable` to stop automatic registration and enforcement while keeping registered positions. Run `/cir quantum scan` to register loaded rings in the current dimension manually and view the counts.

By default, rings within 256 blocks of the Overworld base are exempt. Elsewhere in the Overworld both caps apply, with up to two rings within 1,024 blocks and four within 4,096 blocks. Other dimensions each allow four rings. CIR checks the saved registry when a ring forms. Newly formed rings over the limit are dismantled, leaving obsidian and a visual lightning effect. **Old rings that remain unloaded through registration and the warning period may be counted as new.**

#### Spatial anchors and Sable structures

With AE2 and Sable installed, spatial anchors skip Sable's reserved plot chunks by default. World startup removes stale AE2 anchor ticking tickets for those chunks. Other targets of the same anchor remain intact. Wireless transceivers and Sable's own structure loading are unchanged.

Set `sableAnchorGuard = false` at the top level of `config/create_cir_addition.toml` and restart to disable the guard. AE2 can request tickets again. The guard runs on the server.

#### AE2 generator controls

Starting with CIR 3.5.5, use [/carpet ae2 generators](https://github.com/CIR-Server/NeoForge-Carpet#rules-ae2) in NeoForge Carpet to manage the Crystal Resonance Generator and Vibration Chamber.

Before upgrading, back up `config/create_cir_addition.toml`. If you have a saved baseline, copy its snapshot keys to the `[ae2]` section of `<world>/serverconfig/neoforge_carpet-ae2.toml`. Drop the `ae2` prefix and lowercase the next letter. For example, `ae2VibrationSnapshotValid` becomes `vibrationSnapshotValid`. Keep any valid snapshots that Carpet already has. AE2 stores the current output settings in `config/ae2-common.toml`.

### Rainbow item names

- **Rainbow names**: requires Apotheosis and KubeJS. Add item IDs to `perfectRainbowItems` to use Apotheosis' PERFECT rainbow color for their display names. The list is empty by default; missing items or unavailable colors retain the original name.

### Other compatibility fixes

At startup, each patch checks its required mods and versions. Missing dependencies or unmatched conditions skip the patch before target classes are resolved. Startup logs report the result; optional integrations remain optional.

| Fix | Activation condition | Scope |
|---|---|---|
| ThroughputQuest legacy accessor failure | Both `throughput_quest` and `ae2` are installed | Repairs server detection and client rendering; validated against 1.0.0's legacy calls. Only exact accessor-call matches are rewritten; newer versions without those calls are untouched |
| RollingGate configuration-loading hang | A **client** has `rolling_gate` version **exactly `1.1.0+build.66`** | Dispatches window attribute updates to the game thread instead of calling window APIs from the loading worker; dedicated servers do not load the patch |

The ThroughputQuest patch replaces calls to AdvancedAE's removed private accessor with AE2 public getters. No third-party JAR changes are needed, and it does not replace the complete behavior of other versions.

#### Stock Bridge optimization

Stock caching requires Create: AE2 Stock Bridge (`createstockbridge`) **0.2.0**, Create and AE2. CIR caches stock per bridge, skips redundant storage remounts and subtracts only the reserved quantity from available stock.

On Create 6.0.10, idle bridges skip empty input scans and reuse stock summaries when the grid, links and inventory revisions are unchanged and no orders are pending. The 20-tick check stays active. Unversioned inventories and other bridges still use normal polling.

Use `/cir stockBridgePreferNearby` to check the setting. Append `true` or `false` to change and save it. The default is off. When enabled, Create stock links in the requester’s chunk or its four side neighbours take precedence over a distant ME bridge of equal or lower redstone priority. Diagonal chunks do not qualify. This never loads chunks and retains deduplication, fallback and both redstone request modes.

Use `/cir stockBridgePreferCrafting` to check crafting preference. It defaults to on. Append `true` or `false` to change and save it. Both operations require permission level 2. Enable both `create` and `stockBridgeOptimization` for this setting to take effect. This option has no exact version requirement for Create, Stock Bridge or AE2. CIR checks the AE2 planner and bridge pattern interfaces at startup. If a mod is missing or the interfaces are incompatible, CIR skips the patch and the command reports it as unavailable.

When Create stock falls short of the remaining demand for an item, AE2 tries other crafting or processing patterns first. The bridge can still supply a shortfall if ingredients run out. Existing priorities apply when Create has enough stock or the bridge is the only option. This also covers intermediate ingredients. Jobs already submitted to a crafting CPU keep their original plans.

- On **Create 6.0.10**, CIR groups consecutive AE2 requests for identical items from Create storage. Each bridge checks its queue every 20 ticks. Whole stacks wait for 21 quiet ticks so that successive bursts a poll apart can share a package. Partial stacks wait for eight quiet ticks. A full package or the configured timeout takes precedence. A single package can carry up to nine ordinary stacks.
- Shortages and congestion leave unsent quantities in the bridge queue. Separate sources, item components and package limits can still split a shipment.
- Create redstone requesters keep both native modes. An order that requires all items can still span multiple packages in one pulse.
- Some ME sources report bulk availability during simulation but return only one stack per extraction. The bridge keeps filling the current package until it is full, the order is complete or the source stops supplying items. In the regression test, one order for 1,600 cobblestone went from 25 single-stack packages to three (576, 576 and 448). Standard ME disks produced three packages in both builds. Separate orders, sources and pulses can still ship separately.

To investigate split shipments, temporarily add `-Dcir.traceStockBridge=true` to the server JVM arguments. Search the log for `[CIR] ME to Create` and compare order IDs, remaining capacity and actual withdrawals. See the [test notes](TESTING.md).

## Commands

Use `/cir` for administration and `/profile create` for Create diagnostics.

> **Since 3.4.6 all commands use camelCase.** The old names (`forcecleanup`, `trashbin`, `redstonelinkoptimization`, etc.) no longer work.

| Command | Permission | Description |
|---|---|---|
| `/cir setHome <x> <y> <z>` | 4 | Set the main base (always lands in the Overworld) |
| `/cir home` | 0 | Show current base coordinates |
| `/profile create [ticks]` | 2 | Profile kinetic propagation, Create block entities and contraptions, and Sable by dimension and location. Defaults to 100 ticks and accepts 20–1200. |
| `/profile create chunkloads [dimension]` | 2 | Report distinct directly ticketed chunks, overlaps, and owners across dimensions. Identifies Power Loader trains and Sable structures when available. |
| `/cir quantumRing enable` | 4 | Begin registering loaded rings across dimensions. Requires AE2 |
| `/cir quantumRing initialized` | 4 | Start the two-hour warning period after setting a base |
| `/cir quantumRing status` | 4 | Show the current phase and remaining warning time |
| `/cir quantumRing cancel` | 4 | Cancel a running countdown and return to registration |
| `/cir quantumRing disable` | 4 | Stop automatic registration and limits, keep saved positions or dismiss the migration notice |
| `/cir quantum scan` | 4 | Register loaded rings in this dimension and show counts |
| `/cir cleanup` | 4 | Sweep dropped items immediately (banners, shulker boxes and enchanted items are skipped) |
| `/cir forceCleanup` | 4 | Force sweep: countdown, then clear every dropped item without binning it |
| `/cir trashBin` | 0 | Open the trash bin (**available to everyone**) |
| `/cir giftCode` | 0 | Open the gift code redemption screen |
| `/cir manageGiftCode` | 4 | Open the gift code management screen |
| `/cir redstoneLinkOptimization <true\|false>` | 4 | Toggle the redstone link cache at runtime |
| `/cir stockBridgePreferNearby [true\|false]` | 4 | Query or change local stock preference for Stock Bridge. Off by default |
| `/cir stockBridgePreferCrafting [true\|false]` | 2 | Prefer crafting when Create stock is insufficient. On by default |
| `/cir hideIdle <true\|false>` | Client | Hide the moving parts of distant sleeping machines |
| `/cir liteCobble <true\|false>` | Client | Reduce drill visuals and group drill sounds (on by default) |
| `/cir liteBoiler <true\|false>` | Client | Reduce boiler visuals and group exhaust sounds (on by default) |

Run `/profile create 200` while the machines are active. At 20 TPS the top five sites by total time in each group appear in chat after about 10 seconds. Check milliseconds per tick for sustained load and peak time for spikes. `/profile create chunkloads minecraft:overworld` immediately lists forced chunks and overlaps in the Overworld.

Sable structure rows show Java tick time at world coordinates. Rapier solver time is reported per dimension. Timings are inclusive and can overlap across groups. With Carpet installed, its `/profile` root permission also applies.

The chunk report reads direct tickets across dimensions by default. Each owner counts once per chunk even when it has both ticking and non-ticking tickets. Sources include vanilla `/forceload`, NeoForge persistent tickets and Sable physics tickets.

## Configuration

Main file: `config/create_cir_addition.toml`. Common settings are listed below in feature order; the generated config contains the full set and defaults.

### Module switches

```toml
network = true    # network compression
create  = true    # master switch for the Create optimization mixins
```

### Session verification (dedicated servers)

| Setting | Default | Behavior |
|---|---|---|
| `authRetryEnabled` | `true` | Set to false for one unmodified vanilla call without the CIR deadline or retries |
| `authTimeoutMs` | `15000` | Overall deadline in milliseconds, from 5000 to 20000 |
| `authRetries` | `1` | 0 to 2 additional attempts. A value of 0 keeps the deadline |
| `authBackoffMs` | `500` | First delay in milliseconds, from 100 to 2000. The second delay is twice this value |

Each login reads the settings independently of packet compression. Up to 32 verification jobs may run concurrently. Further requests fail closed. Temporary unavailability and selected 5xx responses may trigger retries. No retries follow a missing session, disconnect, deadline or interruption. CIR logs the attempt number, elapsed time, HTTP status when available and retry decision without request data.

### Performance

```toml
extremeOptimizer = false  # Allow disconnected machines to sleep after a restart
mountedStorageSyncCooldown = 20
```

### Redstone links

```toml
redstoneLinkOptimization = true    # the /cir command can toggle this at runtime
```

### Item cleanup

```toml
cleanupIgnoreNamed = true     # protect items with a custom name
cleanupOnHighMspt = true      # auto-clean once MSPT hits the red tier (≥ 70)
```

### Warnings

```toml
msptWarnEnabled = true
```

### Quantum rings

```toml
quantumLimitNear = 2
quantumRadiusNear = 1024
quantumLimitFar = 4
quantumRadiusFar = 4096
otherDimensionLimit = 4
homeRadius = 256
quantumLimiterEnabled = false    # Legacy migration marker only
```

Use `/cir quantumRing` to manage the activation phase saved in each world.

### Rainbow names

```toml
# Empty by default; add existing item IDs as needed
perfectRainbowItems = []
```

Rainbow names require Apotheosis and KubeJS. Restart after changing the item list.

### Terrain generation and train routing

Set these top-level options in `config/create_cir_addition.toml`. Carpet's high-speed spawning rule is independent.

| Setting | Default | Effect |
|---|---|---|
| `prepareChunkSections` | `true` | On a storage miss, prepare blank sections on the existing worker. Each dimension holds at most 32 sets. The server thread falls back to vanilla immediately if none are ready. |
| `fastFlightTracking` | `true` | For airborne movement at 25 blocks per second or faster, process the changed edges of the tracking view. Preserves distance, callback order and packet handling. |
| `terrainBackpressure` | `false` | Under sustained tick overload during terrain generation, temporarily reduce concurrent distant player tickets in that dimension. Distant terrain may load later. |
| `railwayOptimizations` | `true` | Reuse schedule and departure matchers, skip empty or undrivable searches, and avoid shifting the route at every signal scout junction. Requires Create 6.0.10 and the `create` module. |

The optional limit drops from four to three after two consecutive 10-tick windows with at least eight new chunks each and smoothed tick time at or above the target budget. It can drop to two when everyone in the dimension is flying fast for both samples or a lone player's server reaches 135% of budget. The nearest three chunks retain the normal limit. Fewer than eight new chunks or two samples below 85% restore normal admission. Players share the limit per dimension. Pregeneration can contribute to the count. Forced tickets and other queues are unaffected. CIR skips these terrain and tracking patches with C2ME or Moonrise.

Several parcels for one platform produce one candidate. Distinct platforms with identical names remain eligible. Create still evaluates current occupancy and signals for each route. Train and signal tick rates stay unchanged.

### AE2 redstone P2P

`redstoneP2PSampleOnPlacement` defaults to `true` at the top level of `config/create_cir_addition.toml`. The server samples existing power on the input face immediately after placement or attunement, even before the ME network is ready. AE2 handles subsequent updates. Set it to `false` to restore AE2's default behavior.

### AE2 spatial anchors and Sable

```toml
sableAnchorGuard = true
```

### Stock Bridge settings

```toml
stockBridgeOptimization = true
stockBridgePreferNearby = false
stockBridgePreferCrafting = true
stockBridgeBatchMaxWaitTicks = 200
```

Enable both `create` and `stockBridgeOptimization`. Disabling either option restores normal inventory polling. The `stockBridgeBatchMaxWaitTicks` setting only affects AE requests from Create storage. Set it to **0** for native dispatch in that direction. Stock caching, partial reservation accounting and package filling from ME storage remain active. Values **1–1200** set the age at which the next 20-tick poll tries to dispatch a partial load. A busy packager or missing stock can delay fulfillment further.

### Gift code data

File: `config/create_cir_addition/gift_codes.json`. Generated on first use; redemption records live in the world save. Use the in-game management screen for routine administration.

## Requirements and installation

| Dependency | Required | Version |
|---|---|---|
| Minecraft | **Yes** | 1.21.1 |
| Java | **Yes** | 21 |
| NeoForge | **Yes** | 21.1+ |
| Create | **Yes** | 6.0.x, recommended 6.0.10 |
| Sodium | **Required on clients only** | ≥ 0.8, tested with 0.8.13 |
| [NeoForge Carpet](https://github.com/CIR-Server/NeoForge-Carpet) | **Required on dedicated servers**, optional on clients | Minimum 1.2.0 stable, recommended 1.3.0 |
| AE2 | Optional | 19+ (for quantum ring limits and other integrations) |
| Apotheosis | Optional | Required for rainbow item names |
| KubeJS | Optional | Required for rainbow item names |
| ThroughputQuest | Optional | Patches apply only within the compatibility scope above |

### Installation steps

1. Place the same CIR JAR in `mods/` on both sides. Published builds are available on [Releases](https://github.com/CIR-Server/Create-CIR-Addition/releases). Install Sodium on clients and NeoForge Carpet on dedicated servers.
2. Launch once to generate the main config.
3. Adjust the settings. Startup settings take effect on the next restart.

AE2, Apotheosis and other integrations are optional. Clients can connect without NeoForge Carpet.

## Upgrading and version compatibility

**3.7.1 still uses protocol `3.7.0`.** CIR checks the protocol even with network optimization disabled. Update both clients and servers and restart them together. Versions 3.6.1 and earlier cannot connect.

Back up the world and remove the previous CIR Addition JAR before upgrading. With AE2 and Sable installed, the first world load removes spatial anchor ticking tickets targeting Sable's reserved plots by default. To keep those tickets, set `sableAnchorGuard = false` before starting the world.

### Quantum ring registry migration

An old `quantumLimiterEnabled = true` setting only identifies worlds that used the previous limiter. Enforcement stays off after upgrading. Administrators receive a migration notice when they join. Run `/cir quantumRing enable`, `/cir setHome <x> <y> <z>` and `/cir quantumRing initialized` in order. Ask players to load existing rings in every dimension before warnings end. To keep limits off and dismiss the notice, run `/cir quantumRing disable`.

## Changelog

This README is organized by feature. Per-version changes live in [CHANGELOG.md](CHANGELOG.md), with downloads on [Releases](https://github.com/CIR-Server/Create-CIR-Addition/releases).

## AI Usage Disclosure

This project was started by CIR server members in 2025 and later shelved due to membership changes. In November 2026, the previously planned design and the existing code were completed with the DeepSeek v4.1 Flash 1017 model, so part of the Java code is AI-generated.

## License

This project is licensed under **[CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)** (Attribution-ShareAlike 4.0 International).

You are free to:

- **Share** — copy and redistribute the material in any medium or format
- **Adapt** — remix, transform, and build upon the material

Under the following terms:

- **Attribution** — you must give appropriate credit, link to the license, and indicate whether changes were made. You may do so in any reasonable manner, but not in any way that suggests the licensor endorses you or your use
- **ShareAlike** — if you remix, transform, or build upon the material, you must distribute your contributions under the same license as the original

Full legal text in [LICENSE](LICENSE).
