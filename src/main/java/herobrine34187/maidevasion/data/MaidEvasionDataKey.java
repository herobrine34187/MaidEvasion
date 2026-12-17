package herobrine34187.maidevasion.data;

import com.github.tartaricacid.touhoulittlemaid.api.entity.data.TaskDataKey;
import herobrine34187.maidevasion.MaidEvasion;
import herobrine34187.maidevasion.ai.TinyDQN;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * TLM TaskDataKey carrying {@link MaidEvasionData} in the maid's NBT.
 * 以 TLM TaskDataKey 把 {@link MaidEvasionData} 存入女仆 NBT。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class MaidEvasionDataKey implements TaskDataKey<MaidEvasionData> {
    public static final MaidEvasionDataKey KEY = new MaidEvasionDataKey();
    private static final ResourceLocation ID = MaidEvasion.rl("evasion_data");
    private static final String TAG_VERSION = "version";
    private static final String TAG_WEIGHTS = "weights";
    private static final String TAG_UPDATES = "updates";
    private static final String TAG_TOTAL_REWARD = "total_reward";
    private static final String TAG_PRETRAINED = "pretrained";
    private static final int FORMAT_VERSION = 1;

    private MaidEvasionDataKey() {
    }

    @Override
    public ResourceLocation getKey() {
        return ID;
    }

    @Override
    public CompoundTag writeSaveData(MaidEvasionData data) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_VERSION, FORMAT_VERSION);
        tag.putInt(TAG_UPDATES, data.updates);
        tag.putDouble(TAG_TOTAL_REWARD, data.totalReward);
        tag.putBoolean(TAG_PRETRAINED, data.pretrained);
        float[] weights = data.weights;
        if (weights == null || weights.length != TinyDQN.WEIGHT_COUNT) {
            weights = TinyDQN.defaultWeights();
        }
        int[] raw = new int[weights.length];
        for (int i = 0; i < weights.length; i++) {
            raw[i] = Float.floatToRawIntBits(weights[i]);
        }
        tag.putIntArray(TAG_WEIGHTS, raw);
        return tag;
    }

    @Override
    public MaidEvasionData readSaveData(CompoundTag compound) {
        MaidEvasionData data = new MaidEvasionData();
        try {
            if (compound.getInt(TAG_VERSION) != FORMAT_VERSION) {
                return data;
            }
            int[] raw = compound.getIntArray(TAG_WEIGHTS);
            if (raw.length == TinyDQN.WEIGHT_COUNT) {
                float[] weights = new float[raw.length];
                boolean finite = true;
                for (int i = 0; i < raw.length; i++) {
                    weights[i] = Float.intBitsToFloat(raw[i]);
                    if (!Float.isFinite(weights[i])) {
                        finite = false;
                        break;
                    }
                }
                if (finite) {
                    data.weights = weights;
                }
            }
            data.updates = Math.max(0, compound.getInt(TAG_UPDATES));
            double reward = compound.getDouble(TAG_TOTAL_REWARD);
            data.totalReward = Double.isFinite(reward) ? reward : 0.0D;
            data.pretrained = compound.getBoolean(TAG_PRETRAINED);
        } catch (RuntimeException e) {
            // Corrupt per-maid data falls back to defaults instead of breaking the entity save.
            // 损坏的女仆数据回退到默认值，避免破坏实体存档。
            MaidEvasion.LOG.warn("[MaidEvasion] failed to read maid evasion data, using defaults", e);
        }
        return data;
    }

    @Override
    public CompoundTag writeSyncData(MaidEvasionData data) {
        // Weights are server-only: keep the synced tag empty.
        // 权重仅服务器使用：同步标签保持为空。
        return new CompoundTag();
    }

    @Override
    public MaidEvasionData readSyncData(CompoundTag compound) {
        // Never return null: TLM wraps the result with Optional.of.
        // 不能返回 null：TLM 会直接用 Optional.of 包装。
        return new MaidEvasionData();
    }
}
