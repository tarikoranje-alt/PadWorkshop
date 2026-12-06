package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** Renk paleti, renk secme penceresi ve ses secme penceresi. */
final class Pickers {
    private Pickers() { }

    /** 128 renkli Launchpad paleti (0 = kapali). */
    static final class PalettePanel extends JComponent {
        int selected;
        IntConsumer onPick;
        final int cols, rows, sz;
        private int hover = -1;

        PalettePanel(int selected, int sz, int cols, IntConsumer onPick) {
            this.selected = selected; this.sz = sz; this.cols = cols; this.onPick = onPick;
            this.rows = (128 + cols - 1) / cols;
            setPreferredSize(new Dimension(cols * sz, rows * sz));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    int i = at(e.getPoint());
                    if (i < 0) return;
                    PalettePanel.this.selected = i;
                    repaint();
                    if (PalettePanel.this.onPick != null) PalettePanel.this.onPick.accept(i);
                }
                @Override public void mouseMoved(MouseEvent e) { hover = at(e.getPoint()); repaint(); }
                @Override public void mouseExited(MouseEvent e) { hover = -1; repaint(); }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        /** Sira: renkler koyudan parlaga dogru gruplu; 0 (sil) ilk kutu. */
        int at(Point p) {
            int c = p.x / sz, r = p.y / sz;
            if (c < 0 || c >= cols || r < 0 || r >= rows) return -1;
            int i = r * cols + c;
            return i < 128 ? i : -1;
        }

        void select(int c) { selected = c; repaint(); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            for (int i = 0; i < 128; i++) {
                int x = (i % cols) * sz, y = (i / cols) * sz;
                RoundRectangle2D r = new RoundRectangle2D.Double(x + 2, y + 2, sz - 4, sz - 4, 6, 6);
                if (i == 0) {
                    g.setColor(new Color(0x22262F));
                    g.fill(r);
                    g.setColor(Ui.RED);
                    g.setStroke(new BasicStroke(2f));
                    g.draw(new Line2D.Double(x + 6, y + 6, x + sz - 6, y + sz - 6));
                } else {
                    g.setColor(new Color(Palette.rgb(i)));
                    g.fill(r);
                }
                if (i == selected || i == hover) {
                    g.setColor(i == selected ? Color.WHITE : new Color(255, 255, 255, 120));
                    g.setStroke(new BasicStroke(2f));
                    g.draw(new RoundRectangle2D.Double(x + 1, y + 1, sz - 2, sz - 2, 7, 7));
                }
            }
            if (Palette.isRgb(selected)) { /* ozel renk secili: kutu isaretlenmez */ }
            g.dispose();
        }
    }

