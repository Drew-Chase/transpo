package com.github.drewchase.fabric.transpo.client.screen;

import com.github.drewchase.fabric.transpo.bus.BusTier;
import com.github.drewchase.fabric.transpo.client.ClientConfig;
import com.github.drewchase.fabric.transpo.client.ui.BaseComponent;
import com.github.drewchase.fabric.transpo.client.ui.ButtonComponent;
import com.github.drewchase.fabric.transpo.client.ui.Canvas;
import com.github.drewchase.fabric.transpo.client.ui.Components;
import com.github.drewchase.fabric.transpo.client.ui.Containers;
import com.github.drewchase.fabric.transpo.client.ui.FlowLayout;
import com.github.drewchase.fabric.transpo.client.ui.HorizontalAlignment;
import com.github.drewchase.fabric.transpo.client.ui.Insets;
import com.github.drewchase.fabric.transpo.client.ui.LabelComponent;
import com.github.drewchase.fabric.transpo.client.ui.Positioning;
import com.github.drewchase.fabric.transpo.client.ui.ScrollPane;
import com.github.drewchase.fabric.transpo.client.ui.Sizing;
import com.github.drewchase.fabric.transpo.client.ui.Surface;
import com.github.drewchase.fabric.transpo.client.ui.TextBoxComponent;
import com.github.drewchase.fabric.transpo.client.ui.UISounds;
import com.github.drewchase.fabric.transpo.client.ui.UiRoot;
import com.github.drewchase.fabric.transpo.client.ui.VerticalAlignment;
import com.github.drewchase.fabric.transpo.compat.ModPlainScreen;
import com.github.drewchase.fabric.transpo.compat.Vanilla;
import com.github.drewchase.fabric.transpo.config.Setting;
import com.github.drewchase.fabric.transpo.config.Settings;
import com.github.drewchase.fabric.transpo.platform.ClientOnly;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Shows every setting, by group or by search. Changes wait in the screen until they are saved, all at once. */
@ClientOnly
public final class ConfigScreen extends ModPlainScreen {
    private static final String KEY = "screen.transpo.config.";
    private static final int MARGIN = 6;
    private static final int MAX_WIDTH = 430;
    private static final int MAX_HEIGHT = 270;
    private static final int GROUPS_WIDTH = 92;
    private static final int GROUP_HEIGHT = 15;
    private static final int TOP = 26;
    private static final int BOTTOM = 26;
    private static final int SEARCH_WIDTH = 130;
    private static final int INPUT_WIDTH = 84;
    private static final int RESET_WIDTH = 34;
    private static final int SCROLL_WIDTH = 6;
    private static final int SCROLL_STEP = 20;
    private static final int WRONG = 0xFF7070;

    private final @Nullable Screen parent;
    /** What was typed and not saved yet. */
    private final Map<Setting, String> edits = new LinkedHashMap<>();
    private final Map<Setting, Row> rows = new HashMap<>();
    private UiRoot ui;
    private String group = Settings.groups().keySet().iterator().next();
    private String search = "";
    private Page page;
    private ButtonComponent save;
    private ButtonComponent cancel;
    private LabelComponent note;

    public ConfigScreen(@Nullable Screen parent) {
        super(text("title"));
        this.parent = parent;
    }

    public static void openFrom(@Nullable Screen parent) {
        show(new ConfigScreen(parent));
    }

    private static void show(@Nullable Screen screen) {
        Minecraft.getInstance()./*? if >=26.2 {*//*gui.*//*?}*/setScreen(screen);
    }

    private static Component text(String key, Object... values) {
        return Component.translatable(KEY + key, values);
    }

    @Override
    protected void init() {
        super.init();
        boolean opened = ui == null;
        ui = new UiRoot(width, height);
        ui.content().alignment(HorizontalAlignment.CENTER, VerticalAlignment.CENTER);
        build(ui.content(), Math.min(MAX_WIDTH, width - 8), Math.min(MAX_HEIGHT, height - 8));
        fill();
        if (opened) ClientConfig.ask();
    }

