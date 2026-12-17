package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.evasionandparrystunt.api.CombatApi;
import herobrine34187.maidevasion.ai.TinyDQN;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.MobTrack;
import herobrine34187.maidevasion.state.MaidRuntimeState.ThreatSlot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;

/**
 * Builds the 2-slot + global feature vector each tick from cached slots and cheap live reads.
 * 每 tick 根据缓存槽位与廉价实时读取构造“2 槽位 + 全局”特征向量。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class FeatureBuilder {
    private FeatureBuilder() {
    }

    public static float[] build(ServerLevel level, EntityMaid maid, MaidRuntimeState rt, long now, TaskMode mode) {
        float[] f = new float[TinyDQN.INPUT_DIM];
        int range = Math.max(1, MaidEvasionConfig.INSTANCE.scanRange.get());
        float invRange = 1.0F / range;
        for (int s = 0; s < TinyDQN.SLOT_COUNT; s++) {
            int b = s * TinyDQN.SLOT_DIM;
            ThreatSlot slot = rt.slots[s];
            float[] live = readSlot(level, maid, rt, slot, now, invRange);
            System.arraycopy(live, 0, f, b, TinyDQN.SLOT_DIM);
        }
        int g = TinyDQN.SLOT_COUNT * TinyDQN.SLOT_DIM;
        f[g] = CombatApi.isActionActive(maid) ? 1.0F : 0.0F;
        f[g + 1] = CombatApi.isParryWindowOpen(maid) ? 1.0F : 0.0F;
        f[g + 2] = clamp01(maid.getHealth() / Math.max(1.0F, maid.getMaxHealth()));
        // Nearby identifiable hostile count (full scan-list length), normalised with baseline 5 (5 -> 1.0, capped 4.0).
        // 周边可识别敌对实体数（完整扫描列表长度），以 5 为基准归一化（5 -> 1.0，上限 4.0）。
        // Changed 2026-12-17:14-45 / 2026-12-17:14-45 变更。
        f[g + 3] = Math.max(0.0F, Math.min(4.0F, rt.hostileCount / 5.0F));
        f[g + 4] = mode == TaskMode.MELEE ? 0.5F : (mode == TaskMode.RANGED ? 1.0F : 0.0F);
        f[g + 5] = maid.isUsingItem() ? 1.0F : 0.0F;
        f[g + 6] = rt.nonCombatUnlocked ? 1.0F : 0.0F;
        return f;
    }

    private static float[] readSlot(ServerLevel level, EntityMaid maid, MaidRuntimeState rt, ThreatSlot slot, long now, float invRange) {
        float[] f = new float[TinyDQN.SLOT_DIM];
        // Unknown history defaults to "long ago". / 未知历史默认视为“很久以前”。
        f[13] = 1.0F;
        f[14] = 1.0F;
        // Same-kind attack interval default 20 ticks -> 1.0 (normalised by 20, capped 2.0).
        // 同种攻击间隔默认 20 tick -> 1.0（按 20 归一化，上限 2.0）。
        // Added 2026-12-17:14-45 / 2026-12-17:14-45 新增。
        f[17] = 1.0F;
        if (!slot.present()) {
            return f;
        }
        var entity = level.getEntity(slot.uuid);
        if (!(entity instanceof Mob mob) || !mob.isAlive()) {
            return f;
        }
        f[0] = 1.0F;
        double straight = mob.position().distanceTo(maid.position());
        f[1] = (float) Math.min(2.0D, straight * invRange);
        double path = slot.effectiveDistance();
        f[2] = (float) Math.min(2.0D, path * invRange);
        f[3] = slot.hasPath ? 1.0F : 0.0F;
        f[4] = mob.getSensing().hasLineOfSight(maid) ? 1.0F : 0.0F;
        f[5] = ThreatScanner.targetsMaid(mob, maid) ? 1.0F : 0.0F;
        f[6] = mob.isUsingItem() ? 1.0F : 0.0F;
        f[7] = clamp01(mob.getTicksUsingItem() / 40.0F);
        f[8] = mob.swinging ? 1.0F : 0.0F;
        f[9] = clamp01(mob.swingTime / 10.0F);
        // AttackStateReader uses bits up to 1024 (max sum 2047), so normalise by 2047 to keep the range [0,1].
        // AttackStateReader 最大位为 1024（总上限 2047），按 2047 归一化以保持在 [0,1]。
        // Fixed 2026-12-17:20-50 / 2026-12-17:20-50 修复。
        f[10] = AttackStateReader.flags(mob) / 2047.0F;
        Pose[] poses = Pose.values();
        f[11] = poses.length > 0 ? mob.getPose().ordinal() / (float) poses.length : 0.0F;
        MobTrack track = rt.tracks.get(slot.uuid);
        int kind = track == null ? 0 : track.lastAttackKind;
        f[12] = Math.max(0, Math.min(7, kind)) / 7.0F;
        if (track != null) {
            if (track.lastDamageTick >= 0L) {
                f[13] = clamp01((now - track.lastDamageTick) / 200.0F);
            }
            if (track.lastDefendedTick >= 0L) {
                f[14] = clamp01((now - track.lastDefendedTick) / 200.0F);
            }
        }
        f[15] = clamp01(mob.getHealth() / Math.max(1.0F, mob.getMaxHealth()));
        // Enemy type as a normalized registry id (type identity feature). / 敌对生物类型（归一化注册表 ID 特征）。
        int typeId = BuiltInRegistries.ENTITY_TYPE.getId(mob.getType());
        int typeCount = Math.max(1, BuiltInRegistries.ENTITY_TYPE.size());
        f[16] = clamp01(typeId / (float) typeCount);
        if (track != null) {
            f[17] = Math.max(0.0F, Math.min(2.0F, track.sameAttackIntervalTicks / 20.0F));
        }
        return f;
    }

    private static float clamp01(float v) {
        if (!Float.isFinite(v)) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, v));
    }
}
