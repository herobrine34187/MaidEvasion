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

    public static int choose(TaskMode mode, MaidRuntimeState rt) {
        if (mode != TaskMode.MELEE || rt.hostileCount <= 0) {
            return DefenseAction.WAIT;
        }
        return parryAllowed(rt) ? DefenseAction.PARRY : DefenseAction.ROLL;
    }
}
