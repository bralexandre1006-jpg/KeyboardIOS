package com.nomad.ioskeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PointF;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

class Dictionary {
    private String[] words = new String[0];
    private String[] keys = new String[0];
    private float[] freq = new float[0];
    private java.util.BitSet enOnly;
    private Integer[] sorted = new Integer[0];
    private final Map<String, Integer> exact = new HashMap<>();
    private final Map<String, Integer> byKey = new HashMap<>();
    private final Map<Character, List<Integer>> byFirst = new HashMap<>();
    private final Map<String, Integer> userWords = new HashMap<>();
    private final Map<String, Map<String, Integer>> bigrams = new HashMap<>();
    private final Map<Character, float[]> keyPos = new HashMap<>();
    private final Context ctx;
    private boolean dirty;
    private final float[][] dpBuf = new float[32][32];
    volatile boolean ready;
    boolean lastConfident;
    private List<PointF> touches;
    private Map<Character, PointF> touchCenters;
    private float touchKeyW;
    private boolean useTouches;

    /** Thread-safe correction: returns {correction or null, "1" if confident}. */
    synchronized String[] correctFull(String word, List<PointF> t, Map<Character, PointF> centers, float keyW) {
        setTouches(t, centers, keyW);
        String c = correct(word);
        setTouches(null, null, 0);
        return new String[]{c, lastConfident ? "1" : "0"};
    }

    void setTouches(List<PointF> t, Map<Character, PointF> centers, float keyW) {
        touches = t; touchCenters = centers; touchKeyW = keyW;
    }
    private static final Set<String> SLANG = new HashSet<>(Arrays.asList(
            "slt", "stp", "svp", "mrc", "jsp", "tkt", "lol", "mdr", "ptdr", "xptdr", "wesh", "wsh", "dac", "ok", "oki",
            "okay", "cv", "pk", "pq", "pcq", "bjr", "bsr", "tjr", "tjrs", "vrmt", "jsuis", "chui", "jvais", "jpp", "osef",
            "bg", "frr", "nn", "ouais", "ouai", "bah", "bref", "jpense", "jcrois", "jte", "jtm", "tqt", "deso", "dsl",
            "bcp", "pr", "ds", "qd", "qqn", "qqch", "rdv", "mtn", "auj", "ajd", "tt", "ts", "jsais", "ptn", "oklm", "askip",
            "wtf", "omg", "btw", "idk", "thx", "pls", "plz", "lmao", "brb", "imo", "xd", "hihi", "haha", "hahaha", "ahah",
            "ahahah", "mdrr", "mdrrr", "ah", "oh", "eh", "hein", "bon", "ben", "gg", "wsh", "zebi", "starfoullah", "inchallah"));
    private static final Map<String, String> PHRASES = new HashMap<>();
    static {
        String[] p = {"parceque", "parce que", "quelquechose", "quelque chose", "biensur", "bien sûr", "cava", "ça va",
                "peutetre", "peut-être", "toutafait", "tout à fait", "tantpis", "tant pis", "atout", "à tout",
                "apluss", "à plus", "aplus", "à plus", "ademain", "à demain", "bonnenuit", "bonne nuit", "jtaime", "je t'aime",
                "jtm", "jtm", "audela", "au-delà", "cestca", "c'est ça", "ya", "y a", "ptetre", "peut-être", "aujourdui", "aujourd'hui",
                "aujourdhui", "aujourd'hui", "quoique", "quoique", "dailleurs", "d'ailleurs", "cad", "c.-à-d.", "sil", "s'il", "enfaite", "en fait", "enfete", "en fait", "aparament", "apparemment", "malgres", "malgré"};
        for (int i = 0; i < p.length; i += 2) PHRASES.put(p[i], p[i + 1]);
    }
    private byte[] bloom;
    private boolean latin = true;
    private Set<String> frWords;
    private String lang = "fr_en";
    private int bloomM, bloomK;

    Dictionary(Context c) {
        ctx = c == null ? null : c.getApplicationContext();
    }

    // ---------- Loading ----------