    private void build(FlowLayout root, int panelWidth, int panelHeight) {
        FlowLayout panel = Containers.verticalFlow(Sizing.fixed(panelWidth), Sizing.fixed(panelHeight));
        panel.surface(Surface.PANEL);
        LabelComponent title = Components.label(this.title).color(Widgets.TEXT);
        title.positioning(Positioning.absolute(8, 9));
        panel.child(title);
        SearchBox box = new SearchBox(panelWidth - SEARCH_WIDTH - 8, 5, SEARCH_WIDTH, text("search"), typed -> {
            if (typed.strip().equals(search)) return;
            search = typed.strip();
            fill();
        });
        box.text(search);
        panel.child(box);
        int bodyHeight = panelHeight - TOP - BOTTOM;
        FlowLayout groups = Containers.verticalFlow(Sizing.fixed(GROUPS_WIDTH), Sizing.fixed(bodyHeight));
        groups.positioning(Positioning.absolute(MARGIN, TOP));
        for (String name : Settings.groups().keySet()) groups.child(new GroupTab(name));
        panel.child(groups);
        page = new Page(panelWidth - GROUPS_WIDTH - 2 * MARGIN - 4, bodyHeight);
        page.positioning(Positioning.absolute(MARGIN + GROUPS_WIDTH + 4, TOP));
        panel.child(page);
        save = button("save", 56, panelWidth - 62, panelHeight - 22, this::save);
        cancel = button("done", 56, panelWidth - 121, panelHeight - 22, this::onClose);
        ButtonComponent reset = button("reset_all", 56, MARGIN, panelHeight - 22, this::resetAll);
        reset.tooltip(text("reset_all.tooltip"));
        note = Components.label(Component.empty()).color(Widgets.MUTED);
        note.maxWidth(panelWidth - 62 - 121 - 6).lineHeight(9).positioning(Positioning.absolute(MARGIN + 60, panelHeight - 23));
        panel.child(reset).child(cancel).child(save).child(note);
        root.child(panel);
    }

    private static ButtonComponent button(String key, int width, int x, int y, Runnable onPress) {
        ButtonComponent button = Components.button(text(key), pressed -> onPress.run());
        button.sizing(Sizing.fixed(width), Sizing.fixed(16)).positioning(Positioning.absolute(x, y));
        return button;
    }

    /** Shows the settings of the group, or those that match the search. */
    private void fill() {
        rows.clear();
        page.clear();
        boolean searching = !search.isEmpty();
        for (Map.Entry<String, List<Setting>> entry : Settings.groups().entrySet()) {
            if (!searching && !entry.getKey().equals(group)) continue;
            Component title = Component.translatable("config.transpo." + entry.getKey());
            boolean headed = false;
            int tier = 0;
            for (Setting setting : entry.getValue()) {
                if (searching && !matches(setting, title)) continue;
                if (!headed) page.add(searching ? heading(title, Widgets.WHITE) : intro(entry.getKey()));
                headed = true;
                if (setting.tier() != tier) {
                    tier = setting.tier();
                    page.add(heading(text("tier", tier), Vanilla.rgb(BusTier.byOrdinal(tier - 1).color())));
                }
                Row row = new Row(setting);
                rows.put(setting, row);
                page.add(row.layout);
            }
        }
        if (rows.isEmpty()) page.add(heading(text("nothing"), Widgets.LIGHT));
        page.show();
        update();
    }

    private boolean matches(Setting setting, Component title) {
        String all = title.getString() + " " + Component.translatable(setting.text()).getString() + " " + setting.key() + " " + (setting.tier() > 0 ? text("tier", setting.tier()).getString() : "");
        String lower = all.toLowerCase(Locale.ROOT);
        for (String word : search.toLowerCase(Locale.ROOT).split("\\s+")) if (!lower.contains(word)) return false;
        return true;
    }

    private BaseComponent intro(String name) {
        return Components.label(Component.translatable("config.transpo." + name + ".info")).color(Widgets.LIGHT).maxWidth(page.inner()).margins(Insets.of(2));
    }

    private BaseComponent heading(Component text, int color) {
        return Components.label(text).color(color).shadow(true).margins(Insets.of(3));
    }

    /** The values may have changed, on the server or in another screen. */
    public void refresh() {
        if (ui == null) return;
        edits.entrySet().removeIf(edit -> unchanged(edit.getKey(), edit.getValue()));
        rows.values().forEach(Row::show);
        update();
    }

