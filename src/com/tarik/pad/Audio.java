package com.tarik.pad;

import javax.sound.sampled.*;
import java.io.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Ses motoru: dosya cozme, cok sesli mikser, efektler ve cikis kaydi. */
public final class Audio {
    public static final int RATE = 44100;
    static final int BLOCK = 256;

    /** Cozulmus ses (stereo, 44.1 kHz, 16 bit). */
    public static final class Sample {
        public final short[] d;
        public final int frames;

        Sample(short[] d) { this.d = d; this.frames = d.length / 2; }

        public double seconds() { return frames / (double) RATE; }
    }

    static final class Voice {
        final Sample s;
        final Object tag;
        double pos;
        int loops;            // kalan tekrar; <=0 sonsuz
        float fade = 1, fadeStep = 0;
        int age;              // ilk 1 ms yumusak baslangic (tikirti olmasin)
        volatile float gain = 1;
        float gainNow = 1;    // gain'e yumusakca yaklasir (cizirti olmasin)
        boolean done;

        Voice(Sample s, int loops, Object tag) { this.s = s; this.loops = loops; this.tag = tag; }
    }

    private static Audio inst;

    public static synchronized Audio get() {
        if (inst == null) inst = new Audio();
        return inst;
    }

    final Fx fx = new Fx();
    private final List<Voice> voices = new ArrayList<>();
    private final Map<String, Sample> cache = new ConcurrentHashMap<>();
    private SourceDataLine line;
    /** -Dpad.silent=1: hoparlore sessizlik gider (testler kullaniciyi rahatsiz etmesin). */
    static final boolean SILENT = System.getProperty("pad.silent") != null;
    private Thread thread;
    private volatile boolean running;
    private ByteArrayOutputStream rec;
    public volatile String lineError;
    public volatile float meter;

    private Audio() { }

    // ================= cikis =================

