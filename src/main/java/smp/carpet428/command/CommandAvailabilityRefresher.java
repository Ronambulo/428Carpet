package smp.carpet428.command;

import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import smp.carpet428.Carpet428Settings;
import smp.carpet428.Settings428;
import smp.carpet428.network.ScreenOpenNetworking;
import smp.carpet428.stats.PlayerRegistryStore;

public final class CommandAvailabilityRefresher {
    private static boolean lastTodoEnabled;
    private static boolean lastExplorationManagerEnabled;
    private static boolean lastExplorationGuardEnabled;
    private static boolean lastPerimetersEnabled;
    private static boolean lastFinderEnabled;
    private static boolean lastActionsEnabled;
    private static boolean lastJoinMotdEnabled;
    private static boolean lastQuickDockEnabled;
    private static boolean lastGuideEnabled;
    private static boolean lastProjectsEnabled;
    private static boolean lastDimensionEnabled;
    private static boolean lastBotInventoryEnabled;
    private static String lastCameraMode;
    private static boolean lastHatEnabled;
    private static boolean lastCarefulBreakEnabled;
    private static boolean lastViewInventoryEnabled;
    private static boolean lastStatsEnabled;
    private static boolean lastWaypointsEnabled;

    private CommandAvailabilityRefresher() {
    }

    public static void initialize() {
        lastTodoEnabled = Settings428.todoList;
        lastExplorationManagerEnabled = Settings428.explorationManager;
        lastExplorationGuardEnabled = Carpet428Settings.allowPlayerExploration;
        lastPerimetersEnabled = Settings428.commandPerimeters;
        lastFinderEnabled = Settings428.commandFinder;
        lastActionsEnabled = Settings428.commandActions;
        lastJoinMotdEnabled = Settings428.joinMotd;
        lastQuickDockEnabled = Settings428.quickDock;
        lastGuideEnabled = Settings428.commandGuide;
        lastProjectsEnabled = Settings428.commandProjects;
        lastDimensionEnabled = Carpet428Settings.commandDimension;
        lastBotInventoryEnabled = Carpet428Settings.editBotInventory;
        lastCameraMode = Carpet428Settings.cameraMode;
        lastHatEnabled = Carpet428Settings.commandHat;
        lastCarefulBreakEnabled = Carpet428Settings.carefulBreak;
        lastViewInventoryEnabled = Settings428.commandViewInventory;
        lastStatsEnabled = Settings428.commandStats;
        lastWaypointsEnabled = Settings428.commandWaypoints;
    }

    public static void tick(MinecraftServer server) {
        boolean todoEnabled = Settings428.todoList;
        boolean explorationManagerEnabled = Settings428.explorationManager;
        boolean explorationGuardEnabled = Carpet428Settings.allowPlayerExploration;
        boolean perimetersEnabled = Settings428.commandPerimeters;
        boolean finderEnabled = Settings428.commandFinder;
        boolean actionsEnabled = Settings428.commandActions;
        boolean joinMotdEnabled = Settings428.joinMotd;
        boolean quickDockEnabled = Settings428.quickDock;
        boolean guideEnabled = Settings428.commandGuide;
        boolean projectsEnabled = Settings428.commandProjects;
        boolean dimensionEnabled = Carpet428Settings.commandDimension;
        boolean botInventoryEnabled = Carpet428Settings.editBotInventory;
        String cameraMode = Carpet428Settings.cameraMode;
        boolean hatEnabled = Carpet428Settings.commandHat;
        boolean carefulBreakEnabled = Carpet428Settings.carefulBreak;
        boolean viewInventoryEnabled = Settings428.commandViewInventory;
        boolean statsEnabled = Settings428.commandStats;
        boolean waypointsEnabled = Settings428.commandWaypoints;
        if (todoEnabled == lastTodoEnabled
            && explorationManagerEnabled == lastExplorationManagerEnabled
            && explorationGuardEnabled == lastExplorationGuardEnabled
            && perimetersEnabled == lastPerimetersEnabled && finderEnabled == lastFinderEnabled && actionsEnabled == lastActionsEnabled && joinMotdEnabled == lastJoinMotdEnabled && quickDockEnabled == lastQuickDockEnabled && guideEnabled == lastGuideEnabled && projectsEnabled == lastProjectsEnabled && dimensionEnabled == lastDimensionEnabled && botInventoryEnabled == lastBotInventoryEnabled && Objects.equals(cameraMode, lastCameraMode) && hatEnabled == lastHatEnabled && carefulBreakEnabled == lastCarefulBreakEnabled && viewInventoryEnabled == lastViewInventoryEnabled && statsEnabled == lastStatsEnabled && waypointsEnabled == lastWaypointsEnabled) {
            return;
        }

        boolean statsTurnedOn = !lastStatsEnabled && statsEnabled;
        lastTodoEnabled = todoEnabled;
        lastExplorationManagerEnabled = explorationManagerEnabled;
        lastExplorationGuardEnabled = explorationGuardEnabled;
        lastPerimetersEnabled = perimetersEnabled;
        lastFinderEnabled = finderEnabled;
        lastActionsEnabled = actionsEnabled;
        lastJoinMotdEnabled = joinMotdEnabled;
        lastQuickDockEnabled = quickDockEnabled;
        lastGuideEnabled = guideEnabled;
        lastProjectsEnabled = projectsEnabled;
        lastDimensionEnabled = dimensionEnabled;
        lastBotInventoryEnabled = botInventoryEnabled;
        lastCameraMode = cameraMode;
        lastHatEnabled = hatEnabled;
        lastCarefulBreakEnabled = carefulBreakEnabled;
        lastViewInventoryEnabled = viewInventoryEnabled;
        lastStatsEnabled = statsEnabled;
        lastWaypointsEnabled = waypointsEnabled;
        if (statsTurnedOn) {
            PlayerRegistryStore.scanFull(server);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            server.getPlayerList().sendPlayerPermissionLevel(player);
        }
        ScreenOpenNetworking.broadcastDockState(server);
    }
}
