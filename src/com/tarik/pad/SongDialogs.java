package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

/**
 * Sarkiyi parca parca tuslara verme:
 *  - Parca sec: bu tusa sarkinin siradaki parcasi (0.1 - 5 sn). Sonraki tus kaldigi yerden devam eder.
 *  - Otomatik dagit: tum sarkiyi vuruslara gore kesip bos tuslara dizer (isik + otomatik calma ile).
 */
final class SongDialogs {
    private SongDialogs() { }

    static final String[] AUDIO = {".wav", ".mp3", ".ogg", ".aif", ".aiff", ".flac"};

    /** Sarki dosyasi sectirir ve projeye ekler. true = eklendi. */
    static boolean chooseSong(EditScreen ed) {
        File[] fs = App.chooseFiles("Şarkı dosyası seç (mp3, wav, ogg…)", false, AUDIO);
        if (fs.length == 0) return false;
        return setSong(ed.pack, fs[0], ed);
    }

    static boolean setSong(Pack p, File f, EditScreen ed) {
        if (Song.load(f) == null) {
            JOptionPane.showMessageDialog(App.app.frame, Tr.f("Bu dosya açılamadı: %s", f.getName()), Tr.t("Şarkı"), JOptionPane.ERROR_MESSAGE);
            return false;
        }
        try {
            p.setSong(f);
            p.save();
            if (ed != null) ed.save();
            App.app.toast(Tr.f("Şarkı eklendi: %s. Bir tuşa tıkla → Şarkıdan parça", f.getName()));
            return true;
        } catch (IOException e) {
            App.app.error("Şarkı eklenemedi", e);
            return false;
        }
    }

    static int nextPad(Pack p, int id) {
        for (int i = id + 1; i < 64; i++) if (p.barAt(i) == null) return i;
        return -1;
    }

    // ================= dalga bicimi =================

    static final class Wave extends JComponent {
        Song song;
        Pack pack;
        double from, to, selStart, selLen;
        boolean beats;
        DoubleConsumer onPress, onDrag;

        Wave(int h) {
            setPreferredSize(new Dimension(600, h));
            setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (onPress != null && song != null) onPress.accept(ms(e.getX())); }
                @Override public void mouseDragged(MouseEvent e) { if (onDrag != null && song != null) onDrag.accept(ms(e.getX())); }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        double ms(int x) { return from + (to - from) * Math.max(0, Math.min(getWidth(), x)) / getWidth(); }

        double x(double ms) { return (ms - from) / (to - from) * getWidth(); }

