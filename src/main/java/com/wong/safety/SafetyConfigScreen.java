package com.wong.safety;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import java.time.LocalTime;
import java.util.List;
import java.util.function.Consumer;

/**
 * 客户端配置界面。
 *
 * <p>不依赖 Cloth Config；既可以从 Mod Menu 打开，也可以执行
 * {@code /staFakeplayer gui}，或者在“按键设置”里自行绑定快捷键后打开。</p>
 */
public final class SafetyConfigScreen extends Screen {
    private static final int PANEL_HEIGHT = 322;
    private static final int ROW_HEIGHT = 22;
    private static final int TOGGLE_WIDTH = 46;
    private static final int BOX_WIDTH = 70;

    private final Screen parent;
    private final SafetyConfig draft;

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int leftColumn;
    private int rightColumn;
    private int columnWidth;

    private EditBox cooldownBox;
    private EditBox intervalBox;
    private EditBox restartTimeBox;
    private Button clearMutedButton;
    private Button configKeyButton;
    private Button menuKeyButton;
    private InputConstants.Key draftConfigKey;
    private InputConstants.Key draftMenuKey;
    private int captureTarget;
    private String error;

    public SafetyConfigScreen(Screen parent) {
        super(Component.literal("STAHelp 假人安全提醒"));
        this.parent = parent;
        this.draft = (SafetyFakeplayerReminder.CONFIG == null
                ? SafetyConfig.load()
                : SafetyFakeplayerReminder.CONFIG).copy();
        this.draftConfigKey = SafetyFakeplayerReminder.getConfigKey();
        this.draftMenuKey = SafetyFakeplayerReminder.getFakePlayerMenuKey();
    }

    @Override
    protected void init() {
        this.panelLeft = 12;
        this.panelTop = 10;
        this.panelWidth = Math.min(440, this.width - 24);
        this.columnWidth = Math.max(120, (this.panelWidth - 48) / 2);
        this.leftColumn = panelLeft + 16;
        this.rightColumn = leftColumn + columnWidth + 16;

        int row = panelTop + 62;
        addToggle(leftColumn, row, "登录时显示服务器时间", draft.loginTimeInfo,
                value -> draft.loginTimeInfo = value);
        row += ROW_HEIGHT;
        addToggle(leftColumn, row, "召唤假人时提示", draft.spawnTip,
                value -> draft.spawnTip = value);
        row += ROW_HEIGHT;
        addToggle(leftColumn, row, "击杀假人时致谢", draft.killThanks,
                value -> draft.killThanks = value);
        row += ROW_HEIGHT;
        addToggle(leftColumn, row, "检测连续召唤脚本", draft.scriptDetection,
                value -> draft.scriptDetection = value);

        addNumericRow(leftColumn, panelTop + 164, "同一假人冷却（分钟）",
                String.valueOf(draft.fakePlayerCooldownMinutes), 4, box -> cooldownBox = box);

        this.configKeyButton = Button.builder(keyButtonText("界面快捷键", draftConfigKey), button -> {
                    captureTarget = 1;
                    error = null;
                    refreshKeyButtons();
                })
                .bounds(leftColumn, panelTop + 186, columnWidth, 20)
                .build();
        addRenderableWidget(configKeyButton);

        this.menuKeyButton = Button.builder(keyButtonText("假人菜单快捷键", draftMenuKey), button -> {
                    captureTarget = 2;
                    error = null;
                    refreshKeyButtons();
                })
                .bounds(leftColumn, panelTop + 208, columnWidth, 20)
                .build();
        addRenderableWidget(menuKeyButton);

        int rightRow = panelTop + 62;
        addToggle(rightColumn, rightRow, "周日重启提醒", draft.sundayReminder,
                value -> draft.sundayReminder = value);
        rightRow += ROW_HEIGHT;
        addNumericRow(rightColumn, rightRow, "周日提醒间隔（分钟）",
                String.valueOf(draft.sundayReminderIntervalMinutes), 4,
                box -> intervalBox = box);
        rightRow += ROW_HEIGHT;
        addNumericRow(rightColumn, rightRow, "重启时间（周一）", draft.restartTime, 5,
                box -> restartTimeBox = box);

        addToggle(rightColumn, panelTop + 142, "召唤时检查 TPS/MSPT", draft.tpsCheck,
                value -> draft.tpsCheck = value);
        addToggle(rightColumn, panelTop + 164, "问号聊天自动回复", draft.questionReply,
                value -> draft.questionReply = value);

        this.clearMutedButton = Button.builder(Component.literal("清空屏蔽组"), button -> {
                    draft.mutedGroups.clear();
                    error = null;
                    button.active = false;
                })
                .bounds(rightColumn + columnWidth - 100, panelTop + 228, 100, 20)
                .build();
        this.clearMutedButton.active = !draft.mutedGroups.isEmpty();
        addRenderableWidget(clearMutedButton);

        int buttonY = panelTop + PANEL_HEIGHT - 26;
        int saveWidth = 86;
        int cancelWidth = 70;
        int cancelX = panelLeft + panelWidth - 16 - cancelWidth;
        int saveX = cancelX - 8 - saveWidth;
        addRenderableWidget(Button.builder(Component.literal("保存"), button -> saveAndClose())
                .bounds(saveX, buttonY, saveWidth, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("取消"), button -> onClose())
                .bounds(cancelX, buttonY, cancelWidth, 20)
                .build());
    }

