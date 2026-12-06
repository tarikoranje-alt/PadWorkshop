package com.tarik.pad;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** Ilk acilis: hangi Launchpad? Ekrandaki Launchpad buna gore cizilir. */
public final class ModelScreen extends JPanel implements App.Screen {
    public ModelScreen(boolean first) {
        super(new BorderLayout());
        setBackground(Ui.BG);
        JPanel top = Ui.col(0);
        Ui.pad(top, 40, 48, 18, 48);
        JLabel t = Ui.label(first ? "Hoş geldin! Hangi Launchpad'in var?" : "Launchpad modelini seç", 30, Font.BOLD, Ui.TEXT);
        JLabel s = Ui.label("Ekrandaki Launchpad seninkine benzesin diye soruyorum. Sonra ana ekrandan değiştirebilirsin.", 15, Font.PLAIN, Ui.SUB);
        t.setAlignmentX(0); s.setAlignmentX(0);
        top.add(t); top.add(Box.createVerticalStrut(8)); top.add(s);
        if (!first) {
            JButton back = Ui.ghost("Geri", Ui.icon(Ui.I.BACK), e -> App.app.showHome());
            back.setAlignmentX(0);
            top.add(Box.createVerticalStrut(12));
            top.add(back);
        }
        add(top, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(1, Model.ALL.length, 18, 18));
        grid.setOpaque(false);
        for (Model m : Model.ALL) grid.add(card(m));
        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        Ui.pad(center, 0, 48, 0, 48);
        GridBagConstraints gc = new GridBagConstraints();
        gc.fill = GridBagConstraints.HORIZONTAL; gc.weightx = 1;
        center.add(grid, gc);
        add(center, BorderLayout.CENTER);

        JLabel note = Ui.label("Launchpad'in yoksa da olur: herhangi birini seç, ekranda fareyle çalarsın.", 14, Font.PLAIN, Ui.SUB);
        add(Ui.pad(note, 4, 48, 34, 48), BorderLayout.SOUTH);
    }

    JComponent card(Model m) {
        boolean cur = App.app != null && App.app.model() == m && App.app.prefs.getProperty("model") != null;
        Ui.Card c = new Ui.Card(new BorderLayout()).bg(cur ? Ui.CARD_HI : Ui.CARD);
        c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        PadView pv = new PadView(m) {
            @Override public Dimension getPreferredSize() { return new Dimension(240, 250); }
        };
        int[] demo = demo(m);
        pv.setColors(() -> demo);
        c.add(Ui.pad(pv, 18, 18, 6, 18), BorderLayout.CENTER);
        JPanel txt = Ui.col(0);
        JLabel n = Ui.label(m.name, 18, Font.BOLD, cur ? Ui.ACCENT : Ui.TEXT);
        JLabel d = Ui.label(desc(m), 13, Font.PLAIN, Ui.SUB);
        n.setAlignmentX(0.5f); d.setAlignmentX(0.5f);
        txt.add(n); txt.add(Box.createVerticalStrut(4)); txt.add(d);
        c.add(Ui.pad(txt, 4, 10, 20, 10), BorderLayout.SOUTH);
        MouseAdapter ma = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) { App.app.setModel(m); App.app.showHome(); }
            @Override public void mouseEntered(MouseEvent e) { c.bg(Ui.CARD_HI); c.repaint(); }
            @Override public void mouseExited(MouseEvent e) { c.bg(cur ? Ui.CARD_HI : Ui.CARD); c.repaint(); }
        };
        c.addMouseListener(ma);
        pv.addMouseListener(ma);
        return c;
    }

    static String desc(Model m) {
        return Tr.t(switch (m.key) {
            case "x" -> "Kare yan tuşlar, sağ üstte logo";
            case "mini3" -> "Küçük boy, kare yan tuşlar";
            case "pro3" -> "Dört tarafında yan tuş var";
            default -> "Yuvarlak yan tuşlar";
        });
    }

    /** Kartlarda gosterilen renkli desen. */
    static int[] demo(Model m) {
        int[] c = new int[Model.COUNT];
        int[] pal = {5, 9, 13, 17, 21, 33, 37, 45, 49, 53, 57};
        for (int r = 0; r < 8; r++)
            for (int k = 0; k < 8; k++) {
                double d = Math.hypot(r - 3.5, k - 3.5);
                c[Model.grid(r, k)] = d < 1.2 ? 3 : pal[(int) (d * 1.6 + r * 0.3) % pal.length];
            }
        for (int i = 1; i <= 32; i++) c[Model.fromMc(i)] = i % 2 == 0 ? 1 : 0;
        c[Model.fromMc(9)] = 3;
        c[Model.LOGO] = 53;
        return c;
    }
}
