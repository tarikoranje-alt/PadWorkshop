package com.tarik.pad;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.ActionListener;
import java.awt.geom.*;

/** Renkler, yazilar, cizilmis ikonlar ve kucuk arayuz yardimcilari. */
public final class Ui {
    // ================= tema =================

    /** Bir tema: arka plan katmanlari, yazi renkleri, vurgu renkleri ve Launchpad govdesi. */
    public record Theme(String key, String name, int bg, int panel, int card, int cardHi, int line, int text, int sub, int hint,
                        int accent, int onAccent, int mint, int red, int sel, int dev1, int dev2, int pad1, int pad2) {}

    public static final Theme[] THEMES = {
        new Theme("gece", "Gece (turuncu)", 0x0E1014, 0x15181E, 0x1B1F27, 0x232834, 0x2A303C, 0xECEEF3, 0x9AA2B5, 0x737B90,
            0xFFB547, 0x1A1206, 0x4FE3C1, 0xFF4F62, 0x3A3223, 0x1A1D24, 0x121418, 0x2A2E38, 0x1F222A),
        new Theme("neon", "Neon (pembe-mor)", 0x0B0718, 0x130D25, 0x1B1333, 0x261B47, 0x35275E, 0xF4EEFF, 0xB3A6D6, 0x8576AE,
            0xFF4FD8, 0x1C0418, 0x40F0FF, 0xFF5470, 0x40194A, 0x1E1534, 0x110B20, 0x2E2448, 0x221A38),
        new Theme("okyanus", "Okyanus (mavi)", 0x061219, 0x0B1C25, 0x102632, 0x173444, 0x1F4254, 0xE9F6FB, 0x93B4C2, 0x6A8D9C,
            0x3DCCFF, 0x03141C, 0x7CFFB2, 0xFF5A6E, 0x123A4C, 0x12242E, 0x0A161C, 0x1E3542, 0x152833),
        new Theme("orman", "Orman (yeşil)", 0x0A110B, 0x111B12, 0x172419, 0x1F3122, 0x293F2C, 0xEEF6EC, 0xA0B79C, 0x768E72,
            0xB7F03C, 0x121A04, 0x3DE0A8, 0xFF5A5A, 0x2C3A14, 0x18231A, 0x0E150F, 0x283629, 0x1D291E),
        new Theme("gunbatimi", "Gün batımı (kızıl)", 0x140A0A, 0x1F1111, 0x2A1716, 0x381F1D, 0x4A2A27, 0xFFF0EA, 0xC9A69C, 0x9A7A70,
            0xFF7A3D, 0x1E0B03, 0xFFD24D, 0xFF4F7A, 0x4A2414, 0x2A1817, 0x180D0C, 0x3A2624, 0x2C1C1A),
        new Theme("kontrast", "Yüksek kontrast", 0x000000, 0x0A0A0A, 0x141414, 0x222222, 0x3A3A3A, 0xFFFFFF, 0xD0D0D0, 0xA8A8A8,
            0xFFE14D, 0x000000, 0x5CFFD0, 0xFF5050, 0x3D3500, 0x161616, 0x060606, 0x2A2A2A, 0x1C1C1C),
    };

    public static Theme theme = THEMES[0];
    public static Color BG, PANEL, CARD, CARD_HI, LINE, TEXT, SUB, HINT, ACCENT, ON_ACCENT, MINT, RED, SEL, DEEP,
        DEV1, DEV2, PAD1, PAD2;
    public static final Color BLUE = new Color(0x5B8CFF);
    /** Yazi buyutme carpani (ayarlardan). */
    public static float textScale = 1f;

    static { apply(THEMES[0]); }

    public static Theme theme(String key) {
        for (Theme t : THEMES) if (t.key.equals(key)) return t;
        return THEMES[0];
    }

