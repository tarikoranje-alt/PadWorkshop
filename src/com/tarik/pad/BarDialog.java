package com.tarik.pad;

import javax.swing.*;
import java.awt.*;

/**
 * Bar ekleme: bir tustan baslayip yatay ya da dikey uzanan cubuk. Hangi efekti kontrol edecegini secersin;
 * calarken bara ne kadar ileriden basarsan efekt o kadar guclu olur.
 */
final class BarDialog {
    static void open(EditScreen ed, int start, Pack.Bar existing) {
        Pack pack = ed.pack;
        JDialog d = new JDialog(App.app.frame, Tr.t(existing == null ? "Bar ekle" : "Barı düzenle"), false);
        Pack.Bar bar = existing != null ? new Pack.Bar(existing.start, existing.dir, existing.len, existing.effect, existing.color)
            : new Pack.Bar(start, 'R', 2, "ses", Fx.ALL[0].color());
        if (existing != null) bar.sound = existing.sound;
        // ilk uygun yonu sec
        if (existing == null) for (char c : new char[]{'R', 'U', 'L', 'D'}) if (Pack.Bar.maxLen(start, c) >= 2) { bar.dir = c; break; }
        bar.len = Math.min(Math.max(bar.len, 2), Pack.Bar.maxLen(bar.start, bar.dir));
        if (existing == null) bar.len = Pack.Bar.maxLen(bar.start, bar.dir);

        JPanel p = Ui.col(0);
        p.setBackground(Ui.PANEL);
        p.setOpaque(true);
        Ui.pad(p, 18, 20, 16, 20);
        JLabel t = Ui.label(Tr.f("Satır %d, Sütun %d tuşundan başlayan bar", start / 8 + 1, start % 8 + 1), 16, Font.BOLD, Ui.TEXT);
        t.setAlignmentX(0);
        p.add(t);
        p.add(Box.createVerticalStrut(14));

        // ---- 1 yon ----
        p.add(step("1", "Hangi yöne uzansın?"));
        JSlider len = new JSlider(2, 8, bar.len);
        JLabel lenL = Ui.label("", 13, Font.PLAIN, Ui.TEXT);
        ButtonGroup g = new ButtonGroup();
        JPanel dirs = Ui.row(6);
        Object[][] ds = {{'L', Ui.I.ARROW_L, "Sola"}, {'R', Ui.I.ARROW_R, "Sağa"}, {'U', Ui.I.ARROW_U, "Yukarı"}, {'D', Ui.I.ARROW_D, "Aşağı"}};
        Runnable upd = () -> {
            int max = Pack.Bar.maxLen(bar.start, bar.dir);
            len.setMaximum(Math.max(2, max));
            len.setEnabled(max > 2);
            bar.len = Math.max(2, Math.min(bar.len, max));
            len.setValue(bar.len);
            lenL.setText(Tr.f("%d tuş", bar.len) + "  (" + Tr.t((bar.dir == 'L' || bar.dir == 'R') ? "yatay" : "dikey") + ")");
            ed.previewBar = bar;
            ed.pv.repaint();
        };
        for (Object[] o : ds) {
            char c = (Character) o[0];
            JToggleButton b = Ui.toggle((String) o[2], Ui.icon((Ui.I) o[1]));
            b.setEnabled(Pack.Bar.maxLen(bar.start, c) >= 2);
            b.setSelected(c == bar.dir);
            b.addActionListener(e -> { bar.dir = c; bar.len = Pack.Bar.maxLen(bar.start, c); upd.run(); });
            g.add(b);
            dirs.add(b);
        }
        dirs.setAlignmentX(0);
        p.add(dirs);
        p.add(Box.createVerticalStrut(14));

        // ---- 2 uzunluk ----
        p.add(step("2", "Ne kadar uzasın?"));
        len.setOpaque(false);
        len.setSnapToTicks(true);
        len.setMajorTickSpacing(1);
        len.addChangeListener(e -> { bar.len = len.getValue(); lenL.setText(Tr.f("%d tuş", bar.len)); ed.previewBar = bar; ed.pv.repaint(); });
        JPanel lr = new JPanel(new BorderLayout(10, 0));
        lr.setOpaque(false);
        lr.add(len);
        lr.add(lenL, BorderLayout.EAST);
        lr.setAlignmentX(0);
        lr.setMaximumSize(new Dimension(420, 40));
        p.add(lr);
        p.add(Box.createVerticalStrut(14));

        // ---- 3 efekt ----
        p.add(step("3", "Bu bar neyi kontrol etsin?"));
        DefaultListModel<Fx.Def> lm = new DefaultListModel<>();
        lm.addElement(Fx.LOOP);
        for (Fx.Def f : Fx.ALL) lm.addElement(f);
        JList<Fx.Def> list = new JList<>(lm);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override public Component getListCellRendererComponent(JList<?> l, Object v, int i, boolean s, boolean f) {
                super.getListCellRendererComponent(l, v, i, s, f);
                Fx.Def x = (Fx.Def) v;
                setText("<html><b>" + x.name() + "</b> &nbsp;<font color='" + Ui.hex(Ui.SUB) + "'>" + x.desc() + "</font></html>");
                setIcon(Ui.swatch(x.color(), 14));
                setIconTextGap(10);
                if (x == Fx.LOOP) setText("<html><b>" + x.name() + "</b> <font color='" + Ui.hex(Ui.ACCENT) + "'>" + Tr.t("YENİ") + "</font> &nbsp;<font color='"
                    + Ui.hex(Ui.SUB) + "'>" + x.desc() + "</font></html>");
                setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 8));
                return this;
            }
        });
        list.setSelectedIndex(bar.sound != null ? 0 : Fx.index(bar.effect) + 1);
        JScrollPane sp = new JScrollPane(list);
        sp.setPreferredSize(new Dimension(440, 250));
        sp.setAlignmentX(0);
        p.add(sp);
        p.add(Box.createVerticalStrut(10));

        // ---- dongu sesi (yalnizca "Dongu sesi" seciliyse) ----
        JLabel loopName = Ui.label("", 13, Font.BOLD, Ui.TEXT);
        Runnable showLoop = () -> {
            loopName.setText(bar.sound == null ? Tr.t("Döngü seçilmedi") : Tr.f("Döngü: %s", bar.sound));
            loopName.setForeground(bar.sound == null ? Ui.ACCENT : Ui.MINT);
        };
        java.util.function.Consumer<java.io.File[]> takeFiles = fs -> {
            if (fs == null || fs.length == 0) return;
            try {
                String n = fs[0].getParentFile().equals(pack.soundsDir()) ? fs[0].getName() : pack.addSoundFile(fs[0]);
                ed.eng.loadSound(n);
                bar.sound = n;
                showLoop.run();
            } catch (Exception ex) { App.app.error("Ses eklenemedi", ex); }
        };
        JButton lib = Ui.button("Hazır döngülerden", Ui.icon(Ui.I.MUSIC), e -> {
            java.util.List<Pickers.Choice> cs = Pickers.pickSound(d, pack, false, "Ritim döngüleri");
            if (cs.isEmpty()) return;
            Pickers.Choice c = cs.get(0);
            try {
                String n = c.file().getParentFile().equals(pack.soundsDir()) ? c.file().getName() : pack.addSoundFile(c.file(), c.nameInProject());
                ed.eng.loadSound(n);
                bar.sound = n;
                showLoop.run();
            } catch (Exception ex) { App.app.error("Ses eklenemedi", ex); }
        });
        JButton fromPc = Ui.button("Bilgisayardan", Ui.icon(Ui.I.FOLDER), e ->
            takeFiles.accept(App.chooseFiles("Döngü dosyası seç (wav, mp3, ogg)", false, ".wav", ".mp3", ".ogg", ".aif", ".aiff", ".flac")));
        JButton fromProj = Ui.button("Projedekilerden", Ui.icon(Ui.I.LIST), e -> {
            java.util.List<Pickers.Choice> cs = Pickers.pickSound(d, pack, true);
            if (!cs.isEmpty()) takeFiles.accept(new java.io.File[]{cs.get(0).file()});
        });
        JButton listen = Ui.ghost("Dinle", Ui.icon(Ui.I.PLAY, 14, Ui.MINT), e -> {
            if (bar.sound == null) return;
            Audio.get().stop("onizleme");
            Audio.get().play(Audio.get().load(pack.soundFile(bar.sound)), 1, "onizleme");
        });
        JPanel loopBox = Ui.col(0);
        loopBox.setAlignmentX(0);
        JPanel lb1 = Ui.row(8, loopName, listen), lb2 = Ui.row(6, lib, fromPc, fromProj);
        lb1.setAlignmentX(0); lb2.setAlignmentX(0);
        loopBox.add(lb1);
        loopBox.add(Box.createVerticalStrut(6));
        loopBox.add(lb2);
        loopBox.add(Box.createVerticalStrut(10));
        p.add(loopBox);
        showLoop.run();
        p.add(Box.createVerticalStrut(2));

        // ---- renk ----
        JButton col = Ui.button(Tr.t("Barın rengi"), Ui.swatch(bar.color, 16), null);
        col.addActionListener(e -> {
            int c = Pickers.pickColor(col, Tr.t("Barın rengi"), bar.color);
            if (c > 0) { bar.color = c; col.setIcon(Ui.swatch(c, 16)); }
        });
        JLabel how = Ui.label(" ", 12, Font.PLAIN, Ui.SUB);
        Runnable kind = () -> {
            boolean loop = list.getSelectedValue() == Fx.LOOP;
            loopBox.setVisible(loop);
            how.setText(Tr.t(loop
                ? "<html>Çalarken: barın başına basınca döngü kısık başlar, sonuna doğru bastıkça sesi artar.<br>Sadece bu döngünün sesi değişir. Başındaki tuşa tekrar basınca döngü durur.</html>"
                : "<html>Çalarken: barın başına basarsan efekt hafif, sonuna basarsan en güçlü olur.<br>Başındaki tuşa tekrar basınca efekt kapanır.</html>"));
            if (d.isVisible()) d.pack();
        };
        list.addListSelectionListener(e -> {
            Fx.Def f = list.getSelectedValue();
            if (f == null) return;
            bar.effect = f.key();
            bar.color = f.color();
            col.setIcon(Ui.swatch(bar.color, 16));
            kind.run();
        });
        JPanel cr = Ui.row(8, col);
        cr.setAlignmentX(0);
        p.add(cr);
        p.add(Box.createVerticalStrut(8));
        kind.run();
        how.setAlignmentX(0);
        p.add(how);
        p.add(Box.createVerticalStrut(14));

        JButton cancel = Ui.button("Vazgeç", null, e -> d.dispose());
        JButton ok = Ui.primary(existing == null ? "Barı ekle" : "Kaydet", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> {
            boolean loop = list.getSelectedValue() == Fx.LOOP;
            if (loop && bar.sound == null) {
                JOptionPane.showMessageDialog(d, Tr.t("Önce bir döngü seç: Hazır döngülerden, Bilgisayardan ya da Projedekilerden."), Tr.t("Döngü"), JOptionPane.WARNING_MESSAGE);
                return;
            }
            if (!loop) bar.sound = null;
            for (Pack.Bar o : pack.bars) {
                if (o == existing) continue;
                for (int i = 0; i < bar.len; i++) if (o.indexOf(bar.cell(i)) >= 0) {
                    JOptionPane.showMessageDialog(d, Tr.t("Bu bar başka bir barın üstüne geliyor. Yönünü ya da uzunluğunu değiştir."),
                        Tr.t("Çakışma"), JOptionPane.WARNING_MESSAGE);
                    return;
                }
            }
            int busy = 0;
            for (int i = 0; i < bar.len; i++) if (!pack.soundsOf(ed.chain(), bar.cell(i)).isEmpty()) busy++;
            if (busy > 0 && JOptionPane.showConfirmDialog(d, Tr.f("%d tuşta ses var. Bar olan tuşlar ses çalmaz, efekt ayarlar. Devam edilsin mi?", busy),
                Tr.t("Dikkat"), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            if (existing != null) {
                if (existing.sound != null) ed.eng.stopBarLoop(existing);
                else Audio.get().setLevel(existing.effect, Fx.def(existing.effect).def());
                pack.bars.remove(existing);
            }
            pack.bars.add(bar);
            if (bar.sound == null) Audio.get().setLevel(bar.effect, Fx.def(bar.effect).def());
            ed.save();
            d.dispose();
            App.app.toast(Tr.f("%s barı eklendi. Dene modunda ya da Launchpad'de basıp dinle.", EditScreen.barName(bar)));
        });
        JPanel btns = Ui.row(8, cancel, ok);
        btns.setAlignmentX(0);
        p.add(btns);

        d.setContentPane(p);
        d.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent e) { ed.previewBar = null; ed.pv.repaint(); Audio.get().stop("onizleme"); }
        });
        d.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        upd.run();
        d.pack();
        // Launchpad gorunsun diye pencereyi saga yasla
        Rectangle fb = App.app.frame.getBounds();
        d.setLocation(fb.x + fb.width - d.getWidth() - 20, fb.y + 90);
        d.setVisible(true);
    }

    static JComponent step(String n, String t) {
        JLabel l = Ui.label("<html><font color='" + Ui.hex(Ui.ACCENT) + "'><b>" + n + "</b></font>&nbsp;&nbsp;" + Tr.t(t) + "</html>", 14, Font.BOLD, Ui.TEXT);
        l.setAlignmentX(0);
        return Ui.pad(l, 0, 0, 6, 0);
    }
}
