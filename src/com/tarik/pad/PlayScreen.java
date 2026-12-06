package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Calma ekrani: temiz gorunum, 3 mod (kendin cal / otomatik / adim adim), kayit. */
public final class PlayScreen extends JPanel implements App.Screen {
    private final Pack pack;
    private final Engine eng = App.app.engine;
    private final PadView pv;
    private final JToggleButton mFree, mAuto, mGuide;
    private final JButton rec, playBtn;
    private final JPanel bottom = new JPanel(new CardLayout());
    private final JSlider seek = new JSlider(0, 1000, 0);
    private final JLabel timeL = Ui.label("0:00 / 0:00", 13, Font.PLAIN, Ui.SUB), stepL = Ui.label("", 14, Font.BOLD, Ui.TEXT),
        loadL = Ui.label(" ", 13, Font.PLAIN, Ui.SUB), autoTitle = Ui.label("", 13, Font.PLAIN, Ui.ACCENT);
    private final JProgressBar stepBar = new JProgressBar();
    private final JComboBox<String> speedBox = new JComboBox<>(new String[]{"0.25x", "0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"});
    private final Timer tick;
    private long recStart;
    private boolean seeking;

    public PlayScreen(Pack p, boolean load) {
        super(new BorderLayout());
        pack = p;
        setBackground(Ui.BG);

        // ---- ust cubuk ----
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        Ui.pad(top, 14, 18, 6, 18);
        JButton back = Ui.ghost(null, Ui.icon(Ui.I.BACK, 20, Ui.TEXT), e -> App.app.showHome());
        back.setToolTipText(Tr.t("Ana ekran (Esc)"));
        JLabel title = Ui.label(p.title, 18, Font.BOLD, Ui.TEXT);
        JLabel prod = Ui.label(p.producer, 13, Font.PLAIN, Ui.SUB);
        JPanel tt = Ui.col(0);
        title.setAlignmentX(0); prod.setAlignmentX(0);
        tt.add(title);
        if (!p.producer.isBlank()) tt.add(prod);
        top.add(Ui.row(8, back, tt), BorderLayout.WEST);

        mFree = Ui.toggle("Kendin çal", Ui.icon(Ui.I.HAND));
        mAuto = Ui.toggle("Otomatik çal", Ui.icon(Ui.I.AUTO));
        mGuide = Ui.toggle("Adım adım", Ui.icon(Ui.I.STEPS));
        ButtonGroup bg = new ButtonGroup();
        for (JToggleButton b : new JToggleButton[]{mFree, mAuto, mGuide}) bg.add(b);
        mFree.setSelected(true);
        mFree.addActionListener(e -> eng.setMode(Engine.Mode.FREE));
        mAuto.addActionListener(e -> { eng.setMode(Engine.Mode.AUTO); autoTitle.setText(Tr.t("")); });
        mGuide.addActionListener(e -> eng.setMode(Engine.Mode.GUIDE));
        Ui.Card seg = new Ui.Card(new FlowLayout(FlowLayout.CENTER, 4, 4)).bg(Ui.PANEL);
        seg.add(mFree); seg.add(mAuto); seg.add(mGuide);
        JPanel segWrap = new JPanel(new GridBagLayout());
        segWrap.setOpaque(false);
        segWrap.add(seg);
        top.add(segWrap, BorderLayout.CENTER);

        rec = Ui.button("Kaydet", Ui.icon(Ui.I.REC, 14, Ui.RED), e -> toggleRec());
        rec.setToolTipText(Tr.t("Çaldığını kaydet (tuşlar + ses)"));
        JButton recs = Ui.button("Kayıtlar", Ui.icon(Ui.I.LIST), null);
        recs.addActionListener(e -> recMenu().show(recs, 0, recs.getHeight()));
        JButton edit = Ui.button("Düzenle", Ui.icon(Ui.I.EDIT), e -> App.app.showEdit(pack));
        top.add(Ui.row(8, rec, recs, edit), BorderLayout.EAST);
        add(top, BorderLayout.NORTH);

        // ---- launchpad ----
        pv = new PadView(App.app.model());
        pv.setColors(eng::display);
        pv.setPressed(eng::isPressed);
        pv.setListener(new PadView.Listener() {
            public void down(int id, java.awt.event.MouseEvent e) { eng.press(id, Engine.SRC_USER); }
            public void up(int id) { eng.release(id, Engine.SRC_USER); }
        });
        pv.live(true);
        eng.onPressVisual = pv::ripple;
        add(Ui.pad(pv, 0, 20, 0, 20), BorderLayout.CENTER);

        // ---- alt kisim (moda gore) ----
        bottom.setOpaque(false);
        JLabel hint = Ui.label("Tuşlara tıkla ya da Launchpad'inde çal. Sağdaki yan tuşlar zincir (sayfa) değiştirir.", 13, Font.PLAIN, Ui.SUB);
        hint.setHorizontalAlignment(SwingConstants.CENTER);
        bottom.add(hint, "free");
        bottom.add(transport(), "auto");
        bottom.add(guidePanel(), "guide");
        JPanel south = new JPanel(new BorderLayout());
        south.setOpaque(false);
        Ui.pad(south, 4, 24, 18, 24);
        loadL.setHorizontalAlignment(SwingConstants.CENTER);
        south.add(loadL, BorderLayout.NORTH);
        south.add(bottom, BorderLayout.CENTER);
        add(south, BorderLayout.SOUTH);

        playBtn = (JButton) ((JComponent) bottom.getComponent(1)).getClientProperty("play");

        // kisayollar
        key(KeyEvent.VK_ESCAPE, () -> App.app.showHome());
        key(KeyEvent.VK_SPACE, () -> { if (eng.mode() == Engine.Mode.AUTO) eng.autoPlayPause(); });

        eng.onState = () -> SwingUtilities.invokeLater(this::sync);
        tick = new Timer(100, e -> tickUi());
        tick.start();

        if (load) {
            loadL.setText(Tr.t("Sesler yükleniyor…"));
            new Thread(() -> {
                eng.open(pack, (d, t) -> SwingUtilities.invokeLater(() -> loadL.setText(d >= t ? " " : Tr.f("Sesler yükleniyor %d / %d", d, t))));
                SwingUtilities.invokeLater(() -> {
                    int miss = eng.missingSounds();
                    loadL.setText(miss > 0 ? Tr.f("%d ses dosyası açılamadı (bulunamadı ya da bozuk)", miss) : " ");
                    sync();
                });
            }, "yukle").start();
        } else {
            eng.setMode(Engine.Mode.FREE);
        }
        sync();
    }

