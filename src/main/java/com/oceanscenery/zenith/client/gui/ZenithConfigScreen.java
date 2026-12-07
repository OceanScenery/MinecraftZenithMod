package com.oceanscenery.zenith.client.gui;

import com.oceanscenery.zenith.registry.ZenithConfigs;
import com.oceanscenery.zenith.mod_class.config.ZenithClientConfig;
import com.oceanscenery.zenith.mod_class.config.ZenithConfig;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.List;

public final class ZenithConfigScreen extends Screen {
    private static final int TAB_Y = 30;
    private static final int TAB_WIDTH = 96;
    private static final int TAB_GAP = 8;
    private static final int CONTENT_Y = 62;
    private static final int ROW_HEIGHT = 30;
    private static final int MIN_ROW_HEIGHT = 22;
    private static final int PANEL_PADDING = 14;
    private static final int LABEL_CONTROL_GAP = 16;
    private static final int CONTROL_HEIGHT = 20;
    private static final int SCROLL_BUTTON_WIDTH = 18;

    private final Screen parent;
    private final List<Entry> clientEntries = new ArrayList<>();
    private final List<Entry> combatEntries = new ArrayList<>();
    private final List<Entry> behaviorEntries = new ArrayList<>();
    private final List<Entry> removalEntries = new ArrayList<>();
    private List<Entry> visibleEntries = clientEntries;
    private Page page = Page.CLIENT;
    private Component status = CommonComponents.EMPTY;
    private int panelX;
    private int panelWidth;
    private int panelBottom;
    private int rowHeight;
    private int rowsPerPage;
    private int firstRow;
    private Button scrollUp;
    private Button scrollDown;

    public ZenithConfigScreen(Screen parent) {
        super(Component.translatable("the_zenith_sword.configuration.title"));
        this.parent = parent;
        createClientEntries();
        createServerEntries();
    }

    private void createClientEntries() {
        ZenithClientConfig config = ZenithConfigs.ZENITH_CLIENT_CONFIG;
        clientEntries.add(Entry.booleanEntry("render_offset", config.RENDER_OFFSET));
        clientEntries.add(Entry.doubleEntry("trail_angle", config.TRAIL_ANGLE, 80.0, 200.0));
        clientEntries.add(Entry.booleanEntry("block_interaction", config.BLOCK_INTERACTION));
        clientEntries.add(Entry.doubleEntry("handheld_zenith_size", config.handheldZenithSize, 0.5, 10));
    }

    private void createServerEntries() {
        if (!ZenithConfigs.CONFIG.isLoaded()) {
            return;
        }

        ZenithConfig config = ZenithConfigs.ZENITH_CONFIG;
        combatEntries.add(Entry.doubleEntry("ensured_damage_for_non_player", config.ensured_damage_for_non_player, 0.0, 1.0));
        combatEntries.add(Entry.doubleEntry("ensured_damage_for_player", config.ensured_damage_for_player, 0.0, 1.0));
        combatEntries.add(Entry.doubleEntry("default_damage", config.default_damage, 0.0, Float.MAX_VALUE));
        combatEntries.add(Entry.doubleEntry("ranged_damage_factor", config.ranged_damage_factor, 0.0, 1.0));
        combatEntries.add(Entry.doubleEntry("percentage_damage_factor", config.percentage_damage_factor, 0.0, 1.0));

        behaviorEntries.add(Entry.booleanEntry("sort_farest", config.sort_farest));
        behaviorEntries.add(Entry.booleanEntry("disable_knockback", config.disable_knockback));
        behaviorEntries.add(Entry.booleanEntry("enable_bypass_invulnerable", config.enable_bypass_invulnerable));
        behaviorEntries.add(Entry.booleanEntry("enable_attack_item", config.enable_attack_item));
        behaviorEntries.add(Entry.booleanEntry("enable_terra_damage_modifier", config.enable_terra_damage_modifier));

        removalEntries.add(Entry.booleanEntry("invalid_damage_action", config.forceRemoval));
        removalEntries.add(Entry.booleanEntry("scan_container", config.scanContainer));
        removalEntries.add(Entry.booleanEntry("rescan_static_entity_containers", config.rescanStaticEntityContainers));
        removalEntries.add(Entry.booleanEntry("replace_entity_class_pointer", config.replaceEntityClassPointer));
        removalEntries.add(Entry.booleanEntry("intercept_non_entity_methods", config.interceptNonEntityMethods));
    }

