package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.MobTrack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.breeze.Breeze;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Rule-fallback attack precursor prediction from readable vanilla mob states/countdown memories.
 * 规则兜底的攻击前兆预测：读取原版怪物可读状态与倒计时类 memory。
 *
 * <p>Only used while DQN is not active, to gate the rule fallback so it does not open parry windows or roll
 * continuously while merely standing next to an enemy.
 * <p>仅在 DQN 未启用时用于门控规则兜底，避免只是站在敌人旁边就不断开弹反窗口/翻滚。
 *
 * <p>Created 2026-12-17:21-35.
 * <p>2026-12-17:21-35 创建。
 */
public final class ThreatPredictor {
    private ThreatPredictor() {
    }

    public static final class Prediction {
        public final long hitTick;
        public final boolean parryable;
        public final UUID source;

        public Prediction(long hitTick, boolean parryable, UUID source) {
            this.hitTick = hitTick;
            this.parryable = parryable;
            this.source = source;
        }

        public long ticksUntil(long now) {
            return hitTick - now;
        }
    }

    public static Prediction predict(ServerLevel level, EntityMaid maid, MaidRuntimeState rt, long now) {
        Prediction best = null;
        Set<UUID> candidates = new LinkedHashSet<>();
        for (UUID id : rt.topCandidates) {
            if (id != null) {
                candidates.add(id);
            }
        }
        if (rt.ruleA != null) {
            candidates.add(rt.ruleA);
        }
        if (rt.ruleB != null) {
            candidates.add(rt.ruleB);
        }
        for (var slot : rt.slots) {
            if (slot.present()) {
                candidates.add(slot.uuid);
            }
        }
        for (UUID id : candidates) {
            Entity entity = level.getEntity(id);
            if (!(entity instanceof Mob mob) || !mob.isAlive()) {
                continue;
            }
            MobTrack track = rt.tracks.get(id);
            if (track == null) {
                track = rt.track(id);
            }
            Prediction p = predictOne(mob, maid, track, now);
            if (p != null && (best == null || p.hitTick < best.hitTick)) {
                best = p;
            }
        }
        return best;
    }

