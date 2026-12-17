package herobrine34187.maidevasion.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import herobrine34187.maidevasion.MaidEvasion;
import herobrine34187.maidevasion.logic.DefenseAction;
import herobrine34187.maidevasion.state.MaidRuntimeState.Transition;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Random;

/**
 * Tiny pure-Java DQN (2-slot feature MLP, 16 hidden units, 3 actions). Weights are plain float arrays.
 * 纯 Java 的微型 DQN（2 槽位特征 MLP，16 隐藏单元，3 动作），权重是普通 float 数组。
 *
 * <p>Created 2026-12-17:00-30.
 * <p>2026-12-17:00-30 创建。
 */
public final class TinyDQN {
    public static final int SLOT_COUNT = 2;
    // Slot 17 added 2026-12-17: last same-kind attack interval ticks (default 20). / 2026-12-17 新增槽位 17：同种攻击间隔 tick（默认 20）。
    public static final int SLOT_DIM = 18;
    public static final int GLOBAL_DIM = 7;
    public static final int INPUT_DIM = SLOT_COUNT * SLOT_DIM + GLOBAL_DIM;
    public static final int HIDDEN = 16;
    public static final int ACTIONS = DefenseAction.COUNT;

    private static final int W1_START = 0;
    private static final int W1_SIZE = HIDDEN * INPUT_DIM;
    private static final int B1_START = W1_START + W1_SIZE;
    private static final int W2_START = B1_START + HIDDEN;
    private static final int W2_SIZE = ACTIONS * HIDDEN;
    private static final int B2_START = W2_START + W2_SIZE;
    public static final int WEIGHT_COUNT = B2_START + ACTIONS;

    private TinyDQN() {
    }

    /**
     * Classpath location of the bundled trained default weights (the JSON produced by /maidevasion export).
     * 随 jar 打包的已训练默认权重路径（即 /maidevasion export 输出的 JSON）。
     * Added 2026-12-17:14-10 / 2026-12-17:14-10 新增。
     */
    private static final String DEFAULT_WEIGHTS_RESOURCE = "/data/maidevasion/default_weights.json";
    private static float[] bundledDefaults;
    private static boolean bundledDefaultsLoaded;
    private static boolean bundledDefaultsAvailable;

    /**
     * Whether a valid default weights file was loaded from the mod jar resources (developer-packaged data file).
     * 是否成功从模组 jar 资源（开发者打包进 data 目录的数据文件）加载了有效的默认权重文件。
     */
    public static synchronized boolean hasBundledDefaults() {
        ensureBundledDefaults();
        return bundledDefaultsAvailable;
    }

    /**
     * Default weights: bundled trained JSON if present and valid, otherwise deterministic random initialisation.
     * 默认权重：存在且有效时使用 jar 内置的训练结果 JSON，否则使用确定性的随机初始化。
     * Changed 2026-12-17:14-10 / 2026-12-17:14-10 变更。
     */
    public static float[] defaultWeights() {
        ensureBundledDefaults();
        if (bundledDefaultsAvailable && bundledDefaults != null) {
            return bundledDefaults.clone();
        }
        return fallbackDefaultWeights();
    }

    private static synchronized void ensureBundledDefaults() {
        if (bundledDefaultsLoaded) {
            return;
        }
        bundledDefaultsLoaded = true;

        // Source-level data file packaged under src/main/resources/data/maidevasion/default_weights.json.
        // 源码级数据文件：放在 src/main/resources/data/maidevasion/default_weights.json 并随 jar 打包。
        // Changed 2026-12-17:14-20 / 2026-12-17:14-20 变更。
        try (InputStream in = TinyDQN.class.getResourceAsStream(DEFAULT_WEIGHTS_RESOURCE)) {
            if (in == null) {
                MaidEvasion.LOG.info("[MaidEvasion] no packaged default weights resource, using fallback initialisation");
                return;
            }
            if (!loadWeights(in, "jar:" + DEFAULT_WEIGHTS_RESOURCE)) {
                MaidEvasion.LOG.warn("[MaidEvasion] packaged default weights invalid, using fallback initialisation");
            }
        } catch (IOException e) {
            MaidEvasion.LOG.warn("[MaidEvasion] failed to read packaged default weights resource", e);
        }
    }

