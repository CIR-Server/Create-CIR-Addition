# Stock Bridge 0.2.0 与 CIR 3.5.5

## 适用条件

需要 AE2、Stock Bridge **0.2.0** 和 Create。新的合并发货仅在 Create **6.0.10** 启用。保留 CIR 已有的库存缓存与重新挂载优化。客户端和服务端使用 CIR 通道 `3.5.5`，专用服要求 NeoForge Carpet 1.2.0-rc1 或更高版本。

在 `config/create_cir_addition.toml` 中保持 `create` 和 `stockBridgeOptimization` 开启。将 `stockBridgeBatchMaxWaitTicks` 改为 0 可单独关闭合并发货；设置为 1–1200 可调节等待上限，默认 200。若需完全恢复上游桥接行为，关闭 `stockBridgeOptimization`。不要同时安装保留 0.2.0 版本号的上游试验补丁，修改后的目标方法可能无法匹配本版 Mixin。

## 原因与处理

[上游 #29](https://github.com/tom5454/Create-Stock-Bridge/issues/29#issuecomment-4454087420) 记录了 AE2 请求产生小包的问题。[桥接器源码](https://github.com/tom5454/Create-Stock-Bridge/blob/d09c6fa9d7d11cd5a39d15e159116dd1866b0a99/NeoForge/src/platform-shared/java/com/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity.java#L222-L241) 每 20 刻发走当前累计的请求。合成 CPU 逐步交付任务，轮询时可能只积累了很少物品。

- 同一桥接器按完整 AE 物品键合并连续请求。不同组件、不同桥接器各自计数。保留上游持久化队列，计时信息仅在内存中保存。读取旧队列后可在下次轮询尝试发货。
- 每 20 刻沿用现有轮询，一种物品每轮最多尝试一批。达到单包容量、连续 8 刻无新增或达到等待上限时发送。轮询对齐最多额外等待 19 刻。低频和零散请求仍可能产生小包。普通物品按 9 格计算，不能装进容器的物品另受单格限制。
- 使用本轮库存摘要，省去每个物品重复查询总库存。保留 Create 原生的货源选择和拥堵判断。只扣除打包机从请求中实际取走的数量，缺货部分保持待发。这里记录的是装包数量，无法证明包裹已运抵。
- 同一物品只预扣预约数量，避免剩余库存整项消失。模拟提取不扣库存。
- 反向的 Create 红石请求器仍走原版 REDSTONE 流程。允许分次时，下一次脉冲才会再次请求。要求一次发齐时，库存不足不发货，库存足够后一次脉冲可产生多个物理包裹。多货源或包裹上限仍可能导致拆分。

## 对照验证

Minecraft 1.21.1、NeoForge 21.1.267、Create 6.0.10、AE2 19.2.20、Stock Bridge 0.2.0。分别运行未改动的上游、CIR 开启、CIR 关闭优化和上游独立补丁四组，每组 9 项 GameTest。原版及关闭组按原始行为断言，用于复现问题。测试代码见 [StockBridgeGameTests.java](../tools/stockbridge-regression/gameTest/StockBridgeGameTests.java)。

| 场景 | 原版对照 | 开启修复 |
| --- | --- | --- |
| 每 5 刻提交 16 个，总计 576 | 本轮 10 包 | 1 包，共 576 |
| 每 4 刻提交 16 个，总计 640 | 本轮 9 包 | 2 包，576 + 64 |
| 64 个库存，实际预约 5 个 | 余量显示为 0 | 余量 59 |
| 请求 64 个，只有 23 个 | 发 23，余量请求丢失 | 发 23，补货后发 41 |
| 持续小额请求 | 持续发小包 | 达到等待上限后发货，最终无积压 |
| 打包机拥堵与存档读回 | 请求保留 | 请求保留，解除后发货一次 |
| 允许分次，分别提供 23 和 41 个 | 两个脉冲分别发 23 和 41 | 相同 |
| 一次发齐 64，先提供 23 个 | 首次不发，补齐后一次发 64 | 相同 |
| 一次发齐 640，先提供 23 个 | 首次不发，补齐后一个脉冲发 576 + 64 | 相同 |

AE2 请求侧通过 `pushPattern` 模拟合成 CPU 的交付速度，使用实际仓库、物流连接器和打包机。红石侧使用实际 ME 驱动器和请求器，直接调用 `triggerRequest()`。Stock Bridge 测试使用 Carpet 1.2.0-rc1，现已满足正式包的最低依赖。尚未在完整整合包中从终端发起长合成链，也没有测量大型网络的 TPS 增益。

## 其他上游反馈

[#18](https://github.com/tom5454/Create-Stock-Bridge/issues/18) 讨论了反向多包请求。另有 [#35 库管员所有者限制](https://github.com/tom5454/Create-Stock-Bridge/issues/35)、[#36 单向工作](https://github.com/tom5454/Create-Stock-Bridge/issues/36)、[#37 缺货误报](https://github.com/tom5454/Create-Stock-Bridge/issues/37)、[#39 合成配方回退](https://github.com/tom5454/Create-Stock-Bridge/issues/39)。本次未独立复现这些问题，未修改所有权和配方选择逻辑。

## Stock Bridge 0.2.0 with CIR 3.5.5

The new dispatch path targets Create 6.0.10. Every 20 ticks the bridge checks each item and its components. It tries a shipment when a package fills, after eight quiet ticks or at the configured age limit. Ordinary items can fill nine stacks per package. Separate inventories may still split the shipment. In the test with 576 items arriving at 16 items per five ticks, the original bridge sent ten packages and the patched bridge sent one. The requester still honors both native redstone modes.

Set `stockBridgeBatchMaxWaitTicks` to 0 to restore native dispatch, or disable `stockBridgeOptimization` to turn off the bridge patches. Use the original Stock Bridge 0.2.0 jar with CIR. Do not combine the separate upstream development patch with CIR under the same 0.2.0 version number.