    private static Prediction predictOne(Mob mob, EntityMaid maid, MobTrack track, long now) {
        if (!ThreatScanner.targetsMaid(mob, maid)) {
            track.inMeleeRange = false;
            return null;
        }
        double distance = mob.position().distanceTo(maid.position());
        UUID id = mob.getUUID();

        // Warden sonic boom: memory expires after 34 ticks; damaging boom happens when it disappears.
        // 监守者音爆：memory 到期即为音爆伤害时刻（34 tick）。
        if (mob instanceof Warden warden && warden.getBrain() != null
                && warden.getBrain().hasMemoryValue(MemoryModuleType.SONIC_BOOM_SOUND_DELAY)) {
            long remaining = warden.getBrain().getTimeUntilExpiry(MemoryModuleType.SONIC_BOOM_SOUND_DELAY);
            if (remaining > 0L) {
                return new Prediction(now + remaining, false, id);
            }
        }

        // Creeper swell: about 28 useful ticks (getSwelling returns 0..1). Explosion is not physical.
        // 苦力怕膨胀：约 28 tick，爆炸不是物理伤害。
        if (mob instanceof Creeper creeper && creeper.getSwellDir() > 0) {
            float swelling = creeper.getSwelling(1.0F);
            long remaining = Math.max(1L, Math.round((1.0F - swelling) * 28.0F));
            return new Prediction(now + remaining, false, id);
        }

        // Breeze wind charge: SHOOTING pose + BREEZE_SHOOT_CHARGING memory (15 ticks) + rough travel.
        // 旋风人风弹：SHOOTING 姿态 + BREEZE_SHOOT_CHARGING memory（15 tick）+ 粗略飞行时间。
        if (mob instanceof Breeze breeze && breeze.getBrain() != null
                && breeze.getBrain().hasMemoryValue(MemoryModuleType.BREEZE_SHOOT_CHARGING)) {
            long remaining = Math.max(1L, breeze.getBrain().getTimeUntilExpiry(MemoryModuleType.BREEZE_SHOOT_CHARGING));
            long travel = Math.round(distance / 1.0D);
            return new Prediction(now + remaining + travel, false, id);
        }

        // Ghast fireball: isCharging() covers the last ~10 ticks before launch; estimate 5 + travel.
        // 恶魂火球：isCharging() 覆盖发射前约 10 tick；按 5 + 飞行时间估算。
        if (mob instanceof Ghast ghast && ghast.isCharging()) {
            long travel = Math.round(distance / 1.0D);
            return new Prediction(now + 5L + travel, false, id);
        }

        // Ravager roar: roarTick in (10, 20] means the AoE fires after roarTick - 10 ticks.
        // 劫掠兽咆哮：roarTick∈(10,20] 时距 AoE 还有 roarTick-10 tick。
        if (mob instanceof Ravager ravager && ravager.getRoarTick() > 10) {
            return new Prediction(now + (ravager.getRoarTick() - 10L), true, id);
        }

        // Vex charge: hit occurs on contact shortly after isCharging(); melee is physical.
        // 恼鬼冲锋：isCharging() 后接触即命中，属于物理近战。
        if (mob instanceof Vex vex && vex.isCharging()) {
            return new Prediction(now + 2L, true, id);
        }

        // Bow draw: vanilla-ish release around 20 ticks (quick charge ignored) + rough arrow travel.
        // 拉弓：约 20 tick 放箭（忽略快速装填）+ 粗略箭矢飞行时间。
        if (mob.isUsingItem()) {
            ItemStack using = mob.getUseItem();
            if (using.getItem() instanceof BowItem) {
                long drawRemaining = Math.max(0L, 20L - mob.getTicksUsingItem());
                long travel = Math.round(distance / 2.5D);
                return new Prediction(now + drawRemaining + travel, true, id);
            }
            if (using.getItem() instanceof CrossbowItem) {
                long chargeRemaining = Math.max(0L, (long) CrossbowItem.getChargeDuration(using, mob) - mob.getTicksUsingItem());
                long travel = Math.round(distance / 2.5D);
                // Pillager-like crossbows wait ~20-39 ticks after charging before shooting; use the lower bound.
                // 类似掠夺者的弩在装填完成后还会等待约 20-39 tick 才射击；取保守下界 20。
                return new Prediction(now + chargeRemaining + 20L + travel, true, id);
            }
        }
        ItemStack mainHand = mob.getMainHandItem();
        if (mainHand.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(mainHand)) {
            long travel = Math.round(distance / 2.5D);
            return new Prediction(now + 20L + travel, true, id);
        }

        // Generic melee: use observed attack intervals if present; otherwise only arm once when entering range.
        // 通用近战：有攻击历史时按已观察间隔预测；否则仅在刚进入近战范围时触发一次。
        boolean inRange = mob.isWithinMeleeAttackRange(maid) && mob.getSensing().hasLineOfSight(maid);
        boolean newlyInRange = inRange && !track.inMeleeRange;
        track.inMeleeRange = inRange;
        if (inRange) {
            if (track.lastAttackEventTick >= 0L) {
                long interval = Math.max(10L, Math.min(200L, track.sameAttackIntervalTicks));
                long predicted = track.lastAttackEventTick + interval;
                // If the predicted tick is already overdue, wait for the next incoming attack event instead of retrying forever.
                // 若预测时刻已过，则等待下一次来袭攻击事件，避免无限重试。
                if (now <= predicted) {
                    return new Prediction(predicted, true, id);
                }
            } else if (newlyInRange) {
                return new Prediction(now + 2L, true, id);
            }
        }
        return null;
    }
}
