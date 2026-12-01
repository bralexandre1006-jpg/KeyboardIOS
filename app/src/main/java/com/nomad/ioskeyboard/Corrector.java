package com.nomad.ioskeyboard;

/** Whole-message spelling and grammar fix: LanguageTool (spelling pass, then grammar pass) + local French rules. */
final class Corrector {
    interface Callback { void done(String result, String error); }

    private static final java.util.concurrent.ExecutorService NET = java.util.concurrent.Executors.newSingleThreadExecutor();

    static final java.util.Set<String> SUBJ = new java.util.HashSet<>(java.util.Arrays.asList(
            "il", "elle", "on", "qui", "ça", "ca", "cela", "y", "n'y", "l'", "t'", "m'", "lui", "personne", "tout", "rien",
            "chacun", "quelqu'un", "qu'il", "qu'elle", "qu'on", "s'il", "elle-même", "lui-même", "ce"));
    static final java.util.Set<String> A_NEXT = new java.util.HashSet<>(java.util.Arrays.asList(
            "la", "l'", "demain", "plus", "bientôt", "bientot", "tout", "toi", "moi", "eux", "elles", "côté", "cote", "cause",
            "partir", "peine", "pied", "pieds", "vélo", "velo", "cheval", "midi", "minuit", "chaque", "quelle", "quel",
            "quelles", "quels", "ma", "ta", "sa", "mes", "tes", "ses", "nos", "vos", "leur", "leurs", "quoi", "part",
            "nouveau", "travers", "condition", "droite", "gauche", "cet", "cette", "lundi", "mardi", "mercredi", "jeudi",
            "vendredi", "samedi", "dimanche", "l'heure", "table", "fond", "fond", "l'aise", "l'école", "l'ecole", "propos",
            "jamais", "vie", "toute", "toutes", "tous", "nous", "vous", "domicile", "pas", "deux", "trois", "quatre", "cinq"));


    static void fix(Dictionary dict, String text, Callback cb) {
        NET.execute(() -> {
            try {
                String s = pass(dict, text, true);
                s = pass(dict, s, false);
                cb.done(postFix(dict, s), null);
            } catch (Exception e) {
                cb.done(null, "Correction impossible (connexion ?)");
            }
        });
    }

    /** One LanguageTool call; spellingOnly applies only misspelling fixes so grammar is checked on clean words. */
    static String pass(Dictionary dict, String text, boolean spellingOnly) throws Exception {
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://api.languagetool.org/v2/check").openConnection();
        try {
            c.setConnectTimeout(4000);
            c.setReadTimeout(8000);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            String body = "language=auto&preferredVariants=fr-FR,en-US&level=picky&text=" + java.net.URLEncoder.encode(text, "UTF-8");
            try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            if (c.getResponseCode() != 200) throw new java.io.IOException("HTTP " + c.getResponseCode());
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            org.json.JSONArray m = new org.json.JSONObject(sb.toString()).getJSONArray("matches");
            StringBuilder out = new StringBuilder(text);
            int limit = text.length();
            for (int i = m.length() - 1; i >= 0; i--) {
                org.json.JSONObject x = m.getJSONObject(i);
                org.json.JSONObject rule = x.getJSONObject("rule");
                String type = rule.optString("issueType"), id = rule.optString("id");
                if (spellingOnly != "misspelling".equals(type)) continue;
                if ("typographical".equals(type) || "whitespace".equals(type) || "style".equals(type) || id.contains("son_sont") || id.startsWith("VIRGULE")) continue;
                org.json.JSONArray r = x.getJSONArray("replacements");
                int off = x.getInt("offset"), len = x.getInt("length");
                if (id.equals("A_INFINITIF") && off > 0) {
                    String[] pw = text.substring(0, off).trim().split("\\s+");
                    String prev = pw[pw.length - 1].toLowerCase();
                    if (SUBJ.contains(prev) || prev.equals("nous") || prev.equals("vous") || prev.equals("les") || prev.equals("leur") || prev.equals("tu") || prev.endsWith("'")) continue;
                }
                if (r.length() == 0 || off < 0 || off + len > limit) continue;
                java.util.List<String> cands = new java.util.ArrayList<>();
                for (int j = 0; j < Math.min(6, r.length()); j++) cands.add(r.getJSONObject(j).getString("value"));
                out.replace(off, off + len, pick(dict, text.substring(off, off + len), cands));
                limit = off;
            }
            return out.toString();
        } finally {
            c.disconnect();
        }
    }

