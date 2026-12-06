package com.tarik.pad;

import java.util.ArrayList;
import java.util.List;

/** Isik (LED) animasyonu: UniPack keyLED komutlari + kare kare (frame) duzenleme donusumu. */
public final class Led {
    public static final int ON = 0, OFF = 1, DELAY = 2;
    /** Karede "sondur" isareti: o tustaki isigi (baska animasyonunki olsa bile) kapatir. */
    public static final int OFF_MARK = -1;

    public record Cmd(int type, int id, int color, int ms) {}

    /** Bir tusa bagli animasyon. */
    public static final class Anim {
        public int loop = 1;               // 1 = bir kez, 0 = basili tuttukca tekrar
        public boolean withSound;          // ayni tusun sesi caldikca tekrar et (ses bitince dur)
        public List<Cmd> cmds = new ArrayList<>();

        public Anim copy() { Anim a = new Anim(); a.loop = loop; a.withSound = withSound; a.cmds = new ArrayList<>(cmds); return a; }

        public int durationMs() {
            int t = 0;
            for (Cmd c : cmds) if (c.type == DELAY) t += c.ms;
            return t;
        }
    }

    /** Duzenleyicideki bir kare: tum tuslarin rengi + bekleme. */
    public static final class Frame {
        public final int[] c = new int[Model.COUNT];
        public int ms = 100;

        public Frame copy() { Frame f = new Frame(); System.arraycopy(c, 0, f.c, 0, c.length); f.ms = ms; return f; }

        public boolean empty() { for (int v : c) if (v > 0) return false; return true; }
    }

    // ---------- metin <-> komut ----------

    public static List<Cmd> parse(List<String> lines) {
        List<Cmd> out = new ArrayList<>();
        for (String raw : lines) {
            String s = raw.trim();
            if (s.isEmpty() || s.startsWith("//") || s.startsWith("#")) continue;
            String[] t = s.split("\\s+");
            try {
                String op = t[0].toLowerCase();
                switch (op) {
                    case "d", "delay" -> out.add(new Cmd(DELAY, -1, 0, Math.max(0, (int) Double.parseDouble(t[1]))));
                    case "o", "on" -> {
                        int[] pos = new int[1];
                        int id = target(t, pos);
                        if (id < 0) continue;
                        int c = color(t, pos[0]);
                        out.add(new Cmd(ON, id, c, 0));
                    }
                    case "f", "off" -> {
                        int[] pos = new int[1];
                        int id = target(t, pos);
                        if (id >= 0) out.add(new Cmd(OFF, id, 0, 0));
                    }
                    default -> { }
                }
            } catch (RuntimeException ignored) { }
        }
        return out;
    }

    /** "x y", "mc n", "* n", "l" -> tus kimligi; pos[0] = sonraki parca. */
    static int target(String[] t, int[] pos) {
        String a = t[1].toLowerCase();
        if (a.equals("l") || a.equals("logo")) { pos[0] = 2; return Model.LOGO; }
        if (a.equals("mc") || a.equals("*")) {
            int m = Integer.parseInt(t[2]);
            pos[0] = 3;
            return m >= 1 && m <= 32 ? Model.fromMc(m) : -1;
        }
        int x = Integer.parseInt(t[1]), y = Integer.parseInt(t[2]);
        pos[0] = 3;
        if (x == 0 && y >= 1 && y <= 8) return Model.fromMc(y);          // bazi paketler ust sirayi 0. satir yazar
        if (y == 9 && x >= 1 && x <= 8) return Model.fromMc(8 + x);      // ve sag sutunu 9. sutun
        if (x < 1 || x > 8 || y < 1 || y > 8) return -1;
        return Model.grid(x - 1, y - 1);
    }

