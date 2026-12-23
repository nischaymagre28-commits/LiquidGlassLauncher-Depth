import java.awt.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.*;

public class WallpaperPrep {
    static final int W = 1080, H = 1920;

    static void saveJpeg(BufferedImage img, File out, float quality) throws IOException {
        BufferedImage rgb = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = rgb.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
        ImageWriter writer = writers.next();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(rgb, null, null), param);
        }
        writer.dispose();
    }

    static BufferedImage scaleTo(BufferedImage src, int tw, int th) {
        BufferedImage dst = new BufferedImage(tw, th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        double sr = (double) src.getWidth() / src.getHeight();
        double tr = (double) tw / th;
        int sx = 0, sy = 0, sw = src.getWidth(), sh = src.getHeight();
        if (sr > tr) {
            sw = (int) Math.round(src.getHeight() * tr);
            sx = (src.getWidth() - sw) / 2;
        } else {
            sh = (int) Math.round(src.getWidth() / tr);
            sy = (src.getHeight() - sh) / 2;
        }
        g.drawImage(src, 0, 0, tw, th, sx, sy, sx + sw, sy + sh, null);
        g.dispose();
        return dst;
    }

    static float dist(int c1, int r2, int g2, int b2) {
        int r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        float dr = r1 - r2, dg = g1 - g2, db = b1 - b2;
        return (float) Math.sqrt(dr * dr + dg * dg + db * db);
    }

    /**
     * Generates a transparent-sky foreground cutout PNG for authentic Depth Clock occlusion!
     * Samples the smooth sky row profile along left/right margins and segments foreground subject
     * objects (peaks, glass sphere, crystal dunes, lotus petals, water crest) with feathered alpha.
     */
    static BufferedImage makeDepthCutout(BufferedImage img, float minStartFrac, float thresholdLow, float thresholdHigh, boolean sphereMode) {
        int w = 540, h = 960; // Half-res alpha layer is super crisp & tiny in APK
        BufferedImage small = scaleTo(img, w, h);
        BufferedImage fg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);

        // Estimate background sky color per row from outer edges (smooth gradient)
        float[] bgR = new float[h], bgG = new float[h], bgB = new float[h];
        for (int y = 0; y < h; y++) {
            float sr = 0, sg = 0, sb = 0; int cnt = 0;
            for (int x = 0; x < 24; x++) {
                int p1 = small.getRGB(x, y), p2 = small.getRGB(w - 1 - x, y);
                sr += ((p1 >>> 16) & 0xFF) + ((p2 >>> 16) & 0xFF);
                sg += ((p1 >>> 8) & 0xFF) + ((p2 >>> 8) & 0xFF);
                sb += (p1 & 0xFF) + (p2 & 0xFF);
                cnt += 2;
            }
            bgR[y] = sr / cnt; bgG[y] = sg / cnt; bgB[y] = sb / cnt;
        }

        // Lightly smooth background profile & build initial raw alpha map
        float[][] alphaMap = new float[w][h];
        int startY = (int) (h * minStartFrac);
        for (int y = startY; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = small.getRGB(x, y);
                float d = dist(p, (int) bgR[y], (int) bgG[y], (int) bgB[y]);
                float a;
                if (d <= thresholdLow) a = 0f;
                else if (d >= thresholdHigh) a = 1f;
                else a = (d - thresholdLow) / (thresholdHigh - thresholdLow);

                if (sphereMode) {
                    float dx = (x - w * 0.50f) / (w * 0.315f);
                    float dy = (y - h * 0.625f) / (w * 0.315f);
                    float rd = (float) Math.sqrt(dx * dx + dy * dy);
                    if (rd < 1.0f && y > h * 0.43f) {
                        float sphereAlpha = Math.min(1f, (1.0f - rd) * 14f) * 0.72f;
                        a = Math.max(a, sphereAlpha);
                    }
                    if (y > h * 0.66f) a = Math.max(a, Math.min(1f, (y - h * 0.66f) / 30f));
                }

                float topFade = Math.min(1f, (y - startY) / 36f);
                alphaMap[x][y] = a * topFade;
            }
        }

        // For non-sphere landscapes, solidify below the detected solid ridge to eliminate interior sky-match holes
        if (!sphereMode) {
            for (int x = 0; x < w; x++) {
                float run = 0f;
                for (int y = startY; y < h; y++) {
                    if (alphaMap[x][y] > 0.68f) {
                        run = Math.min(1f, run + 0.16f);
                    } else if (run > 0.5f && y > h * 0.68f) {
                        alphaMap[x][y] = Math.max(alphaMap[x][y], run);
                    }
                }
            }
        }

        for (int y = startY; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int p = small.getRGB(x, y);
                int ai = Math.max(0, Math.min(255, Math.round(alphaMap[x][y] * 255f)));
                if (ai > 0) {
                    fg.setRGB(x, y, (ai << 24) | (p & 0x00FFFFFF));
                }
            }
        }
        return fg;
    }

    public static void main(String[] args) throws Exception {
        File resDir = new File(args[0]);
        File artDir = new File(args[1]);
        resDir.mkdirs();

        String[][] items = {
            {"wall_liquid_ocean", "wall_liquid_ocean_1797997940346.jpg", "0.42", "22", "58", "true"},
            {"wall_aurora_peaks", "wall_aurora_peaks_1797997943222.jpg", "0.60", "28", "72", "false"},
            {"wall_sunset_crystal", "wall_sunset_crystal_1797997946127.jpg", "0.48", "24", "62", "false"},
            {"wall_emerald_drop", "wall_emerald_drop_1797997948059.jpg", "0.46", "20", "55", "false"},
            {"wall_prism_bloom", "wall_prism_bloom_1797997998051.jpg", "0.43", "22", "60", "false"}
        };

        for (String[] it : items) {
            String name = it[0];
            File src = new File(artDir, it[1]);
            BufferedImage raw = ImageIO.read(src);
            BufferedImage scaled = scaleTo(raw, W, H);
            saveJpeg(scaled, new File(resDir, name + ".jpg"), 0.87f);
            BufferedImage fg = makeDepthCutout(
                raw,
                Float.parseFloat(it[2]),
                Float.parseFloat(it[3]),
                Float.parseFloat(it[4]),
                Boolean.parseBoolean(it[5])
            );
            ImageIO.write(fg, "PNG", new File(resDir, name + "_fg.png"));
            System.out.println("Prepared " + name + " + depth cutout layer");
        }
    }
}
