package com.tarik.pad;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Uctan uca test: sahte bir UniPack zip uretir, ice aktarir, dogrular, sonra uygulamayi gizli ekranda acip
 * her ekranin goruntusunu alir. Calistirma: tools/test.sh
 */
public final class Shots {
    static File out;
    static int fails;

    public static void main(String[] a) throws Exception {
        out = new File(a[0]);
        out.mkdirs();
        File data = new File(System.getProperty("pad.data"));
        SoundLib.ensure();

        // ---------- 1) test paketi ----------
        File zip = new File(data, "test-paketi.zip");
        makeZip(zip);
        File dir = Pack.importZip(zip, App.projectsDir());
        Pack p = Pack.load(dir);
        check("başlık", p.title.equals("Deneme Paketi"));
        check("zincir", p.chains == 2);
        check("ses eşleşme", p.soundsOf(0, Model.grid(0, 0)).size() == 1 && p.soundsOf(1, Model.grid(7, 7)).size() == 1);
        check("çoklu ses", p.soundsOf(0, Model.grid(3, 3)).size() == 2);
        check("led", p.ledsOf(0, Model.grid(3, 3)).size() == 2 && p.ledsOf(0, Model.grid(3, 3)).get(0).cmds.size() > 10);
        check("mc led", p.ledsOf(0, Model.grid(0, 1)).stream().anyMatch(an -> an.cmds.stream().anyMatch(c -> Model.isSide(c.id()))));
        check("otomatik", p.autoPlay.size() > 20);
        int miss = 0;
        for (var l : p.sounds.values()) for (var s : l) if (Audio.get().load(p.soundFile(s.file())) == null) miss++;
        check("sesler çözüldü", miss == 0);

        // kare <-> komut gidis donus
        var fr = FrameEditor.template(1, 27, 21);
        var cmds = Led.fromFrames(fr, true);
        boolean[] ce = new boolean[1];
        var back = Led.toFrames(Led.parse(Led.write(cmds)), ce);
        boolean same = back.size() == fr.size() && ce[0];
        for (int i = 0; same && i < fr.size(); i++) same = Led.same(fr.get(i), back.get(i)) && fr.get(i).ms == back.get(i).ms;
        check("kare gidiş-dönüş", same);

        // kaydet -> tekrar yukle
        p.bars.add(new Pack.Bar(Model.grid(7, 0), 'R', 6, "bogukluk", 45));
        p.sideColors.put(Model.fromMc(1), 53);
        p.save();
        Pack q = Pack.load(dir);
        check("bar kaydı", q.bars.size() == 1 && q.bars.get(0).len == 6 && q.bars.get(0).effect.equals("bogukluk"));
        check("yan renk", q.sideColors.get(Model.fromMc(1)) == 53);
        check("ses kaydı", q.soundsOf(0, Model.grid(3, 3)).size() == 2);
        check("led kaydı", q.ledsOf(0, Model.grid(3, 3)).size() == 2);
        File ex = new File(data, "disa.zip");
        q.exportZip(ex);
        File again = Pack.importZip(ex, App.projectsDir());
        check("dışa aktar + geri al", Pack.load(again).soundsOf(1, Model.grid(7, 7)).size() == 1);
        Pack.deleteTree(again);

        // efektler: hepsi tam guc, sonlu ve sessiz olmayan cikti
        Audio au = Audio.get();
        Audio.Sample smp = au.load(new File(SoundLib.dir(), "Akor döngüleri/01_Lam.wav"));
        for (Fx.Def d : Fx.ALL) {
            au.resetFx();
            au.setLevel(d.key(), d.key().equals("ses") ? 0.8f : 1f);
            au.play(smp, 1, "t");
            float[] l = new float[256], r = new float[256];
            byte[] b = new byte[1024];
            double e = 0;
            boolean finite = true;
            for (int k = 0; k < 200; k++) {
                au.mix(l, r, 256, b);
                for (float v : l) { if (!Float.isFinite(v)) finite = false; e += v * v; }
            }
            au.stopAll();
            for (int k = 0; k < 20; k++) au.mix(l, r, 256, b);
            check("efekt " + d.key(), finite && e > 1);
        }
        au.resetFx();

        // MIDI eslesmesi gidis donus
        for (Model m : Model.ALL)
            for (int id : m.buttons()) {
                if (id == Model.LOGO) continue;
                if (m.idFrom(m.isCc(id), m.ledIndex(id)) != id) { check("midi " + m.key + " " + id, false); break; }
            }

        System.out.println(fails == 0 ? "TESTLER TAMAM" : fails + " TEST BASARISIZ");

        // ---------- 2) ekran goruntuleri ----------
        App.main(new String[0]);
        Thread.sleep(1500);
        shot("01-model-secimi", App.app.frame);
        ui(() -> { App.app.setModel(Model.byKey("x")); App.app.showHome(); });
        Thread.sleep(600);
        shot("02-ana-ekran", App.app.frame);

        ui(() -> App.app.openPack(dir, false));
        Thread.sleep(2500);
        Engine e = App.app.engine;
        e.press(Model.grid(3, 3), Engine.SRC_USER);
        e.press(Model.grid(0, 1), Engine.SRC_USER);
        Thread.sleep(70);
        e.release(Model.grid(3, 3), Engine.SRC_USER);
        long t0 = System.nanoTime();
        int lit = 0;
        for (int v : e.display()) if (v != 0) lit++;
        shot("03-kendin-cal", App.app.frame);
        System.out.println("  (bilgi) yanan=" + lit + " goruntu suresi ms=" + (System.nanoTime() - t0) / 1_000_000);

        ui(() -> e.setMode(Engine.Mode.AUTO));
        ui(e::autoPlayPause);
        Thread.sleep(2200);
        shot("04-otomatik-cal", App.app.frame);

        ui(() -> e.setMode(Engine.Mode.GUIDE));
        Thread.sleep(400);
        shot("05-adim-adim", App.app.frame);
        int before = e.stepIndex();
        for (int s = 0; s < 3; s++) {
            int[] st = e.steps().get(e.stepIndex());
            for (int id : st) { e.press(id, Engine.SRC_USER); e.release(id, Engine.SRC_USER); }
        }
        check("adım ilerledi", e.stepIndex() == before + 3);

        ui(() -> e.setMode(Engine.Mode.FREE));
        ui(e::startRecording);
        e.press(Model.grid(2, 2), Engine.SRC_USER); Thread.sleep(120); e.release(Model.grid(2, 2), Engine.SRC_USER);
        Thread.sleep(200);
        File rec = e.stopRecording();
        check("kayıt dosyası", rec != null && rec.isFile() && new File(rec.getPath().replace(".txt", ".wav")).isFile());
        check("kayıt içeriği", rec != null && Pack.parseAuto(Pack.readLines(rec)).stream().anyMatch(x -> x.type() == Pack.A_ON));

        ui(() -> App.app.showEdit(e.pack()));
        Thread.sleep(700);
        shot("06-duzenle", App.app.frame);

        EditScreen ed = (EditScreen) App.app.current;
        ui(() -> {
            ed.pv.selected = Model.grid(3, 3);
            Rectangle r = ed.pv.rectOf(Model.grid(3, 3)).getBounds();
            ed.padMenu(Model.grid(3, 3)).show(ed.pv, r.x + r.width / 2, r.y + r.height / 2);
        });
        Thread.sleep(400);
        shot("07-tus-menusu", App.app.frame);
        ui(() -> MenuSelectionManager.defaultManager().clearSelectedPath());

        SwingUtilities.invokeLater(() -> new KeyDialog(ed, 0, Model.grid(3, 3)).setVisible(true));
        Thread.sleep(900);
        Window kd = top(KeyDialog.class);
        shot("08-ses-animasyon", kd);

        SwingUtilities.invokeLater(() -> {
            Led.Anim an = e.pack().ledsOf(0, Model.grid(3, 3)).get(0);
            new FrameEditor(kd, ed, an, Model.grid(3, 3), x -> { }).setVisible(true);
        });
        Thread.sleep(1000);
        Window fe = top(FrameEditor.class);
        ui(() -> { FrameEditor f = (FrameEditor) fe; f.cur = 2; f.refresh(); });
        Thread.sleep(300);
        shot("09-kare-editoru", fe);
        ui(() -> ((FrameEditor) fe).close(false));
        ui(kd::dispose);

        SwingUtilities.invokeLater(() -> BarDialog.open(ed, Model.grid(5, 1), null));
        Thread.sleep(900);
        shot("10-bar-ekle", top());
        shot("10b-bar-onizleme", App.app.frame);
        ui(() -> top().dispose());

        SwingUtilities.invokeLater(() -> Pickers.pickSound(App.app.frame, ed.pack, false));
        Thread.sleep(900);
        shot("11-hazir-sesler", top());
        ui(() -> top().dispose());

        // bar seviyesi calma ekraninda
        ui(() -> App.app.showPlay(ed.pack));
        Thread.sleep(500);
        e.press(Model.grid(7, 3), Engine.SRC_USER);
        e.release(Model.grid(7, 3), Engine.SRC_USER);
        Thread.sleep(200);
        check("bar seviyesi", Math.abs(Audio.get().level("bogukluk") - 4f / 6) < 0.01);
        shot("12-bar-calma", App.app.frame);

        for (String k : new String[]{"pro3", "mk2"}) {
            ui(() -> { App.app.setModel(Model.byKey(k)); App.app.showPlay(ed.pack); });
            Thread.sleep(500);
            e.press(Model.grid(4, 4), Engine.SRC_USER);
            Thread.sleep(60);
            shot("13-model-" + k, App.app.frame);
        }
        ui(() -> App.app.setModel(Model.byKey("x")));

        part2(dir);
        part3();
        part4();
        System.out.println(fails == 0 ? "HEPSI TAMAM" : fails + " TEST BASARISIZ");
        System.exit(fails == 0 ? 0 : 1);
    }