    private static boolean unchanged(Setting setting, String text) {
        Long value = setting.parse(text);
        return value != null && value == setting.get();
    }

    /** What is wrong with a text, or null if it can be saved. */
    private static @Nullable Component problem(Setting setting, String text) {
        Long value = setting.parse(text);
        if (value == null) return text("not_a_number");
        return setting.allows(value) ? null : text("out_of_range", setting.least(), setting.most());
    }

    private void edit(Setting setting, String text) {
        if (unchanged(setting, text)) edits.remove(setting);
        else edits.put(setting, text);
        update();
    }

    private void update() {
        boolean wrong = edits.entrySet().stream().anyMatch(edit -> problem(edit.getKey(), edit.getValue()) != null);
        boolean fixed = Settings.all().stream().anyMatch(setting -> !ClientConfig.editable(setting));
        save.active(!edits.isEmpty() && !wrong);
        cancel.setMessage(text(edits.isEmpty() ? "done" : "cancel"));
        note.color(wrong ? Widgets.ERROR : Widgets.MUTED);
        if (wrong) note.text(text("note.errors"));
        else if (!edits.isEmpty()) note.text(edits.size() == 1 ? text("note.changed.one") : text("note.changed", edits.size()));
        else note.text(fixed ? text("note.read_only") : ClientConfig.remote() ? text("note.server") : Component.empty());
        rows.values().forEach(Row::update);
    }

    private void save() {
        Map<Setting, Long> changes = new LinkedHashMap<>();
        edits.forEach((setting, text) -> {
            Long value = setting.parse(text);
            if (value != null && setting.allows(value) && ClientConfig.editable(setting)) changes.put(setting, value);
        });
        ClientConfig.change(changes);
        edits.clear();
        // A server answers with its new values, which refreshes this again.
        changes.forEach((setting, value) -> {
            if (value != setting.get()) edits.put(setting, setting.format(value));
        });
        update();
    }

    private void resetAll() {
        for (Setting setting : Settings.all()) if (ClientConfig.editable(setting)) reset(setting);
        refresh();
    }

    private void reset(Setting setting) {
        if (setting.get() == setting.fallback()) edits.remove(setting);
        else edits.put(setting, setting.format(setting.fallback()));
    }

    @Override
    public void onClose() {
        show(parent);
    }

    @Override
    protected void draw(Canvas canvas, int mouseX, int mouseY) {
        ui.draw(canvas, mouseX, mouseY);
        ui.drawTooltip(canvas, mouseX, mouseY);
    }

    @Override
    protected boolean pressed(int key, int scanCode, int modifiers) {
        return key != InputConstants.KEY_ESCAPE && ui.keyPressed(key, scanCode, modifiers);
    }

    @Override
    protected boolean typed(char character, int modifiers) {
        return ui.charTyped(character, modifiers);
    }

