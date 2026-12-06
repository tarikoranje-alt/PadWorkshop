package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

/** Bir tusun sesi (veya dongusu) ve isik animasyonlari. */
final class KeyDialog extends JDialog {
    static final String[] SOUND_LOOPS = {"Bir kez çal", "Basılı tuttukça döngü", "2 kez", "4 kez", "8 kez"};
    static final int[] SOUND_LOOP_VAL = {1, 0, 2, 4, 8};
    static final String[] LED_LOOPS = {"Bir kez", "Sesle birlikte (ses çaldıkça)", "Basılı tuttukça tekrar", "2 kez", "3 kez", "4 kez"};
    static final int[] LED_LOOP_VAL = {1, 1, 0, 2, 3, 4};
    static final int LED_WITH_SOUND = 1;

    final EditScreen ed;
    final Pack pack;
    final int chain, id;
    final JPanel soundList = Ui.col(6), ledList = Ui.col(6);

    KeyDialog(EditScreen ed, int chain, int id) {
        super(App.app.frame, Tr.t("Ses ve animasyon"), true);
        this.ed = ed; this.pack = ed.pack; this.chain = chain; this.id = id;
        JPanel p = new JPanel(new BorderLayout(0, 14));
        p.setBackground(Ui.PANEL);
        Ui.pad(p, 20, 22, 18, 22);
        JLabel t = Ui.label(Tr.f("Satır %d, Sütun %d  ·  Zincir %d", id / 8 + 1, id % 8 + 1, chain + 1), 19, Font.BOLD, Ui.TEXT);
        p.add(t, BorderLayout.NORTH);

        JPanel body = Ui.col(0);
        body.add(section("Ses", Ui.I.MUSIC, "Bu tuşa basınca ne çalsın? Birden fazla eklersen her basışta sıradakini çalar.", soundList,
            Ui.primary("Hazır seslerden", Ui.icon(Ui.I.MUSIC, 15, Ui.ON_ACCENT), e -> addLib(false)),
            Ui.button("Bilgisayardan", Ui.icon(Ui.I.FOLDER), e -> addFile()),
            Ui.button("Projedeki seslerden", Ui.icon(Ui.I.LIST), e -> addLib(true)),
            Ui.button("Şarkıdan parça", Ui.icon(Ui.I.AUTO), e -> SongDialogs.slice(this, ed, id, this::fill))));
        body.add(Box.createVerticalStrut(16));
        body.add(section("Işık animasyonu", Ui.I.LIGHT, "Tuşa basınca Launchpad'de oynayacak ışık. Kare kare kendin çiziyorsun.", ledList,
            Ui.primary("Yeni animasyon", Ui.icon(Ui.I.PLUS, 15, Ui.ON_ACCENT), e -> editAnim(-1))));
        JScrollPane sp = new JScrollPane(body);
        sp.setBorder(null);
        sp.getViewport().setOpaque(false);
        sp.setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(20);
        p.add(sp, BorderLayout.CENTER);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.setOpaque(false);
        btns.add(Ui.button("Dene", Ui.icon(Ui.I.PLAY), e -> {
            ed.eng.press(id, Engine.SRC_USER);
            Timer tm = new Timer(300, x -> ed.eng.release(id, Engine.SRC_USER));
            tm.setRepeats(false); tm.start();
        }));
        btns.add(Ui.primary("Tamam", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> dispose()));
        p.add(btns, BorderLayout.SOUTH);
        setContentPane(p);
        fill();
        // genislik icerige gore (uzun dillerde dugmeler kesilmesin), ekrana sigacak kadar
        Rectangle scr = App.app.frame.getGraphicsConfiguration().getBounds();
        setSize(Math.min(scr.width - 40, Math.max(820, body.getPreferredSize().width + 60)), Math.min(scr.height - 40, 640));
        setLocationRelativeTo(App.app.frame);
    }

