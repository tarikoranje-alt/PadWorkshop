package com.tarik.pad;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleFunction;

/**
 * Hazir donguler: hepsi dikissiz doner (sonu basina ulanir). Adlarinda temposu yazar,
 * ayni tempodakiler birlikte calinabilir. Melodiler La minor (Lam - Fa - Do - Sol) uzerine.
 */
final class Loops {
    private Loops() { }

    static final int SR = Audio.RATE;

    static double f(int midi) { return 440 * Math.pow(2, (midi - 69) / 12.0); }

    /** Basit sirali calici: 16'lik adimlar, uzunluk boyunca sarar (dongu dikissiz olur). */
    static final class Seq {
        final double stepSec;
        final int steps, len;
        final float[] l, r;

        Seq(double bpm, int bars) { this(60.0 / bpm / 4, bars * 16, true); }

        /** Serbest adim suresiyle (ornegin 9/8 icin sekizlik). */
        static Seq steps(double stepSec, int steps) { return new Seq(stepSec, steps, true); }

        private Seq(double stepSec, int steps, boolean raw) {
            this.stepSec = stepSec;
            this.steps = steps;
            len = (int) Math.round(stepSec * steps * SR);
            l = new float[len];
            r = new float[len];
        }

        Seq hit(float[][] s, double step, double g) { return hit(s, step, g, -1); }

        /** maxSteps > 0 ise ses o kadar adimdan sonra yumusakca kesilir. */
        Seq hit(float[][] s, double step, double g, double maxSteps) {
            int at = (int) Math.round(step * stepSec * SR), n = s[0].length;
            int cut = maxSteps > 0 ? Math.min(n, (int) (maxSteps * stepSec * SR)) : n;
            int fade = Math.min(cut / 3, SR / 100);
            for (int i = 0; i < cut; i++) {
                double e = maxSteps > 0 && i > cut - fade ? (cut - i) / (double) fade : 1;
                int j = Math.floorMod(at + i, len);
                l[j] += (float) (s[0][i] * g * e);
                r[j] += (float) (s[1][i] * g * e);
            }
            return this;
        }

        /** Desen: her harf bir adim. x = vur, o = hafif, - = cok hafif, . = bos. Desen uzunlugu boyunca tekrar eder. */
        Seq pat(float[][] s, String p, double g) {
            p = p.replace(" ", "");
            for (int b = 0; b < steps; b += p.length())
                for (int k = 0; k < p.length() && b + k < steps; k++) {
                    char c = p.charAt(k);
                    if (c == 'x') hit(s, b + k, g);
                    else if (c == 'o') hit(s, b + k, g * 0.55);
                    else if (c == '-') hit(s, b + k, g * 0.3);
                }
            return this;
        }

        /** Notalar: {adim, midi, uzunluk(adim)}. */
        Seq notes(DoubleFunction<float[][]> syn, int[][] ns, double g) {
            Map<Integer, float[][]> cache = new HashMap<>();
            for (int[] n : ns) hit(cache.computeIfAbsent(n[1], m -> syn.apply(f(m))), n[0], g, n[2]);
            return this;
        }

        /** Akorlar: her olcu (16 adim) bir akor, akor notalari midi olarak. */
        Seq chords(DoubleFunction<float[][]> syn, int[][] chords, int everySteps, double g, double hold) {
            Map<Integer, float[][]> cache = new HashMap<>();
            for (int i = 0; i * everySteps < steps; i++)
                for (int m : chords[i % chords.length])
                    hit(cache.computeIfAbsent(m, x -> syn.apply(f(x))), i * everySteps, g, hold);
            return this;
        }

        float[][] done(double drive) {
            if (drive > 0)
                for (int i = 0; i < len; i++) { l[i] = (float) Math.tanh(l[i] * drive); r[i] = (float) Math.tanh(r[i] * drive); }
            return new float[][]{l, r};
        }

        float[][] lowpass(double fc) {
            SoundLib.onePole(l, fc, false);
            SoundLib.onePole(r, fc, false);
            return new float[][]{l, r};
        }
    }

    static void put(String cat, String name, float[][] lr) throws IOException { SoundLib.put(cat, name, lr); }

