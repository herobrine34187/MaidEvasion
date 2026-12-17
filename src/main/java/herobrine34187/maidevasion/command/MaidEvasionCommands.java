package herobrine34187.maidevasion.command;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import herobrine34187.maidevasion.ai.TinyDQN;
import herobrine34187.maidevasion.data.MaidEvasionData;
import herobrine34187.maidevasion.data.MaidEvasionDataKey;
import herobrine34187.maidevasion.logic.DefenseController;
import herobrine34187.maidevasion.state.MaidRuntimeState;
import herobrine34187.maidevasion.state.ModAttachments;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;

/**
 * QA/debug commands for exporting per-maid DQN parameters as readable JSON.
 * 用于把每女仆 DQN 参数导出为可读 JSON 的调试命令。
 *
 * <p>Created 2026-12-17:14-05.
 * <p>2026-12-17:14-05 创建。
 */
public final class MaidEvasionCommands {
    private static final int FORMAT_VERSION = 1;

    private MaidEvasionCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("maidevasion")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("export")
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .executes(MaidEvasionCommands::export)))
                .then(Commands.literal("reset")
                        .then(Commands.argument("targets", EntityArgument.entities())
                                .executes(MaidEvasionCommands::reset))));
    }

    private static int export(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
        Path dir = source.getServer().getServerDirectory().resolve("maidevasion_exports");
        int exported = 0;
        int skipped = 0;
        try {
            Files.createDirectories(dir);
            for (Entity entity : targets) {
                if (!(entity instanceof EntityMaid maid)) {
                    skipped++;
                    continue;
                }
                MaidEvasionData data = maid.getData(MaidEvasionDataKey.KEY);
                if (data == null) {
                    skipped++;
                    continue;
                }
                JsonObject root = new JsonObject();
                root.addProperty("format_version", FORMAT_VERSION);
                root.addProperty("maid_uuid", maid.getUUID().toString());
                root.addProperty("maid_name", maid.getName().getString());
                root.addProperty("task", maid.getTask().getUid().toString());
                root.addProperty("updates", data.updates);
                root.addProperty("total_reward", data.totalReward);
                JsonObject model = new JsonObject();
                model.addProperty("slot_count", TinyDQN.SLOT_COUNT);
                model.addProperty("slot_dim", TinyDQN.SLOT_DIM);
                model.addProperty("global_dim", TinyDQN.GLOBAL_DIM);
                model.addProperty("input_dim", TinyDQN.INPUT_DIM);
                model.addProperty("hidden", TinyDQN.HIDDEN);
                model.addProperty("actions", TinyDQN.ACTIONS);
                model.addProperty("weight_count", TinyDQN.WEIGHT_COUNT);
                root.add("model", model);
                JsonArray weights = new JsonArray();
                float[] arr = data.weights;
                if (arr != null) {
                    for (float w : arr) {
                        weights.add(w);
                    }
                }
                root.add("weights", weights);
                String fileName = "maid_" + maid.getUUID() + ".json";
                Path file = dir.resolve(fileName);
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(root), StandardCharsets.UTF_8);
                exported++;
            }
        } catch (IOException e) {
            source.sendFailure(Component.literal("MaidEvasion export failed: " + e.getMessage()));
            return 0;
        }
        final int done = exported;
        final int skip = skipped;
        source.sendSuccess(() -> Component.literal("MaidEvasion: exported " + done + " maid(s) to " + dir
                + (skip > 0 ? " (skipped " + skip + ")" : "")), false);
        return exported;
    }

    /** Reset selected maids to the bundled default weights (or fallback init) and clear replay. / 把目标女仆重置为内置默认权重（或回退初始化）并清空经验。 */
    private static int reset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        Collection<? extends Entity> targets = EntityArgument.getEntities(ctx, "targets");
        int count = 0;
        for (Entity entity : targets) {
            if (!(entity instanceof EntityMaid maid)) {
                continue;
            }
            MaidEvasionData data = maid.getData(MaidEvasionDataKey.KEY);
            if (data == null) {
                continue;
            }
            data.weights = TinyDQN.defaultWeights();
            data.updates = 0;
            data.totalReward = 0.0D;
            data.pretrained = TinyDQN.hasBundledDefaults();
            MaidRuntimeState rt = maid.getData(ModAttachments.RUNTIME.get());
            rt.replay.clear();
            rt.hasLastDecision = false;
            rt.lastState = null;
            rt.pendingReward = 0.0F;
            count++;
        }
        final int done = count;
        source.sendSuccess(() -> Component.literal("MaidEvasion: reset " + done + " maid(s) to bundled default weights"), false);
        return count;
    }
}
