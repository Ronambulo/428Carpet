package smp.carpet428.network;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Settings428;
import smp.carpet428.perimeters.BlockCluster;
import smp.carpet428.perimeters.BotGridManager;
import smp.carpet428.perimeters.Perimeter;
import smp.carpet428.perimeters.PerimeterPresetStore;
import smp.carpet428.perimeters.PerimeterScanner;
import smp.carpet428.perimeters.PerimeterStore;
import smp.carpet428.perimeters.WorldEaterMonitor;

public final class PerimeterNetworking {
    private static final Gson GSON = new GsonBuilder().create();
    private static final int MAX_SNAPSHOT_BYTES = 850_000;

    private PerimeterNetworking() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(PerimeterDataPayload.ID, PerimeterDataPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PerimeterHudPayload.ID, PerimeterHudPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PerimeterActionPayload.ID, PerimeterActionPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(PerimeterActionPayload.ID, (payload, context) ->
            context.server().execute(() -> handleAction(context.player(), context.server(), payload)));
    }

    private static void handleAction(ServerPlayer player, MinecraftServer server, PerimeterActionPayload payload) {
        if (!Settings428.commandPerimeters) return;
        Perimeter p = PerimeterStore.get(payload.perimeterId());
        switch (payload.action()) {
            case "update" -> {
                if (p == null) return;
                if (!PerimeterScanner.start(server, p, player.getStringUUID())) {
                    player.sendSystemMessage(Component.literal("[Perimeters] No se pudo iniciar el escaneo (dimensión inválida).").withStyle(ChatFormatting.RED));
                }
            }
            case "cancel" -> {
                if (p == null) return;
                PerimeterScanner.cancel(p.id);
                broadcastAll(server);
            }
            case "add_palette" -> {
                if (p == null || payload.arg1().isBlank()) return;
                String item = payload.arg1().trim();
                if (!p.palette.contains(item)) {
                    p.palette.add(item);
                    PerimeterScanner.invalidateDirty(p.id);
                    PerimeterStore.save();
                    broadcastSnapshot(server);
                }
            }
            case "remove_palette" -> {
                if (p == null || payload.arg1().isBlank()) return;
                if (p.palette.remove(payload.arg1())) {
                    PerimeterScanner.invalidateDirty(p.id);
                    PerimeterStore.save();
                    broadcastSnapshot(server);
                }
            }
            case "clear_palette" -> {
                if (p == null) return;
                p.palette.clear();
                PerimeterScanner.invalidateDirty(p.id);
                PerimeterStore.save();
                broadcastSnapshot(server);
            }
            case "apply_preset" -> {
                if (p == null) return;
                List<String> preset = PerimeterPresetStore.get(payload.arg1());
                if (preset == null) return;
                p.palette = new ArrayList<>(preset);
                PerimeterScanner.invalidateDirty(p.id);
                PerimeterStore.save();
                broadcastSnapshot(server);
            }
            case "save_preset" -> {
                if (p == null || payload.arg1().isBlank()) return;
                PerimeterPresetStore.put(payload.arg1(), p.palette);
                broadcastSnapshot(server);
            }
            case "delete_preset" -> {
                if (payload.arg1().isBlank()) return;
                if (PerimeterPresetStore.remove(payload.arg1())) {
                    broadcastSnapshot(server);
                }
            }
            case "pin_hud" -> {
                String targetId = (payload.perimeterId() == null || payload.perimeterId().isBlank()) ? null : payload.perimeterId();
                if (targetId != null && PerimeterStore.get(targetId) == null) targetId = null;
                PerimeterStore.setPinnedHud(player.getUUID(), targetId);
                sendSnapshot(player, false);
                sendHud(player);
            }
            case "delete" -> {
                if (p == null) return;
                boolean isOwner = p.requestedBy != null && p.requestedBy.equals(player.getStringUUID());
                if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER) && !isOwner) return;
                if (PerimeterStore.remove(p.id)) {
                    PerimeterScanner.cancel(p.id);
                    broadcastAll(server);
                }
            }
            case "we_toggle" -> {
                if (p == null) return;
                WorldEaterMonitor.onToggle(server, p, !p.weEnabled);
            }
            case "we_spawn_bots" -> {
                if (p == null) return;
                int count = BotGridManager.spawnGrid(server, p);
                p.weActiveBots = BotGridManager.countActiveGridBots(server, p);
                player.sendSystemMessage(Component.literal("[Perimeters] Bots de grilla solicitados: " + count + ".").withStyle(ChatFormatting.AQUA));
                broadcastAll(server);
            }
            case "we_kill_bots" -> {
                if (p == null) return;
                int killed = BotGridManager.killGrid(server, p);
                p.weActiveBots = 0;
                player.sendSystemMessage(Component.literal("[Perimeters] Bots de grilla retirados: " + killed + ".").withStyle(ChatFormatting.GRAY));
                broadcastAll(server);
            }
            case "we_config" -> {
                if (p == null) return;
                try {
                    if (!payload.arg1().isBlank()) {
                        p.weTargetLowY = Math.max(-64, Math.min(320, Integer.parseInt(payload.arg1().trim())));
                    }
                    if (!payload.arg2().isBlank()) {
                        p.weStallSeconds = Math.max(5, Math.min(600, Integer.parseInt(payload.arg2().trim())));
                    }
                    WorldEaterMonitor.onConfigUpdated(p);
                    PerimeterStore.save();
                    broadcastAll(server);
                } catch (NumberFormatException ignored) {}
            }
            case "set_bounds" -> {
                if (p == null || !player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
                String[] parts = payload.arg1().split(",");
                if (parts.length != 6) return;
                try {
                    int x1 = Integer.parseInt(parts[0].trim());
                    int y1 = Math.max(-64, Math.min(320, Integer.parseInt(parts[1].trim())));
                    int z1 = Integer.parseInt(parts[2].trim());
                    int x2 = Integer.parseInt(parts[3].trim());
                    int y2 = Math.max(-64, Math.min(320, Integer.parseInt(parts[4].trim())));
                    int z2 = Integer.parseInt(parts[5].trim());
                    long area = (long) (Math.abs(x2 - x1) + 1) * (long) (Math.abs(z2 - z1) + 1);
                    if (area > 200_000_000L) {
                        player.sendSystemMessage(Component.literal("[Perimeters] El área supera el límite de 200.000.000 bloques.").withStyle(ChatFormatting.RED));
                        return;
                    }
                    p.ensureOrigBounds();
                    p.minX = Math.min(x1, x2);
                    p.minY = Math.min(y1, y2);
                    p.minZ = Math.min(z1, z2);
                    p.maxX = Math.max(x1, x2);
                    p.maxY = Math.max(y1, y2);
                    p.maxZ = Math.max(z1, z2);
                    p.recomputeChunks();
                    p.resetSolidCount();
                    PerimeterScanner.invalidateDirty(p.id);
                    PerimeterStore.save();
                    broadcastAll(server);
                } catch (NumberFormatException ignored) {}
            }
            case "reset_bounds" -> {
                if (p == null || !player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
                p.ensureOrigBounds();
                p.minX = p.origMinX;
                p.minY = p.origMinY;
                p.minZ = p.origMinZ;
                p.maxX = p.origMaxX;
                p.maxY = p.origMaxY;
                p.maxZ = p.origMaxZ;
                p.recomputeChunks();
                p.resetSolidCount();
                PerimeterScanner.invalidateDirty(p.id);
                PerimeterStore.save();
                broadcastAll(server);
            }
        }
    }

