package herobrine34187.maidevasion.ai;

import herobrine34187.maidevasion.MaidEvasion;
import herobrine34187.maidevasion.state.MaidRuntimeState.Transition;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Single background worker for post-combat training. Workers only touch immutable copies and float arrays;
 * entities, levels, NBT and P2 state are never accessed off the server thread.
 * 战后训练的单后台线程。后台只处理不可变副本与 float 数组，绝不跨线程访问实体、世界、NBT 或 P2 状态。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class TrainingService {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "maidevasion-trainer");
        t.setDaemon(true);
        return t;
    });
    private static final ConcurrentHashMap<UUID, float[]> RESULTS = new ConcurrentHashMap<>();

    private TrainingService() {
    }

    public static void submit(UUID maidId, float[] weights, List<Transition> samples, float lr, float gamma, int epochs) {
        if (maidId == null || weights == null || weights.length != TinyDQN.WEIGHT_COUNT || samples == null || samples.isEmpty()) {
            return;
        }
        float[] weightsCopy = weights.clone();
        List<Transition> samplesCopy = new ArrayList<>(samples.size());
        for (Transition t : samples) {
            if (t == null || t.state == null) {
                continue;
            }
            samplesCopy.add(new Transition(
                    t.state.clone(),
                    t.action,
                    t.reward,
                    t.nextState == null ? null : t.nextState.clone(),
                    t.creditA,
                    t.creditB
            ));
        }
        if (samplesCopy.isEmpty()) {
            return;
        }
        final float defaultCredit = 0.5F;
        WORKER.execute(() -> {
            try {
                float[] updated = TinyDQN.trainBatch(weightsCopy, samplesCopy, lr, gamma, epochs, defaultCredit, defaultCredit);
                RESULTS.put(maidId, updated);
            } catch (Throwable t) {
                MaidEvasion.LOG.error("[MaidEvasion] async training failed", t);
                // Return the unchanged weights so the main thread can clear its in-flight flag.
                // 返回未修改的权重，让主线程能清除 in-flight 标记。
                RESULTS.put(maidId, weightsCopy);
            }
        });
    }

    /** Must be called on the server thread; returns null when nothing is ready. / 必须在主线程调用；无结果时返回 null。 */
    public static float[] poll(UUID maidId) {
        if (maidId == null) {
            return null;
        }
        return RESULTS.remove(maidId);
    }

    public static void shutdown() {
        WORKER.shutdown();
        try {
            WORKER.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
