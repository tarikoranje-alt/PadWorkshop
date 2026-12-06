package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

/** Ekrandaki dijital Launchpad: secilen modele gore cizilir, fareyle calinir, LED renklerini gosterir. */
public class PadView extends JComponent {
    public interface Listener {
        void down(int id, MouseEvent e);
        default void up(int id) { }
    }

    /** Duzenleyicide tusun ustune ek cizim (isaretler vs). */
    public interface Deco { void paint(Graphics2D g, int id, Rectangle2D r); }

    Model model;
    Supplier<int[]> colors = () -> new int[Model.COUNT];
    IntPredicate pressed = id -> false;
    Listener listener;
    Deco deco;
    public boolean glide = true;        // surukleyince tuslar arasinda kaysin (calma modu)
    public int[] ghost;                 // soluk gosterilen renkler (onceki kare)
    public int selected = -1;
    private final Map<Integer, Rectangle2D> rects = new HashMap<>();
    private final Map<Integer, Long> ripples = new HashMap<>();
    private int held = -1, hover = -1;
    private Timer timer;
    private double cell;

    public PadView(Model m) {
        this.model = m;
        setOpaque(false);
        MouseAdapter ma = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                int id = hit(e.getPoint());
                if (id < 0 || listener == null) return;
                held = id;
                listener.down(id, e);
                repaint();
            }

            @Override public void mouseDragged(MouseEvent e) {
                int id = hit(e.getPoint());
                if (!glide || id == held || listener == null) return;
                if (held >= 0) listener.up(held);
                held = id;
                if (id >= 0) listener.down(id, e);
            }

            @Override public void mouseReleased(MouseEvent e) {
                if (held >= 0 && listener != null) listener.up(held);
                held = -1;
                repaint();
            }

            @Override public void mouseMoved(MouseEvent e) {
                int id = hit(e.getPoint());
                if (id != hover) { hover = id; repaint(); }
            }

