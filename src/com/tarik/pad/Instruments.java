package com.tarik.pad;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.function.Supplier;

/**
 * Hazir enstrumanlar: Launchpad'e bir parca olarak yerlestirilir (piyano 8x2, davul seti 3x3 ...).
 * Sesler kodla uretilir; tus dizilimi enstrumana benzer (piyano: beyaz/siyah tus, gitar: teller, kalimba: ortadan disa).
 */
final class Instruments {
    private Instruments() { }

    static final int SR = Audio.RATE;

    enum Kind { MELODIC, CHORDS, DRUMS }

    interface Synth { float[][] note(double f); }

    record Part(String key, String name, int cls, int rgb, Supplier<float[][]> gen) {
        @Override public String name() { return Tr.t(name); }
    }

    record Def(String id, String name, String group, Kind kind, int w, int h, int layout, int rgb, boolean sustain,
               int baseMidi, int[] tuning, Synth synth, List<Part> parts) {
        boolean drums() { return kind == Kind.DRUMS; }
        @Override public String name() { return Tr.t(name); }
    }

    /** Bir tusun icerigi. */
    record Cell(int id, String sound, String label, int color, boolean sustain, Supplier<float[][]> gen) {}

    // ================= dizilim, ton, gam =================

    static final int L_PIANO = 0, L_SCALE = 1, L_STRINGS = 2, L_LINEAR = 3, L_CHROMATIC = 4, L_KALIMBA = 5, L_CHORDS = 6;
    static final String[] LAYOUTS = {"Piyano gibi (beyaz + siyah tuşlar)", "Gam ızgarası (her satır 3 nota yukarı)",
        "Gitar gibi (her satır bir tel, her sütun bir perde)", "Sıralı (soldan sağa, alttan üste)",
        "Kromatik ızgara (her satır 5 yarım ses yukarı)", "Kalimba gibi (pes ses ortada, dışa doğru incelir)", "Akorlar"};
    static final int[] MELODIC_LAYOUTS = {L_PIANO, L_SCALE, L_STRINGS, L_LINEAR, L_CHROMATIC, L_KALIMBA};

    static final String[] NOTES = {"Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si"};
    static final String[] SCALE_NAMES = {"Majör", "Minör", "Pentatonik (majör)", "Pentatonik (minör)", "Blues", "Hicaz",
        "Dorian", "Kromatik (hepsi)"};
    static final int[][] SCALES = {{0, 2, 4, 5, 7, 9, 11}, {0, 2, 3, 5, 7, 8, 10}, {0, 2, 4, 7, 9}, {0, 3, 5, 7, 10},
        {0, 3, 5, 6, 7, 10}, {0, 1, 4, 5, 7, 8, 10}, {0, 2, 3, 5, 7, 9, 10}, {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11}};
    static final String[] LIGHTS = {"Işık yok", "Basılı tuttukça tuş beyaz yansın", "Halka dalgası yayılsın", "Artı dalgası yayılsın"};

    static String noteName(int midi) { return Tr.t(NOTES[Math.floorMod(midi, 12)]) + (Math.floorDiv(midi, 12) - 1); }

    static int scaleNote(int base, int[] sc, int deg) { return base + sc[Math.floorMod(deg, sc.length)] + 12 * Math.floorDiv(deg, sc.length); }

    // ================= katalog =================

    static final List<Def> ALL = new ArrayList<>();
    static final String[] GROUPS = {"Tuşlu", "Zilli ve tahta (notalı)", "Telli", "Üflemeli ve yaylı", "Synth", "Akorlar", "Davul ve perküsyon"};

    static void m(String id, String name, String g, int w, int h, int layout, int rgb, boolean sus, int base, int[] tun, Synth s) {
        ALL.add(new Def(id, name, g, Kind.MELODIC, w, h, layout, rgb, sus, base, tun, s, null));
    }

    static void kit(String id, String name, int w, int h, int rgb, Part... parts) {
        ALL.add(new Def(id, name, GROUPS[6], Kind.DRUMS, w, h, -1, rgb, false, 0, null, null, List.of(parts)));
    }

    static Part p(String key, String name, int cls, int rgb, Supplier<float[][]> g) { return new Part(key, name, cls, rgb, g); }

