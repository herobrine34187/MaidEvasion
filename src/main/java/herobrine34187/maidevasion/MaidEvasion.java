package herobrine34187.maidevasion;

import com.mojang.logging.LogUtils;
import herobrine34187.maidevasion.command.MaidEvasionCommands;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import herobrine34187.maidevasion.event.EvasionEvents;
import herobrine34187.maidevasion.state.ModAttachments;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.slf4j.Logger;

/**
 * MaidEvasion (P3): maid defence AI addon for Touhou Little Maid backed by EvasionAndParryStunt.
 * MaidEvasion（P3）：面向车万女仆的防御 AI 附属，玩法全部委托给 EvasionAndParryStunt。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
@Mod(MaidEvasion.MOD_ID)
public final class MaidEvasion {
    public static final String MOD_ID = "maidevasion";
    public static final Logger LOG = LogUtils.getLogger();

    public MaidEvasion(IEventBus modBus, ModContainer container) {
        ModAttachments.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, MaidEvasionConfig.SPEC);

        // Record attack metadata and run the reactive fallback after addon HIGHEST cancellations, before P1/P2.
        // 在附属 HIGHEST 取消之后、P1/P2 之前记录攻击元数据并执行反应式兜底。
        // Created 2026-12-17:00-30.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, false, LivingIncomingDamageEvent.class, EvasionEvents::onIncomingDamage);
        // Observe final applied damage for reward / non-combat unlock.
        // 观察最终生效的伤害，用于奖励与非战斗解锁。
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Post.class, EvasionEvents::onLivingDamagePost);
        // Observe P1 success signals (dodge/parry) for reward and per-enemy defence timestamps.
        // 监听 P1 成功信号（闪避/弹反），用于奖励与按敌人记录防御时间。
        NeoForge.EVENT_BUS.addListener(herobrine34187.evasionstuntcore.api.event.StuntSignalEvent.class, EvasionEvents::onStuntSignal);
        // Export trained DQN parameters as JSON. / 导出训练后的 DQN 参数为 JSON。
        // Added 2026-12-17:14-05 / 2026-12-17:14-05 新增。
        NeoForge.EVENT_BUS.addListener(MaidEvasionCommands::register);

        LOG.info("[MaidEvasion] loaded (mod id '{}')", MOD_ID);
    }

    /** Namespaced id inside this mod. / 本模组命名空间下的 id。 */
    public static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
