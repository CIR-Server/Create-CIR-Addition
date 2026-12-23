package com.cirserver.createciraddition.quantum;

import appeng.blockentity.qnb.QuantumBridgeBlockEntity;
import com.cirserver.createciraddition.CreateCIRAddition;
import com.cirserver.createciraddition.config.CirConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;

/** AE2 bridge quotas. Only a live, complete nine-part bridge can be registered or rejected. */
public final class QuantumGuard {
    private static final ResourceLocation LINK = ResourceLocation.fromNamespaceAndPath("ae2", "quantum_link");
    private static final ResourceLocation RING = ResourceLocation.fromNamespaceAndPath("ae2", "quantum_ring");

    private QuantumGuard() {}

    public static boolean isAe2Present() {
        return ModList.get().isLoaded("ae2");
    }

    static boolean isCenter(BlockState state) {
        return LINK.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static boolean isRing(BlockState state) {
        return RING.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static LevelChunk loaded(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** A disconnected cluster may just be unloading. Remove a record only on positive
     * evidence: missing center, or a missing ring block in every possible plane. */
    static boolean confirmedGone(ServerLevel level, BlockPos center) {
        LevelChunk chunk = loaded(level, center);
        if (chunk == null) return false;
        if (!isCenter(chunk.getBlockState(center))) return true;
        for (int plane = 0; plane < 3; plane++) {
            boolean possible = true;
            for (int i = 0; i < 9; i++) {
                if (i == 4) continue;
                int a = i % 3 - 1, b = i / 3 - 1;
                BlockPos pos = switch (plane) {
                    case 0 -> center.offset(a, 0, b);
                    case 1 -> center.offset(a, b, 0);
                    default -> center.offset(0, a, b);
                };
                LevelChunk part = loaded(level, pos);
                if (part != null && !isRing(part.getBlockState(pos))) {
                    possible = false;
                    break;
                }
            }
            if (possible) return false;
        }
        return true;
    }

    /** Keep optional AE2 types out of classes loaded on servers without AE2. */
    private static final class Ae2 {
        static List<BlockEntity> parts(ServerLevel level, BlockEntity self) {
            if (!(self instanceof QuantumBridgeBlockEntity center) || center.isRemoved()
                    || !center.isFormed() || !isCenter(center.getBlockState())) return List.of();
            var cluster = center.getCluster();
            if (cluster == null || cluster.isDestroyed() || cluster.getCenter() != center) return List.of();
            var parts = new ArrayList<BlockEntity>(9);
            var members = cluster.getBlockEntities();
            while (members.hasNext()) {
                var part = members.next();
                if (part == null || part.isRemoved() || part.getLevel() != level || part.getCluster() != cluster
                        || !part.isFormed() || parts.contains(part)) return List.of();
                BlockPos pos = part.getBlockPos();
                LevelChunk chunk = loaded(level, pos);
                if (chunk == null || chunk.getBlockEntities().get(pos) != part
                        || !(part == center ? isCenter(chunk.getBlockState(pos)) : isRing(chunk.getBlockState(pos)))) {
                    return List.of();
                }
                parts.add(part);
            }
            return parts.size() == 9 && parts.contains(center) ? parts : List.of();
        }
    }

    static void registerFormed(ServerLevel level, LevelChunk chunk) {
        for (BlockEntity block : chunk.getBlockEntities().values()) {
            if (Ae2.parts(level, block).isEmpty()) continue;
            QuantumBridgeData data = QuantumBridgeData.get(level);
            if (QuantumLimiterSwitch.enabled()) {
                // On an ACTIVE restart, some AE2 onReady calls can precede our init.
                // Manual scans must also leave all unregistered rings subject to quotas.
                if (!data.contains(block.getBlockPos())) QuantumScan.changed(block);
            } else {
                data.add(block.getBlockPos());
            }
        }
    }

    static void check(ServerLevel level, BlockPos center, boolean registering) {
        LevelChunk chunk = loaded(level, center);
        if (chunk == null) return;
        var parts = Ae2.parts(level, chunk.getBlockEntities().get(center));
        QuantumBridgeData data = QuantumBridgeData.get(level);
        if (parts.isEmpty()) {
            if (data.contains(center) && confirmedGone(level, center)) data.remove(center);
            return;
        }
        if (data.contains(center)) return;
        if (registering || isInHomeZone(level, center)) {
            data.add(center);
            return;
        }
        if (!QuantumLimiterSwitch.enabled()) return;
        data.purgeStale(level);
        var log = CreateCIRAddition.LOGGER;

        int limitNear = CirConfig.QUANTUM_LIMIT_NEAR.get();
        int radiusNear = CirConfig.QUANTUM_RADIUS_NEAR.get();
        int limitFar = CirConfig.QUANTUM_LIMIT_FAR.get();
        int radiusFar = CirConfig.QUANTUM_RADIUS_FAR.get();
        int otherLimit = CirConfig.OTHER_DIMENSION_LIMIT.get();

        boolean overworld = level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD);

        // ---- 非主世界：只按本维度总数限制，不看距离 ----
        if (!overworld) {
            int countBefore = data.size();
            if (otherLimit > 0 && countBefore >= otherLimit) {
                log.info("Create CIR Addition: dimension {} already has {} bridges (limit {}); dismantled",
                    level.dimension().location(), countBefore, otherLimit);
                reject(parts, level, center);
                return;
            }
            data.add(center);
            notifyBuildAllowed(level, center, overworld,
                radiusNear, limitNear, 0,
                radiusFar, limitFar, 0,
                otherLimit, countBefore + 1);   // +1：把刚建成的这座算进去
            return;
        }

        // ---- 主世界：两级半径 ----
        if (limitNear <= 0 && limitFar <= 0) {
            data.add(center);
            return;
        }

        int near = limitNear > 0 ? countOutsideHome(level, data, center, radiusNear) : 0;
        int far = limitFar > 0 ? countOutsideHome(level, data, center, radiusFar) : 0;
        log.info("Create CIR Addition: near {}/{} (r={}), far {}/{} (r={})",
            near, limitNear, radiusNear, far, limitFar, radiusFar);

        boolean nearOk = limitNear <= 0 || near < limitNear;
        boolean farOk = limitFar <= 0 || far < limitFar;

        if (nearOk && farOk) {
            data.add(center);
            // +1：把刚建成的这座算进去。玩家看到提示时桥已经成型了，
            // 显示「此前的数量」会少算一座，容易以为还有空位。
            notifyBuildAllowed(level, center, overworld,
                radiusNear, limitNear, near + 1,
                radiusFar, limitFar, far + 1,
                otherLimit, 0);
            return;
        }

        log.info(
            "Create CIR Addition: quantum ring at {} {} exceeds the limit; dismantled",
            level.dimension().location(), center
        );

        reject(parts, level, center);
    }

    /** Reject only the exact entities validated after AE2 finished its update loop. */
    private static void reject(List<BlockEntity> parts, ServerLevel level, BlockPos center) {
        if (!QuantumLimiterSwitch.enabled() || QuantumBridgeData.get(level).contains(center)) return;
        // Setting the center breaks the cluster. Neighbor callbacks can replace blocks,
        // so recheck the identity of every ring part before touching it.
        if (!level.setBlockAndUpdate(center, net.minecraft.world.level.block.Blocks.OBSIDIAN.defaultBlockState())) return;
        for (BlockEntity part : parts) {
            BlockPos pos = part.getBlockPos();
            if (center.equals(pos)) continue;
            LevelChunk chunk = loaded(level, pos);
            if (chunk != null && chunk.getBlockEntities().get(pos) == part && isRing(chunk.getBlockState(pos))) {
                level.removeBlock(pos, false);
            }
        }
        strikeLightning(level, center);
        notifyNearbyPlayers(level, center);
    }

    /**
 * 统计半径内「不在基地豁免区」的已登记环数量。
 *
 * 基地内的环也会进登记表（否则每次区块加载都会重复触发判定），
 */
    private static int countOutsideHome(ServerLevel level, QuantumBridgeData data, BlockPos center, int radius) {
        long r2 = (long) radius * radius;
        int n = 0;
        for (BlockPos p : data.snapshot()) {
            if (isInHomeZone(level, p)) continue;
            long dx = (long) p.getX() - center.getX();
            long dz = (long) p.getZ() - center.getZ();
            if (dx * dx + dz * dz <= r2) {
                n++;
            }
        }
        return n;
    }

    /**
 * 判断该坐标是否在基地豁免区内（基地半径内不限制量子环）。
 *
 * 基地是全局唯一的，记录里带着自己的维度，只有同维度才豁免。
 */
    private static boolean isInHomeZone(ServerLevel level, BlockPos pos) {
        try {
            int homeRadius = CirConfig.HOME_RADIUS.get();
            if (homeRadius <= 0) return false;

            net.minecraft.server.MinecraftServer server = level.getServer();
            if (server == null) return false;

            return com.cirserver.createciraddition.home.HomeData
                .get(server)
                .isInHomeZone(level, pos, homeRadius);
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------
    // 处置
    // ------------------------------------------------------------------

    /** 在原位置召唤一道闪电（纯视觉效果，不点燃方块、不伤害实体） */
    private static void strikeLightning(ServerLevel level, BlockPos center) {
        try {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        } catch (Throwable t) {
            CreateCIRAddition.LOGGER.debug("Create CIR Addition: Failed to summon lightning", t);
        }
    }

    /** 给附近玩家发提示（超限：黄色加粗） */
    private static void notifyNearbyPlayers(ServerLevel level, BlockPos center) {
        try {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5) <= 64.0 * 64.0) {
                    p.sendSystemMessage(com.cirserver.createciraddition.i18n.CirLanguage
                        .chat(p, "cir.quantum.too_many", center.getX(), center.getY(), center.getZ())
                        .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
                }
            }
        } catch (Throwable t) {
            CreateCIRAddition.LOGGER.debug("Create CIR Addition: Failed to send warning message", t);
        }
    }

    /**
 * 桥成功建立后给玩家的说明。
 *
 * 主世界只讲两级半径规则；其他维度只讲本维度总数上限——玩家在哪个维度，
 */
    private static void notifyBuildAllowed(ServerLevel level, BlockPos center, boolean overworld,
                                           int radiusNear, int limitNear, int countNear,
                                           int radiusFar, int limitFar, int countFar,
                                           int otherLimit, int countOther) {
        try {
            net.minecraft.server.MinecraftServer server = level.getServer();
            if (server == null) return;

            var homeData = com.cirserver.createciraddition.home.HomeData.get(server);
            int homeRadius = CirConfig.HOME_RADIUS.get();
            BlockPos home = homeData.getHome();
            boolean hasHome = homeData.isInitialized() && home != null;

            // 标题、基地信息、规则：都要按收件人的语言分别渲染
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5) > 64.0 * 64.0) {
                    continue;
                }
                var i18n = com.cirserver.createciraddition.i18n.CirLanguage.forPlayer(p);

                // 标题（青色加粗）
                MutableComponent msg = i18n.text("cir.quantum.online.title")
                    .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);

                // 基地信息（白色，不加粗）
                if (hasHome) {
                    msg.append("\n").append(i18n.text(
                        "cir.quantum.online.base",
                        home.getX(), home.getY(), home.getZ(), homeRadius
                    ).withStyle(ChatFormatting.WHITE));
                }

                // 规则（浅绿，不加粗；括号里的当前数量是黄色）
                // 某个半径的限制关掉（limit <= 0）时不显示那个括号，否则会出现「最多 0 座（当前已有 1 座）」
                MutableComponent rule;
                if (overworld) {
                    rule = i18n.text(
                        "cir.quantum.online.rule.overworld",
                        radiusNear, limitNear, limitNear > 0 ? currentTag(countNear, i18n) : Component.empty(),
                        radiusFar, limitFar, limitFar > 0 ? currentTag(countFar, i18n) : Component.empty()
                    );
                } else {
                    rule = i18n.text(
                        "cir.quantum.online.rule.other",
                        otherLimit, otherLimit > 0 ? currentTag(countOther, i18n) : Component.empty()
                    );
                }
                msg.append("\n").append(i18n.text("cir.quantum.online.rulehead")
                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
                   .append(Component.literal(" ").withStyle(ChatFormatting.GREEN))
                   .append(rule.withStyle(ChatFormatting.GREEN));

                p.sendSystemMessage(msg);
            }
        } catch (Throwable t) {
            CreateCIRAddition.LOGGER.debug("Create CIR Addition: Failed to send placement notice", t);
        }
    }

    /** 黄色的「（当前已有 N 座）」片段 */
    private static Component currentTag(int count, com.cirserver.createciraddition.i18n.CirLanguage language) {
        return language.text("cir.quantum.online.current", count)
            .withStyle(ChatFormatting.YELLOW);
    }

    /**
 * 扫描当前维度已加载区域里所有量子桥中心，批量登记进表。
 *
 * 供 {@code /cir quantum scan} 使用。
 */
    public static int scanLoadedBridges(ServerLevel level) {
        if (!isAe2Present()) return 0;
        try {
            QuantumBridgeData data = QuantumBridgeData.get(level);
            data.purgeStale(level);
            int before = data.size();
            var holders = QuantumScan.holders(level);
            while (holders.hasNext()) {
                QuantumScan.scan(level, holders.next().getPos());
            }
            int added = data.size() - before;
            CreateCIRAddition.LOGGER.info("Quantum scan in {} registered {} ring(s), {} total",
                    level.dimension().location(), added, data.size());
            return added;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            CreateCIRAddition.LOGGER.warn("Quantum ring scan failed", ex);
            return 0;
        }
    }

    /** 生成全局统计：主世界多少座、其中基地内/基地外各多少、其他维度各多少。 */
    public static Component buildScanReport(net.minecraft.server.MinecraftServer server, ServerLevel scannedLevel,
                                            com.cirserver.createciraddition.i18n.CirLanguage language) {
        try {
            ServerLevel overworld = server.overworld();
            QuantumBridgeData owData = QuantumBridgeData.get(overworld);
            var homeData = com.cirserver.createciraddition.home.HomeData.get(server);
            int homeRadius = CirConfig.HOME_RADIUS.get();
            BlockPos home = homeData.getHome();

            int owTotal = owData.size();
            int inBase = 0;
            if (homeData.isInitialized() && home != null) {
                for (BlockPos p : owData.snapshot()) {
                    long dx = (long) p.getX() - home.getX();
                    long dz = (long) p.getZ() - home.getZ();
                    if (dx * dx + dz * dz <= (long) homeRadius * homeRadius) {
                        inBase++;
                    }
                }
            }
            int outside = owTotal - inBase;

            // 其他维度
            int otherTotal = 0;
            StringBuilder detail = new StringBuilder();
            for (ServerLevel lv : server.getAllLevels()) {
                if (lv.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) continue;
                int n = QuantumBridgeData.get(lv).size();
                if (n <= 0) continue;
                otherTotal += n;
                if (detail.length() > 0) detail.append(", ");
                detail.append(lv.dimension().location().getPath()).append(" x").append(n);
            }

            MutableComponent msg = language.text(
                "cir.quantum.scan.main", owTotal, inBase, outside
            );
            if (otherTotal > 0) {
                msg.append(" ").append(language.text(
                    "cir.quantum.scan.others", otherTotal, detail.toString()
                ));
            }
            return msg;
        } catch (Throwable t) {
            CreateCIRAddition.LOGGER.warn("Create CIR Addition: failed to build ring scan report", t);
            return language.text("cir.quantum.scan.failed");
        }
    }
}