    // La minor ilerlemesi: Lam - Fa - Do - Sol
    static final int[][] PROG = {{57, 60, 64}, {53, 57, 60}, {55, 60, 64}, {55, 59, 62}};
    static final int[] PROG_ROOT = {45, 41, 48, 43};

    static void generate() throws IOException {
        float[][] kick = SoundLib.kick(150, 45, 0.45, false), k808 = SoundLib.kick(120, 48, 1.1, true), snare = SoundLib.snare(),
            clap = SoundLib.clap(), hat = SoundLib.hat(0.05), ohat = SoundLib.hat(0.3), rim = SoundLib.rim(),
            shaker = SoundLib.shaker(), cow = SoundLib.cowbell(), crash = SoundLib.crash();

        // ================= ritim =================
        String R = "Ritim döngüleri";
        put(R, "05_Lofi_80_BPM", new Seq(80, 2)
            .pat(kick, "x......x..x.....  x......x..x..x..", 0.8).pat(snare, "....x.......x...", 0.6)
            .pat(hat, "x.o.x.o.x.o.x.o.", 0.3).pat(SoundLib.vinyl(), "x...............................", 0.5).lowpass(4500));
        put(R, "06_Funk_100_BPM", new Seq(100, 2)
            .pat(kick, "x..x..x...x.....x..x......x.x...", 0.8).pat(snare, "....x..o.o..x...", 0.6)
            .pat(hat, "xoxoxoxoxoxoxoxo", 0.28).done(1.2));
        put(R, "07_House_124_BPM", new Seq(124, 2)
            .pat(kick, "x...x...x...x...", 0.85).pat(clap, "....x.......x...", 0.55)
            .pat(ohat, "..x...x...x...x.", 0.35).pat(hat, "x-x-x-x-x-x-x-x-", 0.22).done(1.2));
        put(R, "08_Techno_128_BPM", new Seq(128, 2)
            .pat(kick, "x...x...x...x...", 0.9).pat(rim, "...x..x....x..x.", 0.35)
            .pat(ohat, "..x...x...x...x.", 0.3).pat(clap, "....o.......o...", 0.5).done(1.3));
        put(R, "09_Reggaeton_95_BPM", new Seq(95, 2)
            .pat(kick, "x...x...x...x...", 0.8).pat(snare, "...x..x....x..x.", 0.55).pat(hat, "x.x.x.x.x.x.x.x.", 0.25).done(1.2));
        put(R, "10_Drum_and_bass_170_BPM", new Seq(170, 2)
            .pat(kick, "x.........x.......x.x.....x.....", 0.85).pat(snare, "....x.......x...", 0.65)
            .pat(hat, "x.x.x.x.x.x.x.x.", 0.25).done(1.2));
        put(R, "11_Trap_hat_kosusu_140_BPM", trapRolls(hat, k808, clap));
        put(R, "12_Disko_115_BPM", new Seq(115, 2)
            .pat(kick, "x...x...x...x...", 0.8).pat(snare, "....x.......x...", 0.55)
            .pat(ohat, "..x...x...x...x.", 0.35).pat(shaker, "xoxoxoxoxoxoxoxo", 0.25).done(1.2));
        put(R, "13_Darbuka_maksum_100_BPM", new Seq(100, 2)
            .pat(Instruments.dum(), "x.......x.......", 0.9).pat(Instruments.tek(), "...x..x.....x...", 0.7)
            .pat(Instruments.ka(), ".o...o.o.o...o.o", 0.5).done(1.1));
        // 9/8 karsilama: 2+2+2+3, adim = sekizlik
        Seq k98 = Seq.steps(60.0 / 120 / 2, 18);
        put(R, "14_Karsilama_9-8_120_BPM", k98.pat(Instruments.dum(), "x...x.x..", 0.9).pat(Instruments.tek(), "..x....x.", 0.7)
            .pat(Instruments.ka(), ".o.o....o", 0.45).done(1.1));
        put(R, "15_Sadece_kick_120_BPM", new Seq(120, 1).pat(kick, "x...x...x...x...", 0.9).done(0));
        put(R, "16_Sadece_el_cirpma_120_BPM", new Seq(120, 1).pat(clap, "....x.......x...", 0.9).done(0));
        put(R, "17_Rock_110_BPM", new Seq(110, 2)
            .pat(kick, "x.....x.x.......x.....x.x...x...", 0.85).pat(snare, "....x.......x...", 0.7)
            .pat(hat, "x.x.x.x.x.x.x.x.", 0.3).hit(crash, 0, 0.35).done(1.2));

        // ================= perkusyon =================
        String P = "Perküsyon döngüleri";
        put(P, "01_Shaker_120_BPM", new Seq(120, 1).pat(shaker, "xoooxoooxoooxooo", 0.8).done(0));
        put(P, "02_Tef_120_BPM", new Seq(120, 1).pat(Instruments.tambourine(), "..x...x...x...x.", 0.8)
            .pat(Instruments.tambourine(), "-.-.-.-.-.-.-.-.", 0.6).done(0));
        float[][] cLo = Instruments.hand(220, 0.25), cHi = Instruments.hand(330, 0.18), bLo = Instruments.hand(360, 0.12), bHi = Instruments.hand(480, 0.1);
        put(P, "03_Konga_100_BPM", new Seq(100, 2).pat(cHi, "..x...x...x.o.x.", 0.7).pat(cLo, "......x.......x.", 0.7)
            .pat(cHi, "o...o...o...o...", 0.35).done(1.1));
        put(P, "04_Bongo_110_BPM", new Seq(110, 1).pat(bHi, "x.o.x.o.x.o.x.oo", 0.7).pat(bLo, "...x.......x....", 0.7).done(1.1));
        put(P, "05_Latin_karisik_100_BPM", new Seq(100, 2).pat(Instruments.claves(), "x..x..x...x.x...", 0.5)
            .pat(cow, "x.x.x.x.x.x.x.x.", 0.25).pat(cHi, "..x...x...x.o.x.", 0.6).pat(cLo, "......x.......x.", 0.6)
            .pat(shaker, "oxoxoxoxoxoxoxox", 0.2).done(1.1));
        put(P, "06_Darbuka_dolu_100_BPM", new Seq(100, 2)
            .pat(Instruments.dum(), "x.......x.....x.", 0.9).pat(Instruments.tek(), "...x..x.....x...", 0.7)
            .pat(Instruments.ka(), ".oo.o..o.oo.o.oo", 0.45).pat(Instruments.slap(), "............x...", 0.5).done(1.1));
        put(P, "07_Tahta_ve_ucgen_90_BPM", new Seq(90, 2).pat(Instruments.woodblock(), "x..x..x.x..x..x.", 0.6)
            .pat(Instruments.triangle(), "x...............................", 0.4).done(0));
        put(P, "08_Kalp_atisi_60_BPM", new Seq(60, 1).pat(SoundLib.kick(70, 40, 0.25, false), "x.x.............", 0.9).lowpass(900));

        // ================= bas =================
        String B = "Bas döngüleri";
        put(B, "01_Lam_sekizlik_120_BPM", new Seq(120, 2).notes(SoundLib::bass, n8(new int[]{33, 33, 33, 45, 33, 33, 43, 31,
            29, 29, 29, 41, 31, 31, 43, 31}), 0.8).done(1.1));
        put(B, "02_House_bas_124_BPM", new Seq(124, 2).notes(SoundLib::bass, offbeat(new int[]{33, 33, 33, 36, 29, 29, 31, 31}), 0.8).done(1.1));
        put(B, "03_808_kayan_140_BPM", new Seq(140, 2).notes(Instruments::bass808,
            new int[][]{{0, 33, 6}, {6, 33, 4}, {10, 45, 3}, {14, 33, 2}, {16, 29, 6}, {22, 29, 4}, {26, 31, 3}, {30, 43, 2}}, 0.9).done(1.2));
        put(B, "04_Funk_bas_100_BPM", new Seq(100, 2).notes(Instruments::bassGuitar,
            new int[][]{{0, 33, 2}, {3, 33, 1}, {4, 45, 1}, {6, 43, 2}, {8, 33, 2}, {11, 36, 1}, {12, 38, 2}, {14, 40, 2},
                {16, 29, 2}, {19, 29, 1}, {20, 41, 1}, {22, 40, 2}, {24, 31, 2}, {27, 31, 1}, {28, 43, 2}, {30, 38, 2}}, 0.8).done(1.1));
        int[][] walk = new int[32][];
        for (int i = 0; i < 32; i++) walk[i] = new int[]{i * 2, PROG_ROOT[i / 8] + (i % 4 == 3 ? 12 : 0), 2};
        put(B, "05_Lam-Fa-Do-Sol_bas_120_BPM", new Seq(120, 4).notes(SoundLib::bass, walk, 0.8).done(1.1));

        // ================= melodi =================
        String M = "Melodi döngüleri";
        int[] arpAm = {57, 60, 64, 69, 64, 60};
        int[][] arp = new int[32][];
        for (int i = 0; i < 32; i++) arp[i] = new int[]{i, arpAm[i % arpAm.length] + 12, 2};
        put(M, "01_Arp_Lam_120_BPM", new Seq(120, 2).notes(SoundLib::pluck, arp, 0.6).done(1.1));
        int[][] parp = new int[64][];
        for (int i = 0; i < 64; i++) { int[] c = PROG[i / 16]; parp[i] = new int[]{i, c[i % 3] + 12 * (1 + (i % 6) / 3), 2}; }
        put(M, "02_Arp_Lam-Fa-Do-Sol_120_BPM", new Seq(120, 4).notes(SoundLib::pluck, parp, 0.55).done(1.1));
        put(M, "03_Zil_melodisi_120_BPM", new Seq(120, 2).notes(Instruments::glock,
            new int[][]{{0, 81, 4}, {4, 84, 4}, {8, 88, 2}, {10, 86, 2}, {12, 84, 4}, {16, 79, 4}, {20, 81, 4}, {24, 76, 4}, {28, 79, 4}}, 0.6).done(0));
        int[][] house = {{57, 60, 64, 67}, {53, 57, 60, 64}};
        java.util.List<int[]> stabs = new java.util.ArrayList<>();
        for (int b = 0; b < 2; b++) for (int k : new int[]{2, 6, 10, 13}) for (int m : house[b]) stabs.add(new int[]{b * 16 + k, m, 2});
        put(M, "04_Piyano_house_124_BPM", new Seq(124, 2).notes(Instruments::piano, stabs.toArray(new int[0][]), 0.3).done(1.1));
        put(M, "05_Kalimba_100_BPM", new Seq(100, 2).notes(Instruments::kalimba,
            new int[][]{{0, 69, 3}, {3, 72, 3}, {6, 76, 2}, {8, 74, 3}, {11, 72, 3}, {14, 67, 2}, {16, 69, 3}, {19, 64, 3}, {22, 67, 2}, {24, 69, 8}}, 0.6).done(0));
        put(M, "06_Saz_hicaz_100_BPM", new Seq(100, 2).notes(Instruments::saz,
            new int[][]{{0, 69, 2}, {2, 70, 2}, {4, 73, 4}, {8, 74, 2}, {10, 73, 2}, {12, 70, 2}, {14, 69, 2},
                {16, 74, 2}, {18, 76, 2}, {20, 77, 2}, {22, 76, 2}, {24, 74, 2}, {26, 73, 2}, {28, 70, 2}, {30, 69, 2}}, 0.6).done(1.1));
        put(M, "07_8-bit_melodi_140_BPM", new Seq(140, 2).notes(Instruments::chip,
            new int[][]{{0, 81, 2}, {2, 84, 2}, {4, 88, 2}, {6, 84, 2}, {8, 86, 2}, {10, 83, 2}, {12, 79, 4},
                {16, 81, 2}, {18, 77, 2}, {20, 81, 2}, {22, 84, 2}, {24, 83, 4}, {28, 79, 4}}, 0.5).done(0));
        put(M, "08_Synth_lead_120_BPM", new Seq(120, 2).notes(SoundLib::lead,
            new int[][]{{0, 69, 3}, {3, 72, 3}, {6, 76, 2}, {8, 74, 4}, {12, 72, 4}, {16, 67, 3}, {19, 69, 3}, {22, 71, 2}, {24, 72, 8}}, 0.5).done(1.1));
        put(M, "09_Muzik_kutusu_90_BPM", new Seq(90, 2).notes(Instruments::musicBox,
            new int[][]{{0, 76, 2}, {2, 81, 2}, {4, 84, 2}, {6, 83, 2}, {8, 81, 4}, {12, 76, 4}, {16, 77, 2}, {18, 81, 2}, {20, 84, 2}, {22, 86, 2}, {24, 84, 8}}, 0.6).done(0));
        put(M, "10_Marimba_110_BPM", new Seq(110, 2).notes(Instruments::marimba,
            new int[][]{{0, 69, 2}, {2, 76, 2}, {3, 72, 1}, {6, 69, 2}, {8, 67, 2}, {10, 74, 2}, {11, 71, 1}, {14, 67, 2},
                {16, 65, 2}, {18, 72, 2}, {19, 69, 1}, {22, 65, 2}, {24, 67, 2}, {26, 74, 2}, {27, 71, 1}, {30, 67, 2}}, 0.6).done(0));

        // ================= akor =================
        String A = "Akor döngüleri";
        put(A, "07_Lam-Fa-Do-Sol_piyano_120_BPM", new Seq(120, 4).chords(Instruments::piano, withBass(PROG), 16, 0.35, 16).done(1.05));
        put(A, "08_Lam-Fa-Do-Sol_pad_120_BPM", progPad(120, PROG));
        put(A, "09_Gitar_tingirti_100_BPM", guitarStrum(100));
        put(A, "10_Org_120_BPM", new Seq(120, 4).chords(Instruments::organ, PROG, 16, 0.3, 16).done(1.05));
        put(A, "11_Rhodes_90_BPM", new Seq(90, 2).chords(SoundLib::epiano, new int[][]{{57, 60, 64, 67}, {50, 57, 60, 65}}, 16, 0.4, 16).done(1.05));
        put(A, "12_Yaylilar_Lam-Fa_80_BPM", progPad(80, new int[][]{{57, 60, 64, 69}, {53, 57, 60, 65}}));

        // ================= efekt =================
        String E = "Efekt döngüleri";
        put(E, "01_Yagmur", rain());
        put(E, "02_Uzay_ambiyansi", drone());
        put(E, "03_Plak_cizirtisi", SoundLib.vinyl());
        put(E, "04_Yukselis_4_olcu_120_BPM", riser4());
    }

