# Create CIR Addition 3.5.0fix 库存桥接优化

日期：2026-11-24。

## 产物与协议

- JAR：`create_cir_addition-3.5.0fix.jar`，225,734 字节，103 个 class。
- SHA-256：`e58ab77b7066ff75fc79591a403a920ee091e28d657cbe9cd64a612d511977b8`。
- 展示版本及 Gradle mod_version：**3.5.0fix**；`NETWORK_VERSION`：**3.5.0**。
- 新版服务器接纳现有 3.5.0 客户端；不放行 3.4.x、未知协议或把展示版本 3.5.0fix 当作协议的客户端。
- 此修复没有新增包、注册项或同步格式；网络目录的全部 class 与已发布 3.5.0 逐字节一致。
- 修复本身不要求客户端升级。整个 CIR Addition 的既有客户端网络需求仍在，不能宣称玩家可以卸载整个 CIR Addition 后连接。

## 源码证据与真实热点

已阅读 GitHub 上游并与本机 Stock Bridge 1.21.1-0.2.0 的实际字节码核对：

- [AbstractAEStockBridgeBlockEntity](https://github.com/tom5454/Create-Stock-Bridge/blob/main/NeoForge/src/platform-shared/java/com/tom/stockbridge/ae/AbstractAEStockBridgeBlockEntity.java)：服务端 `tick()` 每 20 tick 获取一次 Create 摘要并无条件 remountStorage；BridgeStorage.getAvailableStacks 每次遍历摘要并调用 AERemoteItemKey.of。
- [AERemoteItemKey](https://github.com/tom5454/Create-Stock-Bridge/blob/main/NeoForge/src/platform-shared/java/com/tom/stockbridge/ae/AERemoteItemKey.java)：of 复制 ItemStack 并创建新键。
- [BridgeBehaviour](https://github.com/tom5454/Create-Stock-Bridge/blob/main/NeoForge/src/platform-shared/java/com/tom/stockbridge/block/entity/BridgeBehaviour.java)：getItems 创建独立汇总摘要。
- 本地 AE2 19.2.20 的 StorageService.onServerEndTick 在存在库存观察者时更新缓存，从而可在每 tick 进入桥接器库存枚举。不能笼统表述为 AE2 在所有网络／所有条件下都无条件全量更新。

## 补丁内容

1. `compat/StockBridgeSnapshots.java` 保存每个桥接器的不可变库存快照，独立记录最后轮询公布状态；数量、键及组件变化以完整 Map 相等性比较，不使用有碰撞风险的单独哈希摘要。
2. `MixinStockBridgeBlockEntity` 仅重定向 tick 内的 remountStorage 调用。每次上游轮询仍重新读取摘要；内容未变则不再重挂载存储／重发制作图样请求。
3. `MixinStockBridgeStorage` 复用当前快照中的 AERemoteItemKey，将数量加入调用方自己的 KeyCounter，不把可变库存计数器直接共享给 AE2。
4. 在原生真实 extract 的 `InventorySummary.erase(ItemStack):boolean` 之后立即失效缓存。模拟 extract 不经过 erase，未改模拟行为；insert、请求队列及包裹投递逻辑保留原代码。
5. getAvailableStacks 在摘要引用改变时也会重建。失效后的读取不会覆盖最后公布状态，因此不会把下一次需要 remount 的变化吞掉。
6. 优先级修改、节点离线／重连的原 remountStorage 调用不被拦截。没有改 AE2 全局 StorageService 或 Create 全局物品汇总行为。

## 门控与开关

加载阶段：只有 `createstockbridge` 的版本严格为 **0.2.0**，且 Create 与 AE2 都存在，才应用两项 Mixin。未来未知版本跳过并写日志。

运行阶段：仅逻辑服务端世界启用，客户端世界走上游原逻辑。装在物理客户端时，单人游戏的内置服务端同样可以使用优化。

配置：`config/create_cir_addition.toml`，`stockBridgeOptimization = true`；同时受既有 `create` 模块开关约束。关闭后恢复原生枚举和轮询重挂载。为了明确验收开关效果，可关闭并完整重启服务器；本次没有修改任何实际配置文件。

新 Mixin 的关键注入点均 `require=1`。已按实际 0.2.0 字节码确认私有内部类的 this$0 字段、唯一的 tick 重挂载调用及 erase 的 **Z 返回值**，避免把布尔方法写成 void 后静默漏掉缓存失效。

## 验证

- JDK 21 完整手工 javac 编译通过；编译有原有弃用／varargs 警告，没有新增编译错误。
- Stock Bridge 回归 **1093 条离线断言**通过（含 1000 次稳定重复读取样本）；覆盖缓存复用、初次公布、相同摘要重建、同一对象变化、增减数量、增删键、空库存、预约失效、读取后仍能识别待公布变化、组件差异及哈希碰撞、实例隔离、开关复位、长整数数量、依赖门控、实际注入点与协议。
- 原 Boss Guard 回归 **252 条断言**通过，包含全部 103 个 class 的 ASM 栈检查；Boss Guard class 与旧版本逐字节一致。
- 旧 class 无缺失，JAR CRC、元数据、三语键及 Mixin 注册检查通过。
- 维护者随后确认已完成游戏内验证。离线回归与游戏内验证分别进行，目前没有可公开的服务器 MSPT 对比数据。

## 建议实机验收

1. 服务端替换为此 JAR，客户端保留已发布的 3.5.0，检查连接成功。
2. 查看日志确认 Stock Bridge 0.2.0 的优化已启用；保持大库存网络稳定，对比采样中的 AERemoteItemKey.of / ItemStack.copy 分配及重挂载热点。
3. 变更 Create 库存数量、增加／删除物品及不同组件的同类物品，确认 AE2 在原有约一秒轮询时机内显示正确。
4. 连续模拟提取不改变库存；真实请求／预约扣减后再次枚举必须立即显示扣减结果。检查相邻桥接器、优先级调整、断网重连与区块卸载重载。
5. 关闭开关或移除 Stock Bridge 后启动，分别确认原生行为恢复／Mixin 门控跳过。

## 构建

使用 Java 21 和 Gradle 执行 `gradle build`。构建默认从 Modrinth Maven 下载固定版本的可选编译依赖，也可以用 `-Pcir_optional_mods_dir=<mods目录>` 指定本地 JAR。发行包不打包这些依赖。
