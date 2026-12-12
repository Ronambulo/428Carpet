package smp.carpet428.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Settings428;
import smp.carpet428.bot.BotInventoryOpener;
import smp.carpet428.bot.OfflinePlayerSession;

public final class ViewInventoryCommand {
    private ViewInventoryCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("viewinv")
            .requires(src -> Settings428.commandViewInventory && src.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
            .then(Commands.argument("player", StringArgumentType.word())
                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(ctx.getSource().getServer().getPlayerNames(), builder))
                .executes(ViewInventoryCommand::execute)));
    }

    private static int execute(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ServerPlayer viewer = source.getPlayerOrException();
        String targetName = StringArgumentType.getString(ctx, "player");
        MinecraftServer server = source.getServer();

        ServerPlayer online = findOnlinePlayer(server, targetName);
        if (online != null) {
            BotInventoryOpener.openOnline(viewer, online);
            return 1;
        }

        if (server.services().nameToIdCache() != null) {
            Optional<GameProfile> profile = server.services().nameToIdCache().get(targetName).map(n -> new GameProfile(n.id(), n.name()));
            if (profile.isPresent()) {
                OfflinePlayerSession session = OfflinePlayerSession.load(server, profile.get());
                if (session != null) {
                    BotInventoryOpener.openOffline(viewer, profile.get().name(), session);
                    return 1;
                }
            }
        }

        source.sendFailure(Component.literal("No se encontró jugador online ni datos offline para: " + targetName));
        return 0;
    }

    private static ServerPlayer findOnlinePlayer(MinecraftServer server, String name) {
        ServerPlayer exact = server.getPlayerList().getPlayerByName(name);
        if (exact != null) return exact;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.getName().getString().equalsIgnoreCase(name)) {
                return p;
            }
        }
        return null;
    }
}