    // ---- yardimcilar ----

    static int[][] n8(int[] ms) {
        int[][] o = new int[ms.length][];
        for (int i = 0; i < ms.length; i++) o[i] = new int[]{i * 2, ms[i], 2};
        return o;
    }

    static int[][] offbeat(int[] ms) {
        int[][] o = new int[ms.length][];
        for (int i = 0; i < ms.length; i++) o[i] = new int[]{i * 4 + 2, ms[i], 2};
        return o;
    }

    static int[][] withBass(int[][] prog) {
        int[][] o = new int[prog.length][];
        for (int i = 0; i < prog.length; i++) {
            o[i] = new int[prog[i].length + 1];
            o[i][0] = prog[i][0] - 12;
            System.arraycopy(prog[i], 0, o[i], 1, prog[i].length);
        }
        return o;
    }

    static float[][] trapRolls(float[][] hat, float[][] k808, float[][] clap) {
        Seq s = new Seq(140, 2);
        s.pat(k808, "x......x..x.....x.........x.....", 0.9).pat(clap, "........x.......", 0.6);
        for (int i = 0; i < 32; i += 2) s.hit(hat, i, 0.3);
        for (double t = 12; t < 14; t += 1 / 3.0) s.hit(hat, t, 0.22);     // uclu kosu
        for (double t = 28; t < 30; t += 0.25) s.hit(hat, t, 0.2);         // 64'luk kosu
        return s.done(1.2);
    }

