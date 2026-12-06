package com.tarik.pad;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Hazir sesler: hicbir dosyan yokken de muzik yapabilmek icin, ilk acilista kodla uretilip diske yazilir.
 * Kategori klasorleri: dataDir/hazir-sesler/<kategori>/<ad>.wav
 */
public final class SoundLib {
    static final int SR = Audio.RATE;
    static final int VERSION = 3;

    public static final String[] CATS = {"Davul", "Ritim döngüleri", "Perküsyon döngüleri", "Bas döngüleri", "Melodi döngüleri",
        "Akor döngüleri", "Efekt döngüleri", "Bas", "Piyano", "Pluck", "Synth", "Efekt"};

    public static File dir() { return new File(App.dataDir(), "hazir-sesler"); }

    public static Map<String, List<File>> list() {
        Map<String, List<File>> m = new LinkedHashMap<>();
        for (String c : CATS) {
            File[] l = new File(dir(), c).listFiles((d, n) -> n.endsWith(".wav"));
            List<File> fs = new ArrayList<>(l == null ? List.of() : Arrays.asList(l));
            fs.sort(Comparator.comparing(File::getName));
            m.put(c, fs);
        }
        return m;
    }

    public static String display(File f) { return Tr.sound(f.getName()); }

    /** Eksikse uretir. */
    public static synchronized void ensure() {
        File stamp = new File(dir(), "surum-" + VERSION);
        if (stamp.exists()) return;
        try {
            Pack.deleteTree(dir());
            generate();
            stamp.createNewFile();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    static Random rnd = new Random(7);

    static void generate() throws IOException {
        // ---- davul ----
        put("Davul", "01_Kick", kick(150, 45, 0.45, false));
        put("Davul", "02_Kick_808", kick(120, 48, 1.1, true));
        put("Davul", "03_Snare", snare());
        put("Davul", "04_El_cirpma", clap());
        put("Davul", "05_Hi-hat_kapali", hat(0.05));
        put("Davul", "06_Hi-hat_acik", hat(0.38));
        put("Davul", "07_Tom_yuksek", tom(210));
        put("Davul", "08_Tom_alcak", tom(120));
        put("Davul", "09_Zil", crash());
        put("Davul", "10_Rim", rim());
        put("Davul", "11_Shaker", shaker());
        put("Davul", "12_Cowbell", cowbell());

        // ---- ritim dongusu ----
        put("Ritim döngüleri", "01_Ritim_90_BPM", beat(90, new int[][]{
            {0, 0}, {0, 10}, {2, 4}, {2, 12}, {4, 2}, {4, 6}, {4, 10}, {4, 14}, {3, 0}, {3, 8}}));
        put("Ritim döngüleri", "02_Ritim_120_BPM", beat(120, new int[][]{
            {0, 0}, {0, 4}, {0, 8}, {0, 12}, {1, 4}, {1, 12}, {3, 2}, {3, 6}, {3, 10}, {3, 14}, {4, 15}}));
        put("Ritim döngüleri", "03_Ritim_140_trap", beat(140, new int[][]{
            {5, 0}, {5, 7}, {2, 8}, {3, 0}, {3, 2}, {3, 4}, {3, 5}, {3, 6}, {3, 8}, {3, 10}, {3, 12}, {3, 13}, {3, 14}, {3, 15}}));
        put("Ritim döngüleri", "04_Sadece_hi-hat_120", beat(120, new int[][]{
            {3, 0}, {3, 2}, {3, 4}, {3, 6}, {3, 8}, {3, 10}, {3, 12}, {4, 14}}));

        String[] names = {"La", "Do", "Re", "Mi", "Sol", "La2", "Do2", "Re2"};
        double[] f3 = {220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33};
        for (int i = 0; i < 8; i++) {
            String n = String.format("%02d_%s", i + 1, names[i]);
            put("Bas", n, bass(f3[i] / 4));
            put("Piyano", n, epiano(f3[i]));
            put("Pluck", n, pluck(f3[i] * 2));
            put("Synth", n, lead(f3[i]));
        }

        // ---- akor dongusu (4 sn, dikissiz) ----
        put("Akor döngüleri", "01_Lam", pad(new double[]{220, 261.63, 329.63}));
        put("Akor döngüleri", "02_Fa", pad(new double[]{174.61, 220, 261.63}));
        put("Akor döngüleri", "03_Do", pad(new double[]{196, 261.63, 329.63}));
        put("Akor döngüleri", "04_Sol", pad(new double[]{196, 246.94, 293.66}));
        put("Akor döngüleri", "05_Rem", pad(new double[]{220, 293.66, 349.23}));
        put("Akor döngüleri", "06_Mim", pad(new double[]{246.94, 329.63, 392}));

        Loops.generate();

        // ---- efekt ----
        put("Efekt", "01_Yukselis", riser(false));
        put("Efekt", "02_Dusus", riser(true));
        put("Efekt", "03_Lazer", laser());
        put("Efekt", "04_Blip", blip());
        put("Efekt", "05_Patlama", impact());
        put("Efekt", "06_Uzay", ufo());
        put("Efekt", "07_Plak_cizirtisi", vinyl());
    }

    static void put(String cat, String name, float[][] lr) throws IOException {
        File d = new File(dir(), cat);
        d.mkdirs();
        float peak = 1e-6f;
        for (float[] ch : lr) for (float v : ch) peak = Math.max(peak, Math.abs(v));
        float g = 0.89f / peak;
        int n = lr[0].length;
        short[] s = new short[n * 2];
        for (int i = 0; i < n; i++) {
            s[i * 2] = Audio.clip(lr[0][i] * g);
            s[i * 2 + 1] = Audio.clip(lr[1][i] * g);
        }
        Audio.writeWav(new File(d, name + ".wav"), s);
    }

    static float[][] mono(float[] m) { return new float[][]{m, m}; }

    static float[] buf(double sec) { return new float[(int) (sec * SR)]; }

    static double noise() { return rnd.nextDouble() * 2 - 1; }

    /** Basit tek kutuplu suzgec; hp=true ise yuksek geciren. */
    static void onePole(float[] x, double fc, boolean hp) {
        double a = Math.exp(-2 * Math.PI * fc / SR), y = 0;
        for (int i = 0; i < x.length; i++) {
            y = (1 - a) * x[i] + a * y;
            x[i] = hp ? (float) (x[i] - y) : (float) y;
        }
    }

    // ===== davul =====

    static float[][] kick(double f0, double f1, double dec, boolean sat) {
        float[] o = buf(dec * 1.6);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            double f = f1 + (f0 - f1) * Math.exp(-t / 0.045);
            ph += 2 * Math.PI * f / SR;
            double v = Math.sin(ph) * Math.exp(-t / dec * 2.2);
            if (t < 0.004) v += noise() * 0.4 * (1 - t / 0.004);
            if (sat) v = Math.tanh(v * 2.2);
            o[i] = (float) v;
        }
        return mono(o);
    }

    static float[][] snare() {
        float[] tone = buf(0.35), nz = buf(0.35);
        double ph = 0;
        for (int i = 0; i < tone.length; i++) {
            double t = i / (double) SR;
            ph += 2 * Math.PI * (185 + 60 * Math.exp(-t / 0.02)) / SR;
            tone[i] = (float) (Math.sin(ph) * Math.exp(-t / 0.06) * 0.7);
            nz[i] = (float) (noise() * Math.exp(-t / 0.09));
        }
        onePole(nz, 1500, true);
        for (int i = 0; i < tone.length; i++) tone[i] += nz[i];
        return mono(tone);
    }

    static float[][] clap() {
        float[] o = buf(0.4);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR, e = 0;
            for (double s : new double[]{0, 0.011, 0.022}) if (t >= s) e = Math.max(e, Math.exp(-(t - s) / 0.007));
            if (t >= 0.031) e = Math.max(e, Math.exp(-(t - 0.031) / 0.12));
            o[i] = (float) (noise() * e);
        }
        onePole(o, 900, true);
        onePole(o, 5000, false);
        return mono(o);
    }

