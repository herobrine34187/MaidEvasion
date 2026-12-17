package herobrine34187.maidevasion.config;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

/**
 * Common config of P3. All gameplay numbers stay in P2; these only tune the AI side.
 * P3 通用配置。玩法数值留在 P2，这里只调 AI 侧参数。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class MaidEvasionConfig {
    public static final ModConfigSpec SPEC;
    public static final MaidEvasionConfig INSTANCE;

    static {
        Pair<MaidEvasionConfig, ModConfigSpec> pair = new ModConfigSpec.Builder().configure(MaidEvasionConfig::new);
        INSTANCE = pair.getLeft();
        SPEC = pair.getRight();
    }

    public final ModConfigSpec.BooleanValue enabled;
    public final ModConfigSpec.IntValue scanIntervalTicks;
    public final ModConfigSpec.IntValue scanRange;
    public final ModConfigSpec.IntValue behaviorPriority;
    public final ModConfigSpec.BooleanValue dqnEnabled;
    public final ModConfigSpec.IntValue minUpdatesForDqn;
    public final ModConfigSpec.DoubleValue epsilon;
    public final ModConfigSpec.BooleanValue trainingEnabled;
    public final ModConfigSpec.IntValue trainBatchSize;
    public final ModConfigSpec.IntValue trainEpochs;
    public final ModConfigSpec.DoubleValue learningRate;
    public final ModConfigSpec.DoubleValue gamma;
    public final ModConfigSpec.IntValue maxReplaySize;
    public final ModConfigSpec.DoubleValue rewardSuccess;
    public final ModConfigSpec.DoubleValue penaltyDamage;
    public final ModConfigSpec.DoubleValue penaltyFailedParry;
    public final ModConfigSpec.DoubleValue penaltyFailedRoll;
    public final ModConfigSpec.BooleanValue reactiveDodgeFallback;
    public final ModConfigSpec.BooleanValue debug;

    private MaidEvasionConfig(ModConfigSpec.Builder b) {
        b.comment("Maid Evasion AI").comment("女仆闪避 AI").push("ai");
        enabled = b.comment("Enable the defence AI.").comment("是否启用防御 AI。").define("enabled", true);
        scanIntervalTicks = b.comment("Ticks between expensive hostile scans.").comment("昂贵敌对扫描的间隔 tick。")
                .defineInRange("scan_interval_ticks", 4, 1, 200);
        scanRange = b.comment("Cube side length for hostile scans, in blocks.").comment("敌对扫描立方体边长（格）。")
                .defineInRange("scan_range", 20, 2, 64);
        behaviorPriority = b.comment("Priority of the injected Work behavior (smaller = tried earlier).")
                .comment("注入 WORK 行为的优先级（越小越先）。")
                .defineInRange("behavior_priority", 1, 0, 98);
        b.pop();

        b.comment("Policy").comment("策略").push("policy");
        dqnEnabled = b.comment("Enable Tiny DQN once enough updates are available.")
                .comment("有足够训练更新后是否启用 Tiny DQN。").define("dqn_enabled", true);
        minUpdatesForDqn = b.comment("Minimum completed training updates before DQN replaces the rule fallback.")
                .comment("DQN 取代规则兜底前所需的最少训练更新次数。")
                .defineInRange("min_updates_for_dqn", 8, 0, 100000);
        epsilon = b.comment("Exploration rate while using DQN (training only; set 0 for pure greed).")
                .comment("使用 DQN 时的探索率（仅训练需要，纯贪心设 0）。")
                .defineInRange("epsilon", 0.05, 0.0, 1.0);
        rewardSuccess = b.comment("Reward for a successful dodge/parry.").comment("成功闪避/弹反的奖励。")
                .defineInRange("reward_success", 1.0, 0.0, 100.0);
        penaltyDamage = b.comment("Penalty (positive number) when a slot enemy's hit lands.")
                .comment("槽位内敌人命中时扣除的惩罚（填正数）。")
                .defineInRange("penalty_damage", 1.0, 0.0, 100.0);
        // Added 2026-12-17:21-20 / 2026-12-17:21-20 新增。
        penaltyFailedParry = b.comment("Penalty when a parry window opened by the AI closes without a successful parry.")
                .comment("AI 开启的弹反窗口关闭且未成功弹反时的惩罚。")
                .defineInRange("penalty_failed_parry", 0.5, 0.0, 100.0);
        penaltyFailedRoll = b.comment("Penalty when an AI-started roll ends without converting into a dodge (kept small).")
                .comment("AI 发起的翻滚未转为闪避结束时的小额惩罚（刻意低于弹反）。")
                .defineInRange("penalty_failed_roll", 0.1, 0.0, 100.0);
        reactiveDodgeFallback = b.comment("If DQN is not active, try a roll on incoming living damage for ranged/non-combat maids.")
                .comment("DQN 未启用时，远程/非战斗女仆在受到活体来袭伤害瞬间尝试翻滚兜底。")
                .define("reactive_dodge_fallback", true);
        b.pop();

        b.comment("Training").comment("训练").push("training");
        trainingEnabled = b.comment("Enable asynchronous post-combat training.").comment("是否启用战后异步训练。")
                .define("enabled", true);
        trainBatchSize = b.comment("Replay samples consumed per training job.").comment("每次训练任务消耗的经验样本数。")
                .defineInRange("batch_size", 16, 1, 256);
        trainEpochs = b.comment("SGD epochs per training job.").comment("每次训练任务的 SGD epoch 数。")
                .defineInRange("epochs", 1, 1, 10);
        learningRate = b.comment("SGD learning rate.").comment("SGD 学习率。")
                .defineInRange("learning_rate", 0.01, 0.000001, 1.0);
        gamma = b.comment("DQN discount factor.").comment("DQN 折扣因子。")
                .defineInRange("gamma", 0.9, 0.0, 0.999);
        maxReplaySize = b.comment("Max replay transitions kept per maid.").comment("每个女仆保留的最大经验条数。")
                .defineInRange("max_replay_size", 128, 16, 2048);
        b.pop();

        debug = b.comment("Debug logging.").comment("调试日志。").define("debug", false);
    }
}