    static {
        String g = GROUPS[0];
        m("piyano", "Piyano", g, 8, 2, L_PIANO, 0xFFB547, false, 60, null, Instruments::piano);
        m("epiyano", "Elektrik piyano", g, 8, 2, L_PIANO, 0xFF7A3D, false, 60, null, SoundLib::epiano);
        m("org", "Org", g, 8, 2, L_PIANO, 0xE0402A, true, 60, null, Instruments::organ);
        m("akordeon", "Akordeon", g, 8, 2, L_PIANO, 0x3DC46E, true, 60, null, Instruments::accordion);
        m("klavsen", "Klavsen", g, 8, 2, L_PIANO, 0xC9A227, false, 60, null, Instruments::harpsichord);
        g = GROUPS[1];
        m("muzikkutusu", "Müzik kutusu", g, 8, 1, L_LINEAR, 0xFF9AD5, false, 72, null, Instruments::musicBox);
        m("glock", "Glockenspiel (zil)", g, 8, 2, L_PIANO, 0xBFE7FF, false, 72, null, Instruments::glock);
        m("vibrafon", "Vibrafon", g, 8, 2, L_PIANO, 0x6FA8FF, false, 60, null, Instruments::vibraphone);
        m("marimba", "Marimba", g, 8, 2, L_PIANO, 0xC0732F, false, 60, null, Instruments::marimba);
        m("ksilofon", "Ksilofon", g, 8, 2, L_PIANO, 0xF0C24B, false, 72, null, Instruments::xylophone);
        m("kalimba", "Kalimba", g, 7, 1, L_KALIMBA, 0xE89B5A, false, 60, null, Instruments::kalimba);
        m("celikdavul", "Çelik davul (steel drum)", g, 8, 2, L_SCALE, 0x3FE0D0, false, 60, null, Instruments::steelDrum);
        g = GROUPS[2];
        m("akgitar", "Akustik gitar", g, 5, 6, L_STRINGS, 0xD9A35F, false, 0, new int[]{40, 45, 50, 55, 59, 64}, Instruments::acGuitar);
        m("elgitar", "Elektro gitar", g, 5, 6, L_STRINGS, 0xFF3B3B, false, 0, new int[]{40, 45, 50, 55, 59, 64}, Instruments::elGuitar);
        m("basgitar", "Bas gitar", g, 6, 4, L_STRINGS, 0x7A5CFF, false, 0, new int[]{28, 33, 38, 43}, Instruments::bassGuitar);
        m("baglama", "Bağlama (saz)", g, 8, 3, L_STRINGS, 0xFFC04D, false, 0, new int[]{57, 62, 67}, Instruments::saz);
        m("ud", "Ud", g, 8, 4, L_STRINGS, 0xB8742F, false, 0, new int[]{45, 50, 55, 60}, Instruments::oud);
        m("kanun", "Kanun", g, 8, 2, L_SCALE, 0xE8D27A, false, 60, null, Instruments::kanun);
        m("arp", "Arp", g, 8, 2, L_LINEAR, 0xF6E6A8, false, 48, null, Instruments::harp);
        g = GROUPS[3];
        m("yaylilar", "Yaylılar (keman grubu)", g, 8, 2, L_SCALE, 0xD64B4B, true, 60, null, Instruments::strings);
        m("flut", "Flüt", g, 8, 2, L_SCALE, 0x9FE8FF, true, 72, null, Instruments::flute);
        m("ney", "Ney", g, 8, 2, L_SCALE, 0xC9B38A, true, 60, null, Instruments::ney);
        m("trompet", "Trompet / bakır", g, 8, 2, L_SCALE, 0xFFC83D, true, 60, null, Instruments::brass);
        m("koro", "Koro (aaa)", g, 8, 2, L_SCALE, 0xB79CFF, true, 60, null, Instruments::choir);
        g = GROUPS[4];
        m("lead", "Synth lead", g, 8, 2, L_SCALE, 0x00FFB0, false, 60, null, SoundLib::lead);
        m("synthpad", "Synth pad", g, 8, 2, L_SCALE, 0x8A5CFF, true, 60, null, f -> SoundLib.pad(new double[]{f, f * 2.003}));
        m("synthbas", "Synth bas", g, 8, 2, L_SCALE, 0x1EA0FF, false, 36, null, SoundLib::bass);
        m("bas808", "808 bas", g, 8, 2, L_SCALE, 0xFF2E7E, false, 36, null, Instruments::bass808);
        m("chip", "8-bit (oyun sesi)", g, 8, 2, L_SCALE, 0x5CFF3B, false, 72, null, Instruments::chip);
        g = GROUPS[5];
        ALL.add(new Def("akorpiyano", "Akor tuşları (piyano)", g, Kind.CHORDS, 7, 2, L_CHORDS, 0xFFB547, false, 48, null, Instruments::piano, null));
        ALL.add(new Def("akorpad", "Akor tuşları (pad, uzun)", g, Kind.CHORDS, 7, 2, L_CHORDS, 0x8A5CFF, true, 48, null, null, null));
        ALL.add(new Def("akorgitar", "Akor tuşları (gitar tıngırtı)", g, Kind.CHORDS, 7, 2, L_CHORDS, 0xD9A35F, false, 48, null, Instruments::acGuitar, null));

        int KICK = 0xFF3030, SN = 0xFFD21F, HAT = 0x25D9FF, OH = 0x1E7FD6, TOM = 0xFF8A1F, CYM = 0x7A5CFF, CLAP = 0xFF4FA3, MISC = 0x3DDB6E, WOOD = 0xC07A3A;
        kit("davulseti", "Davul seti (akustik)", 3, 3, 0xFF3030,
            p("kick", "Bas davul", 0, KICK, () -> SoundLib.kick(150, 45, 0.45, false)),
            p("snare", "Trampet", 0, SN, SoundLib::snare),
            p("hat", "Hi-hat", 1, HAT, () -> SoundLib.hat(0.05)),
            p("crash", "Crash zil", 2, CYM, SoundLib::crash),
            p("tom1", "Tom (ince)", 1, TOM, () -> SoundLib.tom(210)),
            p("tom2", "Tom (orta)", 1, TOM, () -> SoundLib.tom(160)),
            p("floor", "Yer tomu", 0, 0xD9641A, () -> SoundLib.tom(95)),
            p("ride", "Ride zil", 2, 0x9C7BFF, Instruments::ride),
            p("ohat", "Açık hat", 1, OH, () -> SoundLib.hat(0.38)),
            p("rim", "Kenar (rim)", 0, 0xD0D0D0, SoundLib::rim),
            p("splash", "Splash zil", 2, 0xB49CFF, Instruments::splash),
            p("cow", "Cowbell", 1, MISC, SoundLib::cowbell),
            p("clap", "El çırpma", 0, CLAP, SoundLib::clap),
            p("tamb", "Tef", 2, 0xFFE066, Instruments::tambourine),
            p("shaker", "Shaker", 1, 0x7CE38B, SoundLib::shaker),
            p("china", "China zil", 2, 0x5A3CFF, Instruments::china));
        kit("elektronik", "Elektronik / 808 seti", 4, 4, 0xFF2E7E,
            p("k808", "808 kick", 0, 0xFF2E7E, () -> SoundLib.kick(120, 48, 1.1, true)),
            p("kick", "Kick", 0, KICK, () -> SoundLib.kick(150, 45, 0.45, false)),
            p("snare", "Snare", 0, SN, SoundLib::snare),
            p("clap", "Clap", 0, CLAP, SoundLib::clap),
            p("hat", "Hi-hat", 1, HAT, () -> SoundLib.hat(0.05)),
            p("ohat", "Açık hat", 1, OH, () -> SoundLib.hat(0.3)),
            p("rim", "Rim", 1, 0xD0D0D0, SoundLib::rim),
            p("cow", "Cowbell", 2, MISC, SoundLib::cowbell),
            p("t808lo", "808 tom pes", 1, TOM, () -> tom808(110)),
            p("t808hi", "808 tom ince", 1, 0xFFB01F, () -> tom808(190)),
            p("shaker", "Shaker", 2, 0x7CE38B, SoundLib::shaker),
            p("crash", "Crash", 2, CYM, SoundLib::crash),
            p("snap", "Parmak şıklatma", 2, 0xFF8FD0, Instruments::snap),
            p("blip", "Blip", 3, 0x00FFB0, SoundLib::blip),
            p("laser", "Lazer", 3, 0x00C2FF, SoundLib::laser),
            p("hit", "Patlama", 3, 0xFF5A1F, SoundLib::impact));
        kit("darbuka", "Darbuka ve def", 3, 2, 0xFFA23D,
            p("dum", "Düm", 0, 0xFF5A1F, Instruments::dum),
            p("tek", "Tek", 0, 0xFFD21F, Instruments::tek),
            p("ka", "Ka", 0, 0xFFE98A, Instruments::ka),
            p("slap", "Şaplak", 1, 0xFF8A1F, Instruments::slap),
            p("tr", "Tirrr (çeviri)", 1, 0xFFC04D, Instruments::roll),
            p("def", "Def", 1, 0xE0B060, Instruments::frameDrum),
            p("zil", "Parmak zili", 2, 0xBFE7FF, Instruments::fingerCymbal),
            p("tef", "Tef zilleri", 2, 0xFFE066, Instruments::tambourine),
            p("el", "El çırpma", 2, CLAP, SoundLib::clap));
        kit("latin", "Latin perküsyon", 3, 3, 0x3DDB6E,
            p("congalo", "Konga pes", 0, 0xD9641A, () -> hand(220, 0.25)),
            p("congahi", "Konga ince", 0, TOM, () -> hand(330, 0.18)),
            p("guiro", "Güiro", 0, WOOD, Instruments::guiro),
            p("bongolo", "Bongo pes", 1, 0xFFB01F, () -> hand(360, 0.12)),
            p("bongohi", "Bongo ince", 1, 0xFFD21F, () -> hand(480, 0.1)),
            p("claves", "Klaves", 1, 0xE0A060, Instruments::claves),
            p("cow", "Cowbell", 2, MISC, SoundLib::cowbell),
            p("shaker", "Marakas", 2, 0x7CE38B, SoundLib::shaker),
            p("tamb", "Tef", 2, 0xFFE066, Instruments::tambourine),
            p("wood", "Tahta blok", 1, WOOD, Instruments::woodblock));
        kit("orkestra", "Orkestra vurmalıları", 3, 2, 0xB79CFF,
            p("timplo", "Timpani pes", 0, 0xC0732F, () -> timpani(87)),
            p("timphi", "Timpani ince", 0, 0xE0A060, () -> timpani(131)),
            p("bd", "Büyük davul", 0, KICK, () -> SoundLib.kick(80, 38, 1.3, false)),
            p("gong", "Gong", 2, 0xFFC83D, Instruments::gong),
            p("crash", "Zil (çarpma)", 2, CYM, SoundLib::crash),
            p("tri", "Üçgen (triangle)", 2, 0xBFE7FF, Instruments::triangle),
            p("wood", "Tahta blok", 1, WOOD, Instruments::woodblock),
            p("snare", "Trampet", 1, SN, SoundLib::snare));
        kit("vucut", "El ve ayak sesleri", 2, 2, 0xFF4FA3,
            p("stomp", "Ayak vuruşu", 0, KICK, Instruments::stomp),
            p("thump", "Dize vurma", 0, TOM, Instruments::thump),
            p("clap", "El çırpma", 1, CLAP, SoundLib::clap),
            p("snap", "Parmak şıklatma", 1, 0xFF8FD0, Instruments::snap));
        kit("efekt", "Efekt pedi", 4, 2, 0x00C2FF,
            p("rise", "Yükseliş", 0, 0x00FFB0, () -> SoundLib.riser(false)),
            p("fall", "Düşüş", 0, 0x00C2FF, () -> SoundLib.riser(true)),
            p("laser", "Lazer", 0, 0x5CFF3B, SoundLib::laser),
            p("blip", "Blip", 0, 0xFFD21F, SoundLib::blip),
            p("hit", "Patlama", 0, 0xFF5A1F, SoundLib::impact),
            p("ufo", "Uzay", 0, 0x8A5CFF, SoundLib::ufo),
            p("vinyl", "Plak cızırtısı", 0, 0xC0A080, SoundLib::vinyl),
            p("gong", "Gong", 0, 0xFFC83D, Instruments::gong));
    }

