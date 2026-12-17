package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.datafixers.util.Pair;
import herobrine34187.maidevasion.MaidEvasion;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;

import java.util.ArrayList;
import java.util.List;

/**
 * Thin decoration point for the Mixin adapter: append the defence behavior to any task's behavior list.
 * Mixin 适配层的薄装饰点：向任意任务的行为列表追加防御行为。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class MaidBrainDecorator {
    private MaidBrainDecorator() {
    }

    public static List<Pair<Integer, BehaviorControl<? super EntityMaid>>> decorateWork(
            EntityMaid maid, IMaidTask task, List<Pair<Integer, BehaviorControl<? super EntityMaid>>> original) {
        if (!MaidEvasionConfig.INSTANCE.enabled.get()) {
            return original;
        }
        try {
            List<Pair<Integer, BehaviorControl<? super EntityMaid>>> list =
                    original == null ? new ArrayList<>() : new ArrayList<>(original);
            int priority = MaidEvasionConfig.INSTANCE.behaviorPriority.get();
            list.add(Pair.of(priority, new MaidDefenseBehavior()));
            return list;
        } catch (Throwable t) {
            MaidEvasion.LOG.error("[MaidEvasion] failed to decorate work behaviors for task {}", task == null ? "null" : task.getUid(), t);
            return original;
        }
    }
}