    // ---------- 2. tur: sondur, sesle birlikte, sarki parcalama ----------
    static void part2(File oldDir) throws Exception {
        // sondur isareti gidis-donus
        java.util.List<Led.Frame> fr = new java.util.ArrayList<>();
        Led.Frame a = new Led.Frame(); a.ms = 100; a.c[5] = 21; a.c[9] = Led.OFF_MARK; fr.add(a);
        Led.Frame b = a.copy(); b.c[5] = 0; b.c[12] = Led.OFF_MARK; fr.add(b);
        boolean[] ce = new boolean[1];
        var back = Led.toFrames(Led.parse(Led.write(Led.fromFrames(fr, true))), ce);
        check("söndür gidiş-dönüş", back.size() == 2 && back.get(0).c[9] == Led.OFF_MARK && back.get(1).c[12] == Led.OFF_MARK
            && back.get(1).c[5] == 0 && back.get(0).c[5] == 21);

        // test sarkisi: 120 BPM ritim + akor, 16 sn
        File data = new File(System.getProperty("pad.data"));
        Audio.Sample beat = Audio.decode(new File(SoundLib.dir(), "Ritim döngüleri/02_Ritim_120_BPM.wav"));
        Audio.Sample pad = Audio.decode(new File(SoundLib.dir(), "Akor döngüleri/01_Lam.wav"));
        short[] songPcm = new short[beat.d.length * 4];
        for (int i = 0; i < songPcm.length; i++)
            songPcm[i] = (short) Math.max(-32768, Math.min(32767, beat.d[i % beat.d.length] * 0.8 + pad.d[i % pad.d.length] * 0.3));
        File songF = new File(data, "deneme sarki.wav");
        Audio.writeWav(songF, songPcm);
        Song sg = Song.load(songF);
        check("tempo bulundu (" + Math.round(sg.bpm) + " BPM)", sg.hasBeats() && (Math.abs(sg.bpm - 120) < 3 || Math.abs(sg.bpm - 60) < 2 || Math.abs(sg.bpm - 240) < 5));

        // yeni proje + sarki
        Pack np = new Pack(Pack.uniqueDir(App.projectsDir(), "Şarkı Testi"));
        np.title = "Şarkı Testi";
        np.save();
        check("şarkı eklendi", SongDialogs.setSong(np, songF, null) && np.songFile().isFile());
        ui(() -> App.app.showEdit(np));
        Thread.sleep(600);
        EditScreen ed = (EditScreen) App.app.current;
        SongDialogs.addSlice(ed, sg, 0, 0, 0, 500);
        SongDialogs.addSlice(ed, sg, 0, 1, np.songPos, 500);
        check("parça sırası", np.slices.size() == 2 && Math.abs(np.songPos - 1000) < 1 && np.soundsOf(0, 1).size() == 1);
        ui(ed::save);
        Pack re = Pack.load(np.dir);
        check("şarkı kaydı", re.song != null && re.slices.size() == 2 && Math.abs(re.songPos - 1000) < 1);

        SwingUtilities.invokeLater(() -> SongDialogs.slice(App.app.frame, ed, 2, null));
        Thread.sleep(1500);
        shot("14-sarkidan-parca", top());
        ui(() -> top().dispose());

        SwingUtilities.invokeLater(() -> SongDialogs.distribute(App.app.frame, ed, null));
        Thread.sleep(900);
        shot("15-otomatik-dagit", top());
        ui(() -> top().dispose());

        var pieces = SongDialogs.cutAll(ed, sg, np.songPos, sg.periodMs * 2, v -> { });
        ui(() -> SongDialogs.apply(ed, pieces, true, true));
        double sum = 0;
        for (var pc : pieces) sum += pc.len();
        check("dağıtım tüm şarkıyı kapladı", pieces.size() > 5 && Math.abs(1000 + sum - sg.durMs) < 120);
        long tot = 0;
        for (Pack.Auto x : np.autoPlay) if (x.type() == Pack.A_DELAY) tot += x.value();
        check("otomatik çalma süresi", Math.abs(tot - sum) < 30);
        check("ışıklar eklendi", !np.ledsOf(0, pieces.get(0).id()).isEmpty());
        ui(() -> { ed.save(); ed.reloadChains(); });
        Thread.sleep(300);
        shot("16-dagitilmis", App.app.frame);

        // sesle birlikte animasyon: dongudeki ses basili tutuldukca animasyon surer, birakinca biter
        Engine e = App.app.engine;
        int id = pieces.get(0).id();
        np.editSounds(0, id).set(0, new Pack.Sound(pieces.get(0).file(), 0, -1));
        Led.Anim an = new Led.Anim();
        an.withSound = true;
        an.cmds = Led.fromFrames(java.util.List.of(FrameEditor.frame(60, id, 21), FrameEditor.frame(60, id, 5)), true);
        np.editLeds(0, id).clear();
        np.editLeds(0, id).add(an);
        e.press(id, Engine.SRC_USER);
        Thread.sleep(700);
        boolean still = e.display()[id] != 0;
        e.release(id, Engine.SRC_USER);
        Thread.sleep(250);
        check("sesle birlikte: ses sürdükçe döner", still);
        check("sesle birlikte: ses bitince durur", e.display()[id] == 0);
        ui(ed::save);
        check("sesle birlikte kaydı", Pack.load(np.dir).ledsOf(0, id).get(0).withSound);

        // kare editorunde sondur isaretleri + ses penceresi
        SwingUtilities.invokeLater(() -> new KeyDialog(ed, 0, id).setVisible(true));
        Window kd = top(KeyDialog.class);
        Thread.sleep(400);
        shot("17-sesle-birlikte", kd);
        SwingUtilities.invokeLater(() -> new FrameEditor(kd, ed, an, id, x -> { }).setVisible(true));
        Window fe = top(FrameEditor.class);
        Thread.sleep(400);
        ui(() -> {
            FrameEditor f = (FrameEditor) fe;
            f.tool = FrameEditor.Tool.OFF;
            for (int k : new int[]{18, 19, 20, 27, 35}) f.paint(k, false);
            f.refresh();
        });
        Thread.sleep(300);
        shot("18-sondur", fe);
        ui(() -> ((FrameEditor) fe).close(false));
        ui(kd::dispose);

        ui(() -> App.app.showHome());
        Thread.sleep(300);
        SwingUtilities.invokeLater(() -> ((HomeScreen) App.app.current).newProject());
        Thread.sleep(800);
        shot("19-yeni-proje", top());
        ui(() -> top().dispose());
    }

