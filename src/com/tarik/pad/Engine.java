package com.tarik.pad;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.function.IntConsumer;

/**
 * Calma motoru: tusa basinca ses + isik, zincirler, barlar (efekt), otomatik calma, adim adim rehber, kayit.
 * Tek bir saat is parcacigi isik animasyonlarini ve otomatik calmayi zamanlar, sonra son renkleri
 * hem ekrana (display) hem cihaza (Midi) verir.
 */
public final class Engine implements Midi.Listener {
    public enum Mode { FREE, AUTO, GUIDE }

    public static final int SRC_USER = 0, SRC_AUTO = 1;

    private final Audio audio = Audio.get();
    public final Midi midi;
    private volatile Model model;
    private Pack pack;
    private int chain;
    private Mode mode = Mode.FREE;

    // isik katmanlari
    private final int[] anim = new int[Model.COUNT];
    private final Run[] owner = new Run[Model.COUNT];
    private final List<Run> runs = new ArrayList<>();
    private final boolean[] pressed = new boolean[Model.COUNT];
    private volatile int[] display = new int[Model.COUNT];
    private volatile int[] ledOverride;
    private volatile Midi.Listener inputOverride;

    // tus basina dongu sayaclari (ayni tusta birden fazla ses/isik varsa sirayla)
    private final Map<Integer, Integer> soundTurn = new HashMap<>(), ledTurn = new HashMap<>();
    private final Map<String, Audio.Sample> samples = new HashMap<>();

    // otomatik calma
    private long[] tlTime = new long[0];
    private Pack.Auto[] tlEv = new Pack.Auto[0];
    private long tlTotal;
    private int tlIdx;
    private double tlPos;
    private boolean tlPlaying, tlPaused;
    private double speed = 1;

    // adim adim
    private List<int[]> steps = List.of();
    private int stepIdx;
    private final Set<Integer> stepLeft = new HashSet<>();

    // kayit
    private List<Pack.Auto> recEvents;
    private long recLast;

    public volatile Runnable onState;           // mod/konum/zincir degisti (arayuz yeniler)
    public volatile IntConsumer onPressVisual;  // tusa basildi (ekran efekti icin)

    public Engine(Model m) {
        model = m;
        midi = new Midi(m, this);
        Thread t = new Thread(this::clock, "isik-saati");
        t.setDaemon(true);
        t.start();
    }

    public Model model() { return model; }

    public void setModel(Model m) { model = m; midi.setModel(m); }

    public synchronized Pack pack() { return pack; }

    public synchronized int chain() { return chain; }

    public synchronized Mode mode() { return mode; }

    public int[] display() { return display; }

    public boolean isPressed(int id) { return pressed[id]; }

    public void setLedOverride(int[] leds) { ledOverride = leds; }

    public void setInputOverride(Midi.Listener l) { inputOverride = l; }

    // ================= paket =================

    /** Paketi acar; sesleri arka planda yukler. progress(yuklenen, toplam). */
    public void open(Pack p, java.util.function.BiConsumer<Integer, Integer> progress) {
        synchronized (this) {
            stopEverything();
            pack = p;
            chain = 0;
            mode = Mode.FREE;
            soundTurn.clear(); ledTurn.clear();
            samples.clear();
            audio.resetFx();
            compileTimeline(p.autoPlay);
        }
        Set<String> names = new LinkedHashSet<>();
        for (List<Pack.Sound> l : p.sounds.values()) for (Pack.Sound s : l) names.add(s.file());
        for (Pack.Bar b : p.bars) if (b.sound != null) names.add(b.sound);
        int total = names.size(), done = 0;
        for (String n : names) {
            Audio.Sample s = audio.load(p.soundFile(n));
            synchronized (this) { if (pack != p) return; if (s != null) samples.put(n, s); }
            done++;
            if (progress != null && (done % 4 == 0 || done == total)) progress.accept(done, total);
        }
        if (progress != null) progress.accept(total, total);
    }

    /** Duzenleyicide yeni eklenen sesi yukler. */
    public void loadSound(String name) {
        Pack p;
        synchronized (this) { p = pack; }
        if (p == null) return;
        Audio.Sample s = audio.load(p.soundFile(name));
        synchronized (this) { if (s != null) samples.put(name, s); }
    }

    public synchronized int missingSounds() {
        if (pack == null) return 0;
        Set<String> miss = new HashSet<>();
        for (List<Pack.Sound> l : pack.sounds.values()) for (Pack.Sound s : l) if (!samples.containsKey(s.file())) miss.add(s.file());
        return miss.size();
    }

    // ================= dongu barlari =================

