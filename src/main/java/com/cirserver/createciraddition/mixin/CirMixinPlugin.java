package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.CompatibilityPatches;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Gate optional patches before resolving their target classes. */
public class CirMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOGGER = LogManager.getLogger("Create CIR Addition");

    @Override
    public void onLoad(String mixinPackage) {
        // 不需要初始化
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.contains(".mixin.worldgen.")) {
            // These mods replace vanilla chunk scheduling or player tracking.
            return modVersion("c2me") == null && modVersion("moonrise") == null;
        }
        if (mixinClassName.contains(".mixin.rail.") || mixinClassName.contains(".mixin.sleep.") || mixinClassName.endsWith(".MixinIdleBrassTunnel")
                || mixinClassName.endsWith(".MixinChainConveyorBlockEntity")
                || mixinClassName.endsWith(".MixinBasinBlockEntity")
                || mixinClassName.endsWith(".MixinArmFunnel")) {
            return "6.0.10".equals(modVersion("create"));
        }
        if (mixinClassName.endsWith(".MixinBasicCellListing")) {
            return "19.2.20".equals(modVersion("ae2")) && "21.3.1".equals(modVersion("neoecoae"));
        }
        if (mixinClassName.endsWith(".MixinFlightControllerTelemetry")
                || mixinClassName.endsWith(".MixinFlightAttitudeTelemetry")) {
            return "0.9.0".equals(modVersion("create_flight_control")) && "2.0.6".equals(modVersion("sable"));
        }
        if (mixinClassName.endsWith(".MixinBulkFermenterInventory")) {
            String cdg = modVersion("createdieselgenerators");
            return "6.0.10".equals(modVersion("create"))
                    && ("1.21.1-1.3.15".equals(cdg) || "1.21.1-1.3.16".equals(cdg));
        }
        if (mixinClassName.endsWith(".MixinBeltBlockEntity") || mixinClassName.endsWith(".MixinBeltInventory")
                || mixinClassName.endsWith(".MixinFunnelBlockEntity") || mixinClassName.endsWith(".MixinFunnelExtraction")
                || mixinClassName.endsWith(".MixinFunnelSource") || mixinClassName.endsWith(".MixinVaultFunnelInvalidation")
                || mixinClassName.endsWith(".MixinPumpIdle")) {
            // These patches depend on the exact order of the last operations in tick/extract.
            return "6.0.10".equals(modVersion("create"));
        }
        if (mixinClassName.startsWith("com.cirserver.createciraddition.mixin.profile.Sable")) {
            return modVersion("sable") != null;
        }
        if (mixinClassName.endsWith(".MixinStockBridgeCrafting")
                || mixinClassName.endsWith(".StockBridgeProcessAccess")) {
            // CraftingTreeNode's multi-pattern loop and CraftingTreeProcess.details are AE2 internals.
            return CompatibilityPatches.enableStockBridgeCrafting(modVersion("createstockbridge"),
                    modVersion("create"), modVersion("ae2"));
        }
        if (mixinClassName.endsWith(".MixinStockBridgePlan") || mixinClassName.endsWith(".MixinStockBridgeRequests")
                || mixinClassName.endsWith(".MixinStockBridgeNative") || mixinClassName.endsWith(".MixinStockBridgePanel")
                || mixinClassName.endsWith(".MixinStockBridgePull")
                || mixinClassName.endsWith(".MixinStockBridgeInventory")) {
            return "6.0.10".equals(modVersion("create")) && CompatibilityPatches.enableStockBridge(
                    modVersion("createstockbridge"), true, modVersion("ae2") != null);
        }
        if (mixinClassName.endsWith(".MixinStockBridgeBlockEntity") || mixinClassName.endsWith(".MixinStockBridgeStorage")) {
            String version = modVersion("createstockbridge");
            boolean enabled = CompatibilityPatches.enableStockBridge(version,
                modVersion("create") != null, modVersion("ae2") != null);
            LOGGER.info("Create CIR Addition: Stock Bridge version = {}, inventory snapshot optimization {}",
                version, enabled ? "enabled (server worlds only)" : "skipped (requires Stock Bridge 0.2.0, Create and AE2)");
            return enabled;
        }
        if (mixinClassName.endsWith(".MixinRedstoneP2PPlacement") || mixinClassName.endsWith(".MixinRedstoneP2PAttunement")) {
            return modVersion("ae2") != null;
        }
        if (mixinClassName.endsWith(".MixinSableSpatialAnchor")) {
            return modVersion("ae2") != null && modVersion("sable") != null;
        }
        if (mixinClassName.endsWith(".MixinQuantumBridge")) {
            // 注意：mixin 阶段 ModList 还没初始化完，必须用 LoadingModList
            boolean present = modVersion("ae2") != null;
            LOGGER.info("Create CIR Addition: AE2 present = {}, quantum ring limiter {}",
                present, present ? "enabled" : "skipped");
            return present;
        }
        if (mixinClassName.endsWith(".MixinThroughputDetectionMonitorPart")) {
            boolean enabled = CompatibilityPatches.enableThroughput(
                modVersion("throughput_quest") != null, modVersion("ae2") != null);
            LOGGER.info("Create CIR Addition: ThroughputQuest accessor compatibility {}",
                enabled ? "enabled" : "skipped (ThroughputQuest or AE2 absent)");
            return enabled;
        }
        if (mixinClassName.endsWith(".MixinPressingBehaviour")) {
            String version = modVersion("create");
            boolean enabled = CompatibilityPatches.enablePressingFix(version);
            LOGGER.info("Create CIR Addition: Create version = {}, empty press particle fix {}",
                version, enabled ? "enabled" : "skipped (requires 6.0.10)");
            return enabled;
        }
        if (mixinClassName.endsWith(".MixinRollingGateWindow")) {
            String version = modVersion("rolling_gate");
            boolean enabled = CompatibilityPatches.enableRollingGateFix(version);
            LOGGER.info("Create CIR Addition: RollingGate version = {}, window main-thread fix {}",
                version, enabled ? "enabled" : "skipped (requires 1.1.0+build.66)");
            return enabled;
        }
        if (mixinClassName.endsWith(".MixinPerfectItemName")) {
            // PERFECT 彩虹名字：需要 Apotheosis（提供 GradientColor）+ KubeJS
            // 具体物品是否存在在运行期由 PerfectItemNames 判定
            boolean apotheosis = modVersion("apotheosis") != null;
            boolean kubejs = modVersion("kubejs") != null;
            boolean enabled = apotheosis && kubejs;
            LOGGER.info("Create CIR Addition: perfect rainbow name {} (apotheosis={}, kubejs={})",
                enabled ? "enabled" : "skipped", apotheosis, kubejs);
            return enabled;
        }
        return true;
    }

    private static String modVersion(String modId) {
        // Runtime ModList is not ready yet. Never resolve optional mod classes here.
        try {
            LoadingModList list = LoadingModList.get();
            if (list != null) {
                for (var mod : list.getMods()) {
                    if (modId.equals(mod.getModId())) {
                        return mod.getVersion().toString();
                    }
                }
            }
        } catch (RuntimeException | LinkageError error) {
            LOGGER.warn("Create CIR Addition: cannot determine installed version of {}; patch skipped", modId);
        }
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".MixinThroughputDetectionMonitorPart")) {
            int replaced = CompatibilityPatches.patchThroughput(targetClass);
            LOGGER.info("Create CIR Addition: repaired {} legacy ThroughputQuest accessor calls", replaced);
        }
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".MixinBasicCellListing")) {
            // The optional interface must only be linked with the verified NeoEcoAE API present.
            String listing = "cn/dancingsnow/neoecoae/grid/storage/listing/StorageListingVersion";
            if (!targetClass.interfaces.contains(listing)) targetClass.interfaces.add(listing);
        }
    }
}
