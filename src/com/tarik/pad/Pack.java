package com.tarik.pad;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Bir sarki projesi. Diskte UniPack bicimindedir (info, keySound, sounds/, keyLED/, autoPlay),
 * boylece hazir zip paketleri dogrudan acilir ve bizim yaptiklarimiz da ayni bicimde disa aktarilir.
 * Bize ozel seyler (barlar, yan tus renkleri) "padworkshop.txt" dosyasinda durur.
 */
public final class Pack {
    /** Bize ozel ayar dosyasi (eski adi padatolyesi.txt, hala okunur). */
    static final String SIDECAR = "padworkshop.txt";
    public static final int MAX_CHAINS = 8;

    public record Sound(String file, int loop, int wormhole) {}

    /** Bar: bir tustan baslayan, bir yone uzanan efekt cubugu. */
    public static final class Bar {
        public int start;          // izgara tusu
        public char dir;           // R L U D
        public int len;            // tus sayisi (>=2)
        public String effect;
        public int color;
        /** Doluysa bu bir "dongu bari": efekt yerine bu sesi dongude calar, bar yukseldikce sadece onun sesi artar. */
        public String sound;

        public Bar(int start, char dir, int len, String effect, int color) {
            this.start = start; this.dir = dir; this.len = len; this.effect = effect; this.color = color;
        }

        /** Barin i. tusu (0 = baslangic) ya da -1. */
        public int cell(int i) {
            int r = start / 8, c = start % 8;
            switch (dir) { case 'R' -> c += i; case 'L' -> c -= i; case 'U' -> r -= i; default -> r += i; }
            if (r < 0 || r > 7 || c < 0 || c > 7) return -1;
            return r * 8 + c;
        }

        public int indexOf(int id) {
            for (int i = 0; i < len; i++) if (cell(i) == id) return i;
            return -1;
        }

        public static int maxLen(int start, char dir) {
            int r = start / 8, c = start % 8;
            return switch (dir) { case 'R' -> 8 - c; case 'L' -> c + 1; case 'U' -> r + 1; default -> 8 - r; };
        }
    }

    public static final int A_ON = 0, A_OFF = 1, A_DELAY = 2, A_CHAIN = 3;
    public record Auto(int type, int id, int value) {}

    public final File dir;
    public String title = Tr.t("Yeni şarkı"), producer = "";
    public int chains = 1;
    public int buttonX = 8, buttonY = 8;
    public final Map<Integer, List<Sound>> sounds = new HashMap<>();      // anahtar = zincir*100 + tus
    public final Map<Integer, List<Led.Anim>> leds = new HashMap<>();
    public List<Auto> autoPlay = new ArrayList<>();
    public final List<Bar> bars = new ArrayList<>();
    public final Map<Integer, Integer> sideColors = new HashMap<>();      // yan tus -> renk
    public String song;                     // parca parca tuslara verilecek sarki (kaynak/ klasorunde)
    public double songPos;                  // siradaki parcanin baslayacagi yer (ms)
    public final List<double[]> slices = new ArrayList<>();               // kullanilan parcalar {bas, uzunluk} ms
    public String warning;                                               // acarken cikan uyari
    /** Tusun bosta yanan rengi (enstrumanlar: piyano tuslari, davul parcalari...). 0 = yok. */
    public final int[][] padColor = new int[MAX_CHAINS][64];
    /** Yerlestirilmis enstrumanlar (sonradan tasinip duzenlenebilsin diye). */
    public final List<Inst> insts = new ArrayList<>();

    public static final class Inst {
        public String type;
        public int chain, x, y, w, h, layout, root, octave, scale, light;

        public boolean contains(int id) {
            int r = id / 8, c = id % 8;
            return id >= 0 && id < 64 && c >= x && c < x + w && r >= y && r < y + h;
        }

        public Inst copy() {
            Inst i = new Inst();
            i.type = type; i.chain = chain; i.x = x; i.y = y; i.w = w; i.h = h;
            i.layout = layout; i.root = root; i.octave = octave; i.scale = scale; i.light = light;
            return i;
        }

        public String line() { return "inst " + type + " " + chain + " " + x + " " + y + " " + w + " " + h + " " + layout + " " + root + " " + octave + " " + scale + " " + light; }

