package herobrine34187.maidevasion.data;

import herobrine34187.maidevasion.ai.TinyDQN;

/**
 * Persistent per-maid AI data (weights / training counters). Server-only; never synced to clients.
 * 每女仆持久化的 AI 数据（权重/训练计数）。仅服务器保存，不同步到客户端。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class MaidEvasionData {
    public float[] weights;
    public int updates;
    public double totalReward;
    /**
     * True when weights came from the bundled trained default file and DQN may be used before online updates.
     * 权重来自 jar 内置已训练默认文件时为 true，可在在线更新次数达标前直接启用 DQN。
     * Added 2026-12-17:14-10 / 2026-12-17:14-10 新增。
     */
    public boolean pretrained;

    public MaidEvasionData() {
        this.weights = TinyDQN.defaultWeights();
        this.pretrained = TinyDQN.hasBundledDefaults();
    }
}
