package smp.carpet428.client;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import smp.carpet428.client.ui.Theme428;
import smp.carpet428.client.ui.UiScreen;
import smp.carpet428.client.ui.UiTextField;
import smp.carpet428.network.CarpetRuleSetPayload;
import smp.carpet428.network.CarpetRulesNetworking.RuleSnapshot;

/**
 * Reglas de Carpet y de los mods: barra lateral (Todas / Favoritas / Modificadas, categorías de 428 y mods),
 * filas con interruptor, desplegable o campo según el tipo, "↺ default" explícito y fila expandible.
 */
public final class CarpetRulesScreen extends UiScreen {
    private static final Gson GSON = new Gson();
    private static final Type TYPE = new TypeToken<List<RuleSnapshot>>() {}.getType();
    private static final int AMBER = 0xFFE8C07A;

    private static final int SIDEBAR_W = 150;
    private static final int SIDE_ROW_H = 18;
    private static final int SIDE_GROUP_H = 18;
    private static final int ROW_H = 34;
    private static final int ROW_GAP = 3;
    private static final int RESET_W = 64;
    private static final int ENUM_W = 86;
    private static final int FIELD_W = 70;
    private static final int POPUP_ROW_H = 14;
    private static final int POPUP_MAX_ROWS = 9;

    /** Se mantiene entre aperturas de la pantalla durante la sesión. */
    private static boolean saveDefault = true;

    private static final Map<String, String> CARPET428_FOLDERS = Map.ofEntries(
        Map.entry("syncmaticaSync", "Syncmatica"),
        Map.entry("reloadFakePlayers", "Bots"),
        Map.entry("editBotInventory", "Bots"),
        Map.entry("todoList", "HUD y menú"),
        Map.entry("joinMotd", "HUD y menú"),
        Map.entry("quickDock", "HUD y menú"),
        Map.entry("explorationManager", "HUD y menú"),
        Map.entry("allowPlayerExploration", "HUD y menú"),
        Map.entry("mapShowAllPlayers", "HUD y menú"),
        Map.entry("commandPerimeters", "Comandos"),
        Map.entry("commandFinder", "Comandos"),
        Map.entry("commandActions", "Comandos"),
        Map.entry("commandGuide", "Comandos"),
        Map.entry("commandProjects", "Comandos"),
        Map.entry("commandDimension", "Comandos"),
        Map.entry("commandHat", "Comandos"),
        Map.entry("commandViewInventory", "Comandos"),
        Map.entry("commandStats", "Comandos"),
        Map.entry("commandWaypoints", "Comandos"),
        Map.entry("phantomSpawning", "Mundo y mecánicas"),
        Map.entry("aeStackableShulkersFixes", "Mundo y mecánicas"),
        Map.entry("endermanGriefing", "Mundo y mecánicas"),
        Map.entry("cameraMode", "Mundo y mecánicas"),
        Map.entry("carefulBreak", "Mundo y mecánicas"),
        Map.entry("updateSuppressionCrashFix", "Mundo y mecánicas")
    );

    private enum Kind { BOOL, ENUM, TEXT }
    private enum Popup { NONE, SAVE, ENUM }

    private List<RuleSnapshot> rules;
    private String scope = "ALL"; // ALL, FAV, MODIFIED, CAT:<carpeta 428>, MOD:<mod>, SUB:<mod>/<categoría>
    private final java.util.Set<String> expandedMods = new java.util.HashSet<>();
    private String expandedKey;
    private String statusMessage = "";
    private boolean statusError;
    private long statusUntil;

    private double sideScroll, targetSideScroll;
    private double listScroll, targetListScroll;
    private boolean draggingScrollbar;

    private UiTextField searchField;

    // Edición en línea de valores numéricos / texto libre
    private String editingKey;
    private UiTextField valueField;
    // Valores sugeridos bajo el campo en edición (geometría del último frame)
    private List<String> editOptions = List.of();
    private int editOptX, editOptY, editOptW;

    // Desplegables (modo de guardado y valores de enums)
    private Popup popup = Popup.NONE;
    private RuleSnapshot popupRule;
    private List<String> popupOptions = List.of();
    private int popupX, popupY, popupW, popupScroll;

    // Geometría del selector de la cabecera en el último frame
    private int saveBtnX, saveBtnY, saveBtnW;

    public CarpetRulesScreen(String json) {
        super(Component.literal("Reglas"));
        this.rules = decode(json);
    }

    public void replaceData(String json, String status, boolean error) {
        this.rules = decode(json);
        if (status != null && !status.isEmpty()) setStatus(status, error);
        if (editingKey != null && find(editingKey) == null) closeInlineEdit();
        if (popup == Popup.ENUM && (popupRule == null || find(key(popupRule)) == null)) popup = Popup.NONE;
    }

    // ------------------------------------------------------------------ init / layout

    private void layoutPanel() {
        computeStandardPanel();
    }

    @Override
    protected void init() {
        String prevQuery = searchField != null ? searchField.getValue() : "";
        String prevEdit = valueField != null ? valueField.getValue() : null;
        clearWidgets();
        layoutPanel();

        searchField = new UiTextField(font, contentX(), panelY + 52, contentW(), 20, "Regla, descripción o categoría…");
        searchField.setMaxLength(80);
        searchField.setValue(prevQuery);
        searchField.setResponder(s -> {
            targetListScroll = 0;
            listScroll = 0;
        });
        addWidget(searchField);

        if (editingKey != null) {
            RuleSnapshot r = find(editingKey);
            if (r == null) {
                editingKey = null;
                valueField = null;
            } else {
                valueField = new UiTextField(font, 0, 0, FIELD_W, 16, "");
                valueField.setMaxLength(128);
                valueField.setValue(prevEdit != null ? prevEdit : r.value);
                addWidget(valueField);
                setFocused(valueField);
                valueField.setFocused(true);
            }
        } else {
            valueField = null;
        }
    }

