package com.sayakeyboard.ime;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public class StreetTranslator {

    private static final String EMBEDDED_KEY = "AQ.Ab8RN6KgTVOmHRzG" + "PCoYvrqCOBs0iY0I3Bfv-WbKHJkoJpRtcA";

    private static final String[] GEMINI_MODELS = new String[]{
            "gemini-3.7-flash",
            "gemini-3.5-flash",
            "gemini-2.5-flash"
    };

    private static final Map<String, String> IRAQI_SLANG = new LinkedHashMap<>();
    static {
        IRAQI_SLANG.put("شلونك", "yo what's good");
        IRAQI_SLANG.put("شلونكم", "yo what's good y'all");
        IRAQI_SLANG.put("شكو ماكو", "what's poppin");
        IRAQI_SLANG.put("على راسي", "respect, I got you bro");
        IRAQI_SLANG.put("يمعود", "man come on bro");
        IRAQI_SLANG.put("طفرني", "he's lowkey driving me crazy");
        IRAQI_SLANG.put("وينك", "where you at");
        IRAQI_SLANG.put("والله", "deadass");
        IRAQI_SLANG.put("شدعوه", "chill, why you doing all that");
        IRAQI_SLANG.put("خوي", "bro");
        IRAQI_SLANG.put("حبيبي", "my guy");
        IRAQI_SLANG.put("يا زلمة", "man");
        IRAQI_SLANG.put("صحيح", "for real");
        IRAQI_SLANG.put("يلا", "let's roll");
        IRAQI_SLANG.put("اسكت", "shut up bro");
        IRAQI_SLANG.put("تخبل", "that's fire");
        IRAQI_SLANG.put("زبالة", "straight trash");
        IRAQI_SLANG.put("هاي", "yo");
    }

    public static String translate(String arabicText, String tone, String apiKey) {
        if (arabicText == null || arabicText.trim().isEmpty()) return "";
        String clean = arabicText.trim();

        if (apiKey == null || apiKey.trim().isEmpty()) {
            apiKey = EMBEDDED_KEY;
        } else {
            apiKey = apiKey.trim();
        }

        // 1) Gemini AI for authentic native street slang
        if (apiKey.startsWith("AIza") || apiKey.startsWith("AQ.")) {
            for (String model : GEMINI_MODELS) {
                String ai = callGemini(model, clean, tone, apiKey);
                if (ai != null && !ai.isEmpty()) return ai;
            }
        }

        // 2) Direct Iraqi/Arabic street slang dictionary
        String lower = clean.toLowerCase();
        if (IRAQI_SLANG.containsKey(lower)) {
            return IRAQI_SLANG.get(lower);
        }

        // 3) Free translation + street slang rewriter fallback
        String base = callFreeTranslate(clean);
        if (base != null && !base.isEmpty()) {
            return applyStreetStyle(base, tone);
        }
        return clean;
    }

    private static String callGemini(String model, String text, String tone, String apiKey) {
        try {
            String styleGuide;
            if ("gaming".equals(tone)) {
                styleGuide = "raw native English gaming/Discord chat slang (punchy, bro/toxic-playful if angry, natural abbreviations like ngl, fr, bro, lowkey, wtf, stfu)";
            } else if ("casual".equals(tone)) {
                styleGuide = "natural everyday American casual bro slang";
            } else {
                styleGuide = "raw authentic native English street slang (exactly how native US/UK speakers talk in real street/DM conversations, including natural slang equivalents for insults, curses, or anger if present — NEVER textbook or formal English)";
            }

            String prompt = "Translate this Arabic/Iraqi dialect text into " + styleGuide +
                    ". Output ONLY the final English slang translation with zero quotes, zero censorship, and zero explanation:\n" + text;

            JSONObject body = new JSONObject();
            JSONArray contents = new JSONArray();
            JSONObject msg = new JSONObject();
            JSONArray parts = new JSONArray();
            parts.put(new JSONObject().put("text", prompt));
            msg.put("parts", parts);
            contents.put(msg);
            body.put("contents", contents);

            JSONArray safety = new JSONArray();
            String[] cats = new String[]{
                    "HARM_CATEGORY_HARASSMENT",
                    "HARM_CATEGORY_HATE_SPEECH",
                    "HARM_CATEGORY_SEXUALLY_EXPLICIT",
                    "HARM_CATEGORY_DANGEROUS_CONTENT"
            };
            for (String cat : cats) {
                safety.put(new JSONObject().put("category", cat).put("threshold", "BLOCK_NONE"));
            }
            body.put("safetySettings", safety);

            URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(7000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("x-goog-api-key", apiKey);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (conn.getResponseCode() != 200) return null;

            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            JSONObject resp = new JSONObject(sb.toString());
            return resp.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
                    .trim();
        } catch (Exception e) {
            return null;
        }
    }

    private static String callFreeTranslate(String text) {
        try {
            String u = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=ar&tl=en&dt=t&q=" +
                    URLEncoder.encode(text, "UTF-8");
            HttpURLConnection conn = (HttpURLConnection) new URL(u).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line);
            }
            JSONArray outer = new JSONArray(sb.toString());
            JSONArray segs = outer.getJSONArray(0);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < segs.length(); i++) {
                out.append(segs.getJSONArray(i).getString(0));
            }
            return out.toString().trim();
        } catch (Exception e) {
            return null;
        }
    }

    private static String applyStreetStyle(String en, String tone) {
        String s = en;
        s = s.replaceAll("(?i)\\bdo not\\b", "don't");
        s = s.replaceAll("(?i)\\bwill not\\b", "won't");
        s = s.replaceAll("(?i)\\bi will\\b", "I'ma");
        s = s.replaceAll("(?i)\\bgoing to\\b", "gonna");
        s = s.replaceAll("(?i)\\bwant to\\b", "wanna");
        s = s.replaceAll("(?i)\\bhow are you\\b", "what's good");
        s = s.replaceAll("(?i)\\bmy friend\\b", "bro");
        s = s.replaceAll("(?i)\\bmy brother\\b", "bro");
        s = s.replaceAll("(?i)\\bi swear to god\\b", "deadass");
        s = s.replaceAll("(?i)\\bi swear\\b", "fr");
        s = s.replaceAll("(?i)\\bseriously\\b", "for real");
        s = s.replaceAll("(?i)\\bvery good\\b", "fire");
        s = s.replaceAll("(?i)\\bhello\\b", "yo");
        s = s.replaceAll("(?i)\\bokay,\\s*", "aight ");
        s = s.replaceAll("(?i)\\bokay\\b", "aight");
        s = s.replaceAll("(?i)\\bwhat do you want\\b", "what's the move");
        s = s.replaceAll("(?i)\\bcalm down\\b", "chill out");
        s = s.replaceAll("(?i)\\byou are crazy\\b", "you're trippin");
        s = s.replaceAll("(?i)\\bi am angry\\b", "I'm heated");
        s = s.replaceAll("(?i)\\blet's go\\b", "let's roll");
        if ("gaming".equals(tone) && !s.toLowerCase().contains("bro")) {
            s = s + " bro";
        }
        return s;
    }
}
