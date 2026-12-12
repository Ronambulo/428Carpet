package smp.carpet428.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import smp.carpet428.Settings428;
import smp.carpet428.materials.MaterialsStore;
import smp.carpet428.network.MaterialsNetworking;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public final class MaterialsCommand {
	private MaterialsCommand() {}

	public static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(literal("projects")
			.requires(s -> Settings428.commandProjects)
			.executes(c -> {
				try {
					MaterialsNetworking.send(c.getSource().getPlayerOrException());
					return 1;
				} catch (Exception e) {
					c.getSource().sendFailure(Component.literal("La lista de proyectos se abre en el juego."));
					return 0;
				}
			})
			.then(literal("status")
				.requires(s -> s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
				.executes(c -> showStatus(c.getSource(), null))
				.then(argument("name", StringArgumentType.word())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(MaterialsStore.all().stream().map(l -> l.name), b))
					.executes(c -> showStatus(c.getSource(), StringArgumentType.getString(c, "name")))))
			.then(literal("rescan")
				.requires(s -> s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
				.executes(c -> rescan(c.getSource(), null))
				.then(argument("name", StringArgumentType.word())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(MaterialsStore.all().stream().map(l -> l.name), b))
					.executes(c -> rescan(c.getSource(), StringArgumentType.getString(c, "name")))))
			.then(literal("reload")
				.requires(s -> s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
				.executes(c -> reloadProjects(c.getSource())))
			.then(literal("storage")
				.requires(s -> s.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
				.then(literal("list").executes(MaterialsCommand::listRegions))
				.then(literal("del").then(argument("name", StringArgumentType.word())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(MaterialsStore.all().stream().filter(l -> !MaterialsStore.getRegions(l.name).isEmpty()).map(l -> l.name), b))
					.then(argument("index", IntegerArgumentType.integer(1)).executes(MaterialsCommand::deleteRegion))))
				.then(literal("add").then(argument("name", StringArgumentType.word())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(MaterialsStore.all().stream().map(l -> l.name), b))
					.then(argument("pos1", BlockPosArgument.blockPos())
						.then(argument("pos2", BlockPosArgument.blockPos())
							.executes(MaterialsCommand::addRegion)))))));
	}

	private static int showStatus(CommandSourceStack source, String name) {
		List<String> lines = MaterialsStore.formatStatusLines(name);
		if (lines.isEmpty()) {
			if (name != null) source.sendFailure(Component.literal("No existe un proyecto con el nombre '" + name + "'."));
			else source.sendSuccess(() -> Component.literal("No hay proyectos registrados.").withStyle(ChatFormatting.GRAY), false);
			return name != null ? 0 : 1;
		}
		source.sendSuccess(() -> Component.literal("[Proyectos] Estado del motor:").withStyle(ChatFormatting.GOLD), false);
		for (String line : lines) {
			source.sendSuccess(() -> Component.literal(" • " + line).withStyle(ChatFormatting.GRAY), false);
		}
		return 1;
	}

	private static int rescan(CommandSourceStack source, String name) {
		int queued = MaterialsStore.rescanProject(name);
		if (queued < 0) {
			source.sendFailure(Component.literal("No existe un proyecto activo con placement llamado '" + name + "'."));
			return 0;
		}
		String scope = name != null ? ("'" + name + "'") : "todos los proyectos";
		source.sendSuccess(
			() -> Component.literal("[Proyectos] Re-escaneo iniciado para " + scope + " (" + queued + " chunks cargados en cola; el resto se verificará al cargarse).")
				.withStyle(ChatFormatting.GREEN),
			false
		);
		return 1;
	}

	private static int reloadProjects(CommandSourceStack source) {
		source.sendSuccess(() -> Component.literal("[Proyectos] Recargando proyectos en segundo plano...").withStyle(ChatFormatting.GRAY), false);
		MaterialsStore.reloadAsync(msg ->
			source.sendSuccess(() -> Component.literal("[Proyectos] " + msg).withStyle(ChatFormatting.GREEN), false)
		);
		return 1;
	}

	private static int addRegion(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c) {
		String name = StringArgumentType.getString(c, "name");
		if (MaterialsStore.get(name) == null) {
			c.getSource().sendFailure(Component.literal("No existe una lista con el nombre '" + name + "'."));
			return 0;
		}
		if (!MaterialsStore.getRegions(name).isEmpty()) {
			c.getSource().sendFailure(Component.literal("La lista '" + name + "' ya tiene un almacén asignado. Elimínalo antes de asignar otro."));
			return 0;
		}
		BlockPos p1 = BlockPosArgument.getBlockPos(c, "pos1");
		BlockPos p2 = BlockPosArgument.getBlockPos(c, "pos2");
		String dim = c.getSource().getLevel().dimension().identifier().toString();
		MaterialsStore.addStorageRegion(name, dim, p1, p2);
		c.getSource().sendSuccess(() -> Component.literal("Almacén asociado a " + name).withStyle(ChatFormatting.GRAY), false);
		listRegions(c);
		return 1;
	}

	private static int listRegions(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c) {
		boolean found = false;
		for (var list : MaterialsStore.all()) {
			List<MaterialsStore.StorageRegion> regions = MaterialsStore.getRegions(list.name);
			if (regions.isEmpty()) continue;
			found = true;
			c.getSource().sendSuccess(() -> Component.literal(list.name + ":").withStyle(ChatFormatting.GOLD), false);
			for (int i = 0; i < regions.size(); i++) {
				var region = regions.get(i);
				final int idx = i;
				String delCmd = "/projects storage del " + list.name + " " + (idx + 1);
				c.getSource().sendSuccess(() -> Component.empty()
					.append(Component.literal("[x]").setStyle(Style.EMPTY.withColor(ChatFormatting.RED)
						.withClickEvent(new ClickEvent.RunCommand(delCmd))
						.withHoverEvent(new HoverEvent.ShowText(Component.literal("Eliminar almacén")))))
					.append(Component.literal(" ").withStyle(ChatFormatting.DARK_GRAY))
					.append(Component.literal("[" + (idx + 1) + "] " + region.dimension + " (" + region.x1 + "," + region.y1 + "," + region.z1 + ")-(" + region.x2 + "," + region.y2 + "," + region.z2 + ")").withStyle(ChatFormatting.GRAY)), false);
			}
		}
		if (!found) c.getSource().sendSuccess(() -> Component.literal("No hay almacenes registrados.").withStyle(ChatFormatting.GRAY), false);
		return 1;
	}

	private static int deleteRegion(com.mojang.brigadier.context.CommandContext<CommandSourceStack> c) {
		String name = StringArgumentType.getString(c, "name");
		int idx = IntegerArgumentType.getInteger(c, "index") - 1;
		List<MaterialsStore.StorageRegion> regions = MaterialsStore.getRegions(name);
		if (idx < 0 || idx >= regions.size()) {
			c.getSource().sendFailure(Component.literal("Índice inválido."));
			return 0;
		}
		MaterialsStore.removeStorageRegion(name, idx);
		c.getSource().sendSuccess(() -> Component.literal("Almacén eliminado de " + name).withStyle(ChatFormatting.GRAY), false);
		listRegions(c);
		return 1;
	}
}
