package com.nomad.ioskeyboard;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;

final class Fonts {
    static final String[] NAMES = {
            "Gras", "Italique", "Gras italique", "Manuscrit", "Manuscrit gras", "Gothique", "Gothique gras",
            "Double barre", "Sans serif", "Sans serif gras", "Sans serif italique", "Sans gras italique",
            "Machine à écrire", "Bulles", "Bulles noires", "Carrés", "Carrés noirs", "Pleine largeur",
            "Petites capitales", "Exposant", "Parenthèses", "Barré", "Souligné", "Barré oblique",
            "Espacé", "À l'envers", "Miroir",
            "꧁༺ Déco ༻꧂", "★彡 Étoiles 彡★", "•´¯`• Vagues •´¯`•", "【 Crochets 】", "♥ Cœurs ♥", "『 Japonais 』"};

    private static final int UPSIDE = 25, MIRROR = 26, DECO = 27;
    private static final String[][] WRAP = {{"꧁༺ ", " ༻꧂"}, {"★彡 ", " 彡★"}, {"•´¯`•. ", " .•´¯`•"}, {"【", "】"}, {"♥ ", " ♥"}, {"『", "』"}};

    private static final int[][] MATH = {
            {0x1D400, 0x1D41A, 0x1D7CE}, {0x1D434, 0x1D44E, -1}, {0x1D468, 0x1D482, -1}, {0x1D49C, 0x1D4B6, -1},
            {0x1D4D0, 0x1D4EA, -1}, {0x1D504, 0x1D51E, -1}, {0x1D56C, 0x1D586, -1}, {0x1D538, 0x1D552, 0x1D7D8},
            {0x1D5A0, 0x1D5BA, 0x1D7E2}, {0x1D5D4, 0x1D5EE, 0x1D7EC}, {0x1D608, 0x1D622, -1}, {0x1D63C, 0x1D656, -1},
            {0x1D670, 0x1D68A, 0x1D7F6}};
    private static final Map<Integer, Map<Character, Integer>> EXC = new HashMap<>();
    static {
        exc(1, "h", 0x210E);
        exc(3, "BEFHILMRego", 0x212C, 0x2130, 0x2131, 0x210B, 0x2110, 0x2112, 0x2133, 0x211B, 0x212F, 0x210A, 0x2134);
        exc(5, "CHIRZ", 0x212D, 0x210C, 0x2111, 0x211C, 0x2128);
        exc(7, "CHNPQRZ", 0x2102, 0x210D, 0x2115, 0x2119, 0x211A, 0x211D, 0x2124);
    }
    private static void exc(int s, String cs, int... cps) {
        Map<Character, Integer> m = new HashMap<>();
        for (int i = 0; i < cs.length(); i++) m.put(cs.charAt(i), cps[i]);
        EXC.put(s, m);
    }

    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀsᴛᴜᴠᴡxʏᴢ";
    private static final String SUP_L = "ᵃᵇᶜᵈᵉᶠᵍʰⁱʲᵏˡᵐⁿᵒᵖᑫʳˢᵗᵘᵛʷˣʸᶻ";
    private static final String SUP_U = "ᴬᴮᶜᴰᴱᶠᴳᴴᴵᴶᴷᴸᴹᴺᴼᴾᑫᴿˢᵀᵁⱽᵂˣʸᶻ";
    private static final String SUP_D = "⁰¹²³⁴⁵⁶⁷⁸⁹";
    private static final String UP_L = "ɐqɔpǝɟƃɥᴉɾʞlɯuodbɹsʇnʌʍxʎz";
    private static final String UP_U = "∀ꓭƆꓷƎℲ⅁HIſꓘ˥WNOԀΌᴚS⊥∩ΛMX⅄Z";
    private static final String UP_P = ".,?!'\"()[]{}<>_&;";
    private static final String UP_P2 = "˙'¿¡,„)(][}{><‾⅋؛";
    private static final String MIR_L = "ɒdɔbɘʇϱʜiįʞlmnoqpɿƨƚυvwxγz";
    private static final String MIR_U = "AᙠƆᗡƎꟻᎮHIႱᐴ⅃MИOꟼỌЯƧTUVWXYƸ";

    static boolean live(int s) { return s < UPSIDE; }

