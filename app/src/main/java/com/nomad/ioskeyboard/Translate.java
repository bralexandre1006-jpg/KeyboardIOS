package com.nomad.ioskeyboard;

import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.Translation;
import com.google.mlkit.nl.translate.Translator;
import com.google.mlkit.nl.translate.TranslatorOptions;

/** Thin wrapper around ML Kit on-device translation. */
final class Translate {
    interface Callback { void done(String result, String error); }
    interface Picker { String pick(String original, java.util.List<String> candidates); }

    static final String[] CODES = {"en", "he", "tr", "ar", "es", "de", "it", "pt", "ru", "nl", "pl", "ro", "zh", "ja", "ko", "hi", "fr"};
    static final String[] NAMES = {"Anglais", "Hébreu", "Turc", "Arabe", "Espagnol", "Allemand", "Italien", "Portugais", "Russe",
            "Néerlandais", "Polonais", "Roumain", "Chinois", "Japonais", "Coréen", "Hindi", "Français"};

    private static Translator translator;
    private static String key = "";
    private static boolean ready;

    static String name(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return NAMES[i];
        return code;
    }

    static boolean online = true;
    private static final java.util.concurrent.ExecutorService NET = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Online (Google Translate web endpoint) first for better quality, on-device ML Kit as fallback. */
    static void translate(String src, String tgt, String text, Callback cb) {
        if (!online) { translateOffline(src, tgt, text, cb); return; }
        NET.execute(() -> {
            String r = fetchOnline(src, tgt, text);
            if (r != null) cb.done(r, null);
            else translateOffline(src, tgt, text, cb);
        });
    }

    private static String fetchOnline(String src, String tgt, String text) {
        java.net.HttpURLConnection c = null;
        try {
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=" + src + "&tl=" + tgt
                    + "&q=" + java.net.URLEncoder.encode(text, "UTF-8");
            c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            c.setConnectTimeout(2500);
            c.setReadTimeout(3500);
            c.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            org.json.JSONArray parts = new org.json.JSONArray(sb.toString()).getJSONArray(0);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                Object seg = parts.getJSONArray(i).get(0);
                if (seg instanceof String) out.append((String) seg);
            }
            return out.length() > 0 ? out.toString() : null;
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    static synchronized void translateOffline(String src, String tgt, String text, Callback cb) {
        String s = TranslateLanguage.fromLanguageTag(src), t = TranslateLanguage.fromLanguageTag(tgt);
        if (s == null || t == null || s.equals(t)) { cb.done(text, null); return; }
        String k = s + ">" + t;
        if (!k.equals(key) || translator == null) {
            if (translator != null) translator.close();
            translator = Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(s).setTargetLanguage(t).build());
            key = k;
            ready = false;
        }
        final Translator tr = translator;
        if (ready) {
            tr.translate(text).addOnSuccessListener(r -> cb.done(r, null)).addOnFailureListener(e -> cb.done(null, e.getMessage()));
            return;
        }
        tr.downloadModelIfNeeded(new DownloadConditions.Builder().build())
                .addOnSuccessListener(v -> {
                    synchronized (Translate.class) { if (tr == translator) ready = true; }
                    tr.translate(text).addOnSuccessListener(r -> cb.done(r, null)).addOnFailureListener(e -> cb.done(null, e.getMessage()));
                })
                .addOnFailureListener(e -> cb.done(null, "Téléchargement de la langue impossible"));
    }

    static boolean isReady() { return ready; }

    /** Spelling and grammar fix of the whole message (LanguageTool). */
    static void fix(String text, Picker picker, Callback cb) {
        NET.execute(() -> {
            java.net.HttpURLConnection c = null;
            try {
                c = (java.net.HttpURLConnection) new java.net.URL("https://api.languagetool.org/v2/check").openConnection();
                c.setConnectTimeout(4000);
                c.setReadTimeout(8000);
                c.setDoOutput(true);
                c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                String body = "language=auto&preferredVariants=fr-FR,en-US&text=" + java.net.URLEncoder.encode(text, "UTF-8");
                try (java.io.OutputStream o = c.getOutputStream()) { o.write(body.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                if (c.getResponseCode() != 200) { cb.done(null, "Correction impossible"); return; }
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
                    org.json.JSONArray r = x.getJSONArray("replacements");
                    int off = x.getInt("offset"), len = x.getInt("length");
                    if (r.length() == 0 || off < 0 || off + len > limit) continue;
                    java.util.List<String> cands = new java.util.ArrayList<>();
                    for (int j = 0; j < Math.min(6, r.length()); j++) cands.add(r.getJSONObject(j).getString("value"));
                    String pick = picker == null ? cands.get(0) : picker.pick(text.substring(off, off + len), cands);
                    out.replace(off, off + len, pick);
                    limit = off;
                }
                cb.done(out.toString(), null);
            } catch (Exception e) {
                cb.done(null, "Correction impossible (connexion ?)");
            } finally {
                if (c != null) c.disconnect();
            }
        });
    }
}