    void key(int code, Runnable r) {
        String n = "k" + code;
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(code, 0), n);
        getActionMap().put(n, new AbstractAction() { public void actionPerformed(java.awt.event.ActionEvent e) { r.run(); } });
    }

    JComponent transport() {
        JPanel p = new JPanel(new BorderLayout(14, 0));
        p.setOpaque(false);
        JButton start = Ui.ghost(null, Ui.icon(Ui.I.RESTART, 18, Ui.TEXT), e -> eng.autoStop());
        start.setToolTipText(Tr.t("Başa dön"));
        JButton rw = Ui.ghost(null, Ui.icon(Ui.I.REW, 18, Ui.TEXT), e -> eng.seek(eng.position() - 5000));
        rw.setToolTipText(Tr.t("5 saniye geri"));
        JButton play = Ui.primary(null, Ui.icon(Ui.I.PLAY, 18, Ui.ON_ACCENT), e -> eng.autoPlayPause());
        play.setToolTipText(Tr.t("Çal / durdur (boşluk)"));
        JButton ff = Ui.ghost(null, Ui.icon(Ui.I.FWD, 18, Ui.TEXT), e -> eng.seek(eng.position() + 5000));
        ff.setToolTipText(Tr.t("5 saniye ileri"));
        p.putClientProperty("play", play);
        p.add(Ui.row(4, start, rw, play, ff), BorderLayout.WEST);
        seek.setOpaque(false);
        seek.addChangeListener(e -> {
            if (seek.getValueIsAdjusting()) { seeking = true; timeL.setText(Ui.time(seek.getValue()) + " / " + Ui.time(eng.total())); }
            else if (seeking) { seeking = false; eng.seek(seek.getValue()); }
        });
        JPanel mid = new JPanel(new BorderLayout(0, 0));
        mid.setOpaque(false);
        mid.add(seek, BorderLayout.CENTER);
        autoTitle.setHorizontalAlignment(SwingConstants.CENTER);
        mid.add(autoTitle, BorderLayout.SOUTH);
        p.add(mid, BorderLayout.CENTER);
        speedBox.setSelectedIndex(3);
        speedBox.setFocusable(false);
        speedBox.setToolTipText(Tr.t("Çalma hızı"));
        speedBox.addActionListener(e -> eng.setSpeed(Double.parseDouble(((String) speedBox.getSelectedItem()).replace("x", ""))));
        JLabel sp = Ui.label("Hız", 13, Font.PLAIN, Ui.SUB);
        p.add(Ui.row(10, timeL, sp, speedBox), BorderLayout.EAST);
        return p;
    }

    JComponent guidePanel() {
        JPanel p = new JPanel(new BorderLayout(14, 0));
        p.setOpaque(false);
        JButton re = Ui.button("Baştan", Ui.icon(Ui.I.RESTART), e -> eng.guideRestart());
        JButton prev = Ui.button("Geri adım", Ui.icon(Ui.I.PREV), e -> eng.guideSkip(-1));
        JButton next = Ui.button("Atla", Ui.icon(Ui.I.NEXT), e -> eng.guideSkip(1));
        p.add(Ui.row(8, re, prev, next), BorderLayout.WEST);
        stepBar.setPreferredSize(new Dimension(100, 8));
        JPanel mid = new JPanel(new GridBagLayout());
        mid.setOpaque(false);
        GridBagConstraints c = new GridBagConstraints();
        c.fill = GridBagConstraints.HORIZONTAL; c.weightx = 1;
        mid.add(stepBar, c);
        p.add(mid, BorderLayout.CENTER);
        JLabel h = Ui.label("Yanıp sönen tuşa bas", 13, Font.PLAIN, Ui.MINT);
        p.add(Ui.row(12, stepL, h), BorderLayout.EAST);
        return p;
    }

    void sync() {
        boolean hasAuto = !pack.autoPlay.isEmpty();
        mAuto.setEnabled(hasAuto);
        mGuide.setEnabled(hasAuto);
        String why = hasAuto ? null : Tr.t("Bu şarkıda otomatik çalma yok. Kayıtlar menüsünden bir kaydını otomatik çalma yapabilirsin.");
        mAuto.setToolTipText(why); mGuide.setToolTipText(why);
        Engine.Mode m = eng.mode();
        (m == Engine.Mode.AUTO ? mAuto : m == Engine.Mode.GUIDE ? mGuide : mFree).setSelected(true);
        ((CardLayout) bottom.getLayout()).show(bottom, m == Engine.Mode.AUTO ? "auto" : m == Engine.Mode.GUIDE ? "guide" : "free");
        if (playBtn != null) playBtn.setIcon(Ui.icon(eng.autoPlaying() ? Ui.I.PAUSE : Ui.I.PLAY, 18, Ui.ON_ACCENT));
        boolean r = eng.recording();
        rec.putClientProperty("FlatLaf.style", r
            ? "arc:16; margin:9,16,9,16; borderWidth:0; focusWidth:0; background:" + Ui.hex(Ui.RED) + "; foreground:#FFFFFF; hoverBackground:" + Ui.hoverOf(Ui.RED, 0.15)
            : Ui.buttonStyle());
        rec.setIcon(Ui.icon(r ? Ui.I.STOP : Ui.I.REC, 14, r ? Color.WHITE : Ui.RED));
        int n = eng.stepCount(), i = eng.stepIndex();
        stepBar.setMaximum(Math.max(1, n));
        stepBar.setValue(i);
        stepL.setText(n == 0 ? "" : i >= n ? Tr.t("Bitti, tebrikler!") : Tr.f("Adım %d / %d", i + 1, n));
        tickUi();
    }

    void tickUi() {
        if (eng.mode() == Engine.Mode.AUTO && !seeking) {
            long t = eng.total();
            seek.setMaximum((int) Math.max(1, t));
            seek.setValue((int) eng.position());
            timeL.setText(Ui.time(eng.position()) + " / " + Ui.time(t));
            if (playBtn != null) playBtn.setIcon(Ui.icon(eng.autoPlaying() ? Ui.I.PAUSE : Ui.I.PLAY, 18, Ui.ON_ACCENT));
        }
        if (eng.recording()) rec.setText(Tr.t("Durdur") + " " + Ui.time((System.nanoTime() - recStart) / 1e6));
        else if (!rec.getText().equals(Tr.t("Kaydet"))) rec.setText(Tr.t("Kaydet"));
    }

    // ================= kayit =================

    void toggleRec() {
        if (!eng.recording()) {
            recStart = System.nanoTime();
            eng.startRecording();
            App.app.toast("Kayıt başladı: çaldığın her şey kaydediliyor");
        } else {
            try {
                File f = eng.stopRecording();
                if (f != null) App.app.toast("Kaydedildi! Kayıtlar menüsünden dinleyebilirsin.");
            } catch (IOException e) {
                App.app.error("Kayıt yazılamadı", e);
            }
        }
        sync();
    }

    JPopupMenu recMenu() {
        JPopupMenu m = new JPopupMenu();
        File[] fs = pack.recordingsDir().listFiles((d, n) -> n.endsWith(".txt"));
        List<File> l = fs == null ? List.of() : Arrays.asList(fs);
        l = l.stream().sorted(Comparator.comparing(File::getName).reversed()).toList();
        if (l.isEmpty()) {
            JMenuItem none = new JMenuItem(Tr.t("Henüz kayıt yok. Kaydet'e basıp çal!"));
            none.setEnabled(false);
            m.add(none);
        }
        for (File f : l) {
            String nm = f.getName().replace("kayit-", "").replace(".txt", "").replace('_', ' ');
            JMenu sub = new JMenu(nm);
            sub.setIcon(Ui.icon(Ui.I.REC, 12, Ui.RED));
            JMenuItem play = new JMenuItem(Tr.t("Tuşlarla tekrar çal"), Ui.icon(Ui.I.PLAY));
            play.addActionListener(e -> playRecording(f, nm));
            File wav = new File(f.getParentFile(), f.getName().replace(".txt", ".wav"));
            JMenuItem open = new JMenuItem(Tr.t("Ses dosyasını aç (.wav)"), Ui.icon(Ui.I.MUSIC));
            open.setEnabled(wav.isFile());
            open.addActionListener(e -> App.openFile(wav));
            JMenuItem asAuto = new JMenuItem(Tr.t("Bu şarkının otomatik çalması yap"), Ui.icon(Ui.I.AUTO));
            asAuto.addActionListener(e -> {
                try {
                    pack.autoPlay = Pack.parseAuto(Pack.readLines(f));
                    pack.save();
                    App.app.toast("Artık otomatik çalma ve adım adım bu kaydı kullanıyor");
                    sync();
                } catch (IOException ex) { App.app.error("Olmadı", ex); }
            });
            JMenuItem del = new JMenuItem(Tr.t("Sil"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            del.addActionListener(e -> { f.delete(); wav.delete(); });
            sub.add(play); sub.add(open); sub.add(asAuto); sub.addSeparator(); sub.add(del);
            m.add(sub);
        }
        m.addSeparator();
        JMenuItem folder = new JMenuItem(Tr.t("Kayıt klasörünü aç"), Ui.icon(Ui.I.FOLDER));
        folder.addActionListener(e -> { pack.recordingsDir().mkdirs(); App.openFile(pack.recordingsDir()); });
        m.add(folder);
        return m;
    }

    void playRecording(File f, String name) {
        try {
            eng.playTimeline(Pack.parseAuto(Pack.readLines(f)));
            autoTitle.setText(Tr.f("Kayıt çalınıyor: %s", name));
            sync();
        } catch (IOException e) { App.app.error("Kayıt açılamadı", e); }
    }

    @Override public void leaving() {
        tick.stop();
        pv.live(false);
        if (eng.recording()) try { eng.stopRecording(); } catch (IOException ignored) { }
        eng.setMode(Engine.Mode.FREE);
        eng.onState = null;
        eng.onPressVisual = null;
    }
}