    static float[][] hat(double dec) {
        float[] o = buf(dec * 3 + 0.05);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            double m = Math.signum(Math.sin(2 * Math.PI * 3200 * t)) * 0.3 + Math.signum(Math.sin(2 * Math.PI * 5770 * t)) * 0.3;
            o[i] = (float) ((noise() + m) * Math.exp(-t / dec));
        }
        onePole(o, 7000, true);
        return mono(o);
    }

    static float[][] tom(double f) {
        float[] o = buf(0.6);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += 2 * Math.PI * (f + f * 0.6 * Math.exp(-t / 0.05)) / SR;
            o[i] = (float) ((Math.sin(ph) + noise() * 0.05) * Math.exp(-t / 0.16));
        }
        return mono(o);
    }

    static float[][] crash() {
        float[] l = buf(2.2), r = buf(2.2);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, e = Math.exp(-t / 0.55);
            l[i] = (float) (noise() * e);
            r[i] = (float) (noise() * e);
        }
        onePole(l, 4500, true); onePole(r, 4500, true);
        return new float[][]{l, r};
    }

    static float[][] rim() {
        float[] o = buf(0.12);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) ((Math.sin(2 * Math.PI * 1700 * t) + Math.sin(2 * Math.PI * 520 * t) * 0.6) * Math.exp(-t / 0.012));
        }
        return mono(o);
    }

    static float[][] shaker() {
        float[] o = buf(0.2);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR, e = t < 0.025 ? t / 0.025 : Math.exp(-(t - 0.025) / 0.035);
            o[i] = (float) (noise() * e);
        }
        onePole(o, 6000, true);
        return mono(o);
    }

    static float[][] cowbell() {
        float[] o = buf(0.5);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            double v = Math.signum(Math.sin(2 * Math.PI * 540 * t)) + Math.signum(Math.sin(2 * Math.PI * 800 * t));
            o[i] = (float) (v * Math.exp(-t / 0.09));
        }
        onePole(o, 3500, false);
        onePole(o, 400, true);
        return mono(o);
    }

    /** Desen: {ses, 16'lik adim}; 0 kick 1 snare 2 clap 3 hat 4 acik hat 5 808. 2 olcu. */
    static float[][] beat(int bpm, int[][] pat) {
        float[][][] kit = {kick(150, 45, 0.45, false), snare(), clap(), hat(0.05), hat(0.3), kick(120, 48, 1.1, true)};
        double step = 60.0 / bpm / 4;
        int len = (int) Math.round(step * 32 * SR);
        float[] l = new float[len], r = new float[len];
        for (int bar = 0; bar < 2; bar++)
            for (int[] p : pat) {
                float[][] s = kit[p[0]];
                float g = p[0] == 3 ? 0.35f : p[0] == 4 ? 0.4f : p[0] == 2 ? 0.6f : 0.8f;
                int at = (int) Math.round((bar * 16 + p[1]) * step * SR);
                for (int i = 0; i < s[0].length; i++) {
                    int j = (at + i) % len;
                    l[j] += s[0][i] * g; r[j] += s[1][i] * g;
                }
            }
        for (int i = 0; i < len; i++) { l[i] = (float) Math.tanh(l[i] * 1.2); r[i] = (float) Math.tanh(r[i] * 1.2); }
        return new float[][]{l, r};
    }

    // ===== notalar =====

    static float[][] bass(double f) {
        float[] o = buf(1.2);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += 2 * Math.PI * f * (1 + 1.0 * Math.exp(-t / 0.012)) / SR;
            double e = Math.min(1, t / 0.003) * Math.exp(-t / 0.55);
            o[i] = (float) Math.tanh(Math.sin(ph) * 2.5 * e);
        }
        return mono(o);
    }

    static float[][] epiano(double f) {
        float[] l = buf(1.8), r = buf(1.8);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            double idx = 2.2 * Math.exp(-t / 0.25);
            double e = Math.min(1, t / 0.002) * Math.exp(-t / 0.6);
            double v = Math.sin(2 * Math.PI * f * t + idx * Math.sin(2 * Math.PI * f * t))
                + 0.25 * Math.sin(2 * Math.PI * f * 4 * t) * Math.exp(-t / 0.05);
            double w = 1 + 0.15 * Math.sin(2 * Math.PI * 4.5 * t);
            l[i] = (float) (v * e * w);
            r[i] = (float) (v * e * (2 - w));
        }
        return new float[][]{l, r};
    }

    static float[][] pluck(double f) {
        int n = (int) (SR * 1.3), p = (int) Math.round(SR / f);
        float[] o = new float[n];
        double[] ring = new double[p];
        for (int i = 0; i < p; i++) ring[i] = noise();
        double last = 0;
        for (int i = 0; i < n; i++) {
            int k = i % p;
            double v = ring[k];
            double nv = 0.5 * (v + ring[(k + 1) % p]) * 0.996;
            ring[k] = nv;
            last = v;
            o[i] = (float) last;
        }
        return mono(o);
    }

    static float[][] lead(double f) {
        float[] l = buf(0.9), r = buf(0.9);
        double[] det = {-0.006, 0, 0.007};
        double[] ph = new double[3];
        double lpL = 0, lpR = 0;
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            double vl = 0, vr = 0;
            for (int k = 0; k < 3; k++) {
                ph[k] += f * (1 + det[k]) / SR;
                ph[k] -= Math.floor(ph[k]);
                double s = ph[k] * 2 - 1;
                vl += s * (k == 2 ? 0.5 : 1); vr += s * (k == 0 ? 0.5 : 1);
            }
            double env = Math.min(1, t / 0.008) * (t < 0.65 ? (0.6 + 0.4 * Math.exp(-t / 0.15)) : 0.6 * Math.max(0, 1 - (t - 0.65) / 0.25));
            double fc = 900 + 4000 * Math.exp(-t / 0.18);
            double a = Math.exp(-2 * Math.PI * fc / SR);
            lpL = (1 - a) * vl + a * lpL; lpR = (1 - a) * vr + a * lpR;
            l[i] = (float) (lpL * env); r[i] = (float) (lpR * env);
        }
        return new float[][]{l, r};
    }

    static float[][] pad(double[] notes) {
        double loop = 4.0, xf = 0.5;
        int n = (int) ((loop + xf) * SR);
        float[] l = new float[n], r = new float[n];
        for (double f : notes)
            for (int k = 0; k < 4; k++) {
                double d = (k - 1.5) * 0.004, ph = rnd.nextDouble();
                for (int i = 0; i < n; i++) {
                    ph += f * (1 + d) / SR;
                    ph -= Math.floor(ph);
                    float s = (float) ((ph * 2 - 1) * 0.25);
                    if (k % 2 == 0) l[i] += s; else r[i] += s;
                }
            }
        onePole(l, 1400, false); onePole(r, 1400, false);
        onePole(l, 1400, false); onePole(r, 1400, false);
        int L = (int) (loop * SR), X = (int) (xf * SR);
        float[] ol = new float[L], or = new float[L];
        for (int i = 0; i < L; i++) {
            ol[i] = l[i]; or[i] = r[i];
            if (i < X) {           // basa, kuyrugun devamini karistir: dikissiz dongu
                double t = i / (double) X;
                ol[i] = (float) (l[i] * t + l[L + i] * (1 - t));
                or[i] = (float) (r[i] * t + r[L + i] * (1 - t));
            }
        }
        return new float[][]{ol, or};
    }

    // ===== efekt =====

    static float[][] riser(boolean down) {
        float[] l = buf(2.0), r = buf(2.0);
        double ph = 0;
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, u = down ? 1 - t / 2.0 : t / 2.0;
            ph += 2 * Math.PI * (200 + 1800 * u * u) / SR;
            double e = down ? Math.exp(-t / 0.7) : u * u;
            double v = Math.sin(ph) * 0.4 + noise() * 0.5 * u;
            l[i] = (float) (v * e);
            r[i] = (float) ((Math.sin(ph * 1.01) * 0.4 + noise() * 0.5 * u) * e);
        }
        onePole(l, 300, true); onePole(r, 300, true);
        return new float[][]{l, r};
    }

    static float[][] laser() {
        float[] o = buf(0.35);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += (2400 * Math.exp(-t / 0.06) + 120) / SR;
            o[i] = (float) ((ph % 1 < 0.5 ? 1 : -1) * Math.exp(-t / 0.12));
        }
        onePole(o, 5000, false);
        return mono(o);
    }

    static float[][] blip() {
        float[] o = buf(0.18);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR, f = t < 0.06 ? 880 : 1320;
            o[i] = (float) (Math.signum(Math.sin(2 * Math.PI * f * t)) * Math.exp(-t / 0.07) * 0.6);
        }
        return mono(o);
    }

    static float[][] impact() {
        float[] l = buf(2.5), r = buf(2.5);
        double ph = 0;
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            ph += 2 * Math.PI * (35 + 80 * Math.exp(-t / 0.08)) / SR;
            double boom = Math.tanh(Math.sin(ph) * 3) * Math.exp(-t / 0.7);
            l[i] = (float) (boom + noise() * 0.5 * Math.exp(-t / 0.25));
            r[i] = (float) (boom + noise() * 0.5 * Math.exp(-t / 0.25));
        }
        return new float[][]{l, r};
    }

    static float[][] ufo() {
        float[] l = buf(2.0), r = buf(2.0);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            double f = 600 + 300 * Math.sin(2 * Math.PI * 6 * t);
            double e = Math.min(1, t / 0.1) * Math.min(1, (2.0 - t) / 0.3);
            l[i] = (float) (Math.sin(2 * Math.PI * f * t + 3 * Math.sin(2 * Math.PI * 3 * t)) * e);
            r[i] = (float) (Math.sin(2 * Math.PI * f * 1.003 * t + 3 * Math.sin(2 * Math.PI * 3 * t)) * e);
        }
        return new float[][]{l, r};
    }

    static float[][] vinyl() {
        float[] l = buf(4.0), r = buf(4.0);
        for (int i = 0; i < l.length; i++) {
            double c = rnd.nextDouble() < 0.0006 ? noise() * 3 : 0;
            l[i] = (float) (noise() * 0.05 + c);
            r[i] = (float) (noise() * 0.05 + (rnd.nextDouble() < 0.0006 ? noise() * 3 : 0));
        }
        onePole(l, 4000, false); onePole(r, 4000, false);
        return new float[][]{l, r};
    }
}
