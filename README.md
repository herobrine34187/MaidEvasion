# MaidEvasion

MaidEvasion（`maidevasion`）是面向 **Touhou Little Maid（车万女仆）** 的防御 AI 附属模组：让女仆根据敌人状态与攻击前兆，通过 **EvasionAndParryStunt（P2）** 的公开接口决定何时弹反、何时翻滚或等待。

- Minecraft **1.21.1**
- NeoForge **21.1.x**（开发环境 21.1.248）
- Java **21**

## 依赖

运行时必须同时安装：

- [Touhou Little Maid](https://www.curseforge.com/minecraft/mc-mods/touhou-little-maid)（`touhou_little_maid`）1.5.4（1.21.1 NeoForge）
- **EvasionStuntCore**（`evasionstuntcore`）0.1.x：无敌帧、特技信号、残影/特效渲染
- **EvasionAndParryStunt**（`evasionandparrystunt`）0.1.x：翻滚、受击转化闪避、弹反玩法接口

MaidEvasion 本身不实现伤害取消、无敌帧或特效，所有防守动作都通过 `CombatApi.openParryWindow` / `CombatApi.startRoll` 交给 P2，由 P2 决定成功、冷却与取消伤害。

## 功能

### 任务分类

- `IRangedAttackTask`（弓、弩、三叉戟、弹幕、枪械兼容任务，以及“万法皆通”的两个法术任务）→ **只允许翻滚/闪避**
- 其余 `IAttackTask`（近战任务，包括 KubeJS 近战任务）→ **弹反或翻滚**；`touhou_little_maid:feed_animal` 被排除
- 其他任务 → 默认不主动防守；受到非玩家伤害后解锁闪避（未启用 DQN 时还有受击瞬间的反应式翻滚兜底）
- 任务的行为列表通过 Mixin 注入 `MaidDefenseBehavior`，适用于内置任务、附属任务以及未来的任务实现（仅依赖 TLM 的 `IMaidTask` 接口）

### 威胁扫描

- 每 **4 tick** 扫描女仆周围 20 格立方体（可配置）内 `mob.getTarget() == maid` 的敌人；Brain 系怪补查 `ATTACK_TARGET` memory
- 扫描列表长度不设上限，作为“周边可识别敌对实体数”特征；仅用插入排序维护直线距离最近的前 5 名并计算它们的路径长度（无寻路时回退直线距离）
- DQN 输入使用其中路径最近的 2 名敌人；直线最近/次近用于近战规则判定
- 多敌时最近与次近的路径距离差 ≥ 1 格视为短期一对一（先尝试弹反），否则按多对一直接翻滚

### 决策：规则兜底 + Tiny DQN

**规则兜底**（DQN 未达到启用条件时）由攻击前兆预测门控，只在预测命中进入窗口时出手：

- 物理攻击且规则允许弹反、预计命中 ≤ 8 tick → 尝试弹反（P2 接口返回 false 视为不可用，按规则继续尝试翻滚）
- 预计命中 ≤ 4 tick → 翻滚
- 其余情况 → 等待

攻击前兆来源（读取原版公开状态与 memory）：

| 敌人 | 信号 |
|---|---|
| 监守者 | `SONIC_BOOM_SOUND_DELAY` memory 剩余 tick（音爆不可弹反） |
| 苦力怕 | `getSwellDir() > 0` 与 `getSwelling` 估算爆炸时间（不可弹反） |
| 弓手 | 使用 `BowItem` 的拉弓时长 + 粗略箭矢飞行时间 |
| 弩手 | 装填时长/已装填 + 保守延迟 + 粗略飞行时间 |
| 旋风人 | `BREEZE_SHOOT_CHARGING` memory 剩余 + 飞行估算 |
| 恶魂 | `isCharging()` + 飞行估算 |
| 劫掠兽 | `getRoarTick()` 距离 AoE 的剩余 tick |
| 恼鬼 | `isCharging()` |
| 通用近战 | 有攻击历史时按 `上次攻击 tick + 同种攻击间隔` 预测；首次进入近战范围仅触发一次，不重复抖动 |

**Tiny DQN**（纯 Java，无外部依赖）：

- 输入：2 个敌人槽位 × 18 维 + 7 维全局特征 = **43** 维
  - 每槽位：存在、直线/路径距离、是否有路径、可见性、目标是否为女仆、使用物品/拉弓时长、挥击状态、可读攻击状态位域（含监守者音爆蓄力等）、姿态、敌方血量、攻击类型（近战/箭/三叉戟/投射物/法术/爆炸/其他）、距上次受伤/成功防御的时间、**同种攻击间隔 tick（默认 20）**、**敌人类型**
  - 全局：自身动作/弹反窗口状态、自身血量、**周边可识别敌对实体数（列表长度）**、任务模式、自身使用物品、非战斗解锁状态
- 隐藏层 16，动作 3 个：**等待 / 弹反 / 翻滚**
- 权重数量：`16*43 + 16 + 3*16 + 3 = 755`
- 默认权重打包在 jar 的 `data/maidevasion/default_weights.json`；新女仆直接加载并标记 `pretrained=true`，无需等待在线训练更新即启用 DQN
- 在线训练：主线程采集经验，单后台线程训练；每次消耗最新一批样本（时间信用偏向新样本，批内权重从最旧 0.25 线性增至最新 1.0），结果回主线程应用并随女仆 NBT 保存（仅服务器，不同步客户端）
- 奖励/惩罚：成功闪避/弹反 +1；槽位内敌人命中 -1；AI 开启的弹反窗口关闭但未成功弹反 **-0.5**；AI 发起的翻滚结束但未转化为闪避 **-0.1**。惩罚通过绑定该次尝试状态/动作的负向经验进入训练
- 信用分配：多敌时按各敌人到女仆的路径距离占两者路径距离之和的比例分配（刻意让更远敌人权重更高，引导拉开两名敌人彼此距离）；槽外敌人忽略

### 动作执行

- 弹反/翻滚/等待互斥：动作进行中或弹反窗口开启时不再主动发起另一种动作
- 翻滚方向：两名敌人时沿两人连线垂线并取远离连线的一侧；单个敌人时远离该敌人；退化情况回退到远离中点
- P2 接口返回 `false` 一律视为该动作当前不可用
- 注意：TLM 自身的举盾逻辑仍可能触发 P2 的自动弹反窗口（通过 `LivingEntityUseItemEvent.Start`），这属于现有行为，不由本模组控制

## 配置

配置文件：`config/maidevasion-common.toml`

| 配置项 | 默认值 | 说明 |
|---|---:|---|
| `ai.enabled` | `true` | 是否启用防御 AI |
| `ai.scan_interval_ticks` | `4` | 敌对扫描间隔 tick |
| `ai.scan_range` | `20` | 扫描立方体边长（格） |
| `ai.behavior_priority` | `1` | 注入 WORK 行为的优先级（越小越先） |
| `policy.dqn_enabled` | `true` | 满足条件后启用 Tiny DQN |
| `policy.min_updates_for_dqn` | `8` | 无内置预训练权重时，DQN 取代规则兜底前的最少更新次数 |
| `policy.epsilon` | `0.05` | DQN 探索率（训练用，可设 0） |
| `policy.reward_success` | `1.0` | 成功闪避/弹反奖励 |
| `policy.penalty_damage` | `1.0` | 槽位内敌人命中惩罚 |
| `policy.penalty_failed_parry` | `0.5` | 失败弹反尝试惩罚 |
| `policy.penalty_failed_roll` | `0.1` | 失败翻滚尝试惩罚（刻意较低） |
| `policy.reactive_dodge_fallback` | `true` | DQN 未启用时，远程/非战斗女仆受击瞬间翻滚兜底 |
| `training.enabled` | `true` | 启用异步在线训练 |
| `training.batch_size` | `16` | 每次训练消耗的样本数 |
| `training.epochs` | `1` | 每次训练 SGD epoch 数 |
| `training.learning_rate` | `0.01` | 学习率 |
| `training.gamma` | `0.9` | 折扣因子 |
| `training.max_replay_size` | `128` | 每个女仆最大经验条数 |
| `debug` | `false` | 调试日志 |

修改已有配置文件后需要重启或重新加载配置才会生效。

## 命令

需要权限等级 2（单人需开启作弊 / OP）：

```mcfunction
/maidevasion export <targets>
/maidevasion reset <targets>
```

- `export`：把目标女仆的 DQN 权重与元数据（`weights`、`updates`、`total_reward`、模型维度、女仆 UUID/名称/任务）导出为 JSON，写入 `<游戏目录>/maidevasion_exports/maid_<uuid>.json`。非女仆或没有 `maidevasion:evasion_data` 的目标会跳过。
- `reset`：把目标女仆重置为 jar 内置默认权重（若内置文件有效则标记 `pretrained=true`），清零 `updates`、`total_reward`，清空 replay/待处理决策；不会自动备份原权重，先 `export` 如需保留。

### 把训练结果整合为默认权重（开发者）

1. 用 `export` 导出训练好的女仆 JSON；
2. 覆盖到源码资源：`src/main/resources/data/maidevasion/default_weights.json`（完整导出 JSON 或只保留 `{"weights":[...]}` 均可）；
3. 重新构建并替换 jar。加载时会校验模型维度（当前 `slot_dim=18, input_dim=43, weight_count=755`）、权重长度与有限值；文件缺失/不合法会回退到确定性初始化并记录日志。

## 构建

本仓库不包含直接可用的依赖 jar，构建前需要：

1. 同级目录先构建 `EvasionStuntCore` 和 `EvasionAndParryStunt`（本项目从 `../EvasionStuntCore/build/libs` 与 `../EvasionAndParryStunt/build/libs` 读取运行时/编译依赖）；
2. 准备 Touhou Little Maid 1.21.1 NeoForge 1.5.4 的 jar。默认读取路径为
   `D:/game/mc/.minecraft/versions/1.21.1-NeoForge/mods/touhoulittlemaid-1.5.4-neoforge-mc1.21.1.jar`，
   可用 Gradle 属性覆盖：

```powershell
.\gradlew.bat build --profile --console=plain -Ptlm_jar_path="D:\path\to\touhoulittlemaid-1.5.4-neoforge-mc1.21.1.jar"
```

Linux/macOS 使用 `./gradlew build --profile --console=plain`。仓库包含 Gradle Wrapper（Gradle 9.5.1）与 NeoForge ModDevGradle。产物：`build/libs/maidevasion-0.1.0.jar`。
开发任务：`runClient` / `runServer` / `runData`。

## 兼容性与已知限制

- Mixin 目标为 TLM 1.5.4 的 `MaidBrain.registerWorkGoals` / `IMaidTask#createBrainTasks`；注入设置了 `require = 0`，未来 TLM 重写 Brain 时不会导致启动崩溃，但防御 AI 会失效；适配层集中在 `MaidBrainMixin`/`MaidBrainDecorator`
- 任务分类基于 TLM 公开接口与 UID；自定义附属任务若不是 `IAttackTask`/`IRangedAttackTask` 不会被识别
- 攻击前兆预测是启发式估算：弓的快速装填、弩的随机延迟、投射物飞行时间都较粗略；部分敌人（如唤魔者、守卫者）暂未纳入规则预测
- 法术伤害通常不在 P2 的物理标签内，不能被弹反；P2 的闪避转化只检查来源是否为另一个活体，并且部分附属模组可能在更高优先级取消伤害事件，从而绕过本模组的预测/奖励
- 特征维度发生变化时不保证旧存档权重或旧导出 JSON 兼容；当前开发阶段的默认权重对应模型维度 43 / 755
- 本模组不提供客户端渲染；残影/特效由 P1/P2 处理

## 许可

MIT License，见 [LICENSE](LICENSE)。
