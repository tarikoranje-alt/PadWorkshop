package com.tarik.pad;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.*;
import java.util.Map;
import java.util.Properties;

/** Pad Workshop (eski adi Pad Atolyesi): Launchpad icin calma + sarki yapma uygulamasi. */
public final class App {
    public static final String VERSION = "1.0";
    public static final String NAME = "Pad Workshop";
    public static App app;

    public final JFrame frame;
    public final Engine engine;
    final Properties prefs = new Properties();
    JComponent current;

    public interface Screen { default void refresh() { } default void leaving() { } }

    public static File dataDir() {
        String o = System.getProperty("pad.data");
        if (o != null) return new File(o);
        String home = System.getProperty("user.home");
        // Linux: XDG_DATA_HOME (Flatpak'ta ~/.var/app/<kimlik>/data olur), yoksa ~/.local/share
        String xdg = System.getenv("XDG_DATA_HOME");
        File base = Midi.mac() ? new File(home, "Library/Application Support")
            : xdg != null && !xdg.isBlank() ? new File(xdg) : new File(home, ".local/share");
        File d = new File(base, "PadWorkshop");
        File old = new File(base, "PadAtolyesi");        // eski ad (Pad Atolyesi): varsa tasi
        if (!d.exists() && old.isDirectory()) old.renameTo(d);
        d.mkdirs();
        return d;
    }

    public static File projectsDir() {
        File d = new File(dataDir(), "projeler");
        d.mkdirs();
        return d;
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", App.NAME);
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua");
        System.setProperty("flatlaf.uiScale.allowScaleDown", "true");
        // Linux (Xwayland): XRender cizimi burada ~20 kat yavas; yazilim cizimi akici. Mac'te Metal kullanilir.
        if (!Midi.mac() && System.getProperty("sun.java2d.xrender") == null) System.setProperty("sun.java2d.xrender", "false");
        // tema, yazi boyu ve ekran olcegi: pencere acilmadan once
        Properties early = readPrefsFile();
        Tr.set(System.getProperty("pad.lang", early.getProperty("dil", Tr.DEFAULT)));
        Ui.apply(Ui.theme(early.getProperty("tema", "gece")));
        try { Ui.textScale = Float.parseFloat(early.getProperty("yazi", "1")); } catch (NumberFormatException ignored) { }
        if (!Midi.mac() && System.getProperty("sun.java2d.uiScale") == null) {
            String o = early.getProperty("olcek", "oto");
            int sc;
            try { sc = o.equals("oto") ? autoScale() : Integer.parseInt(o); } catch (NumberFormatException e) { sc = 1; }
            if (sc > 1) {
                System.setProperty("sun.java2d.uiScale.enabled", "true");
                System.setProperty("sun.java2d.uiScale", String.valueOf(sc));
            }
        }
        setupLaf();
        SwingUtilities.invokeLater(App::new);
    }