    @Override
    protected boolean clicked(double mouseX, double mouseY, int button) {
        return ui.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected boolean released(double mouseX, double mouseY, int button) {
        page.release();
        return ui.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean dragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        return page.drag(mouseY) || ui.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    protected boolean scrolled(double mouseX, double mouseY, double amount) {
        return ui.mouseScrolled(mouseX, mouseY, amount);
    }

    /** One group in the list on the left. */
    private final class GroupTab extends BaseComponent {
        private final String name;
        private final Component text;

        private GroupTab(String name) {
            this.name = name;
            text = Component.literal(Widgets.fit(Component.translatable("config.transpo." + name).getString(), GROUPS_WIDTH - 10));
            sizing(Sizing.fixed(GROUPS_WIDTH), Sizing.fixed(GROUP_HEIGHT));
        }

        @Override
        public void draw(Canvas canvas, int mouseX, int mouseY) {
            boolean chosen = search.isEmpty() && name.equals(group);
            if (chosen) Widgets.inset(canvas, x, y, width, height - 1, 0xFF6E6E6E);
            else if (isInBoundingBox(mouseX, mouseY)) canvas.fill(x, y, x + width, y + height - 1, 0x40FFFFFF);
            canvas.drawString(Widgets.font(), text, x + 5, y + 3, chosen ? Widgets.WHITE : Widgets.TEXT, chosen);
            boolean edited = edits.keySet().stream().anyMatch(setting -> setting.group().equals(name));
            if (edited) canvas.fill(x + 1, y + 5, x + 3, y + 9, 0xFFFFAA00);
        }

        @Override
        public boolean onMouseDown(double mouseX, double mouseY, int button) {
            if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
            UISounds.playButtonSound();
            open(name);
            return true;
        }
    }

    /** Shows a group, and ends a search. */
    public void open(String name) {
        group = name;
        search = "";
        init();
    }

    /** The settings on the right, with a scroll bar. */
    private final class Page extends FlowLayout {
        private final ScrollPane pane;
        private final ScrollBar bar;
        private final int view;
        private List<BaseComponent> waiting = new ArrayList<>();

        private Page(int width, int height) {
            super(Sizing.fixed(width), Sizing.fixed(height), false);
            view = height - 4;
            surface(Surface.PANEL_INSET);
            pane = new ScrollPane(width - 4 - SCROLL_WIDTH - 2, view);
            pane.gap(2).positioning(Positioning.absolute(2, 2));
            child(pane);
            bar = new ScrollBar(Widgets.SCROLL_THUMB, Widgets.SCROLL_THUMB_FULL, view, view);
        }

        private int inner() {
            return pane.width() == 0 ? contentWidth(this) : pane.width() - 6;
        }

        private int contentWidth(Page page) {
            return Math.min(MAX_WIDTH, ConfigScreen.this.width - 8) - GROUPS_WIDTH - 2 * MARGIN - 4 - 4 - SCROLL_WIDTH - 2 - 6;
        }

        private void clear() {
            for (BaseComponent child : List.copyOf(pane.children())) pane.removeChild(child);
        }

        private void add(BaseComponent child) {
            waiting.add(child);
        }

        private void show() {
            waiting.forEach(pane::child);
            waiting = new ArrayList<>();
            bar.scrollTo(0);
            fit();
        }

        private void fit() {
            bar.content(pane.contentLength());
            pane.scrollTo(bar.offset());
        }

        private void reveal(BaseComponent row) {
            bar.reveal(row.y() - pane.y() + pane.offset(), row.height());
            pane.scrollTo(bar.offset());
        }

        private boolean drag(double mouseY) {
            boolean dragged = bar.drag(mouseY - y - 2);
            pane.scrollTo(bar.offset());
            return dragged;
        }

        private void release() {
            bar.release();
        }

        @Override
        public void draw(Canvas canvas, int mouseX, int mouseY) {
            super.draw(canvas, mouseX, mouseY);
            int left = x + width - 2 - SCROLL_WIDTH;
            canvas.fill(left, y + 2, left + SCROLL_WIDTH, y + 2 + view, Widgets.TRACK);
            bar.draw(canvas, left, y + 2);
        }

        @Override
        public boolean onMouseDown(double mouseX, double mouseY, int button) {
            if (button == InputConstants.MOUSE_BUTTON_LEFT && mouseX >= width - 2 - SCROLL_WIDTH) {
                bar.grab(mouseY - 2);
                pane.scrollTo(bar.offset());
                return true;
            }
            return super.onMouseDown(mouseX, mouseY, button);
        }

        @Override
        public boolean onMouseScroll(double mouseX, double mouseY, double amount) {
            bar.scrollTo(bar.offset() - (int) Math.round(amount * SCROLL_STEP));
            pane.scrollTo(bar.offset());
            return true;
        }
    }

    /** One setting: its name, its value, and a button that puts the default back. */
    private final class Row {
        private final Setting setting;
        private final FlowLayout layout;
        private final LabelComponent name;
        private final @Nullable Input input;
        private final @Nullable ButtonComponent toggle;
        private final ButtonComponent reset;
        /** Set while the text changes without the player. */
        private boolean showing;
        private @Nullable Component problem;

        private Row(Setting setting) {
            this.setting = setting;
            int nameWidth = page.inner() - INPUT_WIDTH - RESET_WIDTH - 6;
            name = Components.label(Component.translatable(setting.text())).color(Widgets.LIGHT);
            name.horizontalSizing(Sizing.fixed(nameWidth)).margins(Insets.of(2));
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(setting.text()));
            for (String line : wrapped(Component.translatable(setting.text() + ".info").getString())) lines.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
            if (!setting.isSwitch()) lines.add(text("range", setting.least(), setting.most()).copy().withStyle(ChatFormatting.DARK_AQUA));
            lines.add(text("default", shown(setting.fallback())).copy().withStyle(ChatFormatting.DARK_AQUA));
            lines.add(Component.literal(setting.key()).withStyle(ChatFormatting.DARK_GRAY));
            name.tooltip(lines);
            layout = Containers.horizontalFlow(Sizing.fixed(page.inner()), Sizing.fixed(20));
            layout.gap(2).verticalAlignment(VerticalAlignment.CENTER);
            layout.child(name);
            if (setting.isSwitch()) {
                input = null;
                toggle = Components.button(Component.empty(), pressed -> edit(setting, setting.format(1 - value())));
                toggle.sizing(Sizing.fixed(INPUT_WIDTH), Sizing.fixed(16));
                layout.child(toggle);
            } else {
                toggle = null;
                input = new Input(this);
                layout.child(input);
            }
            reset = Components.button(text("reset"), pressed -> {
                reset(setting);
                show();
                ConfigScreen.this.update();
            });
            reset.sizing(Sizing.fixed(RESET_WIDTH), Sizing.fixed(16)).tooltip(text("reset.tooltip", shown(setting.fallback())));
            layout.child(reset);
            show();
        }

        private static List<String> wrapped(String text) {
            List<String> lines = new ArrayList<>();
            StringBuilder line = new StringBuilder();
            for (String word : text.split(" ")) {
                if (line.length() > 0 && Widgets.font().width(line + " " + word) > 190) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
            }
            lines.add(line.toString());
            return lines;
        }

        private Component shown(long value) {
            return setting.isSwitch() ? text(value != 0 ? "on" : "off") : Component.literal(Long.toString(value));
        }

        private String current() {
            return edits.getOrDefault(setting, setting.format(setting.get()));
        }

        private long value() {
            Long value = setting.parse(current());
            return value == null ? setting.get() : value;
        }

        private void show() {
            if (input == null || input.getValue().equals(current())) return;
            showing = true;
            input.text(current());
            showing = false;
        }

        private void typed(String text) {
            if (!showing) edit(setting, text);
        }

        private void update() {
            boolean editable = ClientConfig.editable(setting);
            boolean edited = edits.containsKey(setting);
            problem = problem(setting, current());
            name.color(edited ? 0xFFD060 : Widgets.LIGHT);
            reset.active(editable && !current().equals(setting.format(setting.fallback())));
            if (toggle != null) {
                toggle.active(editable);
                toggle.setMessage(text(value() != 0 ? "on" : "off").copy().withStyle(value() != 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
            }
            if (input != null) {
                input.setEditable(editable);
                input.setTextColor(problem != null ? WRONG : editable ? Widgets.LIGHT : 0x909090);
            }
        }
    }

    private final class Input extends TextBoxComponent {
        private final Row row;

        private Input(Row row) {
            super(Sizing.fixed(INPUT_WIDTH - 2));
            this.row = row;
            setMaxLength(20);
            onChanged(row::typed);
            onEnter(() -> {
                if (!edits.isEmpty() && save.active()) save();
            });
        }

        @Override
        protected void onFocus(boolean focused) {
            super.onFocus(focused);
            if (focused) page.reveal(row.layout);
        }

        @Override
        public void draw(Canvas canvas, int mouseX, int mouseY) {
            super.draw(canvas, mouseX, mouseY);
            if (row.problem != null) canvas.outline(x - 1, y - 1, width + 2, height + 2, 0xFF000000 | WRONG);
        }

        @Override
        public void drawTooltip(Canvas canvas, int mouseX, int mouseY) {
            if (row.problem != null && isInBoundingBox(mouseX, mouseY)) canvas.tooltip(Widgets.font(), List.of(row.problem.copy().withStyle(ChatFormatting.RED)), mouseX, mouseY);
            else super.drawTooltip(canvas, mouseX, mouseY);
        }
    }
}
