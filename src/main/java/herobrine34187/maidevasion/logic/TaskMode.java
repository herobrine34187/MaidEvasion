package herobrine34187.maidevasion.logic;

/**
 * Combat category of the maid's current task.
 * 女仆当前任务的战斗分类。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public enum TaskMode {
    /** Non-combat task: rolling is only allowed after taking non-player damage. / 非战斗任务：仅在受到非玩家伤害后允许翻滚。 */
    NONE,
    /** Melee attack task: rule / DQN may pick parry or roll. / 近战攻击任务：规则/DQN 可选弹反或翻滚。 */
    MELEE,
    /** Ranged / spell / gun task: roll only. / 远程/法术/枪械任务：仅翻滚。 */
    RANGED
}