    // ---------- 3. tur: enstrumanlar ----------
    static String lab(java.util.List<Instruments.Cell> cs, int id) {
        for (Instruments.Cell c : cs) if (c.id() == id) return c.label();
        return null;
    }

    static void part3() throws Exception {
        Pack.Inst pi = Instruments.create(Instruments.def("piyano"), 0, 0, 6);
        var pc = Instruments.cells(pi);
        check("piyano: alt satır beyaz tuşlar", (Tr.t("Do") + 4).equals(lab(pc, 56)) && (Tr.t("Re") + 4).equals(lab(pc, 57)) && (Tr.t("Do") + 5).equals(lab(pc, 63)));
        check("piyano: üst satır siyah tuşlar", (Tr.t("Do#") + 4).equals(lab(pc, 48)) && lab(pc, 50) == null && (Tr.t("Fa#") + 4).equals(lab(pc, 51)));
        var gc = Instruments.cells(Instruments.create(Instruments.def("akgitar"), 0, 0, 0));
        check("gitar: kalın tel altta (" + lab(gc, 40) + ")", (Tr.t("Mi") + 2).equals(lab(gc, 40)) && (Tr.t("La") + 2).equals(lab(gc, 32)) && (Tr.t("Fa") + 2).equals(lab(gc, 41)));
        var kc = Instruments.cells(Instruments.create(Instruments.def("kalimba"), 0, 0, 0));
        check("kalimba: ortadan dışa", (Tr.t("Do") + 4).equals(lab(kc, 3)) && (Tr.t("Re") + 4).equals(lab(kc, 4)) && (Tr.t("Mi") + 4).equals(lab(kc, 2)));
        var dc = Instruments.cells(Instruments.create(Instruments.def("davulseti"), 0, 0, 0));
        check("davul seti: kick ve trampet altta", Tr.t("Bas davul").equals(lab(dc, 16)) && Tr.t("Trampet").equals(lab(dc, 17)));

        long t0 = System.currentTimeMillis();
        int bad = 0;
        StringBuilder badN = new StringBuilder();
        for (Instruments.Def d : Instruments.ALL) {
            var cs = Instruments.cells(Instruments.create(d, 0, 0, 0));
            if (cs.isEmpty()) { bad++; badN.append(d.id()).append(" bos; "); continue; }
            float[][] a = cs.get(0).gen().get();
            double e = 0;
            boolean nan = false;
            for (float v : a[0]) { if (Float.isNaN(v) || Float.isInfinite(v)) nan = true; e += v * v; }
            if (nan || e < 1e-6) { bad++; badN.append(d.id()).append(nan ? " NaN; " : " sessiz; "); }
        }
        check("tüm enstrümanlar ses üretiyor (" + Instruments.ALL.size() + " tane, " + (System.currentTimeMillis() - t0) + " ms) " + badN, bad == 0);

        Pack np = new Pack(Pack.uniqueDir(App.projectsDir(), "Enstrüman Testi"));
        np.title = "Enstrüman Testi";
        np.save();
        ui(() -> App.app.showEdit(np));
        Thread.sleep(600);
        EditScreen ed = (EditScreen) App.app.current;

        SwingUtilities.invokeLater(() -> InstrumentDialog.open(ed, 48, null));
        InstrumentDialog dlg = (InstrumentDialog) top(InstrumentDialog.class);
        Thread.sleep(500);
        shot("20-enstruman-piyano", dlg);
        ui(() -> dlg.choose(Instruments.def("akgitar")));
        Thread.sleep(300);
        shot("21-enstruman-gitar", dlg);
        ui(() -> { dlg.choose(Instruments.def("davulseti")); dlg.moveTo(5, 0); });
        Thread.sleep(300);
        shot("22-enstruman-davul", dlg);
        ui(dlg::dispose);

        // dogrudan yerlestir: piyano altta, davul sag ustte, kalimba ortada
        Pack.Inst piano = Instruments.create(Instruments.def("piyano"), 0, 0, 6);
        Pack.Inst kit = Instruments.create(Instruments.def("davulseti"), 0, 5, 0);
        Pack.Inst org = Instruments.create(Instruments.def("org"), 0, 0, 0);
        org.w = 5;
        for (Pack.Inst in : new Pack.Inst[]{piano, kit, org}) {
            var cs = Instruments.cells(in);
            Instruments.render(np, cs, null);
            for (var c : cs) ed.eng.loadSound(c.sound());
            ui(() -> Instruments.apply(np, in, cs, false));
        }
        ui(ed::save);
        check("piyano yerleşti", np.soundsOf(0, 56).size() == 1 && np.padColor[0][56] != 0 && np.padColor[0][50] == 0);
        check("org basılı tuttukça çalar", np.soundsOf(0, 0).get(0).loop() == 0);
        Pack re = Pack.load(np.dir);
        check("enstrüman kaydı", re.insts.size() == 3 && re.padColor[0][56] == np.padColor[0][56]);
        Engine e = App.app.engine;
        Thread.sleep(200);
        check("boşta renk Launchpad'e gidiyor", e.display()[56] == np.padColor[0][56]);
        e.press(57, Engine.SRC_USER);
        Thread.sleep(60);
        boolean lit = e.display()[57] == 3, snd = Audio.get().playing(Pack.key(0, 57));
        e.release(57, Engine.SRC_USER);
        Thread.sleep(200);
        check("basınca ses + ışık", lit && snd);
        check("bırakınca renk geri gelir", e.display()[57] == np.padColor[0][57]);
        Thread.sleep(300);
        shot("23-enstrumanlar-yerlesti", App.app.frame);

        // tasima: davul setini duzenle ile sola al
        Pack.Inst moved = kit.copy();
        moved.x = 3;
        var mc = Instruments.cells(moved);
        Instruments.render(np, mc, null);
        ui(() -> { Instruments.remove(np, kit); Instruments.apply(np, moved, mc, false); ed.save(); });
        check("taşıyınca eski yer boşalır", np.soundsOf(0, 7).isEmpty() && np.padColor[0][7] == 0 && !np.soundsOf(0, 3).isEmpty());

        // proje silme: ana ekrandaki cop kutusu dugmesi + onay
        ui(() -> App.app.showHome());
        Thread.sleep(500);
        shot("24-ana-ekran", App.app.frame);
        java.io.File gone = np.dir;
        Thread th = new Thread(() -> SwingUtilities.invokeLater(() -> {
            if (HomeScreen.deleteProject(gone, np.title)) ((HomeScreen) App.app.current).reload();
        }));
        th.start();
        Thread.sleep(800);
        Window conf = top();
        shot("25-silme-onayi", conf);
        ui(() -> {
            for (Component c : find(conf)) if (c instanceof JButton b && Tr.t("Sil").equals(b.getText())) { b.doClick(); return; }
        });
        Thread.sleep(500);
        check("proje silindi", !gone.exists());
    }