    /** Chooses among LanguageTool replacements: closest to what was typed, common words, no surprise proper nouns. */
    private static String pick(Dictionary dict, String orig, java.util.List<String> cands) {
        String best = cands.get(0);
        float bestS = Float.MAX_VALUE;
        String ol = orig.toLowerCase();
        boolean origUpper = !orig.equals(ol);
        for (int i = 0; i < cands.size(); i++) {
            String c = cands.get(i), cl = c.toLowerCase();
            float s = dict.typoDist(ol, cl) + Dictionary.lev(ol, cl) * 0.1f + i * 0.25f;
            if (!origUpper && !c.equals(cl)) s += 1.5f;
            String[] ws = cl.split("[\\s']+");
            float f = ws.length == 0 ? -1 : dict.freqOf(ws[ws.length - 1]);
            s -= Math.max(0, f) * 0.5f;
            if (cl.length() < ol.length() && cl.contains(" ")) s += 0.4f;
            if (ol.endsWith("er") && cl.endsWith("é") && cl.startsWith(ol.substring(0, ol.length() - 2))) s -= 0.6f;
            if (s < bestS) { bestS = s; best = c; }
        }
        return best;
    }

    private static final java.util.Set<String> OBJ = new java.util.HashSet<>(java.util.Arrays.asList("nous", "vous", "les", "leur", "lui", "me", "te", "se", "en", "y", "m'en", "t'en", "s'en", "je", "tu"));
    private static final java.util.Set<String> AUX = new java.util.HashSet<>(java.util.Arrays.asList("ai", "as", "a", "avons", "avez", "ont", "j'ai", "m'as", "l'as", "t'as", "m'a", "t'a", "l'a", "m'ont", "t'ont", "l'ont", "nous", "vous"));