    private int contentX() { return panelX + SIDEBAR_W + 10; }
    private int contentW() { return panelW - SIDEBAR_W - 22; }
    private int listX() { return contentX(); }
    private int listW() { return contentW() - 6; }
    private int listTop() { return panelY + 80; }
    private int listBottom() { return panelY + panelH - 36; }
    private int sideTop() { return panelY + 50; }
    private int sideBottom() { return panelY + panelH - 36; }

    // ------------------------------------------------------------------ datos

    private static String key(RuleSnapshot r) {
        return r.managerId + "/" + r.name;
    }

    private RuleSnapshot find(String key) {
        for (RuleSnapshot r : rules) if (key(r).equals(key)) return r;
        return null;
    }

    private static boolean is428(RuleSnapshot r) {
        return "428".equals(r.sourceMod);
    }

    private static String modLabel(RuleSnapshot r) {
        if (is428(r)) return "428";
        if (r.sourceMod != null && !r.sourceMod.isBlank()) return r.sourceMod;
        return r.managerId != null ? r.managerId : "Carpet";
    }

    private static String folder428(RuleSnapshot r) {
        return CARPET428_FOLDERS.getOrDefault(r.name, "Otras");
    }

    private static Kind kind(RuleSnapshot r) {
        if (r.isBoolean) return Kind.BOOL;
        if (r.strict && r.suggestions != null && !r.suggestions.isEmpty()) return Kind.ENUM;
        return Kind.TEXT;
    }

    private static String commandFor(RuleSnapshot r) {
        String id = r.managerId != null && !r.managerId.isBlank() ? r.managerId : "carpet";
        return "/" + id + " " + r.name + " " + r.value;
    }

    private List<RuleSnapshot> filteredRules() {
        String q = searchField != null ? searchField.getValue().trim().toLowerCase(Locale.ROOT) : "";
        List<RuleSnapshot> out = new ArrayList<>();
        for (RuleSnapshot r : rules) {
            if ("FAV".equals(scope) && !Favorites.has(key(r))) continue;
            if ("MODIFIED".equals(scope) && r.isDefault) continue;
            if (scope.startsWith("CAT:") && (!is428(r) || !folder428(r).equals(scope.substring(4)))) continue;
            if (scope.startsWith("MOD:") && (is428(r) || !modLabel(r).equals(scope.substring(4)))) continue;
            if (scope.startsWith("SUB:")) {
                String rest = scope.substring(4);
                int slash = rest.indexOf('/');
                if (is428(r) || !modLabel(r).equals(rest.substring(0, slash)) || !modCategory(r).equals(rest.substring(slash + 1))) continue;
            }
            if (!q.isEmpty() && !matches(r, q)) continue;
            out.add(r);
        }
        return out;
    }

    private static boolean matches(RuleSnapshot r, String q) {
        if (contains(r.name, q) || contains(r.displayName, q) || contains(r.description, q) || contains(modLabel(r), q)) return true;
        if (r.categories != null) for (String cat : r.categories) if (contains(cat, q)) return true;
        return false;
    }

    private static boolean contains(String s, String q) {
        return s != null && s.toLowerCase(Locale.ROOT).contains(q);
    }

    private record SideItem(String id, String label, int count, boolean group, boolean dot, int depth, String mod, boolean expanded) {
        SideItem(String id, String label, int count, boolean group, boolean dot) {
            this(id, label, count, group, dot, 0, null, false);
        }
        int height() { return group ? SIDE_GROUP_H : SIDE_ROW_H; }
    }

    /** Categoría de una regla dentro de su mod (la primera que no sea el propio mod ni genérica). */
    private static String modCategory(RuleSnapshot r) {
        if (("Aeternum".equalsIgnoreCase(r.sourceMod) || "428".equalsIgnoreCase(r.sourceMod)) && r.name != null) {
            String mapped = CARPET428_FOLDERS.get(r.name);
            if (mapped != null) return mapped;
        }
        if (r.categories == null || r.categories.isEmpty()) return "General";
        String source = modLabel(r);
        String fallback = null;
        for (String cat : r.categories) {
            if (cat == null || cat.isBlank()) continue;
            String low = cat.toLowerCase(Locale.ROOT);
            if (low.equalsIgnoreCase(source) || low.equalsIgnoreCase(r.managerId)
                || low.equals("428") || low.equals("chronos") || low.equals("tis")
                || low.equals("ams") || low.equals("extra") || low.equals("org")) continue;
            if (low.equals("feature") || low.equals("command") || low.equals("experimental")) {
                if (fallback == null) fallback = formatCategory(cat);
                continue;
            }
            return formatCategory(cat);
        }
        return fallback != null ? fallback : "General";
    }

    private static String formatCategory(String raw) {
        String low = raw.toLowerCase(Locale.ROOT);
        if (low.equals("tnt")) return "TNT";
        if (low.equals("hud")) return "HUD";
        return Character.toUpperCase(low.charAt(0)) + low.substring(1);
    }

