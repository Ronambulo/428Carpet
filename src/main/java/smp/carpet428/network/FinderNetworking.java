package smp.carpet428.network;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Carpet428;
import smp.carpet428.Settings428;
import smp.carpet428.finder.FinderContainer;
import smp.carpet428.finder.FinderHints;
import smp.carpet428.finder.FinderItemNames;
import smp.carpet428.finder.FinderPlace;
import smp.carpet428.finder.FinderScanner;
import smp.carpet428.finder.FinderStore;

/** Búsquedas del Finder desde la pantalla Buscar: mismo cálculo que /find y /count, pero el resultado vuelve a la pantalla. */
public final class FinderNetworking {
    public static final String NEAR_ME = "near_me";
    public static final String ALL = "__all__";
    private static final int NEAR_ME_RADIUS = 20;
    private static final int MAX_CONTAINERS = 300;
    private static final Gson GSON = new Gson();

    private FinderNetworking() { }

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(FinderQueryPayload.ID, FinderQueryPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FinderResultPayload.ID, FinderResultPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FinderMarksPayload.ID, FinderMarksPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(FinderQueryPayload.ID, (payload, context) ->
            context.server().execute(() -> handle(context.player(), payload)));
    }

    public static final class Result {
        public String query = "";
        public String item = "";
        public String place = "";
        public String error = "";
        public boolean marked;
        public int total;
        public int stacks;
        public int scanned;
        public int matches;
        public List<Hit> containers = new ArrayList<>();
    }

    public static final class Hit {
        public int x, y, z;
        public String block = "";
        public String place = "";
        public String dimension = "";
        public int amount;
        public int stacks;
        /** Distancia en bloques; -1 si está en otra dimensión. */
        public int dist = -1;
    }

    private static void handle(ServerPlayer player, FinderQueryPayload payload) {
        Result r = new Result();
        r.query = payload.item() == null ? "" : payload.item().trim();
        r.place = payload.place() == null || payload.place().isBlank() ? NEAR_ME : payload.place();
        try {
            run(player, payload, r);
        } catch (RuntimeException e) {
            Carpet428.LOGGER.error("Finder query failed", e);
            r.error = "No se pudo completar la búsqueda; revisa el log del servidor.";
        }
        if (r.containers.size() > MAX_CONTAINERS) r.containers = new ArrayList<>(r.containers.subList(0, MAX_CONTAINERS));
        ServerPlayNetworking.send(player, new FinderResultPayload(GSON.toJson(r)));
    }

    private static void run(ServerPlayer player, FinderQueryPayload payload, Result r) {
        if (!Settings428.commandFinder) { r.error = "El buscador está desactivado en este servidor."; return; }
        String item = FinderItemNames.resolve(r.query);
        if (item == null) { r.error = "Ítem no válido: " + r.query; return; }
        r.item = item;

        List<FinderPlace> places = new ArrayList<>();
        if (NEAR_ME.equalsIgnoreCase(r.place)) {
            places.add(FinderScanner.scanAround(player.level(), player.blockPosition(), NEAR_ME_RADIUS));
        } else if (ALL.equals(r.place)) {
            for (FinderPlace p : FinderStore.all()) if (refresh(player, p)) places.add(p);
            if (places.isEmpty()) { r.error = "No hay almacenes escaneados."; return; }
        } else {
            FinderPlace p = FinderStore.get(r.place);
            if (p == null) { r.error = "No existe el lugar: " + r.place; return; }
            if (!refresh(player, p)) { r.error = "No se pudo actualizar " + p.name + "."; return; }
            places.add(p);
        }

        String playerDim = player.level().dimension().identifier().toString();
        BlockPos at = player.blockPosition();
        List<BlockPos> markHere = new ArrayList<>();
        for (FinderPlace p : places) {
            r.scanned += p.containers.size();
            for (FinderContainer f : p.containers) {
                int amount = f.items.getOrDefault(item, 0);
                if (amount == 0) continue;
                Hit h = new Hit();
                h.x = f.x; h.y = f.y; h.z = f.z;
                h.block = f.blockId == null ? "" : f.blockId.replace("minecraft:", "");
                h.place = p.name;
                h.dimension = p.dimension;
                h.amount = amount;
                h.stacks = f.stacks.getOrDefault(item, 0);
                BlockPos pos = new BlockPos(f.x, f.y, f.z);
                if (playerDim.equals(p.dimension)) {
                    h.dist = (int) Math.round(Math.sqrt(pos.distSqr(at)));
                    markHere.add(pos);
                }
                r.total += amount;
                r.stacks += h.stacks;
                r.matches++;
                r.containers.add(h);
            }
        }
        r.containers.sort(Comparator.comparingInt((Hit h) -> h.dist < 0 ? Integer.MAX_VALUE : h.dist));
        if (payload.mark() && !markHere.isEmpty()) {
            FinderHints.mark(player, places.get(0), markHere);
            r.marked = true;
        }
    }

    /** Cada búsqueda toma una foto nueva del inventario, como /find. */
    private static boolean refresh(ServerPlayer player, FinderPlace place) {
        ServerLevel world = player.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.parse(place.dimension)));
        if (world == null) return false;
        FinderScanner.refreshNow(world, place);
        return true;
    }
}
