package smp.carpet428.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import smp.carpet428.Settings428;
import smp.carpet428.waypoint.WaypointStore;
import smp.carpet428.waypoint.WaypointStore.Waypoint;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class WaypointsCommand {
    private WaypointsCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("waypoints")
            .requires(source -> Settings428.commandWaypoints)
            .then(literal("list").executes(WaypointsCommand::list))
            .then(literal("add")
                .then(argument("nombre", StringArgumentType.word())
                    .executes(ctx -> add(ctx, null))
                    .then(argument("pos", BlockPosArgument.blockPos())
                        .executes(ctx -> add(ctx, BlockPosArgument.getBlockPos(ctx, "pos"))))))
            .then(literal("del")
                .then(argument("nombre", StringArgumentType.word())
                    .suggests(WaypointsCommand::suggestNames)
                    .executes(WaypointsCommand::del)))
            .then(literal("rename")
                .then(argument("nombre", StringArgumentType.word())
                    .suggests(WaypointsCommand::suggestNames)
                    .then(argument("nuevo", StringArgumentType.word())
                        .executes(WaypointsCommand::rename))))
            .then(literal("color")
                .then(argument("nombre", StringArgumentType.word())
                    .suggests(WaypointsCommand::suggestNames)
                    .then(argument("color", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(WaypointStore.COLORS, b))
                        .executes(WaypointsCommand::color))))
            .then(literal("icon")
                .then(argument("nombre", StringArgumentType.word())
                    .suggests(WaypointsCommand::suggestNames)
                    .then(argument("bloque", IdentifierArgument.id())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggestResource(
                            BuiltInRegistries.ITEM.keySet().stream(), b))
                        .executes(WaypointsCommand::icon))))
            .then(literal("tp")
                .requires(source -> source.getPlayer() == null || source.getPlayer().isCreative() || source.getPlayer().isSpectator())
                .then(argument("nombre", StringArgumentType.word())
                    .suggests(WaypointsCommand::suggestNames)
                    .executes(WaypointsCommand::tp))));
    }

    private static CompletableFuture<Suggestions> suggestNames(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(WaypointStore.all().stream().map(w -> w.name), builder);
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        List<Waypoint> all = WaypointStore.all();
        if (all.isEmpty()) {
            feedback(ctx, "No hay waypoints guardados. Usa /waypoints add <nombre>.", ChatFormatting.GRAY);
            return 1;
        }
        feedback(ctx, "Waypoints globales (" + all.size() + "):", ChatFormatting.GRAY);
        ServerPlayer viewer = ctx.getSource().getPlayer();
        boolean canTp = viewer == null || viewer.isCreative();
        for (Waypoint wp : all) {
            String dimShort = shortDim(wp.dimension);
            String coords = String.format("%d, %d, %d", Math.round(wp.x), Math.round(wp.y), Math.round(wp.z));
            ctx.getSource().sendSuccess(() -> Component.empty()
                .append(Component.literal("• ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(wp.name).withStyle(ChatFormatting.AQUA))
                .append(Component.literal(" [" + dimShort + " · " + coords + "] ").withStyle(ChatFormatting.GRAY))
                .append(canTp ? Component.literal("[TP]").setStyle(Style.EMPTY
                    .withColor(ChatFormatting.GREEN)
                    .withClickEvent(new ClickEvent.RunCommand("/waypoints tp " + wp.name))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Teletransportarse a " + wp.name)))) : Component.empty())
                .append(canTp ? Component.literal(" ") : Component.empty())
                .append(Component.literal("[X]").setStyle(Style.EMPTY
                    .withColor(ChatFormatting.RED)
                    .withClickEvent(new ClickEvent.SuggestCommand("/waypoints del " + wp.name))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Eliminar " + wp.name))))), false);
        }
        return 1;
    }

    private static int add(CommandContext<CommandSourceStack> ctx, BlockPos explicitPos) {
        String name = StringArgumentType.getString(ctx, "nombre");
        if (!WaypointStore.isValidName(name)) {
            error(ctx, "Nombre inválido: usa solo letras, números, '-' o '_' (máx 32 caracteres).");
            return 0;
        }
        if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
            error(ctx, "Este comando solo pueden usarlo jugadores.");
            return 0;
        }

        Waypoint wp = new Waypoint();
        wp.name = name;
        wp.dimension = player.level().dimension().identifier().toString();
        if (explicitPos != null) {
            wp.x = explicitPos.getX() + 0.5;
            wp.y = explicitPos.getY();
            wp.z = explicitPos.getZ() + 0.5;
            wp.yaw = 0f;
            wp.pitch = 0f;
        } else {
            wp.x = player.getX();
            wp.y = player.getY();
            wp.z = player.getZ();
            wp.yaw = player.getYRot();
            wp.pitch = player.getXRot();
        }
        wp.createdBy = player.getName().getString();
        Waypoint previous = WaypointStore.get(name);
        boolean existed = previous != null;
        if (previous != null && previous.color != null) wp.color = previous.color;
        if (previous != null && previous.icon != null) wp.icon = previous.icon;
        WaypointStore.put(wp);

        String coords = String.format("%d, %d, %d", Math.round(wp.x), Math.round(wp.y), Math.round(wp.z));
        feedback(ctx, (existed ? "Waypoint actualizado: §b" : "Waypoint guardado: §b") + wp.name + " §7[" + shortDim(wp.dimension) + " · " + coords + "]", ChatFormatting.GREEN);
        return 1;
    }

    private static int del(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "nombre");
        if (!WaypointStore.remove(name)) {
            error(ctx, "No existe el waypoint: " + name);
            return 0;
        }
        feedback(ctx, "Waypoint eliminado: §e" + name, ChatFormatting.YELLOW);
        return 1;
    }

    private static int rename(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "nombre");
        String next = StringArgumentType.getString(ctx, "nuevo");
        Waypoint wp = WaypointStore.get(name);
        if (wp == null) {
            error(ctx, "No existe el waypoint: " + name);
            return 0;
        }
        if (!WaypointStore.isValidName(next)) {
            error(ctx, "Nombre inválido: usa solo letras, números, '-' o '_' (máx 32 caracteres).");
            return 0;
        }
        Waypoint clash = WaypointStore.get(next);
        if (clash != null && clash != wp) {
            error(ctx, "Ya existe un waypoint llamado " + next + ".");
            return 0;
        }
        String old = wp.name;
        WaypointStore.remove(old);
        wp.name = next;
        WaypointStore.put(wp);
        feedback(ctx, "Waypoint renombrado: §e" + old + " §7→ §b" + next, ChatFormatting.GRAY);
        return 1;
    }

    private static int color(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "nombre");
        String color = StringArgumentType.getString(ctx, "color").toLowerCase(java.util.Locale.ROOT);
        Waypoint wp = WaypointStore.get(name);
        if (wp == null) {
            error(ctx, "No existe el waypoint: " + name);
            return 0;
        }
        if (!WaypointStore.COLORS.contains(color)) {
            error(ctx, "Color desconocido. Usa: " + String.join(", ", WaypointStore.COLORS) + ".");
            return 0;
        }
        wp.color = color;
        WaypointStore.put(wp);
        feedback(ctx, "Color de §b" + wp.name + " §7→ " + color, ChatFormatting.GRAY);
        return 1;
    }

    private static int icon(CommandContext<CommandSourceStack> ctx) {
        String name = StringArgumentType.getString(ctx, "nombre");
        Identifier id = IdentifierArgument.getId(ctx, "bloque");
        Waypoint wp = WaypointStore.get(name);
        if (wp == null) {
            error(ctx, "No existe el waypoint: " + name);
            return 0;
        }
        if (id.equals(Identifier.withDefaultNamespace("air"))) {
            wp.icon = "";
            WaypointStore.put(wp);
            feedback(ctx, "Icono de §b" + wp.name + " §7quitado", ChatFormatting.GRAY);
            return 1;
        }
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            error(ctx, "No existe ese bloque u objeto: " + id);
            return 0;
        }
        wp.icon = id.toString();
        WaypointStore.put(wp);
        feedback(ctx, "Icono de §b" + wp.name + " §7→ " + id, ChatFormatting.GRAY);
        return 1;
    }

    private static int tp(CommandContext<CommandSourceStack> ctx) {
        if (!(ctx.getSource().getEntity() instanceof ServerPlayer player)) {
            error(ctx, "Este comando solo pueden usarlo jugadores.");
            return 0;
        }
        if (!player.isCreative() && !player.isSpectator()) {
            error(ctx, "Solo puedes teletransportarte a waypoints en creativo o espectador.");
            return 0;
        }
        String name = StringArgumentType.getString(ctx, "nombre");
        Waypoint wp = WaypointStore.get(name);
        if (wp == null) {
            error(ctx, "No existe el waypoint: " + name);
            return 0;
        }
        Identifier dimId = Identifier.tryParse(wp.dimension);
        if (dimId == null) {
            error(ctx, "Dimensión inválida en waypoint: " + wp.dimension);
            return 0;
        }
        ResourceKey<Level> worldKey = ResourceKey.create(Registries.DIMENSION, dimId);
        ServerLevel targetWorld = ctx.getSource().getServer().getLevel(worldKey);
        if (targetWorld == null) {
            error(ctx, "No se pudo cargar la dimensión: " + wp.dimension);
            return 0;
        }
        if (player.isPassenger()) {
            player.stopRiding();
        }
        player.teleportTo(targetWorld, wp.x, wp.y, wp.z, Set.<Relative>of(), wp.yaw, wp.pitch, true);
        player.fallDistance = 0f;
        feedback(ctx, "Teletransportado a §b" + wp.name + " §7[" + shortDim(wp.dimension) + "]", ChatFormatting.GRAY);
        return 1;
    }

    private static String shortDim(String dim) {
        if ("minecraft:overworld".equals(dim)) return "Overworld";
        if ("minecraft:the_nether".equals(dim)) return "Nether";
        if ("minecraft:the_end".equals(dim)) return "End";
        return dim;
    }

    private static void feedback(CommandContext<CommandSourceStack> ctx, String msg, ChatFormatting color) {
        ctx.getSource().sendSuccess(() -> Component.empty()
            .append(Component.literal("[Waypoints] ").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.literal(msg).withStyle(color)), false);
    }

    private static void error(CommandContext<CommandSourceStack> ctx, String msg) {
        ctx.getSource().sendFailure(Component.literal("[Waypoints] " + msg));
    }
}
