package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Sarki yapma / duzenleme ekrani. Ortada calma ekranindaki gibi Launchpad durur;
 * bir tusa tiklayinca iki secenek cikar: "Ses ve animasyon" ya da "Bar ekle".
 */
public final class EditScreen extends JPanel implements App.Screen {
    final Pack pack;
    final Engine eng = App.app.engine;
    final PadView pv;
    private final JPanel chainBar = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 4));
    private final JLabel info = Ui.label(" ", 13, Font.PLAIN, Ui.SUB);
    private final JToggleButton modeEdit = Ui.toggle("Düzenle", Ui.icon(Ui.I.EDIT)), modeTry = Ui.toggle("Dene", Ui.icon(Ui.I.HAND));
    private final JLabel title;
    Pack.Bar previewBar;
    private int chain;
    private static List<Pack.Sound> clipSounds;
    private static List<Led.Anim> clipLeds;

    public EditScreen(Pack p, boolean load) {
        super(new BorderLayout());
        pack = p;
        setBackground(Ui.BG);

        // ---- ust ----
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        Ui.pad(top, 14, 18, 4, 18);
        JButton back = Ui.ghost(null, Ui.icon(Ui.I.BACK, 20, Ui.TEXT), e -> App.app.showHome());
        title = Ui.label(p.title, 18, Font.BOLD, Ui.TEXT);
        JLabel sub = Ui.label("Şarkı yapma ekranı", 12, Font.PLAIN, Ui.ACCENT);
        JPanel tt = Ui.col(0);
        title.setAlignmentX(0); sub.setAlignmentX(0);
        tt.add(sub); tt.add(title);
        top.add(Ui.row(8, back, tt), BorderLayout.WEST);

        Ui.Card seg = new Ui.Card(new FlowLayout(FlowLayout.CENTER, 4, 4)).bg(Ui.PANEL);
        ButtonGroup g = new ButtonGroup();
        g.add(modeEdit); g.add(modeTry);
        modeEdit.setSelected(true);
        modeEdit.setToolTipText(Tr.t("Tuşa tıklayınca ses/animasyon/bar menüsü açılır"));
        modeTry.setToolTipText(Tr.t("Tuşa tıklayınca çalar (Launchpad'de her zaman çalar)"));
        seg.add(modeEdit); seg.add(modeTry);
        JPanel sw = new JPanel(new GridBagLayout());
        sw.setOpaque(false);
        sw.add(seg);
        top.add(sw, BorderLayout.CENTER);

        JButton proj = Ui.button("Proje", Ui.icon(Ui.I.LIST), null);
        proj.addActionListener(e -> projectMenu().show(proj, 0, proj.getHeight()));
        JButton play = Ui.primary("Çal", Ui.icon(Ui.I.PLAY, 14, Ui.ON_ACCENT), e -> { save(); App.app.showPlay(pack); });
        top.add(Ui.row(8, proj, play), BorderLayout.EAST);

        JPanel north = new JPanel(new BorderLayout());
        north.setOpaque(false);
        north.add(top, BorderLayout.NORTH);
        chainBar.setOpaque(false);
        north.add(chainBar, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);

        // ---- launchpad ----
        pv = new PadView(App.app.model());
        pv.glide = false;
        pv.setColors(this::colors);
        pv.setPressed(eng::isPressed);
        pv.setDeco(this::deco);
        pv.setListener(new PadView.Listener() {
            public void down(int id, MouseEvent e) {
                if (modeTry.isSelected() || SwingUtilities.isMiddleMouseButton(e)) { eng.press(id, Engine.SRC_USER); return; }
                pv.selected = id;
                showInfo(id);
                if (Model.isGrid(id)) padMenu(id).show(pv, e.getX(), e.getY());
                else sideMenu(id).show(pv, e.getX(), e.getY());
            }
            public void up(int id) { if (modeTry.isSelected()) eng.release(id, Engine.SRC_USER); }
        });
        pv.live(true);
        eng.onPressVisual = pv::ripple;
        add(Ui.pad(pv, 0, 20, 0, 20), BorderLayout.CENTER);

        info.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel hint = Ui.label("Bir tuşa tıkla: ses/animasyon, bar ya da enstrüman ekle · Yan tuşlara tıklayıp renk ver · Launchpad'inde bastığın tuş çalar",
            12, Font.PLAIN, Ui.HINT);
        hint.setHorizontalAlignment(SwingConstants.CENTER);
        JPanel south = new JPanel(new GridLayout(2, 1, 0, 4));
        south.setOpaque(false);
        Ui.pad(south, 6, 20, 16, 20);
        south.add(info);
        south.add(hint);
        add(south, BorderLayout.SOUTH);

        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "geri");
        getActionMap().put("geri", new AbstractAction() { public void actionPerformed(java.awt.event.ActionEvent e) { App.app.showHome(); } });

        eng.onState = () -> SwingUtilities.invokeLater(this::syncChain);
        if (load) new Thread(() -> eng.open(pack, null), "yukle").start();
        else eng.setMode(Engine.Mode.FREE);
        chain = 0;
        buildChains();
    }

    // ================= gorunum =================

    int[] colors() {
        int[] live = eng.display();
        int[] o = live.clone();
        if (eng.pack() != pack) return o;
        for (int id = 0; id < 64; id++) {
            if (o[id] != 0) continue;
            boolean s = !pack.soundsOf(chain, id).isEmpty(), l = !pack.ledsOf(chain, id).isEmpty();
            if (s && l) o[id] = Palette.fromRgb(0x1E4A40);
            else if (s) o[id] = Palette.fromRgb(0x4A3A1C);
            else if (l) o[id] = Palette.fromRgb(0x23305A);
        }
        return o;
    }

    private java.util.Map<Integer, String> labels = new java.util.HashMap<>();
    private int labelsChain = -1, labelsHash;

    String instLabel(int id) {
        int hsh = pack.insts.size() * 31 + pack.insts.stream().mapToInt(i -> i.line().hashCode()).sum();
        if (labelsChain != chain || labelsHash != hsh) {
            labels = new java.util.HashMap<>();
            for (Pack.Inst i : pack.insts)
                if (i.chain == chain) for (Instruments.Cell c : Instruments.cells(i)) labels.put(c.id(), c.label());
            labelsChain = chain;
            labelsHash = hsh;
        }
        return labels.get(id);
    }

    void deco(Graphics2D g, int id, Rectangle2D r) {
        String lab = Model.isGrid(id) ? instLabel(id) : null;
        if (lab != null && !pack.soundsOf(chain, id).isEmpty()) {
            g.setFont(Ui.font(Font.BOLD, (float) Math.max(8, r.getWidth() * 0.16)));
            FontMetrics fm = g.getFontMetrics();
            while (lab.length() > 2 && fm.stringWidth(lab) > r.getWidth() - 8) lab = lab.substring(0, lab.length() - 1);
            int[] d = eng.display();
            int rgb = Palette.rgb(d[id]);
            double lum = ((rgb >> 16) & 255) * 0.3 + ((rgb >> 8) & 255) * 0.59 + (rgb & 255) * 0.11;
            g.setColor(lum > 140 ? new Color(0, 0, 0, 170) : new Color(255, 255, 255, 200));
            g.drawString(lab, (float) (r.getX() + r.getWidth() * 0.12), (float) (r.getY() + r.getHeight() * 0.12 + fm.getAscent()));
        }
        if (Model.isGrid(id)) {
            boolean s = !pack.soundsOf(chain, id).isEmpty(), l = !pack.ledsOf(chain, id).isEmpty();
            double k = r.getWidth() * 0.26;
            if (s) Ui.icon(Ui.I.MUSIC, (int) k, new Color(255, 255, 255, 150)).paintIcon(pv, g, (int) (r.getX() + k * 0.35), (int) (r.getMaxY() - k * 1.35));
            if (l) Ui.icon(Ui.I.LIGHT, (int) k, new Color(255, 255, 255, 150)).paintIcon(pv, g, (int) (r.getMaxX() - k * 1.35), (int) (r.getMaxY() - k * 1.35));
        }
        Pack.Bar b = previewBar;
        if (b != null && b.indexOf(id) >= 0) {
            g.setColor(Ui.ACCENT);
            g.setStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{6, 5}, 0));
            g.draw(new RoundRectangle2D.Double(r.getX() + 2, r.getY() + 2, r.getWidth() - 4, r.getHeight() - 4, 10, 10));
            int i = b.indexOf(id);
            g.setFont(Ui.font(Font.BOLD, (float) (r.getHeight() * 0.28)));
            String t = Math.round((i + 1) * 100.0 / b.len) + "%";
            FontMetrics fm = g.getFontMetrics();
            g.setColor(Color.WHITE);
            g.drawString(t, (float) (r.getCenterX() - fm.stringWidth(t) / 2.0), (float) (r.getCenterY() + fm.getAscent() / 3.0));
        }
    }

    void showInfo(int id) {
        if (Model.isGrid(id)) {
            int ns = pack.soundsOf(chain, id).size(), nl = pack.ledsOf(chain, id).size();
            Pack.Bar b = pack.barAt(id);
            String s = Tr.f("Satır %d, Sütun %d · Zincir %d", id / 8 + 1, id % 8 + 1, chain + 1) + " · "
                + (ns == 0 ? Tr.t("ses yok") : Tr.f("%d ses", ns)) + " · " + (nl == 0 ? Tr.t("animasyon yok") : Tr.f("%d animasyon", nl))
                + (b != null ? " · " + Tr.f("%s barının parçası", barName(b)) : "");
            info.setText(s);
        } else info.setText(sideName(id));
    }

    static String barName(Pack.Bar b) {
        return b.sound != null ? Tr.f("Döngü (%s)", b.sound.replaceFirst("\\.[^.]+$", "")) : Fx.def(b.effect).name();
    }

    static String sideName(int id) {
        if (id == Model.LOGO) return Tr.t("Logo");
        int m = Model.mc(id);
        if (m <= 8) return Tr.f("Üst tuş %d", m);
        if (m <= 16) return Tr.f("Sağ tuş %d (zincir %d)", m - 8, m - 8);
        if (m <= 24) return Tr.f("Alt tuş %d", 25 - m);
        return Tr.f("Sol tuş %d", 33 - m);
    }

    // ================= zincirler =================

    void buildChains() {
        chainBar.removeAll();
        ButtonGroup g = new ButtonGroup();
        for (int c = 0; c < pack.chains; c++) {
            int cc = c;
            JToggleButton b = Ui.toggle(Tr.f("Zincir %d", c + 1), null);
            b.putClientProperty("FlatLaf.style", Ui.chipStyle());
            b.setFont(Ui.font(Font.PLAIN, 13));
            b.setSelected(c == chain);
            b.addActionListener(e -> setChain(cc));
            g.add(b);
            chainBar.add(b);
        }
        if (pack.chains < Pack.MAX_CHAINS) {
            JButton add = Ui.ghost("Zincir ekle", Ui.icon(Ui.I.PLUS, 14, Ui.SUB), e -> {
                pack.chains++;
                save();
                buildChains();
                setChain(pack.chains - 1);
                App.app.toast(Tr.f("Zincir %1$d eklendi. Launchpad'de sağdaki %1$d. tuş bu zinciri açar.", pack.chains));
            });
            add.setFont(Ui.font(Font.PLAIN, 13));
            add.setForeground(Ui.SUB);
            chainBar.add(add);
        }
        chainBar.revalidate();
        chainBar.repaint();
    }

    void setChain(int c) {
        chain = c;
        eng.setChain(c);
        buildChains();
        pv.repaint();
    }

    void syncChain() {
        int c = eng.chain();
        if (c != chain && eng.pack() == pack) { chain = c; buildChains(); }
    }

    // ================= menuler =================

    JPopupMenu padMenu(int id) {
        JPopupMenu m = new JPopupMenu();
        JMenuItem head = new JMenuItem(Tr.f("Satır %d · Sütun %d", id / 8 + 1, id % 8 + 1));
        head.setEnabled(false);
        m.add(head);
        m.addSeparator();
        JMenuItem sa = new JMenuItem(Tr.t("Ses ve animasyon…"), Ui.icon(Ui.I.MUSIC));
        sa.setFont(Ui.font(Font.BOLD, 14));
        sa.addActionListener(e -> new KeyDialog(this, chain, id).setVisible(true));
        JMenuItem bar = new JMenuItem(Tr.t("Bar ekle…"), Ui.icon(Ui.I.BAR));
        bar.setFont(Ui.font(Font.BOLD, 14));
        bar.addActionListener(e -> BarDialog.open(this, id, null));
        JMenuItem sl = new JMenuItem(Tr.t(pack.song != null ? "Şarkıdan parça…" : "Şarkı ekle, parça parça ver…"), Ui.icon(Ui.I.AUTO));
        sl.setFont(Ui.font(Font.BOLD, 14));
        sl.setToolTipText(Tr.t("Bir şarkının sıradaki parçasını bu tuşa ver; sonraki tuş kaldığı yerden devam eder"));
        sl.addActionListener(e -> SongDialogs.slice(App.app.frame, this, id, this::save));
        JMenuItem in = new JMenuItem(Tr.t("Enstrüman ekle…"), Ui.icon(Ui.I.STEPS));
        in.setFont(Ui.font(Font.BOLD, 14));
        in.setToolTipText(Tr.t("Hazır piyano, davul seti, gitar… Tuşları enstrümana benzer dizilir"));
        in.addActionListener(e -> InstrumentDialog.open(this, id, null));
        m.add(sa);
        m.add(bar);
        m.add(in);
        m.add(sl);
        Pack.Inst ins = pack.instAt(chain, id);
        if (ins != null) {
            Instruments.Def d = Instruments.def(ins.type);
            String n = d != null ? d.name() : ins.type;
            m.addSeparator();
            JMenuItem ie = new JMenuItem(Tr.f("%s: düzenle / taşı / boyutla…", n), Ui.icon(Ui.I.EDIT));
            ie.addActionListener(e -> InstrumentDialog.open(this, id, ins));
            JMenuItem ir = new JMenuItem(Tr.f("%s: kaldır", n), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            ir.addActionListener(e -> { Instruments.remove(pack, ins); save(); App.app.toast(Tr.f("%s kaldırıldı", n)); });
            m.add(ie); m.add(ir);
        }
        Pack.Bar b = pack.barAt(id);
        if (b != null) {
            m.addSeparator();
            JMenuItem be = new JMenuItem(Tr.f("Barı düzenle (%s)…", barName(b)), Ui.icon(Ui.I.EDIT));
            be.addActionListener(e -> BarDialog.open(this, b.start, b));
            JMenuItem bd = new JMenuItem(Tr.t("Barı sil"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            bd.addActionListener(e -> {
                pack.bars.remove(b);
                if (b.sound != null) eng.stopBarLoop(b); else Audio.get().setLevel(b.effect, Fx.def(b.effect).def());
                save();
            });
            m.add(be); m.add(bd);
        }
        m.addSeparator();
        boolean has = !pack.soundsOf(chain, id).isEmpty() || !pack.ledsOf(chain, id).isEmpty();
        JMenuItem tr = new JMenuItem(Tr.t("Dene (çal)"), Ui.icon(Ui.I.PLAY));
        tr.addActionListener(e -> { eng.press(id, Engine.SRC_USER); Timer t = new Timer(250, x -> eng.release(id, Engine.SRC_USER)); t.setRepeats(false); t.start(); });
        tr.setEnabled(has);
        JMenuItem cp = new JMenuItem(Tr.t("Kopyala"), Ui.icon(Ui.I.COPY));
        cp.setEnabled(has);
        cp.addActionListener(e -> {
            clipSounds = new ArrayList<>(pack.soundsOf(chain, id));
            clipLeds = new ArrayList<>();
            for (Led.Anim a : pack.ledsOf(chain, id)) clipLeds.add(a.copy());
            App.app.toast("Kopyalandı. Başka bir tuşa tıklayıp Yapıştır de.");
        });
        JMenuItem ps = new JMenuItem(Tr.t("Yapıştır"), Ui.icon(Ui.I.COPY));
        ps.setEnabled(clipSounds != null);
        ps.addActionListener(e -> {
            List<Pack.Sound> s = pack.editSounds(chain, id);
            s.clear(); s.addAll(clipSounds);
            List<Led.Anim> l = pack.editLeds(chain, id);
            l.clear();
            for (Led.Anim a : clipLeds) l.add(a.copy());
            save();
        });
        JMenuItem cl = new JMenuItem(Tr.t("Tuşu temizle"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
        cl.setEnabled(has);
        cl.setEnabled(has || pack.padColor[chain][id] != 0);
        cl.addActionListener(e -> {
            pack.sounds.remove(Pack.key(chain, id));
            pack.leds.remove(Pack.key(chain, id));
            pack.padColor[chain][id] = 0;
            save();
        });
        m.add(tr); m.add(cp); m.add(ps); m.add(cl);
        return m;
    }

    JPopupMenu sideMenu(int id) {
        JPopupMenu m = new JPopupMenu();
        JMenuItem head = new JMenuItem(sideName(id));
        head.setEnabled(false);
        m.add(head);
        m.addSeparator();
        int mc = Model.isSide(id) ? Model.mc(id) : 0;
        if (mc >= 9 && mc <= 16) {
            int c = mc - 9;
            if (c < pack.chains) {
                JMenuItem go = new JMenuItem(Tr.f("Zincir %d'e geç", c + 1), Ui.icon(Ui.I.NEXT));
                go.addActionListener(e -> setChain(c));
                m.add(go);
            } else if (c == pack.chains) {
                JMenuItem add = new JMenuItem(Tr.f("Zincir %d ekle", c + 1), Ui.icon(Ui.I.PLUS));
                add.addActionListener(e -> { pack.chains++; save(); setChain(c); });
                m.add(add);
            }
        }
        JMenuItem col = new JMenuItem(Tr.t("Rengini seç…"), Ui.swatch(pack.sideColors.getOrDefault(id, 0), 16));
        col.addActionListener(e -> {
            int c = Pickers.pickColor(pv, Tr.f("%s rengi", sideName(id)), pack.sideColors.getOrDefault(id, 0));
            if (c < 0) return;
            if (c == 0) pack.sideColors.remove(id); else pack.sideColors.put(id, c);
            save();
        });
        m.add(col);
        boolean top = mc >= 1 && mc <= 8, right = mc >= 9 && mc <= 16;
        if (top || right) {
            JMenuItem all = new JMenuItem(Tr.t(top ? "Tüm üst tuşlara aynı rengi ver…" : "Tüm sağ tuşlara aynı rengi ver…"), Ui.icon(Ui.I.FILL));
            all.addActionListener(e -> {
                int c = Pickers.pickColor(pv, Tr.t("Renk"), pack.sideColors.getOrDefault(id, 0));
                if (c < 0) return;
                for (int k = top ? 1 : 9; k <= (top ? 8 : 16); k++) {
                    int x = Model.fromMc(k);
                    if (c == 0) pack.sideColors.remove(x); else pack.sideColors.put(x, c);
                }
                save();
            });
            m.add(all);
        }
        if (pack.sideColors.containsKey(id)) {
            JMenuItem rm = new JMenuItem(Tr.t("Rengi kaldır"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            rm.addActionListener(e -> { pack.sideColors.remove(id); save(); });
            m.add(rm);
        }
        return m;
    }

    JPopupMenu projectMenu() {
        JPopupMenu m = new JPopupMenu();
        JMenuItem nm = new JMenuItem(Tr.t("Adı ve yapımcı…"), Ui.icon(Ui.I.EDIT));
        nm.addActionListener(e -> {
            JTextField t = new JTextField(pack.title, 24), pr = new JTextField(pack.producer, 24);
            JPanel p = new JPanel(new GridLayout(4, 1, 0, 4));
            p.add(new JLabel(Tr.t("Şarkının adı"))); p.add(t); p.add(new JLabel(Tr.t("Yapımcı"))); p.add(pr);
            if (JOptionPane.showConfirmDialog(App.app.frame, p, Tr.t("Proje bilgisi"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
                if (!t.getText().isBlank()) pack.title = t.getText().trim();
                pack.producer = pr.getText().trim();
                title.setText(pack.title);
                save();
            }
        });
        JMenuItem ex = new JMenuItem(Tr.t("ZIP olarak dışa aktar…"), Ui.icon(Ui.I.EXPORT));
        ex.addActionListener(e -> { save(); HomeScreen.export(pack); });
        JMenuItem fo = new JMenuItem(Tr.t("Klasörünü aç"), Ui.icon(Ui.I.FOLDER));
        fo.addActionListener(e -> App.openFile(pack.dir));
        JMenuItem song = new JMenuItem(pack.song == null ? Tr.t("Şarkı dosyası ekle…") : Tr.f("Şarkı dosyasını değiştir… (%s)", pack.song), Ui.icon(Ui.I.MUSIC));
        song.addActionListener(e -> {
            if (pack.song != null && JOptionPane.showConfirmDialog(App.app.frame,
                Tr.t("Şarkı değişince \"kaldığı yer\" baştan başlar. Tuşlara verdiğin parçalar silinmez. Devam?"), Tr.t("Şarkı"),
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            SongDialogs.chooseSong(this);
        });
        JMenuItem dist = new JMenuItem(Tr.t("Şarkıyı tuşlara otomatik dağıt…"), Ui.icon(Ui.I.AUTO));
        dist.addActionListener(e -> SongDialogs.distribute(App.app.frame, this, this::save));
        m.add(nm); m.add(ex); m.add(fo);
        m.addSeparator();
        m.add(song); m.add(dist);
        m.addSeparator();
        JMenuItem dp = new JMenuItem(Tr.t("Projeyi sil…"), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
        dp.addActionListener(e -> {
            if (HomeScreen.deleteProject(pack.dir, pack.title)) { deleted = true; App.app.showHome(); }
        });
        m.add(dp);
        if (pack.chains > 1) {
            JMenuItem dc = new JMenuItem(Tr.f("Zincir %d'i sil", chain + 1), Ui.icon(Ui.I.TRASH, 16, Ui.RED));
            dc.addActionListener(e -> deleteChain(chain));
            m.add(dc);
        }
        return m;
    }

    void deleteChain(int c) {
        if (JOptionPane.showConfirmDialog(App.app.frame, Tr.f("Zincir %d ve içindeki tüm ses/animasyonlar silinsin mi?", c + 1),
            Tr.t("Zinciri sil"), JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) return;
        var ns = new java.util.HashMap<Integer, List<Pack.Sound>>();
        var nl = new java.util.HashMap<Integer, List<Led.Anim>>();
        pack.sounds.forEach((k, v) -> { int ch = k / 100; if (ch != c) ns.put(Pack.key(ch > c ? ch - 1 : ch, k % 100), v); });
        pack.leds.forEach((k, v) -> { int ch = k / 100; if (ch != c) nl.put(Pack.key(ch > c ? ch - 1 : ch, k % 100), v); });
        for (int k = c; k < Pack.MAX_CHAINS - 1; k++) pack.padColor[k] = pack.padColor[k + 1].clone();
        pack.padColor[Pack.MAX_CHAINS - 1] = new int[64];
        pack.insts.removeIf(i -> i.chain == c);
        for (Pack.Inst i : pack.insts) if (i.chain > c) i.chain--;
        pack.sounds.clear(); pack.sounds.putAll(ns);
        pack.leds.clear(); pack.leds.putAll(nl);
        pack.chains--;
        save();
        setChain(Math.max(0, Math.min(c, pack.chains - 1)));
    }

    // ================= kaydet =================

    void save() {
        if (deleted) return;
        try { pack.save(); } catch (Exception e) { App.app.error("Kaydedilemedi", e); }
        pv.repaint();
        if (pv.selected >= 0) showInfo(pv.selected);
    }

    int chain() { return chain; }

    void reloadChains() { buildChains(); pv.repaint(); }

    boolean deleted;

    @Override public void leaving() {
        if (!deleted) save();
        pv.live(false);
        eng.onState = null;
        eng.onPressVisual = null;
        eng.setLedOverride(null);
        eng.setInputOverride(null);
    }
}
