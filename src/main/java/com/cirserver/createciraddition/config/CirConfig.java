package com.cirserver.createciraddition.config;

import com.cirserver.createciraddition.CreateCIRAddition;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.Builder;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;
import java.util.List;

@EventBusSubscriber(
   modid = "create_cir_addition",
   bus = Bus.MOD
)
public class CirConfig {
   private static final Builder BUILDER = new Builder();
   public static final BooleanValue NETWORK_ENABLED = BUILDER.comment("Enable network optimization module").define("network", true);
   // Dedicated server login only. Independent of the packet compression switch.
   public static final BooleanValue AUTH_RETRY_ENABLED = BUILDER.comment(
      "Bound online-mode session checks and retry temporary service outages on dedicated servers.",
      "False restores the original, single authlib call. Never permits unverified logins."
   ).define("authRetryEnabled", true);
   public static final IntValue AUTH_TIMEOUT_MS = BUILDER.comment(
      "Total session verification deadline in milliseconds, including retries and delays.",
      "Authlib keeps its own socket timeouts. Does not change other HTTP calls."
   ).defineInRange("authTimeoutMs", 15000, 5000, 20000);
   public static final IntValue AUTH_RETRIES = BUILDER.comment(
      "Maximum extra attempts after temporary service failures. Invalid sessions never retry."
   ).defineInRange("authRetries", 1, 0, 2);
   public static final IntValue AUTH_BACKOFF_MS = BUILDER.comment(
      "Delay before the first retry in milliseconds. The second delay is twice as long."
   ).defineInRange("authBackoffMs", 500, 100, 2000);
   public static final BooleanValue CREATE_ENABLED = BUILDER.comment("Enable Create mod optimization module").define("create", true);
   public static final BooleanValue EXTREME_OPTIMIZER = BUILDER.comment(
      "警告：无转速机器休眠为实验性功能，开启后可能出现未经验证的情况。请谨慎使用，启用前务必备份存档。",
      "WARNING: Machine sleep is experimental and may cause unexpected behavior. Use with caution and back up your world before enabling it.",
      "充能离合器切断动力后，符合条件的独立固定机器连续停转 1200 刻才会休眠。仅可通过配置文件更改，重启游戏或服务器后生效。",
      "Opt in to sleeping isolated fixed Create machines after 1200 uninterrupted ticks behind a powered clutch.",
      "Server authoritative. Requires matching CIR clients. File only, fully restart the game/server after editing."
   ).gameRestart().define("extremeOptimizer", false);
   private static volatile boolean extremeEnabled;
   private static boolean extremeLatched;

   public static boolean extremeEnabled() {
      return extremeEnabled;
   }

