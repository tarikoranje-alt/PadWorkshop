package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.dnd.*;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Ana ekran: yuklenen ve yapilan sarkilar, ZIP yukle, yeni proje. */
public final class HomeScreen extends JPanel implements App.Screen {
    private final JPanel tiles = new TilePanel();

    /** Kart alani her zaman pencere genisligine uyar: sigmayan kartlar alt satira iner (sagda gizli kalmaz). */
    static final class TilePanel extends JPanel implements Scrollable {
        TilePanel() { super(new Tiles(300, 18)); }

        public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }

        public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 24; }

        public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return Math.max(24, r.height - 40); }

        public boolean getScrollableTracksViewportWidth() { return true; }

        public boolean getScrollableTracksViewportHeight() { return false; }

        @Override public void setBounds(int x, int y, int w, int h) {
            boolean changed = w != getWidth();
            super.setBounds(x, y, w, h);
            if (changed) SwingUtilities.invokeLater(this::revalidate);     // genislik degisti: satir sayisi (yukseklik) yeniden hesaplansin
        }
    }
    private final JLabel status = new JLabel();
    private final JButton modelBtn;

    public HomeScreen() {
        super(new BorderLayout());
        setBackground(Ui.BG);

        // ---- ust ----
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        Ui.pad(head, 26, 40, 8, 40);
        JLabel logo = Ui.label(App.NAME, 30, Font.BOLD, Ui.TEXT);
        logo.setIcon(new LogoIcon(30));
        logo.setIconTextGap(14);
        head.add(logo, BorderLayout.WEST);
        modelBtn = Ui.button("", Ui.icon(Ui.I.PICK), e -> App.app.show(new ModelScreen(false)));
        modelBtn.setToolTipText(Tr.t("Launchpad modelini değiştir"));
        JButton gear = Ui.ghost(null, Ui.icon(Ui.I.GEAR, 18, Ui.TEXT), e -> SettingsDialog.open());
        gear.setToolTipText(Tr.t("Ayarlar: tema, ekran boyutu, MIDI aygıtı"));
        JButton look = Ui.ghost("Tema", Ui.icon(Ui.I.BRUSH, 16, Ui.ACCENT), e -> SettingsDialog.open());
        look.setToolTipText(Tr.t("Tema ve yazı boyutu"));
        status.setFont(Ui.font(Font.PLAIN, 13));
        head.add(Ui.row(10, status, modelBtn, look, gear), BorderLayout.EAST);

        JPanel actions = new JPanel(new BorderLayout());
        actions.setOpaque(false);
        Ui.pad(actions, 18, 40, 10, 40);
        JLabel h = Ui.label("Şarkıların", 20, Font.BOLD, Ui.TEXT);
        actions.add(h, BorderLayout.WEST);
        actions.add(Ui.row(10,
            Ui.button("ZIP yükle", Ui.icon(Ui.I.ZIP), e -> pickZip()),
            Ui.primary("Yeni proje", Ui.icon(Ui.I.PLUS, 16, Ui.ON_ACCENT), e -> newProject())), BorderLayout.EAST);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(head, BorderLayout.NORTH);
        north.add(actions, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        tiles.setOpaque(false);
        Ui.pad(tiles, 6, 40, 40, 40);
        JScrollPane sp = new JScrollPane(tiles);
        sp.setBorder(null);
        sp.getViewport().setOpaque(false);
        sp.setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(24);
        add(sp, BorderLayout.CENTER);

        new DropTarget(this, new DropTargetAdapter() {
            @Override public void drop(DropTargetDropEvent e) {
                try {
                    e.acceptDrop(DnDConstants.ACTION_COPY);
                    @SuppressWarnings("unchecked")
                    List<File> fs = (List<File>) e.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
                    for (File f : fs) if (f.getName().toLowerCase().endsWith(".zip")) importZip(f);
                } catch (Exception ex) { App.app.toast("Bırakılan dosya okunamadı"); }
            }
        });
        reload();
        refresh();
    }

    @Override public void refresh() {
        Midi m = App.app.engine.midi;
        Model md = App.app.model();
        modelBtn.setText(md.name);
        if (m.connected()) {
            status.setText(Tr.t("● Launchpad bağlı"));
            status.setForeground(Ui.MINT);
            status.setToolTipText(m.deviceName());
        } else {
            status.setText(Tr.t("○ Launchpad bağlı değil"));
            status.setForeground(Ui.SUB);
            status.setToolTipText(Tr.t("Takınca kendiliğinden bağlanır. Ekranda fareyle de çalabilirsin."));
        }
    }

    void reload() {
        tiles.removeAll();
        File[] dirs = App.projectsDir().listFiles(f -> f.isDirectory() && !f.getName().startsWith("."));
        List<File> l = new ArrayList<>(dirs == null ? List.of() : Arrays.asList(dirs));
        l.sort(Comparator.comparingLong(File::lastModified).reversed());
        int n = 0;
        for (File d : l) {
            try { tiles.add(new SongCard(Pack.peek(d))); n++; } catch (Exception ignored) { }
        }
        if (n == 0) {
            Ui.Card empty = new Ui.Card(new BorderLayout()).bg(Ui.PANEL);
            JLabel a = Ui.label("<html><div style='text-align:center'><b style='font-size:15pt'>Henüz şarkın yok</b><br><br>"
                + "Hazır bir Launchpad paketi (.zip) varsa buraya sürükle bırak<br>ya da <b>ZIP yükle</b>'ye bas.<br><br>"
                + "Kendi şarkını yapmak için <b>Yeni proje</b>.</div></html>", 14, Font.PLAIN, Ui.SUB);
            a.setHorizontalAlignment(SwingConstants.CENTER);
            empty.add(Ui.pad(a, 40, 30, 40, 30));
            empty.putClientProperty("wide", true);
            tiles.add(empty);
        }
        tiles.revalidate();
        tiles.repaint();
    }

    void pickZip() {
        File[] fs = App.chooseFiles("Launchpad paketi (.zip) seç", true, ".zip");
        for (File f : fs) importZip(f);
    }

    void importZip(File zip) {
        App.app.toast(Tr.f("Yükleniyor: %s", zip.getName()));
        new SwingWorker<File, Void>() {
            @Override protected File doInBackground() throws Exception { return Pack.importZip(zip, App.projectsDir()); }

            @Override protected void done() {
                try {
                    File d = get();
                    reload();
                    App.app.toast(Tr.f("Yüklendi: %s", Pack.peek(d).title));
                } catch (Exception e) {
                    App.app.error("ZIP yüklenemedi", e);
                }
            }
        }.execute();
    }

    void newProject() {
        JDialog d = new JDialog(App.app.frame, Tr.t("Yeni proje"), true);
        JPanel p = Ui.col(0);
        p.setBackground(Ui.PANEL);
        p.setOpaque(true);
        Ui.pad(p, 20, 22, 18, 22);
        JTextField name = new JTextField(26);
        name.putClientProperty("JTextField.placeholderText", Tr.t("Örn: İlk şarkım"));
        p.add(SettingsDialog.labeled("Şarkının adı", name));
        p.add(Box.createVerticalStrut(14));
        File[] song = {null};
        JLabel songL = Ui.label("Seçilmedi (sonra da ekleyebilirsin)", 13, Font.PLAIN, Ui.SUB);
        JButton pick = Ui.button("Şarkı dosyası seç…", Ui.icon(Ui.I.MUSIC), e -> {
            File[] fs = App.chooseFiles("Şarkı dosyası seç (mp3, wav, ogg…)", false, SongDialogs.AUDIO);
            if (fs.length > 0) {
                song[0] = fs[0];
                songL.setText(fs[0].getName());
                songL.setForeground(Ui.MINT);
                if (name.getText().isBlank()) name.setText(fs[0].getName().replaceFirst("\\.[^.]+$", ""));
            }
        });
        JLabel h = Ui.label("<html>İsteğe bağlı: bir şarkı eklersen onu parça parça tuşlara verebilirsin<br>"
            + "(ya da tek tuşla bütün şarkıyı otomatik dağıtabilirsin).</html>", 12, Font.PLAIN, Ui.SUB);
        JPanel sr = Ui.row(10, pick, songL);
        for (JComponent c : new JComponent[]{sr, h}) { c.setAlignmentX(0); p.add(c); p.add(Box.createVerticalStrut(6)); }
        p.add(Box.createVerticalStrut(12));
        JButton ok = Ui.primary("Oluştur", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), null);
        JPanel btns = Ui.row(8, Ui.button("Vazgeç", null, e -> d.dispose()), ok);
        btns.setAlignmentX(0);
        p.add(btns);
        ok.addActionListener(e -> {
            String n = name.getText().trim();
            if (n.isEmpty()) { name.requestFocus(); return; }
            try {
                Pack pk = new Pack(Pack.uniqueDir(App.projectsDir(), n));
                pk.title = n;
                pk.producer = System.getProperty("user.name", "");
                pk.save();
                d.dispose();
                if (song[0] != null) SongDialogs.setSong(pk, song[0], null);
                App.app.showEdit(pk);
            } catch (Exception ex) {
                App.app.error("Proje oluşturulamadı", ex);
            }
        });
        d.getRootPane().setDefaultButton(ok);
        d.setContentPane(p);
        d.pack();
        d.setLocationRelativeTo(App.app.frame);
        d.setVisible(true);
    }

    // ================= sarki karti =================

    final class SongCard extends Ui.Card {
        SongCard(Pack p) {
            super(new BorderLayout());
            bg(Ui.CARD);
            JComponent art = new Art(p.title);
            art.setPreferredSize(new Dimension(10, 118));
            add(art, BorderLayout.NORTH);

            JPanel txt = Ui.col(0);
            Ui.pad(txt, 12, 16, 6, 16);
            JLabel t = Ui.label(p.title, 17, Font.BOLD, Ui.TEXT);
            JLabel pr = Ui.label(p.producer.isBlank() ? " " : p.producer, 13, Font.PLAIN, Ui.SUB);
            String st = Tr.f("%d zincir · %d ses · %d ışık", p.chains, p.peekSounds, p.peekLeds) + (p.peekAuto ? " · " + Tr.t("otomatik çalma") : "");
            JLabel s = Ui.label(st, 12, Font.PLAIN, Ui.HINT);
            for (JLabel l : new JLabel[]{t, pr, s}) { l.setAlignmentX(0); txt.add(l); }
            txt.add(Box.createVerticalStrut(2));
            add(txt, BorderLayout.CENTER);

            JButton play = Ui.primary("Çal", Ui.icon(Ui.I.PLAY, 14, Ui.ON_ACCENT), e -> App.app.openPack(p.dir, false));
            JButton edit = Ui.button("Düzenle", Ui.icon(Ui.I.EDIT, 15, Ui.TEXT), e -> App.app.openPack(p.dir, true));
            JButton more = Ui.ghost(null, Ui.icon(Ui.I.LIST, 16, Ui.SUB), null);
            more.setToolTipText(Tr.t("Diğer: dışa aktar, klasör, ad değiştir, sil"));
            more.addActionListener(e -> menu(p).show(more, 0, more.getHeight()));
            JButton del = Ui.ghost(null, Ui.icon(Ui.I.TRASH, 16, Ui.RED), e -> { if (deleteProject(p.dir, p.title)) reload(); });
            del.setToolTipText(Tr.t("Projeyi sil"));
            // tek satir: dugmeler asla alt satira kaymasin
            JPanel b = new JPanel();
            b.setLayout(new BoxLayout(b, BoxLayout.X_AXIS));
            b.setOpaque(false);
            b.add(play);
            b.add(Box.createHorizontalStrut(8));
            b.add(edit);
            b.add(Box.createHorizontalGlue());
            b.add(del);
            b.add(more);
            // karta sag tik: ayni menu
            java.awt.event.MouseAdapter rc = new java.awt.event.MouseAdapter() {
                @Override public void mousePressed(java.awt.event.MouseEvent e) { pop(e); }
                @Override public void mouseReleased(java.awt.event.MouseEvent e) { pop(e); }
                void pop(java.awt.event.MouseEvent e) {
                    if (e.isPopupTrigger()) menu(p).show(e.getComponent(), e.getX(), e.getY());
                }
            };
            addMouseListener(rc);
            art.addMouseListener(rc);
            add(Ui.pad(b, 4, 12, 14, 12), BorderLayout.SOUTH);
        }

        JPopupMenu menu(Pack p) {
            JPopupMenu m = new JPopupMenu();
            JMenuItem ex = new JMenuItem(Tr.t("ZIP olarak dışa aktar"), Ui.icon(Ui.I.EXPORT));
            ex.addActionListener(e -> export(p));
            JMenuItem fo = new JMenuItem(Tr.t("Klasörünü aç"), Ui.icon(Ui.I.FOLDER));
            fo.addActionListener(e -> App.openFile(p.dir));
            JMenuItem rn = new JMenuItem(Tr.t("Adını değiştir"), Ui.icon(Ui.I.EDIT));
            rn.addActionListener(e -> rename(p));
            JMenuItem del = new JMenuItem(Tr.t("Sil"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            del.addActionListener(e -> { if (deleteProject(p.dir, p.title)) reload(); });
            m.add(ex); m.add(fo); m.add(rn); m.addSeparator(); m.add(del);
            return m;
        }
    }

    /** Sorar, sonra siler (Mac'te cop kutusuna atar). true = silindi. */
    static boolean deleteProject(java.io.File dir, String title) {
        boolean trash = Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.MOVE_TO_TRASH);
        Object[] opts = Tr.all("Sil", "Vazgeç");
        int ok = JOptionPane.showOptionDialog(App.app.frame,
            Tr.f("\"%s\" silinsin mi?", title) + "\n" + Tr.t(trash ? "Çöp kutusuna gider, oradan geri alabilirsin." : "Bu geri alınamaz: sesleri, ışıkları ve kayıtları da silinir."),
            Tr.t("Projeyi sil"), JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, opts, opts[1]);
        if (ok != 0) return false;
        if (App.app.engine.pack() != null && App.app.engine.pack().dir.equals(dir)) App.app.engine.close();
        boolean done = trash && Desktop.getDesktop().moveToTrash(dir);
        if (!done) Pack.deleteTree(dir);
        if (dir.exists()) { App.app.toast(Tr.f("Silinemedi: %s", dir.getName())); return false; }
        App.app.toast(Tr.f("\"%s\" silindi", title));
        return true;
    }

    void rename(Pack peek) {
        String n = (String) JOptionPane.showInputDialog(App.app.frame, Tr.t("Yeni ad:"), Tr.t("Adını değiştir"), JOptionPane.PLAIN_MESSAGE, null, null, peek.title);
        if (n == null || n.isBlank()) return;
        try { Pack p = Pack.load(peek.dir); p.title = n.trim(); p.save(); reload(); }
        catch (Exception e) { App.app.error("Değiştirilemedi", e); }
    }

    static void export(Pack peek) {
        File out = App.chooseSave("ZIP olarak kaydet", peek.title + ".zip");
        if (out == null) return;
        if (!out.getName().toLowerCase().endsWith(".zip")) out = new File(out.getParentFile(), out.getName() + ".zip");
        File o = out;
        new SwingWorker<Void, Void>() {
            @Override protected Void doInBackground() throws Exception { Pack.load(peek.dir).exportZip(o); return null; }

            @Override protected void done() {
                try { get(); App.app.toast(Tr.f("Kaydedildi: %s", o.getName())); } catch (Exception e) { App.app.error("Dışa aktarılamadı", e); }
            }
        }.execute();
    }

    /** Karttaki renkli desen (sarki adindan uretilir). */
    static final class Art extends JComponent {
        final int seed;

        Art(String t) { seed = t.hashCode(); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            int w = getWidth(), h = getHeight();
            java.awt.geom.Area clip = new java.awt.geom.Area(new RoundRectangle2D.Double(0, 0, w, h + 20, 18, 18));
            clip.intersect(new java.awt.geom.Area(new Rectangle(0, 0, w, h)));     // desen yazinin ustune tasmasin
            g.setClip(clip);
            g.setColor(Ui.mixC(Ui.CARD, Color.BLACK, 0.3));
            g.fillRect(0, 0, w, h);
            java.util.Random r = new java.util.Random(seed);
            int[] pal = {5, 9, 13, 21, 33, 37, 45, 49, 53, 57, 96, 41};
            int a = pal[r.nextInt(pal.length)], b = pal[r.nextInt(pal.length)];
            int mode = r.nextInt(3);
            double cs = Math.max(w / 16.0, h / 6.0);
            for (int y = 0; y * cs < h; y++)
                for (int x = 0; x * cs < w; x++) {
                    double v = switch (mode) {
                        case 0 -> Math.sin(x * 0.7 + y * 0.5);
                        case 1 -> Math.cos(Math.hypot(x - 8, y - 3) * 0.9);
                        default -> Math.sin(x * 0.45) * Math.cos(y * 0.9);
                    };
                    int c = v > 0.55 ? a : v < -0.6 ? b : 0;
                    double pad = cs * 0.1;
                    g.setColor(c == 0 ? Ui.PAD2 : new Color(Palette.rgb(c)));
                    g.fill(new RoundRectangle2D.Double(x * cs + pad, y * cs + pad, cs - 2 * pad, cs - 2 * pad, cs * 0.25, cs * 0.25));
                }
            g.setPaint(new GradientPaint(0, h * 0.4f, new Color(Ui.CARD.getRed(), Ui.CARD.getGreen(), Ui.CARD.getBlue(), 0), 0, h, Ui.CARD));
            g.fillRect(0, 0, w, h);
            g.dispose();
        }
    }

    /** Uygulama logosu: 2x2 pad. */
    static final class LogoIcon implements Icon {
        final int s;

        LogoIcon(int s) { this.s = s; }

        public int getIconWidth() { return s; }

        public int getIconHeight() { return s; }

        public void paintIcon(Component c, Graphics g0, int x, int y) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            Color[] cs = {Ui.ACCENT, Ui.MINT, new Color(0xFF5A8A), new Color(0x7C8CFF)};
            double q = s / 2.0, p = s * 0.06;
            for (int i = 0; i < 4; i++)
                { g.setColor(cs[i]); g.fill(new RoundRectangle2D.Double(x + (i % 2) * q + p, y + (i / 2) * q + p, q - 2 * p, q - 2 * p, s * 0.18, s * 0.18)); }
            g.dispose();
        }
    }

    /** Sabit genislikli kartlari satir satir dizen yerlesim. */
    static final class Tiles implements LayoutManager {
        final int w, gap;

        Tiles(int w, int gap) { this.w = w; this.gap = gap; }

        public void addLayoutComponent(String n, Component c) { }

        public void removeLayoutComponent(Component c) { }

        int cols(Container p) {
            Insets in = p.getInsets();
            int pw = p.getWidth() > 0 ? p.getWidth() : p.getParent() != null ? p.getParent().getWidth() : 0;
            int avail = Math.max(w, pw - in.left - in.right);
            return Math.max(1, (avail + gap) / (w + gap));
        }

        public Dimension preferredLayoutSize(Container p) {
            Insets in = p.getInsets();
            int cols = cols(p), y = 0, rowH = 0, i = 0;
            for (Component c : p.getComponents()) {
                boolean wide = c instanceof JComponent j && j.getClientProperty("wide") != null;
                int h = c.getPreferredSize().height;
                if (wide) { if (i % cols != 0) { y += rowH + gap; rowH = 0; i = 0; } y += h + gap; continue; }
                rowH = Math.max(rowH, h);
                if (++i % cols == 0) { y += rowH + gap; rowH = 0; }
            }
            y += rowH;
            return new Dimension(cols * (w + gap) + in.left + in.right, y + in.top + in.bottom);
        }

        public Dimension minimumLayoutSize(Container p) { return new Dimension(w, 100); }

        public void layoutContainer(Container p) {
            Insets in = p.getInsets();
            int cols = cols(p);
            int avail = p.getWidth() - in.left - in.right;
            int cw = (avail - gap * (cols - 1)) / cols;
            int x = 0, y = in.top, rowH = 0, i = 0;
            for (Component c : p.getComponents()) {
                boolean wide = c instanceof JComponent j && j.getClientProperty("wide") != null;
                int h = c.getPreferredSize().height;
                if (wide) { c.setBounds(in.left, y, avail, h); y += h + gap; continue; }
                c.setBounds(in.left + (i % cols) * (cw + gap), y, cw, h);
                rowH = Math.max(rowH, h);
                if (++i % cols == 0) { y += rowH + gap; rowH = 0; }
            }
        }
    }
}