    private void addToggle(int x, int y, String label, boolean initial, Consumer<Boolean> setter) {
        boolean[] state = {initial};
        Button button = Button.builder(toggleText(state[0]), pressed -> {
                    state[0] = !state[0];
                    setter.accept(state[0]);
                    pressed.setMessage(toggleText(state[0]));
                })
                .bounds(x + columnWidth - TOGGLE_WIDTH, y, TOGGLE_WIDTH, 20)
                .build();
        addRenderableWidget(button);
    }

    private void addNumericRow(int x, int y, String label, String value,
                               int maxLength, Consumer<EditBox> holder) {
        EditBox box = new EditBox(this.font, x + columnWidth - BOX_WIDTH, y, BOX_WIDTH, 20,
                Component.literal(label));
        box.setMaxLength(maxLength);
        box.setValue(value);
        box.setHint(Component.literal(label));
        addRenderableWidget(box);
        holder.accept(box);
    }

    private void refreshKeyButtons() {
        if (configKeyButton != null) {
            configKeyButton.setMessage(keyButtonText("界面快捷键", draftConfigKey));
        }
        if (menuKeyButton != null) {
            menuKeyButton.setMessage(keyButtonText("假人菜单快捷键", draftMenuKey));
        }
    }

    private Component keyButtonText(String label, InputConstants.Key key) {
        if ((captureTarget == 1 && "界面快捷键".equals(label))
                || (captureTarget == 2 && "假人菜单快捷键".equals(label))) {
            return Component.literal("请按下按键…（Esc 清除）")
                    .withStyle(ChatFormatting.YELLOW);
        }
        String value = key == null || key.equals(InputConstants.UNKNOWN)
                ? "未绑定" : key.getDisplayName().getString();
        return Component.literal(label + "：" + value);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (captureTarget != 0) {
            int keyCode = event.keycode();
            InputConstants.Key key = keyCode == InputConstants.KEY_ESCAPE
                    ? InputConstants.UNKNOWN
                    : InputConstants.Type.KEYBOARD.getOrCreate(keyCode);
            if (captureTarget == 1) {
                draftConfigKey = key;
            } else {
                draftMenuKey = key;
            }
            captureTarget = 0;
            refreshKeyButtons();
            return true;
        }
        return super.keyPressed(event);
    }