    private final Map<Integer, Float> loopLevel = new HashMap<>();

    /** Barin seviyesi: efekt bariysa efektin gucu, dongu bariysa dongunun sesi. */
    public synchronized float barLevel(Pack.Bar b) {
        return b.sound != null ? loopLevel.getOrDefault(b.start, 0f) : audio.level(b.effect);
    }

    static String loopTag(Pack.Bar b) { return "bardongu" + b.start; }

    /** 0 = dur; 0'dan buyukse dongu calar ve sesi bu kadardir. */
    public synchronized void setLoopLevel(Pack.Bar b, float lv) {
        String tag = loopTag(b);
        if (lv <= 0) {
            loopLevel.remove(b.start);
            audio.stop(tag);
            return;
        }
        loopLevel.put(b.start, lv);
        float g = lv * lv * 0.85f + lv * 0.15f;        // kulaga esit adimlarla artsin
        if (!audio.playing(tag)) {
            Audio.Sample s = samples.get(b.sound);
            if (s != null) audio.play(s, 0, tag, g);
        } else audio.setGain(tag, g);
    }

    public synchronized void stopBarLoop(Pack.Bar b) { setLoopLevel(b, 0); }

    public synchronized void close() {
        stopEverything();
        pack = null;
    }

    synchronized void stopEverything() {
        tlPlaying = false;
        tlPaused = false;
        runs.clear();
        Arrays.fill(anim, 0);
        Arrays.fill(owner, null);
        Arrays.fill(pressed, false);
        steps = List.of();
        stepLeft.clear();
        loopLevel.clear();
        audio.stopAll();
    }

    public synchronized void setChain(int c) {
        if (pack == null || c < 0 || c >= pack.chains || c == chain) return;
        chain = c;
        if (recEvents != null) recAdd(new Pack.Auto(Pack.A_CHAIN, -1, c));
        if (mode == Mode.GUIDE) guideCheckChain();
        state();
    }

    // ================= tuslar =================

    @Override public void midiPress(int id, int vel) {
        Midi.Listener o = inputOverride;
        if (o != null) { o.midiPress(id, vel); return; }
        press(id, SRC_USER);
    }

    @Override public void midiRelease(int id) {
        Midi.Listener o = inputOverride;
        if (o != null) { o.midiRelease(id); return; }
        release(id, SRC_USER);
    }

    public synchronized void press(int id, int src) {
        if (pack == null || id < 0 || id >= Model.COUNT) return;
        pressed[id] = true;
        if (src == SRC_USER && mode == Mode.AUTO && tlPlaying && !tlPaused) { /* kullanici da calabilir */ }
        if (Model.isSide(id)) {
            int m = Model.mc(id);
            if (m >= 9 && m <= 16) {
                if (src == SRC_USER && mode == Mode.GUIDE) guideHit(id);
                setChain(m - 9);
            }
            return;
        }
        if (!Model.isGrid(id)) return;
        if (recEvents != null) recAdd(new Pack.Auto(Pack.A_ON, id, 0));
        IntConsumer pv = onPressVisual;
        if (pv != null) pv.accept(id);

        Pack.Bar bar = pack.barAt(id);
        if (bar != null) {
            int i = bar.indexOf(id);
            float lv = (i + 1f) / bar.len, cur = barLevel(bar);
            if (i == 0 && Math.abs(cur - lv) < 0.01f) lv = 0;
            if (bar.sound != null) setLoopLevel(bar, lv);
            else audio.setLevel(bar.effect, lv);
            if (src == SRC_USER && mode == Mode.GUIDE) guideHit(id);
            return;
        }

        int k = Pack.key(chain, id);
        List<Pack.Sound> ss = pack.soundsOf(chain, id);
        if (!ss.isEmpty()) {
            int t = soundTurn.merge(k, 1, Integer::sum) - 1;
            Pack.Sound s = ss.get(t % ss.size());
            Audio.Sample smp = samples.get(s.file());
            if (smp != null) audio.play(smp, s.loop(), k);
            if (s.wormhole() >= 1 && s.wormhole() <= pack.chains) {
                int w = s.wormhole() - 1;
                if (w != chain) { chain = w; if (recEvents != null) recAdd(new Pack.Auto(Pack.A_CHAIN, -1, w)); }
            }
        }
        List<Led.Anim> ll = pack.ledsOf(k / 100, id);
        if (!ll.isEmpty()) {
            int t = ledTurn.merge(k, 1, Integer::sum) - 1;
            startAnim(ll.get(t % ll.size()), k);
        }
        if (src == SRC_USER && mode == Mode.GUIDE) guideHit(id);
        state();
    }

