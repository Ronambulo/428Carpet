package smp.carpet428;

import smp.carpet428.compat.syncmatica.SyncmaticaCompat;

import carpet.CarpetServer;
import carpet.patches.EntityPlayerMPFake;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import smp.carpet428.command.CommandAvailabilityRefresher;
import smp.carpet428.command.PerimeterCommand;
import smp.carpet428.perimeters.PerimeterScanner;
import smp.carpet428.perimeters.PerimeterStore;
import smp.carpet428.perimeters.PerimeterPresetStore;
import smp.carpet428.perimeters.WorldEaterMonitor;
import smp.carpet428.network.PerimeterNetworking;
import smp.carpet428.command.ExplorationCommand;
import smp.carpet428.config.Carpet428Config;
import smp.carpet428.exploration.PlayerExplorationGuard;
import smp.carpet428.exploration.ExplorationPregenerator;
import smp.carpet428.todo.TodoListStore;
import smp.carpet428.finder.FinderScanner;
import smp.carpet428.finder.FinderStore;
import smp.carpet428.finder.FinderHints;
import smp.carpet428.finder.FinderItemNames;
import smp.carpet428.command.FinderCommand;
import smp.carpet428.actions.CommandPackStore;
import smp.carpet428.actions.CommandRunner;
import smp.carpet428.command.ActionsCommand;
import smp.carpet428.network.CommandPacksNetworking;
import smp.carpet428.motd.MotdTaskStore;
import smp.carpet428.guides.GuideStore;
import smp.carpet428.network.GuideNetworking;
import smp.carpet428.network.ExplorationMapNetworking;
import smp.carpet428.network.MaterialsNetworking;
import smp.carpet428.network.ScreenOpenNetworking;
import smp.carpet428.network.CarpetRulesNetworking;
import smp.carpet428.network.ProtocolHandshake;
import smp.carpet428.network.StatsNetworking;
import smp.carpet428.command.GuideCommand;
import smp.carpet428.command.MaterialsCommand;
import smp.carpet428.command.RulesCommand;
import smp.carpet428.command.ViewInventoryCommand;
import smp.carpet428.command.DimensionCommand;
import smp.carpet428.command.CameraModeCommand;
import smp.carpet428.command.HatCommand;
import smp.carpet428.command.CarefulBreakCommand;
import smp.carpet428.command.StatsCommand;
import smp.carpet428.command.WaypointsCommand;
import smp.carpet428.camera.CameraModeStore;
import smp.carpet428.carefulbreak.CarefulBreakStore;
import smp.carpet428.stats.PlayerRegistryStore;
import smp.carpet428.stats.ScoreboardConfigStore;
import smp.carpet428.waypoint.WaypointStore;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import smp.carpet428.bot.BotInventoryOpener;
import smp.carpet428.bot.FakePlayerReloadManager;
import smp.carpet428.network.BotOpenPayload;
import smp.carpet428.materials.MaterialsStore;

