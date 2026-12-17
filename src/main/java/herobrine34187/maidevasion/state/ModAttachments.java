package herobrine34187.maidevasion.state;

import herobrine34187.maidevasion.MaidEvasion;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Non-serialized runtime attachment for transient AI state (scan cache, replay, timers).
 * 不序列化的运行时 attachment，保存瞬时 AI 状态（扫描缓存、经验、计时器）。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, MaidEvasion.MOD_ID);

    public static final Supplier<AttachmentType<MaidRuntimeState>> RUNTIME =
            ATTACHMENT_TYPES.register("runtime", () -> AttachmentType.builder(MaidRuntimeState::new).build());

    private ModAttachments() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENT_TYPES.register(modBus);
    }
}