    private List<SideItem> sideItems() {
        List<SideItem> out = new ArrayList<>();
        int fav = 0, mod = 0;
        Map<String, Integer> cats = new LinkedHashMap<>();
        Map<String, Integer> mods = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> modCats = new LinkedHashMap<>();
        for (RuleSnapshot r : rules) {
            if (Favorites.has(key(r))) fav++;
            if (!r.isDefault) mod++;
            if (is428(r)) cats.merge(folder428(r), 1, Integer::sum);
            else {
                mods.merge(modLabel(r), 1, Integer::sum);
                modCats.computeIfAbsent(modLabel(r), k -> new LinkedHashMap<>()).merge(modCategory(r), 1, Integer::sum);
            }
        }
        out.add(new SideItem("ALL", "Todas", rules.size(), false, false));
        out.add(new SideItem("FAV", "★ Favoritas", fav, false, false));
        out.add(new SideItem("MODIFIED", "Modificadas", mod, false, true));

        if (!cats.isEmpty()) {
            out.add(new SideItem("", "428", 0, true, false));
            List<Map.Entry<String, Integer>> list = new ArrayList<>(cats.entrySet());
            list.sort((a, b) -> {
                if (a.getKey().equals("Otras")) return 1;
                if (b.getKey().equals("Otras")) return -1;
                int c = Integer.compare(b.getValue(), a.getValue());
                return c != 0 ? c : a.getKey().compareToIgnoreCase(b.getKey());
            });
            for (var e : list) out.add(new SideItem("CAT:" + e.getKey(), e.getKey(), e.getValue(), false, false));
        }
        if (!mods.isEmpty()) {
            out.add(new SideItem("", "Mods", 0, true, false));
            List<String> names = new ArrayList<>(mods.keySet());
            names.sort((a, b) -> {
                if (a.equals("Carpet")) return -1;
                if (b.equals("Carpet")) return 1;
                return a.compareToIgnoreCase(b);
            });
            for (String n : names) {
                boolean open = expandedMods.contains(n);
                out.add(new SideItem("MOD:" + n, n, mods.get(n), false, false, 0, n, open));
                if (!open) continue;
                List<Map.Entry<String, Integer>> subs = new ArrayList<>(modCats.getOrDefault(n, Map.of()).entrySet());
                subs.sort((a, b) -> {
                    if (a.getKey().equals("General")) return 1;
                    if (b.getKey().equals("General")) return -1;
                    return a.getKey().compareToIgnoreCase(b.getKey());
                });
                for (var e : subs) out.add(new SideItem("SUB:" + n + "/" + e.getKey(), e.getKey(), e.getValue(), false, false, 1, null, false));
            }
        }
        return out;
    }

    private static int sideContentH(List<SideItem> items) {
        int h = 0;
        for (SideItem it : items) h += it.height();
        return h;
    }

    // ------------------------------------------------------------------ filas

    /** Geometría de una fila de regla a partir de su y en pantalla. */
    private final class Row {
        final RuleSnapshot r;
        final Kind kind;
        final boolean expanded;
        final List<FormattedCharSequence> lines;
        final int offset, height;
        int y;

        Row(RuleSnapshot r, int offset) {
            this.r = r;
            this.kind = kind(r);
            this.offset = offset;
            this.expanded = key(r).equals(expandedKey);
            if (expanded) {
                String desc = r.description != null && !r.description.isBlank() ? r.description : "Sin descripción.";
                lines = font.split(Component.literal(desc), Math.max(60, textMaxW()));
                height = Math.max(ROW_H, 21 + lines.size() * 10 + 16);
            } else {
                lines = List.of();
                height = ROW_H;
            }
        }

        int x() { return listX(); }
        int w() { return listW(); }
        int starX() { return x() + 6; }
        int textX() { return x() + 20; }
        int resetX() { return x() + w() - 6 - RESET_W; }
        int ctrlW() { return kind == Kind.BOOL ? 22 : kind == Kind.ENUM ? ENUM_W : FIELD_W; }
        int ctrlH() { return kind == Kind.BOOL ? 12 : 16; }
        int ctrlX() { return resetX() - 8 - ctrlW(); }
        int ctrlY() { return y + (ROW_H - ctrlH()) / 2; }
        int resetY() { return y + (ROW_H - 16) / 2; }
        int textMaxW() { return ctrlX() - textX() - 10; }

        boolean overStar(double mx, double my) { return mx >= starX() - 2 && mx < starX() + 10 && my >= y + 5 && my < y + 18; }
        boolean overCtrl(double mx, double my) {
            return mx >= ctrlX() - 2 && mx < ctrlX() + ctrlW() + 2 && my >= ctrlY() - 2 && my < ctrlY() + ctrlH() + 2;
        }
        boolean overReset(double mx, double my) {
            return !r.isDefault && mx >= resetX() && mx < resetX() + RESET_W && my >= resetY() && my < resetY() + 16;
        }
        int copyX() {
            String meta = metaText();
            return textX() + font.width(meta);
        }
        int copyY() { return y + height - 13; }
        String copyLabel() {
            String id = r.managerId != null && !r.managerId.isBlank() ? r.managerId : "carpet";
            return "Copiar /" + id;
        }
        boolean overCopy(double mx, double my) {
            if (!expanded) return false;
            int cx = copyX();
            return mx >= cx && mx < cx + font.width(copyLabel()) && my >= copyY() - 1 && my < copyY() + 9;
        }
        String metaText() {
            String cats = r.categories == null || r.categories.isEmpty() ? "—" : String.join(", ", r.categories);
            String text = "Por defecto: " + r.defaultValue + "  ·  Categorías: " + cats + "  ·  ";
            int max = w() - 26 - font.width(copyLabel());
            if (font.width(text) > max) {
                text = Theme428.ellipsize(font, text.substring(0, text.length() - 5), max - font.width("  ·  ")) + "  ·  ";
            }
            return text;
        }
    }

    private List<Row> buildRows(List<RuleSnapshot> shown) {
        List<Row> rows = new ArrayList<>(shown.size());
        int off = 0;
        for (RuleSnapshot r : shown) {
            Row row = new Row(r, off);
            rows.add(row);
            off += row.height + ROW_GAP;
        }
        return rows;
    }

    private static int contentH(List<Row> rows) {
        if (rows.isEmpty()) return 0;
        Row last = rows.get(rows.size() - 1);
        return last.offset + last.height;
    }

    private int maxListScroll(List<Row> rows) {
        return Math.max(0, contentH(rows) - (listBottom() - listTop()));
    }

    private void placeRows(List<Row> rows) {
        int base = listTop() - (int) Math.round(listScroll);
        for (Row row : rows) row.y = base + row.offset;
    }

    // ------------------------------------------------------------------ acciones

    private void setRule(RuleSnapshot r, String value) {
        ClientPlayNetworking.send(new CarpetRuleSetPayload(r.managerId, r.name, value, saveDefault, false));
    }

    private void resetRule(RuleSnapshot r) {
        ClientPlayNetworking.send(new CarpetRuleSetPayload(r.managerId, r.name, r.defaultValue, saveDefault, true));
    }

