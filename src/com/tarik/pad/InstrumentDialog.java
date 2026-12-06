package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.io.File;
import java.util.*;
import java.util.List;

/**
 * Enstruman ekleme: listeden enstrumani sec, boyutunu (kac x kac) ve yerini ayarla, yerlestir.
 * Onizlemede enstrumanin ustune tiklayinca calar, surukleyince tasinir.
 */
final class InstrumentDialog extends JDialog {
    final EditScreen ed;
    final Pack pack;
    final Pack.Inst editing;
    Pack.Inst cur;
    Instruments.Def def;
    List<Instruments.Cell> cells = List.of();
    final Map<Integer, Instruments.Cell> byId = new HashMap<>();
    final Map<String, Audio.Sample> prevCache = new HashMap<>();
    final PadView pv;
    int anchor = -1;
    boolean syncing;

    final JList<Object> list;
    final JLabel title = Ui.label(" ", 20, Font.BOLD, Ui.TEXT), size = Ui.label(" ", 13, Font.PLAIN, Ui.SUB);
    final JSpinner w = new JSpinner(new SpinnerNumberModel(8, 1, 8, 1)), h = new JSpinner(new SpinnerNumberModel(2, 1, 8, 1));
    final JLabel where = Ui.label(" ", 13, Font.PLAIN, Ui.TEXT);
    final JComboBox<String> layout = new JComboBox<>(), root = new JComboBox<>(Tr.all(Instruments.NOTES)),
        scale = new JComboBox<>(Tr.all(Instruments.SCALE_NAMES)), light = new JComboBox<>(Tr.all(Instruments.LIGHTS));
    final JSpinner octave = new JSpinner(new SpinnerNumberModel(0, -3, 3, 1));
    final JCheckBox overwrite = new JCheckBox(Tr.t("Dolu tuşların üstüne yaz"));
    final JLabel info = Ui.label(" ", 13, Font.PLAIN, Ui.MINT);
    final JComponent layoutRow, toneRow, scaleRow;
    final JProgressBar progress = new JProgressBar();
    final JButton place;

    static void open(EditScreen ed, int id, Pack.Inst existing) {
        new InstrumentDialog(ed, id, existing).setVisible(true);
    }

