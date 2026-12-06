package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.util.List;
import java.util.Map;

/** Ayarlar: hangi MIDI aygiti (genelde Otomatik yeter), veri klasoru. */
final class SettingsDialog {
    static void open() {
        App a = App.app;
        Midi m = a.engine.midi;
        JDialog d = new JDialog(a.frame, Tr.t("Ayarlar"), true);
        JPanel p = Ui.col(0);
        Ui.pad(p, 22, 24, 18, 24);

        // ---- gorunum ----
        JLabel gh = Ui.label("Görünüm", 17, Font.BOLD, Ui.TEXT);
        gh.setAlignmentX(0);
        p.add(gh);
        p.add(Box.createVerticalStrut(10));
        // dil: etiket hep iki dilde, kimse kendi dilini bulamamazlik etmesin
        String[] langNames = new String[Tr.LANGS.length];
        for (int i = 0; i < langNames.length; i++) langNames[i] = Tr.LANGS[i][1];
        JComboBox<String> lang = new JComboBox<>(langNames);
        for (int i = 0; i < Tr.LANGS.length; i++) if (Tr.LANGS[i][0].equals(Tr.lang())) lang.setSelectedIndex(i);
        p.add(labeled(Tr.lang().equals("en") ? "Language" : Tr.t("Dil") + " / Language", lang));
        p.add(Box.createVerticalStrut(10));
        JComboBox<Ui.Theme> theme = new JComboBox<>(Ui.THEMES);
        theme.setSelectedItem(Ui.theme);
        theme.setRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s0, boolean f) {
                super.getListCellRendererComponent(l, v, i, s0, f);
                Ui.Theme t = (Ui.Theme) v;
                setText(Tr.t(t.name()));
                setIcon(themeIcon(t));
                setIconTextGap(10);
                setBorder(BorderFactory.createEmptyBorder(4, 6, 4, 6));
                return this;
            }
        });
        p.add(labeled("Tema", theme));
        p.add(Box.createVerticalStrut(10));
        String[] textNames = Tr.all("Normal", "Büyük", "Çok büyük");
        float[] textVals = {1f, 1.15f, 1.3f};
        JComboBox<String> text = new JComboBox<>(textNames);
        for (int i = 0; i < textVals.length; i++) if (Math.abs(textVals[i] - Ui.textScale) < 0.01) text.setSelectedIndex(i);
        p.add(labeled("Yazı boyutu", text));
        JComboBox<String> scale = new JComboBox<>(Tr.all("Otomatik (ekrana göre)", "Normal (1×)", "Büyük (2×)", "Çok büyük (3×)"));
        String[] scaleVals = {"oto", "1", "2", "3"};
        String curScale = a.prefs.getProperty("olcek", "oto");
        for (int i = 0; i < scaleVals.length; i++) if (scaleVals[i].equals(curScale)) scale.setSelectedIndex(i);
        if (!Midi.mac()) {
            p.add(Box.createVerticalStrut(10));
            p.add(labeled(Tr.f("Ekran boyutu (şu an %d×; değişince uygulama yeniden açılır)", Math.round(App.currentScale())), scale));
        }
        p.add(Box.createVerticalStrut(22));

        JLabel mh = Ui.label("Launchpad bağlantısı", 17, Font.BOLD, Ui.TEXT);
        mh.setAlignmentX(0);
        p.add(mh);
        p.add(Box.createVerticalStrut(8));

        JLabel st = Ui.label(m.connected() ? Tr.f("Bağlı: %s", m.deviceName()) : "Launchpad bağlı değil", 15, Font.BOLD,
            m.connected() ? Ui.MINT : Ui.SUB);
        st.setAlignmentX(0);
        p.add(st);
        p.add(Box.createVerticalStrut(14));

        JComboBox<String> in = combo(Midi.names(true), m.forcedIn);
        JComboBox<String> out = combo(Midi.names(false), m.forcedOut);
        p.add(labeled("Tuşları okuyacağı aygıt", in));
        p.add(Box.createVerticalStrut(10));
        p.add(labeled("Işıkları yakacağı aygıt", out));
        p.add(Box.createVerticalStrut(6));
        JLabel hint = Ui.label("<html>Çoğu zaman <b>Otomatik</b> doğrusunu bulur. Launchpad X'te \"MIDI\" yazanı seç, \"DAW\" yazanı değil.</html>",
            12, Font.PLAIN, Ui.SUB);
        hint.setAlignmentX(0);
        p.add(hint);
        p.add(Box.createVerticalStrut(18));

        JButton folder = Ui.button("Şarkı klasörünü aç", Ui.icon(Ui.I.FOLDER), e -> App.openFile(App.projectsDir()));
        folder.setAlignmentX(0);
        p.add(folder);
        p.add(Box.createVerticalStrut(18));

        JButton ok = Ui.primary("Kaydet", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> {
            String i = in.getSelectedIndex() <= 0 ? "" : (String) in.getSelectedItem();
            String o = out.getSelectedIndex() <= 0 ? "" : (String) out.getSelectedItem();
            m.forcedIn = i; m.forcedOut = o;
            a.prefs.setProperty("midiIn", i);
            a.prefs.setProperty("midiOut", o);
            Ui.Theme t = (Ui.Theme) theme.getSelectedItem();
            float tx = textVals[text.getSelectedIndex()];
            String sc = scaleVals[scale.getSelectedIndex()];
            boolean look = t != Ui.theme || Math.abs(tx - Ui.textScale) > 0.01;
            boolean scaleChanged = !Midi.mac() && !sc.equals(curScale)
                && Math.round(App.currentScale()) != (sc.equals("oto") ? App.autoScale() : Integer.parseInt(sc));
            a.prefs.setProperty("tema", t.key());
            a.prefs.setProperty("yazi", String.valueOf(tx));
            a.prefs.setProperty("olcek", sc);
            String newLang = Tr.LANGS[lang.getSelectedIndex()][0];
            boolean langChanged = !newLang.equals(Tr.lang());
            a.prefs.setProperty("dil", newLang);
            a.savePrefs();
            m.reconnect();
            d.dispose();
            if (langChanged) {      // yeni dilde sor: kullanici o dili okuyabiliyor
                Map<String, String> nl = Tr.load(newLang);
                String q = nl.getOrDefault("Dil uygulama yeniden açılınca değişir. Şimdi yeniden açılsın mı?",
                    "Dil uygulama yeniden açılınca değişir. Şimdi yeniden açılsın mı?");
                if (JOptionPane.showConfirmDialog(a.frame, q, langNames[lang.getSelectedIndex()], JOptionPane.YES_NO_OPTION)
                    == JOptionPane.YES_OPTION) { a.restart(); return; }
            } else if (scaleChanged) {
                if (JOptionPane.showConfirmDialog(a.frame, Tr.t("Ekran boyutu uygulama yeniden açılınca değişir. Şimdi yeniden açılsın mı?"),
                    Tr.t("Ekran boyutu"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) { a.restart(); return; }
            }
            if (look) {
                Ui.apply(t);
                Ui.textScale = tx;
                a.applyLook();
                a.toast(Tr.f("Tema: %s", Tr.t(t.name())));
            }
        });
        JButton cancel = Ui.button("Kapat", null, e -> d.dispose());
        JPanel btns = Ui.row(8, cancel, ok);
        btns.setAlignmentX(0);
        p.add(btns);
        JLabel ver = Ui.label(App.NAME + " " + App.VERSION, 11, Font.PLAIN, Ui.HINT);
        ver.setAlignmentX(0);
        p.add(Box.createVerticalStrut(10));
        p.add(ver);

        d.setContentPane(p);
        p.setBackground(Ui.PANEL);
        p.setOpaque(true);
        d.pack();
        d.setMinimumSize(new Dimension(480, d.getHeight()));
        d.setLocationRelativeTo(a.frame);
        d.setVisible(true);
    }

    /** Temanin kucuk ornegi: arka plan, kart ve vurgu rengi. */
    static Icon themeIcon(Ui.Theme t) {
        return new Icon() {
            public int getIconWidth() { return 46; }
            public int getIconHeight() { return 18; }
            public void paintIcon(Component c, Graphics g0, int x, int y) {
                Graphics2D g = (Graphics2D) g0.create();
                Ui.aa(g);
                g.setColor(new Color(t.bg()));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(x, y, 46, 18, 8, 8));
                g.setColor(new Color(t.cardHi()));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(x + 4, y + 4, 14, 10, 4, 4));
                g.setColor(new Color(t.accent()));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(x + 21, y + 4, 10, 10, 4, 4));
                g.setColor(new Color(t.mint()));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(x + 33, y + 4, 9, 10, 4, 4));
                g.dispose();
            }
        };
    }

    static JComboBox<String> combo(List<String> names, String sel) {
        JComboBox<String> c = new JComboBox<>();
        c.addItem(Tr.t("Otomatik"));
        for (String n : names) c.addItem(n);
        if (sel != null && !sel.isEmpty()) c.setSelectedItem(sel);
        return c;
    }

    static JComponent labeled(String t, JComponent c) {
        JPanel p = new JPanel(new BorderLayout(0, 5));
        p.setOpaque(false);
        p.add(Ui.label(t, 14, Font.PLAIN, Ui.SUB), BorderLayout.NORTH);
        p.add(c);
        p.setAlignmentX(0);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, p.getPreferredSize().height));
        return p;
    }
}
