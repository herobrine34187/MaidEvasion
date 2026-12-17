package herobrine34187.maidevasion.extension;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.entity.data.TaskDataRegister;
import herobrine34187.maidevasion.data.MaidEvasionDataKey;

/**
 * TLM extension entry point discovered by {@code AnnotatedInstanceUtil}.
 * 由 {@code AnnotatedInstanceUtil} 发现的 TLM 扩展入口。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
@LittleMaidExtension
public class MaidEvasionExtension implements ILittleMaid {
    @Override
    public void registerTaskData(TaskDataRegister register) {
        register.register(MaidEvasionDataKey.KEY);
    }
}
