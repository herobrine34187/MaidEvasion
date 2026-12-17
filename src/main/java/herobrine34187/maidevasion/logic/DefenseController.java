package herobrine34187.maidevasion.logic;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import herobrine34187.evasionandparrystunt.api.CombatApi;
import herobrine34187.maidevasion.ai.TinyDQN;
import herobrine34187.maidevasion.ai.TrainingService;
import herobrine34187.maidevasion.config.MaidEvasionConfig;
import herobrine34187.maidevasion.data.MaidEvasionData;
import herobrine34187.maidevasion.data.MaidEvasionDataKey;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.MaidRuntimeState.Transition;
import herobrine34187.maidevasion.state.ModAttachments;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-tick defence controller: 5-tick scan cache + per-tick cheap features + policy execution.
 * 每 tick 防御控制器：5 tick 扫描缓存 + 每 tick 廉价特征 + 策略执行。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class DefenseController {
    private DefenseController() {
    }

    public static MaidEvasionData getData(EntityMaid maid) {
        MaidEvasionData data = maid.getData(MaidEvasionDataKey.KEY);
        if (data == null) {
            data = maid.getOrCreateData(MaidEvasionDataKey.KEY, new MaidEvasionData());
        }
        return data;
    }

    public static boolean isDqnUsable(EntityMaid maid) {
        MaidEvasionData data = maid.getData(MaidEvasionDataKey.KEY);
        if (data == null) {
            return false;
        }
        MaidEvasionConfig cfg = MaidEvasionConfig.INSTANCE;
        return cfg.dqnEnabled.get() && (data.pretrained || data.updates >= cfg.minUpdatesForDqn.get());
    }

    public static void tick(ServerLevel level, EntityMaid maid, long now) {
        MaidEvasionConfig cfg = MaidEvasionConfig.INSTANCE;
        if (!cfg.enabled.get() || !maid.isAlive() || maid.level().isClientSide) {
            return;
        }
        Activity active = maid.getBrain().getActiveNonCoreActivity().orElse(null);
        MaidRuntimeState rt = maid.getData(ModAttachments.RUNTIME.get());
        if (active != Activity.WORK) {
            // Do not let a stale decision span a non-work activity. / 不让陈旧决策跨非工作活动生效。
            rt.hasLastDecision = false;
            rt.lastState = null;
            return;
        }
        IMaidTask task = maid.getTask();
        if (task != rt.lastTask) {
            rt.onTaskChanged(task);
        }
        TaskMode mode = TaskClassifier.classify(task);
        boolean eligible = mode != TaskMode.NONE || rt.nonCombatUnlocked;
        if (!eligible) {
            rt.clearCombat();
            return;
        }
        if (rt.lastScanTick < 0L || now - rt.lastScanTick >= cfg.scanIntervalTicks.get()) {
            try {
                ThreatScanner.scan(level, maid, rt, now);
                rt.lastScanTick = now;
            } catch (Throwable t) {
                // A broken scan must never crash the maid's brain tick. / 扫描异常不得导致女仆 brain tick 崩溃。
                rt.clearCombat();
            }
        }
        MaidEvasionData data = getData(maid);
        float[] trained = TrainingService.poll(maid.getUUID());
        if (trained != null) {
            if (trained.length == TinyDQN.WEIGHT_COUNT) {
                data.weights = trained;
                data.updates++;
            }
            rt.trainingInFlight = false;
        }

        float[] state = FeatureBuilder.build(level, maid, rt, now, mode);
        // Resolve pending AI-initiated attempts before choosing this tick's action; an attempt that ended
        // without its success signal gets a dedicated negative transition (attributed to that attempt's state/action).
        // 在选择本 tick 动作前结算待处理的 AI 尝试；未收到成功信号就结束的尝试追加一条绑定该尝试状态/动作的负向经验。
        // Added 2026-12-17:21-20 / 2026-12-17:21-20 新增。
        if (maid.isAlive()) {
            if (rt.parryAttemptActive && !CombatApi.isParryWindowOpen(maid)) {
                boolean succeeded = rt.parryAttemptSucceeded;
                rt.parryAttemptActive = false;
                if (!succeeded) {
                    addAttemptPenalty(rt, DefenseAction.PARRY, rt.parryAttemptState,
                            rt.parryAttemptCreditA, rt.parryAttemptCreditB,
                            cfg.penaltyFailedParry.get().floatValue(), state, data, cfg.maxReplaySize.get());
                }
                rt.parryAttemptSucceeded = false;
                rt.parryAttemptState = null;
            }
            if (rt.rollAttemptActive && !CombatApi.isActionActive(maid)) {
                boolean succeeded = rt.rollAttemptSucceeded;
                rt.rollAttemptActive = false;
                if (!succeeded) {
                    addAttemptPenalty(rt, DefenseAction.ROLL, rt.rollAttemptState,
                            rt.rollAttemptCreditA, rt.rollAttemptCreditB,
                            cfg.penaltyFailedRoll.get().floatValue(), state, data, cfg.maxReplaySize.get());
                }
                rt.rollAttemptSucceeded = false;
                rt.rollAttemptState = null;
            }
        }
        float reward = rt.takePendingReward();
        if (rt.hasLastDecision && rt.lastState != null) {
            if (rt.lastAction != DefenseAction.WAIT || reward != 0.0F) {
                rt.replay.add(new Transition(rt.lastState, rt.lastAction, reward, state, rt.lastCreditA, rt.lastCreditB));
                int maxReplay = cfg.maxReplaySize.get();
                while (rt.replay.size() > maxReplay) {
                    rt.replay.remove(0);
                }
            }
        }

        boolean dqnUsable = cfg.dqnEnabled.get() && (data.pretrained || data.updates >= cfg.minUpdatesForDqn.get());
        boolean[] allowed = new boolean[DefenseAction.COUNT];
        allowed[DefenseAction.WAIT] = true;
        if (rt.hostileCount > 0) {
            if (mode == TaskMode.MELEE) {
                allowed[DefenseAction.PARRY] = RulePolicy.parryAllowed(rt);
                allowed[DefenseAction.ROLL] = true;
            } else {
                allowed[DefenseAction.ROLL] = true;
            }
        }
        int action;
        if (dqnUsable) {
            action = TinyDQN.chooseAction(data.weights, state, allowed, cfg.epsilon.get().floatValue(), maid.getRandom().nextFloat());
        } else {
            // Rule fallback: gate actions by attack-precursor prediction so it does not spam while idle in combat.
            // 规则兜底：用攻击前兆预测门控动作，避免接敌但无攻击时不断开窗/翻滚。
            // Changed 2026-12-17:21-35 / 2026-12-17:21-35 变更。
            ThreatPredictor.Prediction prediction = mode == TaskMode.MELEE && rt.hostileCount > 0
                    ? ThreatPredictor.predict(level, maid, rt, now) : null;
            action = RulePolicy.choose(mode, rt, prediction, now);
        }

        int executed = DefenseAction.WAIT;
        if (action == DefenseAction.PARRY) {
            if (!CombatApi.isActionActive(maid) && !CombatApi.isParryWindowOpen(maid)) {
                if (CombatApi.openParryWindow(maid)) {
                    executed = DefenseAction.PARRY;
                } else if (!dqnUsable) {
                    // Rule step 3 false => step 4 always runs. / 规则第 3 步失败后第 4 步总会执行。
                    if (tryRoll(level, maid, rt)) {
                        executed = DefenseAction.ROLL;
                    }
                }
            }
        } else if (action == DefenseAction.ROLL) {
            if (tryRoll(level, maid, rt)) {
                executed = DefenseAction.ROLL;
            }
        }

        rt.lastState = state;
        rt.lastAction = executed;
        rt.hasLastDecision = true;
        float[] credits = rt.computeCredits();
        rt.lastCreditA = credits[0];
        rt.lastCreditB = credits[1];
        if (executed == DefenseAction.PARRY) {
            rt.parryAttemptActive = true;
            rt.parryAttemptSucceeded = false;
            rt.parryAttemptState = state.clone();
            rt.parryAttemptCreditA = credits[0];
            rt.parryAttemptCreditB = credits[1];
        } else if (executed == DefenseAction.ROLL) {
            rt.rollAttemptActive = true;
            rt.rollAttemptSucceeded = false;
            rt.rollAttemptState = state.clone();
            rt.rollAttemptCreditA = credits[0];
            rt.rollAttemptCreditB = credits[1];
        }

        if (cfg.trainingEnabled.get() && !rt.trainingInFlight
                && rt.replay.size() >= cfg.trainBatchSize.get()
                && (rt.lastTrainTick < 0L || now - rt.lastTrainTick >= 20L)) {
            // Consume the newest samples first so recent combat gets temporal credit priority.
            // 优先消费最新样本，让近期战斗获得更高的时间信用优先级。
            // Changed 2026-12-17:14-45 / 2026-12-17:14-45 变更。
            int count = Math.min(cfg.trainBatchSize.get(), rt.replay.size());
            int from = rt.replay.size() - count;
            List<Transition> batch = new ArrayList<>(rt.replay.subList(from, rt.replay.size()));
            rt.replay.subList(from, rt.replay.size()).clear();
            rt.trainingInFlight = true;
            rt.lastTrainTick = now;
            TrainingService.submit(maid.getUUID(), data.weights, batch,
                    cfg.learningRate.get().floatValue(), cfg.gamma.get().floatValue(), cfg.trainEpochs.get());
        }
        if (cfg.debug.get()) {
            herobrine34187.maidevasion.MaidEvasion.LOG.info(
                    "[MaidEvasion] maid={} mode={} hostiles={} action={} executed={} updates={} reward={}",
                    maid.getId(), mode, rt.hostileCount, action, executed, data.updates, reward);
        }
    }

    private static void addAttemptPenalty(MaidRuntimeState rt, int action, float[] attemptState,
                                          float creditA, float creditB, float penalty,
                                          float[] nextState, MaidEvasionData data, int maxReplaySize) {
        if (penalty <= 0.0F || attemptState == null || attemptState.length != TinyDQN.INPUT_DIM) {
            return;
        }
        rt.replay.add(new Transition(attemptState, action, -penalty, nextState, creditA, creditB));
        while (rt.replay.size() > maxReplaySize) {
            rt.replay.remove(0);
        }
        data.totalReward -= penalty;
    }

    private static boolean tryRoll(ServerLevel level, EntityMaid maid, MaidRuntimeState rt) {
        if (CombatApi.isActionActive(maid) || CombatApi.isParryWindowOpen(maid)) {
            return false;
        }
        Vec3 dir = DirectionPolicy.rollDirection(level, maid, rt);
        if (dir == null) {
            return false;
        }
        return CombatApi.startRoll(maid, dir, maid.getViewYRot(1.0F));
    }
}
