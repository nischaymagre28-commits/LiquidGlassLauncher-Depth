import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;
import java.util.*;
import javax.imageio.*;

public class IconStudio {
    static final int S = 512; // 2x supersample
    static final int OUT = 256;
    static final double CX = S / 2.0, CY = S / 2.0;

    static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
    }

    static BufferedImage newCanvas() {
        return new BufferedImage(S, S, BufferedImage.TYPE_INT_ARGB);
    }

    static Color withAlpha(Color c, double a) {
        int ai = Math.max(0, Math.min(255, (int) Math.round(a * 255.0)));
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), ai);
    }

    static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color(
            (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
            (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
            (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t),
            (int) Math.round(a.getAlpha() + (b.getAlpha() - a.getAlpha()) * t)
        );
    }

    static Color brighten(Color c, double amt) {
        return mix(c, Color.WHITE, amt);
    }

    static Color darken(Color c, double amt) {
        return mix(c, new Color(10, 12, 22), amt);
    }

    /**
     * Renders a single translucent acrylic/liquid-glass piece matching the reference Photos flower:
     * - Soft translucent tinted interior with depth gradient
     * - Thick colored inner glass wall bevel (darker translucent edge rim)
     * - Crisp bright top-left specular bevel highlight
     * - Diagonal glossy curved reflection band clipped to the shape
     * - Sharp saturated outer glass contour line
     */
    static BufferedImage makeGlassPiece(Shape shape, Color topCol, Color botCol, double bodyAlpha) {
        BufferedImage img = newCanvas();
        Graphics2D g = img.createGraphics();
        quality(g);
        Rectangle2D b = shape.getBounds2D();
        if (b.isEmpty()) { g.dispose(); return img; }

        // 1. Subtle 3D thickness edge offset down-right
        {
            Graphics2D gt = (Graphics2D) g.create();
            gt.translate(4.5, 5.5);
            gt.setColor(withAlpha(darken(botCol, 0.35), bodyAlpha * 0.42));
            gt.fill(shape);
            gt.dispose();
        }

        // 2. Clipped glass body
        {
            Graphics2D gc = (Graphics2D) g.create();
            gc.setClip(shape);

            // Main translucent gradient
            GradientPaint body = new GradientPaint(
                (float) b.getMinX(), (float) b.getMinY(), withAlpha(brighten(topCol, 0.14), bodyAlpha * 0.90),
                (float) b.getMaxX(), (float) b.getMaxY(), withAlpha(botCol, Math.min(0.92, bodyAlpha * 1.05))
            );
            gc.setPaint(body);
            gc.fill(shape);

            // Soft inner luminous radial glow (glass light transmission)
            float rad = (float) Math.max(b.getWidth(), b.getHeight()) * 0.72f;
            RadialGradientPaint innerGlow = new RadialGradientPaint(
                new Point2D.Double(b.getCenterX() - b.getWidth() * 0.16, b.getCenterY() - b.getHeight() * 0.18),
                Math.max(10f, rad),
                new float[]{0f, 0.55f, 1f},
                new Color[]{
                    withAlpha(brighten(topCol, 0.55), 0.34),
                    withAlpha(topCol, 0.05),
                    withAlpha(darken(botCol, 0.25), 0.22)
                }
            );
            gc.setPaint(innerGlow);
            gc.fill(shape);

            // Thick inner glass wall bevel (dark saturated)
            gc.setStroke(new BasicStroke(18f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            gc.setColor(withAlpha(darken(botCol, 0.22), 0.30));
            gc.draw(shape);

            gc.setStroke(new BasicStroke(8.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            gc.setColor(withAlpha(darken(topCol, 0.12), 0.42));
            gc.draw(shape);

            // Bottom-right caustic internal glow
            {
                Graphics2D gb = (Graphics2D) gc.create();
                gb.translate(-5.5, -5.5);
                gb.setStroke(new BasicStroke(6.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                gb.setColor(withAlpha(brighten(botCol, 0.45), 0.42));
                gb.draw(shape);
                gb.dispose();
            }

            // Top-left crisp inner white bevel highlight
            {
                Graphics2D gh = (Graphics2D) gc.create();
                gh.translate(4.5, 4.5);
                gh.setStroke(new BasicStroke(5.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                gh.setColor(withAlpha(brighten(topCol, 0.88), 0.72));
                gh.draw(shape);
                gh.dispose();
            }

            // Diagonal glossy acrylic specular sheen band
            gc.rotate(Math.toRadians(-24), b.getCenterX(), b.getCenterY());
            double bandY = b.getCenterY() - b.getHeight() * 0.40;
            double bandH = Math.max(18, b.getHeight() * 0.34);
            GradientPaint sheen = new GradientPaint(
                0f, (float) bandY, new Color(255, 255, 255, 108),
                0f, (float) (bandY + bandH), new Color(255, 255, 255, 12)
            );
            gc.setPaint(sheen);
            gc.fill(new RoundRectangle2D.Double(b.getMinX() - 90, bandY, b.getWidth() + 180, bandH, bandH, bandH));
            // Secondary fine caustic streak
            gc.setColor(new Color(255, 255, 255, 46));
            gc.fill(new RoundRectangle2D.Double(b.getMinX() - 90, b.getCenterY() + b.getHeight() * 0.16, b.getWidth() + 180, Math.max(7, bandH * 0.24), 10, 10));
            gc.dispose();
        }

        // 3. Sharp crisp colored outer rim edge
        GradientPaint edge = new GradientPaint(
            (float) b.getMinX(), (float) b.getMinY(), withAlpha(brighten(topCol, 0.58), 0.94),
            (float) b.getMaxX(), (float) b.getMaxY(), withAlpha(darken(botCol, 0.08), 0.90)
        );
        g.setPaint(edge);
        g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);

        // Micro specular outer edge kiss on upper-left
        {
            Graphics2D gm = (Graphics2D) g.create();
            gm.setClip(new Rectangle2D.Double(b.getMinX() - 4, b.getMinY() - 4, b.getWidth() * 0.72 + 4, b.getHeight() * 0.58 + 4));
            gm.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            gm.setColor(new Color(255, 255, 255, 150));
            gm.draw(shape);
            gm.dispose();
        }

        g.dispose();
        return img;
    }

    /** Composites a glass piece with realistic rich multiplicative overlap darkening where glass layers intersect! */
    static void layerGlass(BufferedImage dst, Shape shape, Color topCol, Color botCol, double bodyAlpha) {
        BufferedImage piece = makeGlassPiece(shape, topCol, botCol, bodyAlpha);
        int w = dst.getWidth(), h = dst.getHeight();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int sp = piece.getRGB(x, y);
                int sa = (sp >>> 24) & 0xFF;
                if (sa == 0) continue;
                int dp = dst.getRGB(x, y);
                int da = (dp >>> 24) & 0xFF;
                float sA = sa / 255f;
                int sr = (sp >>> 16) & 0xFF, sg = (sp >>> 8) & 0xFF, sb = sp & 0xFF;
                if (da == 0) {
                    dst.setRGB(x, y, sp);
                    continue;
                }
                float dA = da / 255f;
                int dr = (dp >>> 16) & 0xFF, dg = (dp >>> 8) & 0xFF, db = dp & 0xFF;
                // Blend between normal alpha-over and rich colored glass multiply in overlapping zone
                float ov = dA * sA;
                float mulR = (dr * sr) / 255f;
                float mulG = (dg * sg) / 255f;
                float mulB = (db * sb) / 255f;
                // Keep highlights bright!
                float lum = (0.299f * sr + 0.587f * sg + 0.114f * sb) / 255f;
                float mulWeight = (lum > 0.80f) ? 0.10f : 0.44f;
                float br = mulR * mulWeight + sr * (1f - mulWeight);
                float bg = mulG * mulWeight + sg * (1f - mulWeight);
                float bb = mulB * mulWeight + sb * (1f - mulWeight);
                float outA = sA + dA * (1f - sA);
                float outR = (br * sA + dr * dA * (1f - sA)) / outA;
                float outG = (bg * sA + dg * dA * (1f - sA)) / outA;
                float outB = (bb * sA + db * dA * (1f - sA)) / outA;
                // Restore crisp rim specular from piece if very bright
                if (lum > 0.86f && sA > 0.45f) {
                    outR = outR * 0.45f + sr * 0.55f;
                    outG = outG * 0.45f + sg * 0.55f;
                    outB = outB * 0.45f + sb * 0.55f;
                }
                int r = Math.min(255, Math.max(0, Math.round(outR)));
                int g = Math.min(255, Math.max(0, Math.round(outG)));
                int b = Math.min(255, Math.max(0, Math.round(outB)));
                int a = Math.min(255, Math.max(0, Math.round(outA * 255f)));
                // subtle overlap boost
                if (ov > 0.15f && lum < 0.75f) a = Math.min(255, (int)(a * 1.04f));
                dst.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
    }

    static Shape rotShape(Shape s, double deg, double cx, double cy) {
        return AffineTransform.getRotateInstance(Math.toRadians(deg), cx, cy).createTransformedShape(s);
    }

    static Shape capsule(double x, double y, double w, double h) {
        double r = Math.min(w, h);
        return new RoundRectangle2D.Double(x, y, w, h, r, r);
    }

    static BufferedImage downsample(BufferedImage src, int size) {
        BufferedImage cur = src;
        if (src.getWidth() > size * 2) {
            BufferedImage mid = new BufferedImage(size * 2, size * 2, BufferedImage.TYPE_INT_ARGB);
            Graphics2D gm = mid.createGraphics();
            quality(gm);
            gm.drawImage(cur, 0, 0, size * 2, size * 2, null);
            gm.dispose();
            cur = mid;
        }
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        quality(g);
        g.drawImage(cur, 0, 0, size, size, null);
        g.dispose();
        return out;
    }

    static void save(BufferedImage img512, File outFile) throws IOException {
        BufferedImage img = downsample(img512, OUT);
        ImageIO.write(img, "PNG", outFile);
    }

    // ---- ICON RECIPES (All borderless, floating overlapping translucent glass!) ----

    static BufferedImage icWhatsApp() {
        BufferedImage c = newCanvas();
        // Speech bubble base - emerald + lime overlap
        Path2D tail = new Path2D.Double();
        tail.moveTo(106, 354); tail.lineTo(66, 444); tail.lineTo(176, 412); tail.closePath();
        layerGlass(c, tail, new Color(34, 214, 118), new Color(10, 152, 92), 0.78);
        layerGlass(c, new Ellipse2D.Double(70, 56, 376, 376), new Color(84, 242, 134), new Color(16, 178, 96), 0.70);
        // Inner offset lime glass petal ring
        layerGlass(c, new Ellipse2D.Double(104, 88, 308, 308), new Color(160, 250, 112), new Color(28, 198, 128), 0.50);
        // Translucent frosted white-mint handset glyph
        Path2D phone = makeHandsetShape(148, 146, 216, 216);
        layerGlass(c, phone, new Color(242, 255, 246), new Color(188, 255, 216), 0.88);
        return c;
    }

    static Path2D makeHandsetShape(double x, double y, double w, double h) {
        Path2D p = new Path2D.Double();
        double u = w / 100.0;
        p.moveTo(x + 28*u, y + 10*u);
        p.curveTo(x + 34*u, y + 10*u, x + 40*u, y + 20*u, x + 42*u, y + 28*u);
        p.curveTo(x + 43*u, y + 34*u, x + 35*u, y + 39*u, x + 36*u, y + 44*u);
        p.curveTo(x + 38*u, y + 52*u, x + 48*u, y + 62*u, x + 56*u, y + 64*u);
        p.curveTo(x + 61*u, y + 65*u, x + 66*u, y + 57*u, x + 72*u, y + 58*u);
        p.curveTo(x + 80*u, y + 60*u, x + 90*u, y + 66*u, x + 90*u, y + 72*u);
        p.curveTo(x + 90*u, y + 84*u, x + 76*u, y + 92*u, x + 64*u, y + 90*u);
        p.curveTo(x + 42*u, y + 86*u, x + 14*u, y + 58*u, x + 10*u, y + 36*u);
        p.curveTo(x + 8*u, y + 24*u, x + 16*u, y + 10*u, x + 28*u, y + 10*u);
        p.closePath();
        return p;
    }

    static BufferedImage icPhone() {
        BufferedImage c = newCanvas();
        // Clean delicate overlapping aqua/lime glass halo behind crisp emerald/white handset
        layerGlass(c, rotShape(capsule(140, 118, 224, 300), -38, CX, CY), new Color(36, 224, 198), new Color(18, 168, 118), 0.50);
        layerGlass(c, makeHandsetShape(88, 86, 336, 336), new Color(118, 255, 168), new Color(14, 192, 112), 0.90);
        layerGlass(c, makeHandsetShape(128, 126, 256, 256), new Color(242, 255, 246), new Color(168, 255, 206), 0.52);
        return c;
    }

    static BufferedImage icMessages() {
        BufferedImage c = newCanvas();
        // Rear overlapping azure-cyan bubble
        Path2D b1 = new Path2D.Double();
        Area a1 = new Area(new RoundRectangle2D.Double(128, 72, 312, 236, 128, 128));
        Path2D t1 = new Path2D.Double(); t1.moveTo(352, 270); t1.lineTo(426, 326); t1.lineTo(398, 232); t1.closePath();
        a1.add(new Area(t1));
        layerGlass(c, a1, new Color(124, 162, 255), new Color(46, 112, 248), 0.68);
        // Front overlapping aqua-emerald bubble
        Area a2 = new Area(new RoundRectangle2D.Double(62, 164, 318, 242, 130, 130));
        Path2D t2 = new Path2D.Double(); t2.moveTo(148, 376); t2.lineTo(74, 444); t2.lineTo(192, 396); t2.closePath();
        a2.add(new Area(t2));
        layerGlass(c, a2, new Color(72, 242, 212), new Color(18, 168, 240), 0.76);
        // Three crystal dots
        for (int i = 0; i < 3; i++) {
            layerGlass(c, new Ellipse2D.Double(132 + i * 68, 264, 42, 42), new Color(255, 255, 255), new Color(200, 244, 255), 0.86);
        }
        return c;
    }

    static BufferedImage icFacebook() {
        BufferedImage c = newCanvas();
        // Layered translucent blue ribbons forming glowing 'f' prism
        layerGlass(c, rotShape(new Ellipse2D.Double(86, 112, 280, 320), -18, CX, CY), new Color(76, 206, 255), new Color(28, 108, 252), 0.62);
        layerGlass(c, rotShape(new Ellipse2D.Double(148, 72, 270, 310), 16, CX, CY), new Color(98, 140, 255), new Color(48, 68, 232), 0.64);
        // Crisp sculpted glass 'f'
        Path2D f = new Path2D.Double();
        f.moveTo(286, 442);
        f.lineTo(286, 286);
        f.lineTo(354, 286);
        f.lineTo(366, 224);
        f.lineTo(286, 224);
        f.lineTo(286, 178);
        f.curveTo(286, 148, 302, 134, 336, 134);
        f.lineTo(372, 134);
        f.lineTo(372, 74);
        f.curveTo(356, 70, 330, 68, 302, 68);
        f.curveTo(234, 68, 206, 108, 206, 172);
        f.lineTo(206, 224);
        f.lineTo(148, 224);
        f.lineTo(148, 286);
        f.lineTo(206, 286);
        f.lineTo(206, 442);
        f.closePath();
        layerGlass(c, f, new Color(240, 248, 255), new Color(172, 214, 255), 0.90);
        return c;
    }

    static BufferedImage icInstagram() {
        BufferedImage c = newCanvas();
        // Overlapping translucent warm/magenta/violet rounded frame ribbons
        layerGlass(c, rotShape(new RoundRectangle2D.Double(72, 78, 326, 326, 110, 110), -10, CX, CY),
            new Color(255, 92, 184), new Color(142, 62, 250), 0.66);
        layerGlass(c, rotShape(new RoundRectangle2D.Double(106, 102, 332, 332, 110, 110), 10, CX, CY),
            new Color(255, 214, 72), new Color(255, 76, 116), 0.64);
        // Inner hollow lens ring
        Area ring = new Area(new Ellipse2D.Double(154, 154, 204, 204));
        ring.subtract(new Area(new Ellipse2D.Double(196, 196, 120, 120)));
        layerGlass(c, ring, new Color(255, 246, 252), new Color(255, 188, 232), 0.88);
        // Flash jewel dot
        layerGlass(c, new Ellipse2D.Double(336, 128, 48, 48), new Color(255, 255, 235), new Color(255, 208, 120), 0.90);
        return c;
    }

    static BufferedImage icYouTube() {
        BufferedImage c = newCanvas();
        // Layered translucent coral/amber/ruby overlapping pill shapes
        layerGlass(c, rotShape(new RoundRectangle2D.Double(52, 128, 376, 240, 108, 108), -7, CX, CY),
            new Color(255, 152, 64), new Color(238, 34, 72), 0.66);
        layerGlass(c, rotShape(new RoundRectangle2D.Double(80, 148, 384, 236, 108, 108), 5, CX, CY),
            new Color(255, 78, 96), new Color(214, 18, 46), 0.72);
        // Crystal play triangle
        Path2D play = new Path2D.Double();
        play.moveTo(212, 188); play.lineTo(212, 336); play.lineTo(344, 262); play.closePath();
        layerGlass(c, new BasicStroke(24, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(play),
            new Color(255, 255, 255), new Color(255, 210, 218), 0.82);
        layerGlass(c, play, new Color(255, 255, 255), new Color(255, 224, 230), 0.92);
        return c;
    }

    static BufferedImage icCamera() {
        BufferedImage c = newCanvas();
        // 6 overlapping translucent iridescent iris aperture petals
        Color[][] cols = {
            {new Color(72, 226, 255), new Color(36, 134, 250)},
            {new Color(148, 118, 255), new Color(98, 52, 238)},
            {new Color(255, 98, 198), new Color(212, 46, 142)},
            {new Color(255, 152, 72), new Color(238, 72, 86)},
            {new Color(248, 228, 72), new Color(92, 220, 118)},
            {new Color(52, 234, 178), new Color(22, 168, 224)}
        };
        for (int i = 0; i < 6; i++) {
            double ang = i * 60.0;
            Shape petal = rotShape(capsule(178, 54, 156, 240), ang, CX, CY);
            layerGlass(c, petal, cols[i][0], cols[i][1], 0.64);
        }
        // Central deep sapphire crystal lens orb
        layerGlass(c, new Ellipse2D.Double(164, 164, 184, 184), new Color(118, 228, 255), new Color(32, 68, 218), 0.86);
        layerGlass(c, new Ellipse2D.Double(204, 204, 104, 104), new Color(242, 252, 255), new Color(98, 168, 255), 0.68);
        return c;
    }

    static BufferedImage icChrome() {
        BufferedImage c = newCanvas();
        // 4 overlapping glossy translucent capsules wrapped around center crystal orb
        layerGlass(c, rotShape(capsule(84, 62, 340, 176), 0, CX, CY), new Color(255, 104, 88), new Color(238, 46, 62), 0.72);
        layerGlass(c, rotShape(capsule(276, 108, 176, 336), 24, CX, CY), new Color(255, 224, 68), new Color(255, 170, 24), 0.72);
        layerGlass(c, rotShape(capsule(64, 178, 192, 286), -36, CX, CY), new Color(112, 238, 108), new Color(28, 194, 98), 0.72);
        // White crystal halo + sapphire core
        layerGlass(c, new Ellipse2D.Double(154, 154, 204, 204), new Color(255, 255, 255), new Color(210, 234, 255), 0.88);
        layerGlass(c, new Ellipse2D.Double(182, 182, 148, 148), new Color(82, 198, 255), new Color(26, 106, 252), 0.90);
        return c;
    }

    static BufferedImage icMusic() {
        BufferedImage c = newCanvas();
        // Floating translucent twin-beam musical note in rose, magenta, violet, coral
        Shape leftStem = new RoundRectangle2D.Double(154, 134, 48, 248, 26, 26);
        Shape rightStem = new RoundRectangle2D.Double(342, 92, 48, 248, 26, 26);
        Path2D beam = new Path2D.Double();
        beam.moveTo(154, 122); beam.lineTo(390, 74); beam.lineTo(390, 150); beam.lineTo(154, 198); beam.closePath();
        layerGlass(c, leftStem, new Color(255, 92, 168), new Color(186, 46, 232), 0.72);
        layerGlass(c, rightStem, new Color(112, 168, 255), new Color(132, 58, 250), 0.72);
        layerGlass(c, beam, new Color(255, 134, 118), new Color(255, 62, 154), 0.76);
        layerGlass(c, rotShape(new Ellipse2D.Double(72, 316, 132, 100), -20, 138, 366), new Color(255, 98, 136), new Color(238, 36, 112), 0.82);
        layerGlass(c, rotShape(new Ellipse2D.Double(260, 274, 132, 100), -20, 326, 324), new Color(156, 114, 255), new Color(76, 82, 246), 0.82);
        return c;
    }

    static BufferedImage icSettings() {
        BufferedImage c = newCanvas();
        // Overlapping pastel-prismatic silver/aqua/lavender glass gear petals
        Color[][] cols = {
            {new Color(224, 238, 255), new Color(128, 168, 224)},
            {new Color(188, 244, 255), new Color(92, 178, 226)},
            {new Color(214, 196, 255), new Color(126, 122, 228)},
            {new Color(232, 236, 248), new Color(136, 152, 192)},
        };
        for (int i = 0; i < 4; i++) {
            Shape s = rotShape(new RoundRectangle2D.Double(186, 56, 140, 400, 68, 68), i * 45.0, CX, CY);
            layerGlass(c, s, cols[i][0], cols[i][1], 0.62);
        }
        Area ring = new Area(new Ellipse2D.Double(128, 128, 256, 256));
        ring.subtract(new Area(new Ellipse2D.Double(196, 196, 120, 120)));
        layerGlass(c, ring, new Color(246, 250, 255), new Color(160, 192, 236), 0.84);
        return c;
    }

    static BufferedImage icClock() {
        BufferedImage c = newCanvas();
        // Overlapping sky + amber + rose translucent rings
        layerGlass(c, rotShape(new Ellipse2D.Double(62, 76, 372, 372), 0, CX, CY), new Color(98, 206, 255), new Color(48, 92, 244), 0.56);
        layerGlass(c, rotShape(new Ellipse2D.Double(86, 62, 360, 360), 0, CX, CY), new Color(255, 226, 118), new Color(255, 118, 86), 0.42);
        layerGlass(c, new Ellipse2D.Double(102, 102, 308, 308), new Color(242, 248, 255), new Color(186, 218, 255), 0.64);
        // Hands
        layerGlass(c, rotShape(capsule(240, 126, 32, 148), 0, CX, CY), new Color(255, 255, 255), new Color(182, 216, 255), 0.90);
        layerGlass(c, rotShape(capsule(240, 168, 30, 110), 118, CX, CY), new Color(255, 144, 92), new Color(242, 62, 72), 0.92);
        layerGlass(c, new Ellipse2D.Double(232, 232, 48, 48), new Color(255, 255, 255), new Color(255, 178, 116), 0.95);
        return c;
    }

    static BufferedImage icMaps() {
        BufferedImage c = newCanvas();
        // Classic overlapping multicolor glass map pin
        Path2D pin = new Path2D.Double();
        pin.moveTo(CX, 456);
        pin.curveTo(CX - 34, 390, 96, 294, 96, 206);
        pin.curveTo(96, 114, 168, 52, CX, 52);
        pin.curveTo(344, 52, 416, 114, 416, 206);
        pin.curveTo(416, 294, CX + 34, 390, CX, 456);
        pin.closePath();
        // Split overlapping glass ribbon feel
        layerGlass(c, pin, new Color(64, 224, 148), new Color(28, 168, 238), 0.64);
        layerGlass(c, rotShape(capsule(100, 62, 260, 190), -22, CX, 160), new Color(255, 96, 86), new Color(255, 182, 54), 0.72);
        // Pin hole crystal jewel
        layerGlass(c, new Ellipse2D.Double(182, 134, 148, 148), new Color(255, 255, 255), new Color(210, 238, 255), 0.88);
        return c;
    }

    static BufferedImage icPlayStore() {
        BufferedImage c = newCanvas();
        Path2D left = new Path2D.Double(); left.moveTo(108, 68); left.lineTo(298, 256); left.lineTo(108, 444); left.closePath();
        Path2D top = new Path2D.Double(); top.moveTo(116, 62); top.lineTo(364, 204); top.lineTo(286, 266); top.closePath();
        Path2D bot = new Path2D.Double(); bot.moveTo(116, 450); bot.lineTo(364, 308); bot.lineTo(286, 246); bot.closePath();
        Path2D tip = new Path2D.Double(); tip.moveTo(276, 256); tip.lineTo(360, 198); tip.lineTo(434, 256); tip.lineTo(360, 314); tip.closePath();
        layerGlass(c, top, new Color(82, 242, 142), new Color(26, 196, 118), 0.76);
        layerGlass(c, bot, new Color(255, 96, 118), new Color(228, 36, 88), 0.76);
        layerGlass(c, left, new Color(72, 212, 255), new Color(36, 118, 248), 0.78);
        layerGlass(c, tip, new Color(255, 224, 68), new Color(255, 138, 34), 0.84);
        return c;
    }

    static BufferedImage icFiles() {
        BufferedImage c = newCanvas();
        // Back glass folder plate
        Path2D back = new Path2D.Double();
        back.moveTo(64, 152); back.curveTo(64, 108, 92, 92, 134, 92);
        back.lineTo(206, 92); back.curveTo(232, 92, 246, 128, 276, 128);
        back.lineTo(396, 128); back.curveTo(432, 128, 450, 154, 450, 192);
        back.lineTo(450, 364); back.curveTo(450, 408, 424, 430, 384, 430);
        back.lineTo(126, 430); back.curveTo(88, 430, 64, 404, 64, 362); back.closePath();
        layerGlass(c, back, new Color(92, 168, 255), new Color(46, 82, 236), 0.68);
        // Middle translucent cream-aqua sheet poking out
        layerGlass(c, rotShape(new RoundRectangle2D.Double(104, 156, 304, 196, 36, 36), -3, CX, CY),
            new Color(235, 252, 255), new Color(152, 228, 255), 0.74);
        // Front glass flap
        layerGlass(c, new RoundRectangle2D.Double(58, 206, 396, 226, 58, 58),
            new Color(72, 226, 255), new Color(36, 138, 250), 0.74);
        return c;
    }

    static BufferedImage icCalculator() {
        BufferedImage c = newCanvas();
        Color[][] cols = {
            {new Color(98, 206, 255), new Color(48, 108, 248)},
            {new Color(255, 196, 72), new Color(255, 112, 42)},
            {new Color(148, 122, 255), new Color(96, 56, 238)},
            {new Color(72, 238, 184), new Color(24, 174, 146)},
        };
        int[][] pos = {{76, 76}, {252, 76}, {76, 252}, {252, 252}};
        for (int i = 0; i < 4; i++) {
            layerGlass(c, new RoundRectangle2D.Double(pos[i][0], pos[i][1], 186, 186, 62, 62), cols[i][0], cols[i][1], 0.74);
        }
        // Crisp glass glyphs (+, -, ×, =)
        layerGlass(c, capsule(154, 114, 30, 110), Color.WHITE, new Color(220, 240, 255), 0.90);
        layerGlass(c, capsule(114, 154, 110, 30), Color.WHITE, new Color(220, 240, 255), 0.90);
        layerGlass(c, capsule(290, 154, 110, 30), Color.WHITE, new Color(255, 235, 205), 0.90);
        layerGlass(c, rotShape(capsule(154, 290, 30, 110), 45, 169, 345), Color.WHITE, new Color(230, 222, 255), 0.90);
        layerGlass(c, rotShape(capsule(154, 290, 30, 110), -45, 169, 345), Color.WHITE, new Color(230, 222, 255), 0.90);
        layerGlass(c, capsule(290, 314, 110, 26), Color.WHITE, new Color(210, 255, 240), 0.90);
        layerGlass(c, capsule(290, 356, 110, 26), Color.WHITE, new Color(210, 255, 240), 0.90);
        return c;
    }

    static BufferedImage icCalendar() {
        BufferedImage c = newCanvas();
        layerGlass(c, new RoundRectangle2D.Double(72, 108, 368, 336, 78, 78),
            new Color(252, 248, 255), new Color(212, 224, 255), 0.72);
        layerGlass(c, new RoundRectangle2D.Double(72, 92, 368, 126, 72, 72),
            new Color(255, 102, 118), new Color(232, 42, 72), 0.80);
        // Rings
        layerGlass(c, capsule(150, 52, 42, 94), new Color(255, 255, 255), new Color(200, 222, 255), 0.90);
        layerGlass(c, capsule(320, 52, 42, 94), new Color(255, 255, 255), new Color(200, 222, 255), 0.90);
        // Date dots grid
        for (int r = 0; r < 2; r++) {
            for (int col = 0; col < 3; col++) {
                Color tc = (r == 0 && col == 1) ? new Color(255, 96, 118) : new Color(102, 134, 248);
                Color bc = (r == 0 && col == 1) ? new Color(224, 42, 72) : new Color(62, 86, 212);
                layerGlass(c, new RoundRectangle2D.Double(128 + col * 92, 258 + r * 78, 64, 52, 22, 22), tc, bc, 0.72);
            }
        }
        return c;
    }

    static BufferedImage icContacts() {
        BufferedImage c = newCanvas();
        layerGlass(c, new Ellipse2D.Double(68, 68, 376, 376), new Color(156, 118, 255), new Color(62, 178, 248), 0.56);
        layerGlass(c, new Ellipse2D.Double(166, 106, 180, 180), new Color(255, 178, 232), new Color(162, 88, 250), 0.80);
        layerGlass(c, new Arc2D.Double(112, 286, 288, 228, 0, 180, Arc2D.CHORD),
            new Color(122, 244, 222), new Color(54, 134, 252), 0.80);
        return c;
    }

    static BufferedImage icMail() {
        BufferedImage c = newCanvas();
        // Overlapping colorful translucent envelope ribbons
        layerGlass(c, new RoundRectangle2D.Double(58, 122, 396, 274, 68, 68),
            new Color(98, 198, 255), new Color(46, 102, 248), 0.68);
        Path2D flap = new Path2D.Double();
        flap.moveTo(64, 168); flap.lineTo(CX, 306); flap.lineTo(448, 168);
        flap.lineTo(426, 124); flap.lineTo(86, 124); flap.closePath();
        layerGlass(c, flap, new Color(255, 108, 92), new Color(238, 42, 72), 0.76);
        Path2D rightRibbon = new Path2D.Double();
        rightRibbon.moveTo(256, 286); rightRibbon.lineTo(446, 152); rightRibbon.lineTo(446, 344);
        rightRibbon.curveTo(446, 384, 418, 398, 378, 398); rightRibbon.lineTo(256, 398); rightRibbon.closePath();
        layerGlass(c, rightRibbon, new Color(72, 236, 148), new Color(255, 206, 54), 0.56);
        return c;
    }

    static BufferedImage icGames() {
        BufferedImage c = newCanvas();
        // Overlapping violet/cyan/magenta crystal controller wings
        layerGlass(c, rotShape(capsule(66, 160, 196, 290), 22, 160, 300), new Color(255, 96, 202), new Color(138, 48, 248), 0.72);
        layerGlass(c, rotShape(capsule(250, 160, 196, 290), -22, 352, 300), new Color(72, 224, 255), new Color(48, 96, 248), 0.72);
        layerGlass(c, new RoundRectangle2D.Double(86, 148, 340, 174, 88, 88), new Color(172, 134, 255), new Color(78, 122, 250), 0.74);
        // D-pad
        layerGlass(c, capsule(152, 192, 28, 86), Color.WHITE, new Color(224, 234, 255), 0.90);
        layerGlass(c, capsule(123, 221, 86, 28), Color.WHITE, new Color(224, 234, 255), 0.90);
        // Action buttons
        layerGlass(c, new Ellipse2D.Double(326, 190, 36, 36), new Color(118, 255, 168), new Color(24, 212, 124), 0.92);
        layerGlass(c, new Ellipse2D.Double(362, 222, 36, 36), new Color(255, 118, 148), new Color(242, 46, 92), 0.92);
        layerGlass(c, new Ellipse2D.Double(326, 252, 36, 36), new Color(112, 224, 255), new Color(36, 142, 255), 0.92);
        layerGlass(c, new Ellipse2D.Double(290, 222, 36, 36), new Color(255, 236, 102), new Color(255, 162, 24), 0.92);
        return c;
    }

    static BufferedImage icWeather() {
        BufferedImage c = newCanvas();
        // Translucent amber-gold glass sun
        layerGlass(c, new Ellipse2D.Double(206, 76, 238, 238), new Color(255, 238, 88), new Color(255, 134, 28), 0.80);
        // Overlapping frosted aqua-pearl cloud lobes
        Area cloud = new Area(new Ellipse2D.Double(62, 234, 178, 178));
        cloud.add(new Area(new Ellipse2D.Double(154, 172, 214, 214)));
        cloud.add(new Area(new Ellipse2D.Double(278, 242, 168, 168)));
        cloud.add(new Area(new RoundRectangle2D.Double(116, 284, 276, 128, 64, 64)));
        layerGlass(c, cloud, new Color(235, 248, 255), new Color(138, 206, 255), 0.78);
        return c;
    }

    static BufferedImage icNotes() {
        BufferedImage c = newCanvas();
        layerGlass(c, rotShape(new RoundRectangle2D.Double(94, 72, 326, 372, 70, 70), -6, CX, CY),
            new Color(255, 208, 72), new Color(255, 134, 48), 0.66);
        layerGlass(c, rotShape(new RoundRectangle2D.Double(98, 78, 324, 368, 70, 70), 3, CX, CY),
            new Color(255, 246, 186), new Color(255, 204, 88), 0.78);
        // Luminous lines
        for (int i = 0; i < 4; i++) {
            double w = (i == 3) ? 148 : 216;
            layerGlass(c, capsule(152, 152 + i * 62, w, 24), new Color(255, 255, 255), new Color(255, 176, 82), 0.85);
        }
        return c;
    }

    static BufferedImage icTelegram() {
        BufferedImage c = newCanvas();
        layerGlass(c, new Ellipse2D.Double(62, 62, 388, 388), new Color(86, 214, 255), new Color(26, 134, 248), 0.66);
        Path2D plane = new Path2D.Double();
        plane.moveTo(124, 254); plane.lineTo(384, 146); plane.lineTo(328, 384);
        plane.lineTo(246, 318); plane.lineTo(208, 358); plane.lineTo(204, 286); plane.closePath();
        layerGlass(c, plane, new Color(255, 255, 255), new Color(196, 236, 255), 0.90);
        return c;
    }

    static BufferedImage icSpotify() {
        BufferedImage c = newCanvas();
        layerGlass(c, new Ellipse2D.Double(64, 64, 384, 384), new Color(82, 248, 134), new Color(18, 184, 92), 0.76);
        // 3 curved sound waves
        for (int i = 0; i < 3; i++) {
            double d = 230 - i * 48;
            double x = CX - d * 0.56;
            double y = 166 + i * 54;
            Path2D wave = new Path2D.Double();
            wave.moveTo(x, y + 26);
            wave.quadTo(CX + 8, y - 24, x + d * 1.12, y + 36);
            layerGlass(c, new BasicStroke(30 - i * 4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(wave),
                new Color(255, 255, 255), new Color(212, 255, 224), 0.90);
        }
        return c;
    }

    static BufferedImage icSnapchat() {
        BufferedImage c = newCanvas();
        layerGlass(c, new RoundRectangle2D.Double(78, 78, 356, 356, 118, 118),
            new Color(255, 252, 86), new Color(255, 198, 28), 0.74);
        Path2D ghost = new Path2D.Double();
        ghost.moveTo(CX, 128);
        ghost.curveTo(318, 128, 336, 178, 332, 242);
        ghost.curveTo(352, 242, 366, 258, 344, 272);
        ghost.curveTo(350, 314, 392, 342, 388, 362);
        ghost.curveTo(352, 376, 326, 366, 302, 386);
        ghost.curveTo(278, 398, 234, 398, 210, 386);
        ghost.curveTo(186, 366, 160, 376, 124, 362);
        ghost.curveTo(120, 342, 162, 314, 168, 272);
        ghost.curveTo(146, 258, 160, 242, 180, 242);
        ghost.curveTo(176, 178, 194, 128, CX, 128);
        ghost.closePath();
        layerGlass(c, ghost, new Color(255, 255, 255), new Color(255, 244, 200), 0.92);
        return c;
    }

    static BufferedImage icNetflix() {
        BufferedImage c = newCanvas();
        layerGlass(c, new RoundRectangle2D.Double(128, 66, 78, 380, 32, 32), new Color(255, 68, 86), new Color(186, 14, 38), 0.80);
        layerGlass(c, new RoundRectangle2D.Double(306, 66, 78, 380, 32, 32), new Color(255, 68, 86), new Color(186, 14, 38), 0.80);
        Path2D diag = new Path2D.Double();
        diag.moveTo(128, 66); diag.lineTo(206, 66); diag.lineTo(384, 446); diag.lineTo(306, 446); diag.closePath();
        layerGlass(c, diag, new Color(255, 112, 92), new Color(228, 22, 48), 0.86);
        return c;
    }

    static BufferedImage icLauncherSettings() {
        BufferedImage c = newCanvas();
        // Rainbow prismatic glass diamond sliders!
        Color[][] cols = {
            {new Color(255, 92, 188), new Color(168, 56, 248)},
            {new Color(72, 228, 255), new Color(36, 118, 250)},
            {new Color(102, 248, 152), new Color(28, 186, 142)},
            {new Color(255, 212, 68), new Color(255, 96, 86)},
        };
        for (int i = 0; i < 4; i++) {
            double ang = i * 90 + 45;
            layerGlass(c, rotShape(capsule(168, 54, 176, 250), ang, CX, CY), cols[i][0], cols[i][1], 0.62);
        }
        layerGlass(c, new Ellipse2D.Double(182, 182, 148, 148), new Color(255, 255, 255), new Color(188, 224, 255), 0.88);
        return c;
    }

    static BufferedImage icBrowser() {
        BufferedImage c = newCanvas();
        layerGlass(c, new Ellipse2D.Double(66, 66, 380, 380), new Color(82, 214, 255), new Color(46, 88, 246), 0.68);
        Area eq = new Area(new Ellipse2D.Double(66, 198, 380, 116));
        eq.subtract(new Area(new Ellipse2D.Double(94, 218, 324, 76)));
        layerGlass(c, eq, new Color(240, 252, 255), new Color(148, 222, 255), 0.80);
        Area mer = new Area(new Ellipse2D.Double(174, 66, 164, 380));
        mer.subtract(new Area(new Ellipse2D.Double(196, 88, 120, 336)));
        layerGlass(c, mer, new Color(240, 252, 255), new Color(148, 222, 255), 0.80);
        return c;
    }

    static BufferedImage icTorch() {
        BufferedImage c = newCanvas();
        // Glowing golden beam cone
        Path2D beam = new Path2D.Double();
        beam.moveTo(138, 66); beam.lineTo(374, 66); beam.lineTo(316, 196); beam.lineTo(196, 196); beam.closePath();
        layerGlass(c, beam, new Color(255, 252, 168), new Color(255, 194, 54), 0.64);
        layerGlass(c, new RoundRectangle2D.Double(166, 174, 180, 74, 36, 36), new Color(168, 228, 255), new Color(76, 138, 238), 0.80);
        layerGlass(c, new RoundRectangle2D.Double(204, 238, 104, 214, 42, 42), new Color(202, 236, 255), new Color(68, 112, 228), 0.78);
        layerGlass(c, new Ellipse2D.Double(234, 294, 44, 62), new Color(255, 244, 148), new Color(255, 174, 48), 0.90);
        return c;
    }

    static BufferedImage icYouTubeMusic() {
        BufferedImage c = newCanvas();
        layerGlass(c, new Ellipse2D.Double(62, 62, 388, 388), new Color(255, 86, 112), new Color(216, 18, 52), 0.74);
        Area ring = new Area(new Ellipse2D.Double(140, 140, 232, 232));
        ring.subtract(new Area(new Ellipse2D.Double(164, 164, 184, 184)));
        layerGlass(c, ring, new Color(255, 255, 255), new Color(255, 204, 216), 0.88);
        Path2D play = new Path2D.Double();
        play.moveTo(222, 198); play.lineTo(222, 314); play.lineTo(324, 256); play.closePath();
        layerGlass(c, play, new Color(255, 255, 255), new Color(255, 218, 226), 0.92);
        return c;
    }

    static BufferedImage icWallpaperPicker() {
        BufferedImage c = newCanvas();
        layerGlass(c, rotShape(new RoundRectangle2D.Double(92, 102, 286, 318, 72, 72), -12, CX, CY),
            new Color(255, 96, 178), new Color(122, 62, 250), 0.68);
        layerGlass(c, rotShape(new RoundRectangle2D.Double(128, 94, 286, 318, 72, 72), 10, CX, CY),
            new Color(82, 232, 255), new Color(36, 152, 248), 0.68);
        layerGlass(c, new Ellipse2D.Double(282, 154, 72, 72), new Color(255, 242, 112), new Color(255, 164, 42), 0.90);
        Path2D peak = new Path2D.Double();
        peak.moveTo(148, 358); peak.lineTo(234, 234); peak.lineTo(294, 308); peak.lineTo(340, 260); peak.lineTo(384, 358); peak.closePath();
        layerGlass(c, peak, new Color(255, 255, 255), new Color(182, 232, 255), 0.84);
        return c;
    }

    static BufferedImage icDrive() {
        BufferedImage c = newCanvas();
        Path2D left = new Path2D.Double(); left.moveTo(196, 78); left.lineTo(264, 196); left.lineTo(138, 412); left.lineTo(72, 294); left.closePath();
        Path2D right = new Path2D.Double(); right.moveTo(204, 76); right.lineTo(324, 76); right.lineTo(446, 292); right.lineTo(326, 292); right.closePath();
        Path2D bot = new Path2D.Double(); bot.moveTo(142, 416); bot.lineTo(378, 416); right.closePath();
        Path2D botR = new Path2D.Double(); botR.moveTo(138, 302); botR.lineTo(446, 302); botR.lineTo(382, 418); botR.lineTo(142, 418); botR.closePath();
        layerGlass(c, left, new Color(72, 234, 134), new Color(18, 178, 108), 0.78);
        layerGlass(c, right, new Color(255, 224, 68), new Color(255, 162, 28), 0.78);
        layerGlass(c, botR, new Color(82, 184, 255), new Color(36, 106, 250), 0.78);
        return c;
    }

    static BufferedImage icTwitterX() {
        BufferedImage c = newCanvas();
        layerGlass(c, rotShape(capsule(214, 52, 84, 408), -38, CX, CY), new Color(152, 188, 255), new Color(62, 78, 168), 0.72);
        layerGlass(c, rotShape(capsule(224, 52, 64, 408), 38, CX, CY), new Color(196, 228, 255), new Color(96, 132, 228), 0.80);
        return c;
    }

    static BufferedImage icAmazon() {
        BufferedImage c = newCanvas();
        layerGlass(c, new RoundRectangle2D.Double(86, 86, 340, 340, 96, 96), new Color(255, 206, 82), new Color(255, 132, 28), 0.72);
        Path2D smile = new Path2D.Double();
        smile.moveTo(134, 304); smile.quadTo(CX, 396, 378, 298);
        layerGlass(c, new BasicStroke(30f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(smile),
            new Color(255, 255, 255), new Color(255, 232, 186), 0.92);
        return c;
    }

    static BufferedImage icStoreBag() {
        BufferedImage c = newCanvas();
        Area handle = new Area(new Ellipse2D.Double(178, 62, 156, 188));
        handle.subtract(new Area(new Ellipse2D.Double(208, 92, 96, 140)));
        layerGlass(c, handle, new Color(255, 255, 255), new Color(255, 206, 234), 0.86);
        layerGlass(c, new RoundRectangle2D.Double(92, 156, 328, 290, 74, 74),
            new Color(255, 98, 178), new Color(192, 48, 238), 0.74);
        layerGlass(c, rotShape(new Ellipse2D.Double(168, 224, 176, 176), 0, CX, CY),
            new Color(255, 224, 96), new Color(255, 118, 92), 0.56);
        return c;
    }

    static BufferedImage icMusicEqualizer() {
        BufferedImage c = newCanvas();
        Color[][] cols = {
            {new Color(255, 96, 172), new Color(214, 36, 128)},
            {new Color(148, 108, 255), new Color(84, 52, 238)},
            {new Color(72, 228, 255), new Color(28, 134, 248)},
            {new Color(98, 246, 168), new Color(24, 188, 124)}
        };
        int[] hs = {196, 340, 268, 182};
        for (int i = 0; i < 4; i++) {
            int h = hs[i];
            int y = (S - h) / 2;
            layerGlass(c, capsule(78 + i * 94, y, 74, h), cols[i][0], cols[i][1], 0.78);
        }
        return c;
    }

    public static void main(String[] args) throws Exception {
        File resDir = new File(args[0]);
        File refPhotos = new File(args[1]);
        File previewFile = new File(args[2]);
        resDir.mkdirs();

        // 1. Optimize user's exact reference Photos flower icon directly (strip stray specks!)
        BufferedImage rawRef = ImageIO.read(refPhotos);
        BufferedImage ref = new BufferedImage(rawRef.getWidth(), rawRef.getHeight(), BufferedImage.TYPE_INT_ARGB);
        int rw = rawRef.getWidth(), rh = rawRef.getHeight();
        for (int y = 0; y < rh; y++) {
            for (int x = 0; x < rw; x++) {
                int argb = rawRef.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                if (a > 12) {
                    // Check 5x5 neighborhood count to drop tiny isolated specks
                    int nb = 0;
                    for (int dy = -2; dy <= 2; dy++) {
                        int yy = y + dy;
                        if (yy < 0 || yy >= rh) continue;
                        for (int dx = -2; dx <= 2; dx++) {
                            int xx = x + dx;
                            if (xx < 0 || xx >= rw) continue;
                            if (((rawRef.getRGB(xx, yy) >>> 24) & 0xFF) > 12) nb++;
                        }
                    }
                    if (nb >= 6) ref.setRGB(x, y, argb);
                }
            }
        }
        int minX = rw, minY = rh, maxX = 0, maxY = 0;
        for (int y = 0; y < rh; y++) {
            for (int x = 0; x < rw; x++) {
                if (((ref.getRGB(x, y) >>> 24) & 0xFF) > 16) {
                    if (x < minX) minX = x;
                    if (y < minY) minY = y;
                    if (x > maxX) maxX = x;
                    if (y > maxY) maxY = y;
                }
            }
        }
        BufferedImage cropped = ref.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
        BufferedImage photos512 = newCanvas();
        Graphics2D gp = photos512.createGraphics();
        quality(gp);
        int pad = 26;
        int avail = S - pad * 2;
        double sc = Math.min((double) avail / cropped.getWidth(), (double) avail / cropped.getHeight());
        int dw = (int) Math.round(cropped.getWidth() * sc);
        int dh = (int) Math.round(cropped.getHeight() * sc);
        gp.drawImage(cropped, (S - dw) / 2, (S - dh) / 2, dw, dh, null);
        gp.dispose();
        save(photos512, new File(resDir, "ic_glass_photos.png"));

        // Also save app launcher icon
        File mipDir = new File(resDir.getParentFile(), "mipmap-xxxhdpi");
        mipDir.mkdirs();
        ImageIO.write(downsample(photos512, 192), "PNG", new File(mipDir, "ic_launcher.png"));

        // 2. Render full pack of sister borderless translucent liquid glass icons
        LinkedHashMap<String, BufferedImage> pack = new LinkedHashMap<>();
        pack.put("ic_glass_photos", photos512);
        pack.put("ic_glass_whatsapp", icWhatsApp());
        pack.put("ic_glass_phone", icPhone());
        pack.put("ic_glass_messages", icMessages());
        pack.put("ic_glass_facebook", icFacebook());
        pack.put("ic_glass_instagram", icInstagram());
        pack.put("ic_glass_youtube", icYouTube());
        pack.put("ic_glass_ytmusic", icYouTubeMusic());
        pack.put("ic_glass_camera", icCamera());
        pack.put("ic_glass_chrome", icChrome());
        pack.put("ic_glass_browser", icBrowser());
        pack.put("ic_glass_music", icMusic());
        pack.put("ic_glass_spotify", icSpotify());
        pack.put("ic_glass_equalizer", icMusicEqualizer());
        pack.put("ic_glass_settings", icSettings());
        pack.put("ic_glass_launcher", icLauncherSettings());
        pack.put("ic_glass_wallpaper", icWallpaperPicker());
        pack.put("ic_glass_clock", icClock());
        pack.put("ic_glass_maps", icMaps());
        pack.put("ic_glass_playstore", icPlayStore());
        pack.put("ic_glass_store", icStoreBag());
        pack.put("ic_glass_files", icFiles());
        pack.put("ic_glass_drive", icDrive());
        pack.put("ic_glass_calculator", icCalculator());
        pack.put("ic_glass_calendar", icCalendar());
        pack.put("ic_glass_contacts", icContacts());
        pack.put("ic_glass_mail", icMail());
        pack.put("ic_glass_games", icGames());
        pack.put("ic_glass_weather", icWeather());
        pack.put("ic_glass_notes", icNotes());
        pack.put("ic_glass_telegram", icTelegram());
        pack.put("ic_glass_snapchat", icSnapchat());
        pack.put("ic_glass_netflix", icNetflix());
        pack.put("ic_glass_torch", icTorch());
        pack.put("ic_glass_x", icTwitterX());
        pack.put("ic_glass_shopping", icAmazon());

        for (Map.Entry<String, BufferedImage> e : pack.entrySet()) {
            if (!e.getKey().equals("ic_glass_photos")) {
                save(e.getValue(), new File(resDir, e.getKey() + ".png"));
            }
        }

        // 3. Generate preview contact sheet on dark ocean gradient so we can visually inspect!
        int cols = 6, rows = (pack.size() + cols - 1) / cols;
        int cell = 170;
        BufferedImage sheet = new BufferedImage(cols * cell, rows * cell, BufferedImage.TYPE_INT_ARGB);
        Graphics2D gs = sheet.createGraphics();
        quality(gs);
        gs.setPaint(new GradientPaint(0, 0, new Color(10, 18, 42), 0, sheet.getHeight(), new Color(14, 52, 68)));
        gs.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        gs.setFont(new Font("SansSerif", Font.BOLD, 13));
        int idx = 0;
        for (Map.Entry<String, BufferedImage> e : pack.entrySet()) {
            int cx = (idx % cols) * cell, cy = (idx / cols) * cell;
            gs.drawImage(downsample(e.getValue(), 120), cx + 25, cy + 14, 120, 120, null);
            String label = e.getKey().replace("ic_glass_", "");
            FontMetrics fm = gs.getFontMetrics();
            gs.setColor(new Color(230, 244, 255, 220));
            gs.drawString(label, cx + (cell - fm.stringWidth(label)) / 2, cy + 154);
            idx++;
        }
        gs.dispose();
        ImageIO.write(sheet, "PNG", previewFile);
        System.out.println("Generated " + pack.size() + " transparent liquid glass icons!");
    }
}