    public synchronized void release(int id, int src) {
        if (id < 0 || id >= Model.COUNT) return;
        pressed[id] = false;
        if (pack == null || !Model.isGrid(id)) return;
        if (recEvents != null) recAdd(new Pack.Auto(Pack.A_OFF, id, 0));
        // basili tuttukca calan (dongu = 0) ses ve isiklari durdur
        for (int c = 0; c < pack.chains; c++) {
            int k = Pack.key(c, id);
            for (Pack.Sound s : pack.soundsOf(c, id)) if (s.loop() == 0) { audio.stop(k); break; }
            for (Run r : new ArrayList<>(runs)) if (r.key == k && r.anim.loop == 0) killRun(r);
        }
    }

    /** Tum tuslari birak (fare penceresi disina ciktiginda vs). */
    public synchronized void releaseAll() {
        for (int i = 0; i < Model.COUNT; i++) if (pressed[i]) release(i, SRC_USER);
    }

    // ================= isik animasyonu =================

    final class Run {
        final Led.Anim anim;
        final int key;
        int pc, loopsLeft;
        long next;

        final long start = System.nanoTime();

        Run(Led.Anim a, int key) { anim = a; this.key = key; loopsLeft = a.loop; next = start; }
    }

    /** Duzenleyicide animasyonu sadece isik olarak onizler. */
    public synchronized void previewAnim(Led.Anim a) { startAnim(a, -7); }

    /** Duzenleyicide bir tusu ses+isikla dener. */
    public synchronized void tryPad(int id) { press(id, SRC_AUTO); }

    void startAnim(Led.Anim a, int key) {
        for (Run r : new ArrayList<>(runs)) if (r.key == key) killRun(r);
        Run r = new Run(a, key);
        runs.add(r);
        stepRun(r, System.nanoTime());
    }

    void killRun(Run r) {
        runs.remove(r);
        for (int i = 0; i < Model.COUNT; i++) if (owner[i] == r) { owner[i] = null; anim[i] = 0; }
    }

    /** Bekleme gelene kadar komutlari isletir. false = bitti. */
    boolean stepRun(Run r, long now) {
        List<Led.Cmd> cmds = r.anim.cmds;
        int guard = 0;
        while (r.next <= now) {
            if (r.pc >= cmds.size()) {
                if (r.anim.loop == 0 || r.loopsLeft > 1 || (r.anim.withSound && audio.playing(r.key))) {
                    if (r.loopsLeft > 1) r.loopsLeft--;
                    r.pc = 0;
                    if (cmds.isEmpty() || ++guard > 4) return true;
                    continue;
                }
                return false;
            }
            Led.Cmd c = cmds.get(r.pc++);
            switch (c.type()) {
                case Led.ON -> { anim[c.id()] = c.color(); owner[c.id()] = c.color() == 0 ? null : r; }
                case Led.OFF -> { anim[c.id()] = 0; owner[c.id()] = null; }
                case Led.DELAY -> r.next += c.ms() * 1_000_000L;
            }
        }
        return true;
    }

    // ================= saat =================

    private void clock() {
        long last = System.nanoTime();
        long frame = 0;
        while (true) {
            long now = System.nanoTime();
            int[] out;
            synchronized (this) {
                for (Run r : new ArrayList<>(runs)) {
                    // "sesle birlikte" animasyon: ses bitince isiklar da biter
                    if (r.anim.withSound && now - r.start > 40_000_000L && !audio.playing(r.key)) { killRun(r); continue; }
                    if (!stepRun(r, now)) runs.remove(r);
                }
                if (tlPlaying && !tlPaused) {
                    tlPos += (now - last) / 1e6 * speed;
                    while (tlIdx < tlEv.length && tlTime[tlIdx] <= tlPos) execAuto(tlEv[tlIdx++]);
                    if (tlIdx >= tlEv.length && tlPos >= tlTotal + 300) { tlPlaying = false; releaseAllAuto(); state(); }
                }
                out = compose(now);
            }
            last = now;
            display = out;
            if (++frame % 2 == 0) midi.flush(out);
            try { Thread.sleep(1); } catch (InterruptedException e) { return; }
        }
    }

