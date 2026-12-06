package com.tarik.pad;

import javax.sound.midi.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Gercek Launchpad ile konusma: bulma, programmer mod, tus okuma, LED yakma. */
public final class Midi {
    public interface Listener { void midiPress(int id, int vel); void midiRelease(int id); }

    private volatile Model model;
    private final Listener listener;
    private MidiDevice inDev, outDev;
    private Receiver out;
    private volatile boolean connected;
    private volatile String deviceName = "";
    private final int[] sent = new int[Model.COUNT];
    private Thread watcher;
    public volatile Runnable onChange;
    public volatile String forcedIn, forcedOut;        // ayarlardan elle secilen aygit adlari

    public Midi(Model m, Listener l) { this.model = m; this.listener = l; Arrays.fill(sent, -1); }

    public boolean connected() { return connected; }

    public String deviceName() { return deviceName; }

    public synchronized void setModel(Model m) {
        if (m == model) return;
        disconnect(true);
        model = m;
    }

    public void start() {
        if (System.getProperty("pad.test") != null) return;     // testler gercek Launchpad'e dokunmasin
        watcher = new Thread(() -> {
            while (true) {
                try {
                    if (!connected) tryConnect();
                    else if (!stillThere()) disconnect(false);
                    Thread.sleep(2000);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable t) {
                    try { Thread.sleep(2000); } catch (InterruptedException e) { return; }
                }
            }
        }, "midi-izleyici");
        watcher.setDaemon(true);
        watcher.start();
    }

    // ================= aygit bulma =================