    void load(String lang, String layout) {
        ready = false;
        Map<String, Float> merged = new HashMap<>();
        latin = !lang.equals("tr") && !lang.equals("he");
        if (lang.equals("tr")) read("words_tr.txt", 1f, merged);
        else if (lang.equals("he")) read("words_he.txt", 1f, merged);
        else {
            if (lang.contains("fr")) read("words_fr.txt", 1f, merged);
            frWords = new HashSet<>(merged.keySet());
            if (lang.contains("en")) read("words_en.txt", lang.contains("fr") ? 0.85f : 1f, merged);
        }
        this.lang = lang;
        int n = merged.size();
        String[] w = new String[n];
        String[] k = new String[n];
        float[] f = new float[n];
        int i = 0;
        for (Map.Entry<String, Float> e : merged.entrySet()) {
            w[i] = e.getKey(); k[i] = norm(e.getKey()); f[i] = e.getValue(); i++;
        }
        Integer[] s = new Integer[n];
        for (int j = 0; j < n; j++) s[j] = j;
        Arrays.sort(s, (a, b) -> k[a].compareTo(k[b]));
        exact.clear(); byKey.clear(); byFirst.clear();
        for (int j = 0; j < n; j++) {
            exact.put(w[j], j);
            Integer prev = byKey.get(k[j]);
            if (prev == null || f[prev] < f[j]) byKey.put(k[j], j);
            if (!k[j].isEmpty()) {
                char c = k[j].charAt(0);
                List<Integer> l = byFirst.get(c);
                if (l == null) byFirst.put(c, l = new ArrayList<>());
                l.add(j);
            }
        }
        java.util.BitSet en = new java.util.BitSet(n);
        if (lang.contains("fr") && lang.contains("en") && frWords != null)
            for (int j = 0; j < n; j++) if (!frWords.contains(w[j])) en.set(j);
        enOnly = en;
        frWords = null;
        words = w; keys = k; freq = f; sorted = s;
        loadBloom();
        buildKeyPos(layout);
        loadUser();
        ready = true;
    }

