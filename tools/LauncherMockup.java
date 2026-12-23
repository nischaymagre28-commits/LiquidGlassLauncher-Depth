import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.*;

public class LauncherMockup {
    public static void main(String[] args) throws Exception {
        File res = new File(args[0]);
        File out = new File(args[1]);
        int W = 540, H = 1170;
        BufferedImage canvas = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        // 1. Background depth wallpaper (Aurora Peaks)
        BufferedImage bg = ImageIO.read(new File(res, "wall_aurora_peaks.jpg"));
        double sr = (double) bg.getWidth() / bg.getHeight();
        double vr = (double) W / H;
        int dw = W, dh = H;
        if (sr > vr) { dh = H; dw = (int)(dh * sr); } else { dw = W; dh = (int)(dw / sr); }
        g.drawImage(bg, (W - dw) / 2, (H - dh) / 2, dw, dh, null);

        // 2. Giant Liquid Glass Depth Clock (behind peaks!)
        String dateStr = "WED, 23 DECEMBER";
        g.setFont(new Font("SansSerif", Font.BOLD, 16));
        FontMetrics fmD = g.getFontMetrics();
        g.setColor(new Color(238, 248, 255, 220));
        g.drawString(dateStr, (W - fmD.stringWidth(dateStr)) / 2, 166);

        g.setFont(new Font("SansSerif", Font.BOLD, 168));
        FontMetrics fmC = g.getFontMetrics();
        String timeStr = "9:41";
        int tx = (W - fmC.stringWidth(timeStr)) / 2;
        int ty = 326;
        Shape clockShape = g.getFont().createGlyphVector(g.getFontRenderContext(), timeStr).getOutline(tx, ty);
        g.setColor(new Color(0, 10, 28, 70));
        g.translate(2, 7); g.fill(clockShape); g.translate(-2, -7);
        g.setPaint(new GradientPaint(0, 195, new Color(255, 255, 255, 215), 0, 345, new Color(118, 245, 212, 155)));
        g.fill(clockShape);
        g.setStroke(new BasicStroke(2.2f));
        g.setPaint(new GradientPaint(0, 195, new Color(255, 255, 255, 235), 0, 345, new Color(255, 255, 255, 80)));
        g.draw(clockShape);

        // 3. Foreground Depth Cutout (Peaks occluding clock!)
        BufferedImage fg = ImageIO.read(new File(res, "wall_aurora_peaks_fg.png"));
        g.drawImage(fg, (W - dw) / 2, (H - dh) / 2, dw, dh, null);

        // Subtle atmospheric bottom scrim
        g.setPaint(new GradientPaint(0, H * 0.65f, new Color(0, 0, 0, 0), 0, H, new Color(4, 10, 22, 95)));
        g.fillRect(0, (int)(H * 0.65f), W, H);

        // 4. Water-drop ripple wave shimmer
        g.setStroke(new BasicStroke(3.2f));
        g.setColor(new Color(205, 245, 255, 95));
        g.drawOval(132, 540, 276, 276);
        g.setStroke(new BasicStroke(1.8f));
        g.setColor(new Color(110, 228, 255, 70));
        g.drawOval(162, 570, 216, 216);

        // 5. Borderless floating liquid glass icons (3 rows x 4 cols below depth clock!)
        String[][] grid = {
            {"ic_glass_photos", "Photos"}, {"ic_glass_whatsapp", "WhatsApp"}, {"ic_glass_instagram", "Instagram"}, {"ic_glass_facebook", "Facebook"},
            {"ic_glass_youtube", "YouTube"}, {"ic_glass_spotify", "Spotify"}, {"ic_glass_maps", "Maps"}, {"ic_glass_playstore", "Play Store"},
            {"ic_glass_games", "Games"}, {"ic_glass_music", "Music"}, {"ic_glass_launcher", "Glass Set"}, {"ic_glass_wallpaper", "Depth Wall"}
        };
        int cols = 4, cellW = 122, cellH = 148, startX = 26, startY = 516;
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        for (int i = 0; i < grid.length; i++) {
            BufferedImage ic = ImageIO.read(new File(res, grid[i][0] + ".png"));
            int cx = startX + (i % cols) * cellW + cellW / 2;
            int cy = startY + (i / cols) * cellH + 46;
            int sz = 86;
            // Subtle shadow under icon
            g.drawImage(ic, cx - sz/2, cy - sz/2, sz, sz, null);
            String lbl = grid[i][1];
            FontMetrics fm = g.getFontMetrics();
            g.setColor(new Color(0, 8, 24, 150));
            g.drawString(lbl, cx - fm.stringWidth(lbl)/2 + 1, cy + sz/2 + 23);
            g.setColor(new Color(246, 252, 255, 240));
            g.drawString(lbl, cx - fm.stringWidth(lbl)/2, cy + sz/2 + 22);
        }

        // 6. Water-drop page indicator dots
        g.setColor(new Color(245, 252, 255, 235));
        g.fillRoundRect(W/2 - 28, 992, 28, 8, 8, 8);
        g.setColor(new Color(220, 238, 255, 110));
        g.fillOval(W/2 + 10, 992, 8, 8);
        g.fillOval(W/2 + 26, 992, 8, 8);

        // 7. Transparent Floating Liquid Glass Dock
        RoundRectangle2D dock = new RoundRectangle2D.Double(24, 1022, W - 48, 112, 50, 50);
        g.setPaint(new GradientPaint(24, 1022, new Color(255, 255, 255, 62), W - 24, 1134, new Color(165, 230, 255, 36)));
        g.fill(dock);
        g.setStroke(new BasicStroke(2.2f));
        g.setPaint(new GradientPaint(24, 1022, new Color(255, 255, 255, 200), W - 24, 1134, new Color(130, 225, 255, 130)));
        g.draw(dock);

        String[] dockIcons = {"ic_glass_phone", "ic_glass_messages", "ic_glass_camera", "ic_glass_chrome"};
        for (int i = 0; i < 4; i++) {
            BufferedImage ic = ImageIO.read(new File(res, dockIcons[i] + ".png"));
            int cx = 24 + (int)((W - 48) * (i + 0.5) / 4.0);
            int sz = 78;
            g.drawImage(ic, cx - sz/2, 1078 - sz/2, sz, sz, null);
        }

        // Top right floating glass search + settings droplet pills
        for (int k = 0; k < 2; k++) {
            int bx = W - 24 - 44 - k * 54;
            Ellipse2D pill = new Ellipse2D.Double(bx, 38, 44, 44);
            g.setColor(new Color(255, 255, 255, 42));
            g.fill(pill);
            g.setStroke(new BasicStroke(1.8f));
            g.setColor(new Color(255, 255, 255, 155));
            g.draw(pill);
        }
        g.setStroke(new BasicStroke(2.2f));
        g.setColor(Color.WHITE);
        g.drawOval(W - 68 - 54 + 13, 51, 15, 15);
        g.drawLine(W - 68 - 54 + 26, 64, W - 68 - 54 + 32, 70);
        g.drawOval(W - 68 + 15, 53, 14, 14);

        g.dispose();
        ImageIO.write(canvas, "PNG", out);
        System.out.println("Mockup written: " + out.getAbsolutePath());
    }
}