    static Properties readPrefsFile() {
        Properties p = new Properties();
        File f = new File(dataDir(), "ayarlar.properties");
        if (f.isFile()) try (Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8")) { p.load(r); } catch (IOException ignored) { }
        return p;
    }

    /**
     * Linux'ta Java, masaustunun buyutmesini (HiDPI) kendisi gormez: her seyi yari boyutta cizer.
     * GNOME'un ayari Xft.dpi'dan (192 = 2 kat) okunur. Java Linux'ta yalnizca tam sayi olcek kabul eder.
     */
    static int autoScale() {
        if (System.getProperty("pad.test") != null) return 1;
        try {
            String g = System.getenv("GDK_SCALE");
            if (g != null && !g.isBlank()) return Math.max(1, Math.min(3, Integer.parseInt(g.trim())));
            // xrdb masaustunde var; Flatpak paketinde yerine kendi kucuk aracimiz (pad-xresources) var
            for (String[] cmd : new String[][]{{"xrdb", "-query"}, {"pad-xresources"}}) {
                String out;
                try {
                    Process pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
                    out = new String(pr.getInputStream().readAllBytes());
                    pr.waitFor(2, java.util.concurrent.TimeUnit.SECONDS);
                } catch (java.io.IOException notFound) { continue; }
                for (String l : out.split("\n"))
                    if (l.startsWith("Xft.dpi:")) {
                        double dpi = Double.parseDouble(l.substring(8).trim());
                        return (int) Math.max(1, Math.min(3, Math.round(dpi / 96.0)));
                    }
            }
        } catch (Exception ignored) { }
        return 1;
    }

    /** Su anki ekran olcegi (1 = buyutme yok). */
    static double currentScale() {
        try {
            return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getDefaultTransform().getScaleX();
        } catch (Exception e) { return 1; }
    }

    /** Ayni komutla yeniden baslatir (ekran olcegi ancak acilista degisebiliyor). */
    void restart() {
        try {
            ProcessHandle.Info i = ProcessHandle.current().info();
            java.util.List<String> cmd = new java.util.ArrayList<>();
            cmd.add(i.command().orElseThrow());
            i.arguments().ifPresent(a -> cmd.addAll(java.util.List.of(a)));
            new ProcessBuilder(cmd).inheritIO().start();
            quit();
        } catch (Exception e) {
            error("Yeniden başlatılamadı. Uygulamayı kapatıp kendin aç.", e);
        }
    }

    /** Tema ya da yazi boyu degisti: gorunumu yenile ve ekrani bastan kur. */
    void applyLook() {
        setupLaf();
        FlatLaf.updateUI();
        frame.getContentPane().setBackground(Ui.BG);
        showHome();
    }

    public static void setupLaf() {
        UIManager.put("defaultFont", null);          // onceki buyutme ust uste binmesin
        FlatLaf.setGlobalExtraDefaults(Map.of("@accentColor", Ui.hex(Ui.ACCENT), "@background", Ui.hex(Ui.BG),
            "@foreground", Ui.hex(Ui.TEXT), "@selectionBackground", Ui.hex(Ui.SEL), "@selectionForeground", Ui.hex(Ui.ACCENT)));
        FlatDarkLaf.setup();
        UIManager.put("Component.arc", 12);
        UIManager.put("Button.arc", 12);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("Panel.background", Ui.BG);
        UIManager.put("PopupMenu.background", Ui.CARD);
        UIManager.put("MenuItem.selectionBackground", Ui.CARD_HI);
        UIManager.put("List.selectionBackground", Ui.SEL);
        UIManager.put("List.background", Ui.PANEL);
        UIManager.put("ComboBox.background", Ui.CARD);
        UIManager.put("ComboBox.buttonBackground", Ui.CARD);
        UIManager.put("TextField.background", Ui.CARD);
        UIManager.put("Spinner.background", Ui.CARD);
        UIManager.put("ToolTip.background", Ui.CARD_HI);
        Font df = UIManager.getFont("defaultFont");
        if (df != null) UIManager.put("defaultFont", new javax.swing.plaf.FontUIResource(df.deriveFont(Math.max(13f, 13f * Ui.textScale))));
        UIManager.put("Slider.thumbColor", Ui.ACCENT);
        UIManager.put("Slider.trackValueColor", Ui.ACCENT);
        UIManager.put("ProgressBar.foreground", Ui.MINT);
    }

    App() {
        app = this;
        loadPrefs();
        Model m = Model.byKey(prefs.getProperty("model", ""));
        engine = new Engine(m != null ? m : Model.ALL[0]);
        engine.midi.forcedIn = prefs.getProperty("midiIn", "");
        engine.midi.forcedOut = prefs.getProperty("midiOut", "");
        engine.midi.onChange = () -> SwingUtilities.invokeLater(this::refresh);
        Audio.get().start();
        new Thread(SoundLib::ensure, "hazir-sesler").start();

        frame = new JFrame(NAME);
        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.getContentPane().setBackground(Ui.BG);
        frame.setSize(1240, 860);
        frame.setMinimumSize(new Dimension(920, 660));
        frame.setLocationRelativeTo(null);
        if ("1".equals(prefs.getProperty("buyukPencere", "0"))) frame.setExtendedState(Frame.MAXIMIZED_BOTH);
        java.net.URL icon = App.class.getResource("icon.png");
        if (icon != null) frame.setIconImage(new ImageIcon(icon).getImage());
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { quit(); }
        });
        if (Midi.mac() && Desktop.isDesktopSupported()) {
            try { Desktop.getDesktop().setQuitHandler((e, r) -> { quit(); r.performQuit(); }); } catch (Exception ignored) { }
        }
        if (m == null) show(new ModelScreen(true));
        else showHome();
        frame.setVisible(true);
        engine.midi.start();
    }

    void quit() {
        prefs.setProperty("buyukPencere", (frame.getExtendedState() & Frame.MAXIMIZED_BOTH) != 0 ? "1" : "0");
        savePrefs();
        if (current instanceof Screen s) s.leaving();
        engine.close();
        engine.midi.disconnect(true);
        Audio.get().shutdown();
        System.exit(0);
    }

    // ================= gezinme =================

    public void show(JComponent c) {
        if (current instanceof Screen s) s.leaving();
        current = c;
        frame.setContentPane(c);
        frame.revalidate();
        frame.repaint();
        c.requestFocusInWindow();
    }

    public void showHome() {
        if (current instanceof Screen s) { s.leaving(); current = null; }     // once kaydet, sonra listeyi oku
        engine.close();
        show(new HomeScreen());
    }

    public void showPlay(Pack p) { show(new PlayScreen(p, engine.pack() != p)); }

    public void showEdit(Pack p) { show(new EditScreen(p, engine.pack() != p)); }

    /** Paketi arka planda okuyup acar. */
    public void openPack(File dir, boolean edit) {
        new SwingWorker<Pack, Void>() {
            @Override protected Pack doInBackground() throws Exception { return Pack.load(dir); }

            @Override protected void done() {
                try {
                    Pack p = get();
                    if (edit) showEdit(p); else showPlay(p);
                    if (p.warning != null) toast(p.warning);
                } catch (Exception e) {
                    error("Şarkı açılamadı", e);
                }
            }
        }.execute();
    }

    void refresh() { if (current instanceof Screen s) s.refresh(); }

    public Model model() { return engine.model(); }

    public void setModel(Model m) {
        engine.setModel(m);
        prefs.setProperty("model", m.key);
        savePrefs();
    }

    // ================= ayarlar =================

    void loadPrefs() {
        File f = new File(dataDir(), "ayarlar.properties");
        if (f.isFile()) try (Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8")) { prefs.load(r); } catch (IOException ignored) { }
    }

    void savePrefs() {
        File f = new File(dataDir(), "ayarlar.properties");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8")) { prefs.store(w, NAME); } catch (IOException ignored) { }
    }

    // ================= bildirimler =================

    private JComponent toastBox;
    private Timer toastTimer;

    public void toast(String msg) {
        JLayeredPane lp = frame.getLayeredPane();
        if (toastBox != null) lp.remove(toastBox);
        Ui.Card c = new Ui.Card(new BorderLayout()).bg(Ui.mixC(Ui.CARD_HI, Color.WHITE, 0.06));
        JLabel l = Ui.label(msg, 14, Font.PLAIN, Ui.TEXT);    // Ui.label cevirir
        c.add(Ui.pad(l, 10, 18, 10, 18));
        Dimension d = c.getPreferredSize();
        c.setBounds((lp.getWidth() - d.width) / 2, lp.getHeight() - d.height - 34, d.width, d.height);
        lp.add(c, JLayeredPane.POPUP_LAYER);
        toastBox = c;
        lp.repaint();
        if (toastTimer != null) toastTimer.stop();
        toastTimer = new Timer(3200, e -> { lp.remove(c); lp.repaint(); if (toastBox == c) toastBox = null; });
        toastTimer.setRepeats(false);
        toastTimer.start();
    }

    public void error(String title, Throwable e) {
        String m = e.getMessage() != null ? e.getMessage() : e.toString();
        if (e.getCause() != null && e.getCause().getMessage() != null) m = e.getCause().getMessage();
        JOptionPane.showMessageDialog(frame, m, Tr.t(title), JOptionPane.ERROR_MESSAGE);
    }

    public static void openFile(File f) {
        try { Desktop.getDesktop().open(f); } catch (Exception e) { app.toast(Tr.f("Açılamadı: %s", f.getName())); }
    }

    /** Mac'te yerel dosya penceresi. */
    public static File[] chooseFiles(String title, boolean multi, String... exts) {
        FileDialog fd = new FileDialog(app.frame, Tr.t(title), FileDialog.LOAD);
        fd.setMultipleMode(multi);
        if (exts.length > 0) fd.setFilenameFilter((d, n) -> {
            String l = n.toLowerCase();
            for (String e : exts) if (l.endsWith(e)) return true;
            return false;
        });
        fd.setVisible(true);
        return fd.getFiles();
    }

    public static File chooseSave(String title, String name) {
        FileDialog fd = new FileDialog(app.frame, Tr.t(title), FileDialog.SAVE);
        fd.setFile(name);
        fd.setVisible(true);
        if (fd.getFile() == null) return null;
        return new File(fd.getDirectory(), fd.getFile());
    }
}