    /** Uzun akor yuzeyi: her olcu bir akor, gecislerde yumusak birlesme. */
    static float[][] progPad(double bpm, int[][] chords) {
        double bar = 60.0 / bpm * 4;
        int n = (int) Math.round(bar * chords.length * SR), seg = (int) Math.round(bar * SR), xf = SR / 10;
        float[] l = new float[n], r = new float[n];
        double[] det = {-0.004, 0.003, -0.0015, 0.005};
        for (int c = 0; c < chords.length; c++)
            for (int m : chords[c])
                for (int k = 0; k < det.length; k++) {
                    double fr = f(m) * (1 + det[k]), ph = k * 0.25;
                    for (int i = -xf; i < seg + xf; i++) {
                        double e = i < xf ? (i + xf) / (2.0 * xf) : i > seg - xf ? (seg + xf - i) / (2.0 * xf) : 1;
                        ph += fr / SR;
                        ph -= Math.floor(ph);
                        float v = (float) ((ph * 2 - 1) * 0.18 * e);
                        int j = Math.floorMod(c * seg + i, n);
                        if (k % 2 == 0) l[j] += v; else r[j] += v;
                    }
                }
        for (int p = 0; p < 2; p++) { SoundLib.onePole(l, 1600, false); SoundLib.onePole(r, 1600, false); }
        return new float[][]{l, r};
    }

