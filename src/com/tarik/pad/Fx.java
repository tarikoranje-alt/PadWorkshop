package com.tarik.pad;

/**
 * Bar ile kontrol edilen efektler. Her efektin gucu 0..1 (bar ne kadar doluysa).
 * Hepsi ana cikis uzerinde calisir; "hiz" efektleri sesleri hizlandirip yavaslatir.
 */
public final class Fx {
    public record Def(String key, String name, String desc, int color, float def) {
        @Override public String name() { return Tr.t(name); }       // ekranda secili dilde
        @Override public String desc() { return Tr.t(desc); }
    }

    public static final Def[] ALL = {
        new Def("ses", "Ses düzeyi", "Barı doldurdukça ses yükselir", 21, 1f),
        new Def("bogukluk", "Boğukluk", "Ses sanki duvarın arkasından gelir", 45, 0f),
        new Def("incelik", "İncelik", "Kalın sesler kesilir, ses incelir", 37, 0f),
        new Def("robot", "Robotlaşma", "Ses metalik robot sesine döner", 13, 0f),
        new Def("retro", "Eski oyun", "Ses bozuk 8-bit oyun sesi gibi olur", 9, 0f),
        new Def("telefon", "Telefon", "Ses eski bir telefondan geliyor gibi", 61, 0f),
        new Def("distorsiyon", "Distorsiyon", "Ses kalınlaşır ve cızırdar", 5, 0f),
        new Def("titreme", "Titreme", "Ses hızlıca açılıp kısılır", 53, 0f),
        new Def("uzay", "Uzay", "Ses dalgalanır, uçan daire gibi", 49, 0f),
        new Def("eko", "Eko", "Ses dağlarda yankılanır gibi tekrar eder", 33, 0f),
        new Def("salon", "Büyük salon", "Ses kocaman bir salonda çalınıyor gibi", 41, 0f),
        new Def("hizlan", "Hızlan / incel", "Sesler hızlanır ve incelir", 96, 0f),
        new Def("yavasla", "Yavaşla / kalınlaş", "Sesler yavaşlar ve kalınlaşır", 81, 0f),
    };

    /** Efekt degil: barin kendi dongu sesi (Pack.Bar.sound). */
    public static final Def LOOP = new Def("dongu", "Döngü sesi", "Seçtiğin döngü çalar; bar yükseldikçe sadece onun sesi artar", 37, 0f);

    public static Def def(String key) {
        if (LOOP.key.equals(key)) return LOOP;
        for (Def d : ALL) if (d.key.equals(key)) return d;
        return ALL[0];
    }