    static Def def(String id) {
        for (Def d : ALL) if (d.id.equals(id)) return d;
        return null;
    }

    /** Yeni bir yerlestirme: enstrumanin varsayilan ayarlari, (x, y) sol ust kose. */
    static Pack.Inst create(Def d, int chain, int x, int y) {
        Pack.Inst i = new Pack.Inst();
        i.type = d.id;
        i.chain = chain;
        i.w = d.w; i.h = d.h;
        i.layout = d.drums() ? 0 : d.layout;
        i.light = d.drums() ? 2 : 1;
        i.x = Math.max(0, Math.min(8 - i.w, x));
        i.y = Math.max(0, Math.min(8 - i.h, y));
        return i;
    }

    // ================= hucreler =================

    static List<Cell> cells(Pack.Inst in) {
        Def d = def(in.type);
        List<Cell> out = new ArrayList<>();
        if (d == null) return out;
        if (d.drums()) {
            List<Part> ps = new ArrayList<>(d.parts.subList(0, Math.min(d.parts.size(), in.w * in.h)));
            ps.sort(Comparator.comparingInt(Part::cls));
            for (int k = 0; k < ps.size(); k++) {
                Part pt = ps.get(k);
                int c = k % in.w, r = k / in.w;
                out.add(new Cell(cellId(in, c, r), "enst_" + d.id + "_" + pt.key + ".wav", pt.name(), Palette.fromRgb(pt.rgb), false, pt.gen));
            }
            return out;
        }
        if (d.kind == Kind.CHORDS) {
            int[] sc = SCALES[in.scale].length == 7 ? SCALES[in.scale] : SCALES[0];
            int base = d.baseMidi + in.octave * 12 + in.root;
            int[] degRgb = {0xFF3B3B, 0xFF8A1F, 0xFFD21F, 0x3DDB6E, 0x25D9FF, 0x5B6CFF, 0xB05CFF, 0xFF4FA3};
            for (int r = 0; r < in.h; r++)
                for (int c = 0; c < in.w; c++) {
                    int b = base + 12 * r;
                    int[] ms = {scaleNote(b, sc, c), scaleNote(b, sc, c + 2), scaleNote(b, sc, c + 4)};
                    int third = ms[1] - ms[0], fifth = ms[2] - ms[0];
                    String q = fifth == 6 ? "°" : third == 3 ? "m" : fifth == 8 ? "+" : "";
                    String name = Tr.t(NOTES[Math.floorMod(ms[0], 12)]) + q;
                    int rgb = degRgb[c % 7];
                    if (r > 0) rgb = scale(rgb, 0.55);
                    out.add(new Cell(cellId(in, c, r), "enst_" + d.id + "_" + ms[0] + "_" + ms[1] + "_" + ms[2] + ".wav",
                        name, Palette.fromRgb(rgb), d.sustain, () -> chord(d, ms)));
                }
            return out;
        }
        for (int r = 0; r < in.h; r++)
            for (int c = 0; c < in.w; c++) {
                int[] black = {0};
                int midi = noteAt(d, in, c, r, black);
                if (midi < 0) continue;
                midi = Math.max(21, Math.min(108, midi));
                int rel = Math.floorMod(midi - in.root, 12);
                boolean root = rel == 0, inScale = Arrays.stream(SCALES[in.scale]).anyMatch(v -> v == rel);
                int rgb;
                if (in.layout == L_PIANO) rgb = root ? d.rgb : black[0] == 1 ? scale(d.rgb, 0.22) : 0x8C8C92;
                else rgb = root ? d.rgb : inScale ? scale(d.rgb, 0.3) : 0x161618;
                double f = 440 * Math.pow(2, (midi - 69) / 12.0);
                out.add(new Cell(cellId(in, c, r), "enst_" + d.id + "_" + midi + ".wav", noteName(midi),
                    Palette.fromRgb(rgb), d.sustain, () -> d.synth.note(f)));
            }
        return out;
    }

    /** c: soldan sutun, r: alttan satir (bolgenin icinde). */
    static int cellId(Pack.Inst in, int c, int r) { return (in.y + in.h - 1 - r) * 8 + in.x + c; }

