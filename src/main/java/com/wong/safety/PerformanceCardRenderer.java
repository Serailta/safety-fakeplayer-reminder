package com.wong.safety;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Locale;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.imageio.ImageIO;

/** 把性能卡单独渲染成 PNG，不包含游戏背景。 */
final class PerformanceCardRenderer {
    private static final int W = 1200;
    private static final int H = 675;
    private static final Color BG = new Color(5, 8, 15);
    private static final Color PANEL = new Color(10, 16, 28, 235);
    private static final Color PANEL_2 = new Color(16, 25, 42);
    private static final Color TEXT = new Color(235, 245, 255);
    private static final Color MUTED = new Color(130, 150, 172);
    private static final Color CYAN = new Color(0, 240, 255);
    private static final Color MAGENTA = new Color(255, 42, 109);
    private static final Color YELLOW = new Color(249, 248, 113);
    private static final Color LIME = new Color(140, 255, 120);
    private static final Color INK = new Color(8, 12, 20);

    private PerformanceCardRenderer() {
    }

    static BufferedImage renderImage(PerformanceSnapshot s, BufferedImage avatar, String suffix) {
        return renderImage(s, avatar, suffix, W, new PerformanceMaskOptions());
    }

    static BufferedImage renderImage(PerformanceSnapshot s, BufferedImage avatar, String suffix, int targetWidth) {
        return renderImage(s, avatar, suffix, targetWidth, new PerformanceMaskOptions());
    }

    static BufferedImage renderImage(PerformanceSnapshot s, BufferedImage avatar, String suffix,
                                     int targetWidth, PerformanceMaskOptions mask) {
        int width = Math.max(320, targetWidth);
        int height = Math.max(180, Math.round(width * (H / (float) W)));
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.scale(width / (double) W, height / (double) H);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        drawBackground(g);
        drawHeader(g, s, avatar, mask);
        drawHardware(g, s, mask);
        drawGame(g, s, mask);
        drawNetworkCharts(g, s, mask);
        drawComment(g, s, mask);
        drawFooter(g, suffix);
        g.dispose();
        return image;
    }

    static Path render(PerformanceSnapshot s, Path directory, String suffix,
                       BufferedImage avatar) throws Exception {
        BufferedImage image = renderImage(s, avatar, suffix);
        java.nio.file.Files.createDirectories(directory);
        Path file = directory.resolve("stahelp-performance-"
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + ".png");
        ImageIO.write(image, "png", file.toFile());
        return file;
    }