    InstrumentDialog(EditScreen ed, int id, Pack.Inst existing) {
        super(App.app.frame, Tr.t(existing != null ? "Enstrümanı düzenle" : "Enstrüman ekle"), ModalityType.APPLICATION_MODAL);
        this.ed = ed;
        this.pack = ed.pack;
        this.editing = existing;

        // ---- sol: liste ----
        DefaultListModel<Object> lm = new DefaultListModel<>();
        for (String g : Instruments.GROUPS) {
            lm.addElement(g);
            for (Instruments.Def d : Instruments.ALL) if (d.group().equals(g)) lm.addElement(d);
        }
        list = new JList<>(lm);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setBackground(Ui.PANEL);
        list.setCellRenderer((jl, v, i, sel, foc) -> {
            if (v instanceof String g) {
                JLabel l = Ui.label(Tr.t(g).toUpperCase(), 11, Font.BOLD, Ui.ACCENT);
                l.setBorder(BorderFactory.createEmptyBorder(i == 0 ? 4 : 14, 10, 4, 10));
                return l;
            }
            Instruments.Def d = (Instruments.Def) v;
            JPanel p = new JPanel(new BorderLayout(8, 0));
            p.setBackground(sel ? Ui.SEL : Ui.PANEL);
            p.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
            JLabel n = Ui.label(d.name(), 14, Font.PLAIN, sel ? Ui.ACCENT : Ui.TEXT);
            n.setIcon(Ui.swatch(Palette.fromRgb(d.rgb()), 12));
            n.setIconTextGap(8);
            p.add(n);
            p.add(Ui.label(d.w() + "×" + d.h(), 12, Font.PLAIN, Ui.SUB), BorderLayout.EAST);
            return p;
        });
        JScrollPane ls = new JScrollPane(list);
        ls.setBorder(BorderFactory.createEmptyBorder());
        ls.setPreferredSize(new Dimension(270, 600));
        ls.getVerticalScrollBar().setUnitIncrement(16);

        // ---- orta: onizleme ----
        pv = new PadView(App.app.model());
        pv.glide = true;
        pv.setColors(this::colors);
        pv.setDeco(this::deco);
        pv.setListener(new PadView.Listener() {
            public void down(int id, MouseEvent e) { mouse(id, e); }
            public void up(int id) { Audio.get().stop("enst-onizleme"); }
        });
        JLabel help = Ui.label("Enstrümanın üstüne tıkla: dinle · Sürükle: taşı · Boş bir yere tıkla: oraya taşı", 12, Font.PLAIN, Ui.SUB);
        help.setHorizontalAlignment(SwingConstants.CENTER);
        JPanel mid = new JPanel(new BorderLayout(0, 8));
        mid.setOpaque(false);
        mid.add(pv);
        mid.add(help, BorderLayout.SOUTH);

        // ---- sag: ayarlar ----
        JPanel side = Ui.col(0);
        side.setPreferredSize(new Dimension(320, 600));
        title.setAlignmentX(0); size.setAlignmentX(0);
        side.add(title);
        side.add(Box.createVerticalStrut(2));
        side.add(size);
        side.add(Box.createVerticalStrut(16));
        JPanel wh = Ui.row(8, Ui.label("Genişlik", 13, Font.PLAIN, Ui.SUB), w, Ui.label("×", 14, Font.BOLD, Ui.SUB),
            Ui.label("Yükseklik", 13, Font.PLAIN, Ui.SUB), h);
        side.add(SettingsDialog.labeled("Boyut (kaç tuşa kaç tuş)", wh));
        side.add(Box.createVerticalStrut(12));
        JButton[] arrows = {
            Ui.button(null, Ui.icon(Ui.I.ARROW_L), e -> moveBy(-1, 0)), Ui.button(null, Ui.icon(Ui.I.ARROW_U), e -> moveBy(0, -1)),
            Ui.button(null, Ui.icon(Ui.I.ARROW_D), e -> moveBy(0, 1)), Ui.button(null, Ui.icon(Ui.I.ARROW_R), e -> moveBy(1, 0))};
        JPanel ar = Ui.row(4, arrows);
        ar.add(Box.createHorizontalStrut(8));
        ar.add(where);
        side.add(SettingsDialog.labeled("Yer (oklarla ya da sürükleyerek taşı)", ar));
        side.add(Box.createVerticalStrut(12));
        layoutRow = SettingsDialog.labeled("Tuş dizilimi", layout);
        side.add(layoutRow);
        side.add(Box.createVerticalStrut(12));
        toneRow = SettingsDialog.labeled("Ton ve oktav", Ui.row(8, root, Ui.label("Oktav", 13, Font.PLAIN, Ui.SUB), octave));
        side.add(toneRow);
        side.add(Box.createVerticalStrut(12));
        scaleRow = SettingsDialog.labeled("Gam (renkli tuşlar bu gamın notaları)", scale);
        side.add(scaleRow);
        side.add(Box.createVerticalStrut(12));
        side.add(SettingsDialog.labeled("Basınca ışık", light));
        side.add(Box.createVerticalStrut(12));
        overwrite.setOpaque(false);
        overwrite.setAlignmentX(0);
        side.add(overwrite);
        side.add(Box.createVerticalStrut(8));
        info.setAlignmentX(0);
        side.add(info);
        side.add(Box.createVerticalGlue());
        progress.setAlignmentX(0);
        progress.setVisible(false);
        side.add(progress);

        // ---- alt ----
        place = Ui.primary(existing != null ? "Güncelle" : "Yerleştir", Ui.icon(Ui.I.CHECK, 16, Ui.ON_ACCENT), e -> place());
        JPanel btns = new JPanel(new BorderLayout());
        btns.setOpaque(false);
        JPanel right = Ui.row(8, Ui.button("Vazgeç", null, e -> dispose()), place);
        if (existing != null) {
            JButton rm = Ui.ghost("Enstrümanı kaldır", Ui.icon(Ui.I.TRASH, 16, Ui.RED), e -> {
                Instruments.remove(pack, existing);
                ed.save();
                App.app.toast("Enstrüman kaldırıldı");
                dispose();
            });
            btns.add(rm, BorderLayout.WEST);
        }
        btns.add(right, BorderLayout.EAST);

        JPanel root0 = new JPanel(new BorderLayout(18, 14));
        root0.setBackground(Ui.BG);
        Ui.pad(root0, 16, 16, 16, 18);
        root0.add(ls, BorderLayout.WEST);
        root0.add(mid, BorderLayout.CENTER);
        root0.add(side, BorderLayout.EAST);
        root0.add(btns, BorderLayout.SOUTH);
        setContentPane(root0);

        // ---- baslangic ----
        if (existing != null) {
            cur = existing.copy();
            def = Instruments.def(cur.type);
        } else {
            def = Instruments.ALL.get(0);
            int x = id >= 0 ? id % 8 : 0, y = id >= 0 ? id / 8 : 0;
            cur = Instruments.create(def, ed.chain(), x, y);
        }
        for (int i = 0; i < lm.size(); i++) if (lm.get(i) == def) list.setSelectedIndex(i);
        list.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || syncing) return;
            Object v = list.getSelectedValue();
            if (v instanceof String) {           // baslik secilemez: altindakine gec
                int i = list.getSelectedIndex();
                if (i + 1 < lm.size()) list.setSelectedIndex(i + 1);
                return;
            }
            if (v instanceof Instruments.Def d && d != def) choose(d);
        });
        w.addChangeListener(e -> { if (!syncing) { cur.w = (int) w.getValue(); cur.x = Math.min(cur.x, 8 - cur.w); refresh(); } });
        h.addChangeListener(e -> { if (!syncing) { cur.h = (int) h.getValue(); cur.y = Math.min(cur.y, 8 - cur.h); refresh(); } });
        layout.addActionListener(e -> {
            if (syncing || layout.getSelectedIndex() < 0) return;
            cur.layout = Instruments.MELODIC_LAYOUTS[layout.getSelectedIndex()];
            refresh();
        });
        root.addActionListener(e -> { if (!syncing) { cur.root = root.getSelectedIndex(); refresh(); } });
        scale.addActionListener(e -> { if (!syncing) { cur.scale = scale.getSelectedIndex(); refresh(); } });
        octave.addChangeListener(e -> { if (!syncing) { cur.octave = (int) octave.getValue(); refresh(); } });
        light.addActionListener(e -> { if (!syncing) cur.light = light.getSelectedIndex(); });
        overwrite.addActionListener(e -> refresh());
        syncControls();
        refresh();
        list.ensureIndexIsVisible(list.getSelectedIndex());

        setSize(1240, 760);
        setLocationRelativeTo(App.app.frame);
    }

    void choose(Instruments.Def d) {
        Pack.Inst n = Instruments.create(d, cur.chain, cur.x, cur.y);
        if (!d.drums()) { n.root = cur.root; n.scale = cur.scale; }
        // enstruman buyuyunce secilen yere sigmazsa iceri kaydir
        n.x = Math.max(0, Math.min(8 - n.w, cur.x));
        n.y = Math.max(0, Math.min(8 - n.h, cur.y));
        def = d;
        cur = n;
        prevCache.clear();
        syncControls();
        refresh();
    }

    void syncControls() {
        syncing = true;
        title.setText(def.name());
        w.setValue(cur.w);
        h.setValue(cur.h);
        layout.removeAllItems();
        for (int l : Instruments.MELODIC_LAYOUTS) layout.addItem(Tr.t(Instruments.LAYOUTS[l]));
        int li = 0;
        for (int i = 0; i < Instruments.MELODIC_LAYOUTS.length; i++) if (Instruments.MELODIC_LAYOUTS[i] == cur.layout) li = i;
        layout.setSelectedIndex(li);
        root.setSelectedIndex(cur.root);
        scale.setSelectedIndex(cur.scale);
        octave.setValue(cur.octave);
        light.setSelectedIndex(cur.light);
        boolean mel = def.kind() == Instruments.Kind.MELODIC;
        layoutRow.setVisible(mel);
        toneRow.setVisible(!def.drums());
        scaleRow.setVisible(!def.drums());
        syncing = false;
    }

    void refresh() {
        cells = Instruments.cells(cur);
        byId.clear();
        for (Instruments.Cell c : cells) byId.put(c.id(), c);
        size.setText(cur.w + " × " + cur.h + " · " + Tr.f("%d ses", cells.size()) + (def.drums() && cells.size() < cur.w * cur.h
            ? " " + Tr.f("(bu sette %d parça var)", def.parts().size()) : ""));
        where.setText(Tr.f("Satır %d, Sütun %d · Zincir %d", cur.y + 1, cur.x + 1, cur.chain + 1));
        int[] cf = Instruments.conflicts(pack, cur, editing);
        String t = "";
        if (cf[0] > 0) t += Tr.f(overwrite.isSelected() ? "%d tuş zaten dolu: üstüne yazılacak." : "%d tuş zaten dolu: atlanacak.", cf[0]) + " ";
        if (cf[1] > 0) t += Tr.f("%d tuş bir barın parçası: atlanacak.", cf[1]);
        info.setText(t.isEmpty() ? Tr.t("Hepsi boş tuşlara gelecek.") : "<html>" + t + "</html>");
        info.setForeground(t.isEmpty() ? Ui.MINT : Ui.ACCENT);
        pv.repaint();
    }

    // ================= onizleme =================

    int[] colors() {
        int[] o = new int[Model.COUNT];
        int ch = cur.chain;
        for (int id = 0; id < 64; id++) {
            boolean mine = editing != null && editing.chain == ch && editing.contains(id);
            if (pack.barAt(id) != null) o[id] = Palette.fromRgb(0x2A2440);
            else if (!mine && (!pack.soundsOf(ch, id).isEmpty() || !pack.ledsOf(ch, id).isEmpty() || pack.padColor[ch][id] != 0))
                o[id] = Palette.fromRgb(0x30333A);
        }
        for (Instruments.Cell c : cells) o[c.id()] = c.color();
        return o;
    }

    void deco(Graphics2D g, int id, Rectangle2D r) {
        if (!cur.contains(id)) return;
        Instruments.Cell c = byId.get(id);
        if (c != null) {
            float fs = (float) Math.max(8, r.getWidth() * 0.17);
            g.setFont(Ui.font(Font.BOLD, fs));
            FontMetrics fm = g.getFontMetrics();
            String t = c.label();
            while (t.length() > 2 && fm.stringWidth(t) > r.getWidth() - 6) t = t.substring(0, t.length() - 1);
            int rgb = Palette.rgb(c.color());
            double lum = ((rgb >> 16) & 255) * 0.3 + ((rgb >> 8) & 255) * 0.59 + (rgb & 255) * 0.11;
            g.setColor(lum > 140 ? new Color(0, 0, 0, 190) : new Color(255, 255, 255, 220));
            g.drawString(t, (float) (r.getCenterX() - fm.stringWidth(t) / 2.0), (float) (r.getCenterY() + fm.getAscent() / 3.0));
        }
        // bolgenin kenari
        g.setColor(Ui.ACCENT);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int row = id / 8, col = id % 8;
        double k = r.getWidth() * 0.09;
        double x0 = r.getX() - k, y0 = r.getY() - k, x1 = r.getMaxX() + k, y1 = r.getMaxY() + k;
        if (row == cur.y) g.draw(new Line2D.Double(x0, y0, x1, y0));
        if (row == cur.y + cur.h - 1) g.draw(new Line2D.Double(x0, y1, x1, y1));
        if (col == cur.x) g.draw(new Line2D.Double(x0, y0, x0, y1));
        if (col == cur.x + cur.w - 1) g.draw(new Line2D.Double(x1, y0, x1, y1));
    }

    void mouse(int id, MouseEvent e) {
        if (!Model.isGrid(id)) return;
        boolean fresh = e.getID() == MouseEvent.MOUSE_PRESSED;
        if (fresh) {
            anchor = id;
            if (cur.contains(id)) audition(id);
            else moveTo(id % 8 - cur.w / 2, id / 8 - cur.h / 2);
            return;
        }
        if (anchor < 0) return;
        Audio.get().stop("enst-onizleme");
        moveBy(id % 8 - anchor % 8, id / 8 - anchor / 8);
        anchor = id;
    }

    void moveBy(int dx, int dy) { moveTo(cur.x + dx, cur.y + dy); }

    void moveTo(int x, int y) {
        cur.x = Math.max(0, Math.min(8 - cur.w, x));
        cur.y = Math.max(0, Math.min(8 - cur.h, y));
        refresh();
    }

    void audition(int id) {
        Instruments.Cell c = byId.get(id);
        if (c == null) return;
        Audio.Sample s = prevCache.computeIfAbsent(c.sound(), k -> {
            File f = new File(pack.soundsDir(), k);
            Audio.Sample x = f.isFile() ? Audio.get().load(f) : null;
            return x != null ? x : Instruments.preview(c);
        });
        Audio.get().stop("enst-onizleme");
        Audio.get().play(s, c.sustain() ? 0 : 1, "enst-onizleme");
    }

    // ================= yerlestir =================

    void place() {
        List<Instruments.Cell> cs = cells;
        Pack.Inst in = cur;
        place.setEnabled(false);
        progress.setVisible(true);
        info.setText(Tr.t("Sesler hazırlanıyor…"));
        new SwingWorker<Void, Integer>() {
            @Override protected Void doInBackground() throws Exception {
                Instruments.render(pack, cs, v -> publish(v));
                for (Instruments.Cell c : cs) ed.eng.loadSound(c.sound());
                return null;
            }

            @Override protected void process(List<Integer> ch) { progress.setValue(ch.get(ch.size() - 1)); }

            @Override protected void done() {
                try {
                    get();
                    if (editing != null) Instruments.remove(pack, editing);
                    int n = Instruments.apply(pack, in, cs, overwrite.isSelected());
                    ed.save();
                    ed.reloadChains();
                    App.app.toast(Tr.f("%s yerleştirildi: %d tuş. Dene modunda ya da Launchpad'de çalabilirsin.", def.name(), n));
                    dispose();
                } catch (Exception ex) {
                    App.app.error("Enstrüman yerleştirilemedi", ex);
                    place.setEnabled(true);
                    progress.setVisible(false);
                }
            }
        }.execute();
    }

    @Override public void dispose() {
        Audio.get().stop("enst-onizleme");
        super.dispose();
    }
}