    static int noteAt(Def d, Pack.Inst in, int c, int r, int[] black) {
        int[] sc = SCALES[in.scale];
        int base = baseOf(d) + in.octave * 12 + in.root;
        switch (in.layout) {
            case L_PIANO -> {
                int[] nat = {0, 2, 4, 5, 7, 9, 11};
                int sp = Arrays.stream(nat).anyMatch(v -> v == in.root) ? in.root : in.root - 1;
                int startIdx = 0;
                for (int k = 0; k < 7; k++) if (nat[k] == Math.floorMod(sp, 12)) startIdx = k;
                int pair = r / 2;
                int wi = startIdx + c;
                int white = baseOf(d) + in.octave * 12 + nat[wi % 7] + 12 * (wi / 7) + 12 * pair;
                if (r % 2 == 0) return white;
                int pc = Math.floorMod(white, 12);
                black[0] = 1;
                return pc == 4 || pc == 11 ? -1 : white + 1;
            }
            case L_SCALE -> { return scaleNote(base, sc, c + r * 3); }
            case L_LINEAR -> { return scaleNote(base, sc, r * in.w + c); }
            case L_STRINGS -> {
                int[] t = d.tuning != null ? d.tuning : new int[]{base, base + 5, base + 10, base + 15, base + 19, base + 24};
                int s = r < t.length ? t[r] : t[t.length - 1] + 5 * (r - t.length + 1);
                return s + (d.tuning != null ? in.octave * 12 : 0) + c;
            }
            case L_CHROMATIC -> { return base + r * 5 + c; }
            case L_KALIMBA -> {
                int center = (in.w - 1) / 2, order = 0;
                for (int k = 0; k < in.w; k++) {
                    int col = k == 0 ? center : (k % 2 == 1 ? center + (k + 1) / 2 : center - k / 2);
                    if (col == c) { order = k; break; }
                }
                return scaleNote(base, sc, order + r * in.w);
            }
            default -> { return scaleNote(base, sc, c + r * 3); }
        }
    }

    /** Enstrumanin "Do" baslangici (telli enstrumanlarda en kalin telin ustundeki Do). */
    static int baseOf(Def d) { return d.baseMidi != 0 ? d.baseMidi : 12 * Math.floorDiv(d.tuning[0], 12) + 12; }

    static int scale(int rgb, double k) {
        int r = (int) (((rgb >> 16) & 255) * k), g = (int) (((rgb >> 8) & 255) * k), b = (int) ((rgb & 255) * k);
        return Math.max(r, 8) << 16 | Math.max(g, 8) << 8 | Math.max(b, 8);
    }

    // ================= yerlestirme =================

    /** Enstrumanin koydugu seyleri kaldirir (yalnizca kendi seslerini tasiyan tuslar). */
    static void remove(Pack p, Pack.Inst in) {
        for (int id = 0; id < 64; id++) {
            if (!in.contains(id)) continue;
            List<Pack.Sound> ss = p.soundsOf(in.chain, id);
            boolean mine = !ss.isEmpty() && ss.stream().allMatch(s -> s.file().startsWith("enst_"));
            if (mine) {
                p.sounds.remove(Pack.key(in.chain, id));
                p.leds.remove(Pack.key(in.chain, id));
            }
            p.padColor[in.chain][id] = 0;
        }
        p.insts.remove(in);
    }

    /** Kac tus dolu (ses/isik var), kac tus bar. */
    static int[] conflicts(Pack p, Pack.Inst in, Pack.Inst ignore) {
        int full = 0, bars = 0;
        for (Cell c : cells(in)) {
            if (p.barAt(c.id) != null) { bars++; continue; }
            if (ignore != null && ignore.chain == in.chain && ignore.contains(c.id)) continue;
            if (!p.soundsOf(in.chain, c.id).isEmpty() || !p.ledsOf(in.chain, c.id).isEmpty()) full++;
        }
        return new int[]{full, bars};
    }

    /** Sesleri uretir (eksikse) ve tuslara yerlestirir. Arka planda cagrilabilir; projeyi degistirmez. */
    static void render(Pack p, List<Cell> cells, java.util.function.IntConsumer progress) throws IOException {
        File sd = p.soundsDir();
        sd.mkdirs();
        int n = 0;
        for (Cell c : cells) {
            File f = new File(sd, c.sound);
            if (!f.isFile()) Audio.writeWav(f, pcm(c.gen.get(), 0.72));
            if (progress != null) progress.accept(++n * 100 / Math.max(1, cells.size()));
        }
    }

    /** Projeye isler (arayuz is parcaciginda). */
    static int apply(Pack p, Pack.Inst in, List<Cell> cells, boolean overwrite) {
        int placed = 0;
        p.forgetSoundIndex();
        for (Cell c : cells) {
            if (p.barAt(c.id) != null) continue;
            boolean full = !p.soundsOf(in.chain, c.id).isEmpty() || !p.ledsOf(in.chain, c.id).isEmpty();
            if (full && !overwrite) continue;
            List<Pack.Sound> ss = p.editSounds(in.chain, c.id);
            ss.clear();
            ss.add(new Pack.Sound(c.sound, c.sustain ? 0 : 1, -1));
            List<Led.Anim> ll = p.editLeds(in.chain, c.id);
            ll.clear();
            Led.Anim a = light(in.light, c);
            if (a != null) ll.add(a);
            else p.leds.remove(Pack.key(in.chain, c.id));
            p.padColor[in.chain][c.id] = c.color;
            placed++;
        }
        p.insts.add(in);
        p.chains = Math.max(p.chains, in.chain + 1);
        return placed;
    }

    static Led.Anim light(int kind, Cell c) {
        if (kind <= 0) return null;
        Led.Anim a = new Led.Anim();
        if (kind == 1) {
            a.loop = 0;                     // basili tuttukca
            a.cmds = new ArrayList<>(List.of(new Led.Cmd(Led.ON, c.id, 3, 0), new Led.Cmd(Led.DELAY, -1, 0, 120)));
        } else {
            int col = Palette.isRgb(c.color) ? Palette.nearest(c.color & 0xFFFFFF) : c.color;
            if (col <= 3) col = 3;
            a.cmds = Led.fromFrames(FrameEditor.template(kind == 2 ? 1 : 2, c.id, col), true);
        }
        return a;
    }

    static short[] pcm(float[][] lr, double peakTo) {
        float peak = 1e-6f;
        for (float[] ch : lr) for (float v : ch) peak = Math.max(peak, Math.abs(v));
        float g = (float) (peakTo / peak);
        int n = lr[0].length;
        short[] s = new short[n * 2];
        int tail = Math.min(n / 4, SR / 50);
        for (int i = 0; i < n; i++) {
            float e = i >= n - tail ? (n - 1 - i) / (float) tail : 1;
            s[i * 2] = Audio.clip(lr[0][i] * g * e);
            s[i * 2 + 1] = Audio.clip(lr[1][i] * g * e);
        }
        return s;
    }

    /** Tek bir tusun sesini (onizleme icin) bellekte uretir. */
    static Audio.Sample preview(Cell c) {
        return new Audio.Sample(pcm(c.gen.get(), 0.72));
    }

