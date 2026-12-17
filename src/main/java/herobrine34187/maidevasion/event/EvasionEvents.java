package herobrine34187.maidevasion.event;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.evasionandparrystunt.api.CombatApi;
import herobrine34187.evasionstuntcore.api.StuntKind;
import herobrine34187.evasionstuntcore.api.StuntPhase;
import herobrine34187.evasionstuntcore.api.StuntSignal;
import herobrine34187.evasionstuntcore.api.event.StuntSignalEvent;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import herobrine34187.maidevasion.data.MaidEvasionData;
import herobrine34187.maidevasion.logic.DefenseController;
import herobrine34187.maidevasion.logic.DirectionPolicy;
import herobrine34187.maidevasion.logic.TaskClassifier;
import herobrine34187.maidevasion.logic.TaskMode;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.MobTrack;
import herobrine34187.maidevasion.state.ModAttachments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.Locale;
import java.util.UUID;

/**
 * Damage / success event bridge: records attack metadata, per-enemy history, rewards and the reactive fallback.
 * 伤害/成功事件桥：记录攻击元数据、按敌人历史、奖励以及反应式兜底。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class EvasionEvents {
    private EvasionEvents() {
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof EntityMaid maid) || maid.level().isClientSide) {
            return;
        }
        if (!(maid.level() instanceof ServerLevel level)) {
            return;
        }
        MaidRuntimeState rt = maid.getData(ModAttachments.RUNTIME.get());
        long now = level.getGameTime();
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (!(attacker instanceof LivingEntity living) || living == maid) {
            return;
        }
        UUID attackerId = living.getUUID();
        rt.pendingAttackSourceId = attackerId;
        MobTrack track = rt.track(attackerId);
        int kind = attackKind(source);
        // Same-kind attack interval tracking: default 20 ticks until two consecutive same-kind attacks are seen.
        // 同种攻击间隔跟踪：在看到两次连续同种攻击前保持默认 20 tick。
        // Added 2026-12-17:14-45 / 2026-12-17:14-45 新增。
        if (track.lastAttackEventTick >= 0L && track.lastAttackEventKind == kind) {
            long diff = now - track.lastAttackEventTick;
            if (diff > 0L) {
                track.sameAttackIntervalTicks = (int) Math.min(Integer.MAX_VALUE, diff);
            }
        } else if (track.lastAttackEventKind != 0 && track.lastAttackEventKind != kind) {
            track.sameAttackIntervalTicks = 20;
        }
        track.lastAttackEventTick = now;
        track.lastAttackEventKind = kind;
        track.lastAttackKind = kind;
        track.lastSeenTick = now;

        // Reactive fallback only while DQN is not active, for ranged tasks or unlocked non-combat tasks.
        // 仅在 DQN 未启用时，对远程任务或已解锁的非战斗任务做反应式兜底。
        MaidEvasionConfig cfg = MaidEvasionConfig.INSTANCE;
        if (!event.isCanceled() && cfg.reactiveDodgeFallback.get() && !DefenseController.isDqnUsable(maid)) {
            TaskMode mode = TaskClassifier.classify(maid.getTask());
            boolean eligible = mode == TaskMode.RANGED || (mode == TaskMode.NONE && rt.nonCombatUnlocked);
            if (eligible && !CombatApi.isActionActive(maid) && !CombatApi.isParryWindowOpen(maid)) {
                Vec3 dir = DirectionPolicy.awayFrom(maid, living.position());
                CombatApi.startRoll(maid, dir, maid.getViewYRot(1.0F));
            }
        }
    }

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof EntityMaid maid) || maid.level().isClientSide) {
            return;
        }
        if (event.getNewDamage() <= 0.0F || !(maid.level() instanceof ServerLevel level)) {
            return;
        }
        MaidRuntimeState rt = maid.getData(ModAttachments.RUNTIME.get());
        long now = level.getGameTime();
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (!(attacker instanceof Player)) {
            rt.nonCombatUnlocked = true;
        }
        if (attacker instanceof LivingEntity living && living != maid) {
            UUID attackerId = living.getUUID();
            MobTrack track = rt.track(attackerId);
            track.lastDamageTick = now;
            track.lastAttackKind = attackKind(source);
            if (rt.isSlotEnemy(attackerId)) {
                float penalty = MaidEvasionConfig.INSTANCE.penaltyDamage.get().floatValue();
                rt.addReward(-penalty);
                MaidEvasionData data = DefenseController.getData(maid);
                data.totalReward -= penalty;
            }
        }
    }

    public static void onStuntSignal(StuntSignalEvent event) {
        StuntSignal signal = event.getSignal();
        if (signal == null || signal.phase() != StuntPhase.SUCCESS) {
            return;
        }
        if (signal.kind() != StuntKind.DODGE && signal.kind() != StuntKind.PARRY) {
            return;
        }
        Entity entity = event.getLevel().getEntity(signal.entityId());
        if (!(entity instanceof EntityMaid maid)) {
            return;
        }
        MaidRuntimeState rt = maid.getData(ModAttachments.RUNTIME.get());
        // Mark the pending AI-initiated attempt as successful so its failed-attempt penalty is skipped.
        // 标记待结算的 AI 尝试已成功，跳过对应的失败惩罚。
        // Added 2026-12-17:21-20 / 2026-12-17:21-20 新增。
        if (signal.kind() == StuntKind.PARRY && rt.parryAttemptActive) {
            rt.parryAttemptSucceeded = true;
        } else if (signal.kind() == StuntKind.DODGE && rt.rollAttemptActive) {
            rt.rollAttemptSucceeded = true;
        }
        float reward = MaidEvasionConfig.INSTANCE.rewardSuccess.get().floatValue();
        rt.addReward(reward);
        MaidEvasionData data = DefenseController.getData(maid);
        data.totalReward += reward;
        UUID sourceId = rt.pendingAttackSourceId;
        if (sourceId != null) {
            MobTrack track = rt.track(sourceId);
            track.lastDefendedTick = event.getLevel().getGameTime();
        }
        rt.pendingAttackSourceId = null;
    }

    /** Coarse attack kind derived from damage source message id / type id (like death-message keys). / 由伤害来源 msgId/类型 ID（类似死亡播报 key）粗分攻击类型。 */
    private static int attackKind(DamageSource source) {
        String msg = String.valueOf(source.getMsgId());
        String type = source.typeHolder().unwrapKey().map(k -> k.location().getPath()).orElse("");
        String s = (msg + " " + type).toLowerCase(Locale.ROOT);
        if (s.contains("explosion")) {
            return 6;
        }
        if (s.contains("magic") || s.contains("spell") || s.contains("sonic") || s.contains("wither")) {
            return 5;
        }
        if (s.contains("arrow")) {
            return 2;
        }
        if (s.contains("trident")) {
            return 3;
        }
        if (s.contains("mob_attack") || s.contains("player_attack") || msg.equals("mob") || msg.equals("player")) {
            return 1;
        }
        if (source.getDirectEntity() instanceof Projectile) {
            return 4;
        }
        return 7;
    }
}