    JComponent section(String title, Ui.I icon, String desc, JPanel list, JButton... actions) {
        Ui.Card c = new Ui.Card(new BorderLayout(0, 10)).bg(Ui.CARD);
        Ui.pad(c, 14, 16, 14, 16);
        JLabel h = Ui.label(title, 16, Font.BOLD, Ui.TEXT);
        h.setIcon(Ui.icon(icon, 18, Ui.ACCENT));
        h.setIconTextGap(8);
        JPanel hp = Ui.col(2);
        h.setAlignmentX(0);
        JLabel d = Ui.label(desc, 12, Font.PLAIN, Ui.SUB);
        d.setAlignmentX(0);
        hp.add(h); hp.add(Box.createVerticalStrut(3)); hp.add(d);
        c.add(hp, BorderLayout.NORTH);
        c.add(list, BorderLayout.CENTER);
        c.add(Ui.row(8, actions), BorderLayout.SOUTH);
        c.setAlignmentX(0);
        return c;
    }

    void fill() {
        soundList.removeAll();
        List<Pack.Sound> ss = pack.soundsOf(chain, id);
        if (ss.isEmpty()) soundList.add(empty("Henüz ses yok"));
        for (int i = 0; i < ss.size(); i++) { soundList.add(soundRow(i, ss.get(i))); soundList.add(Box.createVerticalStrut(6)); }
        ledList.removeAll();
        List<Led.Anim> ls = pack.ledsOf(chain, id);
        if (ls.isEmpty()) ledList.add(empty("Henüz animasyon yok"));
        for (int i = 0; i < ls.size(); i++) { ledList.add(ledRow(i, ls.get(i))); ledList.add(Box.createVerticalStrut(6)); }
        soundList.revalidate(); ledList.revalidate();
        repaint();
    }

    JComponent empty(String t) {
        JLabel l = Ui.label(t, 13, Font.ITALIC, Ui.HINT);
        l.setAlignmentX(0);
        return Ui.pad(l, 4, 2, 4, 2);
    }

    JComponent rowBox(JComponent left, JComponent right) {
        Ui.Card r = new Ui.Card(new BorderLayout(10, 0)).bg(Ui.CARD_HI);
        r.arc = 12;
        Ui.pad(r, 6, 12, 6, 8);
        r.add(left, BorderLayout.CENTER);
        r.add(right, BorderLayout.EAST);
        r.setAlignmentX(0);
        r.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        return r;
    }

    JComponent soundRow(int i, Pack.Sound s) {
        Audio.Sample smp = Audio.get().load(pack.soundFile(s.file()));
        String dur = smp == null ? Tr.t("açılamadı") : Tr.f("%.1f sn", smp.seconds());
        JLabel n = Ui.label("<html><b>" + (i + 1) + ".</b> " + esc(s.file()) + " <font color='" + Ui.hex(Ui.SUB) + "'>· " + dur + "</font></html>", 13, Font.PLAIN, Ui.TEXT);
        JComboBox<String> loop = new JComboBox<>(Tr.all(SOUND_LOOPS));
        int li = 0;
        for (int k = 0; k < SOUND_LOOP_VAL.length; k++) if (SOUND_LOOP_VAL[k] == s.loop()) li = k;
        if (s.loop() > 1 && li == 0) { loop.addItem(Tr.f("%d kez", s.loop())); li = loop.getItemCount() - 1; }
        loop.setSelectedIndex(li);
        loop.addActionListener(e -> {
            int k = loop.getSelectedIndex();
            int v = k < SOUND_LOOP_VAL.length ? SOUND_LOOP_VAL[k] : s.loop();
            pack.editSounds(chain, id).set(i, new Pack.Sound(s.file(), v, s.wormhole()));
            // ses donguye girdiyse, tek seferlik animasyonlar da sesle birlikte donsun
            if (v != 1) {
                int changed = 0;
                for (Led.Anim a : pack.ledsOf(chain, id)) if (a.loop == 1 && !a.withSound) { a.withSound = true; changed++; }
                if (changed > 0) App.app.toast("Animasyon da sesle birlikte dönecek");
            }
            ed.save();
            fill();
        });
        JButton play = Ui.ghost(null, Ui.icon(Ui.I.PLAY, 14, Ui.MINT), e -> {
            Audio.get().stop("onizleme");
            Audio.get().play(smp, 1, "onizleme");
        });
        play.setToolTipText(Tr.t("Dinle"));
        JButton del = Ui.ghost(null, Ui.icon(Ui.I.TRASH, 15, Ui.RED), e -> {
            pack.editSounds(chain, id).remove(i);
            if (pack.soundsOf(chain, id).isEmpty()) pack.sounds.remove(Pack.key(chain, id));
            ed.save();
            fill();
        });
        del.setToolTipText(Tr.t("Kaldır"));
        return rowBox(n, Ui.row(4, loop, play, del));
    }

