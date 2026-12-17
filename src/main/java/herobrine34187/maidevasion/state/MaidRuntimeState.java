package herobrine34187.maidevasion.state;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Transient per-maid runtime state; never saved to disk.
 * 每女仆的瞬时运行时状态；不写入存档。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class MaidRuntimeState {
    public long lastScanTick = Long.MIN_VALUE;
    /** The two DQN input slots (path-nearest hostiles from the last scan). / 两个 DQN 输入槽位（上次扫描按路径最近的两名敌人）。 */
    public final ThreatSlot[] slots = new ThreatSlot[]{new ThreatSlot(), new ThreatSlot()};
    /** Hostiles targeting the maid inside the scan cube. / 扫描立方体内以女仆为目标的敌人数量。 */
    public int hostileCount;
    /** Straight-line nearest/second nearest (melee rule step 5) with their path distances. / 直线最近/次近（近战规则第 5 步）及其路径距离。 */
    public UUID ruleA;
    public UUID ruleB;
    /** First five straight-nearest hostile UUIDs from the last scan (top candidates for rule prediction). / 上次扫描直线最近的前五名敌人 UUID。 */
    public final UUID[] topCandidates = new UUID[5];
    public double rulePathA = Double.NaN;
    public double rulePathB = Double.NaN;
    /** Long-term per-enemy history (keyed by enemy UUID). / 按敌人 UUID 记录的长期历史。 */
    public final Map<UUID, MobTrack> tracks = new HashMap<>();
    public IMaidTask lastTask;
    public boolean nonCombatUnlocked;
    public UUID pendingAttackSourceId;
    public float pendingReward;
    public boolean hasLastDecision;
    public float[] lastState;
    public int lastAction;
    public float lastCreditA = 0.5F;
    public float lastCreditB = 0.5F;
    public final List<Transition> replay = new ArrayList<>();
    public boolean trainingInFlight;
    public long lastTrainTick = Long.MIN_VALUE;
    // Pending AI-initiated attempts for failed-attempt penalties. / AI 发起的待结算尝试（用于失败惩罚）。
    // Added 2026-12-17:21-20 / 2026-12-17:21-20 新增。
    public boolean parryAttemptActive;
    public boolean parryAttemptSucceeded;
    public float[] parryAttemptState;
    public float parryAttemptCreditA = 0.5F;
    public float parryAttemptCreditB = 0.5F;
    public boolean rollAttemptActive;
    public boolean rollAttemptSucceeded;
    public float[] rollAttemptState;
    public float rollAttemptCreditA = 0.5F;
    public float rollAttemptCreditB = 0.5F;

    public MobTrack track(UUID id) {
        return tracks.computeIfAbsent(id, k -> new MobTrack());
    }

    public void clearCombat() {
        for (ThreatSlot slot : slots) {
            slot.clear();
        }
        hostileCount = 0;
        ruleA = null;
        ruleB = null;
        rulePathA = Double.NaN;
        rulePathB = Double.NaN;
        java.util.Arrays.fill(topCandidates, null);
        hasLastDecision = false;
        lastState = null;
        lastAction = 0;
        pendingReward = 0.0F;
        pendingAttackSourceId = null;
        parryAttemptActive = false;
        parryAttemptSucceeded = false;
        parryAttemptState = null;
        rollAttemptActive = false;
        rollAttemptSucceeded = false;
        rollAttemptState = null;
    }

    public void onTaskChanged(IMaidTask newTask) {
        lastTask = newTask;
        clearCombat();
        tracks.clear();
        nonCombatUnlocked = false;
        replay.clear();
        trainingInFlight = false;
    }

    public float takePendingReward() {
        float r = pendingReward;
        pendingReward = 0.0F;
        return r;
    }

    public void addReward(float reward) {
        if (Float.isFinite(reward)) {
            pendingReward += reward;
        }
    }

    public boolean isSlotEnemy(UUID id) {
        if (id == null) {
            return false;
        }
        return id.equals(slots[0].uuid) || id.equals(slots[1].uuid);
    }

    /**
     * Credit weights: each enemy's path distance over the sum of both path distances.
     * 信用权重：各敌人的路程除以两者路程之和（刻意让更远敌人权重更大，以引导把两名敌人拉开）。
     */
    public float[] computeCredits() {
        ThreatSlot a = slots[0];
        ThreatSlot b = slots[1];
        boolean pa = a.present();
        boolean pb = b.present();
        if (pa && pb) {
            double da = a.effectiveDistance();
            double db = b.effectiveDistance();
            double sum = da + db;
            if (sum <= 1.0E-6D) {
                return new float[]{0.5F, 0.5F};
            }
            return new float[]{(float) (da / sum), (float) (db / sum)};
        }
        if (pa) {
            return new float[]{1.0F, 0.0F};
        }
        if (pb) {
            return new float[]{0.0F, 1.0F};
        }
        return new float[]{0.5F, 0.5F};
    }

    /** One DQN input slot. / 一个 DQN 输入槽位。 */
    public static final class ThreatSlot {
        public UUID uuid;
        public int entityId = -1;
        public double straightDist;
        public double pathDist;
        public boolean hasPath;

        public boolean present() {
            return uuid != null;
        }

        public double effectiveDistance() {
            return hasPath && pathDist > 0.0D ? pathDist : straightDist;
        }

        public void set(UUID uuid, int entityId, double straightDist, double pathDist, boolean hasPath) {
            this.uuid = uuid;
            this.entityId = entityId;
            this.straightDist = straightDist;
            this.pathDist = pathDist;
            this.hasPath = hasPath;
        }

        public void clear() {
            uuid = null;
            entityId = -1;
            straightDist = 0.0D;
            pathDist = 0.0D;
            hasPath = false;
        }
    }

    /** Per-enemy history. / 单个敌人的历史记录。 */
    public static final class MobTrack {
        public long lastDamageTick = -1L;
        public long lastDefendedTick = -1L;
        /** Last observed incoming damage kind (0 unknown, 1 melee, 2 arrow, 3 trident, 4 projectile, 5 magic, 6 explosion, 7 other). */
        /** 最近观察到的来袭伤害类型（0 未知，1 近战，2 箭，3 三叉戟，4 投射物，5 法术，6 爆炸，7 其他）。 */
        public int lastAttackKind;
        public long lastSeenTick = -1L;
        /** Tick of the last incoming attack event from this mob (even if dodged). / 该怪上次来袭攻击事件的 tick（即使被闪避也记录）。 */
        public long lastAttackEventTick = -1L;
        /** Attack kind of the last incoming attack event. / 上次来袭攻击事件的类型。 */
        public int lastAttackEventKind = 0;
        /** Tick interval between two consecutive same-kind attacks from this mob; default 20. / 该怪连续两次同种攻击间的 tick 差值；默认 20。 */
        public int sameAttackIntervalTicks = 20;
        /** Continuous melee-range latch for first-contact prediction (true while inside melee range). / 近战范围连续锁存（在范围内时为 true）。 */
        public boolean inMeleeRange;
    }

    /** One DQN transition (state, action, reward, next state) with per-slot credit weights. / 一条 DQN 经验，带槽位信用权重。 */
    public static final class Transition {
        public final float[] state;
        public final int action;
        public final float reward;
        public final float[] nextState;
        public final float creditA;
        public final float creditB;

        public Transition(float[] state, int action, float reward, float[] nextState, float creditA, float creditB) {
            this.state = state;
            this.action = action;
            this.reward = reward;
            this.nextState = nextState;
            this.creditA = creditA;
            this.creditB = creditB;
        }
    }
}