            @Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
        };
        addMouseListener(ma);
        addMouseMotionListener(ma);
    }

    public void setModel(Model m) { model = m; repaint(); }

    public void setColors(Supplier<int[]> s) { colors = s; }

    public void setPressed(IntPredicate p) { pressed = p; }

    public void setListener(Listener l) { listener = l; }

    public void setDeco(Deco d) { deco = d; }

    public void ripple(int id) { synchronized (ripples) { ripples.put(id, System.nanoTime()); } }

    /** Surekli yenileme (canli isiklar icin). */
    public void live(boolean on) {
        if (on && timer == null) { timer = new Timer(16, e -> tick()); timer.start(); }
        if (!on && timer != null) { timer.stop(); timer = null; }
    }

    @Override public void removeNotify() { live(false); super.removeNotify(); }

    public int hit(Point p) {
        for (Map.Entry<Integer, Rectangle2D> e : rects.entrySet()) {
            Rectangle2D r = e.getValue();
            double g = cell * 0.04;
            if (new Rectangle2D.Double(r.getX() - g, r.getY() - g, r.getWidth() + 2 * g, r.getHeight() + 2 * g).contains(p))
                return e.getKey();
        }
        return -1;
    }

    public Rectangle2D rectOf(int id) { return rects.get(id); }

    @Override public Dimension getPreferredSize() { return new Dimension(560, 560); }

    @Override protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        Ui.aa(g);
        int[] b = model.bounds();
        int cols = b[2] - b[0] + 1, rows = b[3] - b[1] + 1;
        double margin = Math.min(getWidth(), getHeight()) * 0.035 + 8;
        double extra = 0.28;    // izgara ile yan tuslar arasi bosluk (hucre cinsinden)
        double wCells = cols + extra * ((model.hasLeft ? 1 : 0) + 1), hCells = rows + extra * ((model.hasBottom ? 1 : 0) + 1);
        cell = Math.min((getWidth() - 2 * margin) / wCells, (getHeight() - 2 * margin) / hCells);
        double W = cell * wCells, H = cell * hCells, ox = (getWidth() - W) / 2, oy = (getHeight() - H) / 2;

        // govde
        double bp = cell * 0.22;
        RoundRectangle2D body = new RoundRectangle2D.Double(ox - bp, oy - bp, W + 2 * bp, H + 2 * bp, cell * 0.5, cell * 0.5);
        AffineTransform tx = g.getTransform();
        double sc = tx.getScaleX();
        // govde bir kez (ekran pikseli cozunurlugunde) cizilip saklanir; her karede yalnizca kopyalanir
        // yalnizca govdenin dikdortgeni; koseler arkadaki zeminin rengiyle doldurulur (opak kopya cok hizli)
        Color under = underColor();
        int bx = (int) Math.floor((ox - bp - 2) * sc), by = (int) Math.floor((oy - bp - 2) * sc);
        int bw = (int) Math.ceil((W + 2 * bp + 4) * sc), bh = (int) Math.ceil((H + 2 * bp + 4) * sc);
        String bkey = bx + "," + by + "," + bw + "x" + bh + ":" + Ui.theme.key() + ":" + model.name + ":" + under.getRGB();
        if (bodyImg == null || !bkey.equals(bodyKey)) {
            bodyImg = new BufferedImage(Math.max(1, bw), Math.max(1, bh), BufferedImage.TYPE_INT_RGB);
            Graphics2D bg = bodyImg.createGraphics();
            bg.setColor(under);
            bg.fillRect(0, 0, bw, bh);
            Ui.aa(bg);
            bg.translate(-bx, -by);
            bg.scale(sc, sc);
            bg.setPaint(new GradientPaint(0, (float) oy, Ui.DEV1, 0, (float) (oy + H), Ui.DEV2));
            bg.fill(body);
            bg.setColor(new Color(255, 255, 255, 18));
            bg.setStroke(new BasicStroke(1.2f));
            bg.draw(body);
            bg.dispose();
            bodyKey = bkey;
        }
        Graphics2D raw = (Graphics2D) g0.create();          // ekran pikseline birebir kopyalama icin
        raw.setTransform(new AffineTransform(1, 0, 0, 1, tx.getTranslateX(), tx.getTranslateY()));
        raw.drawImage(bodyImg, bx, by, null);

        rects.clear();
        int[] col = colors.get();
        for (int id : model.buttons()) {
            int[] c = model.cell(id);
            double x = ox + (c[0] - b[0]) * cell, y = oy + (c[1] - b[1]) * cell;
            if (model.hasLeft && c[0] >= 1) x += extra * cell;
            if (c[0] == 9) x += extra * cell;
            if (c[1] > 0) y += extra * cell;
            if (c[1] == 9) y += extra * cell;
            boolean side = !Model.isGrid(id);
            double in = side ? (id == Model.LOGO ? 0.3 : 0.17) : 0.055;
            rects.put(id, new Rectangle2D.Double(x + cell * in, y + cell * in, cell * (1 - 2 * in), cell * (1 - 2 * in)));
        }

        // isik halesi (once, tuslarin altina) - hazir cizilmis goruntulerle hizli
        double scale = g.getTransform().getScaleX();
        if (cell != spriteCell || scale != spriteScale || sprites.size() > 700) { sprites.clear(); spriteCell = cell; spriteScale = scale; }
        // haleler dusuk cozunurluklu tek bir katmana cizilir, sonra tek seferde buyutulur (hizli)
        // 2 kat ekranda: daha sik izgara + en hizli (en yakin piksel) buyutme; hale yumusak oldugu icin fark edilmez
        final boolean hi = sc >= 1.5;
        final double q = hi ? 2 : 4;
        int lw = Math.max(1, (int) Math.ceil(getWidth() / q)), lh = Math.max(1, (int) Math.ceil(getHeight() / q));
        if (glowLayer == null || glowLayer.getWidth() != lw || glowLayer.getHeight() != lh) { glowLayer = new BufferedImage(lw, lh, BufferedImage.TYPE_INT_ARGB); glowSig = 0; }
        int sig = java.util.Arrays.hashCode(col) * 31 + (int) (cell * 100) + (hi ? 7 : 0);
        if (sig != glowSig) {
            glowSig = sig;
            Graphics2D lg = glowLayer.createGraphics();
            lg.setComposite(AlphaComposite.Clear);
            lg.fillRect(0, 0, lw, lh);
            lg.setComposite(AlphaComposite.SrcOver);
            glowBox = null;
            for (Map.Entry<Integer, Rectangle2D> e : rects.entrySet()) {
                int c = col[e.getKey()];
                if (c == 0) continue;
                int rgb = Palette.rgb(c);
                if (rgb == 0) continue;
                Rectangle2D r = e.getValue();
                double rad = r.getWidth() * 1.05 / q;
                BufferedImage im = glow(rgb, rad, 1, e.getKey() >= 64 ? 1 : 0);
                int gx = (int) Math.round(r.getCenterX() / q - rad), gy = (int) Math.round(r.getCenterY() / q - rad);
                lg.drawImage(im, gx, gy, null);
                Rectangle br = new Rectangle(gx, gy, im.getWidth(), im.getHeight());
                glowBox = glowBox == null ? br : glowBox.union(br);
            }
            lg.dispose();
        }
        Rectangle gb = glowBox == null ? null : glowBox.intersection(new Rectangle(0, 0, lw, lh));
        if (gb != null && !gb.isEmpty()) {
            Object old = g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hi ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR
                : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int k = (int) q;
            g.drawImage(glowLayer, gb.x * k, gb.y * k, (gb.x + gb.width) * k, (gb.y + gb.height) * k,
                gb.x, gb.y, gb.x + gb.width, gb.y + gb.height, null);
            if (old != null) g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, old);
        }

        for (Map.Entry<Integer, Rectangle2D> e : rects.entrySet()) {
            int id = e.getKey();
            Rectangle2D r = e.getValue();
            int c = col[id];
            boolean round = !Model.isGrid(id) && model.roundSide && id != Model.LOGO;
            double arc = Model.isGrid(id) ? cell * 0.16 : cell * 0.12;
            Shape s = round ? new Ellipse2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight())
                : new RoundRectangle2D.Double(r.getX(), r.getY(), r.getWidth(), r.getHeight(), arc, arc);
            int kind = Model.isGrid(id) ? 0 : id == Model.LOGO ? 3 : round ? 2 : 1;
            int gc = ghost != null ? ghost[id] : 0;
            int rgb = c != 0 ? Palette.rgb(c) : 0;
            if (rgb == 0 && gc > 0) {
                g.setColor(mix(Ui.PAD2, new Color(Palette.rgb(gc)), 0.28));
                g.fill(s);
            } else {
                BufferedImage im = pad(kind, rgb, r.getWidth(), arc, round, scale);
                raw.drawImage(im, (int) Math.round(r.getX() * sc), (int) Math.round(r.getY() * sc), null);
            }
            if (id == Model.LOGO) {
                g.setColor(new Color(0, 0, 0, 90));
                g.setFont(Ui.font(Font.BOLD, (float) (r.getHeight() * 0.62)));
                FontMetrics fm = g.getFontMetrics();
                g.drawString("N", (float) (r.getCenterX() - fm.stringWidth("N") / 2.0), (float) (r.getCenterY() + fm.getAscent() * 0.36));
            }
            if (pressed.test(id) || id == held) {
                g.setColor(new Color(255, 255, 255, 70));
                g.fill(s);
                g.setColor(new Color(255, 255, 255, 200));
                g.setStroke(new BasicStroke((float) Math.max(1.5, cell * 0.035)));
                g.draw(s);
            } else if (id == hover && listener != null) {
                g.setColor(new Color(255, 255, 255, 50));
                g.setStroke(new BasicStroke((float) Math.max(1.2, cell * 0.025)));
                g.draw(s);
            }
            if (id == selected) {
                g.setColor(Ui.ACCENT);
                g.setStroke(new BasicStroke((float) Math.max(2, cell * 0.05)));
                double k = cell * 0.05;
                g.draw(new RoundRectangle2D.Double(r.getX() - k, r.getY() - k, r.getWidth() + 2 * k, r.getHeight() + 2 * k, arc + k, arc + k));
            }
            if (deco != null) deco.paint(g, id, r);
        }

        raw.dispose();
        // dalgalar
        long now = System.nanoTime();
        synchronized (ripples) {
            ripples.entrySet().removeIf(en -> now - en.getValue() > 380_000_000L);
            for (Map.Entry<Integer, Long> en : ripples.entrySet()) {
                Rectangle2D r = rects.get(en.getKey());
                if (r == null) continue;
                double t = (now - en.getValue()) / 380e6;
                double k = r.getWidth() * (0.1 + t * 0.45);
                g.setColor(new Color(255, 255, 255, (int) (120 * (1 - t))));
                g.setStroke(new BasicStroke((float) (cell * 0.04 * (1 - t) + 1)));
                g.draw(new RoundRectangle2D.Double(r.getX() - k, r.getY() - k, r.getWidth() + 2 * k, r.getHeight() + 2 * k, cell * 0.3, cell * 0.3));
            }
        }
        g.dispose();
    }

    public double cellSize() { return cell; }

    private BufferedImage bodyImg;

    /** Arkadaki ilk opak bilesenin rengi (gövdenin kose bosluklari icin). */
    Color underColor() {
        for (Container c = getParent(); c != null; c = c.getParent())
            if (c.isOpaque() && c.getBackground() != null) return c.getBackground();
        return Ui.BG;
    }
    private String bodyKey;

    // ================= hazir cizimler (hiz icin) =================

    private final Map<Long, BufferedImage> sprites = new HashMap<>();
    private double spriteCell = -1, spriteScale = -1;

    BufferedImage glow(int rgb, double rad, double scale, int kind) {
        long key = (1L << 40) | ((long) kind << 32) | rgb;
        BufferedImage im = sprites.get(key);
        if (im != null) return im;
        int n = Math.max(2, (int) Math.ceil(rad * 2 * scale));
        im = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        Color cc = new Color(rgb);
        g.setPaint(new RadialGradientPaint(n / 2f, n / 2f, n / 2f, new float[]{0f, 1f},
            new Color[]{new Color(cc.getRed(), cc.getGreen(), cc.getBlue(), 70), new Color(cc.getRed(), cc.getGreen(), cc.getBlue(), 0)}));
        g.fillRect(0, 0, n, n);
        g.dispose();
        sprites.put(key, im);
        return im;
    }

    BufferedImage pad(int kind, int rgb, double w, double arc, boolean round, double scale) {
        long key = (2L << 40) | ((long) kind << 32) | rgb;
        BufferedImage im = sprites.get(key);
        if (im != null) return im;
        int n = Math.max(2, (int) Math.round(w * scale));
        im = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        Ui.aa(g);
        double a = arc * scale;
        Shape s = round ? new Ellipse2D.Double(0, 0, n, n) : new RoundRectangle2D.Double(0, 0, n, n, a, a);
        if (rgb != 0) {
            Color cc = new Color(rgb);
            g.setPaint(new GradientPaint(0, 0, mix(cc, Color.WHITE, 0.28), 0, n, cc));
            g.fill(s);
        } else {
            g.setPaint(new GradientPaint(0, 0, Ui.PAD1, 0, n, Ui.PAD2));
            g.fill(s);
            g.setColor(new Color(255, 255, 255, 10));
            g.setStroke(new BasicStroke((float) scale));
            Shape in = round ? new Ellipse2D.Double(0.5 * scale, 0.5 * scale, n - scale, n - scale)
                : new RoundRectangle2D.Double(0.5 * scale, 0.5 * scale, n - scale, n - scale, a, a);
            g.draw(in);
        }
        g.dispose();
        sprites.put(key, im);
        return im;
    }

    private int lastSig, glowSig;
    private BufferedImage glowLayer;
    private Rectangle glowBox;

    /** Sadece bir sey degistiyse yeniden ciz (bos dururken islemciyi yormasin). */
    void tick() {
        int[] c = colors.get();
        int sig = java.util.Arrays.hashCode(c);
        for (int i = 0; i < Model.COUNT; i++) if (pressed.test(i)) sig = sig * 31 + i + 1;
        boolean rip;
        synchronized (ripples) { rip = !ripples.isEmpty(); }
        if (sig != lastSig || rip) { lastSig = sig; repaint(); }
    }

    static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() * (1 - t) + b.getRed() * t), (int) (a.getGreen() * (1 - t) + b.getGreen() * t),
            (int) (a.getBlue() * (1 - t) + b.getBlue() * t));
    }
}