    private void setStatus(String msg, boolean error) {
        statusMessage = msg;
        statusError = error;
        statusUntil = Util.getMillis() + 6000;
    }

    private void openInlineEdit(RuleSnapshot r) {
        editingKey = key(r);
        valueField = null;
        init();
    }

    private void closeInlineEdit() {
        editingKey = null;
        editOptions = List.of();
        if (valueField != null) removeWidget(valueField);
        valueField = null;
    }

    private void submitInlineEdit() {
        RuleSnapshot r = editingKey != null ? find(editingKey) : null;
        if (r != null && valueField != null) {
            String val = valueField.getValue().trim();
            if (!val.isEmpty() && !val.equals(r.value)) setRule(r, val);
        }
        closeInlineEdit();
    }

    private void openSavePopup() {
        popup = Popup.SAVE;
        popupRule = null;
        popupOptions = List.of("guardar en carpet.conf", "solo esta sesión");
        int w = 0;
        for (String o : popupOptions) w = Math.max(w, font.width(o));
        popupW = Math.max(saveBtnW, w + 24);
        popupX = saveBtnX + saveBtnW - popupW;
        popupY = saveBtnY + 22;
        popupScroll = 0;
    }

    private void openEnumPopup(Row row) {
        popup = Popup.ENUM;
        popupRule = row.r;
        popupOptions = new ArrayList<>(row.r.suggestions);
        int w = 0;
        for (String o : popupOptions) w = Math.max(w, font.width(o));
        popupW = Math.max(row.ctrlW(), w + 24);
        popupX = Math.min(row.ctrlX(), panelX + panelW - 8 - popupW);
        int h = Math.min(POPUP_MAX_ROWS, popupOptions.size()) * POPUP_ROW_H + 4;
        int below = row.ctrlY() + row.ctrlH() + 2;
        popupY = below + h <= panelY + panelH - 4 ? below : row.ctrlY() - 2 - h;
        int cur = popupOptions.indexOf(row.r.value);
        popupScroll = Math.max(0, Math.min(Math.max(0, popupOptions.size() - POPUP_MAX_ROWS), cur - POPUP_MAX_ROWS / 2));
    }

    /** Sugerencias de la regla que encajan con lo escrito; si no encaja ninguna, todas. */
    private static List<String> editSuggestions(RuleSnapshot r, String typed) {
        if (r.suggestions == null || r.suggestions.isEmpty()) return List.of();
        String t = typed == null ? "" : typed.trim().toLowerCase(java.util.Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String o : r.suggestions) if (o.toLowerCase(java.util.Locale.ROOT).startsWith(t)) out.add(o);
        if (out.isEmpty() || (out.size() == 1 && out.get(0).equalsIgnoreCase(t))) out = new ArrayList<>(r.suggestions);
        return out.size() > POPUP_MAX_ROWS ? out.subList(0, POPUP_MAX_ROWS) : out;
    }

    private boolean editOptionsShown() {
        return editingKey != null && valueField != null && !editOptions.isEmpty();
    }

    private int editOptionAt(double mx, double my) {
        if (!editOptionsShown() || mx < editOptX || mx >= editOptX + editOptW) return -1;
        int idx = (int) Math.floor((my - editOptY - 2) / POPUP_ROW_H);
        return my >= editOptY + 2 && idx >= 0 && idx < editOptions.size() ? idx : -1;
    }

    private void drawEditOptions(GuiGraphicsExtractor c, int mx, int my) {
        c.nextStratum();
        RuleSnapshot r = find(editingKey);
        Theme428.drawCard(c, editOptX, editOptY, editOptW, editOptions.size() * POPUP_ROW_H + 4, Theme428.HEADER_BG, Theme428.BORDER_BRIGHT);
        int hoverIdx = editOptionAt(mx, my);
        for (int i = 0; i < editOptions.size(); i++) {
            String opt = editOptions.get(i);
            int ry = editOptY + 2 + i * POPUP_ROW_H;
            boolean hover = i == hoverIdx, sel = r != null && opt.equals(r.value);
            if (hover) c.fill(editOptX + 2, ry, editOptX + editOptW - 2, ry + POPUP_ROW_H, Theme428.CARD_HOVER);
            if (sel) c.text(font, "✔", editOptX + 6, ry + 3, Theme428.TEXT_PRIMARY, false);
            c.text(font, Theme428.ellipsize(font, opt, editOptW - 24), editOptX + 18, ry + 3,
                sel || hover ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY, false);
        }
    }