    /** Kucuk renk secme penceresi. Dondurur: renk ya da -1 (vazgecildi). */
    static int pickColor(Component parent, String title, int initial) {
        JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent), title, Dialog.ModalityType.APPLICATION_MODAL);
        int[] res = {-1};
        PalettePanel pp = new PalettePanel(Palette.isRgb(initial) ? -1 : initial, 30, 16, c -> { res[0] = c; d.dispose(); });
        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setBackground(Ui.PANEL);
        Ui.pad(p, 18, 18, 16, 18);
        p.add(Ui.label("Bir renge tıkla (kırmızı çizgili kutu = renk yok)", 13, Font.PLAIN, Ui.SUB), BorderLayout.NORTH);
        p.add(pp, BorderLayout.CENTER);
        JButton custom = Ui.button("Özel renk…", Ui.icon(Ui.I.PICK), e -> {
            Color c = JColorChooser.showDialog(d, Tr.t("Özel renk"), initial != 0 ? new Color(Palette.rgb(initial)) : Color.CYAN);
            if (c != null) { res[0] = Palette.fromRgb(c.getRGB()); d.dispose(); }
        });
        p.add(Ui.row(8, custom, Ui.button("Vazgeç", null, e -> d.dispose())), BorderLayout.SOUTH);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        return res[0];
    }

    // ================= ses secici =================

    static String ascii(String s) {
        return s.replace('ı', 'i').replace('İ', 'I').replace('ş', 's').replace('Ş', 'S').replace('ğ', 'g').replace('Ğ', 'G')
            .replace('ü', 'u').replace('Ü', 'U').replace('ö', 'o').replace('Ö', 'O').replace('ç', 'c').replace('Ç', 'C')
            .replaceAll("\\s+", "_");
    }

    record Choice(File file, String nameInProject) {}

    /** Hazir seslerden ya da projedeki seslerden secim. Bos liste = vazgecildi. */
    static List<Choice> pickSound(Component parent, Pack pack, boolean projectOnly) { return pickSound(parent, pack, projectOnly, null); }

    /** startCat: acilista secili gelecek kategori (ornegin "Ritim döngüleri"). */
    static List<Choice> pickSound(Component parent, Pack pack, boolean projectOnly, String startCat) {
        JDialog d = new JDialog(SwingUtilities.getWindowAncestor(parent), Tr.t(projectOnly ? "Projedeki sesler" : "Hazır sesler"),
            Dialog.ModalityType.APPLICATION_MODAL);
        Audio au = Audio.get();
        List<Choice> result = new ArrayList<>();

        DefaultListModel<String> cats = new DefaultListModel<>();
        Map<String, List<File>> lib = projectOnly ? Map.of() : SoundLib.list();
        if (!projectOnly) for (String c : lib.keySet()) cats.addElement(c);
        File[] ps = pack.soundsDir().listFiles(f -> f.isFile() && !f.getName().startsWith("."));
        List<File> proj = new ArrayList<>(ps == null ? List.of() : List.of(ps));
        proj.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        String projCat = "Bu projedeki sesler";
        if (!proj.isEmpty() || projectOnly) cats.addElement(projCat);

        JList<String> catList = new JList<>(cats);
        catList.setFont(Ui.font(Font.PLAIN, 14));
        catList.setFixedCellHeight(32);
        catList.setCellRenderer(new DefaultListCellRenderer() {      // kategori adlari diskte Turkce, ekranda cevrilir
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                return super.getListCellRendererComponent(l, Tr.t((String) v), i, s, f);
            }
        });
        DefaultListModel<File> files = new DefaultListModel<>();
        JList<File> fileList = new JList<>(files);
        fileList.setFixedCellHeight(30);
        fileList.setFont(Ui.font(Font.PLAIN, 14));
        fileList.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                super.getListCellRendererComponent(l, v, i, s, f);
                File x = (File) v;
                boolean inProj = x.getParentFile().equals(pack.soundsDir());
                setText("  " + (inProj ? x.getName() : SoundLib.display(x)));
                setIcon(Ui.icon(Ui.I.MUSIC, 14, Ui.SUB));
                return this;
            }
        });
        catList.addListSelectionListener(e -> {
            String c = catList.getSelectedValue();
            files.clear();
            if (c == null) return;
            for (File f : c.equals(projCat) ? proj : lib.getOrDefault(c, List.of())) files.addElement(f);
        });
        fileList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            File f = fileList.getSelectedValue();
            if (f == null) return;
            new Thread(() -> { Audio.Sample s = au.load(f); au.stop("onizleme"); au.play(s, 1, "onizleme"); }).start();
        });
        if (!cats.isEmpty()) catList.setSelectedIndex(startCat != null && cats.contains(startCat) ? cats.indexOf(startCat) : 0);

        Runnable choose = () -> {
            String c = catList.getSelectedValue();
            for (File f : fileList.getSelectedValuesList()) {
                boolean inProj = c != null && c.equals(projCat);
                result.add(new Choice(f, inProj ? f.getName() : ascii(c) + "_" + f.getName()));
            }
            d.dispose();
        };
        fileList.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) choose.run(); }
        });

        JScrollPane a = new JScrollPane(catList), b = new JScrollPane(fileList);
        a.setPreferredSize(new Dimension(220, 380));
        b.setPreferredSize(new Dimension(340, 380));
        JPanel center = new JPanel(new BorderLayout(12, 0));
        center.setOpaque(false);
        center.add(a, BorderLayout.WEST);
        center.add(b, BorderLayout.CENTER);

        JPanel p = new JPanel(new BorderLayout(0, 12));
        p.setBackground(Ui.PANEL);
        Ui.pad(p, 18, 18, 16, 18);
        p.add(Ui.label("Bir sese tıkla, dinle. Beğendiysen Seç'e bas (Cmd/Ctrl ile birden fazla seçebilirsin).", 13, Font.PLAIN, Ui.SUB), BorderLayout.NORTH);
        p.add(center, BorderLayout.CENTER);
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        btns.add(Ui.button("Vazgeç", null, e -> d.dispose()));
        btns.add(Ui.primary("Seç", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> choose.run()));
        p.add(btns, BorderLayout.SOUTH);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(parent);
        d.setVisible(true);
        au.stop("onizleme");
        return result;
    }
}