   public static final BooleanValue STOCK_BRIDGE_PREFER_NEARBY = BUILDER.comment(
      "Prefer local Create stock over a remote ME bridge in the same logistics network.",
      "Only the requester chunk and its four side neighbours qualify. No chunk loading.",
      "Change at runtime with /cir stockBridgePreferNearby true|false."
   ).define("stockBridgePreferNearby", false);
   public static final BooleanValue STOCK_BRIDGE_PREFER_CRAFTING = BUILDER.comment(
      "When Create stock cannot cover the outstanding ME demand, try non-bridge patterns first.",
      "Keep Stock Bridge as a fallback. Applies to new plans only. Requires create and stockBridgeOptimization.",
      "Change at runtime with /cir stockBridgePreferCrafting true|false (permission level 2)."
   ).define("stockBridgePreferCrafting", true);
   public static final BooleanValue STOCK_BRIDGE_OPTIMIZATION = BUILDER.comment(
      "Optimize Create Stock Bridge 0.2.0 inventory snapshots and skip unchanged poll remounts.",
      "Fill a single Create parcel when a simulated bulk ME withdrawal commits only one stack per call.",
      "Server worlds only. Keeps the 20-tick poll and subtracts only the requested quantity on reservations."
   ).define("stockBridgeOptimization", true);
   public static final IntValue STOCK_BRIDGE_BATCH_MAX_WAIT = BUILDER.comment(
      "AE2 requests from Create: send when full or quiet for 21 ticks (whole stacks) or 8 ticks (partial stacks).",
      "Maximum age in ticks before the next 20-tick poll must try sending. 0 restores native dispatch.",
      "Requires stockBridgeOptimization, Create 6.0.10 and Stock Bridge 0.2.0."
   ).defineInRange("stockBridgeBatchMaxWaitTicks", 200, 0, 1200);
   public static final IntValue COMPRESSION_THRESHOLD = BUILDER.comment("Minimum packet size (bytes) to compress").defineInRange("threshold", 1024, 256, 65536);
   public static final IntValue ZSTD_THRESHOLD = BUILDER.comment("Minimum packet size (bytes) to use Zstd instead of LZ4")
      .defineInRange("zstdThreshold", 51200, 10240, 262144);
   public static final DoubleValue BENEFIT_THRESHOLD = BUILDER.comment(
         "Compression benefit threshold (0.0-1.0). Skip if compressed size > original * this value"
      )
      .defineInRange("benefitThreshold", 0.9, 0.5, 1.0);
   public static final IntValue SMART_BLOCK_SYNC_INTERVAL = BUILDER.comment("SmartBlockEntity sync interval (ticks)")
      .defineInRange("smartBlockInterval", 3, 1, 20);
   public static final IntValue MOUNTED_STORAGE_SYNC_COOLDOWN = BUILDER.comment(
         "MountedStorageManager sync cooldown (ticks). Default=8 in Create, we increase to reduce sync overhead"
      )
      .defineInRange("mountedStorageSyncCooldown", 20, 8, 40);
   public static final IntValue HOTSPOT_ENTITY_THRESHOLD = BUILDER.comment("Entity count threshold for hotspot alert")
      .defineInRange("entityThreshold", 100, 50, 500);
   public static final IntValue HOTSPOT_CHECK_RADIUS = BUILDER.comment("Radius (blocks) to check for entity hotspots")
      .defineInRange("checkRadius", 32, 16, 128);
   public static final BooleanValue PREPARE_CHUNK_SECTIONS = BUILDER.comment(
      "Prepare blank chunk sections on the existing storage worker after a confirmed miss.",
      "Only new terrain. Never submits extra chunks or moves world access to worker threads."
   ).define("prepareChunkSections", true);
   public static final BooleanValue TERRAIN_BACKPRESSURE = BUILDER.comment(
      "Opt in to slower player view expansion under sustained tick overload while generating terrain.",
      "Per dimension, temporarily admit 3 instead of 4 player tickets (2 for fast flyers or severe overload).",
      "Shared by all players in a dimension. Pregeneration can also trigger it. Forced tickets are unchanged."
   ).define("terrainBackpressure", false);
   public static final BooleanValue FAST_FLIGHT_TRACKING = BUILDER.comment(
      "Compute only the changed view strips for players flying at 25 blocks per second or faster.",
      "Keeps vanilla view distance, ticket handling and packet order."
   ).define("fastFlightTracking", true);
   public static final BooleanValue RAILWAY_OPTIMIZATIONS = BUILDER.comment(
      "Reduce repeated station matching, unusable route searches and signal scout path shifts.",
      "Requires Create 6.0.10. Does not cache routes, signal states or platform choices."
   ).define("railwayOptimizations", true);
   public static final BooleanValue REDSTONE_P2P_SAMPLE_ON_PLACEMENT = BUILDER.comment(
      "Sample existing redstone power immediately after placing or attuning an AE2 redstone P2P input.",
      "Server side. Uses AE2's own input logic, with no extra per-tick polling."
   ).define("redstoneP2PSampleOnPlacement", true);
   public static final BooleanValue SABLE_ANCHOR_GUARD = BUILDER.comment(
      "Keep AE2 spatial anchors out of Sable reserved plot chunks. Requires AE2 and Sable.",
      "Also drops saved anchor ticking tickets in those plots during world startup.",
      "Set false and restart to restore normal AE2 ticket handling."
   ).define("sableAnchorGuard", true);
   // ---- 量子桥限制（仅当 AE2 已安装时生效）----
   public static final IntValue QUANTUM_LIMIT_NEAR = BUILDER.comment(
         "Max number of ME quantum rings allowed within QUANTUM_RADIUS_NEAR.",
         "Set to 0 to disable this feature. Only active when the AE2 mod is installed."
      )
      .defineInRange("quantumLimitNear", 2, 0, 64);
   public static final IntValue QUANTUM_RADIUS_NEAR = BUILDER.comment(
         "Inner radius in blocks. 1024 = 64 chunks."
      )
      .defineInRange("quantumRadiusNear", 1024, 16, 100000);
   public static final IntValue QUANTUM_LIMIT_FAR = BUILDER.comment(
         "Max number of ME quantum rings allowed within QUANTUM_RADIUS_FAR.",
         "Both the near and far limits have to be satisfied."
      )
      .defineInRange("quantumLimitFar", 4, 0, 256);
   public static final IntValue QUANTUM_RADIUS_FAR = BUILDER.comment(
         "Outer radius in blocks. 4096 = 256 chunks."
      )
      .defineInRange("quantumRadiusFar", 4096, 16, 100000);
   public static final IntValue OTHER_DIMENSION_LIMIT = BUILDER.comment(
         "In dimensions other than the Overworld, the total number of quantum rings is capped at this value,",
         "regardless of distance. Set to 0 to disable."
      )
      .defineInRange("otherDimensionLimit", 4, 0, 256);
   // ---- 基地豁免区 ----
   public static final IntValue HOME_RADIUS = BUILDER.comment(
         "Radius in blocks around the base where quantum ring limits do not apply.",
         "The base is set to the world spawn on first launch, and can be moved with /cir setHome <x> <y> <z>.",
         "Set to 0 to disable the exemption."
      )
      .defineInRange("homeRadius", 256, 0, 100000);
   // ---- MSPT 预警 ----
   public static final BooleanValue MSPT_WARN_ENABLED = BUILDER.comment(
         "Broadcast a warning to all players when the server MSPT crosses 35 / 40 / 45 / 50.",
         "Checked every 30 seconds. Warnings are only sent while MSPT is rising; above 50 they repeat."
      )
      .define("msptWarnEnabled", true);
   // ---- 扫地（清理地面掉落物）----
   public static final BooleanValue CLEANUP_IGNORE_NAMED = BUILDER.comment(
         "Keep items that carry a custom name when the item cleaner runs.",
         "Named items are usually dropped on purpose, so they are protected by default."
      )
      .define("cleanupIgnoreNamed", true);
   public static final BooleanValue CLEANUP_ON_HIGH_MSPT = BUILDER.comment(
         "Automatically clean up ground items once MSPT reaches 50 (the red warning tier).",
         "There is no timer-based cleaning. Use /cir cleanup to run it manually."
      )
      .define("cleanupOnHighMspt", true);
   // ---- 红石终端优化 ----
   public static final BooleanValue REDSTONE_LINK_OPTIMIZATION = BUILDER.comment(
         "Cache LinkBehaviour.isAlive() once per game tick.",
         "Cuts the repeated chunk/block-entity lookups that RedstoneLinkNetworkHandler.updateNetworkOf",
         "does for every node on every scan. Toggle at runtime with /cir redstonelinkoptimization true|false."
      )
      .define("redstoneLinkOptimization", true);
   // Only used to identify worlds upgraded from the pre-registration limiter.
   public static final BooleanValue QUANTUM_LIMITER_ENABLED = BUILDER.comment(
         "Legacy migration flag only. This no longer enables or disables restrictions.",
         "Use /cir quantumRing enable, /cir setHome and /cir quantumRing initialized in each save."
      )
      .define("quantumLimiterEnabled", false);
   // ---- PERFECT 彩虹名字的物品列表 ----
   // 默认留空：物品 ID 不写死在代码里，由服主/玩家自己填（形如 "namespace:path"）。
   // 列表为空时，玩家登录会在聊天栏收到一条提示，提醒去配置文件编辑。
   // 只在 Apotheosis + KubeJS 同时安装时生效；物品是否存在由运行期判定，
   // 写错 ID 不会崩，只是不命中。
   // 注意：列表配置只在启动时加载，/reload 不会刷新，必须重启游戏。
   public static final ConfigValue<List<? extends String>> PERFECT_RAINBOW_ITEMS = BUILDER.comment(
          "Item IDs whose display name is replaced with Apotheosis' PERFECT rainbow colour.",
          "Empty by default - fill in your own IDs, e.g. \"minecraft:diamond\".",
          "Only active when both Apotheosis and KubeJS are installed.",
          "Loaded once at startup - a full game restart is required, /reload is not enough."
       )
       .defineListAllowEmpty(
          List.of("perfectRainbowItems"),
          List::of,
          () -> "minecraft:stone",
          o -> o instanceof String
       );
   public static final ModConfigSpec SPEC = BUILDER.build();