    static float[][] guitarStrum(double bpm) {
        Seq s = new Seq(bpm, 4);
        Instruments.Def d = Instruments.def("akorgitar");
        String rhythm = "x..x..x.x.x.x...";
        for (int b = 0; b < 4; b++) {
            int[] c = PROG[b];
            float[][] down = Instruments.chord(d, c), up = down;
            for (int k = 0; k < 16; k++)
                if (rhythm.charAt(k) == 'x') s.hit(k % 4 == 0 ? down : up, b * 16 + k, k % 4 == 0 ? 0.45 : 0.3, 4);
        }
        return s.done(1.1);
    }

    static float[][] rain() {
        int n = 6 * SR;
        float[] l = new float[n], r = new float[n];
        java.util.Random rnd = new java.util.Random(3);
        for (int i = 0; i < n; i++) { l[i] = (float) (SoundLib.noise() * 0.25); r[i] = (float) (SoundLib.noise() * 0.25); }
        SoundLib.onePole(l, 2500, false); SoundLib.onePole(r, 2500, false);
        for (int k = 0; k < 900; k++) {
            int at = rnd.nextInt(n);
            double fr = 1500 + rnd.nextDouble() * 3500, g = 0.1 + rnd.nextDouble() * 0.3;
            float[] ch = rnd.nextBoolean() ? l : r;
            for (int i = 0; i < SR / 60; i++) ch[(at + i) % n] += (float) (Math.sin(2 * Math.PI * fr * i / SR) * g * Math.exp(-i / (SR * 0.004)));
        }
        return new float[][]{l, r};
    }

