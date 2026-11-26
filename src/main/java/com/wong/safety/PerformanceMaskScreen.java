package com.wong.safety;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 自选性能卡打码项目。 */
final class PerformanceMaskScreen extends Screen {
    private final Screen parent;
    private final PerformanceMaskOptions options;
    private final List<Button> toggles = new ArrayList<>();
    private Button allButton;

    PerformanceMaskScreen(Screen parent, PerformanceMaskOptions options) {
        super(Component.literal("打码选项"));
        this.parent = parent;
        this.options = options;
    }

    @Override
    protected void init() {
        toggles.clear();
        int left = (this.width - 280) / 2;
        int top = 32;
        allButton = addRenderableWidget(Button.builder(Component.literal(allLabel()), b -> {
            options.setAll(!options.all());
            refreshLabels();
        }).bounds(left, top, 280, 22).build());
        top += 26;
        addToggle(left, top, "玩家名", () -> options.player = !options.player); top += 23;
        addToggle(left, top, "服务器名", () -> options.server = !options.server); top += 23;
        addToggle(left, top, "玩家头像", () -> options.avatar = !options.avatar); top += 23;
        addToggle(left, top, "CPU 型号", () -> options.cpu = !options.cpu); top += 23;
        addToggle(left, top, "GPU 型号", () -> options.gpu = !options.gpu); top += 23;
        addToggle(left, top, "系统", () -> options.system = !options.system); top += 23;
        addToggle(left, top, "内存", () -> options.memory = !options.memory); top += 23;
        addToggle(left, top, "Java", () -> options.java = !options.java); top += 23;
        addToggle(left, top, "FPS 与帧率曲线", () -> options.fps = !options.fps); top += 23;
        addToggle(left, top, "延迟 Ping", () -> options.ping = !options.ping); top += 23;
        addToggle(left, top, "网络速率与图表", () -> options.network = !options.network); top += 23;
        addToggle(left, top, "游戏数据（实体/坐标等）", () -> options.game = !options.game); top += 23;
        addToggle(left, top, "评语", () -> options.comment = !options.comment); top += 26;

        int by = Math.min(this.height - 28, top + 2);
        addRenderableWidget(Button.builder(Component.literal("完成"), b -> onClose())
                .bounds(left, by, 136, 22).build());
        addRenderableWidget(Button.builder(Component.literal("全不选"), b -> {
            options.setAll(false);
            refreshLabels();
        }).bounds(left + 144, by, 136, 22).build());
    }

    private void addToggle(int x, int y, String label, Runnable toggle) {
        Button button = addRenderableWidget(Button.builder(Component.literal(""), b -> {
            toggle.run();
            refreshLabels();
        }).bounds(x, y, 280, 22).build());
        button.setMessage(Component.literal(label(label)));
        toggles.add(button);
    }

    private void refreshLabels() {
        allButton.setMessage(Component.literal(allLabel()));
        String[] labels = {"玩家名", "服务器名", "玩家头像", "CPU 型号", "GPU 型号", "系统", "内存", "Java",
                "FPS 与帧率曲线", "延迟 Ping", "网络速率与图表", "游戏数据（实体/坐标等）", "评语"};
        for (int i = 0; i < labels.length && i < toggles.size(); i++) {
            toggles.get(i).setMessage(Component.literal(label(labels[i])));
        }
    }

    private String label(String text) {
        return (isChecked(text) ? "[x] " : "[ ] ") + text;
    }

    private boolean isChecked(String label) {
        return switch (label) {
            case "玩家名" -> options.player;
            case "服务器名" -> options.server;
            case "玩家头像" -> options.avatar;
            case "CPU 型号" -> options.cpu;
            case "GPU 型号" -> options.gpu;
            case "系统" -> options.system;
            case "内存" -> options.memory;
            case "Java" -> options.java;
            case "FPS 与帧率曲线" -> options.fps;
            case "延迟 Ping" -> options.ping;
            case "网络速率与图表" -> options.network;
            case "游戏数据（实体/坐标等）" -> options.game;
            case "评语" -> options.comment;
            default -> false;
        };
    }

    private String allLabel() {
        return (options.all() ? "[x] " : "[ ] ") + "全选（" + options.count() + "/13）";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fill(0, 0, this.width, this.height, 0xD8000000);
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreenAndShow(parent);
        }
    }
}
