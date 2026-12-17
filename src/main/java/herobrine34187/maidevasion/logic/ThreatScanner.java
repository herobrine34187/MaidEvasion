package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.MobTrack;
import herobrine34187.maidevasion.state.MaidRuntimeState.ThreatSlot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Every-N-tick expensive scan: collect hostiles targeting the maid, keep top straight-line candidates,
 * compute path distances, and cache the two path-nearest slots plus the straight-nearest pair for the melee rule.
 * 每 N tick 的昂贵扫描：收集以女仆为目标的敌人，按直线距离取候选，计算路径距离，
 * 缓存路径最近的 2 个输入槽位，以及供近战规则使用的直线最近两名。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class ThreatScanner {
    /** Only the five straight-line nearest mobs keep detailed data and get path finding. / 仅直线最近的五名敌人保留详细信息并计算路径。 */
    private static final int TOP_CANDIDATES = 5;

    private ThreatScanner() {
    }

    public static void scan(ServerLevel level, EntityMaid maid, MaidRuntimeState rt, long now) {
        int range = MaidEvasionConfig.INSTANCE.scanRange.get();
        double half = range * 0.5D;
        Vec3 center = maid.getBoundingBox().getCenter();
        AABB box = new AABB(center.x - half, center.y - half, center.z - half,
                center.x + half, center.y + half, center.z + half);
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, box,
                m -> m != maid && m.isAlive() && !m.isSpectator() && targetsMaid(m, maid));
        rt.hostileCount = mobs.size();
        if (mobs.isEmpty()) {
            for (ThreatSlot slot : rt.slots) {
                slot.clear();
            }
            rt.ruleA = null;
            rt.ruleB = null;
            rt.rulePathA = Double.NaN;
            rt.rulePathB = Double.NaN;
            java.util.Arrays.fill(rt.topCandidates, null);
            pruneTracks(rt, now);
            return;
        }
        // Hostile list length is unbounded; only keep the five straight-line nearest via insertion (no full sort).
        // 敌对列表长度不设上限；只用插入排序维护直线距离最近的前五个（不对全表排序）。
        // Changed 2026-12-17:14-45 / 2026-12-17:14-45 变更。
        List<Candidate> top = new ArrayList<>(TOP_CANDIDATES);
        for (Mob mob : mobs) {
            double straight = mob.position().distanceTo(maid.position());
            Candidate candidate = new Candidate(mob.getUUID(), mob.getId(), straight);
            int insertAt = 0;
            while (insertAt < top.size() && top.get(insertAt).straight <= straight) {
                insertAt++;
            }
            if (insertAt < TOP_CANDIDATES) {
                top.add(insertAt, candidate);
                if (top.size() > TOP_CANDIDATES) {
                    top.remove(top.size() - 1);
                }
            }
        }
        for (Candidate c : top) {
            PathResult path = pathDistance(level, c.uuid, maid);
            c.pathDist = path.dist;
            c.hasPath = path.hasPath;
            MobTrack track = rt.track(c.uuid);
            track.lastSeenTick = now;
        }
        // Rule step 5 uses straight-line nearest / second nearest, then compares their path distances.
        // 规则第 5 步取直线最近/次近，再比较各自路径距离。
        java.util.Arrays.fill(rt.topCandidates, null);
        for (int i = 0; i < top.size() && i < rt.topCandidates.length; i++) {
            rt.topCandidates[i] = top.get(i).uuid;
        }
        Candidate rule0 = top.get(0);
        rt.ruleA = rule0.uuid;
        rt.rulePathA = rule0.pathDist;
        if (top.size() > 1) {
            Candidate rule1 = top.get(1);
            rt.ruleB = rule1.uuid;
            rt.rulePathB = rule1.pathDist;
        } else {
            rt.ruleB = null;
            rt.rulePathB = Double.NaN;
        }
        // DQN slots: two nearest by path distance (fallback straight distance already applied). / DQN 槽位：按路径距离最近的两个。
        List<Candidate> byPath = new ArrayList<>(top);
        byPath.sort(Comparator.comparingDouble(c -> c.effectiveDistance()));
        for (int i = 0; i < rt.slots.length; i++) {
            if (i < byPath.size()) {
                Candidate c = byPath.get(i);
                rt.slots[i].set(c.uuid, c.entityId, c.straight, c.pathDist, c.hasPath);
            } else {
                rt.slots[i].clear();
            }
        }
        pruneTracks(rt, now);
    }

    private static void pruneTracks(MaidRuntimeState rt, long now) {
        rt.tracks.entrySet().removeIf(e -> {
            MobTrack track = e.getValue();
            long last = Math.max(track.lastSeenTick, Math.max(track.lastDamageTick, track.lastDefendedTick));
            return last >= 0L && now - last > 600L;
        });
    }

    /** True when the mob currently targets this maid (Goal target or Brain ATTACK_TARGET fallback). / 该怪当前是否以女仆为目标（Goal 目标或 Brain 记忆兜底）。 */
    public static boolean targetsMaid(Mob mob, EntityMaid maid) {
        try {
            if (mob.getTarget() == maid) {
                return true;
            }
            Brain<?> brain = mob.getBrain();
            if (brain != null && brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)) {
                LivingEntity mem = brain.getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null);
                return mem == maid;
            }
        } catch (Throwable ignored) {
            // Some modded mobs have unusual brains; treat them as non-targeting. / 某些模组怪的 Brain 异常时按未锁定处理。
        }
        return false;
    }

    private static PathResult pathDistance(ServerLevel level, UUID uuid, EntityMaid maid) {
        EntityLookup lookup = resolve(level, uuid);
        if (lookup == null) {
            return new PathResult(0.0D, false);
        }
        Mob mob = lookup.mob;
        double straight = mob.position().distanceTo(maid.position());
        try {
            Path path = mob.getNavigation().createPath(maid, 1);
            if (path != null && path.canReach() && path.getNodeCount() > 0) {
                Vec3 prev = mob.position();
                double dist = 0.0D;
                for (int i = 0; i < path.getNodeCount(); i++) {
                    Node node = path.getNode(i);
                    Vec3 p = new Vec3(node.x + 0.5D, node.y, node.z + 0.5D);
                    dist += prev.distanceTo(p);
                    prev = p;
                }
                dist += prev.distanceTo(maid.position());
                if (Double.isFinite(dist) && dist >= 0.0D) {
                    return new PathResult(dist, true);
                }
            }
        } catch (Throwable ignored) {
            // No usable path (flying / no navigation / blocked): fall back to straight-line distance. / 无可用寻路时回退直线距离。
        }
        return new PathResult(straight, false);
    }

    public static EntityLookup resolve(ServerLevel level, UUID uuid) {
        if (uuid == null) {
            return null;
        }
        var entity = level.getEntity(uuid);
        if (entity instanceof Mob mob && mob.isAlive()) {
            return new EntityLookup(mob);
        }
        return null;
    }

    public static final class EntityLookup {
        public final Mob mob;

        private EntityLookup(Mob mob) {
            this.mob = mob;
        }
    }

    private static final class PathResult {
        final double dist;
        final boolean hasPath;

        private PathResult(double dist, boolean hasPath) {
            this.dist = dist;
            this.hasPath = hasPath;
        }
    }

    private static final class Candidate {
        final UUID uuid;
        final int entityId;
        final double straight;
        double pathDist;
        boolean hasPath;

        private Candidate(UUID uuid, int entityId, double straight) {
            this.uuid = uuid;
            this.entityId = entityId;
            this.straight = straight;
        }

        double effectiveDistance() {
            return hasPath && pathDist > 0.0D ? pathDist : straight;
        }
    }
}