    static float[][] drone() {
        double loop = 8.0;
        int n = (int) (loop * SR);
        float[] l = new float[n], r = new float[n];
        double[] fs = {55, 82.41, 110, 164.81, 220.5};
        for (int k = 0; k < fs.length; k++) {
            // tam devirli frekans: dongu dikissiz
            double fr = Math.round(fs[k] * loop) / loop, lfo = 1 / loop * (k + 1);
            for (int i = 0; i < n; i++) {
                double t = i / (double) SR, a = 0.5 + 0.5 * Math.sin(2 * Math.PI * lfo * t + k);
                double v = Math.sin(2 * Math.PI * fr * t) * a / (1 + k * 0.4);
                l[i] += (float) (v * (k % 2 == 0 ? 1 : 0.6));
                r[i] += (float) (v * (k % 2 == 0 ? 0.6 : 1));
            }
        }
        return new float[][]{l, r};
    }

    static float[][] riser4() {
        double bars = 4, sec = 60.0 / 120 * 4 * bars;
        int n = (int) (sec * SR);
        float[] l = new float[n], r = new float[n];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double u = i / (double) n, e = u * u * Math.min(1, (n - i) / (SR * 0.02));
            ph += 2 * Math.PI * (150 + 1500 * u * u) / SR;
            l[i] = (float) ((Math.sin(ph) * 0.4 + SoundLib.noise() * 0.5 * u) * e);
            r[i] = (float) ((Math.sin(ph * 1.01) * 0.4 + SoundLib.noise() * 0.5 * u) * e);
        }
        SoundLib.onePole(l, 250, true); SoundLib.onePole(r, 250, true);
        return new float[][]{l, r};
    }
}