    public synchronized void start() {
        if (running) return;
        running = true;
        try {
            AudioFormat fmt = new AudioFormat(RATE, 16, 2, true, false);
            line = AudioSystem.getSourceDataLine(fmt);
            line.open(fmt, BLOCK * 4 * 6);
            line.start();
        } catch (Exception | LinkageError e) {
            line = null;
            lineError = Tr.f("Ses çıkışı açılamadı: %s", e.getMessage());
        }
        thread = new Thread(this::loop, "ses");
        thread.setDaemon(true);
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public void shutdown() {
        running = false;
        if (line != null) { line.stop(); line.close(); }
    }

    private void loop() {
        float[] l = new float[BLOCK], r = new float[BLOCK];
        byte[] out = new byte[BLOCK * 4];
        long t0 = System.nanoTime(), done = 0;
        while (running) {
            mix(l, r, BLOCK, out);
            if (line != null) {
                if (SILENT) java.util.Arrays.fill(out, (byte) 0);        // testlerde: hesaplanir ama duyulmaz
                line.write(out, 0, out.length);
            }
            else {
                done += BLOCK;
                long ahead = done * 1_000_000_000L / RATE - (System.nanoTime() - t0);
                if (ahead > 2_000_000) try { Thread.sleep(ahead / 1_000_000); } catch (InterruptedException e) { return; }
            }
        }
    }

    /** Bir blok uretir (testlerde de dogrudan cagrilir). */
    void mix(float[] l, float[] r, int n, byte[] out) {
        java.util.Arrays.fill(l, 0, n, 0f);
        java.util.Arrays.fill(r, 0, n, 0f);
        double rate = fx.rate();
        synchronized (voices) {
            Iterator<Voice> it = voices.iterator();
            while (it.hasNext()) {
                Voice v = it.next();
                short[] d = v.s.d;
                int frames = v.s.frames;
                for (int i = 0; i < n; i++) {
                    int p = (int) v.pos;
                    if (p >= frames - 1) {
                        if (v.loops == 1) { v.done = true; break; }
                        if (v.loops > 1) v.loops--;
                        v.pos -= Math.max(1, frames - 1);
                        p = (int) v.pos;
                        if (p < 0) { v.pos = 0; p = 0; }
                    }
                    float f = (float) (v.pos - p);
                    int a = p * 2, b = a + 2 < d.length ? a + 2 : a;
                    float sl = d[a] * (1 - f) + d[b] * f, sr = d[a + 1] * (1 - f) + d[b + 1] * f;
                    float g = v.fade;
                    if (v.age < 48) g *= v.age++ / 48f;
                    if (v.gainNow != v.gain) {
                        v.gainNow += (v.gain - v.gainNow) * 0.002f;
                        if (Math.abs(v.gain - v.gainNow) < 1e-4f) v.gainNow = v.gain;
                    }
                    g *= v.gainNow;
                    l[i] += sl * g * (1f / 32768f);
                    r[i] += sr * g * (1f / 32768f);
                    if (v.fadeStep > 0) { v.fade -= v.fadeStep; if (v.fade <= 0) { v.done = true; break; } }
                    v.pos += rate;
                }
                if (v.done) it.remove();
            }
        }
        fx.process(l, r, n);
        float peak = 0;
        for (int i = 0; i < n; i++) {
            float a = soft(l[i]), b = soft(r[i]);
            peak = Math.max(peak, Math.max(Math.abs(a), Math.abs(b)));
            int sa = (int) (a * 32767), sb = (int) (b * 32767);
            out[i * 4] = (byte) sa; out[i * 4 + 1] = (byte) (sa >> 8);
            out[i * 4 + 2] = (byte) sb; out[i * 4 + 3] = (byte) (sb >> 8);
        }
        meter = Math.max(peak, meter * 0.9f);
        ByteArrayOutputStream rc = rec;
        if (rc != null) synchronized (rc) { rc.write(out, 0, n * 4); }
    }

    /** Yumusak sinirlayici: 0.8'e kadar dokunmaz, sonra yumusakca 1'e yaklastirir. */
    static float soft(float x) {
        float a = Math.abs(x);
        if (a <= 0.8f) return x;
        float y = 0.8f + 0.2f * (float) Math.tanh((a - 0.8f) / 0.2f);
        return x < 0 ? -y : y;
    }

    // ================= calma =================

    /** Calar. Ayni etiketle calan ses varsa kisa bir solmayla durdurulur. */
    public void play(Sample s, int loops, Object tag) { play(s, loops, tag, 1f); }

    public void play(Sample s, int loops, Object tag, float gain) {
        if (s == null || s.frames < 2) return;
        Voice v = new Voice(s, loops, tag);
        v.gain = v.gainNow = gain;
        synchronized (voices) {
            if (tag != null) for (Voice o : voices) if (tag.equals(o.tag) && o.fadeStep == 0) o.fadeStep = 1f / 220;
            voices.add(v);
            if (voices.size() > 96) voices.get(0).fadeStep = 1f / 64;
        }
    }

    public void stop(Object tag) {
        synchronized (voices) { for (Voice o : voices) if (tag.equals(o.tag) && o.fadeStep == 0) o.fadeStep = 1f / 400; }
    }

    public void stopAll() {
        synchronized (voices) { for (Voice o : voices) if (o.fadeStep == 0) o.fadeStep = 1f / 300; }
    }

    /** Bu etiketle calan (solmayan) ses var mi? */
    public boolean playing(Object tag) {
        synchronized (voices) { for (Voice o : voices) if (tag.equals(o.tag) && o.fadeStep == 0 && !o.done) return true; }
        return false;
    }

    public int voiceCount() { synchronized (voices) { return voices.size(); } }

    /** Bu etiketle calan seslerin yuksekligi (0..1). */
    public void setGain(Object tag, float g) {
        synchronized (voices) { for (Voice o : voices) if (tag.equals(o.tag)) o.gain = g; }
    }

    public void setLevel(String fxKey, float v) {
        int i = Fx.index(fxKey);
        if (i >= 0) fx.level[i] = Math.max(0, Math.min(1, v));
    }

    public float level(String fxKey) { int i = Fx.index(fxKey); return i < 0 ? 0 : fx.level[i]; }

    public void resetFx() { fx.reset(); }

    // ================= kayit =================

    public void startRecording() { rec = new ByteArrayOutputStream(RATE * 4 * 30); }

    public boolean recording() { return rec != null; }

    /** Kaydi bitirip WAV olarak yazar. */
    public void stopRecording(File wav) throws IOException {
        ByteArrayOutputStream rc = rec;
        rec = null;
        if (rc == null || wav == null) return;
        byte[] b;
        synchronized (rc) { b = rc.toByteArray(); }
        writeWav(wav, b);
    }

    public static void writeWav(File f, byte[] pcm) throws IOException {
        AudioFormat fmt = new AudioFormat(RATE, 16, 2, true, false);
        try (AudioInputStream ais = new AudioInputStream(new ByteArrayInputStream(pcm), fmt, pcm.length / 4)) {
            AudioSystem.write(ais, AudioFileFormat.Type.WAVE, f);
        }
    }

    public static void writeWav(File f, short[] stereo) throws IOException {
        byte[] b = new byte[stereo.length * 2];
        for (int i = 0; i < stereo.length; i++) { b[i * 2] = (byte) stereo[i]; b[i * 2 + 1] = (byte) (stereo[i] >> 8); }
        writeWav(f, b);
    }

    // ================= cozme =================

    public Sample load(File f) {
        String k = f.getAbsolutePath() + "|" + f.lastModified();
        Sample s = cache.get(k);
        if (s != null) return s;
        try { s = decode(f); } catch (Exception | LinkageError e) { return null; }
        cache.put(k, s);
        return s;
    }

    public void clearCache() { cache.clear(); }

    public static Sample decode(File f) throws IOException, UnsupportedAudioFileException {
        try (AudioInputStream src = AudioSystem.getAudioInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            AudioFormat in = src.getFormat();
            AudioInputStream pcm = src;
            AudioFormat.Encoding enc = in.getEncoding();
            boolean plain = enc.equals(AudioFormat.Encoding.PCM_SIGNED) || enc.equals(AudioFormat.Encoding.PCM_UNSIGNED)
                || enc.equals(AudioFormat.Encoding.PCM_FLOAT);
            if (!plain) {
                float sr = in.getSampleRate() > 0 ? in.getSampleRate() : RATE;
                int ch = in.getChannels() > 0 ? in.getChannels() : 2;
                AudioFormat to = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sr, 16, ch, ch * 2, sr, false);
                pcm = AudioSystem.getAudioInputStream(to, src);
            }
            AudioFormat fm = pcm.getFormat();
            byte[] all = pcm.readAllBytes();
            int ch = Math.max(1, fm.getChannels()), bits = fm.getSampleSizeInBits(), bps = Math.max(1, bits / 8);
            int frames = all.length / (bps * ch);
            boolean be = fm.isBigEndian(), fl = fm.getEncoding().equals(AudioFormat.Encoding.PCM_FLOAT),
                uns = fm.getEncoding().equals(AudioFormat.Encoding.PCM_UNSIGNED);
            float[] L = new float[frames], R = new float[frames];
            for (int i = 0; i < frames; i++) {
                for (int c = 0; c < Math.min(2, ch); c++) {
                    float v = sample(all, (i * ch + c) * bps, bps, be, fl, uns);
                    if (c == 0) L[i] = v; else R[i] = v;
                }
                if (ch == 1) R[i] = L[i];
            }
            double ratio = fm.getSampleRate() / RATE;
            int outFrames = (int) Math.max(1, Math.floor(frames / ratio));
            short[] d = new short[outFrames * 2];
            for (int i = 0; i < outFrames; i++) {
                double p = i * ratio;
                int a = (int) p, b = Math.min(frames - 1, a + 1);
                float t = (float) (p - a);
                if (a >= frames) a = frames - 1;
                d[i * 2] = clip((L[a] * (1 - t) + L[b] * t));
                d[i * 2 + 1] = clip((R[a] * (1 - t) + R[b] * t));
            }
            return new Sample(d);
        }
    }

    static float sample(byte[] b, int o, int bps, boolean be, boolean fl, boolean uns) {
        if (o + bps > b.length) return 0;
        if (bps == 1) return uns ? ((b[o] & 255) - 128) / 128f : b[o] / 128f;
        long v = 0;
        for (int k = 0; k < bps; k++) {
            int by = b[o + (be ? k : bps - 1 - k)] & 255;
            v = (v << 8) | by;
        }
        if (fl) {
            if (bps == 4) return Float.intBitsToFloat((int) v);
            if (bps == 8) return (float) Double.longBitsToDouble(v);
        }
        int shift = 64 - bps * 8;
        v = (v << shift) >> shift;
        if (uns) v -= 1L << (bps * 8 - 1);
        return (float) (v / (double) (1L << (bps * 8 - 1)));
    }

    static short clip(float v) {
        int x = Math.round(v * 32767);
        return (short) Math.max(-32768, Math.min(32767, x));
    }
}
