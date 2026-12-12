package smp.carpet428.network;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Carpet428Settings;
import smp.carpet428.Settings428;
import smp.carpet428.carefulbreak.CarefulBreakStore;
import smp.carpet428.motd.JoinMotd;
import smp.carpet428.motd.MotdTaskStore;
import smp.carpet428.todo.TodoListStore;

public final class ScreenOpenNetworking {
    private static final Gson GSON = new Gson();
    private static final Type TASK_LIST_TYPE = new TypeToken<List<String>>() {}.getType();

    private ScreenOpenNetworking() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.clientboundPlay().register(DockStatePayload.ID, DockStatePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ScreenOpenRequestPayload.ID, ScreenOpenRequestPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MotdTasksSavePayload.ID, MotdTasksSavePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(TodoActionPayload.ID, TodoActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ScreenOpenRequestPayload.ID, (payload, context) -> context.server().execute(() -> {
            ServerPlayer player = context.player();
            switch (payload.screen()) {
                case "dock" -> sendDockState(player);
                case "perimeters" -> { if (Settings428.commandPerimeters) PerimeterNetworking.sendSnapshot(player, true); }
                case "guide" -> { if (Settings428.commandGuide) GuideNetworking.send(player, true); }
                case "materials", "projects" -> { if (Settings428.commandProjects) MaterialsNetworking.send(player); }
                case "exploration" -> { if (Settings428.explorationManager) ExplorationMapNetworking.open(player); }
                case "actions" -> { if (Settings428.commandActions) CommandPacksNetworking.sendSnapshot(player, true); }
                case "rules" -> { if (player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) CarpetRulesNetworking.sendSnapshot(player, true); }
                case "stats", "registry" -> { if (Settings428.commandStats && player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) StatsNetworking.sendSnapshot(player, true); }
                // Inventarios solo necesita la lista del Registro (bots y offline): sin abrir pantalla ni suscribirse.
                case "inventories" -> { if (Settings428.commandStats && player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) StatsNetworking.sendSnapshot(player, false); }
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(MotdTasksSavePayload.ID, (payload, context) -> context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)) return;
            try {
                List<String> next = GSON.fromJson(payload.json(), TASK_LIST_TYPE);
                MotdTaskStore.replaceAll(next);
                broadcastDockState(context.server());
            } catch (Exception ignored) {
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(TodoActionPayload.ID, (payload, context) -> context.server().execute(() -> {
            ServerPlayer player = context.player();
            if (!Settings428.todoList) return;
            switch (payload.action()) {
                case "add" -> {
                    String note = payload.text() == null ? "" : payload.text().strip();
                    if (!note.isEmpty()) {
                        if (note.length() > 140) note = note.substring(0, 140);
                        String capitalized = Character.toUpperCase(note.charAt(0)) + note.substring(1);
                        TodoListStore.addNote(player.getUUID(), capitalized);
                    }
                    sendDockState(player);
                }
                case "delete" -> {
                    TodoListStore.removeNote(player.getUUID(), payload.index());
                    sendDockState(player);
                }
            }
        }));
    }

    public static void sendDockState(ServerPlayer player) {
        sendDockState(player, false);
    }

    public static void sendDockState(ServerPlayer player, boolean showJoinBanner) {
        if (!ServerPlayNetworking.canSend(player, DockStatePayload.ID)) return;
        DockState state = new DockState();
        state.activeTime = JoinMotd.activeTime();
        state.tasks = MotdTaskStore.all();
        state.todos = Settings428.todoList ? TodoListStore.getNotes(player.getUUID()) : List.of();
        state.isOp = player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
        state.joinMotd = Settings428.joinMotd;
        state.quickDock = Settings428.quickDock;
        state.todoList = Settings428.todoList;
        state.dimension = Carpet428Settings.commandDimension;
        state.cameraMode = Carpet428Settings.cameraMode;
        state.carefulBreak = Carpet428Settings.carefulBreak;
        state.carefulBreakMode = Carpet428Settings.carefulBreak ? CarefulBreakStore.getMode(player.getUUID()) : "off";
        state.showJoinBanner = showJoinBanner && Settings428.joinMotd;
        state.projects = Settings428.commandProjects;
        state.guide = Settings428.commandGuide;
        state.actions = Settings428.commandActions;
        state.perimeters = Settings428.commandPerimeters;
        state.exploration = Settings428.explorationManager;
        state.stats = Settings428.commandStats;
        state.waypoints = Settings428.commandWaypoints;
        if (state.waypoints) {
            List<WaypointInfo> wps = new java.util.ArrayList<>();
            for (smp.carpet428.waypoint.WaypointStore.Waypoint wp : smp.carpet428.waypoint.WaypointStore.all()) {
                WaypointInfo info = new WaypointInfo();
                info.name = wp.name;
                info.dimension = wp.dimension;
                info.x = (int) Math.floor(wp.x);
                info.y = (int) Math.floor(wp.y);
                info.z = (int) Math.floor(wp.z);
                info.createdBy = wp.createdBy;
                info.color = wp.color != null ? wp.color : "";
                info.icon = wp.icon != null ? wp.icon : "";
                wps.add(info);
            }
            state.waypointList = wps;
        }
        state.finder = Settings428.commandFinder;
        if (state.finder) {
            state.finderPlaces = smp.carpet428.finder.FinderStore.all().stream()
                .map(p -> p.name).sorted(String.CASE_INSENSITIVE_ORDER).toList();
        }
        state.viewInv = Settings428.commandViewInventory && state.isOp;
        ServerPlayNetworking.send(player, new DockStatePayload(GSON.toJson(state)));
    }

    public static void broadcastDockState(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            sendDockState(player, false);
        }
    }

    public static final class DockState {
        public String activeTime = "";
        public List<String> tasks = List.of();
        public List<String> todos = List.of();
        public boolean isOp;
        public boolean joinMotd;
        public boolean quickDock;
        public boolean todoList;
        public boolean dimension;
        public String cameraMode = "off";
        public boolean carefulBreak;
        public String carefulBreakMode = "off";
        public boolean showJoinBanner;
        public boolean projects;
        public boolean guide;
        public boolean actions;
        public boolean perimeters;
        public boolean exploration;
        public boolean stats;
        public boolean waypoints;
        public boolean finder;
        public boolean viewInv;
        public List<WaypointInfo> waypointList = List.of();
        public List<String> finderPlaces = List.of();
    }

    public static final class WaypointInfo {
        public String name = "";
        public String dimension = "minecraft:overworld";
        public int x;
        public int y;
        public int z;
        public String createdBy = "";
        public String color = "";
        public String icon = "";
    }
}
