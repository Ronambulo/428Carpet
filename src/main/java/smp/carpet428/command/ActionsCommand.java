package smp.carpet428.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Settings428;
import smp.carpet428.network.CommandPacksNetworking;
import smp.carpet428.actions.CommandPack;
import smp.carpet428.actions.CommandPackStore;
import smp.carpet428.actions.CommandRunner;
import static net.minecraft.commands.Commands.literal;

public final class ActionsCommand {
    private ActionsCommand() { }
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("actions").requires(source -> Settings428.commandActions).executes(context -> {
            ServerPlayer player;
            try { player = context.getSource().getPlayerOrException(); }
            catch (Exception exception) { context.getSource().sendFailure(Component.literal("Este panel solo puede abrirse desde el juego.")); return 0; }
            CommandPacksNetworking.sendSnapshot(player, true); return 1;
        }));
    }
    /** Handles the legacy-style !!<full package title> shortcut before chat is broadcast. */
    public static boolean handleChat(ServerPlayer player, String message) {
        if (!Settings428.commandActions || !message.startsWith("!!")) return false;
        String title = message.substring(2).trim();
        if (title.isEmpty()) return false;
        CommandPack pack = CommandPackStore.getByExactName(title);
        if (pack == null) return false;
        if (!CommandRunner.start(player.level().getServer(), player, pack.id)) player.sendSystemMessage(Component.literal("[Actions] Ese paquete ya se está ejecutando."));
        return true;
    }
}