    private void read(String asset, float weight, Map<String, Float> out) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(open(asset), StandardCharsets.UTF_8))) {
            String line;
            double max = -1;
            while ((line = r.readLine()) != null) {
                int t = line.indexOf('\t');
                if (t <= 0) continue;
                String word = line.substring(0, t);
                double count = Double.parseDouble(line.substring(t + 1));
                if (max < 0) max = Math.log(count + 1);
                float score = (float) (Math.log(count + 1) / max) * weight;
                Float old = out.get(word);
                if (old == null || old < score) out.put(word, score);
            }
        } catch (Exception ignored) { }
    }

    private void loadBloom() {
        if (bloom != null) return;
        try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(open("lexicon.bloom")))) {
            int m = in.readInt(), k = in.readInt();
            byte[] b = new byte[m / 8];
            in.readFully(b);
            bloomM = m; bloomK = k; bloom = b;
        } catch (Exception ignored) { }
    }

    private static long fnv(byte[] s, long seed) {
        long h = 0xcbf29ce484222325L ^ seed;
        for (byte b : s) { h ^= (b & 0xff); h *= 0x100000001b3L; }
        return h;
    }

    boolean inLexicon(String lw) {
        byte[] b = bloom;
        if (b == null || !latin) return false;
        byte[] s = lw.getBytes(StandardCharsets.UTF_8);
        long h1 = fnv(s, 0), h2 = fnv(s, 0x9E3779B97F4A7C15L) | 1;
        for (int i = 0; i < bloomK; i++) {
            long idx = Long.remainderUnsigned(h1 + i * h2, bloomM);
            if ((b[(int) (idx >>> 3)] & (1 << (idx & 7))) == 0) return false;
        }
        return true;
    }

    java.io.InputStream open(String asset) throws java.io.IOException {
        return ctx.getAssets().open(asset);
    }

    private void buildKeyPos(String layout) {
        keyPos.clear();
        String[] r;
        float[] off;
        if ("tr".equals(layout)) { r = new String[]{"qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"}; off = new float[]{0, 0.5f, 1.5f}; }
        else if ("he".equals(layout)) { r = new String[]{"קראטוןםפ", "שדגכעיחלךף", "זסבהנמצתץ"}; off = new float[]{0, 0, 0.5f}; }
        else if ("qwerty".equals(layout)) { r = new String[]{"qwertyuiop", "asdfghjkl", "zxcvbnm"}; off = new float[]{0, 0.5f, 1.5f}; }
        else { r = new String[]{"azertyuiop", "qsdfghjklm", "wxcvbn"}; off = new float[]{0, 0, 1.5f}; }
        for (int i = 0; i < r.length; i++)
            for (int j = 0; j < r[i].length(); j++) keyPos.put(r[i].charAt(j), new float[]{j + off[i], i});
    }

    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()];
    }

    static String norm(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            switch (c) {
                case 'à': case 'â': case 'ä': case 'á': case 'ã': case 'å': case 'ā': b.append('a'); break;
                case 'ç': case 'ć': case 'č': b.append('c'); break;
                case 'é': case 'è': case 'ê': case 'ë': case 'ē': case 'ė': case 'ę': b.append('e'); break;
                case 'î': case 'ï': case 'í': case 'ì': case 'ī': case 'į': b.append('i'); break;
                case 'ô': case 'ö': case 'ó': case 'ò': case 'õ': case 'ø': case 'ō': b.append('o'); break;
                case 'ù': case 'û': case 'ü': case 'ú': case 'ū': b.append('u'); break;
                case 'ÿ': b.append('y'); break;
                case 'ş': b.append('s'); break;
                case 'ğ': b.append('g'); break;
                case 'ı': b.append('i'); break;
                case 'ם': b.append('מ'); break;
                case 'ן': b.append('נ'); break;
                case 'ץ': b.append('צ'); break;
                case 'ף': b.append('פ'); break;
                case 'ך': b.append('כ'); break;
                case 'ñ': case 'ń': b.append('n'); break;
                case 'œ': b.append("oe"); break;
                case 'æ': b.append("ae"); break;
                case '\'': case '’': case '-': break;
                default: b.append(c);
            }
        }
        return b.toString();
    }

    // ---------- Queries ----------

    /** Typing distance (adjacent keys, swapped letters, doubled letters are cheap). */
    synchronized float typoDist(String a, String b) {
        useTouches = false;
        String x = norm(a), y = norm(b);
        if (x.length() > 31 || y.length() > 31) return lev(x, y);
        return distance(x, y, 99f);
    }

    synchronized float freqOf(String w) {
        Integer i = exact.get(w.toLowerCase().replace('’', '\''));
        return i == null ? -1f : freq[i];
    }

    synchronized boolean isValid(String w) {
        String l = w.toLowerCase().replace('’', '\'');
        return SLANG.contains(l) || exact.containsKey(l) || userKnown(l) || inLexicon(l);
    }

    synchronized List<String> complete(String prefix, int n) {
        List<String> out = new ArrayList<>();
        if (!ready || prefix.isEmpty()) return out;
        String kp = norm(prefix);
        String lp = prefix.toLowerCase();
        int lo = 0, hi = sorted.length;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (keys[sorted[m]].compareTo(kp) < 0) lo = m + 1; else hi = m;
        }
        List<Integer> cand = new ArrayList<>();
        for (int i = lo; i < sorted.length && i < lo + 30000; i++) {
            int idx = sorted[i];
            if (!keys[idx].startsWith(kp)) break;
            if (words[idx].equals(lp)) continue;
            cand.add(idx);
        }
        Collections.sort(cand, (a, b) -> Float.compare(score(b, kp), score(a, kp)));
        Set<String> seen = new HashSet<>();
        Set<String> seenKeys = new HashSet<>();
        for (Map.Entry<String, Integer> e : userWords.entrySet())
            if (e.getValue() >= 2 && norm(e.getKey()).startsWith(kp) && !e.getKey().equals(lp) && seen.add(e.getKey())) out.add(e.getKey());
        if (out.size() > 1) out = new ArrayList<>(out.subList(0, 1));
        for (int idx : cand) {
            if (out.size() >= n) break;
            if (seenKeys.add(keys[idx]) && seen.add(words[idx])) out.add(words[idx]);
        }
        return out;
    }

    /** Probability of each next letter after the given prefix (for adaptive touch targets). */
    synchronized Map<Character, Float> nextLetterProbs(String prefix) {
        if (!ready) return null;
        String kp = norm(prefix);
        int lo = 0, hi = sorted.length;
        while (lo < hi) {
            int m = (lo + hi) >>> 1;
            if (keys[sorted[m]].compareTo(kp) < 0) lo = m + 1; else hi = m;
        }
        Map<Character, Float> out = new HashMap<>();
        float sum = 0;
        for (int i = lo; i < sorted.length && i < lo + 20000; i++) {
            String k = keys[sorted[i]];
            if (!k.startsWith(kp)) break;
            if (k.length() <= kp.length()) continue;
            float w = (float) Math.exp(freq[sorted[i]] * 7);
            char c = k.charAt(kp.length());
            Float o = out.get(c);
            out.put(c, o == null ? w : o + w);
            sum += w;
        }
        if (sum <= 0) return null;
        for (Map.Entry<Character, Float> e : out.entrySet()) e.setValue(e.getValue() / sum);
        return out;
    }

    private float score(int idx, String kp) {
        float s = freq[idx];
        if (keys[idx].equals(kp)) s += 0.3f;
        s -= (keys[idx].length() - kp.length()) * 0.012f;
        return s;
    }

    /** Returns a correction for an unknown word, or null. */
    synchronized String correct(String word) {
        lastConfident = true;
        if (!ready || word.length() < 2) return null;
        for (int i = 0; i < word.length(); i++) if (Character.isDigit(word.charAt(i))) return null;
        String k = norm(word);
        String lw = word.toLowerCase().replace('’', '\'');
        if (SLANG.contains(lw) || userKnown(lw)) return null;
        String phrase = PHRASES.get(k);
        if (phrase != null && !phrase.equals(lw)) return phrase;
        int ap0 = Math.max(lw.lastIndexOf('\''), lw.lastIndexOf('’'));
        if (ap0 > 0 && ap0 < lw.length() - 1 && java.util.Arrays.asList("c", "d", "j", "l", "m", "n", "s", "t", "qu", "jusqu", "lorsqu", "puisqu")
                .contains(lw.substring(0, ap0)) && isValid(lw.substring(ap0 + 1))) return null;
        Integer direct = byKey.get(k);
        Integer self = exact.get(lw);
        if (direct != null && !words[direct].equals(lw)
                && (self == null ? (!inLexicon(lw) || freq[direct] > 0.3f) : freq[direct] > freq[self] + (enOnly != null && enOnly.get(self) ? 0.3f : 0.1f))) return words[direct];
        int apo = Math.max(word.lastIndexOf('\''), word.lastIndexOf('’'));
        String headL = apo > 0 ? lw.substring(0, apo) : "";
        boolean elisionHead = apo > 0 && java.util.Arrays.asList("c", "d", "j", "l", "m", "n", "s", "t", "qu", "jusqu", "lorsqu", "puisqu", "quoiqu", "presqu", "aujourd").contains(headL);
        if (apo > 0 && apo < word.length() - 1 && elisionHead) {
            if (isValid(word)) return null;
            String c = correct(word.substring(apo + 1));
            return c == null ? null : word.substring(0, apo + 1) + c;
        }
        boolean bloomOnly = false;
        if (isValid(word)) {
            if (exact.containsKey(lw) || !latin || word.length() > 7) return null;
            bloomOnly = true;
        }
        String el = bloomOnly ? null : elide(lw);
        boolean vowel = false;
        for (int i = 0; i < k.length(); i++) if ("aeiouy".indexOf(k.charAt(i)) >= 0) vowel = true;
        useTouches = touches != null && touchCenters != null && !touchCenters.isEmpty() && touches.size() == k.length() && touchKeyW > 0;
        int len = k.length();
        float max = len <= 2 ? 0.7f : len <= 4 ? 1.05f : len <= 7 ? 1.6f : Math.max(2.1f, len * 0.3f);
        char first = k.charAt(0);
        char second = len > 1 ? k.charAt(1) : 0;
        int best = -1;
        float bestScore = Float.MAX_VALUE, secondScore = Float.MAX_VALUE;
        for (Map.Entry<Character, List<Integer>> e : byFirst.entrySet()) {
            char fc = e.getKey();
            boolean firstOk = fc == first || adjacency(fc, first) <= 0.65f;
            boolean swapOk = fc == second;
            for (int idx : e.getValue()) {
                String cand = keys[idx];
                if (Math.abs(cand.length() - len) > 1 + (len > 6 ? 1 : 0)) continue;
                if (!firstOk && !(cand.length() > 1 && cand.charAt(1) == first) && !(swapOk && cand.length() > 1 && cand.charAt(1) == first)) continue;
                float dist = distance(k, cand, max);
                if (dist > max) continue;
                float sc = dist - freq[idx] * 1.2f + (enOnly != null && enOnly.get(idx) ? 0.3f : 0f);
                if (sc < bestScore) {
                    if (best < 0 || !keys[best].equals(cand)) secondScore = bestScore;
                    bestScore = sc; best = idx;
                }
                else if (sc < secondScore && !keys[idx].equals(keys[best])) secondScore = sc;
            }
        }
        float bd = best < 0 ? Float.MAX_VALUE : distance(k, keys[best], max);
        if (el != null) {
            Integer er = byKey.get(norm(el.substring(el.indexOf('\'') + 1)));
            if (!(bd <= 0.5f && er != null && freq[best] >= Math.min(0.55f, freq[er] - 0.05f))) { lastConfident = true; return el; }
        }
        if (bloomOnly) {
            lastConfident = best >= 0 && bd <= 0.6f && freq[best] >= 0.5f && secondScore - bestScore > 0.12f && keys[best].length() >= len;
            return lastConfident ? words[best] : null;
        }
        String split = k.equals(lw.replace("'", "").replace("’", "").replace("-", "")) ? split(lw) : null;
        if (best < 0) { if (split != null) lastConfident = true; return split; }
        boolean clear = secondScore - bestScore > 0.12f;
        if (len <= 3) {
            lastConfident = secondScore - bestScore > 0.005f && bd <= 0.6f && freq[best] >= 0.6f && keys[best].length() == len
                    && Character.isLetter(words[best].charAt(words[best].length() - 1))
                    && !(enOnly != null && enOnly.get(best));
            return words[best];
        }
        lastConfident = (vowel || bd <= 0.6f) && len >= 4 && clear && (bd <= 0.6f || (bd <= 1.05f && freq[best] >= 0.4f)
                || (bd <= 1.6f && len >= 7 && freq[best] >= 0.4f) || (len >= 9 && bd <= len * 0.3f && freq[best] >= 0.3f));
        if (!lastConfident && split != null) { lastConfident = true; return split; }
        return words[best];
    }

    /** Up to n distinct close words for a misspelled word, best first. */
    synchronized List<String> similar(String word, int n) {
        List<String> out = new ArrayList<>();
        if (!ready || word.length() < 2) return out;
        String first = correct(word);
        if (first != null) out.add(first);
        String k = norm(word);
        int len = k.length();
        float max = len <= 4 ? 1.1f : len <= 7 ? 1.7f : Math.max(2.2f, len * 0.3f);
        useTouches = false;
        List<float[]> sc = new ArrayList<>();
        for (List<Integer> l : byFirst.values())
            for (int idx : l) {
                String cand = keys[idx];
                if (Math.abs(cand.length() - len) > 2) continue;
                if (cand.charAt(0) != k.charAt(0) && adjacency(cand.charAt(0), k.charAt(0)) > 0.65f
                        && !(len > 1 && cand.length() > 1 && cand.charAt(1) == k.charAt(0))) continue;
                float d = distance(k, cand, max);
                if (d > max) continue;
                sc.add(new float[]{d - freq[idx] * 1.2f + (enOnly != null && enOnly.get(idx) ? 0.3f : 0f), idx});
            }
        Collections.sort(sc, (a, b) -> Float.compare(a[0], b[0]));
        Set<String> seen = new HashSet<>();
        for (String o : out) seen.add(norm(o));
        for (float[] f : sc) {
            if (out.size() >= n) break;
            int idx = (int) f[1];
            if (seen.add(keys[idx])) out.add(words[idx]);
        }
        return out;
    }

    private String split(String lw) {
        if (lw.length() < 6) return null;
        String best = null;
        float bestF = 0;
        for (int i = 2; i <= lw.length() - 2; i++) {
            Integer a = exact.get(lw.substring(0, i)), b = byKey.get(norm(lw.substring(i)));
            if (a == null || b == null) continue;
            float f = Math.min(freq[a], freq[b]);
            if (f > 0.62f && f > bestF) { bestF = f; best = words[a] + " " + words[b]; }
        }
        return best;
    }

    private String elide(String lw) {
        for (String h : new String[]{"qu", "j", "l", "d", "n", "m", "t", "s", "c"}) {
            if (!lw.startsWith(h) || lw.length() < h.length() + 3) continue;
            String rest = lw.substring(h.length());
            char v = Dictionary.norm(rest.substring(0, 1)).charAt(0);
            if ("aeiouyh".indexOf(v) < 0) continue;
            Integer r = byKey.get(norm(rest));
            if (r != null && freq[r] > 0.35f) return h + "'" + words[r];
        }
        return null;
    }

    private float touchCost(int i, char typed, char cand) {
        if (typed == cand) return 0;
        PointF c = touchCenters.get(cand), t = touches.get(i);
        if (c == null) return adjacency(typed, cand);
        float dist = (float) Math.hypot(t.x - c.x, (t.y - c.y) * 0.8f) / touchKeyW;
        return Math.max(0.15f, Math.min(1f, 0.6f * dist - 0.05f));
    }

    private float adjacency(char a, char b) {
        if (a == b) return 0;
        float[] pa = keyPos.get(a), pb = keyPos.get(b);
        if (pa == null || pb == null) return 1f;
        double dist = Math.hypot(pa[0] - pb[0], pa[1] - pb[1]);
        return dist < 1.3 ? 0.55f : 1f;
    }

    private float distance(String a, String b, float max) {
        int n = a.length(), m = b.length();
        if (n > 31 || m > 31) return Float.MAX_VALUE;
        float[][] dp = dpBuf;
        for (int i = 0; i <= n; i++) dp[i][0] = i;
        for (int j = 0; j <= m; j++) dp[0][j] = j;
        for (int i = 1; i <= n; i++) {
            float rowMin = Float.MAX_VALUE;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                char cb = b.charAt(j - 1);
                float sub = dp[i - 1][j - 1] + (useTouches ? touchCost(i - 1, ca, cb) : adjacency(ca, cb));
                float del = dp[i - 1][j] + (i > 1 && a.charAt(i - 2) == ca ? 0.45f : 1f);
                float ins = dp[i][j - 1] + (j > 1 && b.charAt(j - 2) == cb ? 0.45f
                        : (i == n && j == m && "stex".indexOf(cb) >= 0) ? 0.5f : "aeiou".indexOf(cb) >= 0 ? 0.75f : 1f);
                float v = Math.min(sub, Math.min(del, ins));
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == cb) v = Math.min(v, dp[i - 2][j - 2] + 0.6f);
                dp[i][j] = v;
                if (v < rowMin) rowMin = v;
            }
            if (rowMin > max) return Float.MAX_VALUE;
        }
        return dp[n][m];
    }

    // ---------- Gesture typing ----------

    synchronized List<String> decodeGesture(List<PointF> pts, Map<Character, PointF> centers, float keyW) {
        List<String> out = new ArrayList<>();
        if (!ready || pts.size() < 2 || centers.isEmpty()) return out;
        final int N = 48;
        PointF[] user = resample(pts, N);
        PointF s = user[0], e = user[N - 1];
        Set<Character> startSet = near(s, centers, keyW * 1.1f);
        Set<Character> endSet = near(e, centers, keyW * 1.1f);
        float userLen = pathLength(pts);
        List<float[]> scored = new ArrayList<>();
        List<String> cand = new ArrayList<>();
        for (char c : startSet) {
            List<Integer> l = byFirst.get(c);
            if (l == null) continue;
            for (int idx : l) {
                String k = keys[idx];
                if (k.length() < 2 || !endSet.contains(k.charAt(k.length() - 1))) continue;
                List<PointF> ideal = new ArrayList<>();
                char prev = 0;
                boolean ok = true;
                for (int i = 0; i < k.length(); i++) {
                    char ch = k.charAt(i);
                    if (ch == prev) continue;
                    PointF p = centers.get(ch);
                    if (p == null) { ok = false; break; }
                    ideal.add(p);
                    prev = ch;
                }
                if (!ok || ideal.size() < 2) continue;
                float il = pathLength(ideal);
                if (il > userLen * 1.9f + keyW || il < userLen * 0.35f - keyW) continue;
                if (!lettersNearPath(ideal, user, keyW * 1.25f)) continue;
                PointF[] ip = resample(ideal, N);
                float dist = 0;
                for (int i = 0; i < N; i++) dist += Math.hypot(ip[i].x - user[i].x, ip[i].y - user[i].y);
                dist /= N * keyW;
                float sc = dist - freq[idx] * 0.55f;
                scored.add(new float[]{sc, idx});
            }
        }
        Collections.sort(scored, (a, b) -> Float.compare(a[0], b[0]));
        Set<String> seen = new HashSet<>();
        for (float[] f : scored) {
            String w = words[(int) f[1]];
            if (seen.add(w)) cand.add(w);
            if (cand.size() >= 4) break;
        }
        return cand;
    }

    private static Set<Character> near(PointF p, Map<Character, PointF> centers, float r) {
        Set<Character> s = new HashSet<>();
        char best = 0;
        double bd = Double.MAX_VALUE;
        for (Map.Entry<Character, PointF> e : centers.entrySet()) {
            double dd = Math.hypot(e.getValue().x - p.x, e.getValue().y - p.y);
            if (dd < r) s.add(e.getKey());
            if (dd < bd) { bd = dd; best = e.getKey(); }
        }
        if (best != 0) s.add(best);
        return s;
    }

    private static boolean lettersNearPath(List<PointF> letters, PointF[] path, float r) {
        for (PointF l : letters) {
            boolean hit = false;
            for (PointF p : path) if (Math.hypot(p.x - l.x, p.y - l.y) < r) { hit = true; break; }
            if (!hit) return false;
        }
        return true;
    }

    private static float pathLength(List<PointF> p) {
        float l = 0;
        for (int i = 1; i < p.size(); i++) l += Math.hypot(p.get(i).x - p.get(i - 1).x, p.get(i).y - p.get(i - 1).y);
        return l;
    }

    private static PointF[] resample(List<PointF> p, int n) {
        PointF[] out = new PointF[n];
        float total = pathLength(p);
        if (total == 0) {
            for (int i = 0; i < n; i++) out[i] = new PointF(p.get(0).x, p.get(0).y);
            return out;
        }
        float step = total / (n - 1);
        out[0] = new PointF(p.get(0).x, p.get(0).y);
        int k = 1;
        float acc = 0;
        PointF prev = p.get(0);
        for (int i = 1; i < p.size() && k < n; i++) {
            PointF cur = p.get(i);
            float seg = (float) Math.hypot(cur.x - prev.x, cur.y - prev.y);
            while (acc + seg >= step && k < n) {
                float t = (step - acc) / seg;
                PointF np = new PointF(prev.x + t * (cur.x - prev.x), prev.y + t * (cur.y - prev.y));
                out[k++] = np;
                seg -= step - acc;
                prev = np;
                acc = 0;
            }
            acc += seg;
            prev = cur;
        }
        PointF last = p.get(p.size() - 1);
        while (k < n) out[k++] = new PointF(last.x, last.y);
        return out;
    }

    // ---------- Learning ----------

    synchronized void learn(String prev, String word) {
        if (word == null || word.isEmpty()) return;
        String w = word.toLowerCase().replace('’', '\'');
        if (!exact.containsKey(w) && !inLexicon(w) && !userKnown(w)) return;
        if (prev != null && !prev.isEmpty()) {
            String p = prev.toLowerCase().replace('’', '\'');
            Map<String, Integer> m = bigrams.get(p);
            if (m == null) {
                if (bigrams.size() > 2500) return;
                bigrams.put(p, m = new HashMap<>());
            }
            Integer c = m.get(w);
            m.put(w, c == null ? 1 : c + 1);
        }
        dirty = true;
    }

    private boolean userKnown(String w) {
        Integer c = userWords.get(w);
        return c != null && c >= 3;
    }

    synchronized void addWord(String word) {
        String w = word.toLowerCase().replace('’', '\'');
        Integer c = userWords.get(w);
        userWords.put(w, Math.max(5, c == null ? 5 : c + 1));
        dirty = true;
    }

    private static final Map<String, String[]> NEXT = new HashMap<>();
    static {
        String[] d = {
                "je", "suis|vais|pense|sais|veux|peux|t'aime|crois", "j'ai", "pas|vu|fait|dit|besoin|envie|faim",
                "tu", "es|as|veux|peux|vas|fais|sais|viens", "il", "y|est|a|faut|va|fait", "elle", "est|a|va|fait",
                "on", "va|se|peut|est|a|fait", "nous", "sommes|avons|allons|pouvons", "vous", "êtes|avez|allez|pouvez",
                "ils", "sont|ont|vont|font", "c'est", "pas|bon|vrai|ça|quoi|trop|bien", "ce", "que|qui|soir|matin|n'est",
                "ça", "va|fait|marche|me|te", "est-ce", "que|qu'il|qu'on|que tu", "merci", "beaucoup|bien|à|pour",
                "bonne", "nuit|journée|soirée|chance|année", "bon", "courage|appétit|week-end|anniversaire",
                "à", "demain|plus|tout|bientôt|la|toi", "de", "la|rien|toute|mon|ton", "pour", "toi|moi|le|la|ça|que",
                "dans", "le|la|les|un|une", "avec", "toi|moi|lui|elle|eux", "je suis", "en|à|là|pas|désolé",
                "tu es", "où|là|sûr|chez", "comment", "ça|tu|vas-tu|allez-vous", "quoi", "de|neuf", "très", "bien|bon|beau",
                "pas", "de|du|mal|encore|grave", "t'es", "où|sûr|là|chez", "il y", "a", "y", "a|aller", "tout", "le|de|à|va|ça",
                "rien", "de|à", "vas", "bien|voir", "je vais", "bien|te|le|y|faire", "on se", "voit|capte|parle",
                "i", "am|have|will|don't|think|love", "you", "are|can|have|know|want", "it's", "a|not|ok|fine",
                "bir", "şey|gün|kere", "ben", "de|bir|seni|çok", "çok", "güzel|iyi|teşekkürler", "nasıl", "sın|gidiyor",
                "אני", "לא|רוצה|יודע|אוהב", "זה", "לא|היה|בסדר", "מה", "שלומך|קורה|אתה"};
        for (int i = 0; i < d.length; i += 2) NEXT.put(d[i], d[i + 1].split("\\|"));
    }

    synchronized List<String> predict(String prev, int n) {
        List<String> out = new ArrayList<>();
        if (prev == null || prev.isEmpty()) return out;
        String pk = prev.toLowerCase().replace('’', '\'');
        Map<String, Integer> m = bigrams.get(pk);
        if (m == null) {
            String[] b = NEXT.get(pk);
            if (b != null) for (String x : b) { if (out.size() >= n) break; out.add(x); }
            return out;
        }
        List<Map.Entry<String, Integer>> l = new ArrayList<>(m.entrySet());
        Collections.sort(l, (a, b) -> b.getValue() - a.getValue());
        for (Map.Entry<String, Integer> e : l) {
            if (out.size() >= n) break;
            out.add(e.getKey());
        }
        String[] b = NEXT.get(pk);
        if (b != null) for (String x : b) { if (out.size() >= n) break; if (!out.contains(x)) out.add(x); }
        return out;
    }

    private SharedPreferences store() {
        return ctx.getSharedPreferences("learned", Context.MODE_PRIVATE);
    }

    private void loadUser() {
        userWords.clear();
        bigrams.clear();
        if (ctx == null) return;
        SharedPreferences p = store();
        if (!p.getBoolean("v2", false)) p.edit().clear().putBoolean("v2", true).apply();
        for (String line : p.getString("words", "").split("\n")) {
            int t = line.indexOf('\t');
            if (t > 0) userWords.put(line.substring(0, t), Integer.parseInt(line.substring(t + 1)));
        }
        for (String line : p.getString("bigrams", "").split("\n")) {
            String[] f = line.split("\t");
            if (f.length != 3) continue;
            Map<String, Integer> m = bigrams.get(f[0]);
            if (m == null) bigrams.put(f[0], m = new HashMap<>());
            m.put(f[1], Integer.parseInt(f[2]));
        }
    }

    synchronized void save() {
        if (!dirty) return;
        dirty = false;
        StringBuilder w = new StringBuilder();
        for (Map.Entry<String, Integer> e : userWords.entrySet()) w.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Map<String, Integer>> e : bigrams.entrySet())
            for (Map.Entry<String, Integer> f : e.getValue().entrySet())
                b.append(e.getKey()).append('\t').append(f.getKey()).append('\t').append(f.getValue()).append('\n');
        store().edit().putString("words", w.toString()).putString("bigrams", b.toString()).apply();
    }

    static void clearLearned(Context c) {
        c.getSharedPreferences("learned", Context.MODE_PRIVATE).edit().clear().apply();
    }
}
