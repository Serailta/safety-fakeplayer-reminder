package com.wong.safety;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 假人任务 HUD：左上角半透明面板，沿用各配置页的金色标题 + 灰色标签 + 浅色正文配色。 */
final class FakePlayerTaskHud {
    private static final int MARGIN_X = 6;
    private static final int MARGIN_Y = 6;
    private static final int PADDING = 5;
    private static final int LINE_HEIGHT = 12;
    private static final int MAX_TEXT_WIDTH = 210;
    private static final int TITLE_COLOR = 0xFFFFD24A;
    private static final int LABEL_COLOR = 0xFFA0A0A0;
    private static final int VALUE_COLOR = 0xFFD8E0E8;
    private static final int NOTICE_COLOR = 0xFFFFAA55;
    private static final int BACKGROUND = 0x90000000;

    private FakePlayerTaskHud() {
    }

    static void render(GuiGraphicsExtractor extractor) {
        if (!FakePlayerTaskManager.hasHud()) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null || client.level == null) {
            return;
        }
        FakePlayerTaskManager.TaskStatus status = FakePlayerTaskManager.status();
        String notice = FakePlayerTaskManager.notice();
        if (status == null && notice == null) {
            return;
        }
        if (notice != null) {
            notice = ellipsize(client.font, notice, MAX_TEXT_WIDTH);
        }

        List<String> labels = new ArrayList<>();
        List<String> values = new ArrayList<>();
        String title;
        if (status == null) {
            title = "假人任务已停止";
        } else if (status.comboName() != null && !status.comboName().isBlank()) {
            title = "任务组合启用中";
            labels.add("组合名称：");
            values.add(ellipsize(client.font, status.comboName(), MAX_TEXT_WIDTH));
            labels.add("当前任务：");
            values.add(status.comboTaskIndex() + " / " + status.comboTaskCount()
                    + "  " + ellipsize(client.font, status.name(), MAX_TEXT_WIDTH));
            labels.add("剩余指令数量：");
            values.add(String.valueOf(status.remainingCommands()));
            labels.add("预估时间：");
            values.add(formatTime(status.etaSeconds()));
            labels.add("循环数：");
            values.add("第 " + status.passIndex() + " / "
                    + (status.repeatCount() == 0 ? "∞" : status.repeatCount()) + " 轮");
        } else {
            title = "假人任务启用中";
            labels.add("任务名称：");
            values.add(ellipsize(client.font, status.name(), MAX_TEXT_WIDTH));
            labels.add("剩余指令数量：");
            values.add(String.valueOf(status.remainingCommands()));
            labels.add("预估时间：");
            values.add(formatTime(status.etaSeconds()));
            labels.add("循环数：");
            values.add("第 " + status.passIndex() + " / "
                    + (status.repeatCount() == 0 ? "∞" : status.repeatCount()) + " 轮");
        }

        int labelWidth = 0;
        int valueWidth = 0;
        for (int i = 0; i < labels.size(); i++) {
            labelWidth = Math.max(labelWidth, client.font.width(labels.get(i)));
            valueWidth = Math.max(valueWidth, client.font.width(values.get(i)));
        }
        int contentWidth = Math.max(client.font.width(title), labelWidth + 8 + valueWidth);
        if (notice != null) {
            contentWidth = Math.max(contentWidth, client.font.width(notice));
        }
        int width = contentWidth + PADDING * 2;
        int lines = 1 + labels.size() + (notice == null ? 0 : 1);
        int height = lines * LINE_HEIGHT + PADDING * 2 - 2;

        int x = MARGIN_X;
        int y = MARGIN_Y;
        extractor.fill(x, y, x + width, y + height, BACKGROUND);
        extractor.fill(x, y, x + 2, y + height, TITLE_COLOR);
        int textX = x + PADDING;
        extractor.text(client.font, Component.literal(title), textX, y + PADDING, TITLE_COLOR);
        int row = 1;
        for (int i = 0; i < labels.size(); i++) {
            int rowY = y + PADDING + row * LINE_HEIGHT;
            extractor.text(client.font, Component.literal(labels.get(i)), textX, rowY, LABEL_COLOR);
            extractor.text(client.font, Component.literal(values.get(i)),
                    textX + labelWidth + 8, rowY, VALUE_COLOR);
            row++;
        }
        if (notice != null) {
            extractor.text(client.font, Component.literal(notice),
                    textX, y + PADDING + row * LINE_HEIGHT, NOTICE_COLOR);
        }
    }

    private static String ellipsize(Font font, String text, int maxWidth) {
        String value = text == null ? "" : text;
        while (font.width(value) > maxWidth && value.length() > 4) {
            value = value.substring(0, value.length() - 2) + "…";
        }
        return value;
    }

    private static String formatTime(long seconds) {
        long total = Math.max(0L, seconds);
        long hours = total / 3600L;
        long minutes = total % 3600L / 60L;
        long secs = total % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, secs);
        }
        return String.format(Locale.ROOT, "%02d:%02d", minutes, secs);
    }
}