    static boolean mac() { return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac"); }

    public static MidiDevice.Info[] infos() {
        if (mac()) {
            try {
                if (uk.co.xfactorylibrarians.coremidi4j.CoreMidiDeviceProvider.isLibraryLoaded())
                    return uk.co.xfactorylibrarians.coremidi4j.CoreMidiDeviceProvider.getMidiDeviceInfo();
            } catch (Throwable ignored) { }
        }
        return MidiSystem.getMidiDeviceInfo();
    }

    public static String label(MidiDevice.Info i) {
        String n = i.getName(), d = i.getDescription();
        if (d != null && !d.isBlank() && !d.equals(n) && !d.toLowerCase(Locale.ROOT).startsWith("no details")) return n + " — " + d;
        return n;
    }

    /** Tum giris (tus) ve cikis (LED) aygitlarinin adlari. */
    public static List<String> names(boolean input) {
        List<String> l = new ArrayList<>();
        for (MidiDevice.Info i : infos()) {
            try {
                MidiDevice d = MidiSystem.getMidiDevice(i);
                if (d instanceof Sequencer || d instanceof Synthesizer) continue;
                if (input ? d.getMaxTransmitters() != 0 : d.getMaxReceivers() != 0) l.add(label(i));
            } catch (Exception ignored) { }
        }
        return l;
    }

    int score(MidiDevice.Info i, boolean input) {
        String forced = input ? forcedIn : forcedOut;
        String all = (i.getName() + " " + i.getDescription() + " " + i.getVendor()).toLowerCase(Locale.ROOT);
        if (forced != null && !forced.isEmpty()) return label(i).equals(forced) ? 1000 : -1;
        int s = -1;
        for (String m : model.match) if (all.contains(m.toLowerCase(Locale.ROOT))) s = Math.max(s, 40);
        if (s < 0 && all.contains("launchpad")) s = 10;                // baska bir Launchpad: yine de dene
        if (s < 0) return -1;
        if (all.contains("daw")) s -= 30;
        if (all.contains("din")) s -= 20;
        if (all.contains(" midi") && !all.contains("usb midi")) s += 5;
        for (String m : model.match) if (all.contains((m + " midi").toLowerCase(Locale.ROOT))) s += 20;
        // Linux'ta port adlari gorunmeyebilir: X ve Mini MK3'te notalar 2. portta, Pro MK3'te 1. portta
        if (!model.key.equals("pro3") && !model.mk2 && all.matches(".*hw:\\d+,\\d+,1\\].*")) s += 8;
        if (model.key.equals("pro3") && all.matches(".*hw:\\d+,\\d+,0\\].*")) s += 8;
        return s;
    }

    synchronized void tryConnect() {
        if (connected || System.getProperty("pad.test") != null) return;
        MidiDevice.Info bestIn = null, bestOut = null;
        int si = -1, so = -1;
        for (MidiDevice.Info i : infos()) {
            MidiDevice d;
            try { d = MidiSystem.getMidiDevice(i); } catch (Exception e) { continue; }
            if (d instanceof Sequencer || d instanceof Synthesizer) continue;
            if (d.getMaxTransmitters() != 0) { int s = score(i, true); if (s > si) { si = s; bestIn = i; } }
            if (d.getMaxReceivers() != 0) { int s = score(i, false); if (s > so) { so = s; bestOut = i; } }
        }
        if (bestIn == null && bestOut == null) return;
        try {
            if (bestOut != null) {
                outDev = MidiSystem.getMidiDevice(bestOut);
                outDev.open();
                out = outDev.getReceiver();
            }
            if (bestIn != null) {
                inDev = MidiSystem.getMidiDevice(bestIn);
                inDev.open();
                inDev.getTransmitter().setReceiver(new In());
            }
            deviceName = (bestOut != null ? bestOut : bestIn).getName();
            connected = true;
            Arrays.fill(sent, -1);
            if (out != null) {
                for (byte[] m : model.enterMessages()) sysex(m);
                Thread.sleep(60);
            }
        } catch (Exception e) {
            disconnect(false);
            return;
        }
        fire();
    }

    boolean stillThere() {
        String want = deviceName;
        for (MidiDevice.Info i : infos()) if (i.getName().equals(want)) return true;
        return false;
    }

    public synchronized void disconnect(boolean polite) {
        if (polite && connected && out != null) {
            try {
                for (int id : model.buttons()) send(id, 0);
                for (byte[] m : model.exitMessages()) sysex(m);
                Thread.sleep(40);
            } catch (Exception ignored) { }
        }
        try { if (inDev != null) inDev.close(); } catch (Exception ignored) { }
        try { if (outDev != null) outDev.close(); } catch (Exception ignored) { }
        inDev = null; outDev = null; out = null;
        boolean was = connected;
        connected = false;
        deviceName = "";
        if (was) fire();
    }

    /** Elle yeniden baglan (ayar degisince). */
    public void reconnect() {
        new Thread(() -> { disconnect(true); tryConnect(); fire(); }, "midi-baglan").start();
    }

    void fire() { Runnable r = onChange; if (r != null) r.run(); }

    // ================= LED =================

    /** Ekranla ayni renkleri cihaza yollar (sadece degisenleri). */
    public synchronized void flush(int[] colors) {
        if (!connected || out == null) return;
        Model m = model;
        for (int id = 0; id < Model.COUNT; id++) {
            if (!m.has(id)) continue;
            int c = colors[id];
            if (c != sent[id]) {
                try { send(id, c); sent[id] = c; }
                catch (Exception e) { disconnect(false); return; }
            }
        }
    }

    void send(int id, int c) throws InvalidMidiDataException {
        Model m = model;
        if (Palette.isRgb(c)) { sysex(m.rgbMessage(id, c & 0xFFFFFF)); return; }
        int v = Math.max(0, Math.min(127, c));
        int num = m.ledIndex(id);
        ShortMessage sm = new ShortMessage(m.isCc(id) ? ShortMessage.CONTROL_CHANGE : ShortMessage.NOTE_ON, 0, num, v);
        out.send(sm, -1);
    }

    void sysex(byte[] b) throws InvalidMidiDataException {
        if (out == null) return;
        out.send(new SysexMessage(b, b.length), -1);
    }

    final class In implements Receiver {
        @Override public void send(MidiMessage msg, long ts) {
            if (!(msg instanceof ShortMessage sm)) return;
            int cmd = sm.getCommand(), a = sm.getData1(), b = sm.getData2();
            Model m = model;
            switch (cmd) {
                case ShortMessage.NOTE_ON -> {
                    int id = m.idFrom(false, a);
                    if (id < 0) return;
                    if (b > 0) listener.midiPress(id, b); else listener.midiRelease(id);
                }
                case ShortMessage.NOTE_OFF -> { int id = m.idFrom(false, a); if (id >= 0) listener.midiRelease(id); }
                case ShortMessage.CONTROL_CHANGE -> {
                    int id = m.idFrom(true, a);
                    if (id < 0) return;
                    if (b > 0) listener.midiPress(id, b); else listener.midiRelease(id);
                }
                default -> { }
            }
        }

        @Override public void close() { }
    }
}