    JComponent ledRow(int i, Led.Anim a) {
        boolean[] ce = new boolean[1];
        int frames = Led.toFrames(a.cmds, ce).size();
        JLabel n = Ui.label("<html><b>" + Tr.f("Animasyon %d", i + 1) + "</b> <font color='" + Ui.hex(Ui.SUB) + "'>· " + Tr.f("%d kare", frames) + " · "
            + Tr.f("%.1f sn", a.durationMs() / 1000.0) + "</font></html>", 13, Font.PLAIN, Ui.TEXT);
        JComboBox<String> loop = new JComboBox<>(Tr.all(LED_LOOPS));
        int li = 0;
        for (int k = 0; k < LED_LOOP_VAL.length; k++) if (LED_LOOP_VAL[k] == a.loop && k != LED_WITH_SOUND) { li = k; break; }
        if (a.withSound) li = LED_WITH_SOUND;
        loop.setSelectedIndex(li);
        loop.setToolTipText(Tr.t("Sesle birlikte: tuşun sesi çaldığı sürece animasyon tekrar eder, ses bitince durur"));
        loop.addActionListener(e -> {
            int k = loop.getSelectedIndex();
            a.loop = LED_LOOP_VAL[k];
            a.withSound = k == LED_WITH_SOUND;
            ed.save();
        });
        JButton prev = Ui.ghost(null, Ui.icon(Ui.I.PLAY, 14, Ui.MINT), e -> ed.eng.previewAnim(a));
        prev.setToolTipText(Tr.t("Önizle"));
        JButton edit = Ui.button("Düzenle", Ui.icon(Ui.I.EDIT, 14, Ui.TEXT), e -> editAnim(i));
        JButton del = Ui.ghost(null, Ui.icon(Ui.I.TRASH, 15, Ui.RED), e -> {
            pack.editLeds(chain, id).remove(i);
            if (pack.ledsOf(chain, id).isEmpty()) pack.leds.remove(Pack.key(chain, id));
            ed.save();
            fill();
        });
        return rowBox(n, Ui.row(4, loop, prev, edit, del));
    }

    static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;"); }

    void addLib(boolean projectOnly) {
        List<Pickers.Choice> cs = Pickers.pickSound(this, pack, projectOnly);
        for (Pickers.Choice c : cs) {
            try {
                String n = c.file().getParentFile().equals(pack.soundsDir()) ? c.file().getName() : pack.addSoundFile(c.file(), c.nameInProject());
                pack.editSounds(chain, id).add(new Pack.Sound(n, 1, -1));
                ed.eng.loadSound(n);
            } catch (Exception e) { App.app.error("Ses eklenemedi", e); }
        }
        if (!cs.isEmpty()) { ed.save(); fill(); }
    }

    void addFile() {
        File[] fs = App.chooseFiles("Ses dosyası seç (wav, mp3, ogg, aiff)", true, ".wav", ".mp3", ".ogg", ".aif", ".aiff", ".flac");
        for (File f : fs) {
            if (Audio.get().load(f) == null) { App.app.toast(Tr.f("Bu dosya açılamadı: %s", f.getName())); continue; }
            try {
                String n = pack.addSoundFile(f);
                pack.editSounds(chain, id).add(new Pack.Sound(n, 1, -1));
                ed.eng.loadSound(n);
            } catch (Exception e) { App.app.error("Ses eklenemedi", e); }
        }
        if (fs.length > 0) { ed.save(); fill(); }
    }

    void editAnim(int index) {
        List<Led.Anim> l = pack.editLeds(chain, id);
        Led.Anim a = index >= 0 ? l.get(index) : new Led.Anim();
        FrameEditor fe = new FrameEditor(this, ed, a, id, res -> {
            if (index >= 0) l.set(index, res); else l.add(res);
            ed.save();
            fill();
        });
        fe.setVisible(true);
        if (pack.ledsOf(chain, id).isEmpty()) pack.leds.remove(Pack.key(chain, id));
    }
}