    static java.util.List<Component> find(Container c) {
        java.util.List<Component> l = new java.util.ArrayList<>();
        for (Component x : c.getComponents()) { l.add(x); if (x instanceof Container k) l.addAll(find(k)); }
        return l;
    }

    // ---------- 4. tur: yeni donguler, dongu bari, temalar ----------
    static void part4() throws Exception {
        java.util.Map<String, java.util.List<java.io.File>> lib = SoundLib.list();
        int loops = 0;
        for (String c : lib.keySet()) if (c.contains("döngü")) loops += lib.get(c).size();
        check("hazır döngüler (" + loops + " tane)", loops >= 45);
        java.io.File house = null;
        for (java.io.File f : lib.get("Ritim döngüleri")) if (f.getName().contains("House_124")) house = f;
        Audio.Sample hs = Audio.decode(house);
        double expect = 60.0 / 124 * 8 * Audio.RATE;
        check("house döngüsü tam 2 ölçü", Math.abs(hs.frames - expect) < 4);
        // dikis: son ve ilk ornek arasinda ani sicrama olmasin
        int bad = 0;
        StringBuilder badN = new StringBuilder();
        for (String c : lib.keySet()) {
            if (!c.contains("döngü")) continue;
            for (java.io.File f : lib.get(c)) {
                Audio.Sample a = Audio.decode(f);
                int jump = Math.abs(a.d[a.d.length - 2] - a.d[0]), inner = 1;
                for (int i = 2; i < a.d.length; i += 2) inner = Math.max(inner, Math.abs(a.d[i] - a.d[i - 2]));
                if (jump > inner * 1.05 + 50) { bad++; badN.append(f.getName()).append(" "); }
            }
        }
        check("döngüler dikişsiz " + badN, bad == 0);

        // dongu bari
        Pack np = new Pack(Pack.uniqueDir(App.projectsDir(), "Döngü Barı"));
        np.title = "Döngü Barı";
        np.save();
        String n = np.addSoundFile(house, "ritim_house.wav");
        Pack.Bar bar = new Pack.Bar(56, 'R', 8, "dongu", 37);
        bar.sound = n;
        np.bars.add(bar);
        np.save();
        Pack re = Pack.load(np.dir);
        check("döngü barı kaydı", re.bars.size() == 1 && n.equals(re.bars.get(0).sound));
        ui(() -> App.app.showEdit(re));
        Thread.sleep(1500);
        Engine e = App.app.engine;
        Pack.Bar rb = re.bars.get(0);
        e.press(rb.cell(1), Engine.SRC_USER); e.release(rb.cell(1), Engine.SRC_USER);
        Thread.sleep(100);
        boolean playing = Audio.get().playing(Engine.loopTag(rb));
        float low = e.barLevel(rb);
        e.press(rb.cell(7), Engine.SRC_USER); e.release(rb.cell(7), Engine.SRC_USER);
        float high = e.barLevel(rb);
        float master = Audio.get().level("ses");
        check("döngü barı: basınca döngü çalar", playing && Math.abs(low - 0.25f) < 0.01);
        check("döngü barı: yükselince sesi artar, ana ses değişmez", Math.abs(high - 1f) < 0.01 && Math.abs(master - 1f) < 0.01);
        Thread.sleep(150);
        int lit = 0;
        for (int i = 0; i < 8; i++) if (e.display()[rb.cell(i)] == rb.color) lit++;
        check("döngü barı ışıkları dolu", lit == 8);
        e.press(rb.cell(0), Engine.SRC_USER); e.release(rb.cell(0), Engine.SRC_USER);
        e.press(rb.cell(0), Engine.SRC_USER); e.release(rb.cell(0), Engine.SRC_USER);
        Thread.sleep(200);
        check("döngü barı: baştaki tuşa iki kez basınca durur", !Audio.get().playing(Engine.loopTag(rb)) || e.barLevel(rb) == 0);
        EditScreen ed = (EditScreen) App.app.current;
        SwingUtilities.invokeLater(() -> BarDialog.open(ed, rb.start, rb));
        Thread.sleep(900);
        Window bd = null;
        for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof JDialog jd && (jd.getTitle().equals(Tr.t("Bar ekle")) || jd.getTitle().equals(Tr.t("Barı düzenle")))) bd = w;
        shot("26-dongu-bari", bd);
        if (bd != null) { Window fb = bd; ui(fb::dispose); }