    static String apply(int s, String text) {
        if (s >= DECO) { String[] w = WRAP[s - DECO]; return text.isEmpty() ? "" : w[0] + text + w[1]; }
        if (s == 24) {
            StringBuilder sp = new StringBuilder();
            for (int i = 0; i < text.length(); ) {
                int cp = text.codePointAt(i);
                i += Character.charCount(cp);
                sp.appendCodePoint(cp);
                if (cp != ' ') sp.append(' ');
            }
            return sp.toString();
        }
        StringBuilder sb = new StringBuilder();
        boolean keepAcc = s < 21;
        String n = Normalizer.normalize(text, keepAcc ? Normalizer.Form.NFC : Normalizer.Form.NFD);
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (keepAcc && Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).length() > 1) { sb.append(c); continue; }
            if ((s == UPSIDE || s == MIRROR) && Character.getType(c) == Character.NON_SPACING_MARK) continue;
            if (s == UPSIDE) sb.append(map(c, UP_L, UP_U, UP_P, UP_P2));
            else if (s == MIRROR) sb.append(map(c, MIR_L, MIR_U, null, null));
            else conv(sb, s, c);
        }
        String r = sb.toString();
        if (s == UPSIDE || s == MIRROR) r = new StringBuilder(r).reverse().toString();
        return s >= 21 && s <= 23 ? r : Normalizer.normalize(r, Normalizer.Form.NFC);
    }

    private static String map(char c, String lo, String up, String p1, String p2) {
        if (c >= 'a' && c <= 'z') return String.valueOf(lo.charAt(c - 'a'));
        if (c >= 'A' && c <= 'Z') return String.valueOf(up.charAt(c - 'A'));
        if (p1 != null) { int k = p1.indexOf(c); if (k >= 0) return String.valueOf(p2.charAt(k)); }
        return String.valueOf(c);
    }

    private static void conv(StringBuilder sb, int s, char c) {
        boolean lo = c >= 'a' && c <= 'z', up = c >= 'A' && c <= 'Z', dg = c >= '0' && c <= '9';
        boolean mark = Character.getType(c) == Character.NON_SPACING_MARK;
        if (s < MATH.length) {
            Map<Character, Integer> e = EXC.get(s);
            if (e != null && e.containsKey(c)) sb.appendCodePoint(e.get(c));
            else if (up) sb.appendCodePoint(MATH[s][0] + c - 'A');
            else if (lo) sb.appendCodePoint(MATH[s][1] + c - 'a');
            else if (dg && MATH[s][2] > 0) sb.appendCodePoint(MATH[s][2] + c - '0');
            else sb.append(c);
            return;
        }
        switch (s) {
            case 13:
                if (up) sb.appendCodePoint(0x24B6 + c - 'A');
                else if (lo) sb.appendCodePoint(0x24D0 + c - 'a');
                else if (c == '0') sb.appendCodePoint(0x24EA);
                else if (dg) sb.appendCodePoint(0x2460 + c - '1');
                else sb.append(c);
                break;
            case 14: case 15: case 16:
                int base = s == 14 ? 0x1F150 : s == 15 ? 0x1F130 : 0x1F170;
                if (up || lo) sb.appendCodePoint(base + Character.toUpperCase(c) - 'A');
                else sb.append(c);
                break;
            case 17:
                if (c == ' ') sb.append('　');
                else if (c > ' ' && c < 0x7F) sb.append((char) (c - 0x21 + 0xFF01));
                else sb.append(c);
                break;
            case 18:
                if (lo) sb.append(SMALL.charAt(c - 'a')); else sb.append(c);
                break;
            case 19:
                if (lo) sb.append(SUP_L.charAt(c - 'a'));
                else if (up) sb.append(SUP_U.charAt(c - 'A'));
                else if (dg) sb.append(SUP_D.charAt(c - '0'));
                else sb.append(c);
                break;
            case 20:
                if (up || lo) sb.appendCodePoint(0x249C + Character.toLowerCase(c) - 'a');
                else if (dg && c != '0') sb.appendCodePoint(0x2474 + c - '1');
                else sb.append(c);
                break;
            case 21: case 22: case 23:
                sb.append(c);
                if (!mark && !Character.isWhitespace(c)) sb.append(s == 21 ? '̶' : s == 22 ? '̲' : '̸');
                break;
            default:
                sb.append(c);
        }
    }

    private static Map<Integer, String> rev;

    static String plain(String text) {
        if (rev == null) {
            Map<Integer, String> m = new HashMap<>();
            String src = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
            for (int s = 0; s <= 20; s++) {
                if (s == 17) continue;
                String o = apply(s, src);
                int k = 0;
                for (int i = 0; i < o.length(); ) {
                    int cp = o.codePointAt(i);
                    if (k < src.length() && cp != src.charAt(k) && !m.containsKey(cp)) m.put(cp, String.valueOf(src.charAt(k)));
                    i += Character.charCount(cp);
                    k++;
                }
            }
            rev = m;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0x0336 || cp == 0x0332 || cp == 0x0338) continue;
            if (cp >= 0xFF01 && cp <= 0xFF5E) { sb.append((char) (cp - 0xFF01 + 0x21)); continue; }
            if (cp == 0x3000) { sb.append(' '); continue; }
            String r = rev.get(cp);
            if (r != null) sb.append(r); else sb.appendCodePoint(cp);
        }
        return sb.toString();
    }
}
