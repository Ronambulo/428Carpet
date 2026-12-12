package smp.carpet428;

import carpet.api.settings.Rule;
import carpet.api.settings.RuleCategory;

/** Reglas de 428 Carpet que activan o configuran piezas del propio mod (las de juego estan en {@link Carpet428Settings}). */
public class Settings428 {
    @Rule(categories = {"428", RuleCategory.FEATURE}, options = {"off", "op", "all"})
    public static String syncmaticaSync = "off";

    @Rule(categories = {"428", RuleCategory.FEATURE})
    public static boolean quickDock = true;

    @Rule(categories = {"428", RuleCategory.FEATURE})
    public static boolean todoList = true;

    @Rule(categories = {"428", RuleCategory.FEATURE})
    public static boolean joinMotd = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandStats = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandPerimeters = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandProjects = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandFinder = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandActions = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandGuide = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandViewInventory = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean commandWaypoints = true;

    @Rule(categories = {"428", RuleCategory.COMMAND})
    public static boolean explorationManager = true;

    @Rule(categories = {"428", RuleCategory.FEATURE})
    public static boolean mapShowAllPlayers = true;
}