public class Carpet428 implements ModInitializer {
	public static final String MOD_ID = "carpet428";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().register(BotOpenPayload.ID, BotOpenPayload.CODEC);
		PerimeterNetworking.registerPayloads();
		CommandPacksNetworking.registerPayloads();
		GuideNetworking.registerPayloads();
		ExplorationMapNetworking.registerPayloads();
		MaterialsNetworking.registerPayloads();
		ScreenOpenNetworking.registerPayloads();
		CarpetRulesNetworking.registerPayloads();
		StatsNetworking.registerPayloads();
		smp.carpet428.network.FinderNetworking.registerPayloads();
		ProtocolHandshake.registerPayloads();
		CarpetServer.manageExtension(new Carpet428Extension());
		ServerLifecycleEvents.SERVER_STARTING.register(server -> {
			Carpet428Config.load();
			ExplorationPregenerator.load(server);
			TodoListStore.load(server);
			PerimeterPresetStore.load(server);
			PerimeterStore.load(server);
			WorldEaterMonitor.clearAll();
			FinderStore.load(server);
			FinderItemNames.load(server);
			CommandPackStore.load(server);
			MotdTaskStore.load(server);
			GuideStore.load(server);
			MaterialsStore.load(server);
			CameraModeStore.load(server);
			CarefulBreakStore.load(server);
			FakePlayerReloadManager.load(server);
			PlayerRegistryStore.load(server);
			ScoreboardConfigStore.load(server);
			WaypointStore.load(server);
			CommandAvailabilityRefresher.initialize();
		});
		ServerLifecycleEvents.SERVER_STARTED.register(server ->
			CameraModeCommand.attachAfterModRegistration(server.getCommands().getDispatcher())
		);
		ServerLifecycleEvents.SERVER_STARTED.register(SyncmaticaCompat::onServerStarted);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> smp.carpet428.exploration.ExplorationMapService.onServerStopped());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			FakePlayerReloadManager.onServerStopping(server);
			SyncmaticaCompat.onServerStopping();
			MaterialsStore.onServerStopping();
			smp.carpet428.perimeters.PerimeterStore.save();
			ProtocolHandshake.onServerStopping();
		});
		ServerTickEvents.END_SERVER_TICK.register(PlayerExplorationGuard::tick);
		ServerTickEvents.END_SERVER_TICK.register(ExplorationPregenerator::tick);
		ServerTickEvents.END_SERVER_TICK.register(CommandAvailabilityRefresher::tick);
		ServerTickEvents.END_SERVER_TICK.register(PerimeterScanner::tick);
		ServerTickEvents.END_SERVER_TICK.register(WorldEaterMonitor::tick);
		ServerTickEvents.END_SERVER_TICK.register(FinderScanner::tick);
		ServerTickEvents.END_SERVER_TICK.register(FinderHints::tick);
		ServerTickEvents.END_SERVER_TICK.register(CommandRunner::tick);
		ServerTickEvents.END_SERVER_TICK.register(FakePlayerReloadManager::tick);
		ServerTickEvents.END_SERVER_TICK.register(StatsNetworking::tick);
		ServerTickEvents.END_SERVER_TICK.register(ScoreboardConfigStore::tick);
		ServerTickEvents.END_SERVER_TICK.register(server -> MaterialsStore.tick());
		ServerTickEvents.END_SERVER_TICK.register(SyncmaticaCompat::tick);
		ServerChunkEvents.CHUNK_LOAD.register(MaterialsStore::onChunkLoad);
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, player, params) -> {
			String content = message.decoratedContent().getString();
			return !ActionsCommand.handleChat(player, content) && !ScoreboardConfigStore.handleChat(player, content);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			PlayerRegistryStore.onPlayerJoin(server, handler.player);
			ScreenOpenNetworking.sendDockState(handler.player, Settings428.joinMotd);
			PerimeterNetworking.sendHud(handler.player);
			MaterialsStore.onPlayerJoin(handler.player);
			if (handler.player instanceof EntityPlayerMPFake bot) FakePlayerReloadManager.onFakePlayerJoin(bot);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ProtocolHandshake.onPlayerDisconnect(handler.player);
			MaterialsStore.onPlayerDisconnect(handler.player);
			if (handler.player instanceof EntityPlayerMPFake) FakePlayerReloadManager.onFakePlayerDisconnect(server);
		});
		ServerEntityLevelChangeEvents.AFTER_PLAYER_CHANGE_LEVEL.register((player, origin, destination) ->
			MaterialsStore.onPlayerWorldChange(player)
		);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) ->
			MaterialsStore.onPlayerRespawn(newPlayer)
		);
		PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
			if (!world.isClientSide()) PerimeterScanner.onPlayerBlockBroken((net.minecraft.server.level.ServerLevel) world, pos, state);
		});
		UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (!world.isClientSide()
				&& Carpet428Settings.editBotInventory
				&& hand == net.minecraft.world.InteractionHand.MAIN_HAND
				&& !player.isSpectator()
				&& entity instanceof EntityPlayerMPFake bot
				&& player instanceof net.minecraft.server.level.ServerPlayer viewer) {
				BotInventoryOpener.open(viewer, bot);
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			ExplorationCommand.register(dispatcher);
			PerimeterCommand.register(dispatcher);
			FinderCommand.register(dispatcher);
			ActionsCommand.register(dispatcher);
			GuideCommand.register(dispatcher);
			MaterialsCommand.register(dispatcher);
			RulesCommand.register(dispatcher);
			DimensionCommand.register(dispatcher);
			CameraModeCommand.register(dispatcher);
			HatCommand.register(dispatcher);
			CarefulBreakCommand.register(dispatcher);
			ViewInventoryCommand.register(dispatcher);
			StatsCommand.register(dispatcher);
			WaypointsCommand.register(dispatcher);
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
