package smp.carpet428.exploration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.Heightmap;
import smp.carpet428.Settings428;
import smp.carpet428.network.ExplorationMapStatusPayload;
import smp.carpet428.network.ExplorationMapStatusRequestPayload;

/** Estado que el mapa abierto pide cada poco: mspt, bioma bajo el ratón y demás jugadores de la dimensión. */
public final class MapStatus {
    private MapStatus() { }

    /** Entre peticiones de un mismo jugador; las que llegan antes se ignoran. */
    private static final long MIN_INTERVAL_MS = 100;
    /** Cada cuánto se manda, como mucho, la lista de jugadores. */
    private static final long PLAYERS_INTERVAL_MS = 2000;
    /** Por jugador: última respuesta y último envío de la lista. */
    private static final Map<ServerPlayer, long[]> LAST = new WeakHashMap<>();

    public static void answer(MinecraftServer server, ServerPlayer player, ExplorationMapStatusRequestPayload p) {
        ExplorationMapService.keepWatching(player);
        if (!ServerPlayNetworking.canSend(player, ExplorationMapStatusPayload.ID)) return;
        long now = System.currentTimeMillis();
        long[] last = LAST.computeIfAbsent(player, k -> new long[2]);
        if (now - last[0] < MIN_INTERVAL_MS) return;
        last[0] = now;
        boolean sendPlayers = now - last[1] >= PLAYERS_INTERVAL_MS;
        if (sendPlayers) last[1] = now;
        ServerLevel level = level(server, p.dimension());
        List<ExplorationMapStatusPayload.Player> players = new ArrayList<>();
        if (sendPlayers && level != null && Settings428.mapShowAllPlayers) {
            for (ServerPlayer other : level.players()) {
                if (other == player || (other.isSpectator() && !player.isSpectator())) continue;
                players.add(new ExplorationMapStatusPayload.Player(other.getScoreboardName(), other.getUUID(), other.getX(), other.getZ(), other.getYRot()));
            }
        }
        float mspt = server.getCurrentSmoothedTickTime();
        if (level == null) { ServerPlayNetworking.send(player, new ExplorationMapStatusPayload(mspt, p.x(), p.z(), List.of(), sendPlayers, players)); return; }
        // Biomas del cuadrado de 64×64 que contiene el punto: de los chunks en memoria y, del resto, del resumen
        // guardado del mapa, en el hilo del mapa; la respuesta sale después desde el hilo del servidor.
        int x0 = Math.floorDiv(p.x(), AREA) * AREA, z0 = Math.floorDiv(p.z(), AREA) * AREA;
        String[] biomes = loadedBiomes(level, x0, z0);
        boolean missing = false; for (String b : biomes) if (b == null) { missing = true; break; }
        if (!missing) { ServerPlayNetworking.send(player, new ExplorationMapStatusPayload(mspt, p.x(), p.z(), List.of(biomes), sendPlayers, players)); return; }
        boolean withPlayers = sendPlayers;
        ExplorationMapService.savedBiomes(server, p.dimension(), x0, z0, CELLS, biomes, filled -> server.execute(() -> {
            if (!player.hasDisconnected()) ServerPlayNetworking.send(player, new ExplorationMapStatusPayload(mspt, p.x(), p.z(), java.util.Arrays.asList(filled), withPlayers, players));
        }));
    }

    private static final int AREA = ExplorationMapStatusPayload.AREA, CELLS = ExplorationMapStatusPayload.CELLS;

    private static ServerLevel level(MinecraftServer server, String dimension) {
        Identifier id = Identifier.tryParse(dimension);
        return id == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    /**
     * Bioma de superficie de cada celda de 4×4 del cuadrado, tomado de los chunks completos en memoria; null en las
     * celdas cuyo chunk no está cargado. Directo del chunk: level.getBiome difumina con los cuartos vecinos y, en el
     * borde de lo cargado, los que caen en chunks sin cargar salen como Plains.
     */
    private static String[] loadedBiomes(ServerLevel level, int x0, int z0) {
        String[] out = new String[CELLS * CELLS];
        for (int cz = 0; cz < CELLS; cz++) for (int cx = 0; cx < CELLS; cx++) {
            int x = x0 + cx * 4 + 2, z = z0 + cz * 4 + 2;
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) - 1;
            out[cz * CELLS + cx] = chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2).unwrapKey().map(k -> k.identifier().toString()).orElse("");
        }
        return out;
    }
}
