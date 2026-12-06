package com.tarik.pad;

import java.io.File;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tuslara parca parca verilecek sarki: dalga bicimi, tempo (BPM) ve vurus yerleri.
 * "Akilli kesim" vurus yerlerini kullanir: parcalar ritmin tam ustunden kesilir.
 */
final class Song {
    static final int SR = Audio.RATE, BUCKET = 441;          // dalga bicimi: 10 ms'lik kutular
    static final int HOP = 512;
    private static final Map<String, Song> CACHE = new ConcurrentHashMap<>();

    final Audio.Sample s;
    final float[] peaks;           // her 10 ms icin en yuksek seviye (0..1)
    final double durMs;
    double bpm, periodMs, offsetMs;
    boolean confident;
    final double firstSoundMs;

    private Song(Audio.Sample s) {
        this.s = s;
        durMs = s.frames * 1000.0 / SR;
        int nb = Math.max(1, s.frames / BUCKET);
        peaks = new float[nb];
        float max = 1e-6f;
        for (int b = 0; b < nb; b++) {
            int m = 0;
            for (int i = b * BUCKET; i < (b + 1) * BUCKET && i < s.frames; i++)
                m = Math.max(m, Math.max(Math.abs(s.d[i * 2]), Math.abs(s.d[i * 2 + 1])));
            peaks[b] = m / 32768f;
            max = Math.max(max, peaks[b]);
        }
        int first = 0;
        while (first < nb && peaks[first] < max * 0.03f) first++;
        firstSoundMs = first >= nb ? 0 : first * 10.0;
        detectTempo();
    }

    static Song load(File f) {
        if (f == null || !f.isFile()) return null;
        String k = f.getAbsolutePath() + "|" + f.lastModified();
        Song s = CACHE.get(k);
        if (s != null) return s;
        Audio.Sample smp = Audio.get().load(f);
        if (smp == null || smp.frames < SR / 10) return null;
        s = new Song(smp);
        CACHE.put(k, s);
        return s;
    }

    /** Vurus bulma: ses enerjisindeki ani artislarin tekrar araligi (otokorelasyon). */
    void detectTempo() {
        int n = s.frames / HOP;
        if (n < 200) return;
        double[] e = new double[n];
        for (int i = 0; i < n; i++) {
            double sum = 0;
            for (int j = i * HOP; j < (i + 1) * HOP; j++) sum += Math.abs(s.d[j * 2]) + Math.abs(s.d[j * 2 + 1]);
            e[i] = Math.log(1e-4 + sum / (HOP * 65536.0));
        }
        double[] flux = new double[n];
        for (int i = 1; i < n; i++) flux[i] = Math.max(0, e[i] - e[i - 1]);
        // yerel ortalamayi cikar (surekli gurultu vurus sanilmasin)
        double[] fl = new double[n];
        int w = 22;
        double acc = 0;
        for (int i = 0; i < n; i++) {
            acc += flux[i];
            if (i >= 2 * w) acc -= flux[i - 2 * w];
            int c = i - w;
            if (c >= 0) fl[c] = Math.max(0, flux[c] - acc / Math.min(i + 1, 2 * w));
        }
        double hopMs = HOP * 1000.0 / SR;
        int lagMin = (int) Math.floor(60000 / 180.0 / hopMs), lagMax = (int) Math.ceil(60000 / 70.0 / hopMs);
        double[] sc = new double[lagMax * 2 + 2];
        for (int l = lagMin; l <= Math.min(lagMax * 2, n / 2); l++) {
            double t = 0;
            for (int i = 0; i + l < n; i++) t += fl[i] * fl[i + l];
            sc[l] = t / (n - l);
        }
        int best = -1;
        double bs = 0, mean = 0;
        for (int l = lagMin; l <= lagMax; l++) {
            double bpmL = 60000 / (l * hopMs);
            double wgt = Math.exp(-0.5 * Math.pow(Math.log(bpmL / 120) / Math.log(2) / 0.9, 2));
            double v = (sc[l] + 0.5 * (2 * l < sc.length ? sc[2 * l] : 0)) * wgt;
            mean += v;
            if (v > bs) { bs = v; best = l; }
        }
        mean /= (lagMax - lagMin + 1);
        if (best < 0 || bs <= 0) return;
        double lag = best;
        if (best > lagMin && best < lagMax) {         // ara degerle inceltme
            double a = sc[best - 1], b = sc[best], c = sc[best + 1], den = a - 2 * b + c;
            if (den != 0) lag = best + 0.5 * (a - c) / den;
        }
        periodMs = lag * hopMs;
        bpm = 60000 / periodMs;
        // faz: hangi kaymada vuruslar en cok enerjiye denk geliyor
        double bestPh = 0, bestSum = -1;
        for (int off = 0; off < (int) Math.ceil(lag); off++) {
            double sum = 0;
            for (double p = off; p < n; p += lag) sum += fl[(int) Math.round(p) < n ? (int) Math.round(p) : n - 1];
            if (sum > bestSum) { bestSum = sum; bestPh = off; }
        }
        offsetMs = bestPh * hopMs;
        confident = bs > mean * 1.25;
    }

    boolean hasBeats() { return periodMs > 0; }

    /** En yakin vurus yeri. */
    double snap(double ms) {
        if (!hasBeats()) return ms;
        double k = Math.round((ms - offsetMs) / periodMs);
        return Math.max(0, Math.min(durMs, offsetMs + k * periodMs));
    }

    /** Parcayi keser (tikirti olmasin diye uclari cok kisa yumusatilir). */
    short[] cut(double startMs, double lenMs) {
        int a = (int) Math.round(startMs * SR / 1000.0), n = (int) Math.round(lenMs * SR / 1000.0);
        a = Math.max(0, Math.min(s.frames - 1, a));
        n = Math.max(1, Math.min(s.frames - a, n));
        short[] o = new short[n * 2];
        System.arraycopy(s.d, a * 2, o, 0, n * 2);
        int fi = Math.min(n / 4, SR * 2 / 1000), fo = Math.min(n / 4, SR * 6 / 1000);
        for (int i = 0; i < fi; i++) { float g = i / (float) fi; o[i * 2] *= g; o[i * 2 + 1] *= g; }
        for (int i = 0; i < fo; i++) {
            float g = i / (float) fo;
            int j = n - 1 - i;
            o[j * 2] = (short) (o[j * 2] * g); o[j * 2 + 1] = (short) (o[j * 2 + 1] * g);
        }
        return o;
    }

    Audio.Sample sample(double startMs, double lenMs) {
        return new Audio.Sample(cut(startMs, lenMs));
    }

    static String sec(double ms) { return Tr.f("%.2f sn", ms / 1000.0); }
}
