package com.wong.safety;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

/** 直接展示与保存同一张预渲染性能卡，保证游戏内与导出 PNG 完全一致。 */
final class PerformanceScreen extends Screen {
    private static final int CARD_W = 1200;
    private static final int CARD_H = 675;
    private static final int MAX_VIEW_W = 1000;
    private static final Identifier CARD_ID = Identifier.fromNamespaceAndPath(
            "safety-fakeplayer-reminder", "perf_card");

    private final PerformanceSnapshot snapshot;
    private final BufferedImage avatar;
    private BufferedImage cardImage;
    private DynamicTexture cardTexture;
    private final PerformanceMaskOptions maskOptions = new PerformanceMaskOptions();
    private Button maskButton;
    private int left;
    private int top;
    private int cardW;
    private int cardH;

    PerformanceScreen(PerformanceSnapshot snapshot) {
        super(Component.literal("STAHelp 客户端性能"));
        this.snapshot = snapshot;
        this.avatar = PlayerAvatarLoader.load(Minecraft.getInstance());
    }

    @Override
    protected void init() {
        int marginX = 16;
        int marginBottom = 46;
        int usableW = Math.max(120, this.width - marginX * 2);
        int usableH = Math.max(90, this.height - marginBottom - 16);
        cardW = Math.min(MAX_VIEW_W, usableW);
        cardH = cardW * CARD_H / CARD_W;
        if (cardH > usableH) {
            cardH = usableH;
            cardW = cardH * CARD_W / CARD_H;
        }
        left = (this.width - cardW) / 2;
        top = Math.max(6, (this.height - marginBottom - cardH) / 2);
        rebuildCard();
        uploadCard();

        int by = this.height - 30;
        int total = Math.min(600, this.width - 24);
        int bw = Math.max(70, (total - 24) / 5);
        int bx = (this.width - (bw * 5 + 24)) / 2;
        addRenderableWidget(Button.builder(Component.literal("30s 测试"), b -> PerformanceTest.start(this.minecraft, 30))
                .bounds(bx, by, bw, 22).build());
        addRenderableWidget(Button.builder(Component.literal("60s 测试"), b -> PerformanceTest.start(this.minecraft, 60))
                .bounds(bx + bw + 6, by, bw, 22).build());
        addRenderableWidget(Button.builder(Component.literal("保存卡片"), b -> savePng())
                .bounds(bx + (bw + 6) * 2, by, bw, 22).build());
        maskButton = addRenderableWidget(Button.builder(Component.literal(maskLabel()), b ->
                this.minecraft.setScreenAndShow(new PerformanceMaskScreen(this, maskOptions)))
                .bounds(bx + (bw + 6) * 3, by, bw, 22).build());
        addRenderableWidget(Button.builder(Component.literal("关闭"), b -> onClose())
                .bounds(bx + (bw + 6) * 4, by, bw, 22).build());
    }

    private String maskLabel() {
        int n = maskOptions.count();
        return n == 0 ? "打码 // OFF" : "打码 // " + n;
    }

    private void rebuildCard() {
        int guiScale = 1;
        try {
            guiScale = Math.max(1, (int) Math.ceil(this.minecraft.getWindow().getGuiScale()));
        } catch (Throwable ignored) {
        }
        int renderWidth = Math.max(CARD_W, Math.min(2400, cardW * guiScale));
        cardImage = PerformanceCardRenderer.renderImage(snapshot,
                maskOptions.avatar ? null : avatar, maskLabel(), renderWidth, maskOptions);
    }

    private void uploadCard() {
        if (cardImage == null || this.minecraft == null) {
            return;
        }
        releaseCard();
        try {
            int iw = cardImage.getWidth();
            int ih = cardImage.getHeight();
            NativeImage image = new NativeImage(iw, ih, true);
            for (int y = 0; y < ih; y++) {
                for (int x = 0; x < iw; x++) {
                    int argb = cardImage.getRGB(x, y);
                    int abgr = (argb & 0xFF00FF00)
                            | ((argb & 0xFF) << 16)
                            | ((argb >> 16) & 0xFF);
                    image.setPixelABGR(x, y, abgr);
                }
            }
            cardTexture = new DynamicTexture(() -> "STAHelp performance card", image);
            this.minecraft.getTextureManager().register(CARD_ID, cardTexture);
        } catch (Throwable ignored) {
            cardTexture = null;
        }
    }

    private void releaseCard() {
        if (cardTexture != null && this.minecraft != null) {
            this.minecraft.getTextureManager().release(CARD_ID);
            cardTexture = null;
        }
    }

    private void savePng() {
        if (this.minecraft == null) {
            return;
        }
        try {
            BufferedImage output = PerformanceCardRenderer.renderImage(snapshot,
                    maskOptions.avatar ? null : avatar, maskLabel(), Math.max(CARD_W, cardW), maskOptions);
            Path dir = this.minecraft.gameDirectory.toPath().resolve("screenshots");
            java.nio.file.Files.createDirectories(dir);
            Path file = dir.resolve("stahelp-performance-"
                    + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                    + ".png");
            ImageIO.write(output, "png", file.toFile());
            SafetyFakeplayerReminder.sendChat(this.minecraft, Component.literal(
                    "性能卡已保存到 screenshots/" + file.getFileName()).withStyle(ChatFormatting.GREEN));
        } catch (Exception ex) {
            SafetyFakeplayerReminder.sendChat(this.minecraft, Component.literal(
                    "保存性能卡失败：" + ex.getMessage()).withStyle(ChatFormatting.RED));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX, int mouseY, float partialTick) {
        extractor.fill(0, 0, this.width, this.height, 0xB8000000);
        if (cardTexture != null) {
            int imageW = cardImage.getWidth();
            int imageH = cardImage.getHeight();
            extractor.blit(RenderPipelines.GUI_TEXTURED, CARD_ID, left, top, 0, 0,
                    cardW, cardH, imageW, imageH, imageW, imageH, -1);
        } else {
            extractor.fill(left, top, left + cardW, top + cardH, 0xFF05080F);
        }
        super.extractRenderState(extractor, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        releaseCard();
        super.onClose();
    }
}
