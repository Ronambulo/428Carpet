package smp.carpet428.exploration;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import smp.carpet428.Carpet428;
import smp.carpet428.Carpet428Settings;
import smp.carpet428.Settings428;
import smp.carpet428.config.Carpet428Config;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PlayerExplorationGuard {
    private static final Component EXPLORATION_DISABLED_MESSAGE = Component.literal("Zona no permitida. Si quieres ir a este lugar, pide a los administradores que permitan el uso de esta zona.");
    private static final int MESSAGE_COOLDOWN_TICKS = 100;

    private static final Map<UUID, Integer> nextMessageTickByPlayer = new ConcurrentHashMap<>();
    private static final Map<UUID, LastValidPosition> lastValidPositionByPlayer = new ConcurrentHashMap<>();
    private static final Set<String> missingDimensionsWarningLogged = ConcurrentHashMap.newKeySet();

    private PlayerExplorationGuard() {
    }

    public static void tick(MinecraftServer server) {
        if (Settings428.explorationManager || Carpet428Settings.allowPlayerExploration) {
            missingDimensionsWarningLogged.clear();
            return;
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            handlePlayer(player);
        }
    }

    private static void handlePlayer(ServerPlayer player) {
        String dimension = player.level().dimension().identifier().toString();
        // A safe position only authorizes movement inside the dimension where it was earned.
        // Crossing a portal must never pull a player back using an old world's coordinates.
        LastValidPosition remembered = lastValidPositionByPlayer.get(player.getUUID());
        if (remembered != null && !remembered.dimension().equals(dimension)) {
            lastValidPositionByPlayer.remove(player.getUUID());
        }
        if (Carpet428Config.findAreasByDimension(dimension).isEmpty()) {
            if (missingDimensionsWarningLogged.add(dimension)) {
                Carpet428.LOGGER.warn("allowPlayerExploration is false but no allowedGenerationAreas are configured for dimension {}. Exploration guard is disabled in that dimension until at least one area exists.", dimension);
            }
            return;
        }

        int chunkX = Math.floorDiv(player.getBlockX(), 16);
        int chunkZ = Math.floorDiv(player.getBlockZ(), 16);
        if (Carpet428Config.isChunkInsideAllowedGenerationArea(dimension, chunkX, chunkZ)) {
            rememberLastValidPosition(player, dimension);
            return;
        }

        ServerLevel world = (ServerLevel) player.level();
        LastValidPosition lastValidPosition = lastValidPositionByPlayer.get(player.getUUID());
        if (teleportToLastValidPosition(player, world, dimension, lastValidPosition)) {
            maybeSendMessage(player);
        }
        return;
    }

    private static void rememberLastValidPosition(ServerPlayer player, String dimension) {
        rememberLastValidPosition(player, dimension, player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
    }

    private static void rememberLastValidPosition(ServerPlayer player, String dimension, double x, double y, double z, float yaw, float pitch) {
        lastValidPositionByPlayer.put(player.getUUID(), new LastValidPosition(dimension, x, y, z, yaw, pitch));
    }

    private static boolean teleportToLastValidPosition(ServerPlayer player, ServerLevel world, String dimension, LastValidPosition lastValidPosition) {
        if (lastValidPosition == null || !lastValidPosition.dimension().equals(dimension)) {
            return false;
        }

        BlockPos lastPos = BlockPos.containing(lastValidPosition.x(), lastValidPosition.y(), lastValidPosition.z());
        int chunkX = Math.floorDiv(lastPos.getX(), 16);
        int chunkZ = Math.floorDiv(lastPos.getZ(), 16);
        if (!Carpet428Config.isChunkInsideAllowedGenerationArea(dimension, chunkX, chunkZ)) {
            return false;
        }

        player.teleportTo(world, lastValidPosition.x(), lastValidPosition.y(), lastValidPosition.z(), Set.<Relative>of(), lastValidPosition.yaw(), lastValidPosition.pitch(), false);
        return true;
    }

    private static void maybeSendMessage(ServerPlayer player) {
        int currentTick = player.tickCount;
        int nextAllowedTick = nextMessageTickByPlayer.getOrDefault(player.getUUID(), 0);
        if (currentTick < nextAllowedTick) {
            return;
        }

        nextMessageTickByPlayer.put(player.getUUID(), currentTick + MESSAGE_COOLDOWN_TICKS);
        player.sendOverlayMessage(EXPLORATION_DISABLED_MESSAGE);
    }

    private record LastValidPosition(String dimension, double x, double y, double z, float yaw, float pitch) {
    }
}