    int[] compose(long now) {
        int[] o = new int[Model.COUNT];
        int[] ov = ledOverride;
        if (ov != null) { for (int i = 0; i < Model.COUNT; i++) o[i] = Math.max(0, ov[i]); return o; }
        if (pack == null) return o;
        // yan tuslar: proje renkleri + zincir gostergesi
        for (Map.Entry<Integer, Integer> e : pack.sideColors.entrySet()) o[e.getKey()] = e.getValue();
        if (pack.chains > 1) {
            for (int c = 0; c < pack.chains; c++) {
                int id = Model.fromMc(9 + c);
                int base = pack.sideColors.getOrDefault(id, 3);
                o[id] = c == chain ? base : dim(base, 0.18);
            }
        }
        int[] base = pack.padColor[Math.max(0, Math.min(Pack.MAX_CHAINS - 1, chain))];
        for (int i = 0; i < 64; i++) if (base[i] != 0) o[i] = base[i];
        for (int i = 0; i < Model.COUNT; i++) if (anim[i] != 0) o[i] = anim[i];
        for (Pack.Bar b : pack.bars) {
            float lv = barLevel(b);
            for (int i = 0; i < b.len; i++) {
                int id = b.cell(i);
                if (id < 0) continue;
                o[id] = (i + 1f) / b.len <= lv + 0.001f ? b.color : dim(b.color, 0.12);
            }
        }
        if (mode == Mode.GUIDE && stepIdx < steps.size()) {
            boolean blink = (now / 180_000_000L) % 2 == 0;
            if (stepIdx + 1 < steps.size())
                for (int id : steps.get(stepIdx + 1)) if (!stepLeft.contains(id)) o[id] = Palette.fromRgb(0x203828);
            for (int id : stepLeft) o[id] = blink ? 21 : Palette.fromRgb(0x0a5a1a);
        }
        return o;
    }

    public static int dim(int c, double k) {
        int rgb = Palette.rgb(c);
        int r = (int) (((rgb >> 16) & 255) * k), g = (int) (((rgb >> 8) & 255) * k), b = (int) ((rgb & 255) * k);
        return Palette.fromRgb(Math.max(r, 6) << 16 | Math.max(g, 6) << 8 | Math.max(b, 6));
    }

    void state() { Runnable r = onState; if (r != null) r.run(); }

    // ================= modlar =================

    public synchronized void setMode(Mode m) {
        if (pack == null) return;
        tlPlaying = false; tlPaused = false;
        releaseAllAuto();
        audio.stopAll();
        loopLevel.clear();
        mode = m;
        if (m == Mode.GUIDE) { buildSteps(pack.autoPlay); stepIdx = 0; chain = 0; loadStep(); }
        if (m == Mode.AUTO) { compileTimeline(pack.autoPlay); seekLocked(0); }
        state();
    }

    // ---- otomatik calma ----

    public synchronized void playTimeline(List<Pack.Auto> evs) {
        mode = Mode.AUTO;
        compileTimeline(evs);
        seekLocked(0);
        tlPlaying = true; tlPaused = false;
        state();
    }

    void compileTimeline(List<Pack.Auto> evs) {
        List<Long> ts = new ArrayList<>();
        List<Pack.Auto> es = new ArrayList<>();
        long t = 0;
        for (Pack.Auto a : evs) {
            if (a.type() == Pack.A_DELAY) { t += a.value(); continue; }
            ts.add(t); es.add(a);
        }
        tlTime = new long[ts.size()];
        for (int i = 0; i < ts.size(); i++) tlTime[i] = ts.get(i);
        tlEv = es.toArray(new Pack.Auto[0]);
        tlTotal = t;
        tlIdx = 0; tlPos = 0;
    }

    void execAuto(Pack.Auto a) {
        switch (a.type()) {
            case Pack.A_ON -> press(a.id(), SRC_AUTO);
            case Pack.A_OFF -> release(a.id(), SRC_AUTO);
            case Pack.A_CHAIN -> { if (a.value() < pack.chains) { chain = a.value(); state(); } }
            default -> { }
        }
    }

    void releaseAllAuto() {
        for (int i = 0; i < 64; i++) if (pressed[i]) release(i, SRC_AUTO);
    }

    public synchronized boolean autoPlaying() { return tlPlaying && !tlPaused; }

    public synchronized boolean autoStarted() { return tlPlaying; }

    public synchronized void autoPlayPause() {
        if (pack == null) return;
        if (!tlPlaying) {
            if (tlIdx >= tlEv.length) seekLocked(0);
            tlPlaying = true; tlPaused = false;
        } else tlPaused = !tlPaused;
        if (tlPaused) { releaseAllAuto(); audio.stopAll(); loopLevel.clear(); }
        state();
    }

    public synchronized void autoStop() {
        tlPlaying = false; tlPaused = false;
        seekLocked(0);
        state();
    }

    public synchronized void seek(double ms) { seekLocked(ms); state(); }

