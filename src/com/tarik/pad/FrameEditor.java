package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** Kare kare isik animasyonu cizme penceresi. Cizdigin kare ayni anda gercek Launchpad'de de yanar. */
final class FrameEditor extends JDialog {
    enum Tool { PEN, ERASER, OFF, FILL }

    final EditScreen ed;
    final Engine eng;
    final int center;
    final Led.Anim src;
    final Consumer<Led.Anim> onSave;
    List<Led.Frame> frames;
    int cur;
    int color = 5;
    Tool tool = Tool.PEN;
    boolean dragErase;
    final PadView pv;
    final JPanel strip = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
    final JScrollPane stripScroll;
    final JSpinner dur = new JSpinner(new SpinnerNumberModel(100, 1, 10000, 10));
    final JCheckBox onion = new JCheckBox(Tr.t("Önceki kareyi soluk göster"), true), clearEnd = new JCheckBox(Tr.t("Sonda ışıkları söndür"), true);
    final JToggleButton tPen = Ui.toggle("Kalem", Ui.icon(Ui.I.BRUSH)), tErase = Ui.toggle("Silgi", Ui.icon(Ui.I.ERASER)),
        tFill = Ui.toggle("Kova", Ui.icon(Ui.I.FILL)), tOff = Ui.toggle("Söndür", Ui.icon(Ui.I.STOP, 14, Ui.RED));
    final JButton playBtn;
    final JLabel colorL = Ui.label("", 13, Font.PLAIN, Ui.TEXT), frameL = Ui.label("", 13, Font.BOLD, Ui.TEXT);
    final Pickers.PalettePanel palette;
    final Deque<List<Led.Frame>> undo = new ArrayDeque<>();
    Timer player;
    int playIdx;
    boolean syncing;

