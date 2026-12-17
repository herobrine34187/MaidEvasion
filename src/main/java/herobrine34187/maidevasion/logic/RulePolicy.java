package herobrine34187.maidevasion.logic;

import herobrine34187.maidevasion.state.MaidRuntimeState;

/**
 * Rule fallback for melee tasks (short-term 1v1 => try parry first, multi-enemy close => roll).
 * 近战任务的规则兜底（短期一对一先试弹反，多敌接近则翻滚）。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class RulePolicy {
    private RulePolicy() {
    }

    /** True when the earlier step may try a parry (fewer than 2 hostiles, or two enemies far enough apart by path). / 是否可先尝试弹反（少于2敌，或两名敌人路径差达到2格）。 */
    public static boolean parryAllowed(MaidRuntimeState rt) {
        if (rt.hostileCount <= 0) {
            return false;
        }
        if (rt.hostileCount < 2) {
            return true;
        }
        if (Double.isNaN(rt.rulePathA) || Double.isNaN(rt.rulePathB)) {
            return false;
        }
        // Second-nearest path distance minus nearest path distance >= 1 block => short-term 1v1.
        // 次近路径距离 − 最近路径距离 ≥ 1 格 => 短期一对一。
        // Changed 2026-12-17:14-45: threshold 2 -> 1. / 2026-12-17:14-45 变更：阈值 2 -> 1。
        return (rt.rulePathB - rt.rulePathA) >= 1.0D;
    }

    /**
     * Rule fallback gated by attack-precursor prediction: only act when the predicted hit is inside the
     * parry window (8 ticks, physical attack and parry allowed) or the roll judgment window (4 ticks).
     * 规则兜底由攻击前兆预测门控：只有预测命中落在弹反窗口（8 tick，物理且允许弹反）或翻滚判定帧（4 tick）内才出手。
     * Changed 2026-12-17:21-35 / 2026-12-17:21-35 变更。
     */
    public static int choose(TaskMode mode, MaidRuntimeState rt, ThreatPredictor.Prediction prediction, long now) {
        if (mode != TaskMode.MELEE || rt.hostileCount <= 0 || prediction == null) {
            return DefenseAction.WAIT;
        }
        long ticks = prediction.ticksUntil(now);
        if (ticks < 0L) {
            return DefenseAction.WAIT;
        }
        if (prediction.parryable && parryAllowed(rt) && ticks <= 8L) {
            return DefenseAction.PARRY;
        }
        if (ticks <= 4L) {
            return DefenseAction.ROLL;
        }
        return DefenseAction.WAIT;
    }

    public static int choose(TaskMode mode, MaidRuntimeState rt) {
        return choose(mode, rt, null, 0L);
    }
}