    public static void sendSnapshot(ServerPlayer player, boolean openScreen) {
        if (!ServerPlayNetworking.canSend(player, PerimeterDataPayload.ID)) return;
        String pinned = PerimeterStore.getPinnedHud(player.getUUID());
        String json = buildDataSnapshot(player.level().getServer(), pinned);
        ServerPlayNetworking.send(player, new PerimeterDataPayload(json, openScreen, player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)));
    }

    public static void sendHud(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, PerimeterHudPayload.ID)) return;
        if (!Settings428.commandPerimeters) {
            ServerPlayNetworking.send(player, new PerimeterHudPayload(""));
            return;
        }
        String pinnedId = PerimeterStore.getPinnedHud(player.getUUID());
        Perimeter p = pinnedId != null ? PerimeterStore.get(pinnedId) : null;
        if (p == null) {
            ServerPlayNetworking.send(player, new PerimeterHudPayload(""));
            return;
        }
        HudSnapshot hud = new HudSnapshot();
        hud.id = p.id;
        hud.name = p.name;
        hud.dimension = p.dimension;
        hud.complete = p.complete;
        hud.scanning = PerimeterScanner.isScanning(p.id);
        hud.scannedChunks = p.scannedChunks;
        hud.totalChunks = p.totalChunks;
        hud.totalMatchedBlocks = p.totalMatchedBlocks;
        hud.totalClusters = p.clusters.size();
        hud.weEnabled = p.weEnabled;
        hud.weStatus = p.weStatus;
        hud.weCurrentTntY = p.weCurrentTntY;
        hud.weTargetLowY = p.effectiveTargetLowY();
        hud.weLoadedPct = p.weLoadedPct;
        hud.weActiveBots = p.weActiveBots;
        hud.weHint = p.weHint;
        int limit = Math.min(8, p.clusters.size());
        for (int i = 0; i < limit; i++) {
            hud.clusters.add(p.clusters.get(i).copyForNetwork());
        }
        ServerPlayNetworking.send(player, new PerimeterHudPayload(GSON.toJson(hud)));
    }

    public static void broadcastSnapshot(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendSnapshot(player, false);
        }
    }

    public static void broadcastHud(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendHud(player);
        }
    }

    public static void broadcastAll(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendSnapshot(player, false);
            sendHud(player);
        }
    }

    private static String buildDataSnapshot(MinecraftServer server, String pinnedId) {
        DataSnapshot data = new DataSnapshot();
        data.pinnedId = pinnedId;
        data.presets = PerimeterPresetStore.all();

        List<Perimeter> originals = new ArrayList<>(PerimeterStore.all());
        List<Perimeter> visible = new ArrayList<>();
        for (Perimeter orig : originals) {
            visible.add(copyHeader(server, orig));
        }
        data.perimeters = visible;

        int bytes = GSON.toJson(data).getBytes(StandardCharsets.UTF_8).length;
        for (int i = 0; i < visible.size(); i++) {
            Perimeter orig = originals.get(i);
            Perimeter copy = visible.get(i);
            for (BlockCluster c : orig.clusters) {
                BlockCluster netCluster = c.copyForNetwork();
                int cBytes = GSON.toJson(netCluster).getBytes(StandardCharsets.UTF_8).length + 1;
                if (bytes + cBytes > MAX_SNAPSHOT_BYTES) {
                    copy.resultsTruncated = true;
                    break;
                }
                copy.clusters.add(netCluster);
                bytes += cBytes;
            }
        }
        return GSON.toJson(data);
    }

    private static Perimeter copyHeader(MinecraftServer server, Perimeter o) {
        o.ensureOrigBounds();
        Perimeter c = new Perimeter();
        c.id = o.id;
        c.name = o.name;
        c.dimension = o.dimension;
        c.minX = o.minX;
        c.minY = o.minY;
        c.minZ = o.minZ;
        c.maxX = o.maxX;
        c.maxY = o.maxY;
        c.maxZ = o.maxZ;
        c.origMinX = o.origMinX;
        c.origMinY = o.origMinY;
        c.origMinZ = o.origMinZ;
        c.origMaxX = o.origMaxX;
        c.origMaxY = o.origMaxY;
        c.origMaxZ = o.origMaxZ;
        c.hasOrigBounds = o.hasOrigBounds;
        c.scanning = PerimeterScanner.isScanning(o.id);
        c.dirtyChunkCount = PerimeterScanner.dirtyChunkCount(o.id);
        c.palette = new ArrayList<>(o.palette);
        c.scannedChunks = o.scannedChunks;
        c.totalChunks = o.totalChunks;
        c.complete = o.complete;
        c.totalMatchedBlocks = o.totalMatchedBlocks;
        c.solidBlocks = o.solidBlocks;
        c.solidCounted = o.solidCounted;
        c.composition = o.composition == null ? new java.util.HashMap<>() : new java.util.HashMap<>(o.composition);
        c.resultsTruncated = o.resultsTruncated;
        c.createdAt = o.createdAt;
        c.lastScanAt = o.lastScanAt;
        c.requestedBy = o.requestedBy;
        c.weEnabled = o.weEnabled;
        c.weTargetLowY = o.effectiveTargetLowY();
        c.weStallSeconds = o.weStallSeconds;
        c.weStatus = o.weStatus;
        c.weCurrentTntY = o.weCurrentTntY;
        c.weLoadedPct = o.weLoadedPct;
        c.weActiveBots = server != null ? BotGridManager.countActiveGridBots(server, o) : o.weActiveBots;
        c.wePreviewBots = server != null ? BotGridManager.previewCount(server, o) : o.wePreviewBots;
        c.weHint = o.weHint;
        return c;
    }

    public static final class DataSnapshot {
        public String pinnedId;
        public List<Perimeter> perimeters = new ArrayList<>();
        public Map<String, List<String>> presets = Map.of();
    }

    public static final class HudSnapshot {
        public String id;
        public String name;
        public String dimension;
        public boolean complete;
        public boolean scanning;
        public int scannedChunks;
        public int totalChunks;
        public int totalMatchedBlocks;
        public int totalClusters;
        public boolean weEnabled;
        public String weStatus;
        public int weCurrentTntY = Integer.MIN_VALUE;
        public int weTargetLowY;
        public int weLoadedPct;
        public int weActiveBots;
        public String weHint;
        public List<BlockCluster> clusters = new ArrayList<>();
    }
}