    FrameEditor(Window owner, EditScreen ed, Led.Anim a, int center, Consumer<Led.Anim> onSave) {
        super(owner, Tr.f("Işık animasyonu · Satır %d, Sütun %d", center / 8 + 1, center % 8 + 1), ModalityType.APPLICATION_MODAL);
        this.ed = ed; this.eng = ed.eng; this.center = center; this.src = a; this.onSave = onSave;
        boolean[] ce = {true};
        frames = Led.toFrames(a.cmds, ce);
        clearEnd.setSelected(a.cmds.isEmpty() || ce[0]);

        JPanel root = new JPanel(new BorderLayout(16, 12));
        root.setBackground(Ui.PANEL);
        Ui.pad(root, 16, 18, 14, 18);

        // ---- launchpad ----
        pv = new PadView(App.app.model());
        pv.glide = true;
        pv.setColors(() -> player != null ? frames.get(playIdx).c : frames.get(cur).c);
        pv.setListener(new PadView.Listener() {
            public void down(int id, MouseEvent e) {
                if (e.getID() == MouseEvent.MOUSE_PRESSED) { dragErase = SwingUtilities.isRightMouseButton(e); pushUndo(); }
                paint(id, dragErase);
            }
        });
        pv.selected = center;
        pv.setDeco((g, id, r) -> {
            Led.Frame f = player != null ? frames.get(playIdx) : frames.get(cur);
            if (f.c[id] != Led.OFF_MARK) return;
            double k = r.getWidth() * 0.26;
            g.setColor(new Color(0xFF4F62));
            g.setStroke(new BasicStroke((float) Math.max(2, r.getWidth() * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(new java.awt.geom.Line2D.Double(r.getX() + k, r.getY() + k, r.getMaxX() - k, r.getMaxY() - k));
            g.draw(new java.awt.geom.Line2D.Double(r.getMaxX() - k, r.getY() + k, r.getX() + k, r.getMaxY() - k));
        });
        root.add(pv, BorderLayout.CENTER);

        // ---- sag panel ----
        JPanel side = Ui.col(0);
        side.setPreferredSize(new Dimension(268, 10));
        side.add(head("Araç"));
        ButtonGroup tg = new ButtonGroup();
        for (JToggleButton b : new JToggleButton[]{tPen, tErase, tOff, tFill}) tg.add(b);
        tPen.setSelected(true);
        tPen.addActionListener(e -> tool = Tool.PEN);
        tErase.addActionListener(e -> tool = Tool.ERASER);
        tFill.addActionListener(e -> tool = Tool.FILL);
        tOff.addActionListener(e -> tool = Tool.OFF);
        tErase.setToolTipText(Tr.t("Bu animasyonda koyduğun ışığı kaldırır (sağ tık da siler)"));
        tOff.setToolTipText(Tr.t("Söndür işareti koyar: o anda bu tuşta hangi ışık yanıyorsa (başka tuşun animasyonu bile olsa) söner"));
        tPen.setToolTipText(Tr.t("Tıkla ya da sürükle: boyar (sağ tık siler)"));
        tFill.setToolTipText(Tr.t("Tüm 8x8 alanı seçili renge boyar"));
        JPanel tools = new JPanel(new GridLayout(2, 2, 4, 4));
        tools.setOpaque(false);
        for (JToggleButton b : new JToggleButton[]{tPen, tErase, tOff, tFill}) {
            b.putClientProperty("FlatLaf.style", Ui.toggleStyle(6));
            b.setIconTextGap(4);
            tools.add(b);
        }
        tools.setMaximumSize(new Dimension(268, 76));
        tools.setAlignmentX(0);
        side.add(tools);
        side.add(Box.createVerticalStrut(14));
        side.add(head("Renk"));
        palette = new Pickers.PalettePanel(color, 22, 12, c -> { setColor(c); if (c == 0) tErase.doClick(); else if (tool == Tool.ERASER) tPen.doClick(); });
        palette.setAlignmentX(0);
        palette.setMaximumSize(palette.getPreferredSize());
        palette.setMinimumSize(palette.getPreferredSize());
        side.add(palette);
        side.add(Box.createVerticalStrut(6));
        JButton custom = Ui.button("Özel renk…", Ui.icon(Ui.I.PICK), e -> {
            Color c = JColorChooser.showDialog(this, Tr.t("Özel renk"), new Color(Palette.rgb(color == 0 ? 3 : color)));
            if (c != null) { setColor(Palette.fromRgb(c.getRGB())); if (tool == Tool.ERASER) tPen.doClick(); }
        });
        JPanel cr = Ui.row(8, custom, colorL);
        cr.setAlignmentX(0);
        side.add(cr);
        side.add(Box.createVerticalStrut(14));
        side.add(head("Hazır desen ekle"));
        JComboBox<String> tpl = new JComboBox<>(Tr.all(TEMPLATES));
        tpl.setAlignmentX(0);
        tpl.setMaximumSize(new Dimension(250, 34));
        side.add(tpl);
        side.add(Box.createVerticalStrut(6));
        JButton addTpl = Ui.button("Seçili renkle ekle", Ui.icon(Ui.I.PLUS), e -> addTemplate(tpl.getSelectedIndex()));
        addTpl.setToolTipText(Tr.t("Bu tuştan başlayan hazır kareler eklenir; sonra istediğin gibi değiştirebilirsin"));
        addTpl.setAlignmentX(0);
        side.add(addTpl);
        side.add(Box.createVerticalStrut(14));
        onion.setAlignmentX(0); clearEnd.setAlignmentX(0);
        onion.setOpaque(false); clearEnd.setOpaque(false);
        onion.addActionListener(e -> refresh());
        clearEnd.setToolTipText(Tr.t("Animasyon bitince yanık kalan tuşlar sönsün"));
        side.add(onion);
        side.add(clearEnd);
        root.add(side, BorderLayout.EAST);

        // ---- alt: kareler ----
        JPanel bottom = new JPanel(new BorderLayout(0, 8));
        bottom.setOpaque(false);
        strip.setOpaque(false);
        stripScroll = new JScrollPane(strip, ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        stripScroll.setBorder(null);
        stripScroll.setOpaque(false);
        stripScroll.getViewport().setOpaque(false);
        stripScroll.setPreferredSize(new Dimension(10, 122));
        stripScroll.getHorizontalScrollBar().setUnitIncrement(30);
        bottom.add(stripScroll, BorderLayout.CENTER);

        playBtn = Ui.primary("Oynat", Ui.icon(Ui.I.PLAY, 14, Ui.ON_ACCENT), e -> togglePlay());
        JButton add = Ui.button("Yeni kare", Ui.icon(Ui.I.PLUS), e -> { pushUndo(); frames.add(cur + 1, frames.get(cur).copy()); cur++; refresh(); });
        add.setToolTipText(Tr.t("Bu karenin kopyasını sonrasına ekler"));
        JButton blank = Ui.button("Boş kare", null, e -> {
            pushUndo();
            Led.Frame f = new Led.Frame(); f.ms = frames.get(cur).ms;
            frames.add(cur + 1, f); cur++; refresh();
        });
        JButton del = Ui.button("Sil", Ui.icon(Ui.I.TRASH, 15, Ui.RED), e -> {
            pushUndo();
            if (frames.size() == 1) frames.set(0, new Led.Frame()); else { frames.remove(cur); cur = Math.min(cur, frames.size() - 1); }
            refresh();
        });
        JButton left = Ui.ghost(null, Ui.icon(Ui.I.ARROW_L), e -> move(-1));
        left.setToolTipText(Tr.t("Kareyi sola taşı"));
        JButton right = Ui.ghost(null, Ui.icon(Ui.I.ARROW_R), e -> move(1));
        right.setToolTipText(Tr.t("Kareyi sağa taşı"));
        JButton clr = Ui.button("Temizle", Ui.icon(Ui.I.ERASER), e -> { pushUndo(); frames.set(cur, blankLike(frames.get(cur))); refresh(); });
        JButton und = Ui.ghost("Geri al", Ui.icon(Ui.I.RESTART), e -> undo());
        dur.setPreferredSize(new Dimension(84, 30));
        dur.addChangeListener(e -> { if (!syncing) { frames.get(cur).ms = (Integer) dur.getValue(); refreshStrip(); } });
        JButton all = Ui.ghost("Hepsine", null, e -> { pushUndo(); for (Led.Frame f : frames) f.ms = (Integer) dur.getValue(); refresh(); });
        all.setToolTipText(Tr.t("Bu süreyi bütün karelere uygula"));
        JPanel ctl = new JPanel(new BorderLayout());
        ctl.setOpaque(false);
        ctl.add(Ui.row(6, playBtn, add, blank, clr, del, left, right, und), BorderLayout.WEST);
        JPanel durP = Ui.row(6, frameL, Ui.label("Süre", 13, Font.PLAIN, Ui.SUB), dur, Ui.label("ms", 13, Font.PLAIN, Ui.SUB), all);
        // kendi satirinda: dar pencerede / uzun dillerde alta kayip kesilmesin
        durP.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        ctl.add(durP, BorderLayout.NORTH);
        JButton cancel = Ui.button("Vazgeç", null, e -> close(false));
        JButton save = Ui.primary("Kaydet", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> close(true));
        ctl.add(Ui.row(8, cancel, save), BorderLayout.EAST);
        bottom.add(ctl, BorderLayout.SOUTH);
        root.add(bottom, BorderLayout.SOUTH);

        JLabel help = Ui.label("Tıkla/sürükle: boya · Sağ tık: sil · Söndür: o tuştaki ışığı kapatan işaret · Launchpad'de bastığın tuş da boyanır · ← → kareler arası · Boşluk: oynat · Ctrl/Cmd+Z: geri al",
            12, Font.PLAIN, Ui.HINT);
        // uzun dillerde satir kesilmesin: pencere genisliginde alt satira kaysin
        help.setText("<html><div style='width:" + 820 + "px'>" + KeyDialog.esc(help.getText()) + "</div></html>");
        root.add(help, BorderLayout.NORTH);

        setContentPane(root);
        keys(root);
        setColor(color);
        refresh();

        eng.setInputOverride(new Midi.Listener() {
            public void midiPress(int id, int vel) { SwingUtilities.invokeLater(() -> { pushUndo(); paint(id, tool == Tool.ERASER); }); }
            public void midiRelease(int id) { }
        });
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { close(false); }
        });
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1200, 860);
        setLocationRelativeTo(owner);
    }

    JComponent head(String t) {
        JLabel l = Ui.label(t, 13, Font.BOLD, Ui.SUB);
        l.setAlignmentX(0);
        return Ui.pad(l, 0, 0, 6, 0);
    }

    void keys(JComponent root) {
        InputMap im = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = root.getActionMap();
        int mod = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), "sol");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), "sag");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "oynat");
        im.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, mod), "geri");
        am.put("sol", act(() -> { if (cur > 0) { cur--; refresh(); } }));
        am.put("sag", act(() -> { if (cur < frames.size() - 1) { cur++; refresh(); } }));
        am.put("oynat", act(this::togglePlay));
        am.put("geri", act(this::undo));
    }

    static Action act(Runnable r) { return new AbstractAction() { public void actionPerformed(ActionEvent e) { r.run(); } }; }

    void setColor(int c) {
        color = c;
        palette.select(Palette.isRgb(c) ? -1 : c);
        colorL.setIcon(Ui.swatch(c, 20));
        colorL.setText(c == 0 ? Tr.t("renk yok") : Palette.isRgb(c) ? String.format("#%06X", c & 0xFFFFFF) : Tr.f("renk %d", c));
    }

    void paint(int id, boolean erase) {
        if (player != null) togglePlay();
        Led.Frame f = frames.get(cur);
        if (!App.app.model().has(id)) return;
        if (tool == Tool.FILL && !erase) { for (int i = 0; i < 64; i++) f.c[i] = color; }
        else if (tool == Tool.FILL) { for (int i = 0; i < 64; i++) f.c[i] = 0; }
        else if (erase || tool == Tool.ERASER) f.c[id] = 0;
        else if (tool == Tool.OFF) f.c[id] = f.c[id] == Led.OFF_MARK ? 0 : Led.OFF_MARK;
        else f.c[id] = color;
        refreshStrip();
        pv.repaint();
    }

    void move(int d) {
        int t = cur + d;
        if (t < 0 || t >= frames.size()) return;
        pushUndo();
        Led.Frame f = frames.remove(cur);
        frames.add(t, f);
        cur = t;
        refresh();
    }

    static Led.Frame blankLike(Led.Frame f) { Led.Frame b = new Led.Frame(); b.ms = f.ms; return b; }

    void pushUndo() {
        List<Led.Frame> snap = new ArrayList<>();
        for (Led.Frame f : frames) snap.add(f.copy());
        undo.push(snap);
        while (undo.size() > 60) undo.removeLast();
    }

    void undo() {
        if (undo.isEmpty()) return;
        frames = undo.pop();
        cur = Math.min(cur, frames.size() - 1);
        refresh();
    }

    void refresh() {
        cur = Math.max(0, Math.min(cur, frames.size() - 1));
        pv.ghost = onion.isSelected() && cur > 0 ? frames.get(cur - 1).c : null;
        syncing = true;
        dur.setValue(frames.get(cur).ms);
        syncing = false;
        frameL.setText(Tr.f("Kare %d / %d", cur + 1, frames.size()));
        eng.setLedOverride(frames.get(cur).c);
        refreshStrip();
        pv.repaint();
    }

    void refreshStrip() {
        strip.removeAll();
        for (int i = 0; i < frames.size(); i++) strip.add(new Thumb(i));
        strip.revalidate();
        strip.repaint();
        SwingUtilities.invokeLater(() -> {
            if (cur < strip.getComponentCount()) strip.scrollRectToVisible(strip.getComponent(cur).getBounds());
        });
    }

    final class Thumb extends JComponent {
        final int i;

        Thumb(int i) {
            this.i = i;
            setPreferredSize(new Dimension(86, 108));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (player != null) togglePlay(); cur = Thumb.this.i; refresh(); }
            });
        }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            boolean sel = i == cur, pl = player != null && i == playIdx;
            g.setColor(sel ? Ui.SEL : Ui.CARD);
            g.fill(new RoundRectangle2D.Double(0, 0, 86, 86, 12, 12));
            if (sel || pl) {
                g.setColor(pl ? Ui.MINT : Ui.ACCENT);
                g.setStroke(new BasicStroke(2f));
                g.draw(new RoundRectangle2D.Double(1, 1, 84, 84, 12, 12));
            }
            Led.Frame f = frames.get(i);
            double s = 70 / 8.0;
            for (int k = 0; k < 64; k++) {
                int c = f.c[k];
                g.setColor(c == Led.OFF_MARK ? new Color(0x5A2A33) : c == 0 ? new Color(0x2A2E38) : new Color(Palette.rgb(c)));
                g.fill(new RoundRectangle2D.Double(8 + (k % 8) * s + 0.8, 8 + (k / 8) * s + 0.8, s - 1.6, s - 1.6, 2.5, 2.5));
            }
            g.setFont(Ui.font(Font.PLAIN, 11));
            g.setColor(sel ? Ui.ACCENT : Ui.SUB);
            String t = (i + 1) + " · " + f.ms + "ms";
            g.drawString(t, (86 - g.getFontMetrics().stringWidth(t)) / 2f, 102);
            g.dispose();
        }
    }

    void togglePlay() {
        if (player != null) {
            player.stop();
            player = null;
            playBtn.setText(Tr.t("Oynat"));
            playBtn.setIcon(Ui.icon(Ui.I.PLAY, 14, Ui.ON_ACCENT));
            refresh();
            return;
        }
        playIdx = 0;
        player = new Timer(frames.get(0).ms, null);
        player.addActionListener(e -> {
            playIdx = (playIdx + 1) % frames.size();
            player.setDelay(Math.max(10, frames.get(playIdx).ms));
            eng.setLedOverride(frames.get(playIdx).c);
            pv.repaint();
            strip.repaint();
        });
        player.setRepeats(true);
        player.start();
        eng.setLedOverride(frames.get(0).c);
        playBtn.setText(Tr.t("Durdur"));
        playBtn.setIcon(Ui.icon(Ui.I.STOP, 14, Ui.ON_ACCENT));
        pv.repaint();
    }

    void close(boolean save) {
        if (player != null) { player.stop(); player = null; }
        eng.setLedOverride(null);
        eng.setInputOverride(null);
        if (save) {
            Led.Anim a = new Led.Anim();
            a.loop = src.loop;
            a.withSound = src.withSound;
            a.cmds = Led.fromFrames(frames, clearEnd.isSelected());
            onSave.accept(a);
        }
        dispose();
    }

    // ================= hazir desenler =================

    static final String[] TEMPLATES = {"Yanıp sön", "Halka dalgası", "Artı dalgası", "Çapraz dalga", "Satır ve sütun",
        "Ekran flaşı", "Yağmur", "Gökkuşağı halka", "Kıvılcım", "Soldan sağa süpürme"};

    void addTemplate(int k) {
        pushUndo();
        int c = color == 0 ? 3 : color;
        List<Led.Frame> gen = template(k, center, c);
        boolean replace = frames.size() == 1 && frames.get(0).empty();
        if (replace) { frames.clear(); frames.addAll(gen); cur = 0; }
        else { frames.addAll(cur + 1, gen); cur = cur + 1; }
        refresh();
    }

    static List<Led.Frame> template(int k, int center, int c) {
        List<Led.Frame> out = new ArrayList<>();
        int cr = center / 8, cc = center % 8;
        int[] rainbow = {5, 9, 13, 17, 21, 37, 45, 49, 53};
        switch (k) {
            case 0 -> { for (int i = 0; i < 3; i++) { out.add(frame(80, center, c)); out.add(frame(80)); } }
            case 1, 2, 3, 7 -> {
                for (int r = 0; r < 8; r++) {
                    Led.Frame f = new Led.Frame();
                    f.ms = 45;
                    boolean any = false;
                    for (int i = 0; i < 64; i++) {
                        int dr = Math.abs(i / 8 - cr), dc = Math.abs(i % 8 - cc);
                        boolean on = switch (k) {
                            case 1, 7 -> Math.max(dr, dc) == r;
                            case 2 -> (dr == 0 && dc == r) || (dc == 0 && dr == r);
                            default -> dr == dc && dr == r;
                        };
                        if (on) { f.c[i] = k == 7 ? rainbow[r % rainbow.length] : c; any = true; }
                    }
                    if (!any) break;
                    out.add(f);
                }
                out.add(frame(45));
            }
            case 4 -> {
                Led.Frame f = new Led.Frame();
                f.ms = 120;
                for (int i = 0; i < 8; i++) { f.c[cr * 8 + i] = c; f.c[i * 8 + cc] = c; }
                out.add(f);
                out.add(frame(60));
            }
            case 5 -> {
                Led.Frame f = new Led.Frame();
                f.ms = 70;
                for (int i = 0; i < 64; i++) f.c[i] = c;
                out.add(f);
                out.add(frame(60));
            }
            case 6 -> {
                Random r = new Random(center * 31L + 7);
                int[] drops = new int[5], col = new int[5];
                for (int i = 0; i < 5; i++) { col[i] = r.nextInt(8); drops[i] = -r.nextInt(5); }
                for (int t = 0; t < 13; t++) {
                    Led.Frame f = new Led.Frame();
                    f.ms = 55;
                    for (int i = 0; i < 5; i++) {
                        int y = drops[i] + t;
                        if (y >= 0 && y < 8) f.c[y * 8 + col[i]] = c;
                        if (y - 1 >= 0 && y - 1 < 8) f.c[(y - 1) * 8 + col[i]] = Engine.dim(c, 0.35);
                    }
                    out.add(f);
                }
                out.add(frame(40));
            }
            case 8 -> {
                Random r = new Random(center * 17L + 3);
                for (int t = 0; t < 6; t++) {
                    Led.Frame f = new Led.Frame();
                    f.ms = 50;
                    for (int n = 0; n < 6 - t; n++) {
                        int rr = cr + r.nextInt(5) - 2, ccc = cc + r.nextInt(5) - 2;
                        if (rr >= 0 && rr < 8 && ccc >= 0 && ccc < 8) f.c[rr * 8 + ccc] = n % 2 == 0 ? c : 3;
                    }
                    out.add(f);
                }
                out.add(frame(40));
            }
            default -> {
                for (int x = 0; x < 8; x++) {
                    Led.Frame f = new Led.Frame();
                    f.ms = 40;
                    for (int y = 0; y < 8; y++) { f.c[y * 8 + x] = c; if (x > 0) f.c[y * 8 + x - 1] = Engine.dim(c, 0.35); }
                    out.add(f);
                }
                out.add(frame(40));
            }
        }
        return out;
    }

    static Led.Frame frame(int ms, int... idColor) {
        Led.Frame f = new Led.Frame();
        f.ms = ms;
        for (int i = 0; i + 1 < idColor.length; i += 2) f.c[idColor[i]] = idColor[i + 1];
        return f;
    }
}