        @Override protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            Ui.aa(g);
            int w = getWidth(), h = getHeight();
            g.setColor(Ui.DEEP);
            g.fill(new RoundRectangle2D.Double(0, 0, w, h, 12, 12));
            if (song == null || to <= from) { g.dispose(); return; }
            g.clip(new RoundRectangle2D.Double(0, 0, w, h, 12, 12));
            // kullanilmis parcalar
            g.setColor(new Color(0x2A3550));
            for (double[] s : pack.slices) g.fill(new Rectangle2D.Double(x(s[0]), 0, Math.max(1, x(s[0] + s[1]) - x(s[0])), h));
            // vuruslar
            if (beats && song.hasBeats()) {
                double first = song.offsetMs + Math.ceil((from - song.offsetMs) / song.periodMs) * song.periodMs;
                int k = (int) Math.round((first - song.offsetMs) / song.periodMs);
                for (double t = first; t < to; t += song.periodMs, k++) {
                    g.setColor(k % 4 == 0 ? new Color(255, 255, 255, 55) : new Color(255, 255, 255, 22));
                    g.fill(new Rectangle2D.Double(x(t), 0, 1, h));
                }
            }
            // dalga
            double msPerPx = (to - from) / w;
            for (int px = 0; px < w; px++) {
                double a = from + px * msPerPx, b = a + msPerPx;
                int i0 = (int) (a / 10), i1 = Math.max(i0 + 1, (int) Math.ceil(b / 10));
                float m = 0;
                for (int i = Math.max(0, i0); i < Math.min(song.peaks.length, i1); i++) m = Math.max(m, song.peaks[i]);
                double hh = m * (h - 8) / 2;
                boolean in = a >= selStart && a < selStart + selLen;
                g.setColor(in ? Ui.ACCENT : new Color(0x6E7FA8));
                g.fill(new Rectangle2D.Double(px, h / 2.0 - hh, 1, Math.max(1, hh * 2)));
            }
            // secim
            double sx = x(selStart), ex = x(selStart + selLen);
            g.setColor(new Color(255, 181, 71, 40));
            g.fill(new Rectangle2D.Double(sx, 0, Math.max(2, ex - sx), h));
            g.setColor(Ui.ACCENT);
            g.fill(new Rectangle2D.Double(sx - 1, 0, 2, h));
            g.fill(new Rectangle2D.Double(ex - 1, 0, 2, h));
            g.dispose();
        }
    }

    // ================= parca secme =================

    static void slice(Window owner, EditScreen ed, int startPad, Runnable after) {
        Pack p = ed.pack;
        if (p.song == null && !chooseSong(ed)) return;
        JDialog d = new JDialog(owner, Tr.t("Şarkıdan parça"), Dialog.ModalityType.APPLICATION_MODAL);
        JPanel root = new JPanel(new BorderLayout(0, 12));
        root.setBackground(Ui.PANEL);
        Ui.pad(root, 18, 20, 16, 20);
        JLabel title = Ui.label("", 18, Font.BOLD, Ui.TEXT);
        JLabel tempo = Ui.label("Şarkı inceleniyor…", 13, Font.PLAIN, Ui.SUB);
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(title, BorderLayout.WEST);
        head.add(tempo, BorderLayout.EAST);
        root.add(head, BorderLayout.NORTH);

        Wave over = new Wave(54), det = new Wave(170);
        det.beats = true;
        over.pack = p; det.pack = p;
        JLabel info = Ui.label(" ", 14, Font.PLAIN, Ui.TEXT);
        JSlider len = new JSlider(100, 5000, 1000);
        len.setOpaque(false);
        JLabel lenL = Ui.label("1.00 sn", 14, Font.BOLD, Ui.ACCENT);
        JCheckBox smart = new JCheckBox(Tr.t("Akıllı kesim: parçayı vuruşun tam üstünden kes"), true);
        smart.setOpaque(false);
        JButton[] quick = {Ui.button("½ vuruş", null, null), Ui.button("1 vuruş", null, null), Ui.button("2 vuruş", null, null), Ui.button("1 ölçü", null, null)};
        double[] qk = {0.5, 1, 2, 4};

        JPanel mid = Ui.col(0);
        JLabel h1 = Ui.label("Tüm şarkı (tıkla: oraya git)", 12, Font.PLAIN, Ui.SUB);
        JLabel h2 = Ui.label("Yakından bak: tıkla = başlangıç, sürükle = uzunluk. Mavi yerler başka tuşlarda kullanıldı.", 12, Font.PLAIN, Ui.SUB);
        for (JComponent c : new JComponent[]{h1, over, h2, det}) c.setAlignmentX(0);
        mid.add(h1); mid.add(Box.createVerticalStrut(4)); mid.add(over);
        mid.add(Box.createVerticalStrut(12)); mid.add(h2); mid.add(Box.createVerticalStrut(4)); mid.add(det);
        mid.add(Box.createVerticalStrut(10));
        info.setAlignmentX(0);
        mid.add(info);
        mid.add(Box.createVerticalStrut(10));
        JPanel lr = new JPanel(new BorderLayout(10, 0));
        lr.setOpaque(false);
        lr.add(Ui.label("Uzunluk", 13, Font.PLAIN, Ui.SUB), BorderLayout.WEST);
        lr.add(len);
        lr.add(lenL, BorderLayout.EAST);
        lr.setAlignmentX(0);
        mid.add(lr);
        mid.add(Box.createVerticalStrut(6));
        JPanel qr = Ui.row(6, quick);
        qr.add(Box.createHorizontalStrut(10));
        qr.add(smart);
        qr.setAlignmentX(0);
        mid.add(qr);
        root.add(mid, BorderLayout.CENTER);

        JButton play = Ui.button("Dinle", Ui.icon(Ui.I.PLAY, 14, Ui.MINT), null);
        JButton rewind = Ui.ghost("Başa sar", Ui.icon(Ui.I.RESTART), null);
        JButton auto = Ui.ghost("Hepsini otomatik dağıt…", Ui.icon(Ui.I.AUTO), null);
        JButton add = Ui.button("Bu tuşa ekle", Ui.icon(Ui.I.CHECK), null);
        JButton addNext = Ui.primary("Ekle, sonraki tuşa geç", Ui.icon(Ui.I.NEXT, 16, Ui.ON_ACCENT), null);
        JPanel btns = new JPanel(new BorderLayout());
        btns.setOpaque(false);
        // iki ayri satir: uzun dillerde dugmeler ust uste binmesin
        JPanel r2 = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        r2.setOpaque(false);
        r2.add(Ui.button("Kapat", null, e -> d.dispose())); r2.add(add); r2.add(addNext);
        JPanel r1 = Ui.row(6, play, rewind, auto);
        r1.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        btns.add(r1, BorderLayout.NORTH);
        btns.add(r2, BorderLayout.SOUTH);
        root.add(btns, BorderLayout.SOUTH);
        for (JButton b : quick) b.setEnabled(false);
        for (JButton b : new JButton[]{play, add, addNext, auto}) b.setEnabled(false);

        int chain = ed.chain();
        int[] pad = {startPad};
        double[] st = {0};       // baslangic (ms)
        Song[] song = {null};

        Runnable[] upd = new Runnable[1];
        java.util.function.DoubleSupplier eff = () -> {      // gercek uzunluk (akilli kesimle)
            Song s = song[0];
            double l = len.getValue();
            if (s == null) return l;
            if (smart.isSelected() && s.hasBeats()) {
                double e = s.snap(st[0] + l), el = e - st[0];
                if (el >= 100 && el <= 5000) l = el;
            }
            return Math.min(l, s.durMs - st[0]);
        };
        upd[0] = () -> {
            Song s = song[0];
            title.setText(Tr.f("Şarkıdan parça → Satır %d, Sütun %d  ·  Zincir %d", pad[0] / 8 + 1, pad[0] % 8 + 1, chain + 1));
            if (s == null) return;
            double l = eff.getAsDouble();
            lenL.setText(Song.sec(l));
            over.song = s; over.from = 0; over.to = s.durMs; over.selStart = st[0]; over.selLen = l;
            det.song = s;
            det.from = Math.max(0, st[0] - 1500);
            det.to = Math.min(s.durMs, Math.max(det.from + 4000, st[0] + l + 1500));
            det.selStart = st[0]; det.selLen = l;
            boolean end = st[0] >= s.durMs - 100;
            info.setText(end ? Tr.t("Şarkının sonuna geldin. \"Başa sar\" ile baştan başlayabilirsin.")
                : Tr.f("Başlangıç %s   →   Bitiş %s   (şarkı %s)", Song.sec(st[0]), Song.sec(st[0] + l), Song.sec(s.durMs)));
            add.setEnabled(!end); addNext.setEnabled(!end && pad[0] >= 0); play.setEnabled(!end);
            over.repaint(); det.repaint();
        };
        len.addChangeListener(e -> upd[0].run());
        smart.addActionListener(e -> upd[0].run());
        over.onPress = ms -> { st[0] = Math.max(0, Math.min(song[0].durMs - 100, smart.isSelected() ? song[0].snap(ms) : ms)); upd[0].run(); };
        over.onDrag = over.onPress;
        det.onPress = ms -> { st[0] = Math.max(0, Math.min(song[0].durMs - 100, smart.isSelected() ? song[0].snap(ms) : ms)); upd[0].run(); };
        det.onDrag = ms -> { len.setValue((int) Math.max(100, Math.min(5000, ms - st[0]))); };
        for (int i = 0; i < quick.length; i++) {
            double k = qk[i];
            quick[i].addActionListener(e -> len.setValue((int) Math.round(song[0].periodMs * k)));
        }
        play.addActionListener(e -> {
            Audio.get().stop("onizleme");
            Audio.get().play(song[0].sample(st[0], eff.getAsDouble()), 1, "onizleme");
        });
        rewind.addActionListener(e -> { st[0] = song[0].firstSoundMs; upd[0].run(); });
        auto.addActionListener(e -> { d.dispose(); distribute(owner, ed, after); });
        Runnable doAdd = () -> {
            try {
                double l = eff.getAsDouble();
                addSlice(ed, song[0], chain, pad[0], st[0], l);
                ed.save();
                st[0] = p.songPos;
                Audio.get().stop("onizleme");
                if (after != null) after.run();
            } catch (IOException ex) { App.app.error("Parça eklenemedi", ex); }
        };
        add.addActionListener(e -> { doAdd.run(); d.dispose(); App.app.toast("Parça eklendi. Sonraki tuş kaldığı yerden devam edecek."); });
        addNext.addActionListener(e -> {
            doAdd.run();
            int n = nextPad(p, pad[0]);
            if (n < 0) { d.dispose(); App.app.toast("Bu zincirin son tuşuna geldin. Yeni zincir ekleyip devam edebilirsin."); return; }
            pad[0] = n;
            ed.pv.selected = n;
            ed.pv.repaint();
            upd[0].run();
        });

        d.setContentPane(root);
        d.setSize(960, 650);
        d.setLocationRelativeTo(owner);
        upd[0].run();
        new SwingWorker<Song, Void>() {
            @Override protected Song doInBackground() { return Song.load(p.songFile()); }

            @Override protected void done() {
                try { song[0] = get(); } catch (Exception ignored) { }
                Song s = song[0];
                if (s == null) { tempo.setText(Tr.t("Şarkı açılamadı")); return; }
                st[0] = p.slices.isEmpty() && p.songPos == 0 ? s.firstSoundMs : Math.min(p.songPos, s.durMs);
                if (s.hasBeats()) {
                    tempo.setText(Tr.f("Tempo ≈ %d BPM", Math.round(s.bpm)) + (s.confident ? "" : " " + Tr.t("(emin değilim)")));
                    for (int i = 0; i < quick.length; i++) quick[i].setEnabled(s.periodMs * qk[i] <= 5000 && s.periodMs * qk[i] >= 100);
                    double last = p.slices.isEmpty() ? s.periodMs * 2 : p.slices.get(p.slices.size() - 1)[1];
                    len.setValue((int) Math.max(100, Math.min(5000, last)));
                    smart.setSelected(s.confident);
                } else {
                    tempo.setText(Tr.t("Tempo bulunamadı (akıllı kesim kapalı)"));
                    smart.setSelected(false);
                    smart.setEnabled(false);
                }
                for (JButton b : new JButton[]{play, add, addNext, auto}) b.setEnabled(true);
                upd[0].run();
            }
        }.execute();
        d.setVisible(true);
        Audio.get().stop("onizleme");
    }

    static void addSlice(EditScreen ed, Song s, int chain, int id, double start, double len) throws IOException {
        Pack p = ed.pack;
        String n = p.nextSliceName();
        Audio.writeWav(new File(p.soundsDir(), n), s.cut(start, len));
        p.forgetSoundIndex();
        p.editSounds(chain, id).add(new Pack.Sound(n, 1, -1));
        p.slices.add(new double[]{start, len});
        p.songPos = start + len;
        ed.eng.loadSound(n);
    }

    // ================= otomatik dagit =================

    static void distribute(Window owner, EditScreen ed, Runnable after) {
        Pack p = ed.pack;
        if (p.song == null && !chooseSong(ed)) return;
        Song s = Song.load(p.songFile());
        if (s == null) { App.app.toast("Şarkı açılamadı"); return; }
        JDialog d = new JDialog(owner, Tr.t("Şarkıyı tuşlara dağıt"), Dialog.ModalityType.APPLICATION_MODAL);
        JPanel root = Ui.col(0);
        root.setBackground(Ui.PANEL);
        root.setOpaque(true);
        Ui.pad(root, 20, 22, 18, 22);
        JLabel t = Ui.label("Bütün şarkıyı tuşlara dağıt", 18, Font.BOLD, Ui.TEXT);
        JLabel sub = Ui.label(s.hasBeats()
            ? Tr.f("<html>Tempo ≈ %d BPM buldum. Şarkıyı vuruşlarına göre keser, boş tuşlara sırayla dizerim<br>(soldan sağa, satır satır; dolunca sonraki zincire geçerim).</html>", Math.round(s.bpm))
            : "<html>Tempo bulamadım; şarkıyı eşit saniyelere bölerim ve boş tuşlara sırayla dizerim.</html>", 13, Font.PLAIN, Ui.SUB);
        for (JComponent c : new JComponent[]{t, sub}) { c.setAlignmentX(0); root.add(c); root.add(Box.createVerticalStrut(8)); }

        List<String> opts = new ArrayList<>();
        List<Double> vals = new ArrayList<>();
        if (s.hasBeats()) {
            double[] k = {1, 2, 4, 8};
            String[] n = Tr.all("1 vuruş", "2 vuruş", "1 ölçü (4 vuruş)", "2 ölçü (8 vuruş)");
            for (int i = 0; i < k.length; i++) {
                double ms = s.periodMs * k[i];
                if (ms >= 100 && ms <= 5000) { opts.add(n[i] + "  ·  " + Song.sec(ms)); vals.add(ms); }
            }
        }
        for (double sec : new double[]{0.5, 1, 2, 4}) { opts.add(Song.sec(sec * 1000)); vals.add(sec * 1000); }
        JComboBox<String> lenBox = new JComboBox<>(opts.toArray(new String[0]));
        lenBox.setSelectedIndex(s.hasBeats() && vals.size() > 5 ? Math.min(1, opts.size() - 1) : Math.min(1, opts.size() - 1));
        root.add(SettingsDialog.labeled("Her tuşa ne kadar düşsün?", lenBox));
        root.add(Box.createVerticalStrut(10));
        JRadioButton fromStart = new JRadioButton(Tr.t("Şarkının başından"), p.slices.isEmpty());
        JRadioButton fromPos = new JRadioButton(Tr.f("Kaldığı yerden (%s)", Song.sec(p.songPos)), !p.slices.isEmpty());
        ButtonGroup bg = new ButtonGroup();
        bg.add(fromStart); bg.add(fromPos);
        fromPos.setEnabled(p.songPos > 0 && p.songPos < s.durMs - 100);
        JCheckBox light = new JCheckBox(Tr.t("Her tuşa ışık animasyonu da koy"), true);
        JCheckBox ap = new JCheckBox(Tr.t("Otomatik çalmayı da yap (Otomatik çal ve Adım adım bu sırayla çalışsın)"), true);
        for (AbstractButton b : new AbstractButton[]{fromStart, fromPos, light, ap}) { b.setOpaque(false); b.setAlignmentX(0); root.add(b); }
        JLabel est = Ui.label(" ", 13, Font.PLAIN, Ui.MINT);
        est.setAlignmentX(0);
        root.add(Box.createVerticalStrut(10));
        root.add(est);
        JProgressBar bar = new JProgressBar();
        bar.setAlignmentX(0);
        bar.setVisible(false);
        root.add(Box.createVerticalStrut(8));
        root.add(bar);
        root.add(Box.createVerticalStrut(14));

        Runnable estimate = () -> {
            double L = vals.get(lenBox.getSelectedIndex());
            double start = fromPos.isSelected() ? p.songPos : startOf(s);
            int need = (int) Math.ceil((s.durMs - start) / L);
            int free = freePads(p, ed.chain()).size();
            est.setText(need <= free ? Tr.f("Yaklaşık %d tuş kullanılacak (%d zincir kadar)", need, (int) Math.ceil(need / 64.0))
                : Tr.f("Yaklaşık %d tuş gerekiyor ama %d boş tuş var; sığmayan kısım dışarıda kalır. Daha uzun parça seç.", need, free));
        };
        lenBox.addActionListener(e -> estimate.run());
        fromStart.addActionListener(e -> estimate.run());
        fromPos.addActionListener(e -> estimate.run());
        estimate.run();

        JButton go = Ui.primary("Dağıt", Ui.icon(Ui.I.AUTO, 16, Ui.ON_ACCENT), null);
        JButton cancel = Ui.button("Vazgeç", null, e -> d.dispose());
        JPanel btns = Ui.row(8, cancel, go);
        btns.setAlignmentX(0);
        root.add(btns);
        go.addActionListener(e -> {
            go.setEnabled(false); cancel.setEnabled(false);
            bar.setVisible(true);
            double L = vals.get(lenBox.getSelectedIndex());
            double start = fromPos.isSelected() ? p.songPos : startOf(s);
            boolean li = light.isSelected(), mkAuto = ap.isSelected();
            new SwingWorker<List<Piece>, Integer>() {
                @Override protected List<Piece> doInBackground() throws Exception {
                    return cutAll(ed, s, start, L, v -> publish(v));
                }

                @Override protected void process(List<Integer> ch) { bar.setValue(ch.get(ch.size() - 1)); }

                @Override protected void done() {
                    d.dispose();
                    try {
                        List<Piece> pieces = get();
                        apply(ed, pieces, li, mkAuto);
                        int n = pieces.size();
                        ed.save();
                        ed.reloadChains();
                        if (after != null) after.run();
                        App.app.toast(Tr.f("%d tuşa dağıttım.", n) + (mkAuto ? " " + Tr.t("Çal → Otomatik çal ile dinleyebilirsin.") : ""));
                    } catch (Exception ex) { App.app.error("Dağıtılamadı", ex); }
                }
            }.execute();
        });

        d.setContentPane(root);
        d.pack();
        d.setSize(Math.max(560, d.getWidth()), d.getHeight());
        d.setLocationRelativeTo(owner);
        d.setVisible(true);
    }

    static double startOf(Song s) {
        double f = s.firstSoundMs;
        if (!s.hasBeats()) return f;
        double b = s.snap(f);
        return b > f + 30 ? Math.max(0, b - s.periodMs) : b;
    }

    static List<int[]> freePads(Pack p, int fromChain) {
        List<int[]> l = new ArrayList<>();
        for (int c = fromChain; c < Pack.MAX_CHAINS; c++)
            for (int id = 0; id < 64; id++)
                if (p.soundsOf(c, id).isEmpty() && p.ledsOf(c, id).isEmpty() && p.barAt(id) == null) l.add(new int[]{c, id});
        return l;
    }

    /** Arka planda: parcalari keser ve diske yazar. Projeye islemek apply() ile arayuz is parcaciginda yapilir. */
    record Piece(int chain, int id, String file, double start, double len) {}

    static List<Piece> cutAll(EditScreen ed, Song s, double start, double L, java.util.function.IntConsumer progress) throws IOException {
        Pack p = ed.pack;
        List<int[]> pads = freePads(p, ed.chain());
        List<Piece> out = new ArrayList<>();
        double pos = start;
        int total = (int) Math.ceil((s.durMs - start) / L), num = 1;
        for (int[] pc : pads) {
            if (pos >= s.durMs - 80) break;
            double len = Math.min(L, s.durMs - pos);
            if (len < 100) break;
            String n;
            do { n = String.format("parca_%03d.wav", num++); } while (new File(p.soundsDir(), n).exists());
            p.soundsDir().mkdirs();
            Audio.writeWav(new File(p.soundsDir(), n), s.cut(pos, len));
            ed.eng.loadSound(n);
            out.add(new Piece(pc[0], pc[1], n, pos, len));
            pos += len;
            progress.accept(Math.min(100, out.size() * 100 / Math.max(1, total)));
        }
        return out;
    }

    static void apply(EditScreen ed, List<Piece> pieces, boolean light, boolean mkAuto) {
        Pack p = ed.pack;
        p.forgetSoundIndex();
        int[] colors = {5, 9, 13, 21, 37, 45, 53, 57};
        List<Pack.Auto> auto = new ArrayList<>();
        int curChain = 0;
        long tAbs = 0;
        double t0 = pieces.isEmpty() ? 0 : pieces.get(0).start();
        for (int i = 0; i < pieces.size(); i++) {
            Piece pc = pieces.get(i);
            p.editSounds(pc.chain(), pc.id()).add(new Pack.Sound(pc.file(), 1, -1));
            p.slices.add(new double[]{pc.start(), pc.len()});
            p.songPos = pc.start() + pc.len();
            p.chains = Math.max(p.chains, pc.chain() + 1);
            if (light) {
                Led.Anim a = new Led.Anim();
                a.cmds = Led.fromFrames(FrameEditor.template(1, pc.id(), i % 4 == 0 ? 3 : colors[(i / 4) % colors.length]), true);
                p.editLeds(pc.chain(), pc.id()).add(a);
            }
            // zamanlar mutlak hesaplanir: yuvarlama hatasi birikmesin
            long on = Math.round(pc.start() - t0);
            if (pc.chain() != curChain) { auto.add(new Pack.Auto(Pack.A_CHAIN, -1, pc.chain())); curChain = pc.chain(); }
            if (on > tAbs) auto.add(new Pack.Auto(Pack.A_DELAY, -1, (int) (on - tAbs)));
            int hold = (int) Math.min(60, pc.len() / 2);
            auto.add(new Pack.Auto(Pack.A_ON, pc.id(), 0));
            auto.add(new Pack.Auto(Pack.A_DELAY, -1, hold));
            auto.add(new Pack.Auto(Pack.A_OFF, pc.id(), 0));
            tAbs = on + hold;
        }
        if (mkAuto && !auto.isEmpty()) {
            Piece last = pieces.get(pieces.size() - 1);
            auto.add(new Pack.Auto(Pack.A_DELAY, -1, (int) Math.max(1, Math.round(last.start() + last.len() - t0) - tAbs)));
            p.autoPlay = auto;
        }
    }
}
