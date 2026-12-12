package smp.carpet428.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Locale;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Settings428;
import smp.carpet428.network.PerimeterNetworking;
import smp.carpet428.perimeters.Perimeter;
import smp.carpet428.perimeters.PerimeterScanner;
import smp.carpet428.perimeters.PerimeterStore;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class PerimeterCommand {
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final long MAX_SCAN_VOLUME = 200_000_000L;

    private PerimeterCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("perimeter")
            .requires(src -> Settings428.commandPerimeters)
            .executes(ctx -> {
                if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
                    PerimeterNetworking.sendSnapshot(player, true);
                } else {
                    ctx.getSource().sendSuccess(() -> Component.literal("Este comando abre la interfaz solo para jugadores."), false);
                }
                return 1;
            })
            .then(argument("name", StringArgumentType.word())
                .then(argument("pos1", BlockPosArgument.blockPos())
                    .then(argument("pos2", BlockPosArgument.blockPos())
                        .executes(PerimeterCommand::define)))));
    }

    private static int define(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String rawName = StringArgumentType.getString(ctx, "name");
        String id = rawName.toLowerCase(Locale.ROOT);
        if (!ID.matcher(id).matches()) {
            ctx.getSource().sendFailure(Component.literal("El nombre debe usar minúsculas, números, _ o - (máx. 48 caracteres)."));
            return 0;
        }
        BlockPos pos1 = BlockPosArgument.getBlockPos(ctx, "pos1");
        BlockPos pos2 = BlockPosArgument.getBlockPos(ctx, "pos2");
        long volume = ((long) Math.abs(pos2.getX() - pos1.getX()) + 1)
            * ((long) Math.abs(pos2.getY() - pos1.getY()) + 1)
            * ((long) Math.abs(pos2.getZ() - pos1.getZ()) + 1);
        if (volume > MAX_SCAN_VOLUME) {
            ctx.getSource().sendFailure(Component.literal("El área supera el límite de 200.000.000 bloques."));
            return 0;
        }

        ServerLevel world = ctx.getSource().getLevel();
        Perimeter existing = PerimeterStore.get(id);
        boolean isNew = existing == null;
        if (isNew) {
            existing = new Perimeter(id, rawName, world.dimension(), pos1, pos2);
            if (ctx.getSource().getEntity() instanceof ServerPlayer player) {
                existing.requestedBy = player.getStringUUID();
            }
        } else {
            existing.setBounds(world.dimension(), pos1, pos2);
            existing.complete = false;
            existing.scannedChunks = 0;
            existing.clusters.clear();
            existing.totalMatchedBlocks = 0;
        }
        PerimeterStore.put(existing);
        PerimeterNetworking.broadcastAll(ctx.getSource().getServer());

        final String finalName = existing.name;
        final boolean hasPalette = existing.palette != null && !existing.palette.isEmpty();
        ctx.getSource().sendSuccess(() -> Component.empty()
            .append(Component.literal("[Perimeters] ").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.literal(isNew ? "Perímetro creado: " : "Límites actualizados: ").withStyle(ChatFormatting.GRAY))
            .append(Component.literal(finalName).withStyle(ChatFormatting.AQUA))
            .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
            .append(Component.literal(hasPalette ? "Ejecutando análisis..." : "Abre /perimeter para armar la paleta.")
                .setStyle(Style.EMPTY.withColor(hasPalette ? ChatFormatting.GREEN : ChatFormatting.WHITE)
                    .withClickEvent(new ClickEvent.RunCommand("/perimeter"))
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal("Abrir Perimeters"))))),
            false);

        if (hasPalette) {
            String requester = ctx.getSource().getEntity() instanceof ServerPlayer p ? p.getStringUUID() : null;
            PerimeterScanner.start(ctx.getSource().getServer(), existing, requester);
        }
        return 1;
    }
}
