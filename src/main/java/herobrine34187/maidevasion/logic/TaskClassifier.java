package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import net.minecraft.resources.ResourceLocation;

/**
 * Task classification through TLM public task interfaces (works for built-ins, maidspell and future tasks).
 * 通过 TLM 公开任务接口分类（适用于内置任务、maidspell 附属与未来任务）。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class TaskClassifier {
    private static final ResourceLocation FEED_ANIMAL = ResourceLocation.fromNamespaceAndPath("touhou_little_maid", "feed_animal");

    private TaskClassifier() {
    }

    public static TaskMode classify(IMaidTask task) {
        if (task == null) {
            return TaskMode.NONE;
        }
        ResourceLocation uid = task.getUid();
        // Feeding animals also implements IAttackTask but is not a combat-defence task. / 喂动物也实现 IAttackTask，但不是战斗防御任务。
        if (FEED_ANIMAL.equals(uid)) {
            return TaskMode.NONE;
        }
        if (task instanceof IRangedAttackTask) {
            return TaskMode.RANGED;
        }
        if (task instanceof IAttackTask) {
            return TaskMode.MELEE;
        }
        return TaskMode.NONE;
    }
}