    public static void apply(Theme t) {
        theme = t;
        BG = new Color(t.bg); PANEL = new Color(t.panel); CARD = new Color(t.card); CARD_HI = new Color(t.cardHi);
        LINE = new Color(t.line); TEXT = new Color(t.text); SUB = new Color(t.sub); HINT = new Color(t.hint);
        ACCENT = new Color(t.accent); ON_ACCENT = new Color(t.onAccent); MINT = new Color(t.mint); RED = new Color(t.red);
        SEL = new Color(t.sel); DEEP = mixC(BG, Color.BLACK, 0.25);
        DEV1 = new Color(t.dev1); DEV2 = new Color(t.dev2); PAD1 = new Color(t.pad1); PAD2 = new Color(t.pad2);
    }

    public static Color mixC(Color a, Color b, double k) {
        return new Color((int) (a.getRed() * (1 - k) + b.getRed() * k), (int) (a.getGreen() * (1 - k) + b.getGreen() * k),
            (int) (a.getBlue() * (1 - k) + b.getBlue() * k));
    }

    public static String hex(Color c) { return String.format("#%06X", c.getRGB() & 0xFFFFFF); }

    static String hoverOf(Color c, double k) { return hex(mixC(c, Color.WHITE, k)); }

    /** Duz dugme gorunumu. */
    public static String buttonStyle() {
        return "arc:16; margin:9,16,9,16; borderWidth:0; focusWidth:0; background:" + hex(CARD_HI) + "; foreground:" + hex(TEXT)
            + "; hoverBackground:" + hoverOf(CARD_HI, 0.08) + "; pressedBackground:" + hoverOf(CARD_HI, 0.14);
    }

    public static String toggleStyle(int m) {
        return "arc:14; margin:" + m + "," + (m + 7) + "," + m + "," + (m + 7) + "; borderWidth:0; focusWidth:0; background:" + hex(CARD)
            + "; foreground:" + hex(TEXT) + "; hoverBackground:" + hoverOf(CARD, 0.08) + "; selectedBackground:" + hex(ACCENT)
            + "; selectedForeground:" + hex(ON_ACCENT);
    }

    /** Kucuk secim cipi (zincir dugmeleri gibi). */
    public static String chipStyle() {
        return "arc:12; margin:5,12,5,12; borderWidth:0; focusWidth:0; background:" + hex(PANEL) + "; foreground:" + hex(SUB)
            + "; hoverBackground:" + hoverOf(PANEL, 0.08) + "; selectedBackground:" + hex(SEL) + "; selectedForeground:" + hex(ACCENT);
    }

    /** FlatLaf her isletim sisteminde dogru sistem yazisini secer (Mac'te San Francisco). */
    public static Font font(int style, float size) {
        Font base = UIManager.getFont("Label.font");
        if (base == null) base = new Font(Font.SANS_SERIF, Font.PLAIN, 13);
        return base.deriveFont(style, size * textScale);
    }

    public static JLabel label(String t, float size, int style, Color c) {
        JLabel l = new JLabel(Tr.t(t));
        l.setFont(font(style, size));
        l.setForeground(c);
        return l;
    }

    public static JButton button(String text, Icon icon, ActionListener a) {
        JButton b = new JButton(Tr.t(text), icon);
        b.setFocusable(false);
        b.setIconTextGap(8);
        b.setFont(font(Font.PLAIN, 15));
        b.putClientProperty("FlatLaf.style", buttonStyle());
        if (a != null) b.addActionListener(a);
        return b;
    }

    public static JButton primary(String text, Icon icon, ActionListener a) {
        JButton b = button(text, icon, a);
        b.setFont(font(Font.BOLD, 15));
        b.putClientProperty("FlatLaf.style", "arc:16; margin:10,20,10,20; borderWidth:0; focusWidth:0; background:" + hex(ACCENT)
            + "; foreground:" + hex(ON_ACCENT) + "; hoverBackground:" + hoverOf(ACCENT, 0.18) + "; pressedBackground:" + hex(mixC(ACCENT, Color.BLACK, 0.12)));
        return b;
    }

