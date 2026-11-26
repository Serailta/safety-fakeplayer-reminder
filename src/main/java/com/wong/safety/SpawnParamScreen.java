package com.wong.safety;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Carpet /player spawn 参数编辑器。
 *
 * <p>层级严格按 at → facing → in(维度) → in(模式) 叠加，只能从某一层截断，
 * 不能跳过前面的层；另保留参考命令中的 “仅 in 模式” 快捷形态。</p>
 */
final class SpawnParamScreen extends Screen {
    private static final int PANEL_WIDTH = 440;
    private static final int PANEL_HEIGHT = 268;
    private static final Identifier PANEL_SPRITE = Identifier.withDefaultNamespace("popup/background");
    private static final String[] LEVELS = {
            "默认", "坐标", "坐标 + 朝向", "坐标 + 朝向 + 维度", "坐标 + 朝向 + 维度 + 模式", "仅模式"
    };
    private static final String[] MODES = {"survival", "creative", "adventure", "spectator"};

    private final Screen parent;
    private final Consumer<String> receiver;
    private int level;
    private int left;
    private int top;

    private Button levelButton;
    private EditBox coordsBox;
    private EditBox facingBox;
    private EditBox dimensionBox;
    private EditBox modeBox;
    private String error = "";

    SpawnParamScreen(Screen parent, Consumer<String> receiver) {
        super(Component.literal("STAHelp 假人上线参数"));
        this.parent = parent;
        this.receiver = receiver;
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(PANEL_WIDTH, this.width - 16);
        int panelHeight = Math.min(PANEL_HEIGHT, this.height - 16);
        left = (this.width - panelWidth) / 2;
        top = (this.height - panelHeight) / 2;

        levelButton = Button.builder(Component.literal("层级：" + LEVELS[level]), b -> {
                    level = (level + 1) % LEVELS.length;
                    updateFields();
                })
                .bounds(left + 86, top + 38, 196, 22).build();
        addRenderableWidget(levelButton);

        coordsBox = box(left + 86, top + 76, "x y z，例如 100 64 -200 或 ~ ~ ~");
        facingBox = box(left + 86, top + 106, "yaw pitch，例如 180 0 或 ~ ~");
        dimensionBox = box(left + 86, top + 136, "minecraft:overworld");
        modeBox = box(left + 86, top + 166, "survival / creative / adventure / spectator");

        Button confirm = Button.builder(Component.literal("确定"), b -> confirm())
                .bounds(left + 240, top + 218, 70, 22).build();
        addRenderableWidget(confirm);
        Button cancel = Button.builder(Component.literal("取消"), b ->
                        this.minecraft.setScreenAndShow(parent != null ? parent : null))
                .bounds(left + 320, top + 218, 70, 22).build();
        addRenderableWidget(cancel);

        updateFields();
    }

    private EditBox box(int x, int y, String hint) {
        EditBox box = new EditBox(this.font, x, y, 270, 18, Component.literal(hint));
        box.setMaxLength(120);
        box.setHint(Component.literal(hint));
        addRenderableWidget(box);
        return box;
    }

    private void updateFields() {
        levelButton.setMessage(Component.literal("层级：" + LEVELS[level]));
        coordsBox.setVisible(level >= 1 && level <= 4);
        facingBox.setVisible(level >= 2 && level <= 4);
        dimensionBox.setVisible(level >= 3 && level <= 4);
        modeBox.setVisible(level == 4 || level == 5);
        coordsBox.active = coordsBox.visible;
        facingBox.active = facingBox.visible;
        dimensionBox.active = dimensionBox.visible;
        modeBox.active = modeBox.visible;
        error = "";
    }

    private void confirm() {
        String coords = coordsBox.getValue().trim();
        String facing = facingBox.getValue().trim();
        String dimension = dimensionBox.getValue().trim();
        String mode = modeBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (level >= 1 && count(coords) != 3) {
            error = "坐标需要 3 个值：x y z";
            return;
        }
        if (level >= 2 && count(facing) != 2) {
            error = "朝向需要 2 个值：yaw pitch";
            return;
        }
        if (level >= 3 && dimension.isEmpty()) {
            error = "请填写维度 ID，例如 minecraft:overworld";
            return;
        }
        if (level >= 4 && mode.isEmpty()) {
            error = "请填写游戏模式";
            return;
        }
        if ((level == 4 || level == 5) && !isMode(mode)) {
            error = "游戏模式仅支持 survival / creative / adventure / spectator";
            return;
        }
        String fragment = switch (level) {
            case 1 -> "spawn at " + coords;
            case 2 -> "spawn at " + coords + " facing " + facing;
            case 3 -> "spawn at " + coords + " facing " + facing + " in " + dimension;
            case 4 -> "spawn at " + coords + " facing " + facing + " in " + dimension + " in " + mode;
            case 5 -> "spawn in " + mode;
            default -> "spawn";
        };
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
        receiver.accept(fragment);
    }

    private static int count(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        return value.trim().split("\\s+").length;
    }

    private static boolean isMode(String value) {
        for (String mode : MODES) {
            if (mode.equals(value)) {
                return true;
            }
        }
        return false;
    }

    private String preview() {
        String coords = coordsBox == null ? "" : coordsBox.getValue().trim();
        String facing = facingBox == null ? "" : facingBox.getValue().trim();
        String dimension = dimensionBox == null ? "" : dimensionBox.getValue().trim();
        String mode = modeBox == null ? "" : modeBox.getValue().trim();
        return switch (level) {
            case 1 -> "spawn at " + coords;
            case 2 -> "spawn at " + coords + " facing " + facing;
            case 3 -> "spawn at " + coords + " facing " + facing + " in " + dimension;
            case 4 -> "spawn at " + coords + " facing " + facing + " in " + dimension + " in " + mode;
            case 5 -> "spawn in " + mode;
            default -> "spawn";
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                   float partialTick) {
        extractor.fill(0, 0, this.width, this.height, 0x90000000);
        extractor.blitSprite(RenderPipelines.GUI_TEXTURED, PANEL_SPRITE,
                left, top, Math.min(PANEL_WIDTH, this.width - 16),
                Math.min(PANEL_HEIGHT, this.height - 16));
        extractor.text(this.font, Component.literal("上线参数").withStyle(ChatFormatting.WHITE),
                left + 14, top + 12, 0xFFFFFFFF);
        extractor.text(this.font, Component.literal("按层级填写，不能跳级；可从任意层截断。"),
                left + 90, top + 14, 0xFFA0A0A0);

        label(extractor, "层级", top + 44);
        label(extractor, "坐标", top + 82);
        label(extractor, "朝向", top + 112);
        label(extractor, "维度", top + 142);
        label(extractor, "模式", top + 172);

        extractor.text(this.font, Component.literal("预览：" + preview()),
                left + 14, top + 198, 0xFFD8B36A);
        if (!error.isEmpty()) {
            extractor.text(this.font, Component.literal(error),
                    left + 14, top + 210, 0xFFFF7070);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    private void label(GuiGraphicsExtractor extractor, String text, int y) {
        extractor.text(this.font, Component.literal(text), left + 14, y, 0xFFA0A0A0);
    }
}