   /** 配置文件对象，onLoad 时拿到，用于让 /cir 指令写回磁盘 */
   private static ModConfig config = null;

   public CirConfig() {
   }

   @SubscribeEvent
   static void onLoad(ModConfigEvent event) {
      if (event.getConfig().getSpec() != SPEC) return;
      config = event.getConfig();
      if (!extremeLatched && event instanceof ModConfigEvent.Loading) {
         extremeEnabled = EXTREME_OPTIMIZER.get();
         extremeLatched = true;
         CreateCIRAddition.LOGGER.debug("Create CIR Addition: extremeOptimizer={} (restart only)", extremeEnabled);
      }
      ModuleManager.setEnabled("network", (Boolean)NETWORK_ENABLED.get());
      ModuleManager.setEnabled("create", (Boolean)CREATE_ENABLED.get());
      // 配置（重新）加载后丢掉彩虹名字的目标缓存，让下次访问重读列表
      com.cirserver.createciraddition.compat.PerfectItemNames.invalidate();
      CreateCIRAddition.LOGGER.debug("Create CIR Addition: Config loaded");
   }

   /**
 * 把 {@code redstoneLinkOptimization} 的值写回配置文件。
 *
 * NeoForge 的 {@link ModConfig} 没有 save()，所以直接用 {@code getFullPath()}
 */
   public static void save() {
      try {
         if (config == null) {
            return;
         }
         java.nio.file.Path path = config.getFullPath();
         if (path == null || !java.nio.file.Files.exists(path)) {
            return;
         }

         boolean value = REDSTONE_LINK_OPTIMIZATION.get();
         String text = java.nio.file.Files.readString(path);
         String replaced = text.replaceAll(
            "(?m)^redstoneLinkOptimization\\s*=.*$",
            "redstoneLinkOptimization = " + value
         );
         if (!replaced.equals(text)) {
            java.nio.file.Files.writeString(path, replaced);
         }
      } catch (Throwable t) {
         CreateCIRAddition.LOGGER.warn("Create CIR Addition: Failed to save config", t);
      }
   }

   /**
 * 用 NeoForge 自己的 {@link ModConfigSpec#save()} 把整份配置写盘。
 *
 * 和上面 {@link #save()} 的区别：那个是直接改文本行、只能应付一个键；
 */
   public static void saveSpec() {
      try {
         if (SPEC.isLoaded()) {
            SPEC.save();
         }
      } catch (Throwable t) {
         CreateCIRAddition.LOGGER.warn("Create CIR Addition: Failed to save config spec", t);
      }
   }

   /**
 * 红石终端优化是否开启。
 *
 * mixin 里调用，配置尚未加载时按关闭处理——宁可少优化，不要抛异常。
 */
   public static boolean isRedstoneLinkOptimizationEnabled() {
      try {
         return REDSTONE_LINK_OPTIMIZATION.get();
      } catch (Throwable t) {
         return false;
      }
   }

   static {
      BUILDER.comment("Create CIR Addition Configuration").push("modules");
      BUILDER.pop().push("compression");
      BUILDER.pop().push("sync");
      BUILDER.pop().push("hotspot");
      BUILDER.pop().push("quantum");
      BUILDER.pop();
   }
}
