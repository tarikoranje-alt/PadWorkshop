package com.tarik.pad;

import java.util.ArrayList;
import java.util.List;

/**
 * Launchpad modelleri: ekrandaki dizilim + MIDI eslesmesi.
 *
 * Tus kimlikleri (tum uygulamada ayni):
 *   0..63   izgara, id = satir*8 + sutun (satir 0 = en ust)
 *   64..95  yuvarlak/yan tuslar "mc" 1..32 (id = 63 + mc)
 *           mc 1-8 ust sira (soldan saga), 9-16 sag sutun (yukaridan asagi),
 *           17-24 alt sira (sagdan sola), 25-32 sol sutun (asagidan yukari)
 *   96      logo
 */
public final class Model {
    public static final int LOGO = 96, COUNT = 97;

    public final String key, name, shortName;
    final byte dev;              // Novation SysEx cihaz kodu
    final boolean mk2;           // MK2: farkli SysEx + not/CC eslesmesi
    final String[] match;        // MIDI aygit adinda aranan parcalar
    final boolean hasLeft, hasBottom, hasLogo, roundSide;

    private Model(String key, String name, String shortName, int dev, boolean mk2, boolean left, boolean bottom,
                  boolean logo, boolean round, String... match) {
        this.key = key; this.name = name; this.shortName = shortName; this.dev = (byte) dev; this.mk2 = mk2;
        this.hasLeft = left; this.hasBottom = bottom; this.hasLogo = logo; this.roundSide = round; this.match = match;
    }

    public static final Model[] ALL = {
        new Model("x", "Launchpad X", "X", 0x0C, false, false, false, true, false, "Launchpad X", "LPX"),
        new Model("mini3", "Launchpad Mini MK3", "Mini MK3", 0x0D, false, false, false, true, false, "Launchpad Mini", "LPMiniMK3", "MiniMK3"),
        new Model("pro3", "Launchpad Pro MK3", "Pro MK3", 0x0E, false, true, true, true, false, "Launchpad Pro", "LPProMK3", "ProMK3"),
        new Model("mk2", "Launchpad MK2", "MK2", 0x18, true, false, false, false, true, "Launchpad MK2", "MK2"),
    };

    public static Model byKey(String k) {
        for (Model m : ALL) if (m.key.equals(k)) return m;
        return null;
    }

    // ---------- yerlesim (10x10 hucre; izgara 1..8) ----------

    public static boolean isGrid(int id) { return id >= 0 && id < 64; }
    public static boolean isSide(int id) { return id >= 64 && id < 96; }
    public static int mc(int id) { return id - 63; }
    public static int fromMc(int mc) { return 63 + mc; }
    public static int grid(int row, int col) { return row * 8 + col; }

    /** Tusun model uzerinde bulunup bulunmadigi. */
    public boolean has(int id) {
        if (isGrid(id)) return true;
        if (id == LOGO) return hasLogo;
        if (!isSide(id)) return false;
        int m = mc(id);
        if (m <= 16) return true;
        if (m <= 24) return hasBottom;
        return hasLeft;
    }

    /** Tusun 10x10 hucredeki yeri: {sutun, satir}. */
    public int[] cell(int id) {
        if (isGrid(id)) return new int[]{1 + id % 8, 1 + id / 8};
        if (id == LOGO) return new int[]{9, 0};
        int m = mc(id);
        if (m <= 8) return new int[]{m, 0};
        if (m <= 16) return new int[]{9, m - 8};
        if (m <= 24) return new int[]{9 - (m - 16), 9};
        return new int[]{0, 9 - (m - 24)};
    }

    public List<Integer> buttons() {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < COUNT; i++) if (has(i)) l.add(i);
        return l;
    }

    /** Kullanilan hucre araligi: {minSutun, minSatir, maxSutun, maxSatir}. */
    public int[] bounds() {
        return new int[]{hasLeft ? 0 : 1, 0, 9, hasBottom ? 9 : 8};
    }

    // ---------- MIDI ----------

    /** Programmer moda gecis mesajlari (SysEx govdeleri, F0..F7 dahil). */
    public byte[][] enterMessages() {
        if (mk2) return new byte[][]{sx(0x22, 0x00)};          // Session dizilimi (11..89)
        return new byte[][]{sx(0x0E, 0x01)};                    // programmer mod
    }

    public byte[][] exitMessages() {
        if (mk2) return new byte[][]{};
        return new byte[][]{sx(0x0E, 0x00)};
    }

    byte[] sx(int... body) {
        byte[] b = new byte[7 + body.length];
        b[0] = (byte) 0xF0; b[1] = 0; b[2] = 0x20; b[3] = 0x29; b[4] = 2; b[5] = dev;
        for (int i = 0; i < body.length; i++) b[6 + i] = (byte) body[i];
        b[b.length - 1] = (byte) 0xF7;
        return b;
    }

    /** Tusun LED/giris numarasi (programmer/session dizilimi), yoksa -1. */
    public int ledIndex(int id) {
        if (isGrid(id)) return (8 - id / 8) * 10 + (id % 8 + 1);
        if (id == LOGO) return 99;
        int m = mc(id);
        if (m <= 8) return mk2 ? 103 + m : 90 + m;
        if (m <= 16) return (8 - (m - 9)) * 10 + 9;
        if (m <= 24) return 100 + (9 - (m - 16));          // Pro MK3 alt sira 101..108 (soldan saga)
        return (m - 24) * 10;                              // Pro MK3 sol sutun 10..80 (asagidan yukari)
    }

    /** Bu tus CC ile mi konusuyor (degilse nota)? */
    public boolean isCc(int id) {
        if (isGrid(id)) return false;
        if (mk2) return isSide(id) && mc(id) <= 8;          // MK2: ust sira CC, sag sutun nota
        return true;
    }

    /** Gelen MIDI'yi tusa cevirir (yoksa -1). */
    public int idFrom(boolean cc, int num) {
        for (int id = 0; id < COUNT; id++) {
            if (!has(id) || id == LOGO) continue;
            if (isCc(id) == cc && ledIndex(id) == num) return id;
        }
        return -1;
    }

    /** RGB (0..255) ile tek LED yakmak icin SysEx. */
    public byte[] rgbMessage(int id, int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int led = ledIndex(id);
        if (mk2) return sx(0x0B, led, r >> 2, g >> 2, b >> 2);
        return sx(0x03, 0x03, led, r >> 1, g >> 1, b >> 1);
    }
}