    // ================= ses uretimi: yardimcilar =================

    static float[] buf(double sec) { return new float[Math.max(1, (int) (sec * SR))]; }

    static double nz() { return SoundLib.noise(); }

    static final double TAU = Math.PI * 2;

    /** Toplamsal: carpanlar, genlikler, sonumler (sn). */
    static float[][] partials(double f, double dur, double[] mul, double[] amp, double[] dec, double att, double trem, double tremDepth) {
        float[] l = buf(dur), r = buf(dur);
        for (int k = 0; k < mul.length; k++) {
            double fk = f * mul[k];
            if (fk > SR * 0.45) continue;
            double w = TAU * fk / SR, a = amp[k];
            for (int i = 0; i < l.length; i++) {
                double t = i / (double) SR;
                double v = Math.sin(w * i) * a * Math.exp(-t / dec[k]);
                l[i] += v; r[i] += v;
            }
        }
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, e = Math.min(1, t / att);
            double tr = tremDepth * Math.sin(TAU * trem * t);
            l[i] *= e * (1 + tr); r[i] *= e * (1 - tr * 0.6);
        }
        return new float[][]{l, r};
    }

    /** Karplus-Strong tel: t60 = sonum suresi, bright = ilk vurusun parlaklik siniri (Hz). */
    static float[] ks(double f, double dur, double t60, double bright) {
        int n = (int) (dur * SR), P = Math.max(2, (int) Math.round(SR / f));
        float[] ring = new float[P];
        double y = 0, a = Math.exp(-TAU * Math.min(bright, SR * 0.45) / SR), mean = 0;
        for (int i = 0; i < P; i++) { y = (1 - a) * nz() + a * y; ring[i] = (float) y; mean += y; }
        mean /= P;
        float peak = 1e-6f;
        for (int i = 0; i < P; i++) { ring[i] -= mean; peak = Math.max(peak, Math.abs(ring[i])); }
        for (int i = 0; i < P; i++) ring[i] /= peak;
        double fb = Math.pow(0.001, 1.0 / (f * t60));
        float[] o = new float[n];
        for (int i = 0; i < n; i++) {
            int k = i % P;
            float v = ring[k];
            o[i] = v;
            ring[k] = (float) (fb * 0.5 * (v + ring[(k + 1) % P]));
        }
        return o;
    }

    static void lp(float[] x, double fc) { SoundLib.onePole(x, Math.min(fc, SR * 0.45), false); }

    static void hp(float[] x, double fc) { SoundLib.onePole(x, fc, true); }

    /** RBJ bant geciren. */
    static float[] bandpass(float[] x, double fc, double q) {
        double w = TAU * fc / SR, al = Math.sin(w) / (2 * q), cw = Math.cos(w);
        double b0 = al, b2 = -al, a0 = 1 + al, a1 = -2 * cw, a2 = 1 - al;
        float[] y = new float[x.length];
        double x1 = 0, x2 = 0, y1 = 0, y2 = 0;
        for (int i = 0; i < x.length; i++) {
            double v = (b0 * x[i] + b2 * x2 - a1 * y1 - a2 * y2) / a0;
            x2 = x1; x1 = x[i]; y2 = y1; y1 = v;
            y[i] = (float) v;
        }
        return y;
    }

    static float[][] mono(float[] m) { return new float[][]{m, m.clone()}; }

    static float[][] mix(float[][] a, float[][] b, double gb) {
        int n = Math.max(a[0].length, b[0].length);
        float[] l = new float[n], r = new float[n];
        for (int i = 0; i < n; i++) {
            if (i < a[0].length) { l[i] += a[0][i]; r[i] += a[1][i]; }
            if (i < b[0].length) { l[i] += b[0][i] * gb; r[i] += b[1][i] * gb; }
        }
        return new float[][]{l, r};
    }

    /** Surekli ses: kuyrugu basa karistirarak dikissiz dongu yapar (basili tuttukca calar). */
    static float[][] loopify(float[] l, float[] r, double loopSec, double xfSec) {
        int L = (int) (loopSec * SR), X = (int) (xfSec * SR);
        float[] ol = new float[L], or = new float[L];
        for (int i = 0; i < L; i++) {
            ol[i] = l[i]; or[i] = r[i];
            if (i < X && L + i < l.length) {
                double t = i / (double) X;
                ol[i] = (float) (l[i] * t + l[L + i] * (1 - t));
                or[i] = (float) (r[i] * t + r[L + i] * (1 - t));
            }
        }
        return new float[][]{ol, or};
    }

    static final double LOOP = 2.0, XF = 0.35;

    static double saw(double ph) { return 2 * (ph - Math.floor(ph)) - 1; }

    // ================= tuslu =================

    static float[][] piano(double f) {
        double dec = Math.max(0.5, Math.min(5, 3.2 * Math.sqrt(261.6 / f)));
        double dur = Math.min(4.5, dec * 1.3 + 0.3);
        float[] l = buf(dur), r = buf(dur);
        for (int n = 1; n <= 10; n++) {
            double fn = f * n * Math.sqrt(1 + 0.0004 * n * n);
            if (fn > 15000) break;
            double amp = 1 / Math.pow(n, 1.25), dn = dec / (1 + 0.4 * (n - 1));
            double wl = TAU * fn * 0.9993 / SR, wr = TAU * fn * 1.0007 / SR;
            for (int i = 0; i < l.length; i++) {
                double e = amp * Math.exp(-i / (dn * SR));
                double a = Math.sin(wl * i) * e, b = Math.sin(wr * i) * e;
                l[i] += a * 0.65 + b * 0.35;
                r[i] += b * 0.65 + a * 0.35;
            }
        }
        float[] h = buf(0.03);
        for (int i = 0; i < h.length; i++) h[i] = (float) (nz() * Math.exp(-i / (0.004 * SR)) * 0.25);
        lp(h, f * 6);
        for (int i = 0; i < l.length; i++) {
            double e = Math.min(1, i / (0.0015 * SR));
            double hv = i < h.length ? h[i] : 0;
            l[i] = (float) (l[i] * e + hv); r[i] = (float) (r[i] * e + hv);
        }
        return new float[][]{l, r};
    }

    static float[][] organ(double f) {
        double[] mul = {0.5, 1, 2, 3, 4, 6, 8}, amp = {0.55, 1, 0.7, 0.4, 0.35, 0.18, 0.14};
        double n = LOOP + XF;
        float[] l = buf(n), r = buf(n);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, v = 0;
            for (int k = 0; k < mul.length; k++) if (f * mul[k] < 12000) v += amp[k] * Math.sin(TAU * f * mul[k] * t);
            double les = Math.sin(TAU * 5.5 * t);
            l[i] = (float) (v * (1 + 0.12 * les));
            r[i] = (float) (v * (1 - 0.12 * les));
        }
        return loopify(l, r, LOOP, XF);
    }

    static float[][] accordion(double f) {
        float[] l = buf(LOOP + XF), r = buf(LOOP + XF);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            double a = saw(f * t), b = saw(f * 1.0045 * t), c = saw(f * 0.5 * t) * 0.4;
            l[i] = (float) (a + b * 0.8 + c);
            r[i] = (float) (a * 0.8 + b + c);
        }
        lp(l, 2600); lp(r, 2600); lp(l, 3800); lp(r, 3800);
        return loopify(l, r, LOOP, XF);
    }

    static float[][] harpsichord(double f) {
        float[] a = ks(f, 2.2, 1.6, 12000), b = ks(f * 2.001, 2.2, 1.2, 12000);
        float[] l = new float[a.length], r = new float[a.length];
        int d = Math.max(1, (int) (SR / f / 7));
        for (int i = 0; i < a.length; i++) {
            double v = a[i] - (i >= d ? a[i - d] * 0.6 : 0);
            l[i] = (float) (v + b[i] * 0.35);
            r[i] = (float) (v * 0.9 + b[i] * 0.45);
        }
        return new float[][]{l, r};
    }

    // ================= zilli ve tahta =================

    static float[][] musicBox(double f) {
        float[][] o = partials(f, 2.0, new double[]{1, 2.99, 5.93}, new double[]{1, 0.3, 0.1}, new double[]{1.1, 0.3, 0.1}, 0.001, 0, 0);
        for (int i = 0; i < 200 && i < o[0].length; i++) { double c = nz() * 0.15 * (1 - i / 200.0); o[0][i] += c; o[1][i] += c; }
        return o;
    }

    static float[][] glock(double f) {
        return partials(f, 2.4, new double[]{1, 2.76, 5.40, 8.93}, new double[]{1, 0.45, 0.25, 0.1}, new double[]{2.0, 0.7, 0.25, 0.1}, 0.0008, 0, 0);
    }

    static float[][] vibraphone(double f) {
        return partials(f, 3.5, new double[]{1, 4, 10}, new double[]{1, 0.25, 0.05}, new double[]{3.0, 0.5, 0.1}, 0.002, 5.5, 0.3);
    }

    static float[][] marimba(double f) {
        double d1 = Math.max(0.15, Math.min(1.0, 0.6 * Math.sqrt(220 / f)));
        return partials(f, d1 * 3 + 0.1, new double[]{1, 4, 10}, new double[]{1, 0.3, 0.08}, new double[]{d1, 0.12, 0.03}, 0.002, 0, 0);
    }

    static float[][] xylophone(double f) {
        double d1 = Math.max(0.1, 0.35 * Math.sqrt(440 / f));
        return partials(f, d1 * 3 + 0.1, new double[]{1, 3, 6}, new double[]{1, 0.45, 0.15}, new double[]{d1, 0.1, 0.04}, 0.0008, 0, 0);
    }

    static float[][] kalimba(double f) {
        float[][] o = partials(f, 2.2, new double[]{1, 5.4, 11.2}, new double[]{1, 0.35, 0.1}, new double[]{1.1, 0.07, 0.03}, 0.001, 0, 0);
        for (int i = 0; i < 130; i++) { double c = nz() * 0.25 * (1 - i / 130.0); o[0][i] += c; o[1][i] += c; }
        return o;
    }

    static float[][] steelDrum(double f) {
        return partials(f, 2.0, new double[]{1, 2, 3, 4.02}, new double[]{1, 0.7, 0.45, 0.2}, new double[]{1.3, 0.7, 0.4, 0.2}, 0.0025, 0, 0);
    }

    // ================= telli =================

    static float[][] acGuitar(double f) {
        float[] a = ks(f, 2.6, 2.4, f * 7), b = ks(f * 1.0015, 2.6, 2.2, f * 6);
        lp(a, 5000); lp(b, 5000);
        return new float[][]{mixArr(a, b, 0.8, 0.3), mixArr(b, a, 0.8, 0.3)};
    }

    static float[] mixArr(float[] a, float[] b, double ga, double gb) {
        float[] o = new float[Math.max(a.length, b.length)];
        for (int i = 0; i < o.length; i++) o[i] = (float) ((i < a.length ? a[i] * ga : 0) + (i < b.length ? b[i] * gb : 0));
        return o;
    }

    static float[][] elGuitar(double f) {
        float[] a = ks(f, 2.6, 4, f * 10);
        for (int i = 0; i < a.length; i++) a[i] = (float) Math.tanh(a[i] * 5);
        lp(a, 3200); lp(a, 4200);
        float[] l = a.clone(), r = new float[a.length];
        int d = (int) (0.012 * SR);
        for (int i = 0; i < a.length; i++) r[i] = i >= d ? a[i - d] : 0;
        return new float[][]{l, r};
    }

    static float[][] bassGuitar(double f) {
        float[] a = ks(f, 2.2, 2.2, f * 3);
        lp(a, 1500);
        for (int i = 0; i < a.length; i++) a[i] += (float) (Math.sin(TAU * f * i / SR) * 0.35 * Math.exp(-i / (0.8 * SR)));
        return mono(a);
    }

    static float[][] saz(double f) {
        float[] a = ks(f, 2.4, 2.4, 14000), b = ks(f * 1.003, 2.4, 2.2, 14000), c = ks(f * 2, 2.4, 1.6, 14000);
        float[] l = new float[a.length], r = new float[a.length];
        for (int i = 0; i < a.length; i++) {
            l[i] = (float) (a[i] + b[i] * 0.7 + c[i] * 0.35);
            r[i] = (float) (a[i] * 0.7 + b[i] + c[i] * 0.3);
        }
        hp(l, 120); hp(r, 120);
        return new float[][]{l, r};
    }

    static float[][] oud(double f) {
        float[] a = ks(f, 2.0, 1.5, f * 5), b = ks(f * 1.002, 2.0, 1.4, f * 5);
        lp(a, 3000); lp(b, 3000);
        return new float[][]{mixArr(a, b, 0.8, 0.4), mixArr(b, a, 0.8, 0.4)};
    }

    static float[][] kanun(double f) {
        float[] a = ks(f, 2.2, 1.8, f * 12), b = ks(f * 1.002, 2.2, 1.8, f * 12);
        return new float[][]{mixArr(a, b, 0.8, 0.4), mixArr(b, a, 0.8, 0.4)};
    }

    static float[][] harp(double f) {
        float[] a = ks(f, 3.0, 3.0, f * 3);
        lp(a, 4000);
        return mono(a);
    }

    // ================= uflemeli ve yayli (surekli) =================

    static float[][] strings(double f) {
        float[] l = buf(LOOP + XF), r = buf(LOOP + XF);
        double[] det = {-0.006, -0.003, -0.001, 0.0015, 0.0035, 0.0062};
        double[] ph = new double[det.length];
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, vib = 1 + 0.0025 * Math.sin(TAU * 5.0 * t);
            for (int k = 0; k < det.length; k++) {
                ph[k] += f * (1 + det[k]) * vib / SR;
                double s = saw(ph[k]);
                if (k % 2 == 0) l[i] += s; else r[i] += s;
            }
        }
        double fc = Math.min(5000, f * 7);
        lp(l, fc); lp(r, fc); lp(l, fc); lp(r, fc);
        return loopify(l, r, LOOP, XF);
    }

    static float[][] flute(double f) { return breathy(f, 0.12, 5.0, 0.004, 1.0); }

    static float[][] ney(double f) { return breathy(f, 0.35, 4.5, 0.006, 0.6); }

    static float[][] breathy(double f, double breath, double vibHz, double vibDepth, double h2) {
        float[] tone = buf(LOOP + XF), air = buf(LOOP + XF);
        double ph = 0;
        for (int i = 0; i < tone.length; i++) {
            double t = i / (double) SR;
            ph += f * (1 + vibDepth * Math.sin(TAU * vibHz * t)) / SR;
            tone[i] = (float) (Math.sin(TAU * ph) + 0.2 * h2 * Math.sin(TAU * 2 * ph) + 0.05 * Math.sin(TAU * 3 * ph));
            air[i] = (float) nz();
        }
        float[] a = bandpass(air, Math.min(f * 2, 9000), 2.5);
        float[] l = new float[tone.length], r = new float[tone.length];
        for (int i = 0; i < tone.length; i++) {
            double ae = 1 + 0.3 * Math.sin(TAU * vibHz * i / SR);
            l[i] = (float) (tone[i] + a[i] * breath * 4 * ae);
            r[i] = l[i];
        }
        return loopify(l, r, LOOP, XF);
    }

    static float[][] brass(double f) {
        float[] l = buf(LOOP + XF), r = buf(LOOP + XF);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, vib = 1 + 0.002 * Math.sin(TAU * 5 * t);
            l[i] = (float) (saw(f * vib * t) + saw(f * 1.002 * vib * t) * 0.7);
            r[i] = (float) (saw(f * vib * t) * 0.7 + saw(f * 0.998 * vib * t));
        }
        double fc = Math.min(6000, f * 4.5);
        lp(l, fc); lp(r, fc); lp(l, fc); lp(r, fc);
        for (int i = 0; i < l.length; i++) { l[i] = (float) Math.tanh(l[i] * 1.6); r[i] = (float) Math.tanh(r[i] * 1.6); }
        return loopify(l, r, LOOP, XF);
    }

    static float[][] choir(double f) {
        float[] src = buf(LOOP + XF), src2 = buf(LOOP + XF);
        double[] ph = new double[4];
        double[] det = {-0.005, -0.0015, 0.002, 0.0055};
        for (int i = 0; i < src.length; i++) {
            double t = i / (double) SR, vib = 1 + 0.003 * Math.sin(TAU * 5 * t + 1);
            for (int k = 0; k < 4; k++) {
                ph[k] += f * (1 + det[k]) * vib / SR;
                if (k % 2 == 0) src[i] += saw(ph[k]); else src2[i] += saw(ph[k]);
            }
        }
        float[][] out = new float[2][];
        float[][] in = {src, src2};
        for (int c = 0; c < 2; c++) {
            float[] a = bandpass(in[c], 800, 6), b = bandpass(in[c], 1150, 7), d = bandpass(in[c], 2900, 9);
            float[] o = new float[a.length];
            for (int i = 0; i < o.length; i++) o[i] = a[i] + b[i] * 0.55f + d[i] * 0.25f;
            out[c] = o;
        }
        return loopify(out[0], out[1], LOOP, XF);
    }

    // ================= synth =================

    static float[][] bass808(double f) {
        float[] o = buf(1.8);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += TAU * f * (1 + Math.exp(-t / 0.03)) / SR;
            o[i] = (float) Math.tanh(Math.sin(ph) * 1.8 * Math.min(1, t / 0.002) * Math.exp(-t / 0.9));
        }
        return mono(o);
    }

    static float[][] chip(double f) {
        float[] o = buf(0.8);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR, vib = t > 0.12 ? 1 + 0.01 * Math.sin(TAU * 6 * t) : 1;
            ph += f * vib / SR;
            o[i] = (float) ((ph % 1 < 0.5 ? 0.5 : -0.5) * Math.exp(-t / 0.45));
        }
        return mono(o);
    }

    // ================= akorlar =================

    static float[][] chord(Def d, int[] ms) {
        double[] fs = new double[ms.length];
        for (int i = 0; i < ms.length; i++) fs[i] = 440 * Math.pow(2, (ms[i] - 69) / 12.0);
        if (d.id.equals("akorpad")) return SoundLib.pad(new double[]{fs[0] / 2, fs[0], fs[1], fs[2]});
        if (d.id.equals("akorgitar")) {
            double[] v = {fs[0] / 2, fs[2] / 2, fs[0], fs[1], fs[2], fs[0] * 2};
            float[][] o = {buf(2.6), buf(2.6)};
            for (int k = 0; k < v.length; k++) {
                float[][] s = acGuitar(v[k]);
                int off = (int) (k * 0.016 * SR);
                for (int i = 0; i + off < o[0].length && i < s[0].length; i++) { o[0][i + off] += s[0][i]; o[1][i + off] += s[1][i]; }
            }
            return o;
        }
        float[][] o = piano(fs[0] / 2);
        for (double f : fs) o = mix(o, piano(f), 0.9);
        return o;
    }

    // ================= davul ve perkusyon =================

    static float[][] ride() {
        float[] l = buf(2.2), r = buf(2.2);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR;
            double bell = (Math.signum(Math.sin(TAU * 523 * t)) + Math.signum(Math.sin(TAU * 797 * t)) * 0.8
                + Math.signum(Math.sin(TAU * 1247 * t)) * 0.6) * 0.12 * Math.exp(-t / 0.5);
            l[i] = (float) (nz() * 0.35 * Math.exp(-t / 0.9) + bell + Math.sin(TAU * 3150 * t) * 0.15 * Math.exp(-t / 0.3));
            r[i] = (float) (nz() * 0.35 * Math.exp(-t / 0.9) + bell + Math.sin(TAU * 3170 * t) * 0.15 * Math.exp(-t / 0.3));
        }
        hp(l, 2500); hp(r, 2500);
        return new float[][]{l, r};
    }

    static float[][] splash() {
        float[] l = buf(0.9), r = buf(0.9);
        for (int i = 0; i < l.length; i++) {
            double e = Math.exp(-i / (0.22 * SR));
            l[i] = (float) (nz() * e); r[i] = (float) (nz() * e);
        }
        hp(l, 6000); hp(r, 6000);
        return new float[][]{l, r};
    }

    static float[][] china() {
        float[] l = buf(1.8), r = buf(1.8);
        for (int i = 0; i < l.length; i++) {
            double t = i / (double) SR, e = Math.exp(-t / 0.45);
            double m = Math.signum(Math.sin(TAU * 410 * t)) * Math.signum(Math.sin(TAU * 1130 * t));
            l[i] = (float) ((nz() * 0.8 + m * 0.4) * e); r[i] = (float) ((nz() * 0.8 + m * 0.4) * e);
        }
        hp(l, 3000); hp(r, 3000);
        return new float[][]{l, r};
    }

    static float[][] tambourine() {
        float[] o = buf(0.5);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            double e = Math.exp(-t / 0.12) * (0.7 + 0.3 * Math.sin(TAU * 38 * t));
            o[i] = (float) ((nz() + Math.sin(TAU * 4800 * t) * 0.3 + Math.sin(TAU * 6230 * t) * 0.3) * e);
        }
        hp(o, 6500);
        return mono(o);
    }

    static float[][] tom808(double f) {
        float[] o = buf(0.7);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += TAU * f * (1 + 0.4 * Math.exp(-t / 0.04)) / SR;
            o[i] = (float) (Math.sin(ph) * Math.exp(-t / 0.22));
        }
        return mono(o);
    }

    static float[][] snap() {
        float[] o = buf(0.15);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) (nz() * Math.exp(-t / 0.012) + Math.sin(TAU * 1800 * t) * 0.3 * Math.exp(-t / 0.01));
        }
        return mono(bandpass(o, 2200, 1.5));
    }

    static float[][] dum() {
        float[] o = buf(0.8);
        double ph = 0, ph2 = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += TAU * (95 + 40 * Math.exp(-t / 0.03)) / SR;
            ph2 += TAU * 219 / SR;
            o[i] = (float) (Math.sin(ph) * Math.exp(-t / 0.3) + Math.sin(ph2) * 0.2 * Math.exp(-t / 0.12)
                + (t < 0.006 ? nz() * 0.3 : 0));
        }
        return mono(o);
    }

    static float[][] tek() {
        float[] o = buf(0.25), n = buf(0.25);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) (Math.sin(TAU * 520 * t) * Math.exp(-t / 0.05) + Math.sin(TAU * 1240 * t) * 0.4 * Math.exp(-t / 0.025));
            n[i] = (float) (nz() * Math.exp(-t / 0.02));
        }
        hp(n, 2000);
        for (int i = 0; i < o.length; i++) o[i] += n[i] * 0.6f;
        return mono(o);
    }

    static float[][] ka() {
        float[] o = buf(0.15);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) (Math.sin(TAU * 680 * t) * Math.exp(-t / 0.022) + nz() * 0.5 * Math.exp(-t / 0.012));
        }
        hp(o, 400);
        return mono(o);
    }

    static float[][] slap() {
        float[] o = buf(0.3);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) (nz() * Math.exp(-t / 0.05) + Math.sin(TAU * 300 * t) * 0.5 * Math.exp(-t / 0.05));
        }
        return mono(bandpass(o, 1500, 1.2));
    }

    static float[][] roll() {
        float[][] t = tek();
        float[] o = buf(0.4);
        double[] at = {0, 0.05, 0.1, 0.15};
        for (int k = 0; k < at.length; k++) {
            int off = (int) (at[k] * SR);
            double g = 1 - k * 0.2;
            for (int i = 0; i < t[0].length && i + off < o.length; i++) o[i + off] += (float) (t[0][i] * g);
        }
        return mono(o);
    }

    static float[][] frameDrum() {
        float[][] a = SoundLib.tom(110);
        return mix(a, tambourine(), 0.35);
    }

    static float[][] fingerCymbal() {
        return partials(2400, 1.6, new double[]{1, 1.52, 2.25}, new double[]{1, 0.6, 0.3}, new double[]{1.2, 0.8, 0.4}, 0.0005, 0, 0);
    }

    static float[][] hand(double f, double dec) {
        float[] o = buf(dec * 3);
        double ph = 0;
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            ph += TAU * f * (1 + 0.15 * Math.exp(-t / 0.01)) / SR;
            o[i] = (float) (Math.sin(ph) * Math.exp(-t / dec) + nz() * 0.3 * Math.exp(-t / 0.008));
        }
        return mono(o);
    }

    static float[][] claves() {
        return partials(2500, 0.2, new double[]{1, 1.7}, new double[]{1, 0.3}, new double[]{0.04, 0.02}, 0.0003, 0, 0);
    }

    static float[][] woodblock() {
        return partials(1100, 0.25, new double[]{1, 1.55, 2.4}, new double[]{1, 0.5, 0.2}, new double[]{0.05, 0.03, 0.015}, 0.0004, 0, 0);
    }

    static float[][] guiro() {
        float[] o = buf(0.4);
        for (int k = 0; k < 12; k++) {
            int at = (int) (k * 0.022 * SR);
            for (int i = 0; i < 0.008 * SR && at + i < o.length; i++) o[at + i] += (float) (nz() * Math.exp(-i / (0.003 * SR)));
        }
        return mono(bandpass(o, 2500, 1.5));
    }

    static float[][] timpani(double f) {
        float[][] a = partials(f, 2.5, new double[]{1, 1.5, 1.99, 2.44}, new double[]{1, 0.6, 0.35, 0.2}, new double[]{1.6, 0.9, 0.6, 0.4}, 0.003, 0, 0);
        for (int i = 0; i < 0.02 * SR; i++) { double c = nz() * 0.4 * (1 - i / (0.02 * SR)); a[0][i] += c; a[1][i] += c; }
        return a;
    }

    static float[][] gong() {
        double[] mul = {1, 1.47, 2.09, 2.56, 3.2, 4.1, 5.3};
        float[] l = buf(5), r = buf(5);
        for (int k = 0; k < mul.length; k++) {
            double fl = 110 * mul[k], fr = fl * 1.003, dec = 4.0 / (1 + k * 0.3), a = 1 / (1 + k * 0.5);
            for (int i = 0; i < l.length; i++) {
                double t = i / (double) SR, e = Math.min(1, t / (0.03 + k * 0.02)) * Math.exp(-t / dec) * a;
                l[i] += Math.sin(TAU * fl * t) * e;
                r[i] += Math.sin(TAU * fr * t) * e;
            }
        }
        return new float[][]{l, r};
    }

    static float[][] triangle() {
        return partials(2150, 2.0, new double[]{1, 2.46, 3.53}, new double[]{1, 0.6, 0.4}, new double[]{1.5, 1.0, 0.7}, 0.0003, 0, 0);
    }

    static float[][] stomp() {
        float[][] k = SoundLib.kick(90, 45, 0.3, false);
        float[] n = buf(0.2);
        for (int i = 0; i < n.length; i++) n[i] = (float) (nz() * Math.exp(-i / (0.06 * SR)));
        lp(n, 400);
        return mix(k, mono(n), 0.8);
    }

    static float[][] thump() {
        float[] o = buf(0.3);
        for (int i = 0; i < o.length; i++) {
            double t = i / (double) SR;
            o[i] = (float) (Math.sin(TAU * 140 * t) * Math.exp(-t / 0.08) + nz() * 0.4 * Math.exp(-t / 0.03));
        }
        lp(o, 900);
        return mono(o);
    }
}