    private static Component toggleText(boolean on) {
        return Component.literal(on ? "开" : "关")
                .withStyle(on ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY,
                                   float partialTick) {
        int right = panelLeft + panelWidth;
        int bottom = panelTop + PANEL_HEIGHT;

        // 偏深的半透明面板 + 顶部暖色强调线 + 细边框。
        extractor.fill(panelLeft, panelTop, right, bottom, 0xEE11161D);
        extractor.fill(panelLeft, panelTop, right, panelTop + 2, 0xFFD79A3B);
        extractor.fill(panelLeft, panelTop, panelLeft + 1, bottom, 0xFF394655);
        extractor.fill(right - 1, panelTop, right, bottom, 0xFF394655);
        extractor.fill(panelLeft, bottom - 1, right, bottom, 0xFF394655);

        super.extractRenderState(extractor, mouseX, mouseY, partialTick);

        extractor.text(this.font, this.title, panelLeft + 16, panelTop + 12, 0xFFFFD27A);
        extractor.text(this.font,
                Component.literal("客户端 Carpet 假人提醒 · 世界时间来自服务器时间包"),
                panelLeft + 16, panelTop + 28, 0xFF8E9AAA);

        section(extractor, "提醒", leftColumn, panelTop + 48);
        section(extractor, "冷却与脚本", leftColumn, panelTop + 146);
        section(extractor, "快捷键", leftColumn, panelTop + 174);
        section(extractor, "周日重启", rightColumn, panelTop + 48);
        section(extractor, "性能与聊天", rightColumn, panelTop + 128);
        section(extractor, "提示屏蔽组", rightColumn, panelTop + 186);

        int row = panelTop + 62;
        label(extractor, "登录时显示服务器时间", leftColumn, row);
        row += ROW_HEIGHT;
        label(extractor, "召唤假人时提示", leftColumn, row);
        row += ROW_HEIGHT;
        label(extractor, "击杀假人时致谢", leftColumn, row);
        row += ROW_HEIGHT;
        label(extractor, "检测连续召唤脚本", leftColumn, row);

        label(extractor, "同一假人冷却（分钟）", leftColumn, panelTop + 164);

        int rightRow = panelTop + 62;
        label(extractor, "周日重启提醒", rightColumn, rightRow);
        rightRow += ROW_HEIGHT;
        label(extractor, "周日提醒间隔（分钟）", rightColumn, rightRow);
        rightRow += ROW_HEIGHT;
        label(extractor, "重启时间（周一）", rightColumn, rightRow);
        label(extractor, "召唤时检查 TPS/MSPT", rightColumn, panelTop + 142);
        label(extractor, "问号聊天自动回复", rightColumn, panelTop + 164);

        drawMutedGroups(extractor);

        if (error != null) {
            extractor.text(this.font, Component.literal(error), leftColumn, panelTop + 252, 0xFFFF6B6B);
        } else {
            extractor.text(this.font,
                    Component.literal("快捷键：点击按钮后按新键；Esc 清除绑定"),
                    leftColumn, panelTop + 252, 0xFF697586);
            extractor.text(this.font,
                    Component.literal("组合键（Ctrl/Shift/Alt）请在 MaLiLib 配置页设置"),
                    leftColumn, panelTop + 268, 0xFF8E9AAA);
        }
    }

    private void section(GuiGraphicsExtractor extractor, String text, int x, int y) {
        extractor.text(this.font, Component.literal(text), x, y, 0xFFD79A3B);
        extractor.fill(x, y + 11, x + Math.min(columnWidth - 8, 160), y + 12, 0x33D79A3B);
    }

    private void label(GuiGraphicsExtractor extractor, String text, int x, int y) {
        extractor.text(this.font, Component.literal(text), x, y + 6, 0xFFD7DEE8);
    }

    private void drawMutedGroups(GuiGraphicsExtractor extractor) {
        int x = rightColumn;
        int y = panelTop + 200;
        List<String> groups = draft.mutedGroups;
        if (groups.isEmpty()) {
            extractor.text(this.font, Component.literal("（无，脚本提示可一键加入）"),
                    x, y, 0xFF8E9AAA);
            return;
        }

        int shown = Math.min(2, groups.size());
        for (int i = 0; i < shown; i++) {
            extractor.text(this.font, Component.literal("• " + groups.get(i) + "*"),
                    x, y + i * 11, 0xFFB9C4D0);
        }
        if (groups.size() > shown) {
            extractor.text(this.font, Component.literal("… 另有 " + (groups.size() - shown) + " 组"),
                    x, y + shown * 11, 0xFF8E9AAA);
        }
    }

    private void saveAndClose() {
        Integer cooldown = parseRange(cooldownBox, 1, 1440, "同一假人冷却必须是 1-1440 的整数");
        if (cooldown == null) {
            return;
        }
        Integer interval = parseRange(intervalBox, 5, 1440, "周日提醒间隔必须是 5-1440 的整数");
        if (interval == null) {
            return;
        }

        String restartValue = restartTimeBox.getValue().trim();
        if (!restartValue.matches("([01]\\d|2[0-3]):[0-5]\\d")) {
            error = "重启时间格式必须是 HH:mm，例如 06:05";
            return;
        }

        LocalTime restart = LocalTime.parse(restartValue);
        draft.fakePlayerCooldownMinutes = cooldown;
        draft.sundayReminderIntervalMinutes = interval;
        draft.restartTime = String.format("%02d:%02d", restart.getHour(), restart.getMinute());
        draft.sanitize();

        SafetyConfig config = SafetyFakeplayerReminder.CONFIG == null
                ? SafetyConfig.load()
                : SafetyFakeplayerReminder.CONFIG;
        config.copyFrom(draft);
        config.save();
        SafetyFakeplayerReminder.CONFIG = config;

        SafetyFakeplayerReminder.setConfigKey(draftConfigKey);
        SafetyFakeplayerReminder.setFakePlayerMenuKey(draftMenuKey);
        Minecraft mc = this.minecraft;
        if (mc != null) {
            mc.options.save();
        }

        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }

    private Integer parseRange(EditBox box, int min, int max, String message) {
        try {
            int value = Integer.parseInt(box.getValue().trim());
            if (value < min || value > max) {
                error = message;
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            error = message;
            return null;
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}