    private int popupH() {
        return Math.min(POPUP_MAX_ROWS, popupOptions.size()) * POPUP_ROW_H + 4;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void extractRenderState(GuiGraphicsExtractor c, int mouseX, int mouseY, float delta) {
        layoutPanel();
        boolean popupOpen = popup != Popup.NONE;
        int mx = popupOpen ? -10000 : mouseX;
        int my = popupOpen ? -10000 : mouseY;

        List<SideItem> side = sideItems();
        List<RuleSnapshot> shown = filteredRules();
        List<Row> rows = buildRows(shown);

        int sTop = sideTop(), sBottom = sideBottom();
        int maxS = Math.max(0, sideContentH(side) - (sBottom - sTop));
        targetSideScroll = Math.max(0, Math.min(targetSideScroll, maxS));
        sideScroll += (targetSideScroll - sideScroll) * Math.min(1.0, delta * 0.45 + 0.25);

        int lTop = listTop(), lBottom = listBottom();
        int maxL = maxListScroll(rows);
        targetListScroll = Math.max(0, Math.min(targetListScroll, maxL));
        listScroll += (targetListScroll - listScroll) * Math.min(1.0, delta * 0.45 + 0.25);
        listScroll = Math.max(0, Math.min(listScroll, maxL));
        placeRows(rows);

        extractBackground(c, mouseX, mouseY, delta);
        long modCount = rules.stream().filter(r -> !r.isDefault).count();
        drawWindowFrame(c, "Reglas", rules.size() + " reglas  ·  " + modCount + " modificadas");
        drawCloseButton(c, mx, my);
        drawSaveSelector(c, mx, my);

        drawSidebar(c, side, mx, my);

        if (searchField != null) searchField.renderBox(c, contentX(), panelY + 52, contentW(), 20, mx, my, delta);

        String tooltip = null;
        if (rows.isEmpty()) {
            String empty = "FAV".equals(scope) && (searchField == null || searchField.getValue().isBlank())
                ? "Aún no hay favoritas  ·  pulsa ★ en una regla para fijarla"
                : "No hay reglas que coincidan.";
            c.centeredText(font, empty, listX() + listW() / 2, lTop + (lBottom - lTop) / 2 - 4, Theme428.TEXT_SECONDARY);
        } else {
            c.enableScissor(listX() - 2, lTop, panelX + panelW - 4, lBottom);
            boolean editVisible = false;
            for (Row row : rows) {
                if (row.y + row.height < lTop || row.y > lBottom) continue;
                boolean inArea = my >= lTop && my < lBottom;
                String tip = drawRow(c, row, inArea ? mx : -10000, inArea ? my : -10000, delta, mouseX, mouseY);
                if (tip != null) tooltip = tip;
                if (key(row.r).equals(editingKey)) editVisible = row.y + ROW_H > lTop && row.y < lBottom;
            }
            c.disableScissor();
            if (editingKey != null && !editVisible) closeInlineEdit();
            Theme428.drawScrollbar(c, panelX + panelW - 10, lTop, lBottom, contentH(rows), lBottom - lTop, listScroll, draggingScrollbar);
        }

        drawFooter(c);
        super.extractRenderState(c, mouseX, mouseY, delta);

        if (popupOpen) {
            drawPopup(c, mouseX, mouseY);
        } else if (editOptionsShown()) {
            drawEditOptions(c, mouseX, mouseY);
        } else if (isCloseButtonHit(mx, my)) {
            c.setTooltipForNextFrame(font, Component.literal("Cerrar"), mx, my);
        } else if (overSaveSelector(mx, my)) {
            c.setTooltipForNextFrame(font, Component.literal(saveDefault
                ? "Cada cambio se escribe también en carpet.conf y se mantiene al reiniciar"
                : "Los cambios solo duran hasta que se reinicie el servidor"), mx, my);
        } else if (tooltip != null) {
            c.setTooltipForNextFrame(font, Component.literal(tooltip), mx, my);
        }
    }

    private void drawSaveSelector(GuiGraphicsExtractor c, int mx, int my) {
        String prefix = "Al cambiar: ";
        String value = saveDefault ? "guardar en carpet.conf" : "solo esta sesión";
        saveBtnW = font.width(prefix + value + " ▾") + 16;
        saveBtnX = panelX + panelW - 36 - saveBtnW;
        saveBtnY = panelY + 10;
        boolean hover = overSaveSelector(mx, my) || popup == Popup.SAVE;
        Theme428.drawCard(c, saveBtnX, saveBtnY, saveBtnW, 20, hover ? Theme428.CARD_HOVER : Theme428.CARD_BG,
            hover ? Theme428.BORDER_BRIGHT : Theme428.BORDER_SUBTLE);
        int tx = saveBtnX + 8;
        c.text(font, prefix, tx, saveBtnY + 6, Theme428.TEXT_SECONDARY, false);
        tx += font.width(prefix);
        c.text(font, value, tx, saveBtnY + 6, Theme428.TEXT_PRIMARY, false);
        tx += font.width(value + " ");
        c.text(font, "▾", tx, saveBtnY + 6, Theme428.TEXT_SECONDARY, false);
    }

    private boolean overSaveSelector(double mx, double my) {
        return saveBtnW > 0 && mx >= saveBtnX && mx < saveBtnX + saveBtnW && my >= saveBtnY && my < saveBtnY + 20;
    }

    private void drawSidebar(GuiGraphicsExtractor c, List<SideItem> items, int mx, int my) {
        int sTop = sideTop(), sBottom = sideBottom();
        c.fill(panelX + 1, panelY + 44, panelX + SIDEBAR_W, panelY + panelH - 32, Theme428.SIDEBAR_BG);
        c.fill(panelX + SIDEBAR_W, panelY + 44, panelX + SIDEBAR_W + 1, panelY + panelH - 32, Theme428.BORDER_SUBTLE);
        c.enableScissor(panelX + 2, sTop, panelX + SIDEBAR_W - 1, sBottom);
        int y = sTop - (int) Math.round(sideScroll);
        for (SideItem it : items) {
            int h = it.height();
            if (y + h >= sTop && y <= sBottom) {
                if (it.group) {
                    c.text(font, it.label.toUpperCase(Locale.ROOT), panelX + 10, y + 7, Theme428.TEXT_MUTED, false);
                } else {
                    boolean sel = it.id.equals(scope);
                    boolean hover = my >= sTop && my < sBottom && mx >= panelX + 4 && mx < panelX + SIDEBAR_W - 4 && my >= y && my < y + h - 2;
                    if (sel) {
                        c.fill(panelX + 4, y, panelX + SIDEBAR_W - 4, y + h - 2, Theme428.CARD_SELECTED);
                        c.fill(panelX + 4, y, panelX + 6, y + h - 2, Theme428.ACCENT_GOLD);
                    } else if (hover) {
                        c.fill(panelX + 4, y, panelX + SIDEBAR_W - 4, y + h - 2, Theme428.CARD_HOVER);
                    }
                    int tx = panelX + 12 + it.depth * 10;
                    if (it.depth > 0) c.fill(panelX + 14, y, panelX + 15, y + h, Theme428.BORDER_SUBTLE);
                    if (it.mod != null) {
                        c.text(font, it.expanded ? "▾" : "▸", tx, y + 5, Theme428.TEXT_MUTED, false);
                        tx += 10;
                    }
                    if (it.dot) {
                        c.fill(tx, y + 6, tx + 4, y + 10, AMBER);
                        tx += 8;
                    }
                    String count = String.valueOf(it.count);
                    int cw = font.width(count);
                    int right = panelX + SIDEBAR_W - 10;
                    c.text(font, count, right - cw, y + 5, Theme428.TEXT_MUTED, false);
                    String label = Theme428.ellipsize(font, it.label, right - cw - 6 - tx);
                    c.text(font, label, tx, y + 5, sel || hover ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY, false);
                }
            }
            y += h;
        }
        c.disableScissor();
    }

    /** Dibuja una fila y devuelve el tooltip que corresponde al ratón, si hay. */
    private String drawRow(GuiGraphicsExtractor c, Row row, int mx, int my, float delta, int realMx, int realMy) {
        RuleSnapshot r = row.r;
        boolean modified = !r.isDefault;
        boolean over = mx >= row.x() && mx < row.x() + row.w() && my >= row.y && my < row.y + row.height;
        int bg = row.expanded ? Theme428.CARD_SELECTED : over ? Theme428.CARD_HOVER : Theme428.CARD_BG;
        Theme428.drawCard(c, row.x(), row.y, row.w(), row.height, bg, row.expanded ? Theme428.BORDER_BRIGHT : Theme428.BORDER_SUBTLE);

        String tip = null;

        // Favorita
        boolean fav = Favorites.has(key(r));
        boolean overStar = row.overStar(mx, my);
        if (fav || over) {
            c.text(font, "★", row.starX(), row.y + 8,
                fav ? (overStar ? Theme428.TEXT_SECONDARY : AMBER) : (overStar ? Theme428.TEXT_PRIMARY : Theme428.BORDER_BRIGHT), false);
        }
        if (overStar) tip = fav ? "Quitar de favoritas" : "Añadir a favoritas";

        // Nombre, mod y descripción
        int tx = row.textX();
        if (modified) {
            c.fill(tx, row.y + 9, tx + 4, row.y + 13, AMBER);
            tx += 8;
        }
        int maxW = row.textMaxW() - (tx - row.textX());
        String name = Theme428.ellipsize(font, r.name, maxW);
        c.text(font, name, tx, row.y + 7, Theme428.TEXT_PRIMARY, true);
        int modX = tx + font.width(name) + 6;
        int modAvail = row.textX() + row.textMaxW() - modX;
        if (modAvail > 20) {
            c.text(font, Theme428.ellipsize(font, modLabel(r), modAvail), modX, row.y + 7, Theme428.TEXT_MUTED, false);
        }
        if (row.expanded) {
            int ly = row.y + 20;
            for (FormattedCharSequence line : row.lines) {
                c.text(font, line, row.textX(), ly, Theme428.TEXT_SECONDARY, false);
                ly += 10;
            }
            String meta = row.metaText();
            c.text(font, meta, row.textX(), row.copyY(), Theme428.TEXT_MUTED, false);
            boolean overCopy = row.overCopy(mx, my);
            int cx = row.copyX();
            c.text(font, row.copyLabel(), cx, row.copyY(), overCopy ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY, false);
            if (overCopy) {
                c.fill(cx, row.copyY() + 9, cx + font.width(row.copyLabel()), row.copyY() + 10, Theme428.TEXT_PRIMARY);
                tip = commandFor(r);
            }
        } else {
            String desc = r.description != null ? r.description : "";
            c.text(font, Theme428.ellipsize(font, desc, row.textMaxW()), row.textX(), row.y + 20, Theme428.TEXT_SECONDARY, false);
        }

        // Control del valor
        boolean overCtrl = row.overCtrl(mx, my);
        int x = row.ctrlX(), y = row.ctrlY();
        switch (row.kind) {
            case BOOL -> {
                boolean on = "true".equalsIgnoreCase(r.value);
                Theme428.drawCard(c, x, y, 22, 12, on ? Theme428.CARD_SELECTED : Theme428.INPUT_BG,
                    on ? Theme428.TEXT_PRIMARY : overCtrl ? Theme428.BORDER_BRIGHT : Theme428.INPUT_BORDER);
                int knobX = on ? x + 13 : x + 2;
                c.fill(knobX, y + 2, knobX + 7, y + 10, on ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY);
                if (overCtrl) tip = on ? "Activada  ·  clic: desactivar" : "Desactivada  ·  clic: activar";
            }
            case ENUM -> {
                boolean open = popup == Popup.ENUM && popupRule != null && key(popupRule).equals(key(r));
                Theme428.drawCard(c, x, y, ENUM_W, 16, overCtrl || open ? Theme428.CARD_HOVER : Theme428.INPUT_BG,
                    overCtrl || open ? Theme428.BORDER_BRIGHT : Theme428.INPUT_BORDER);
                c.text(font, Theme428.ellipsize(font, r.value, ENUM_W - 20), x + 6, y + 4, Theme428.TEXT_PRIMARY, false);
                c.text(font, "▾", x + ENUM_W - 11, y + 4, Theme428.TEXT_SECONDARY, false);
            }
            case TEXT -> {
                if (key(r).equals(editingKey) && valueField != null) {
                    valueField.setBoxBounds(x, y, FIELD_W, 16);
                    valueField.renderBox(c, x, y, FIELD_W, 16, realMx, realMy, delta);
                    editOptions = editSuggestions(r, valueField.getValue());
                    int w = FIELD_W;
                    for (String o : editOptions) w = Math.max(w, font.width(o) + 24);
                    editOptW = w;
                    editOptX = Math.min(x, panelX + panelW - 8 - w);
                    int h = editOptions.size() * POPUP_ROW_H + 4;
                    editOptY = y + 18 + h <= panelY + panelH - 4 ? y + 18 : y - 2 - h;
                } else {
                    Theme428.drawCard(c, x, y, FIELD_W, 16, Theme428.INPUT_BG, overCtrl ? Theme428.BORDER_BRIGHT : Theme428.INPUT_BORDER);
                    c.text(font, Theme428.ellipsize(font, r.value, FIELD_W - 12), x + 6, y + 4, Theme428.TEXT_PRIMARY, false);
                    if (overCtrl) tip = r.suggestions != null && !r.suggestions.isEmpty()
                        ? "Opciones: " + String.join(", ", r.suggestions) + "  ·  clic para editar"
                        : "Clic para editar  ·  Enter aplica, Esc cancela";
                }
            }
        }

        // Restaurar al valor por defecto (solo si está modificada)
        if (modified) {
            boolean overReset = row.overReset(mx, my);
            int rx = row.resetX(), ry = row.resetY();
            if (overReset) Theme428.drawCard(c, rx, ry, RESET_W, 16, Theme428.CARD_HOVER, Theme428.BORDER_BRIGHT);
            String label = Theme428.ellipsize(font, "↺ " + r.defaultValue, RESET_W - 10);
            c.text(font, label, rx + 5, ry + 4, overReset ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY, false);
            if (overReset) tip = "Volver al valor por defecto (" + r.defaultValue + ")";
        }

        return tip;
    }

    private void drawFooter(GuiGraphicsExtractor c) {
        int fy = panelY + panelH - 32;
        Theme428.drawFooter(c, panelX, fy, panelW, panelY + panelH);
        int ty = fy + 12;
        if (!statusMessage.isEmpty() && Util.getMillis() < statusUntil) {
            c.text(font, Theme428.ellipsize(font, statusMessage, panelW - 28), panelX + 14, ty,
                statusError ? AMBER : Theme428.TEXT_PRIMARY, false);
            return;
        }
        int x = panelX + 14;
        c.text(font, "●", x, ty, AMBER, false);
        x += font.width("● ");
        String hint = "modificada respecto al default  ·  clic en la fila para ver la descripción completa  ·  ★ para fijar";
        c.text(font, Theme428.ellipsize(font, hint, panelX + panelW - 14 - x), x, ty, Theme428.TEXT_MUTED, false);
    }

    private void drawPopup(GuiGraphicsExtractor c, int mx, int my) {
        c.nextStratum();
        int h = popupH();
        Theme428.drawCard(c, popupX, popupY, popupW, h, Theme428.HEADER_BG, Theme428.BORDER_BRIGHT);
        String current = popup == Popup.SAVE ? (saveDefault ? popupOptions.get(0) : popupOptions.get(1))
            : popupRule != null ? popupRule.value : null;
        int visible = Math.min(POPUP_MAX_ROWS, popupOptions.size());
        for (int i = 0; i < visible; i++) {
            int idx = i + popupScroll;
            if (idx >= popupOptions.size()) break;
            String opt = popupOptions.get(idx);
            int ry = popupY + 2 + i * POPUP_ROW_H;
            boolean hover = mx >= popupX + 2 && mx < popupX + popupW - 2 && my >= ry && my < ry + POPUP_ROW_H;
            boolean sel = opt.equals(current);
            if (hover) c.fill(popupX + 2, ry, popupX + popupW - 2, ry + POPUP_ROW_H, Theme428.CARD_HOVER);
            if (sel) c.text(font, "✔", popupX + 6, ry + 3, Theme428.TEXT_PRIMARY, false);
            c.text(font, Theme428.ellipsize(font, opt, popupW - 24), popupX + 18, ry + 3,
                sel || hover ? Theme428.TEXT_PRIMARY : Theme428.TEXT_SECONDARY, false);
        }
        if (popupOptions.size() > POPUP_MAX_ROWS) {
            int track = h - 4;
            int thumb = Math.max(8, track * POPUP_MAX_ROWS / popupOptions.size());
            int maxScroll = popupOptions.size() - POPUP_MAX_ROWS;
            int ty = popupY + 2 + (track - thumb) * popupScroll / Math.max(1, maxScroll);
            c.fill(popupX + popupW - 4, ty, popupX + popupW - 2, ty + thumb, Theme428.SCROLLBAR_THUMB);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event428, boolean doubleClick428) {
        double mx = event428.x(), my = event428.y(); int button = MouseButtons428.classic(event428);
        if (popup != Popup.NONE) {
            if (button == 0 && mx >= popupX && mx < popupX + popupW && my >= popupY && my < popupY + popupH()) {
                int idx = (int) ((my - popupY - 2) / POPUP_ROW_H) + popupScroll;
                if (idx >= 0 && idx < popupOptions.size()) {
                    String opt = popupOptions.get(idx);
                    if (popup == Popup.SAVE) {
                        saveDefault = idx == 0;
                    } else if (popupRule != null && !opt.equals(popupRule.value)) {
                        setRule(popupRule, opt);
                    }
                }
            }
            popup = Popup.NONE;
            return true;
        }
        if (button == 0 && isCloseButtonHit(mx, my)) {
            onClose();
            return true;
        }
        if (button == 0 && overSaveSelector(mx, my)) {
            openSavePopup();
            return true;
        }
        if (button == 0 && editOptionAt(mx, my) >= 0) {
            RuleSnapshot r = find(editingKey);
            String opt = editOptions.get(editOptionAt(mx, my));
            if (r != null && !opt.equals(r.value)) setRule(r, opt);
            closeInlineEdit();
            return true;
        }
        if (editingKey != null && valueField != null) {
            int bx = valueField.boxX(), by = valueField.boxY();
            boolean inField = mx >= bx && mx < bx + FIELD_W && my >= by && my < by + 16;
            if (!inField) closeInlineEdit();
        }
        if (super.mouseClicked(event428, doubleClick428)) return true;
        if (button != 0) return false;

        // Barra lateral
        int sTop = sideTop(), sBottom = sideBottom();
        if (mx >= panelX + 2 && mx < panelX + SIDEBAR_W && my >= sTop && my < sBottom) {
            int y = sTop - (int) Math.round(sideScroll);
            for (SideItem it : sideItems()) {
                if (my >= y && my < y + it.height()) {
                    if (it.mod != null && (mx < panelX + 24 || it.id.equals(scope))) {
                        if (!expandedMods.remove(it.mod)) expandedMods.add(it.mod);
                    } else if (it.mod != null) {
                        expandedMods.add(it.mod);
                    }
                    if (!it.group) {
                        scope = it.id;
                        targetListScroll = 0;
                        listScroll = 0;
                    }
                    return true;
                }
                y += it.height();
            }
            return true;
        }

        List<Row> rows = buildRows(filteredRules());
        placeRows(rows);
        int lTop = listTop(), lBottom = listBottom();
        int maxL = maxListScroll(rows);
        if (maxL > 0 && mx >= panelX + panelW - 14 && mx <= panelX + panelW - 4 && my >= lTop && my <= lBottom) {
            draggingScrollbar = true;
            updateListScrollFromMouse(my, rows);
            return true;
        }
        if (my < lTop || my >= lBottom) return false;
        for (Row row : rows) {
            if (mx < row.x() || mx >= row.x() + row.w() || my < row.y || my >= row.y + row.height) continue;
            RuleSnapshot r = row.r;
            if (row.overStar(mx, my)) {
                Favorites.toggle(key(r));
            } else if (row.overReset(mx, my)) {
                resetRule(r);
            } else if (row.overCtrl(mx, my)) {
                switch (row.kind) {
                    case BOOL -> setRule(r, "true".equalsIgnoreCase(r.value) ? "false" : "true");
                    case ENUM -> openEnumPopup(row);
                    case TEXT -> openInlineEdit(r);
                }
            } else if (row.overCopy(mx, my)) {
                String cmd = commandFor(r);
                if (minecraft != null) minecraft.keyboardHandler.setClipboard(cmd);
                setStatus("Copiado al portapapeles: " + cmd, false);
            } else {
                expandedKey = key(r).equals(expandedKey) ? null : key(r);
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event428) {
        int keyCode = event428.key(), scanCode = event428.keycode(), modifiers = event428.modifiers();
        if (popup != Popup.NONE && keyCode == InputConstants.KEY_ESCAPE) {
            popup = Popup.NONE;
            return true;
        }
        if (editingKey != null && (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER)) { // Enter / Enter del teclado numérico
            submitInlineEdit();
            return true;
        }
        if (editingKey != null && keyCode == InputConstants.KEY_ESCAPE) { // Esc cierra primero la edición
            closeInlineEdit();
            return true;
        }
        return super.keyPressed(event428);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double h, double v) {
        if (v == 0) return super.mouseScrolled(mx, my, h, v);
        if (popup != Popup.NONE) {
            int max = Math.max(0, popupOptions.size() - POPUP_MAX_ROWS);
            popupScroll = Math.max(0, Math.min(max, popupScroll - (int) Math.signum(v)));
            return true;
        }
        if (mx >= panelX && mx < panelX + SIDEBAR_W && my >= sideTop() && my < sideBottom()) {
            int max = Math.max(0, sideContentH(sideItems()) - (sideBottom() - sideTop()));
            targetSideScroll = Math.max(0, Math.min(max, targetSideScroll - v * 20));
            return true;
        }
        if (mx >= panelX + SIDEBAR_W && mx < panelX + panelW && my >= listTop() && my < listBottom()) {
            int max = maxListScroll(buildRows(filteredRules()));
            targetListScroll = Math.max(0, Math.min(max, targetListScroll - v * 30));
            return true;
        }
        return super.mouseScrolled(mx, my, h, v);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event428, double dx, double dy) {
        double mx = event428.x(), my = event428.y(); int button = MouseButtons428.classic(event428);
        if (draggingScrollbar && button == 0) {
            updateListScrollFromMouse(my, buildRows(filteredRules()));
            return true;
        }
        return super.mouseDragged(event428, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event428) {
        double mx = event428.x(), my = event428.y(); int button = MouseButtons428.classic(event428);
        if (button == 0 && draggingScrollbar) {
            draggingScrollbar = false;
            return true;
        }
        return super.mouseReleased(event428);
    }

    private void updateListScrollFromMouse(double my, List<Row> rows) {
        int maxScroll = maxListScroll(rows);
        if (maxScroll == 0) return;
        int top = listTop(), viewH = listBottom() - top;
        int totalH = contentH(rows);
        int barH = Math.max(22, viewH * viewH / Math.max(1, totalH));
        double frac = (my - top - barH / 2.0) / Math.max(1.0, viewH - barH);
        targetListScroll = Math.max(0, Math.min(1, frac)) * maxScroll;
        listScroll = targetListScroll;
    }

    private static List<RuleSnapshot> decode(String json) {
        List<RuleSnapshot> res = GSON.fromJson(json, TYPE);
        return res == null ? new ArrayList<>() : res;
    }

    /** Reglas favoritas, por servidor, en config/carpet428/rule_favorites.json. */
    private static final class Favorites {
        private static final Path CFG = FabricLoader.getInstance().getConfigDir().resolve("carpet428/rule_favorites.json");
        private static Map<String, List<String>> data;

        private static String serverKey() {
            ServerData info = Minecraft.getInstance().getCurrentServer();
            if (info != null && info.ip != null) return info.ip.toLowerCase(Locale.ROOT);
            return "local";
        }

        private static List<String> list() {
            if (data == null) {
                data = new LinkedHashMap<>();
                try {
                    if (Files.exists(CFG)) {
                        Map<String, List<String>> read = GSON.fromJson(Files.readString(CFG), new TypeToken<Map<String, List<String>>>() {}.getType());
                        if (read != null) read.forEach((k, v) -> data.put(k, new ArrayList<>(v != null ? v : List.of())));
                    }
                } catch (Exception ignored) { }
            }
            return data.computeIfAbsent(serverKey(), k -> new ArrayList<>());
        }

        static boolean has(String key) {
            return list().contains(key);
        }

        static void toggle(String key) {
            List<String> l = list();
            if (!l.remove(key)) l.add(key);
            try {
                Files.createDirectories(CFG.getParent());
                Files.writeString(CFG, GSON.toJson(data));
            } catch (Exception ignored) { }
        }
    }
}
