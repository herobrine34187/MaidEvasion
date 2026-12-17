package herobrine34187.maidevasion.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.datafixers.util.Pair;
import herobrine34187.maidevasion.logic.MaidBrainDecorator;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Version-specific TLM adapter: redirect the task behavior list creation inside MaidBrain.registerWorkGoals.
 * 版本相关的 TLM 适配层：重定向 MaidBrain.registerWorkGoals 内的任务行为列表创建。
 *
 * <p>require = 0 keeps the game alive (defence disabled) if a future TLM rewrites the brain.
 * <p>require = 0：未来 TLM 重写 Brain 时游戏不会崩溃（防御功能自动不可用）。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
@Mixin(value = MaidBrain.class, remap = false)
public abstract class MaidBrainMixin {
    @Redirect(
            method = "registerWorkGoals(Lnet/minecraft/world/entity/ai/Brain;Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/api/task/IMaidTask;createBrainTasks(Lcom/github/tartaricacid/touhoulittlemaid/entity/passive/EntityMaid;)Ljava/util/List;"
            ),
            remap = false,
            require = 0
    )
    private static List<Pair<Integer, BehaviorControl<? super EntityMaid>>> maidEvasion$createBrainTasks(IMaidTask task, EntityMaid maid) {
        List<Pair<Integer, BehaviorControl<? super EntityMaid>>> original = task.createBrainTasks(maid);
        return MaidBrainDecorator.decorateWork(maid, task, original);
    }
}
