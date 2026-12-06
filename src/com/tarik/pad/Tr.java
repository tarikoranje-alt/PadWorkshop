package com.tarik.pad;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Ceviri. Kaynak metinler kodda Turkce yazilir; secili dilin tablosu (i18n/xx.tsv) karsiligini verir.
 * Tablo bicimi: her satir "turkce<TAB>ceviri"; \n ve \t kacislari; # ile baslayan satir aciklama.
 * Karsiligi olmayan metin oldugu gibi kalir.
 */
public final class Tr {
    private Tr() { }

    /** Desteklenen diller: kod, kendi dilindeki adi. Ilk siradaki varsayilandir. */
    public static final String[][] LANGS = {
        {"en", "English"}, {"tr", "Türkçe"}, {"de", "Deutsch"}, {"es", "Español"}, {"fr", "Français"}, {"pt", "Português"},
    };
    public static final String DEFAULT = "en";

    private static String lang = DEFAULT;
    private static Map<String, String> map = new HashMap<>();

    public static String lang() { return lang; }

    public static boolean known(String code) {
        for (String[] l : LANGS) if (l[0].equals(code)) return true;
        return false;
    }

    public static void set(String code) {
        if (code == null || !known(code)) code = DEFAULT;
        lang = code;
        map = load(code);              // tr.tsv yalnizca ses adlarinin Turkce harflerini duzeltir
        Locale.setDefault(Locale.forLanguageTag(code));
    }

    static Map<String, String> load(String code) {
        Map<String, String> m = new HashMap<>();
        try (InputStream in = Tr.class.getResourceAsStream("i18n/" + code + ".tsv")) {
            if (in == null) return m;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                int tab = line.indexOf('\t');
                if (tab <= 0) continue;
                String v = unesc(line.substring(tab + 1));
                if (!v.isEmpty()) m.put(unesc(line.substring(0, tab)), v);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return m;
    }

    static String unesc(String s) {
        if (s.indexOf('\\') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                b.append(n == 'n' ? '\n' : n == 't' ? '\t' : n);
            } else b.append(c);
        }
        return b.toString();
    }

    /** Metnin secili dildeki karsiligi. */
    public static String t(String s) {
        if (s == null || s.isEmpty()) return s;
        String v = map.get(s);
        return v != null ? v : s;
    }

    /** Bicimli metin: once kalip cevrilir, sonra degerler yerlesir (%s, %d, %1$s ...). */
    public static String f(String pattern, Object... args) {
        return String.format(Locale.ROOT, t(pattern), args);
    }

    public static String[] all(String... s) {
        String[] o = new String[s.length];
        for (int i = 0; i < s.length; i++) o[i] = t(s[i]);
        return o;
    }

    /** Hazir ses dosyasi adindan okunur ad: "04_El_cirpma.wav" -> "El cirpma" -> ceviri. */
    public static String sound(String fileBase) {
        String n = fileBase.replaceFirst("\\.wav$", "").replaceFirst("^\\d+_", "");
        String key = n.replace('_', ' ');
        String v = map.get(key);
        if (v != null) return v;
        // "..._120_BPM" gibi sonlar: govdeyi cevirip sonu ekle
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*?) (\\d+ BPM|\\d+)$").matcher(key);
        if (m.matches() && map.containsKey(m.group(1))) return map.get(m.group(1)) + " " + m.group(2);
        return key;
    }

}