    private static void drawBackground(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(9, 14, 26), 0, H, BG));
        g.fillRect(0, 0, W, H);
        g.setColor(new Color(0, 240, 255, 18));
        for (int x = 0; x < W; x += 40) {
            g.drawLine(x, 0, x, H);
        }
        g.setColor(new Color(255, 42, 109, 14));
        for (int y = 0; y < H; y += 40) {
            g.drawLine(0, y, W, y);
        }
        g.setColor(new Color(0, 240, 255, 22));
        for (int y = 0; y < H; y += 4) {
            g.drawLine(0, y, W, y);
        }
        g.setColor(new Color(255, 42, 109, 150));
        g.fillRect(0, 0, W, 5);
        g.setColor(new Color(0, 240, 255, 150));
        g.fillRect(0, 5, W, 3);
        g.setColor(new Color(255, 42, 109, 32));
        g.fillPolygon(new Polygon(new int[]{W - 430, W - 180, W - 80, W - 230},
                new int[]{0, 0, 120, 120}, 4));
        g.setColor(new Color(0, 240, 255, 18));
        g.fillPolygon(new Polygon(new int[]{0, 160, 60, 0},
                new int[]{H - 150, H - 150, H, H}, 4));
    }

    private static void drawHeader(Graphics2D g, PerformanceSnapshot s, BufferedImage avatar, PerformanceMaskOptions mask) {
        int ax = 42;
        int ay = 32;
        g.setColor(new Color(9, 14, 24, 240));
        g.fillRect(ax, ay, 96, 96);
        Path2D frame = new Path2D.Float();
        frame.moveTo(ax, ay + 16);
        frame.lineTo(ax + 16, ay);
        frame.lineTo(ax + 96, ay);
        frame.lineTo(ax + 96, ay + 80);
        frame.lineTo(ax + 80, ay + 96);
        frame.lineTo(ax, ay + 96);
        frame.closePath();
        g.setColor(MAGENTA);
        g.setStroke(new BasicStroke(2.4f));
        g.draw(frame);
        if (avatar != null && !mask.avatar) {
            g.drawImage(avatar, ax + 10, ay + 10, 76, 76, null);
        } else {
            g.setColor(PANEL_2);
            g.fillRect(ax + 10, ay + 10, 76, 76);
            if (mask.avatar) {
                g.setColor(new Color(255, 42, 42));
                g.setFont(font(Font.BOLD, 10));
                String unknown = "UNKNOWN";
                g.drawString(unknown, ax + 48 - g.getFontMetrics().stringWidth(unknown) / 2f, ay + 42);
                g.setFont(font(Font.BOLD, 7));
                String psycho = "CYBERPSYCHO";
                g.drawString(psycho, ax + 48 - g.getFontMetrics().stringWidth(psycho) / 2f, ay + 57);
            } else {
                g.setColor(YELLOW);
                g.setFont(font(Font.BOLD, 34));
                String initial = s.player() == null || s.player().isBlank() ? "?" : s.player().substring(0, 1).toUpperCase();
                g.drawString(initial, ax + 40, ay + 64);
            }
        }

        g.setFont(font(Font.BOLD, 38));
        g.setColor(new Color(255, 42, 109, 120));
        g.drawString("CLIENT PROFILE", 160, 74);
        g.setColor(TEXT);
        g.drawString("CLIENT PROFILE", 157, 71);
        g.setColor(CYAN);
        g.setFont(font(Font.BOLD, 12));
        g.drawString("STAHELP // NC-2077 PERFORMANCE DIAGNOSTIC", 159, 96);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 14));
        String player = mask.player ? garble(6, 0x91A7E) : s.player();
        String server = mask.server ? garble(9, 0x5E7AE) : s.server();
        String ping = mask.ping ? garble(6, 0x51C0DE) : s.pingLine();
        g.drawString(player + "   //   " + server + "   //   " + ping, 159, 119);

        g.setColor(MAGENTA);
        g.fillRoundRect(W - 332, 38, 290, 30, 8, 8);
        g.setColor(INK);
        g.setFont(font(Font.BOLD, 13));
        String badge = "ZMC CITY // MINECRAFT 26.3";
        g.drawString(badge, W - 332 + (290 - g.getFontMetrics().stringWidth(badge)) / 2f, 58);
        g.setColor(CYAN);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("TOP SECRET // HANDLE DATA WITH CARE", W - 332, 88);
    }

    private static void drawHardware(Graphics2D g, PerformanceSnapshot s, PerformanceMaskOptions mask) {
        int x = 42;
        int y = 160;
        int w = 550;
        int h = 380;
        card(g, x, y, w, h, "HARDWARE // 义体", MAGENTA);
        int tx = x + 22;
        int right = w - 44;
        chip(g, tx, y + 42, "CPU", CYAN);
        g.setColor(TEXT);
        g.setFont(font(Font.BOLD, 17));
        drawFit(g, mask.cpu ? garble(20, 0xC0FFEE) : s.cpuModel(), tx + 54, y + 59, right - 54);
        chip(g, tx, y + 72, "GPU", MAGENTA);
        g.setColor(TEXT);
        g.setFont(font(Font.BOLD, 17));
        drawFit(g, mask.gpu ? garble(20, 0xBADF00D) : s.gpuModel(), tx + 54, y + 89, right - 54);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("SYSTEM", tx, y + 110);
        g.setColor(new Color(200, 220, 235));
        g.setFont(font(Font.PLAIN, 12));
        drawFit(g, mask.system ? garble(22, 0x05E1) : s.osLine(), tx + 68, y + 110, right - 68);

        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("CORES", tx, y + 132);
        g.setColor(YELLOW);
        g.setFont(font(Font.BOLD, 13));
        g.drawString(mask.system ? garble(13, 0xC02E5) : s.cores() + " / " + s.arch(), tx + 68, y + 132);

        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("SYSTEM RAM", tx, y + 154);
        g.setColor(TEXT);
        g.setFont(font(Font.PLAIN, 12));
        g.drawString(mask.memory ? garble(11, 0x5A11) : s.systemMemoryLine(), tx + 94, y + 154);

        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("GAME RAM", tx, y + 176);
        g.setColor(YELLOW);
        g.setFont(font(Font.BOLD, 12));
        g.drawString(mask.memory ? garble(13, 0x6A11) : s.memoryLine(), tx + 94, y + 176);

        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("JAVA", tx, y + 198);
        g.setColor(TEXT);
        g.setFont(font(Font.PLAIN, 12));
        drawFit(g, mask.java ? garble(18, 0x1A7A) : s.javaVersion() + " / " + s.javaVendor(), tx + 68, y + 198, right - 68);

        int barY = y + 218;
        g.setColor(new Color(2, 8, 14));
        g.fillRect(tx, barY, right, 16);
        double ratio = mask.memory || s.maxMemoryMb() <= 0 ? 0 : Math.min(1.0, s.usedMemoryMb() / (double) s.maxMemoryMb());
        g.setColor(MAGENTA);
        g.fillRect(tx, barY, (int) (right * ratio), 16);
        g.setColor(new Color(0, 240, 255, 180));
        g.fillRect(tx, barY, (int) (right * ratio), 2);
        g.setColor(TEXT);
        g.setFont(font(Font.BOLD, 11));
        g.drawString(mask.memory ? garble(12, 0x4EA9) : String.format("%.0f%%  JVM HEAP", ratio * 100), tx + 8, barY + 13);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 10));
        g.drawString("已分配 / 上限", tx, y + 256);
    }

    private static void drawGame(Graphics2D g, PerformanceSnapshot s, PerformanceMaskOptions mask) {
        int x = 608;
        int y = 160;
        int w = 550;
        int h = 380;
        card(g, x, y, w, h, "NETRUNNER // GAME", CYAN);
        if (mask.fps) {
            g.setColor(MAGENTA);
            g.setFont(font(Font.BOLD, 48));
            g.drawString(garble(3, 0xF00DCAFE), x + 52, y + 100);
            g.setColor(MUTED);
            g.setFont(font(Font.BOLD, 11));
            g.drawString("FPS // DATA CORRUPTED", x + 54, y + 118);
        } else {
            g.setColor(YELLOW);
            g.setFont(font(Font.BOLD, 58));
            String fpsText = String.valueOf(s.fps());
            int fpsWidth = width(g, fpsText, font(Font.BOLD, 58));
            g.drawString(fpsText, x + 52, y + 100);
            g.setColor(YELLOW);
            g.setFont(font(Font.BOLD, 8));
            g.drawString("AVG", x + 52 + fpsWidth - 2, y + 92);
            int fpsBarX = x + 52 + fpsWidth + 24;
            int fpsBarW = Math.max(180, x + w - 24 - fpsBarX);
            g.setFont(font(Font.BOLD, 14));
            fpsBar(g, fpsBarX, y + 76, fpsBarW, s.fps());

            int[] fpsHistory = FpsHistory.snapshot();
            int fpsMin = fpsHistory.length == 0 ? s.fps() : Arrays.stream(fpsHistory).min().orElse(s.fps());
            int fpsMax = fpsHistory.length == 0 ? s.fps() : Arrays.stream(fpsHistory).max().orElse(s.fps());
            double volatility = s.fps() <= 0 ? 0 : (fpsMax - fpsMin) * 100.0 / s.fps();
            int testSeconds = PerformanceTest.lastDurationSeconds();
            g.setFont(font(Font.PLAIN, 7));
            g.setColor(MUTED);
            g.drawString(testSeconds + "s 测试   max " + fpsMax + "   min " + fpsMin
                    + "   波动 " + String.format(Locale.ROOT, "%.1f%%", volatility), fpsBarX, y + 94);
            if (s.fps() > 666) {
                String hot = ">666 FPS   JOHNNY: 这玩意劲太大了，V。";
                g.setColor(MAGENTA);
                g.drawString(hot, x + w - 10 - width(g, hot, font(Font.PLAIN, 7)), y + 94);
            }
        }

        int gy = y + 136;
        gy = pair(g, x + 22, gy, "渲染", mask.game ? garble(8, 0x5EAD1) : s.renderDistance() + " 区块",
                "模拟", mask.game ? garble(8, 0x5EAD2) : s.simulationDistance() + " 区块");
        gy = pair(g, x + 22, gy, "实体", mask.game ? garble(8, 0x5EAD3) : String.valueOf(s.entities()),
                "区块", mask.game ? garble(8, 0x5EAD4) : String.valueOf(s.chunks()));
        gy = pair(g, x + 22, gy, "维度", mask.game ? garble(8, 0x5EAD5) : shortDim(s.dimension()),
                "坐标", mask.game ? garble(12, 0x5EAD6) : s.position());
        gy = pair(g, x + 22, gy, "收包", mask.network ? garble(9, 0xA11CE) : s.packetOutLine(),
                "发包", mask.network ? garble(9, 0xB0B) : s.packetInLine());
        gy = pair(g, x + 22, gy, "延迟", mask.ping ? garble(7, 0xDEADBEEF) : s.pingLine(),
                "画质", mask.game ? garble(8, 0xFEEDFACE) : s.graphics());
        pair(g, x + 22, gy, "窗口", mask.game ? garble(9, 0x5EAD7) : s.windowWidth() + "×" + s.windowHeight(),
                "Java", mask.java ? garble(8, 0x5EAD8) : s.javaVersion());
    }

    private static void drawNetworkCharts(Graphics2D g, PerformanceSnapshot s, PerformanceMaskOptions mask) {
        if (mask.network) {
            maskedChart(g, 42, 438, 550, 94, "BANDWIDTH // DATA CORRUPTED", MAGENTA);
            maskedChart(g, 608, 438, 550, 94, "PING // DATA CORRUPTED", CYAN);
            return;
        }
        NetworkStats n = s.network();
        drawBandwidthChart(g, n, 42, 438, 550, 94);
        drawPingChart(g, n, 608, 438, 550, 94);
    }

    private static void drawBandwidthChart(Graphics2D g, NetworkStats n, int x, int y, int w, int h) {
        g.setColor(new Color(5, 10, 18, 220));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(255, 42, 109, 200));
        g.drawRect(x, y, w, h);
        g.setColor(new Color(255, 42, 109, 50));
        g.drawRect(x + 1, y + 1, w - 2, h - 2);
        g.setFont(font(Font.BOLD, 9));
        g.setColor(MAGENTA);
        g.drawString("BANDWIDTH // 下行 B/s（柱） · 上行 pkt/s（线）", x + 8, y + 18);
        g.setFont(font(Font.PLAIN, 8));
        g.setColor(MUTED);
        String stats = rate(n.bandwidthMin()) + " / " + rate(n.bandwidthAvg()) + " / " + rate(n.bandwidthMax());
        g.drawString("min / avg / max  " + stats, x + w - 8 - width(g, "min / avg / max  " + stats, font(Font.PLAIN, 8)), y + 18);

        int bx = x + 10;
        int by = y + 28;
        int bw = w - 46;
        int bh = h - 38;
        drawNeonGrid(g, bx, by, bw, bh, new Color(255, 42, 109));
        double max = Math.max(1048576.0, n.bandwidthMax());
        double logMax = Math.log1p(max);
        for (double ref : new double[]{64, 1024, 16384, 1048576}) {
            int lineY = by + bh - (int) Math.round(Math.log1p(ref) / logMax * bh);
            g.setColor(new Color(0, 240, 255, 95));
            g.drawLine(bx, lineY, bx + bw, lineY);
            g.setColor(new Color(140, 235, 255, 180));
            g.setFont(font(Font.PLAIN, 7));
            g.drawString(refLabel(ref), bx + bw + 3, lineY + 3);
        }

        double[] history = n.bandwidthHistory();
        if (history.length == 0) {
            return;
        }
        int slots = Math.max(1, Math.min(60, history.length));
        double slotW = bw / (double) slots;
        Color bar = MAGENTA;
        int start = Math.max(0, history.length - slots);
        for (int i = start; i < history.length; i++) {
            double v = history[i];
            int barH = (int) Math.round(Math.log1p(v) / logMax * bh);
            int px = bx + (int) Math.round((i - start) * slotW);
            g.setColor(new Color(bar.getRed(), bar.getGreen(), bar.getBlue(), 210));
            g.fillRect(px, by + bh - Math.max(1, barH), Math.max(1, (int) Math.ceil(slotW) - 1), Math.max(1, barH));
        }

        // 上行包速率：原版带宽日志只有下行字节，因此单独用 pkt/s 绘制青色折线。
        int[] upload = n.uploadHistory();
        if (upload.length > 1) {
            int ustart = Math.max(0, upload.length - slots);
            int umax = 1;
            double usum = 0;
            for (int i = ustart; i < upload.length; i++) {
                umax = Math.max(umax, upload[i]);
                usum += upload[i];
            }
            int un = upload.length - ustart;
            int prevX = -1;
            int prevY = -1;
            for (int i = ustart; i < upload.length; i++) {
                int px = bx + (int) Math.round((i - ustart) * slotW);
                int py = by + bh - (int) Math.round(Math.min(1.0, upload[i] / (double) Math.max(1, umax)) * bh);
                if (prevX >= 0) {
                    g.setColor(new Color(0, 240, 255, 55));
                    g.setStroke(new BasicStroke(3f));
                    g.drawLine(prevX, prevY, px, py);
                    g.setColor(CYAN);
                    g.setStroke(new BasicStroke(1.2f));
                    g.drawLine(prevX, prevY, px, py);
                }
                prevX = px;
                prevY = py;
            }
            g.setStroke(new BasicStroke(1f));
            String uploadLabel = "上行 avg " + Math.round(usum / Math.max(1, un)) + " pkt/s";
            g.setFont(font(Font.PLAIN, 8));
            int labelW = width(g, uploadLabel, font(Font.PLAIN, 8));
            g.setColor(new Color(4, 8, 14, 210));
            g.fillRect(bx + 2, by + bh - 14, labelW + 6, 12);
            g.setColor(CYAN);
            g.drawString(uploadLabel, bx + 5, by + bh - 4);
        }
    }

    private static void drawPingChart(Graphics2D g, NetworkStats n, int x, int y, int w, int h) {
        g.setColor(new Color(5, 10, 18, 220));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0, 240, 255, 200));
        g.drawRect(x, y, w, h);
        g.setColor(new Color(0, 240, 255, 50));
        g.drawRect(x + 1, y + 1, w - 2, h - 2);
        g.setFont(font(Font.BOLD, 9));
        g.setColor(CYAN);
        g.drawString("PING // 网络延迟", x + 8, y + 18);
        g.setFont(font(Font.PLAIN, 8));
        g.setColor(MUTED);
        String stats = n.pingMin() + " / " + n.pingAvg() + " / " + n.pingMax() + " ms";
        g.drawString("min / avg / max  " + stats, x + w - 8 - width(g, "min / avg / max  " + stats, font(Font.PLAIN, 8)), y + 18);

        int bx = x + 10;
        int by = y + 28;
        int bw = w - 46;
        int bh = h - 38;
        drawNeonGrid(g, bx, by, bw, bh, new Color(0, 240, 255));
        double max = Math.max(500.0, n.pingMax());
        int refY = by + bh - (int) Math.round(Math.min(1.0, 500.0 / max) * bh);
        g.setColor(new Color(255, 200, 80, 110));
        g.drawLine(bx, refY, bx + bw, refY);
        g.setColor(new Color(255, 220, 140, 190));
        g.setFont(font(Font.PLAIN, 7));
        g.drawString("500 ms", bx + bw + 3, refY + 3);

        int[] history = n.pingHistory();
        if (history.length == 0) {
            return;
        }
        int slots = Math.max(1, Math.min(60, history.length));
        double slotW = bw / (double) slots;
        int start = Math.max(0, history.length - slots);
        for (int i = start; i < history.length; i++) {
            int v = history[i];
            int barH = (int) Math.round(Math.min(1.0, v / max) * bh);
            int px = bx + (int) Math.round((i - start) * slotW);
            g.setColor(pingColor(v));
            g.fillRect(px, by + bh - Math.max(1, barH), Math.max(1, (int) Math.ceil(slotW) - 1), Math.max(1, barH));
        }
    }

    private static void drawNeonGrid(Graphics2D g, int x, int y, int w, int h, Color accent) {
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 22));
        for (int i = 1; i < 6; i++) {
            int gy = y + h * i / 6;
            g.drawLine(x, gy, x + w, gy);
        }
        g.setColor(new Color(0, 240, 255, 14));
        for (int i = 1; i < 10; i++) {
            int gx = x + w * i / 10;
            g.drawLine(gx, y, gx, y + h);
        }
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 60));
        g.drawLine(x, y + h, x + w, y + h);
    }

    private static String rate(double bytesPerSecond) {
        if (bytesPerSecond >= 1048576) return String.format(java.util.Locale.ROOT, "%.1f MiB/s", bytesPerSecond / 1048576.0);
        if (bytesPerSecond >= 1024) return String.format(java.util.Locale.ROOT, "%.1f KiB/s", bytesPerSecond / 1024.0);
        return String.format(java.util.Locale.ROOT, "%.0f B/s", bytesPerSecond);
    }

    private static String refLabel(double bps) {
        if (bps >= 1048576) return "1MiB/s";
        if (bps >= 1024) return String.format(java.util.Locale.ROOT, "%.0fKiB/s", bps / 1024.0);
        return String.format(java.util.Locale.ROOT, "%.0fB/s", bps);
    }

    private static Color blend(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    private static Color pingColor(int ping) {
        double t = Math.min(1.0, Math.max(0, ping / 500.0));
        if (t < 0.5) return blend(new Color(70, 230, 120), new Color(250, 220, 70), t * 2);
        return blend(new Color(250, 220, 70), new Color(255, 65, 70), (t - 0.5) * 2);
    }

    private static void drawComment(Graphics2D g, PerformanceSnapshot s, PerformanceMaskOptions mask) {
        if (mask.comment) {
            drawCommentedMask(g);
            return;
        }
        int x = 42;
        int y = 548;
        int w = W - 84;
        int h = 84;
        Polygon p = new Polygon(new int[]{x + 16, x + w, x + w - 18, x},
                new int[]{y, y, y + h, y + h}, 4);
        g.setColor(new Color(8, 13, 22, 245));
        g.fillPolygon(p);
        g.setColor(MAGENTA);
        g.setStroke(new BasicStroke(1.6f));
        g.drawPolygon(p);
        g.fillRect(x + 16, y, 5, h);
        g.setColor(MAGENTA);
        g.setFont(font(Font.BOLD, 12));
        g.drawString("JOHNNY // RELIC", x + 34, y + 18);
        g.setColor(new Color(255, 42, 109, 120));
        g.fillRoundRect(x + w - 92, y + 8, 62, 18, 6, 6);
        g.setColor(YELLOW);
        g.setFont(font(Font.BOLD, 10));
        String city = "ZMC CITY";
        g.drawString(city, x + w - 92 + (62 - g.getFontMetrics().stringWidth(city)) / 2f, y + 21);

        g.setColor(YELLOW);
        g.setFont(font(Font.BOLD, 18));
        drawFit(g, s.johnny(), x + 34, y + 40, w - 80);
        g.setColor(CYAN);
        g.setFont(font(Font.PLAIN, 13));
        drawFit(g, s.modernComment(), x + 34, y + 62, w - 80);
        g.setColor(new Color(0, 240, 255, 80));
        g.fillRect(x + 34, y + 74, w - 68, 1);
    }

    private static String garble(int length, int seed) {
        String palette = "▓▒█#@%&$?!<>/|01XZ";
        StringBuilder out = new StringBuilder(length);
        long x = seed == 0 ? 0x9E3779B9L : seed;
        for (int i = 0; i < length; i++) {
            x = x * 6364136223846793005L + 1442695040888963407L;
            int idx = (int) ((x >>> 33) % palette.length());
            out.append(palette.charAt(idx));
        }
        return out.toString();
    }

    private static void maskedChart(Graphics2D g, int x, int y, int w, int h, String label, Color accent) {
        g.setColor(new Color(5, 10, 18, 235));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 210));
        g.drawRect(x, y, w, h);
        g.setFont(font(Font.BOLD, 10));
        g.setColor(accent);
        g.drawString(label, x + 12, y + 20);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 9));
        drawFit(g, garble(52, 0x4D41534B), x + 12, y + 42, w - 24);
        drawFit(g, garble(52, 0x5349474E), x + 12, y + 58, w - 24);
        drawFit(g, garble(52, 0x4E4F4953), x + 12, y + 74, w - 24);
    }

    private static void drawCommentedMask(Graphics2D g) {
        int x = 42;
        int y = 548;
        int w = W - 84;
        int h = 84;
        Polygon p = new Polygon(new int[]{x + 16, x + w, x + w - 18, x},
                new int[]{y, y, y + h, y + h}, 4);
        g.setColor(new Color(8, 13, 22, 245));
        g.fillPolygon(p);
        g.setColor(MAGENTA);
        g.setStroke(new BasicStroke(1.6f));
        g.drawPolygon(p);
        g.setColor(MAGENTA);
        g.setFont(font(Font.BOLD, 12));
        g.drawString("JOHNNY // RELIC", x + 34, y + 18);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 14));
        drawFit(g, garble(58, 0xC0FFEE7), x + 34, y + 40, w - 80);
        g.setColor(CYAN);
        g.setFont(font(Font.PLAIN, 12));
        drawFit(g, garble(58, 0xC0FFEE8), x + 34, y + 62, w - 80);
    }

    private static void drawFooter(Graphics2D g, String suffix) {
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString("STAHELP // v0.1.0", 42, 660);
        g.drawString(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")), 190, 660);
        g.setColor(CYAN);
        g.drawString("LOCAL ONLY // 本地生成", W - 260, 660);
        if (suffix != null && !suffix.isBlank()) {
            g.setColor(MAGENTA);
            g.drawString(suffix, W - 86, 660);
        }
    }

    private static void card(Graphics2D g, int x, int y, int w, int h, String title, Color accent) {
        g.setColor(PANEL);
        g.fill(new RoundRectangle2D.Float(x, y, w, h, 16, 16));
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 70));
        g.fillRect(x + 1, y + 1, w - 2, 2);
        g.setColor(accent);
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new RoundRectangle2D.Float(x, y, w, h, 16, 16));
        g.setColor(accent);
        g.setFont(font(Font.BOLD, 13));
        g.drawString(title, x + 22, y + 25);
        g.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 100));
        g.drawLine(x + 22, y + 34, x + w - 22, y + 34);
    }

    private static void chip(Graphics2D g, int x, int y, String text, Color color) {
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 40));
        g.fillRoundRect(x, y, 44, 18, 6, 6);
        g.setColor(color);
        g.setFont(font(Font.BOLD, 10));
        g.drawString(text, x + 8, y + 13);
    }

    private static int pair(Graphics2D g, int x, int y, String l1, String v1, String l2, String v2) {
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString(l1, x, y);
        g.setColor(TEXT);
        g.setFont(font(Font.BOLD, 12));
        g.drawString(fit(g, v1, 150), x + 52, y);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 11));
        g.drawString(l2, x + 254, y);
        g.setColor(TEXT);
        g.setFont(font(Font.BOLD, 12));
        g.drawString(fit(g, v2, 150), x + 306, y);
        return y + 24;
    }

    private static void fpsBar(Graphics2D g, int x, int y, int w, int fps) {
        g.setColor(new Color(1, 6, 10));
        g.fillRect(x, y, w, 10);
        g.setColor(fps < 60 ? MAGENTA : CYAN);
        g.fillRect(x, y, w, 10);
        int avgX = x + Math.round(w * Math.max(0, Math.min(1, fps / 666.0f)));
        g.setColor(MAGENTA);
        g.fillRect(Math.max(x, Math.min(x + w - 2, avgX - 1)), y - 2, 2, 14);
        g.setColor(MUTED);
        g.setFont(font(Font.PLAIN, 10));
        g.drawString("0", x, y - 4);
        g.drawString("666", x + w - 18, y - 4);

        int[] history = FpsHistory.snapshot();
        if (history.length > 1) {
            int lo = Integer.MAX_VALUE;
            int hi = 0;
            for (int value : history) {
                lo = Math.min(lo, value);
                hi = Math.max(hi, value);
            }
            int mid = (lo + hi) / 2;
            int span = Math.max(1, hi - lo);
            Path2D.Float line = new Path2D.Float();
            for (int i = 0; i < history.length; i++) {
                int px = x + Math.round(i * (w - 1) / (float) (history.length - 1));
                int py = y + 5 - Math.round((history[i] - mid) / (float) span * 8);
                py = Math.max(y - 2, Math.min(y + 12, py));
                if (i == 0) line.moveTo(px, py);
                else line.lineTo(px, py);
            }
            g.setColor(new Color(255, 42, 109, 40));
            g.setStroke(new BasicStroke(3f));
            g.draw(line);
            g.setColor(MAGENTA);
            g.setStroke(new BasicStroke(1.6f));
            g.draw(line);
            g.setStroke(new BasicStroke(1f));
        }
    }

    private static void drawFit(Graphics2D g, String text, int x, int y, int maxWidth) {
        g.drawString(fit(g, text, maxWidth), x, y);
    }

    private static String fit(Graphics2D g, String value, int maxWidth) {
        String text = value == null ? "-" : value;
        while (text.length() > 1 && g.getFontMetrics().stringWidth(text) > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return text.equals(value != null ? value : "-") ? text
                : text.substring(0, Math.max(0, text.length() - 1)) + "…";
    }

    private static int width(Graphics2D g, String text, Font font) {
        return g.getFontMetrics(font).stringWidth(text);
    }

    private static Font font(int style, int size) {
        Font yahei = new Font("Microsoft YaHei", style, size);
        if (yahei.canDisplay('中') && yahei.canDisplay('义')) {
            return yahei;
        }
        Font simsun = new Font("SimSun", style, size);
        if (simsun.canDisplay('中') && simsun.canDisplay('义')) {
            return simsun;
        }
        return new Font(Font.SANS_SERIF, style, size);
    }

    private static String shortDim(String value) {
        if (value == null) {
            return "-";
        }
        int colon = value.indexOf(':');
        return colon >= 0 ? value.substring(colon + 1) : value;
    }
}