    /** -1 = boyle bir efekt yok (dongu bari gibi). */
    public static int index(String key) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].key.equals(key)) return i;
        return -1;
    }

    // ===== efekt durumu (ses is parcaciginda calisir) =====

    static final int SR = Audio.RATE;
    final float[] level = new float[ALL.length];
    final float[] smooth = new float[ALL.length];

    Fx() { reset(); }

    void reset() {
        for (int i = 0; i < ALL.length; i++) { level[i] = ALL[i].def; smooth[i] = ALL[i].def; }
    }

    /** Ses hizi carpani (hizlan / yavasla). */
    double rate() {
        double up = smooth[11], down = smooth[12];
        return Math.pow(2, up) * Math.pow(0.5, down);
    }

    // biquad durumu
    private final Biquad lp = new Biquad(), hp = new Biquad(), telLo = new Biquad(), telHi = new Biquad();
    private double ringPh, tremPh, flPh, crushHoldL, crushHoldR;
    private int crushCount;
    private final float[] echoL = new float[SR], echoR = new float[SR];
    private int echoPos;
    private final float[] flL = new float[2048], flR = new float[2048];
    private int flPos;
    private final Reverb rev = new Reverb();

    void process(float[] l, float[] r, int n) {
        for (int i = 0; i < ALL.length; i++) smooth[i] += (level[i] - smooth[i]) * 0.25f;
        float vol = smooth[0], muff = smooth[1], thin = smooth[2], robot = smooth[3], retro = smooth[4],
            tel = smooth[5], dist = smooth[6], trem = smooth[7], space = smooth[8], echo = smooth[9], hall = smooth[10];

        if (muff > 0.01f) { lp.lowpass(18000 * Math.pow(0.011, muff), 0.9); lp.run(l, r, n); }
        if (thin > 0.01f) { hp.highpass(20 * Math.pow(120, thin), 0.8); hp.run(l, r, n); }
        if (tel > 0.01f) {
            telLo.highpass(60 + 440 * tel, 1.2); telHi.lowpass(16000 - 13000 * tel, 1.4);
            telLo.run(l, r, n); telHi.run(l, r, n);
            float g = 1 + tel * 0.8f;
            for (int i = 0; i < n; i++) { l[i] *= g; r[i] *= g; }
        }
        if (robot > 0.01f) {
            double inc = 2 * Math.PI * 70 / SR;
            for (int i = 0; i < n; i++) {
                double m = Math.sin(ringPh); ringPh += inc;
                float k = (float) (1 - robot + robot * m * 1.6);
                l[i] *= k; r[i] *= k;
            }
            if (ringPh > 1e6) ringPh %= 2 * Math.PI;
        }
        if (retro > 0.01f) {
            int hold = 1 + (int) (retro * 14);
            double steps = Math.pow(2, 15 - retro * 12);
            for (int i = 0; i < n; i++) {
                if (crushCount++ % hold == 0) {
                    crushHoldL = Math.round(l[i] * steps) / steps; crushHoldR = Math.round(r[i] * steps) / steps;
                }
                l[i] = (float) (l[i] * (1 - retro) + crushHoldL * retro);
                r[i] = (float) (r[i] * (1 - retro) + crushHoldR * retro);
            }
        }
        if (dist > 0.01f) {
            double drive = 1 + dist * 25, comp = 1 / Math.tanh(drive) * (0.6 + 0.4 * (1 - dist));
            for (int i = 0; i < n; i++) {
                l[i] = (float) (Math.tanh(l[i] * drive) * comp);
                r[i] = (float) (Math.tanh(r[i] * drive) * comp);
            }
        }
        if (trem > 0.01f) {
            double inc = 2 * Math.PI * (4 + trem * 6) / SR;
            for (int i = 0; i < n; i++) {
                float k = (float) (1 - trem * (0.5 + 0.5 * Math.sin(tremPh))); tremPh += inc;
                l[i] *= k; r[i] *= k;
            }
            if (tremPh > 1e6) tremPh %= 2 * Math.PI;
        }
        if (space > 0.01f) {
            double inc = 2 * Math.PI * 0.35 / SR;
            for (int i = 0; i < n; i++) {
                double d = 40 + (0.5 + 0.5 * Math.sin(flPh)) * 400; flPh += inc;
                flL[flPos] = l[i]; flR[flPos] = r[i];
                float dl = tap(flL, flPos, d), dr = tap(flR, flPos, d * 0.9 + 20);
                flL[flPos] += dl * 0.55f * space; flR[flPos] += dr * 0.55f * space;
                l[i] = l[i] * (1 - space * 0.4f) + dl * space * 0.8f;
                r[i] = r[i] * (1 - space * 0.4f) + dr * space * 0.8f;
                flPos = (flPos + 1) & 2047;
            }
        }
        if (echo > 0.01f) {
            int d = (int) (SR * 0.32);
            float fb = 0.25f + echo * 0.45f;
            for (int i = 0; i < n; i++) {
                int rp = (echoPos - d + SR) % SR;
                float el = echoL[rp], er = echoR[rp];
                echoL[echoPos] = l[i] + er * fb;                // ping-pong
                echoR[echoPos] = r[i] + el * fb;
                l[i] += el * echo * 0.7f; r[i] += er * echo * 0.7f;
                echoPos = (echoPos + 1) % SR;
            }
        } else if (echoL[0] != 0 || echoL[SR / 2] != 0) {
            java.util.Arrays.fill(echoL, 0); java.util.Arrays.fill(echoR, 0);
        }
        if (hall > 0.01f) rev.run(l, r, n, hall);

        float g = vol * vol;
        for (int i = 0; i < n; i++) { l[i] *= g; r[i] *= g; }
    }

    static float tap(float[] buf, int pos, double d) {
        double p = pos - d;
        while (p < 0) p += buf.length;
        int a = (int) p;
        float f = (float) (p - a);
        return buf[a % buf.length] * (1 - f) + buf[(a + 1) % buf.length] * f;
    }

    /** Ikinci derece suzgec (RBJ). */
    static final class Biquad {
        double b0, b1, b2, a1, a2, x1l, x2l, y1l, y2l, x1r, x2r, y1r, y2r;

        void lowpass(double f, double q) { set(f, q, true); }

        void highpass(double f, double q) { set(f, q, false); }

        void set(double f, double q, boolean low) {
            f = Math.max(20, Math.min(SR * 0.45, f));
            double w = 2 * Math.PI * f / SR, cs = Math.cos(w), al = Math.sin(w) / (2 * q), a0 = 1 + al;
            if (low) { b0 = (1 - cs) / 2 / a0; b1 = (1 - cs) / a0; }
            else { b0 = (1 + cs) / 2 / a0; b1 = -(1 + cs) / a0; }
            b2 = b0; a1 = -2 * cs / a0; a2 = (1 - al) / a0;
        }

        void run(float[] l, float[] r, int n) {
            for (int i = 0; i < n; i++) {
                double x = l[i], y = b0 * x + b1 * x1l + b2 * x2l - a1 * y1l - a2 * y2l;
                x2l = x1l; x1l = x; y2l = y1l; y1l = y; l[i] = (float) y;
                x = r[i]; y = b0 * x + b1 * x1r + b2 * x2r - a1 * y1r - a2 * y2r;
                x2r = x1r; x1r = x; y2r = y1r; y1r = y; r[i] = (float) y;
            }
        }
    }

    /** Kucuk Schroeder yankilanmasi. */
    static final class Reverb {
        final int[] combLen = {1557, 1617, 1491, 1422}, apLen = {556, 441};
        final float[][] cl = new float[4][], cr = new float[4][], al = new float[2][], ar = new float[2][];
        final int[] cp = new int[4], ap = new int[2];
        final float[] lpl = new float[4], lpr = new float[4];

        Reverb() {
            for (int i = 0; i < 4; i++) { cl[i] = new float[combLen[i]]; cr[i] = new float[combLen[i] + 23]; }
            for (int i = 0; i < 2; i++) { al[i] = new float[apLen[i]]; ar[i] = new float[apLen[i] + 13]; }
        }

        void run(float[] l, float[] r, int n, float wet) {
            float fb = 0.80f + wet * 0.12f, damp = 0.3f;
            for (int i = 0; i < n; i++) {
                float in = (l[i] + r[i]) * 0.12f, ol = 0, or = 0;
                for (int k = 0; k < 4; k++) {
                    float[] bl = cl[k], br = cr[k];
                    int pl = cp[k] % bl.length, pr = cp[k] % br.length;
                    float yl = bl[pl], yr = br[pr];
                    lpl[k] = yl * (1 - damp) + lpl[k] * damp; lpr[k] = yr * (1 - damp) + lpr[k] * damp;
                    bl[pl] = in + lpl[k] * fb; br[pr] = in + lpr[k] * fb;
                    ol += yl; or += yr;
                    cp[k]++;
                }
                for (int k = 0; k < 2; k++) {
                    float[] bl = al[k], br = ar[k];
                    int pl = ap[k] % bl.length, pr = ap[k] % br.length;
                    float bl0 = bl[pl], br0 = br[pr];
                    bl[pl] = ol + bl0 * 0.5f; br[pr] = or + br0 * 0.5f;
                    ol = bl0 - ol * 0.5f; or = br0 - or * 0.5f;
                    ap[k]++;
                }
                l[i] = l[i] * (1 - wet * 0.35f) + ol * wet;
                r[i] = r[i] * (1 - wet * 0.35f) + or * wet;
            }
            for (int k = 0; k < 4; k++) if (cp[k] > 1 << 28) cp[k] = 0;
            for (int k = 0; k < 2; k++) if (ap[k] > 1 << 28) ap[k] = 0;
        }
    }
}