    static int color(String[] t, int i) {
        if (i >= t.length) return 3;
        String a = t[i];
        if (a.equalsIgnoreCase("a") || a.equalsIgnoreCase("auto")) {
            return i + 1 < t.length ? clampVel(Integer.parseInt(t[i + 1])) : 3;
        }
        if (a.length() == 6 && a.matches("[0-9a-fA-F]{6}")) {
            if (i + 1 < t.length) return clampVel(Integer.parseInt(t[i + 1]));
            int rgb = Integer.parseInt(a, 16);
            return rgb == 0 ? 0 : Palette.fromRgb(rgb);
        }
        return clampVel(Integer.parseInt(a));
    }

    static int clampVel(int v) { return Math.max(0, Math.min(127, v)); }

    public static List<String> write(List<Cmd> cmds) {
        List<String> out = new ArrayList<>();
        for (Cmd c : cmds) {
            switch (c.type) {
                case DELAY -> out.add("d " + c.ms);
                case OFF -> out.add("f " + where(c.id));
                case ON -> {
                    if (c.color == 0) out.add("f " + where(c.id));
                    else if (Palette.isRgb(c.color)) out.add("o " + where(c.id) + " " + String.format("%06X", c.color & 0xFFFFFF));
                    else out.add("o " + where(c.id) + " a " + c.color);
                }
            }
        }
        return out;
    }

    static String where(int id) {
        if (id == Model.LOGO) return "l";
        if (Model.isSide(id)) return "mc " + Model.mc(id);
        return (id / 8 + 1) + " " + (id % 8 + 1);
    }

    // ---------- komut <-> kare ----------

    /** Komutlari karelere cevirir. clearEnd[0] = sonda her sey sonuyor mu. */
    public static List<Frame> toFrames(List<Cmd> cmds, boolean[] clearEnd) {
        List<Frame> frames = new ArrayList<>();
        Frame cur = new Frame();
        boolean pending = false;
        for (Cmd c : cmds) {
            switch (c.type) {
                case ON -> { cur.c[c.id] = c.color; pending = true; }
                case OFF -> { cur.c[c.id] = cur.c[c.id] > 0 ? 0 : OFF_MARK; pending = true; }
                case DELAY -> {
                    if (!frames.isEmpty() && !pending && c.ms > 0 && frames.get(frames.size() - 1).ms >= 0
                        && same(frames.get(frames.size() - 1), cur)) {
                        frames.get(frames.size() - 1).ms += c.ms;      // art arda bekleme -> birlestir
                    } else {
                        Frame f = cur.copy();
                        f.ms = c.ms;
                        frames.add(f);
                    }
                    pending = false;
                }
            }
        }
        boolean clear = true;
        if (pending) {
            if (cur.empty()) clear = true;
            else { Frame f = cur.copy(); f.ms = 100; frames.add(f); clear = false; }
        } else if (!frames.isEmpty() && !frames.get(frames.size() - 1).empty()) {
            clear = false;
        }
        if (frames.isEmpty()) frames.add(new Frame());
        if (clearEnd != null) clearEnd[0] = clear;
        return frames;
    }

    static boolean same(Frame a, Frame b) {
        for (int i = 0; i < a.c.length; i++) if (a.c[i] != b.c[i]) return false;
        return true;
    }

    /** Kareleri komutlara cevirir (sadece degisen tuslar yazilir). */
    public static List<Cmd> fromFrames(List<Frame> frames, boolean clearEnd) {
        List<Cmd> out = new ArrayList<>();
        int[] state = new int[Model.COUNT];
        for (Frame f : frames) {
            for (int i = 0; i < Model.COUNT; i++) {
                int v = f.c[i];
                if (v != state[i]) {
                    if (v == OFF_MARK) out.add(new Cmd(OFF, i, 0, 0));
                    else if (v == 0) { if (state[i] > 0) out.add(new Cmd(OFF, i, 0, 0)); }
                    else out.add(new Cmd(ON, i, v, 0));
                    state[i] = v;
                }
            }
            out.add(new Cmd(DELAY, -1, 0, Math.max(1, f.ms)));
        }
        if (clearEnd) for (int i = 0; i < Model.COUNT; i++) if (state[i] > 0) out.add(new Cmd(OFF, i, 0, 0));
        return out;
    }
}