    private List<Entry> entriesFor(Page targetPage) {
        return switch (targetPage) {
            case CLIENT -> clientEntries;
            case COMBAT -> combatEntries;
            case BEHAVIOR -> behaviorEntries;
            case REMOVAL -> removalEntries;
        };
    }

    @Override
    protected void init() {
        visibleEntries = entriesFor(page);

        panelWidth = Math.min(430, width - 20);
        panelX = width / 2 - panelWidth / 2;
        int footerY = height - 27;
        panelBottom = footerY - 6;

        Page[] pages = Page.values();
        int gapsWidth = TAB_GAP * (pages.length - 1);
        int tabWidth = Math.min(TAB_WIDTH, (panelWidth - gapsWidth) / pages.length);
        int tabsWidth = tabWidth * pages.length + gapsWidth;
        int tabX = width / 2 - tabsWidth / 2;
        for (Page targetPage : pages) {
            addTab(targetPage, tabX, tabWidth);
            tabX += tabWidth + TAB_GAP;
        }

        layoutEntries();

        int footerWidth = Math.min(256, panelWidth);
        int footerX = width / 2 - footerWidth / 2;
        int actionWidth = Math.min(75, (footerWidth - 2 * TAB_GAP) / 3);
        int resetWidth = footerWidth - 2 * (actionWidth + TAB_GAP);
        addRenderableWidget(Button.builder(Component.translatable("controls.reset"), button -> resetVisibleEntries())
            .bounds(footerX, footerY, resetWidth, CONTROL_HEIGHT)
            .build())
            .active = !visibleEntries.isEmpty();
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
            .bounds(footerX + resetWidth + TAB_GAP, footerY, actionWidth, CONTROL_HEIGHT)
            .build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> saveAndClose())
            .bounds(footerX + footerWidth - actionWidth, footerY, actionWidth, CONTROL_HEIGHT)
            .build());
    }

    private void addTab(Page targetPage, int x, int width) {
        Button button = Button.builder(
                Component.translatable("the_zenith_sword.configuration." + targetPage.titleKey),
                pressed -> switchPage(targetPage)
            )
            .bounds(x, TAB_Y, width, CONTROL_HEIGHT)
            .build();
        button.active = page != targetPage;
        addRenderableWidget(button);
    }

    private void layoutEntries() {
        int availableHeight = panelBottom - 6 - CONTENT_Y;
        int rowCount = visibleEntries.size();
        int fittedHeight = rowCount > 1 ? (availableHeight - CONTROL_HEIGHT) / (rowCount - 1) : ROW_HEIGHT;
        rowHeight = Mth.clamp(fittedHeight, MIN_ROW_HEIGHT, ROW_HEIGHT);
        rowsPerPage = availableHeight >= CONTROL_HEIGHT
            ? Math.min(rowCount, 1 + (availableHeight - CONTROL_HEIGHT) / rowHeight) : 0;
        firstRow = Mth.clamp(firstRow, 0, rowCount - rowsPerPage);

        scrollUp = null;
        scrollDown = null;
        boolean showScrollButtons = rowsPerPage > 0 && rowsPerPage < rowCount && availableHeight >= 2 * CONTROL_HEIGHT;
        int contentWidth = panelWidth - PANEL_PADDING * 2
            - (showScrollButtons ? SCROLL_BUTTON_WIDTH + 4 : 0);
        int contentX = panelX + PANEL_PADDING;
        int controlWidth = Math.min(190, contentWidth / 2);
        int labelWidth = contentWidth - controlWidth - LABEL_CONTROL_GAP;
        int controlX = contentX + labelWidth + LABEL_CONTROL_GAP;

        for (Entry entry : visibleEntries) {
            entry.createWidgets(this, contentX, labelWidth, controlX, controlWidth);
        }
        if (showScrollButtons) {
            int x = panelX + panelWidth - PANEL_PADDING - SCROLL_BUTTON_WIDTH;
            scrollUp = addRenderableWidget(Button.builder(Component.literal("▲"), button -> scrollRows(-1))
                .bounds(x, CONTENT_Y, SCROLL_BUTTON_WIDTH, CONTROL_HEIGHT).build());
            scrollDown = addRenderableWidget(Button.builder(Component.literal("▼"), button -> scrollRows(1))
                .bounds(x, CONTENT_Y + availableHeight - CONTROL_HEIGHT, SCROLL_BUTTON_WIDTH, CONTROL_HEIGHT).build());
        }
        updateVisibleRows();
    }

    private void updateVisibleRows() {
        int end = firstRow + rowsPerPage;
        for (int i = 0; i < visibleEntries.size(); i++) {
            Entry entry = visibleEntries.get(i);
            AbstractWidget control = entry.control();
            control.visible = i >= firstRow && i < end;
            if (control.visible) {
                control.setY(CONTENT_Y + (i - firstRow) * rowHeight);
            } else if (getFocused() == control) {
                setFocused(null);
            }
        }
        if (scrollUp != null) {
            scrollUp.active = firstRow > 0;
            scrollDown.active = end < visibleEntries.size();
        }
    }

    private void scrollRows(int amount) {
        firstRow = Mth.clamp(firstRow + amount, 0, visibleEntries.size() - rowsPerPage);
        updateVisibleRows();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta != 0 && rowsPerPage > 0 && rowsPerPage < visibleEntries.size()
            && mouseX >= panelX && mouseX < panelX + panelWidth
            && mouseY >= CONTENT_Y && mouseY < panelBottom) {
            scrollRows(delta > 0 ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private void switchPage(Page nextPage) {
        if (page == nextPage) {
            return;
        }
        page = nextPage;
        firstRow = 0;
        status = CommonComponents.EMPTY;
        rebuildWidgets();
    }

    private void resetVisibleEntries() {
        for (Entry entry : visibleEntries) {
            entry.reset();
        }
        status = CommonComponents.EMPTY;
    }

    private void saveAndClose() {
        Page[] pages = Page.values();
        for (Page targetPage : pages) {
            for (Entry entry : entriesFor(targetPage)) {
                if (!entry.validate()) {
                    status = Component.translatable("the_zenith_sword.configuration.native.invalid_value", entry.label);
                    return;
                }
            }
        }

        for (Page targetPage : pages) {
            for (Entry entry : entriesFor(targetPage)) {
                entry.apply();
            }
        }

        ZenithConfigs.CLIENT_CONFIG.save();
        if (!combatEntries.isEmpty() || !behaviorEntries.isEmpty() || !removalEntries.isEmpty()) {
            ZenithConfigs.CONFIG.save();
        }
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);

        graphics.fill(panelX, TAB_Y + 26, panelX + panelWidth, panelBottom, 0x90000000);
        graphics.renderOutline(panelX, TAB_Y + 26, panelWidth, panelBottom - TAB_Y - 26, 0xFF666666);

        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFFF);

        if (visibleEntries.isEmpty() && page != Page.CLIENT) {
            graphics.drawCenteredString(
                font,
                Component.translatable("the_zenith_sword.configuration.native.server_unavailable"),
                width / 2,
                height / 2,
                0xFFAA00
            );
        } else {
            for (Entry entry : visibleEntries) {
                entry.renderLabel(graphics, font);
            }
        }

        if (status != CommonComponents.EMPTY) {
            graphics.drawCenteredString(font, status, width / 2, TAB_Y + 21, 0xFF5555);
        }
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    private enum Page {
        CLIENT("native.tab.client"),
        COMBAT("native.tab.combat"),
        BEHAVIOR("native.tab.behavior"),
        REMOVAL("entity_removal");

        private final String titleKey;

        Page(String titleKey) {
            this.titleKey = titleKey;
        }
    }

    private static final class Entry {
        private final Component label;
        private final Component tooltip;
        private final ForgeConfigSpec.BooleanValue booleanValue;
        private final ForgeConfigSpec.DoubleValue doubleValue;
        private final double minimum;
        private final double maximum;
        private boolean pendingBoolean;
        private String numberText;
        private double pendingNumber;
        private int labelX;
        private int displayWidth;
        private Button toggle;
        private EditBox input;

        private Entry(Component label, Component tooltip,
                      ForgeConfigSpec.BooleanValue booleanValue,
                      ForgeConfigSpec.DoubleValue doubleValue,
                      double minimum, double maximum) {
            this.label = label;
            this.tooltip = tooltip;
            this.booleanValue = booleanValue;
            this.doubleValue = doubleValue;
            this.minimum = minimum;
            this.maximum = maximum;
        }

        private static Entry booleanEntry(String key, ForgeConfigSpec.BooleanValue value) {
            Entry entry = new Entry(
                label(key),
                tooltip(key),
                value,
                null,
                0.0,
                0.0
            );
            entry.pendingBoolean = value.get();
            return entry;
        }

        private static Entry doubleEntry(String key, ForgeConfigSpec.DoubleValue value,
                                         double minimum, double maximum) {
            Entry entry = new Entry(
                label(key),
                tooltip(key),
                null,
                value,
                minimum,
                maximum
            );
            entry.pendingNumber = value.get();
            entry.numberText = format(entry.pendingNumber);
            return entry;
        }

        private void createWidgets(ZenithConfigScreen screen, int labelX, int labelWidth, int controlX, int controlWidth) {
            this.labelX = labelX;
            displayWidth = labelWidth;

            if (booleanValue != null) {
                toggle = Button.builder(CommonComponents.optionStatus(pendingBoolean), button -> {
                        pendingBoolean = !pendingBoolean;
                        button.setMessage(CommonComponents.optionStatus(pendingBoolean));
                    })
                    .bounds(controlX, CONTENT_Y, controlWidth, CONTROL_HEIGHT)
                    .build();
                if (tooltip != null) {
                    toggle.setTooltip(Tooltip.create(tooltip));
                }
                screen.addRenderableWidget(toggle);
            } else {
                input = new EditBox(screen.font, controlX, CONTENT_Y, controlWidth, CONTROL_HEIGHT, label);
                input.setMaxLength(64);
                input.setValue(numberText);
                input.setResponder(value -> numberText = value);
                input.setFilter(value -> value.isEmpty()
                    || value.matches("-?\\d*(\\.\\d*)?([eE][-+]?\\d*)?"));
                if (tooltip != null) {
                    input.setTooltip(Tooltip.create(tooltip));
                }
                screen.addRenderableWidget(input);
            }
        }

        private AbstractWidget control() {
            return booleanValue != null ? toggle : input;
        }

        private void renderLabel(GuiGraphics graphics, Font font) {
            AbstractWidget control = control();
            if (control.visible) {
                String clipped = font.plainSubstrByWidth(label.getString(), displayWidth);
                graphics.drawString(font, clipped, labelX, control.getY() + 6, 0xE0E0E0, false);
            }
        }

        private boolean validate() {
            if (booleanValue != null) {
                return true;
            }

            String value = numberText == null ? "" : numberText.trim();
            if (value.isEmpty()) {
                return false;
            }

            try {
                pendingNumber = Double.parseDouble(value);
            } catch (NumberFormatException exception) {
                return false;
            }
            return Double.isFinite(pendingNumber)
                && pendingNumber >= minimum
                && pendingNumber <= maximum;
        }

        private void apply() {
            if (booleanValue != null) {
                booleanValue.set(pendingBoolean);
            } else {
                doubleValue.set(pendingNumber);
            }
        }

        private void reset() {
            if (booleanValue != null) {
                pendingBoolean = booleanValue.getDefault();
                if (toggle != null) {
                    toggle.setMessage(CommonComponents.optionStatus(pendingBoolean));
                }
            } else {
                pendingNumber = doubleValue.getDefault();
                numberText = format(pendingNumber);
                if (input != null) {
                    input.setValue(numberText);
                }
            }
        }

        private static Component label(String key) {
            return Component.translatable("the_zenith_sword.configuration." + key);
        }

        private static Component tooltip(String key) {
            return Component.translatable("the_zenith_sword.configuration." + key + ".tooltip");
        }

        private static String format(double value) {
            if (value == Math.rint(value) && Math.abs(value) < 1.0E15) {
                return Long.toString((long) value);
            }
            return Double.toString(value);
        }
    }
}
