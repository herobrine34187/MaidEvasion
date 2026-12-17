package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;

import java.util.Collections;

/**
 * Injected into every task's WORK behavior list; keeps running and ticks the defence controller every tick.
 * 注入所有任务的 WORK 行为列表；常驻运行并每 tick 驱动防御控制器。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public class MaidDefenseBehavior extends Behavior<EntityMaid> {
    public MaidDefenseBehavior() {
        super(Collections.emptyMap());
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, EntityMaid maid) {
        return herobrine34187.maidevasion.config.MaidEvasionConfig.INSTANCE.enabled.get() && maid.isAlive();
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        return maid.isAlive();
    }

    @Override
    protected boolean timedOut(long gameTime) {
        // Keep ticking for the whole WORK activity instead of stopping after the default 60 ticks.
        // 在整个 WORK 活动期间持续 tick，而不是默认 60 tick 后停止。
        // Created 2026-12-17:00-30.
        return false;
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            DefenseController.tick(level, maid, gameTime);
        } catch (Throwable t) {
            herobrine34187.maidevasion.MaidEvasion.LOG.error("[MaidEvasion] defence tick threw for maid {}", maid.getId(), t);
        }
    }
}