    public static JButton ghost(String text, Icon icon, ActionListener a) {
        JButton b = button(text, icon, a);
        String m = text == null || text.isEmpty() ? "8,8,8,8" : "8,12,8,12";
        b.putClientProperty("FlatLaf.style", "arc:14; margin:" + m + "; borderWidth:0; focusWidth:0; background:null; foreground:" + hex(TEXT)
            + "; hoverBackground:" + hex(CARD_HI) + "; pressedBackground:" + hoverOf(CARD_HI, 0.08));
        b.setContentAreaFilled(false);
        return b;
    }

    public static JToggleButton toggle(String text, Icon icon) {
        JToggleButton b = new JToggleButton(Tr.t(text), icon);
        b.setFocusable(false);
        b.setFont(font(Font.PLAIN, 15));
        b.setIconTextGap(7);
        b.putClientProperty("FlatLaf.style", toggleStyle(8));
        return b;
    }

    public static JPanel row(int gap, Component... cs) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, gap, 0));
        p.setOpaque(false);
        for (Component c : cs) p.add(c);
        return p;
    }

    public static JPanel col(int gap) {
        JPanel p = new JPanel();
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.setOpaque(false);
        p.putClientProperty("gap", gap);
        return p;
    }

    public static <T extends JComponent> T pad(T c, int t, int l, int b, int r) {
        c.setBorder(new EmptyBorder(t, l, b, r));
        return c;
    }

    public static void aa(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    public static String time(double ms) {
        int s = (int) (ms / 1000);
        return String.format("%d:%02d", s / 60, s % 60);
    }

    // ================= ikonlar =================

    public enum I { PLAY, PAUSE, STOP, REC, BACK, REW, FWD, PLUS, EDIT, TRASH, FOLDER, ZIP, STEPS, AUTO, HAND, GEAR, EXPORT,
        MUSIC, LIGHT, BAR, CHECK, RESTART, PREV, NEXT, DOT, LIST, BRUSH, ERASER, FILL, COPY, ARROW_L, ARROW_R, ARROW_U, ARROW_D, PICK }

    public static Icon icon(I k, int size, Color c) { return new Ic(k, size, c); }

    public static Icon icon(I k) { return new Ic(k, 16, TEXT); }

    static final class Ic implements Icon {
        final I k; final int s; final Color c;

        Ic(I k, int s, Color c) { this.k = k; this.s = s; this.c = c; }

        public int getIconWidth() { return s; }

        public int getIconHeight() { return s; }

        public void paintIcon(Component comp, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.translate(x, y);
            g.scale(s / 24.0, s / 24.0);
            Color col = c;
            if (comp instanceof AbstractButton b) {
                if (!b.isEnabled()) col = new Color(c.getRed(), c.getGreen(), c.getBlue(), 90);
                else if (b instanceof JToggleButton t && t.isSelected() && c.equals(TEXT)) col = new Color(0x1A1206);
            }
            g.setColor(col);
            g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            draw(g);
            g.dispose();
        }

        void draw(Graphics2D g) {
            switch (k) {
                case PLAY -> g.fill(poly(7, 4, 20, 12, 7, 20));
                case PAUSE -> { g.fill(new RoundRectangle2D.Double(6, 4, 4.5, 16, 2, 2)); g.fill(new RoundRectangle2D.Double(13.5, 4, 4.5, 16, 2, 2)); }
                case STOP -> g.fill(new RoundRectangle2D.Double(5, 5, 14, 14, 3, 3));
                case REC -> g.fill(new Ellipse2D.Double(5, 5, 14, 14));
                case DOT -> g.fill(new Ellipse2D.Double(8, 8, 8, 8));
                case BACK -> { g.draw(line(15, 5, 8, 12)); g.draw(line(8, 12, 15, 19)); }
                case PREV -> { g.draw(line(15, 5, 8, 12)); g.draw(line(8, 12, 15, 19)); }
                case NEXT -> { g.draw(line(9, 5, 16, 12)); g.draw(line(16, 12, 9, 19)); }
                case REW -> { g.fill(poly(12, 6, 4, 12, 12, 18)); g.fill(poly(20, 6, 12, 12, 20, 18)); }
                case FWD -> { g.fill(poly(4, 6, 12, 12, 4, 18)); g.fill(poly(12, 6, 20, 12, 12, 18)); }
                case PLUS -> { g.draw(line(12, 5, 12, 19)); g.draw(line(5, 12, 19, 12)); }
                case CHECK -> { g.draw(line(5, 12.5, 10, 17.5)); g.draw(line(10, 17.5, 19, 7)); }
                case EDIT -> {
                    g.draw(poly(15, 5, 19, 9, 9, 19, 5, 19, 5, 15));
                    g.draw(line(13, 7, 17, 11));
                }
                case TRASH -> {
                    g.draw(line(4.5, 7, 19.5, 7)); g.draw(line(10, 4.5, 14, 4.5));
                    g.draw(poly(6.5, 7, 7.5, 19.5, 16.5, 19.5, 17.5, 7));
                }
                case FOLDER -> g.draw(poly(3.5, 7, 3.5, 18.5, 20.5, 18.5, 20.5, 8.5, 11.5, 8.5, 9.5, 5.5, 3.5, 5.5));
                case ZIP -> {
                    g.draw(poly(6, 3.5, 14, 3.5, 18.5, 8, 18.5, 20.5, 6, 20.5));
                    for (int i = 0; i < 4; i++) g.fill(new Rectangle2D.Double(i % 2 == 0 ? 9 : 11, 5 + i * 2.6, 2.2, 2));
                    g.fill(new RoundRectangle2D.Double(9, 15, 4.5, 3.5, 1, 1));
                }
                case STEPS -> {
                    g.draw(poly(4, 19, 9, 19, 9, 14, 14, 14, 14, 9, 19, 9, 19, 4));
                }
                case AUTO -> {
                    g.draw(new Arc2D.Double(4, 4, 16, 16, 60, 280, Arc2D.OPEN));
                    g.fill(poly(10, 9, 16, 12, 10, 15));
                }
                case HAND -> {
                    for (int i = 0; i < 4; i++) g.draw(line(7 + i * 3.4, 12, 7 + i * 3.4, i == 0 || i == 3 ? 7 : 4.5));
                    g.draw(new RoundRectangle2D.Double(5.5, 11, 13.5, 9.5, 6, 6));
                }
                case GEAR -> {
                    g.draw(new Ellipse2D.Double(8.5, 8.5, 7, 7));
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        g.draw(line(12 + Math.cos(a) * 6.5, 12 + Math.sin(a) * 6.5, 12 + Math.cos(a) * 9, 12 + Math.sin(a) * 9));
                    }
                }
                case EXPORT -> {
                    g.draw(line(12, 4, 12, 14)); g.draw(line(8, 8, 12, 4)); g.draw(line(16, 8, 12, 4));
                    g.draw(poly(5, 13, 5, 20, 19, 20, 19, 13));
                }
                case MUSIC -> {
                    g.draw(line(9, 17, 9, 5)); g.draw(line(9, 5, 18, 3.5)); g.draw(line(18, 3.5, 18, 15));
                    g.fill(new Ellipse2D.Double(4, 14.5, 6, 5)); g.fill(new Ellipse2D.Double(13, 12.5, 6, 5));
                }
                case LIGHT -> {
                    g.draw(new Ellipse2D.Double(8, 8, 8, 8));
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        g.draw(line(12 + Math.cos(a) * 6.5, 12 + Math.sin(a) * 6.5, 12 + Math.cos(a) * 9.5, 12 + Math.sin(a) * 9.5));
                    }
                }
                case BAR -> {
                    for (int i = 0; i < 4; i++) {
                        Shape r = new RoundRectangle2D.Double(3 + i * 4.8, 9, 3.6, 6, 1.5, 1.5);
                        if (i < 3) g.fill(r); else g.draw(r);
                    }
                }
                case RESTART -> {
                    g.draw(new Arc2D.Double(5, 5, 14, 14, 100, 290, Arc2D.OPEN));
                    g.fill(poly(9, 2.5, 13.5, 5.5, 9, 8.5));
                }
                case LIST -> { for (int i = 0; i < 3; i++) { g.draw(line(9, 7 + i * 5, 19, 7 + i * 5)); g.fill(new Ellipse2D.Double(4, 5.8 + i * 5, 2.6, 2.6)); } }
                case BRUSH -> {
                    g.draw(line(19, 5, 11, 13));
                    g.fill(new Ellipse2D.Double(5, 13, 7, 7));
                }
                case ERASER -> {
                    g.draw(poly(14, 4.5, 20, 10.5, 11, 19.5, 5, 13.5));
                    g.draw(line(8, 10.5, 14, 16.5)); g.draw(line(11, 19.5, 20, 19.5));
                }
                case FILL -> {
                    g.draw(poly(11, 4, 18, 11, 11, 18, 4, 11));
                    g.fill(new Ellipse2D.Double(17, 15, 4.5, 5.5));
                }
                case COPY -> {
                    g.draw(new RoundRectangle2D.Double(8, 8, 11.5, 11.5, 3, 3));
                    g.draw(poly(5, 15, 5, 4.5, 15, 4.5));
                }
                case PICK -> {
                    g.draw(new Ellipse2D.Double(4, 4, 16, 16));
                    g.fill(new Ellipse2D.Double(8, 8, 8, 8));
                }
                case ARROW_L -> { g.draw(line(19, 12, 5, 12)); g.draw(line(10, 7, 5, 12)); g.draw(line(10, 17, 5, 12)); }
                case ARROW_R -> { g.draw(line(5, 12, 19, 12)); g.draw(line(14, 7, 19, 12)); g.draw(line(14, 17, 19, 12)); }
                case ARROW_U -> { g.draw(line(12, 19, 12, 5)); g.draw(line(7, 10, 12, 5)); g.draw(line(17, 10, 12, 5)); }
                case ARROW_D -> { g.draw(line(12, 5, 12, 19)); g.draw(line(7, 14, 12, 19)); g.draw(line(17, 14, 12, 19)); }
            }
        }
    }

    static Line2D line(double a, double b, double c, double d) { return new Line2D.Double(a, b, c, d); }

    static Path2D poly(double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) path.lineTo(p[i], p[i + 1]);
        path.closePath();
        return path;
    }

    /** Yuvarlak koseli koyu kart paneli. */
    public static class Card extends JPanel {
        Color bg = CARD;
        int arc = 18;

        public Card(LayoutManager lm) { super(lm); setOpaque(false); }

        public Card bg(Color c) { bg = c; return this; }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            aa(g);
            g.setColor(bg);
            g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), arc, arc));
            g.dispose();
        }
    }

    /** Renk kutusu ikonu. */
    public static Icon swatch(int color, int size) {
        return new Icon() {
            public int getIconWidth() { return size; }
            public int getIconHeight() { return size; }
            public void paintIcon(Component c, Graphics g0, int x, int y) {
                Graphics2D g = (Graphics2D) g0.create();
                aa(g);
                g.setColor(color == 0 ? new Color(0x2A2F3A) : new Color(Palette.rgb(color)));
                g.fill(new RoundRectangle2D.Double(x, y, size, size, 6, 6));
                g.setColor(new Color(255, 255, 255, 40));
                g.draw(new RoundRectangle2D.Double(x + 0.5, y + 0.5, size - 1, size - 1, 6, 6));
                g.dispose();
            }
        };
    }
}