    void seekLocked(double ms) {
        ms = Math.max(0, Math.min(tlTotal, ms));
        audio.stopAll();
        loopLevel.clear();
        releaseAllAuto();
        runs.clear();
        Arrays.fill(anim, 0);
        Arrays.fill(owner, null);
        int c = 0, i = 0;
        while (i < tlEv.length && tlTime[i] < ms) { if (tlEv[i].type() == Pack.A_CHAIN) c = tlEv[i].value(); i++; }
        if (pack != null && c < pack.chains) chain = c;
        tlIdx = i;
        tlPos = ms;
    }

    public synchronized void setSpeed(double s) { speed = s; state(); }

    public synchronized double speed() { return speed; }

    public synchronized double position() { return tlPos; }

    public synchronized long total() { return tlTotal; }

    // ---- adim adim ----

    void buildSteps(List<Pack.Auto> evs) {
        List<int[]> out = new ArrayList<>();
        List<Integer> cur = new ArrayList<>();
        int ch = 0;
        for (Pack.Auto a : evs) {
            switch (a.type()) {
                case Pack.A_ON -> { if (!cur.contains(a.id())) cur.add(a.id()); }
                case Pack.A_DELAY -> { if (a.value() >= 12 && !cur.isEmpty()) { out.add(toArr(cur)); cur.clear(); } }
                case Pack.A_CHAIN -> {
                    if (!cur.isEmpty()) { out.add(toArr(cur)); cur.clear(); }
                    if (a.value() != ch) { out.add(new int[]{Model.fromMc(9 + a.value())}); ch = a.value(); }
                }
                default -> { }
            }
        }
        if (!cur.isEmpty()) out.add(toArr(cur));
        steps = out;
    }

    static int[] toArr(List<Integer> l) { return l.stream().mapToInt(Integer::intValue).toArray(); }

    void loadStep() {
        stepLeft.clear();
        if (stepIdx < steps.size()) for (int id : steps.get(stepIdx)) stepLeft.add(id);
        guideCheckChain();
    }

    void guideCheckChain() {
        // siradaki adim zincir degistirmekse ve zaten o zincirdeysek atla
        while (stepIdx < steps.size() && steps.get(stepIdx).length == 1 && Model.isSide(steps.get(stepIdx)[0])
            && Model.mc(steps.get(stepIdx)[0]) - 9 == chain) {
            stepIdx++;
            stepLeft.clear();
            if (stepIdx < steps.size()) for (int id : steps.get(stepIdx)) stepLeft.add(id);
        }
    }

    void guideHit(int id) {
        if (!stepLeft.remove(id)) return;
        if (stepLeft.isEmpty()) { stepIdx++; loadStep(); }
        state();
    }

    public synchronized int stepIndex() { return stepIdx; }

    public synchronized List<int[]> steps() { return steps; }

    public synchronized int stepCount() { return steps.size(); }

    public synchronized void guideRestart() { stepIdx = 0; chain = 0; loadStep(); state(); }

    public synchronized void guideSkip(int d) {
        stepIdx = Math.max(0, Math.min(steps.size(), stepIdx + d));
        loadStep();
        state();
    }

    // ================= kayit =================

    public synchronized boolean recording() { return recEvents != null; }

    public synchronized void startRecording() {
        recEvents = new ArrayList<>();
        recLast = System.nanoTime();
        if (chain != 0) recEvents.add(new Pack.Auto(Pack.A_CHAIN, -1, chain));
        audio.startRecording();
        state();
    }

    void recAdd(Pack.Auto a) {
        long now = System.nanoTime();
        int ms = (int) ((now - recLast) / 1_000_000L);
        if (ms > 0) { recEvents.add(new Pack.Auto(Pack.A_DELAY, -1, ms)); recLast += ms * 1_000_000L; }
        recEvents.add(a);
    }

    /** Kaydi bitirir: kayitlar/ klasorune .txt (tuslar) ve .wav (ses) yazar. Dondurur: txt dosyasi. */
    public File stopRecording() throws IOException {
        List<Pack.Auto> ev;
        Pack p;
        synchronized (this) {
            ev = recEvents;
            recEvents = null;
            p = pack;
            state();
        }
        if (ev == null || p == null) { audio.stopRecording(null); return null; }  // kayit atilir
        File d = p.recordingsDir();
        d.mkdirs();
        String n = "kayit-" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss").format(new Date());
        File txt = new File(d, n + ".txt");
        Files.writeString(txt.toPath(), String.join("\n", Pack.writeAuto(ev)) + "\n");
        audio.stopRecording(new File(d, n + ".wav"));
        return txt;
    }
}