        static Inst parse(String[] t) {
            Inst i = new Inst();
            i.type = t[1];
            int[] v = new int[10];
            for (int k = 0; k < 10; k++) v[k] = Integer.parseInt(t[2 + k]);
            i.chain = v[0]; i.x = v[1]; i.y = v[2]; i.w = v[3]; i.h = v[4];
            i.layout = v[5]; i.root = v[6]; i.octave = v[7]; i.scale = v[8]; i.light = v[9];
            return i;
        }
    }

    public Inst instAt(int chain, int id) {
        for (Inst i : insts) if (i.chain == chain && i.contains(id)) return i;
        return null;
    }

    private Map<String, File> soundIndex;

    public Pack(File dir) { this.dir = dir; }

    public static int key(int chain, int id) { return chain * 100 + id; }

    public List<Sound> soundsOf(int chain, int id) { return sounds.getOrDefault(key(chain, id), List.of()); }

    public List<Led.Anim> ledsOf(int chain, int id) { return leds.getOrDefault(key(chain, id), List.of()); }

    public List<Sound> editSounds(int chain, int id) { return sounds.computeIfAbsent(key(chain, id), k -> new ArrayList<>()); }

    public List<Led.Anim> editLeds(int chain, int id) { return leds.computeIfAbsent(key(chain, id), k -> new ArrayList<>()); }

    /** sounds/ klasoru (paketlerde "Sounds" gibi farkli yazilabiliyor). */
    public File soundsDir() {
        File f = new File(dir, "sounds");
        if (f.isDirectory()) return f;
        File[] l = dir.listFiles(x -> x.isDirectory() && x.getName().equalsIgnoreCase("sounds"));
        return l != null && l.length > 0 ? l[0] : f;
    }

    public File recordingsDir() { return new File(dir, "kayitlar"); }

    public File songFile() { return song == null ? null : new File(new File(dir, "kaynak"), song); }

    /** Sarki dosyasini projeye kopyalar (eskisinin yerine). */
    public void setSong(File src) throws IOException {
        File d = new File(dir, "kaynak");
        if (d.isDirectory()) { File[] old = d.listFiles(); if (old != null) for (File f : old) f.delete(); }
        d.mkdirs();
        String n = src.getName().replaceAll("[\\s/\\\\:]+", "_");
        Files.copy(src.toPath(), new File(d, n).toPath(), StandardCopyOption.REPLACE_EXISTING);
        song = n;
        songPos = 0;
        slices.clear();
    }

    /** Sarkidan kesilen parcalara verilecek sonraki dosya adi. */
    public String nextSliceName() {
        soundsDir().mkdirs();
        for (int i = 1; ; i++) {
            String n = String.format("parca_%03d.wav", i);
            if (!new File(soundsDir(), n).exists()) return n;
        }
    }

    public Bar barAt(int id) {
        for (Bar b : bars) if (b.indexOf(id) >= 0) return b;
        return null;
    }

    public int soundFileCount() {
        Set<String> s = new HashSet<>();
        for (List<Sound> l : sounds.values()) for (Sound x : l) s.add(x.file);
        return s.size();
    }

    /** Ses dosyasini bul (buyuk/kucuk harf farkini tolere ederek). */
    public File soundFile(String name) {
        File f = new File(soundsDir(), name);
        if (f.isFile()) return f;
        if (soundIndex == null) {
            soundIndex = new HashMap<>();
            File[] all = soundsDir().listFiles();
            if (all != null) for (File x : all) soundIndex.put(x.getName().toLowerCase(Locale.ROOT), x);
        }
        File g = soundIndex.get(name.toLowerCase(Locale.ROOT));
        return g != null ? g : f;
    }

    public void forgetSoundIndex() { soundIndex = null; }

    // ================= yukleme =================

