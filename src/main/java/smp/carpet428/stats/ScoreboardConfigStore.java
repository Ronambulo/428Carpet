package smp.carpet428.stats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.Scoreboard;
import smp.carpet428.Carpet428;
import smp.carpet428.Settings428;

public final class ScoreboardConfigStore {
    public static final String TRACKER_DIG_ALL = "carpet428:dig_all";
    public static final String TRACKER_PLACED_BLOCKS = "carpet428:placed_blocks";
    public static final String SIDEBAR_TOTAL_HOLDER = "Total";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path filePath;
    private static Map<String, ObjectiveConfig> objectives = new LinkedHashMap<>();
    private static volatile boolean anyTrackerConfigured;
    private static final ThreadLocal<BlockPos> ACTIVE_BLOCK_POS = new ThreadLocal<>();
    private static volatile boolean sidebarTotalDirty = false;

    private ScoreboardConfigStore() {
    }

    public static final class ObjectiveConfig {
        public boolean totalEnabled;
        public boolean totalHumans = true;
        public boolean totalBots;
        public boolean totalUnknown;
        public String chatAlias = "";
        public String displayNameMarkup = "";
        public String tracker = "";
        public AreaRegion area = new AreaRegion();
    }

    private static final class Data {
        Map<String, ObjectiveConfig> objectives = new LinkedHashMap<>();
    }

    public static synchronized void load(MinecraftServer server) {
        loadFrom(server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(Carpet428.MOD_ID).resolve("scoreboard-config.json"));
    }