    private static boolean loadWeights(InputStream in, String sourceName) {
        try {
            JsonElement parsed = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                MaidEvasion.LOG.warn("[MaidEvasion] default weights {} are not a JSON object", sourceName);
                return false;
            }
            JsonObject root = parsed.getAsJsonObject();
            if (root.has("model") && root.get("model").isJsonObject()) {
                JsonObject model = root.getAsJsonObject("model");
                if ((model.has("weight_count") && model.get("weight_count").getAsInt() != WEIGHT_COUNT)
                        || (model.has("input_dim") && model.get("input_dim").getAsInt() != INPUT_DIM)
                        || (model.has("hidden") && model.get("hidden").getAsInt() != HIDDEN)
                        || (model.has("actions") && model.get("actions").getAsInt() != ACTIONS)) {
                    MaidEvasion.LOG.warn("[MaidEvasion] default weights {} model dimensions do not match this build", sourceName);
                    return false;
                }
            }
            JsonElement weightsElement = root.get("weights");
            if (weightsElement == null || !weightsElement.isJsonArray()) {
                MaidEvasion.LOG.warn("[MaidEvasion] default weights {} missing 'weights' array", sourceName);
                return false;
            }
            JsonArray arr = weightsElement.getAsJsonArray();
            if (arr.size() != WEIGHT_COUNT) {
                MaidEvasion.LOG.warn("[MaidEvasion] default weights {} size {} != {}", sourceName, arr.size(), WEIGHT_COUNT);
                return false;
            }
            float[] w = new float[WEIGHT_COUNT];
            for (int i = 0; i < WEIGHT_COUNT; i++) {
                float value = arr.get(i).getAsFloat();
                if (!Float.isFinite(value)) {
                    MaidEvasion.LOG.warn("[MaidEvasion] default weights {} contain non-finite value at {}", sourceName, i);
                    return false;
                }
                w[i] = value;
            }
            bundledDefaults = w;
            bundledDefaultsAvailable = true;
            MaidEvasion.LOG.info("[MaidEvasion] loaded default weights from {}", sourceName);
            return true;
        } catch (Throwable t) {
            MaidEvasion.LOG.warn("[MaidEvasion] failed to parse default weights {}", sourceName, t);
            return false;
        }
    }

    /** Deterministic random initialisation used when no trained default weights are bundled. / 无内置训练结果时的确定性随机初始化。 */
    private static float[] fallbackDefaultWeights() {
        float[] w = new float[WEIGHT_COUNT];
        Random random = new Random(20261217L);
        float limit = (float) Math.sqrt(6.0D / (INPUT_DIM + HIDDEN));
        for (int i = 0; i < W1_SIZE; i++) {
            w[W1_START + i] = (random.nextFloat() * 2.0F - 1.0F) * limit;
        }
        for (int i = 0; i < B1_START + HIDDEN; i++) {
            if (i >= B1_START) {
                w[i] = 0.0F;
            }
        }
        for (int i = 0; i < W2_SIZE; i++) {
            w[W2_START + i] = (random.nextFloat() * 2.0F - 1.0F) * 0.02F;
        }
        // Slight bias toward WAIT before training. / 训练前略微偏向“等待”。
        w[B2_START + DefenseAction.WAIT] = 0.05F;
        w[B2_START + DefenseAction.PARRY] = 0.0F;
        w[B2_START + DefenseAction.ROLL] = 0.0F;
        return w;
    }

    public static float[] forwardQ(float[] weights, float[] input) {
        float[] hidden = new float[HIDDEN];
        forwardHidden(weights, input, hidden);
        float[] q = new float[ACTIONS];
        forwardOutput(weights, hidden, q);
        return q;
    }

    private static void forwardHidden(float[] w, float[] input, float[] hidden) {
        for (int h = 0; h < HIDDEN; h++) {
            float sum = w[B1_START + h];
            int row = W1_START + h * INPUT_DIM;
            for (int j = 0; j < INPUT_DIM; j++) {
                sum += w[row + j] * input[j];
            }
            hidden[h] = Math.max(0.0F, sum);
        }
    }

    private static void forwardOutput(float[] w, float[] hidden, float[] q) {
        for (int a = 0; a < ACTIONS; a++) {
            float sum = w[B2_START + a];
            int row = W2_START + a * HIDDEN;
            for (int h = 0; h < HIDDEN; h++) {
                sum += w[row + h] * hidden[h];
            }
            q[a] = sum;
        }
    }

    /**
     * Masked greedy choice with optional epsilon exploration.
     * 带动作掩码的贪心选择，可选 epsilon 探索。
     */
    public static int chooseAction(float[] weights, float[] input, boolean[] allowed, float epsilon, float random01) {
        int allowedCount = 0;
        int fallback = DefenseAction.WAIT;
        if (allowed != null) {
            for (int a = 0; a < ACTIONS; a++) {
                if (a < allowed.length && allowed[a]) {
                    allowedCount++;
                    if (fallback == DefenseAction.WAIT && !allowed[DefenseAction.WAIT]) {
                        fallback = a;
                    }
                }
            }
            if (allowedCount == 0) {
                return DefenseAction.WAIT;
            }
            if (epsilon > 0.0F && random01 < epsilon) {
                int pick = (int) (random01 * 100000.0F / Math.max(1.0F, epsilon)) % allowedCount;
                for (int a = 0; a < ACTIONS; a++) {
                    if (a < allowed.length && allowed[a]) {
                        if (pick-- == 0) {
                            return a;
                        }
                    }
                }
            }
        }
        float[] q = forwardQ(weights, input);
        int best = -1;
        float bestValue = Float.NEGATIVE_INFINITY;
        for (int a = 0; a < ACTIONS; a++) {
            if (allowed != null && (a >= allowed.length || !allowed[a])) {
                continue;
            }
            if (q[a] > bestValue) {
                bestValue = q[a];
                best = a;
            }
        }
        return best >= 0 ? best : fallback;
    }

    /**
     * One asynchronous training pass. Returns a new weights array; inputs are not mutated.
     * 一次异步训练。返回新的权重数组；不修改传入数组。
     */
    public static float[] trainBatch(float[] baseWeights, List<Transition> samples, float learningRate,
                                     float gamma, int epochs, float defaultCreditA, float defaultCreditB) {
        float[] w = baseWeights.clone();
        int sampleCount = samples.size();
        for (int epoch = 0; epoch < epochs; epoch++) {
            for (int sampleIndex = 0; sampleIndex < sampleCount; sampleIndex++) {
                Transition sample = samples.get(sampleIndex);
                if (sample.state == null || sample.state.length != INPUT_DIM) {
                    continue;
                }
                float[] hidden = new float[HIDDEN];
                float[] pre = new float[HIDDEN];
                forwardHiddenWithPre(w, sample.state, hidden, pre);
                float[] q = new float[ACTIONS];
                forwardOutput(w, hidden, q);

                float target = sample.reward;
                if (sample.nextState != null && sample.nextState.length == INPUT_DIM) {
                    float[] nextQ = forwardQ(w, sample.nextState);
                    float maxNext = nextQ[0];
                    for (int a = 1; a < ACTIONS; a++) {
                        if (nextQ[a] > maxNext) {
                            maxNext = nextQ[a];
                        }
                    }
                    target += gamma * maxNext;
                }
                int action = Math.max(0, Math.min(ACTIONS - 1, sample.action));
                float delta = q[action] - target;
                if (!Float.isFinite(delta)) {
                    continue;
                }
                // Small Huber-like clamp keeps early updates stable. / 轻度截断保持早期训练稳定。
                delta = Math.max(-5.0F, Math.min(5.0F, delta));
                // Temporal credit: newest sample in the chronological batch gets weight 1.0, oldest 0.25.
                // 时间信用：按时间顺序排列的批次中最新样本权重 1.0，最旧样本 0.25。
                // Added 2026-12-17:14-45 / 2026-12-17:14-45 新增。
                float recency = sampleCount <= 1 ? 1.0F : 0.25F + 0.75F * (sampleIndex / (float) (sampleCount - 1));
                delta *= recency;

                float[] dHidden = new float[HIDDEN];
                for (int h = 0; h < HIDDEN; h++) {
                    int idx = W2_START + action * HIDDEN + h;
                    float oldWeight = w[idx];
                    dHidden[h] = pre[h] > 0.0F ? delta * oldWeight : 0.0F;
                    w[idx] = oldWeight - learningRate * delta * hidden[h];
                }
                w[B2_START + action] = w[B2_START + action] - learningRate * delta;
                float creditA = sample.creditA;
                float creditB = sample.creditB;
                if (!Float.isFinite(creditA) || creditA < 0.0F) {
                    creditA = defaultCreditA;
                }
                if (!Float.isFinite(creditB) || creditB < 0.0F) {
                    creditB = defaultCreditB;
                }
                float biasCredit = (creditA + creditB) * 0.5F;
                for (int h = 0; h < HIDDEN; h++) {
                    if (dHidden[h] == 0.0F) {
                        continue;
                    }
                    w[B1_START + h] = w[B1_START + h] - learningRate * dHidden[h] * biasCredit;
                    int row = W1_START + h * INPUT_DIM;
                    for (int j = 0; j < INPUT_DIM; j++) {
                        float credit = 1.0F;
                        if (j < SLOT_DIM) {
                            credit = creditA;
                        } else if (j < SLOT_COUNT * SLOT_DIM) {
                            credit = creditB;
                        }
                        float grad = dHidden[h] * sample.state[j] * credit;
                        w[row + j] = clampFinite(w[row + j] - learningRate * grad);
                    }
                }
            }
        }
        return w;
    }

    private static void forwardHiddenWithPre(float[] w, float[] input, float[] hidden, float[] pre) {
        for (int h = 0; h < HIDDEN; h++) {
            float sum = w[B1_START + h];
            int row = W1_START + h * INPUT_DIM;
            for (int j = 0; j < INPUT_DIM; j++) {
                sum += w[row + j] * input[j];
            }
            pre[h] = sum;
            hidden[h] = Math.max(0.0F, sum);
        }
    }

    private static float clampFinite(float v) {
        if (!Float.isFinite(v)) {
            return 0.0F;
        }
        return Math.max(-20.0F, Math.min(20.0F, v));
    }
}