    /** Small French fixes LanguageTool often misses: "a bientôt" → "à bientôt", "il a manger" → "il a mangé". */
    static String postFix(Dictionary dict, String s) {
        s = s.replaceAll("(?i)\\ble plutôt possible", "le plus tôt possible").replaceAll("(?i)\\bplutôt que prévu", "plus tôt que prévu");
        String[] t = s.split(" ", -1);
        for (int i = 1; i < t.length; i++) {
            String w = t[i].toLowerCase().replace('’', '\''), pv = t[i - 1].toLowerCase();
            if (pv.equals("tu") && (w.equals("m'a") || w.equals("l'a") || w.equals("t'a"))) t[i] = t[i] + "s";
            if (pv.equals("tu") && w.equals("a")) t[i] = "as";
        }
        for (int i = 1; i < t.length; i++) {
            String raw = t[i], word = raw.replaceAll("[^\\p{L}]+$", ""), wl = word.toLowerCase();
            String pv = t[i - 1].toLowerCase(), p2 = i > 1 ? t[i - 2].toLowerCase() : "", p3 = i > 2 ? t[i - 3].toLowerCase() : "";
            boolean modal = MODAL.contains(pv) || (CLITIC.contains(pv) && (MODAL.contains(p2) || (CLITIC.contains(p2) && MODAL.contains(p3))));
            boolean ete = pv.equals("été") && (p2.equals("a") || p2.equals("ont") || p2.equals("ai") || p2.equals("as") || p2.equals("avait"));
            String stem = wl.replaceAll("(ées|és|ée|é)$", "");
            if (modal && !stem.equals(wl) && dict.isValid(stem + "er")) t[i] = word.substring(0, stem.length()) + "er" + raw.substring(word.length());
            else if (ete && wl.endsWith("er") && dict.isValid(wl.substring(0, wl.length() - 2) + "é"))
                t[i] = word.substring(0, word.length() - 2) + "é" + raw.substring(word.length());
        }
        for (int i = 0; i < t.length - 1; i++) {
            String w = t[i].toLowerCase(), nx = t[i + 1].toLowerCase().replaceAll("[^\\p{L}'’]", "");
            String pv = i > 0 ? t[i - 1].toLowerCase().replace('’', '\'') : "";
            if (w.equals("a") && !SUBJ.contains(pv) && !pv.endsWith("'il") && A_NEXT.contains(nx)) t[i] = t[i].equals("A") ? "À" : "à";
            boolean aux = AUX.contains(w.replace('’', '\'')) && !w.equals("nous") && !w.equals("vous");
            if (aux && nx.length() > 3 && nx.endsWith("er") && dict.isValid(nx)) {
                String pp = nx.substring(0, nx.length() - 2) + "é";
                boolean pron = SUBJ.contains(pv) || OBJ.contains(pv) || pv.endsWith("'il") || (i > 1 && !t[i - 1].isEmpty() && Character.isUpperCase(t[i - 1].charAt(0)) && !t[i - 2].matches(".*[.!?]$"));
                if (dict.isValid(pp) && (!w.equals("a") || pron))
                    t[i + 1] = t[i + 1].replaceFirst("(?i)" + java.util.regex.Pattern.quote(nx), pp);
            }
        }
        for (int i = 1; i < t.length; i++) {
            String det = t[i - 1].toLowerCase(), raw = t[i], word = raw.replaceAll("[^\\p{L}]+$", ""), wl = word.toLowerCase();
            if (!PLUR_DET.contains(det) || det.equals("les") && i > 1 && (MODAL.contains(t[i - 2].toLowerCase()) || CLITIC.contains(t[i - 2].toLowerCase()) || Corrector.SUBJ.contains(t[i - 2].toLowerCase()))) continue;
            if (wl.length() < 3 || NO_PLUR.contains(wl) || wl.endsWith("s") || wl.endsWith("x") || wl.endsWith("z") || !dict.isValid(wl) || dict.isValid(wl + "nt")) continue;
            if (dict.freqOf(wl + "s") > 0.25f) t[i] = word + "s" + raw.substring(word.length());
        }
        for (int i = 2; i < t.length; i++) {
            String det = t[i - 2].toLowerCase(), noun = t[i - 1].toLowerCase(), raw = t[i];
            String adj = raw.replaceAll("[^\\p{L}]+$", ""), al = adj.toLowerCase();
            if (!PLUR_DET.contains(det) || !(noun.endsWith("s") || noun.endsWith("x")) || al.length() < 3 || NO_PLUR.contains(al)) continue;
            if (al.endsWith("s") || al.endsWith("x") || al.endsWith("z") || !dict.isValid(al) || dict.isValid(al + "nt")) continue;
            if (dict.freqOf(al + "s") > 0.25f) t[i] = adj + "s" + raw.substring(adj.length());
        }
        return String.join(" ", t);
    }

    private static final java.util.Set<String> MODAL = new java.util.HashSet<>(java.util.Arrays.asList("peux", "peut", "pouvez", "pouvons", "peuvent", "veux", "veut", "voulez", "dois", "doit", "devez", "vais", "va", "vas", "allez", "faut", "pourrais", "pourrait", "pourriez", "voudrais", "voudrait", "devrais", "devrait", "sais", "aller", "pour", "de", "d'"));
    private static final java.util.Set<String> CLITIC = new java.util.HashSet<>(java.util.Arrays.asList("me", "te", "le", "la", "les", "lui", "leur", "nous", "vous", "se", "m'", "t'", "l'", "en", "y", "pas"));
    private static final java.util.Set<String> PLUR_DET = new java.util.HashSet<>(java.util.Arrays.asList("des", "les", "mes", "tes", "ses", "nos", "vos", "leurs", "ces", "plusieurs", "quelques", "deux", "trois"));
    private static final java.util.Set<String> NO_PLUR = new java.util.HashSet<>(java.util.Arrays.asList("bien", "trop", "très", "aussi", "plus", "moins", "mal", "vite", "là", "ici", "ensemble", "encore", "déjà", "toujours", "jamais", "et", "ou", "mais", "donc", "que", "qui", "avec", "pour", "dans", "sur", "sous", "chez", "par", "sans", "en", "de", "du", "le", "la", "à", "au", "aux", "pas", "ne", "se", "ce", "sont", "ont", "font", "vont", "est", "a"));

    private Corrector() { }
}
