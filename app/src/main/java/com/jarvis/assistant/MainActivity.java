package com.jarvis.assistant;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int REQUEST_SPEECH = 41;
    private static final String PREFS = "jarvis_preferences";
    private static final int BG = Color.rgb(7, 17, 31);
    private static final int PANEL = Color.rgb(15, 31, 49);
    private static final int CYAN = Color.rgb(69, 217, 232);
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final JSONArray history = new JSONArray();
    private SharedPreferences preferences;
    private LinearLayout messages;
    private ScrollView transcriptScroll;
    private EditText input;
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean hindi;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences(PREFS, MODE_PRIVATE);
        hindi = preferences.getBoolean("hindi", false);
        restoreHistory();
        buildInterface();
        if (history.length() == 0) {
            addMessage("assistant", hindi ? "नमस्ते! मैं JARVIS हूँ। मैं आपकी कैसे मदद कर सकता हूँ?" : "Systems online. Hello, I'm JARVIS. How can I help?", true);
        } else {
            renderHistory();
        }
        textToSpeech = new TextToSpeech(this, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) setSpeechLanguage();
        });
    }

    private void buildInterface() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(12));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(8, 24, 42), BG, Color.rgb(8, 18, 33)}));
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(dp(18), dp(12) + insets.getSystemWindowInsetTop(), dp(18), dp(12) + insets.getSystemWindowInsetBottom());
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(8), 0, dp(14));
        TextView title = label("J.A.R.V.I.S", 23, CYAN, true);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView status = label("● ONLINE", 11, Color.rgb(109, 232, 173), true);
        header.addView(status);
        Button language = smallButton(hindi ? "हिंदी" : "EN", null);
        language.setOnClickListener(v -> {
            hindi = !hindi;
            preferences.edit().putBoolean("hindi", hindi).apply();
            language.setText(hindi ? "हिंदी" : "EN");
            setSpeechLanguage();
        });
        header.addView(language);
        Button settings = smallButton("⚙", null);
        settings.setOnClickListener(v -> showBackendSettings());
        header.addView(settings);
        root.addView(header);

        TextView subhead = label(hindi ? "व्यक्तिगत AI सहायक" : "PERSONAL AI ASSISTANT", 10, Color.LTGRAY, true);
        subhead.setLetterSpacing(0.17f);
        root.addView(subhead);
        TextView wake = label(hindi ? "वॉइस कमांड के लिए माइक दबाएँ  •  वेक वर्ड भविष्य में" : "TAP THE MIC TO SPEAK  •  WAKE WORD PLANNED FOR FUTURE", 9, Color.rgb(124, 151, 174), false);
        wake.setPadding(0, dp(5), 0, dp(12));
        root.addView(wake);

        transcriptScroll = new ScrollView(this);
        transcriptScroll.setFillViewport(false);
        messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        transcriptScroll.addView(messages);
        root.addView(transcriptScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        HorizontalScrollView shortcuts = new HorizontalScrollView(this);
        shortcuts.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] suggestions = hindi ? new String[]{"समय बताओ", "सेटिंग्स खोलो", "YouTube खोलो"} : new String[]{"What time is it?", "Open settings", "Open YouTube"};
        for (String suggestion : suggestions) {
            Button chip = smallButton(suggestion, PANEL);
            chip.setOnClickListener(v -> { input.setText(suggestion); sendMessage(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, dp(38));
            p.setMargins(0, 0, dp(8), 0);
            chips.addView(chip, p);
        }
        shortcuts.addView(chips);
        root.addView(shortcuts);

        LinearLayout composer = new LinearLayout(this);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(dp(8), dp(5), dp(5), dp(5));
        composer.setBackground(rounded(PANEL, 22));
        input = new EditText(this);
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(137, 160, 181));
        input.setHint(hindi ? "JARVIS से पूछें..." : "Message JARVIS...");
        input.setTextSize(15);
        input.setBackgroundColor(Color.TRANSPARENT);
        input.setPadding(dp(8), dp(8), dp(4), dp(8));
        composer.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        Button mic = smallButton("MIC", null);
        mic.setTextColor(CYAN);
        mic.setOnClickListener(v -> startListening());
        composer.addView(mic);
        Button send = smallButton("➤", CYAN);
        send.setTextColor(BG);
        send.setOnClickListener(v -> sendMessage());
        composer.addView(send);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.setMargins(0, dp(10), 0, dp(5));
        root.addView(composer, cp);

        Button clear = smallButton(hindi ? "बातचीत साफ़ करें" : "CLEAR CONVERSATION", null);
        clear.setTextColor(Color.rgb(137, 160, 181));
        clear.setOnClickListener(v -> clearConversation());
        root.addView(clear);
        setContentView(root);
    }

    private void sendMessage() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
        addMessage("user", text, true);
        if (handleCommand(text)) return;
        if (isSearch(text)) {
            requestBackend(text, true);
        } else {
            requestBackend(text, false);
        }
    }

    private boolean handleCommand(String text) {
        String q = text.toLowerCase(Locale.ROOT).trim();
        if (q.contains("volume up") || q.contains("volume बढ़ा") || q.contains("आवाज़ बढ़ा")) {
            changeVolume(1); respond(hindi ? "मीडिया वॉल्यूम बढ़ा दिया।" : "Media volume increased."); return true;
        }
        if (q.contains("volume down") || q.contains("volume कम") || q.contains("आवाज़ कम")) {
            changeVolume(-1); respond(hindi ? "मीडिया वॉल्यूम कम कर दिया।" : "Media volume decreased."); return true;
        }
        if (q.contains("mute") || q.contains("आवाज़ बंद")) {
            AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            respond(hindi ? "मीडिया म्यूट है।" : "Media is muted."); return true;
        }
        if (q.contains("setting") || q.contains("सेटिंग")) {
            launch(new Intent(Settings.ACTION_SETTINGS)); respond(hindi ? "सेटिंग्स खोल रहा हूँ।" : "Opening Settings."); return true;
        }
        if (q.contains("camera") || q.contains("कैमरा")) {
            launch(new Intent(MediaStore.ACTION_IMAGE_CAPTURE)); respond(hindi ? "कैमरा खोल रहा हूँ।" : "Opening the camera."); return true;
        }
        if (q.contains("map") || q.contains("direction") || q.contains("नक्शा") || q.contains("रास्ता")) {
            String query = text.replaceAll("(?i)open|map|maps|direction|directions|show|नक्शा|रास्ता|खोलो|खोलिए", "").trim();
            openMaps(query.isEmpty() ? "" : query); return true;
        }
        if (q.contains("youtube") || q.contains("यूट्यूब")) {
            openWeb("https://www.youtube.com/results?search_query=" + encode(text.replaceAll("(?i)open|youtube|यूट्यूब|खोलो", "").trim())); return true;
        }
        if (q.matches(".*\\b(time|समय)\\b.*")) {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("h:mm a", hindi ? new Locale("hi", "IN") : Locale.US);
            respond((hindi ? "अभी समय है " : "The time is ") + format.format(new java.util.Date())); return true;
        }
        if (q.startsWith("open ") || q.startsWith("launch ") || q.startsWith("खोलो ") || q.startsWith("खोलिए ")) {
            String app = q.replaceFirst("^(open|launch|खोलो|खोलिए)\\s+", "").trim();
            if (openApp(app)) respond(hindi ? app + " खोल रहा हूँ।" : "Opening " + app + ".");
            else respond(hindi ? "यह ऐप नहीं मिला। Chrome, WhatsApp, Maps, YouTube, Gmail या Camera आज़माएँ।" : "I couldn't find that app. Try Chrome, WhatsApp, Maps, YouTube, Gmail, or Camera.");
            return true;
        }
        return false;
    }

    private void changeVolume(int direction) {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        int current = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.max(0, Math.min(max, current + direction)), 0);
    }

    private boolean openApp(String name) {
        Map<String, String> packages = new HashMap<>();
        packages.put("chrome", "com.android.chrome"); packages.put("browser", "com.android.chrome");
        packages.put("whatsapp", "com.whatsapp"); packages.put("instagram", "com.instagram.android");
        packages.put("gmail", "com.google.android.gm"); packages.put("mail", "com.google.android.gm");
        packages.put("messages", "com.google.android.apps.messaging"); packages.put("calculator", "com.google.android.calculator");
        packages.put("phone", "com.android.dialer"); packages.put("youtube", "com.google.android.youtube");
        packages.put("maps", "com.google.android.apps.maps");
        String pkg = packages.get(name.replace(" ", ""));
        if (pkg == null) return false;
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent == null) return false;
        launch(intent); return true;
    }

    private void openMaps(String query) {
        Uri uri = query.isEmpty() ? Uri.parse("geo:0,0") : Uri.parse("geo:0,0?q=" + Uri.encode(query));
        Intent intent = new Intent(Intent.ACTION_VIEW, uri);
        if (intent.resolveActivity(getPackageManager()) == null) intent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=" + encode(query)));
        launch(intent);
        respond(hindi ? "मैप्स खोल रहा हूँ।" : "Opening Maps.");
    }

    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, hindi ? "इस डिवाइस पर ऐप उपलब्ध नहीं है।" : "That app is not available on this device.", Toast.LENGTH_SHORT).show(); }
    }

    private void openWeb(String url) {
        launch(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        respond(hindi ? "YouTube खोल रहा हूँ।" : "Opening YouTube.");
    }

    private boolean isSearch(String text) {
        String q = text.toLowerCase(Locale.ROOT);
        return q.startsWith("search ") || q.startsWith("web search ") || q.startsWith("खोजो ") || q.startsWith("इंटरनेट पर खोजो ");
    }

    private void requestBackend(String message, boolean search) {
        String base = preferences.getString("backend_url", "").trim().replaceAll("/+$", "");
        if (base.isEmpty()) {
            respond(hindi ? "AI और वेब खोज चालू करने के लिए ⚙ में अपना HTTPS backend URL सेट करें।" : "To enable AI and web search, set your HTTPS backend URL in ⚙ settings.");
            return;
        }
        if (!base.startsWith("https://")) {
            respond(hindi ? "सुरक्षा के लिए backend URL HTTPS होना चाहिए।" : "For security, the backend URL must use HTTPS.");
            return;
        }
        addMessage("assistant", hindi ? "सोच रहा हूँ..." : "Thinking...", false);
        executor.execute(() -> {
            String result;
            try {
                result = search ? callSearch(base + "/search", message) : callChat(base + "/chat", message);
            } catch (Exception e) {
                result = hindi ? "Backend से संपर्क नहीं हो पाया। URL और कनेक्शन जाँचें।" : "I couldn't reach the backend. Check the URL and connection.";
            }
            String answer = result;
            runOnUiThread(() -> {
                removeThinking();
                addMessage("assistant", answer, true);
                speak(answer);
            });
        });
    }

    private String callChat(String endpoint, String message) throws Exception {
        JSONObject body = new JSONObject();
        body.put("message", message);
        body.put("language", hindi ? "hi" : "en");
        JSONArray recent = new JSONArray();
        int start = Math.max(0, history.length() - 13);
        for (int i = start; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item != null && !"Thinking...".equals(item.optString("content")) && !"सोच रहा हूँ...".equals(item.optString("content"))) {
                JSONObject entry = new JSONObject();
                entry.put("role", item.optString("role")); entry.put("content", item.optString("content")); recent.put(entry);
            }
        }
        body.put("history", recent);
        JSONObject response = post(endpoint, body);
        return response.optString("reply", hindi ? "मुझे कोई जवाब नहीं मिला।" : "I didn't receive a reply.");
    }

    private String callSearch(String endpoint, String query) throws Exception {
        String clean = query.replaceFirst("(?i)^(web search|search|इंटरनेट पर खोजो|खोजो)\\s*", "").trim();
        JSONObject body = new JSONObject(); body.put("query", clean);
        JSONObject response = post(endpoint, body);
        JSONArray results = response.optJSONArray("results");
        if (results == null || results.length() == 0) return hindi ? "कोई खोज परिणाम नहीं मिला।" : "No search results found.";
        StringBuilder text = new StringBuilder(hindi ? "वेब खोज परिणाम:\n" : "Web search results:\n");
        for (int i = 0; i < Math.min(5, results.length()); i++) {
            JSONObject item = results.optJSONObject(i);
            if (item != null) text.append("• ").append(item.optString("title")).append("\n").append(item.optString("url")).append("\n").append(item.optString("snippet")).append("\n\n");
        }
        return text.toString().trim();
    }

    private JSONObject post(String endpoint, JSONObject body) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        connection.setRequestMethod("POST"); connection.setConnectTimeout(15000); connection.setReadTimeout(25000);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8"); connection.setRequestProperty("Accept", "application/json");
        connection.setDoOutput(true);
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
        int status = connection.getResponseCode();
        InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line; while ((line = reader.readLine()) != null) output.append(line);
        } finally { connection.disconnect(); }
        if (status < 200 || status >= 300) throw new IOException("Backend returned HTTP " + status);
        return new JSONObject(output.toString());
    }

    private void startListening() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, hindi ? "hi-IN" : "en-US");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, hindi ? "JARVIS से बोलें" : "Speak to JARVIS");
        try { startActivityForResult(intent, REQUEST_SPEECH); }
        catch (ActivityNotFoundException e) { respond(hindi ? "इस डिवाइस पर वॉइस पहचान उपलब्ध नहीं है।" : "Voice recognition is unavailable on this device."); }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_SPEECH && resultCode == RESULT_OK && data != null) {
            ArrayList<String> matches = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty()) { input.setText(matches.get(0)); sendMessage(); }
        }
    }

    private void respond(String text) { addMessage("assistant", text, true); speak(text); }

    private void speak(String text) {
        if (ttsReady) { setSpeechLanguage(); textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis-response"); }
    }

    private void setSpeechLanguage() {
        if (ttsReady && textToSpeech != null) textToSpeech.setLanguage(hindi ? new Locale("hi", "IN") : Locale.US);
    }

    private void showBackendSettings() {
        EditText field = new EditText(this);
        field.setSingleLine(true); field.setHint("https://your-worker.example.workers.dev");
        field.setText(preferences.getString("backend_url", ""));
        new AlertDialog.Builder(this).setTitle(hindi ? "सुरक्षित AI Backend" : "Secure AI backend")
                .setMessage(hindi ? "अपने HTTPS backend का बेस URL डालें। API key यहाँ न डालें।" : "Enter your HTTPS backend base URL. Never put an API key here.")
                .setView(field)
                .setNegativeButton(hindi ? "रद्द करें" : "Cancel", null)
                .setNeutralButton(hindi ? "इतिहास साफ़ करें" : "Clear history", (dialog, which) -> clearConversation())
                .setPositiveButton(hindi ? "सहेजें" : "Save", (dialog, which) -> {
                    String value = field.getText().toString().trim().replaceAll("/+$", "");
                    if (!value.isEmpty() && !value.startsWith("https://")) {
                        Toast.makeText(this, hindi ? "HTTPS URL आवश्यक है" : "An HTTPS URL is required", Toast.LENGTH_LONG).show(); return;
                    }
                    preferences.edit().putString("backend_url", value).apply();
                }).show();
    }

    private void addMessage(String role, String text, boolean save) {
        if (save) {
            JSONObject item = new JSONObject();
            try { item.put("role", role); item.put("content", text); history.put(item); }
            catch (Exception ignored) { }
            while (history.length() > 40) history.remove(0);
            persistHistory();
        }
        if (messages != null) addBubble(role, text);
    }

    private void addBubble(String role, String text) {
        boolean user = "user".equals(role);
        TextView bubble = label(text, 15, user ? Color.rgb(5, 23, 33) : Color.rgb(227, 239, 248), false);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        bubble.setBackground(rounded(user ? CYAN : PANEL, 18));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels - dp(68), dp(340)), -2);
        params.gravity = user ? Gravity.RIGHT : Gravity.LEFT;
        params.setMargins(0, dp(5), 0, dp(7));
        messages.addView(bubble, params);
        transcriptScroll.post(() -> transcriptScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void removeThinking() {
        if (messages == null || messages.getChildCount() == 0) return;
        View last = messages.getChildAt(messages.getChildCount() - 1);
        if (last instanceof TextView) {
            String text = ((TextView) last).getText().toString();
            if (text.equals("Thinking...") || text.equals("सोच रहा हूँ...")) messages.removeView(last);
        }
    }

    private void renderHistory() {
        messages.removeAllViews();
        for (int i = 0; i < history.length(); i++) {
            JSONObject item = history.optJSONObject(i);
            if (item != null) addBubble(item.optString("role"), item.optString("content"));
        }
    }

    private void restoreHistory() {
        try {
            JSONArray saved = new JSONArray(preferences.getString("history", "[]"));
            for (int i = Math.max(0, saved.length() - 40); i < saved.length(); i++) history.put(saved.getJSONObject(i));
        } catch (Exception ignored) { history.put(new JSONObject()); }
    }

    private void persistHistory() { preferences.edit().putString("history", history.toString()).apply(); }

    private void clearConversation() {
        history.length();
        while (history.length() > 0) history.remove(0);
        persistHistory();
        if (messages != null) messages.removeAllViews();
        addMessage("assistant", hindi ? "इतिहास साफ़ कर दिया। अब कैसे मदद करूँ?" : "Conversation cleared. What can I help with?", true);
    }

    private void smallButtonStyle(Button button, int color) { button.setTextSize(11); button.setAllCaps(false); button.setPadding(dp(10), dp(4), dp(10), dp(4)); button.setBackground(rounded(color, 18)); }
    private Button smallButton(String text, Integer color) { Button b = new Button(this); b.setText(text); smallButtonStyle(b, color == null ? Color.TRANSPARENT : color); return b; }
    private TextView label(String text, int size, int color, boolean bold) { TextView v = new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color); if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return v; }
    private GradientDrawable rounded(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private String encode(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (Exception e) { return ""; } }

    @Override protected void onDestroy() {
        if (textToSpeech != null) { textToSpeech.stop(); textToSpeech.shutdown(); }
        executor.shutdownNow();
        super.onDestroy();
    }
}