    static synchronized void loadFrom(Path file) {
        filePath = file;
        objectives = new LinkedHashMap<>();
        if (Files.notExists(filePath)) {
            recomputeTrackerFlag();
            return;
        }
        try (Reader reader = Files.newBufferedReader(filePath)) {
            Data data = GSON.fromJson(reader, Data.class);
            if (data != null && data.objectives != null) {
                for (Map.Entry<String, ObjectiveConfig> entry : data.objectives.entrySet()) {
                    if (entry.getKey() != null && entry.getValue() != null) {
                        ObjectiveConfig cfg = entry.getValue();
                        cfg.chatAlias = normalizeAlias(cfg.chatAlias);
                        cfg.tracker = cfg.tracker != null ? cfg.tracker.trim() : "";
                        if (cfg.area == null) cfg.area = new AreaRegion();
                        cfg.area.rebuildCache();
                        objectives.put(entry.getKey(), cfg);
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            Carpet428.LOGGER.error("Failed to load scoreboard config from {}", filePath, exception);
            objectives = new LinkedHashMap<>();
        }
        recomputeTrackerFlag();
    }

    public static synchronized ObjectiveConfig getOrDefault(String objectiveName) {
        ObjectiveConfig cfg = objectives.get(objectiveName);
        if (cfg == null) {
            return new ObjectiveConfig();
        }
        ObjectiveConfig copy = new ObjectiveConfig();
        copy.totalEnabled = cfg.totalEnabled;
        copy.totalHumans = cfg.totalHumans;
        copy.totalBots = cfg.totalBots;
        copy.totalUnknown = cfg.totalUnknown;
        copy.chatAlias = cfg.chatAlias != null ? cfg.chatAlias : "";
        copy.displayNameMarkup = cfg.displayNameMarkup != null ? cfg.displayNameMarkup : "";
        copy.tracker = cfg.tracker != null ? cfg.tracker : "";
        copy.area = cfg.area != null ? cfg.area.copy() : new AreaRegion();
        return copy;
    }

    public static synchronized String findAliasConflict(String objectiveName, String alias) {
        String norm = normalizeAlias(alias);
        if (norm.isEmpty()) {
            return null;
        }
        if ("clear".equals(norm)) {
            return "clear (reservado)";
        }
        for (Map.Entry<String, ObjectiveConfig> entry : objectives.entrySet()) {
            if (entry.getKey().equals(objectiveName)) continue;
            if (norm.equals(normalizeAlias(entry.getValue().chatAlias))) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static synchronized void put(String objectiveName, ObjectiveConfig config) {
        if (objectiveName == null || objectiveName.isBlank() || config == null) {
            return;
        }
        config.chatAlias = normalizeAlias(config.chatAlias);
        config.tracker = config.tracker != null ? config.tracker.trim() : "";
        if (config.area == null) config.area = new AreaRegion();
        config.area.rebuildCache();
        objectives.put(objectiveName, config);
        recomputeTrackerFlag();
        save();
    }

    public static synchronized void remove(String objectiveName) {
        if (objectiveName != null && objectives.remove(objectiveName) != null) {
            recomputeTrackerFlag();
            save();
        }
    }

    public static boolean hasAnyTracker() {
        return anyTrackerConfigured;
    }

    private static void recomputeTrackerFlag() {
        boolean found = false;
        for (ObjectiveConfig cfg : objectives.values()) {
            if (cfg.tracker != null && !cfg.tracker.isEmpty()) {
                found = true;
                break;
            }
        }
        anyTrackerConfigured = found;
    }

    public static void setBlockPos(BlockPos pos) {
        if (pos != null) {
            ACTIVE_BLOCK_POS.set(pos);
        }
    }

    public static void clearBlockPos() {
        ACTIVE_BLOCK_POS.remove();
    }

    public static void onStatIncrease(ServerPlayer player, Stat<?> stat, int amount) {
        if (player == null || stat == null || amount <= 0 || !anyTrackerConfigured) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }

        boolean isUsedItem = stat.getType() == Stats.ITEM_USED && stat.getValue() instanceof Item;
        boolean digTool = isUsedItem && isDigTool((Item) stat.getValue());
        boolean blockPlaced = isUsedItem && (stat.getValue() instanceof BlockItem);
        String statTrackerKey = toStatCriterionKey(stat);

        BlockPos activePos = ACTIVE_BLOCK_POS.get();
        BlockPos checkPos = activePos != null ? activePos : player.blockPosition();

        List<String> matched = findMatchingObjectives(player, checkPos, digTool, blockPlaced, statTrackerKey);
        if (matched.isEmpty()) {
            return;
        }
        Scoreboard sb = server.getScoreboard();
        for (String name : matched) {
            for (Objective obj : sb.getObjectives()) {
                if (obj.getName().equals(name)) {
                    sb.getOrCreatePlayerScore(player, obj).add(amount);
                    break;
                }
            }
        }
    }

    private static synchronized List<String> findMatchingObjectives(
        ServerPlayer player,
        BlockPos checkPos,
        boolean digTool,
        boolean blockPlaced,
        String statTrackerKey
    ) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, ObjectiveConfig> entry : objectives.entrySet()) {
            ObjectiveConfig cfg = entry.getValue();
            if (cfg.tracker == null || cfg.tracker.isEmpty()) continue;
            boolean matches = (digTool && TRACKER_DIG_ALL.equals(cfg.tracker))
                || (blockPlaced && TRACKER_PLACED_BLOCKS.equals(cfg.tracker))
                || (statTrackerKey != null && statTrackerKey.equals(cfg.tracker));
            if (!matches) continue;
            if (cfg.area != null && cfg.area.isActive()) {
                if (!cfg.area.contains(player.level().dimension(), checkPos.getX(), checkPos.getZ())) {
                    continue;
                }
            }
            out.add(entry.getKey());
        }
        return out;
    }

    private static boolean isDigTool(Item item) {
        var stack = item.getDefaultInstance();
        return stack.is(ItemTags.PICKAXES)
            || stack.is(ItemTags.SHOVELS)
            || stack.is(ItemTags.AXES)
            || stack.is(ItemTags.HOES)
            || item == Items.SHEARS;
    }

    private static String toStatCriterionKey(Stat<?> stat) {
        Identifier typeId = BuiltInRegistries.STAT_TYPE.getKey(stat.getType());
        if (typeId == null) return null;
        String typePart = typeId.toString().replace(':', '.');
        Object val = stat.getValue();
        Identifier valId = null;
        if (val instanceof Identifier id) {
            valId = id;
        } else if (val instanceof net.minecraft.world.level.block.Block b) {
            valId = BuiltInRegistries.BLOCK.getKey(b);
        } else if (val instanceof Item item) {
            valId = BuiltInRegistries.ITEM.getKey(item);
        } else if (val instanceof net.minecraft.world.entity.EntityType<?> et) {
            valId = BuiltInRegistries.ENTITY_TYPE.getKey(et);
        }
        if (valId == null) return null;
        return typePart + ":" + valId.toString().replace(':', '.');
    }

    public static boolean handleChat(ServerPlayer player, String rawMessage) {
        if (!Settings428.commandStats || player == null || rawMessage == null) {
            return false;
        }
        String trimmed = rawMessage.trim();
        if (!trimmed.startsWith("!!") || trimmed.length() <= 2) {
            return false;
        }
        String alias = normalizeAlias(trimmed.substring(2));
        if (alias.isEmpty()) {
            return false;
        }
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return false;
        }
        Scoreboard sb = server.getScoreboard();
        if ("clear".equals(alias)) {
            sb.setDisplayObjective(DisplaySlot.SIDEBAR, null);
            player.sendOverlayMessage(Component.literal("[Stats] Sidebar limpiada.").withStyle(ChatFormatting.GRAY));
            return true;
        }

        String targetObjective = findObjectiveByAlias(alias);
        if (targetObjective == null) {
            return false;
        }
        Objective obj = null;
        for (Objective candidate : sb.getObjectives()) {
            if (candidate.getName().equals(targetObjective)) {
                obj = candidate;
                break;
            }
        }
        if (obj == null) {
            return false;
        }
        sb.setDisplayObjective(DisplaySlot.SIDEBAR, obj);
        player.sendOverlayMessage(Component.literal("[Stats] Mostrando: " + obj.getName()).withStyle(ChatFormatting.GRAY));
        return true;
    }

    private static synchronized String findObjectiveByAlias(String alias) {
        for (Map.Entry<String, ObjectiveConfig> entry : objectives.entrySet()) {
            if (alias.equals(normalizeAlias(entry.getValue().chatAlias))) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static String normalizeAlias(String raw) {
        if (raw == null) return "";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        while (s.startsWith("!")) {
            s = s.substring(1);
        }
        return s.replaceAll("\\s+", "");
    }

    public static boolean isOwnerIncluded(String objectiveName, String ownerName) {
        return isOwnerIncluded(getOrDefault(objectiveName), ownerName);
    }

    public static boolean isOwnerIncluded(ObjectiveConfig cfg, String ownerName) {
        return PlayerRegistryStore.isNameIncluded(ownerName, cfg.totalHumans, cfg.totalBots, cfg.totalUnknown);
    }

    public static int computeSidebarTotal(Scoreboard scoreboard, Objective objective) {
        if (scoreboard == null || objective == null) {
            return 0;
        }
        ObjectiveConfig cfg = getOrDefault(objective.getName());
        long sum = 0L;
        for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
            if (isOwnerIncluded(cfg, entry.owner())) {
                sum += entry.value();
            }
        }
        if (sum > Integer.MAX_VALUE) return Integer.MAX_VALUE;
        if (sum < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        return (int) sum;
    }

    public static void markSidebarTotalDirty() {
        sidebarTotalDirty = true;
    }

    public static void tick(MinecraftServer server) {
        if (!sidebarTotalDirty || server == null) {
            return;
        }
        sidebarTotalDirty = false;
        ServerScoreboard sb = server.getScoreboard();
        Objective sidebarObj = sb.getDisplayObjective(DisplaySlot.SIDEBAR);
        if (sidebarObj != null && getOrDefault(sidebarObj.getName()).totalEnabled) {
            server.getPlayerList().broadcastAll(createSidebarTotalPacket(sb, sidebarObj));
        }
    }

    public static ClientboundSetScorePacket createSidebarTotalPacket(Scoreboard scoreboard, Objective objective) {
        int total = computeSidebarTotal(scoreboard, objective);
        return new ClientboundSetScorePacket(
            SIDEBAR_TOTAL_HOLDER,
            objective.getName(),
            total,
            Optional.empty(),
            Optional.empty()
        );
    }

    public static void resyncSidebarObjective(MinecraftServer server, Objective objective) {
        if (server == null || objective == null) {
            return;
        }
        ServerScoreboard sb = server.getScoreboard();
        if (sb.getDisplayObjective(DisplaySlot.SIDEBAR) != objective) {
            return;
        }
        for (Packet<?> pkt : buildSidebarScoreSyncPackets(sb, objective)) {
            server.getPlayerList().broadcastAll(pkt);
        }
    }

    private static List<Packet<?>> buildSidebarScoreSyncPackets(ServerScoreboard sb, Objective objective) {
        List<Packet<?>> packets = new ArrayList<>();
        String objName = objective.getName();
        ObjectiveConfig cfg = getOrDefault(objName);
        for (PlayerScoreEntry entry : sb.listPlayerScores(objective)) {
            if (isOwnerIncluded(cfg, entry.owner())) {
                packets.add(new ClientboundSetScorePacket(
                    entry.owner(),
                    objName,
                    entry.value(),
                    Optional.ofNullable(entry.display()),
                    Optional.ofNullable(entry.numberFormatOverride())
                ));
            } else {
                packets.add(new ClientboundResetScorePacket(entry.owner(), objName));
            }
        }
        if (cfg.totalEnabled) {
            packets.add(createSidebarTotalPacket(sb, objective));
        } else {
            packets.add(new ClientboundResetScorePacket(SIDEBAR_TOTAL_HOLDER, objName));
        }
        return packets;
    }

    private static void save() {
        if (filePath == null) {
            return;
        }
        try {
            Files.createDirectories(filePath.getParent());
            Data data = new Data();
            data.objectives = objectives;
            try (Writer writer = Files.newBufferedWriter(filePath)) {
                GSON.toJson(data, writer);
            }
        } catch (IOException exception) {
            Carpet428.LOGGER.error("Failed to save scoreboard config to {}", filePath, exception);
        }
    }
}