    /** Ana ekran icin hizli bakis: sadece info + sayimlar. */
    public static Pack peek(File dir) throws IOException {
        Pack p = new Pack(dir);
        Map<String, File> files = lowerMap(dir);
        File info = files.get("info");
        if (info == null) throw new IOException("info yok");
        for (String line : readLines(info)) {
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String k = line.substring(0, eq).trim().toLowerCase(Locale.ROOT), v = line.substring(eq + 1).trim();
            try {
                if (k.equals("title")) p.title = v;
                else if (k.equals("producername")) p.producer = v;
                else if (k.equals("chain")) p.chains = Math.max(1, Math.min(MAX_CHAINS, Integer.parseInt(v)));
            } catch (NumberFormatException ignored) { }
        }
        File ks = files.get("keysound");
        if (ks != null) for (String l : readLines(ks)) if (!l.isBlank()) p.peekSounds++;
        File kl = files.get("keyled");
        if (kl != null) { String[] l = kl.list(); p.peekLeds = l == null ? 0 : l.length; }
        File ap = files.get("autoplay");
        p.peekAuto = ap != null && ap.length() > 0;
        return p;
    }

    public int peekSounds, peekLeds;
    public boolean peekAuto;

    public static Pack load(File dir) throws IOException {
        Pack p = new Pack(dir);
        Map<String, File> files = lowerMap(dir);
        File info = files.get("info");
        if (info == null) throw new IOException(Tr.t("Bu klasörde 'info' dosyası yok."));
        for (String line : readLines(info)) {
            int eq = line.indexOf('=');
            if (eq < 0) continue;
            String k = line.substring(0, eq).trim().toLowerCase(Locale.ROOT), v = line.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "title" -> p.title = v;
                    case "producername" -> p.producer = v;
                    case "chain" -> p.chains = Math.max(1, Math.min(MAX_CHAINS, Integer.parseInt(v)));
                    case "buttonx" -> p.buttonX = Integer.parseInt(v);
                    case "buttony" -> p.buttonY = Integer.parseInt(v);
                    default -> { }
                }
            } catch (NumberFormatException ignored) { }
        }
        if (p.buttonX != 8 || p.buttonY != 8)
            p.warning = Tr.f("Bu paket %dx%d tuş için yapılmış; sadece 8x8 kısmı çalınır.", p.buttonX, p.buttonY);

        File ks = files.containsKey("keysound") ? files.get("keysound") : files.get("keysounds");
        if (ks != null) {
            for (String line : readLines(ks)) {
                String[] t = line.trim().split("\\s+");
                if (t.length < 4) continue;
                try {
                    int c = Integer.parseInt(t[0]), x = Integer.parseInt(t[1]), y = Integer.parseInt(t[2]);
                    if (c < 1 || c > MAX_CHAINS || x < 1 || x > 8 || y < 1 || y > 8) continue;
                    int loop = t.length > 4 ? Integer.parseInt(t[4]) : 1;
                    int worm = t.length > 5 ? Integer.parseInt(t[5]) : -1;
                    p.editSounds(c - 1, Model.grid(x - 1, y - 1)).add(new Sound(t[3], loop, worm));
                } catch (NumberFormatException ignored) { }
            }
        }

        File kl = files.get("keyled");
        if (kl != null && kl.isDirectory()) {
            File[] list = kl.listFiles();
            if (list != null) {
                // sira: zincir/x/y ve harf (a, b, c..); dongu sayisi siralamayi bozmasin
                Arrays.sort(list, Comparator.comparing(f -> {
                    String[] t = f.getName().trim().split("\\s+");
                    if (t.length < 3) return f.getName();
                    return String.join(" ", t[0], t[1], t[2]) + " " + (t.length > 4 ? t[4] : "");
                }));
                for (File f : list) {
                    String[] t = f.getName().trim().split("\\s+");
                    if (t.length < 3) continue;
                    try {
                        int c = Integer.parseInt(t[0]), x = Integer.parseInt(t[1]), y = Integer.parseInt(t[2]);
                        if (c < 1 || c > MAX_CHAINS || x < 1 || x > 8 || y < 1 || y > 8) continue;
                        Led.Anim a = new Led.Anim();
                        a.loop = t.length > 3 ? Integer.parseInt(t[3]) : 1;
                        a.cmds = Led.parse(readLines(f));
                        p.editLeds(c - 1, Model.grid(x - 1, y - 1)).add(a);
                    } catch (NumberFormatException ignored) { }
                }
            }
        }

        File ap = files.get("autoplay");
        if (ap != null) p.autoPlay = parseAuto(readLines(ap));

        File ex = files.get(SIDECAR);
        if (ex == null) ex = files.get("padatolyesi.txt");    // eski ad
        if (ex != null) {
            for (String line : readLines(ex)) {
                String[] t = line.trim().split("\\s+");
                try {
                    if (t[0].equals("bar") && t.length >= 6)
                        p.bars.add(new Bar(Integer.parseInt(t[1]), t[2].charAt(0), Integer.parseInt(t[3]), t[4],
                            Integer.parseInt(t[5])));
                    else if (t[0].equals("barloop") && t.length >= 3) {
                        int st = Integer.parseInt(t[1]);
                        String f = line.trim().substring(line.trim().indexOf(t[1]) + t[1].length()).trim();
                        for (Bar b : p.bars) if (b.start == st) b.sound = f;
                    } else if (t[0].equals("padcolor") && t.length >= 4)
                        p.padColor[Integer.parseInt(t[1])][Integer.parseInt(t[2])] = Integer.parseInt(t[3]);
                    else if (t[0].equals("inst") && t.length >= 12) p.insts.add(Inst.parse(t));
                    else if (t[0].equals("side") && t.length >= 3)
                        p.sideColors.put(Integer.parseInt(t[1]), Integer.parseInt(t[2]));
                    else if (t[0].equals("animsync") && t.length >= 4) {
                        List<Led.Anim> l = p.leds.get(key(Integer.parseInt(t[1]), Integer.parseInt(t[2])));
                        int i = Integer.parseInt(t[3]);
                        if (l != null && i < l.size()) l.get(i).withSound = true;
                    } else if (t[0].equals("song") && t.length >= 2) p.song = line.trim().substring(5).trim();
                    else if (t[0].equals("songpos") && t.length >= 2) p.songPos = Double.parseDouble(t[1]);
                    else if (t[0].equals("slice") && t.length >= 3)
                        p.slices.add(new double[]{Double.parseDouble(t[1]), Double.parseDouble(t[2])});
                } catch (RuntimeException ignored) { }
            }
        }
        return p;
    }

    public static List<Auto> parseAuto(List<String> lines) {
        List<Auto> out = new ArrayList<>();
        for (String raw : lines) {
            String[] t = raw.trim().split("\\s+");
            if (t.length == 0 || t[0].isEmpty()) continue;
            try {
                switch (t[0].toLowerCase(Locale.ROOT)) {
                    case "o", "on" -> { int id = autoId(t); if (id >= 0) out.add(new Auto(A_ON, id, 0)); }
                    case "f", "off" -> { int id = autoId(t); if (id >= 0) out.add(new Auto(A_OFF, id, 0)); }
                    case "t", "touch" -> {
                        int id = autoId(t);
                        if (id >= 0) { out.add(new Auto(A_ON, id, 0)); out.add(new Auto(A_OFF, id, 0)); }
                    }
                    case "d", "delay" -> out.add(new Auto(A_DELAY, -1, Math.max(0, (int) Double.parseDouble(t[1]))));
                    case "c", "chain" -> {
                        int c = Integer.parseInt(t[1]);
                        if (c >= 1 && c <= MAX_CHAINS) out.add(new Auto(A_CHAIN, -1, c - 1));
                    }
                    default -> { }
                }
            } catch (RuntimeException ignored) { }
        }
        return out;
    }

    static int autoId(String[] t) {
        int x = Integer.parseInt(t[1]), y = Integer.parseInt(t[2]);
        if (x < 1 || x > 8 || y < 1 || y > 8) return -1;
        return Model.grid(x - 1, y - 1);
    }

    public static List<String> writeAuto(List<Auto> list) {
        List<String> out = new ArrayList<>();
        for (Auto a : list) {
            switch (a.type) {
                case A_ON -> out.add("o " + (a.id / 8 + 1) + " " + (a.id % 8 + 1));
                case A_OFF -> out.add("f " + (a.id / 8 + 1) + " " + (a.id % 8 + 1));
                case A_DELAY -> out.add("d " + a.value);
                case A_CHAIN -> out.add("c " + (a.value + 1));
            }
        }
        return out;
    }

    // ================= kaydetme =================

    public synchronized void save() throws IOException {
        dir.mkdirs();
        soundsDir().mkdirs();
        Map<String, File> files = lowerMap(dir);

        writeLines(new File(dir, name(files, "info")), List.of(
            "title=" + title, "producerName=" + producer, "buttonX=8", "buttonY=8",
            "chain=" + chains, "squareButton=true", "landscape=true"));

        List<String> ks = new ArrayList<>();
        for (int c = 0; c < MAX_CHAINS; c++)
            for (int id = 0; id < 64; id++)
                for (Sound s : soundsOf(c, id))
                    ks.add((c + 1) + " " + (id / 8 + 1) + " " + (id % 8 + 1) + " " + s.file
                        + (s.loop != 1 || s.wormhole >= 0 ? " " + s.loop : "") + (s.wormhole >= 0 ? " " + s.wormhole : ""));
        writeLines(new File(dir, name(files, "keySound")), ks);

        File kl = new File(dir, name(files, "keyLED"));
        if (kl.isDirectory()) { File[] old = kl.listFiles(); if (old != null) for (File f : old) f.delete(); }
        kl.mkdirs();
        for (int c = 0; c < MAX_CHAINS; c++)
            for (int id = 0; id < 64; id++) {
                List<Led.Anim> l = ledsOf(c, id);
                for (int i = 0; i < l.size(); i++) {
                    Led.Anim a = l.get(i);
                    String n = (c + 1) + " " + (id / 8 + 1) + " " + (id % 8 + 1) + " " + a.loop
                        + (l.size() > 1 ? " " + multiName(i) : "");
                    writeLines(new File(kl, n), Led.write(a.cmds));
                }
            }

        File ap = new File(dir, name(files, "autoPlay"));
        if (autoPlay.isEmpty()) ap.delete();
        else writeLines(ap, writeAuto(autoPlay));

        List<String> ex = new ArrayList<>();
        ex.add("# Pad Workshop settings (UniPack ignores this file)");
        for (Bar b : bars) {
            ex.add("bar " + b.start + " " + b.dir + " " + b.len + " " + b.effect + " " + b.color);
            if (b.sound != null) ex.add("barloop " + b.start + " " + b.sound);
        }
        for (Map.Entry<Integer, Integer> e : new TreeMap<>(sideColors).entrySet())
            ex.add("side " + e.getKey() + " " + e.getValue());
        for (Map.Entry<Integer, List<Led.Anim>> e : new TreeMap<>(leds).entrySet())
            for (int i = 0; i < e.getValue().size(); i++)
                if (e.getValue().get(i).withSound) ex.add("animsync " + e.getKey() / 100 + " " + e.getKey() % 100 + " " + i);
        for (int c = 0; c < MAX_CHAINS; c++)
            for (int id = 0; id < 64; id++) if (padColor[c][id] != 0) ex.add("padcolor " + c + " " + id + " " + padColor[c][id]);
        for (Inst i : insts) ex.add(i.line());
        if (song != null) {
            ex.add("song " + song);
            ex.add("songpos " + Math.round(songPos));
            for (double[] s : slices) ex.add("slice " + Math.round(s[0]) + " " + Math.round(s[1]));
        }
        writeLines(new File(dir, SIDECAR), ex);
        new File(dir, "padatolyesi.txt").delete();
    }

    static String multiName(int i) {
        StringBuilder sb = new StringBuilder();
        i++;
        while (i > 0) { i--; sb.insert(0, (char) ('a' + i % 26)); i /= 26; }
        return sb.toString();
    }

    /** Var olan dosya adinin harf bicimini korur. */
    static String name(Map<String, File> files, String want) {
        File f = files.get(want.toLowerCase(Locale.ROOT));
        return f != null ? f.getName() : want;
    }

    // ================= zip =================

    /** Zip'i projeler klasorune acar, proje klasorunu dondurur. */
    public static File importZip(File zip, File projects) throws IOException {
        File tmp = new File(projects, ".acilan-" + System.nanoTime());
        tmp.mkdirs();
        try {
            IOException last = null;
            boolean ok = false;
            for (Charset cs : new Charset[]{StandardCharsets.UTF_8, charset("x-windows-949"), charset("IBM437")}) {
                if (cs == null) continue;
                try { extract(zip, tmp, cs); ok = true; break; }
                catch (IOException | IllegalArgumentException e) {
                    last = e instanceof IOException io ? io : new IOException(e);
                    deleteTree(tmp); tmp.mkdirs();
                }
            }
            if (!ok) throw last != null ? last : new IOException(Tr.t("zip açılamadı"));
            File root = findInfo(tmp, 0);
            if (root == null) throw new IOException(Tr.t("Bu zip bir Launchpad paketi değil (içinde 'info' dosyası yok)."));
            Pack p = load(root);
            File target = uniqueDir(projects, p.title);
            Files.move(root.toPath(), target.toPath());
            return target;
        } finally {
            deleteTree(tmp);
        }
    }

    static Charset charset(String n) {
        try { return Charset.forName(n); } catch (Exception e) { return null; }
    }

    static void extract(File zip, File to, Charset cs) throws IOException {
        Path base = to.toPath().toAbsolutePath().normalize();
        try (ZipFile zf = new ZipFile(zip, cs)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName().replace('\\', '/');
                if (n.startsWith("__MACOSX/") || n.contains("/._") || n.startsWith("._")) continue;
                Path out = base.resolve(n).normalize();
                if (!out.startsWith(base)) continue;              // zip-slip korumasi
                if (e.isDirectory()) { Files.createDirectories(out); continue; }
                Files.createDirectories(out.getParent());
                try (InputStream in = zf.getInputStream(e)) { Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING); }
            }
        }
    }

    static File findInfo(File d, int depth) {
        if (depth > 4) return null;
        File[] l = d.listFiles();
        if (l == null) return null;
        for (File f : l) if (f.isFile() && f.getName().equalsIgnoreCase("info")) return d;
        for (File f : l) if (f.isDirectory()) { File r = findInfo(f, depth + 1); if (r != null) return r; }
        return null;
    }

    public void exportZip(File out) throws IOException {
        save();
        Path base = dir.toPath();
        try (ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(out), StandardCharsets.UTF_8)) {
            try (var walk = Files.walk(base)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    if (Files.isDirectory(p)) continue;
                    String rel = base.relativize(p).toString().replace('\\', '/');
                    if (rel.startsWith("kayitlar/") || rel.startsWith("kaynak/")) continue;
                    zo.putNextEntry(new ZipEntry(rel));
                    Files.copy(p, zo);
                    zo.closeEntry();
                }
            }
        }
    }

    // ================= yardimcilar =================

    public static File uniqueDir(File parent, String title) {
        String slug = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").trim();
        if (slug.isEmpty()) slug = "sarki";
        if (slug.length() > 60) slug = slug.substring(0, 60).trim();
        File f = new File(parent, slug);
        for (int i = 2; f.exists(); i++) f = new File(parent, slug + " " + i);
        return f;
    }

    static Map<String, File> lowerMap(File dir) {
        Map<String, File> m = new HashMap<>();
        File[] l = dir.listFiles();
        if (l != null) for (File f : l) m.put(f.getName().toLowerCase(Locale.ROOT), f);
        return m;
    }

    public static List<String> readLines(File f) throws IOException {
        byte[] b = Files.readAllBytes(f.toPath());
        String s;
        try {
            s = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            Charset k = charset("x-windows-949");
            s = new String(b, k != null ? k : StandardCharsets.ISO_8859_1);
        }
        if (s.startsWith("﻿")) s = s.substring(1);
        return Arrays.asList(s.split("\\r?\\n|\\r"));
    }

    static void writeLines(File f, List<String> lines) throws IOException {
        Files.writeString(f.toPath(), String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
    }

    public static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] l = f.listFiles();
        if (l != null) for (File x : l) deleteTree(x);
        f.delete();
    }

    /** Ses dosyasini projeye kopyalar, projedeki adini dondurur. */
    public String addSoundFile(File src) throws IOException { return addSoundFile(src, src.getName()); }

    public String addSoundFile(File src, String wanted) throws IOException {
        soundsDir().mkdirs();
        String n = wanted.replaceAll("[\\s/\\\\:]+", "_");
        File t = new File(soundsDir(), n);
        if (t.exists() && t.length() != src.length()) {
            int dot = n.lastIndexOf('.');
            String a = dot > 0 ? n.substring(0, dot) : n, e = dot > 0 ? n.substring(dot) : "";
            for (int i = 2; t.exists(); i++) t = new File(soundsDir(), a + "_" + i + e);
        }
        if (!t.exists()) Files.copy(src.toPath(), t.toPath());
        forgetSoundIndex();
        return t.getName();
    }
}