        // temalar
        for (String tk : new String[]{"neon", "okyanus"}) {
            ui(() -> { Ui.apply(Ui.theme(tk)); App.app.applyLook(); });
            Thread.sleep(600);
            shot("27-tema-" + tk, App.app.frame);
        }
        ui(() -> App.app.showEdit(re));
        Thread.sleep(800);
        shot("28-tema-okyanus-duzenle", App.app.frame);
        SwingUtilities.invokeLater(SettingsDialog::open);
        Thread.sleep(900);
        shot("29-ayarlar", top());
        ui(() -> top().dispose());
        ui(() -> { Ui.apply(Ui.theme("gece")); App.app.applyLook(); });
    }

    static Window top() { return top(Dialog.class); }

    static Window top(Class<?> k) {
        for (int t = 0; t < 50; t++) {
            Window w = top0();
            if (w != null && k.isInstance(w)) return w;
            try { Thread.sleep(100); } catch (InterruptedException e) { return null; }
        }
        for (Window w : Window.getWindows()) System.out.println("  pencere: " + w.getClass().getSimpleName() + " showing=" + w.isShowing() + " visible=" + w.isVisible());
        return null;
    }

    static Window top0() {
        Window best = null;
        for (Window w : Window.getWindows()) if (w.isShowing() && w instanceof Dialog) best = w;
        return best;
    }

    static void ui(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

    static void check(String n, boolean ok) {
        System.out.println((ok ? "  ok   " : "  HATA ") + n);
        if (!ok) fails++;
    }

    static void shot(String name, Window w) throws Exception {
        if (w == null) { check("pencere " + name, false); return; }
        BufferedImage[] img = new BufferedImage[1];
        ui(() -> {
            JRootPane rp = ((RootPaneContainer) w).getRootPane();
            img[0] = new BufferedImage(rp.getWidth(), rp.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img[0].createGraphics();
            rp.printAll(g);
            g.dispose();
        });
        ImageIO.write(img[0], "png", new File(out, name + ".png"));
    }

    // ---------- sahte UniPack ----------

    static void makeZip(File zip) throws Exception {
        List<File> lib = new ArrayList<>();
        SoundLib.list().values().forEach(lib::addAll);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
            put(z, "Deneme/info", "title=Deneme Paketi\nproducerName=Test Yapımcı\nbuttonX=8\nbuttonY=8\nchain=2\nsquareButton=true\n");
            StringBuilder ks = new StringBuilder();
            int n = 0;
            for (int c = 1; c <= 2; c++)
                for (int x = 1; x <= 8; x++)
                    for (int y = 1; y <= 8; y++) {
                        File f = lib.get((n++) % lib.size());
                        String name = "s" + n + ".wav";
                        ks.append(c).append(' ').append(x).append(' ').append(y).append(' ').append(name).append('\n');
                        z.putNextEntry(new ZipEntry("Deneme/Sounds/" + name));
                        Files.copy(f.toPath(), z);
                        z.closeEntry();
                    }
            ks.append("1 4 4 s1.wav\n");
            put(z, "Deneme/keySound", ks.toString());
            int[] pal = {5, 9, 13, 21, 37, 45, 53};
            int k = 0;
            for (int x = 1; x <= 8; x++)
                for (int y = 1; y <= 8; y++) {
                    int id = Model.grid(x - 1, y - 1);
                    put(z, "Deneme/keyLED/1 " + x + " " + y + " 1", String.join("\n", Led.write(Led.fromFrames(
                        FrameEditor.template(1 + (k % 3), id, pal[k % pal.length]), true))));
                    k++;
                }
            put(z, "Deneme/keyLED/1 4 4 1 b", "o 4 4 a 3\nd 200\nf 4 4\n");
            put(z, "Deneme/keyLED/1 1 2 1 a", "o mc 1 a 5\no mc 9 a 21\no 1 2 FF0000\nd 300\nf mc 1\nf mc 9\nf 1 2\n");
            StringBuilder ap = new StringBuilder();
            for (int i = 0; i < 40; i++) {
                int x = 1 + i % 8, y = 1 + (i * 3) % 8;
                ap.append("o ").append(x).append(' ').append(y).append("\nd 150\nf ").append(x).append(' ').append(y).append("\nd 100\n");
                if (i == 20) ap.append("c 2\nd 100\n");
            }
            put(z, "Deneme/autoPlay", ap.toString());
        }
    }

    static void put(ZipOutputStream z, String n, String s) throws Exception {
        z.putNextEntry(new ZipEntry(n));
        z.write(s.getBytes("UTF-8"));
        z.closeEntry();
    }
}
