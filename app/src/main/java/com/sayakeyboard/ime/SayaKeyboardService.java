package com.sayakeyboard.ime;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public class SayaKeyboardService extends InputMethodService {
    private static final String PREFS = "saya_keyboard_prefs";
    private static final long AUTO_TRANSLATE_DELAY_MS = 350;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final AtomicLong translateSeq = new AtomicLong(0);
    private SharedPreferences prefs;
    private ClipboardManager clipboardManager;

    private LinearLayout rootView;
    private TextView arabicBoxText, toneStreetBtn, toneCasualBtn, toneGamingBtn, clipToggleBtn, clearBtn;
    private LinearLayout keysContainer;
    private ScrollView clipboardScroll;
    private LinearLayout clipboardList;

    private String mode = "AR"; // AR | EN | NUM
    private boolean shiftOn = false;
    private boolean showingClipboard = false;
    private String currentTone = "street"; // street | casual | gaming
    private final StringBuilder arBuffer = new StringBuilder();
    private int committedEnLen = 0;
    private final List<String> clipHistory = new ArrayList<>();

    private final Runnable autoTranslateTask = () -> {
        final String query = arBuffer.toString().trim();
        if (query.isEmpty() || !containsArabic(query)) {
            return;
        }
        final long seq = translateSeq.incrementAndGet();
        executor.execute(() -> {
            String key = prefs.getString("user_api_key", "");
            if (key.isEmpty()) key = getString(R.string.gemini_api_key);
            String res = StreetTranslator.translate(query, currentTone, key);
            mainHandler.post(() -> {
                if (seq != translateSeq.get()) return;
                if (res != null && !res.isEmpty()) {
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) {
                        ic.beginBatchEdit();
                        if (committedEnLen > 0) {
                            ic.deleteSurroundingText(committedEnLen, 0);
                        }
                        ic.commitText(res, 1);
                        ic.endBatchEdit();
                        committedEnLen = res.length();
                    }
                    addClip(res);
                }
            });
        });
    };

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        loadClips();
        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(() -> {
                ClipData cd = clipboardManager.getPrimaryClip();
                if (cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null) {
                    addClip(cd.getItemAt(0).getText().toString());
                }
            });
        }
    }

    @Override
    public View onCreateInputView() {
        float d = getResources().getDisplayMetrics().density;
        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(Color.parseColor("#16120E"));
        rootView.setPadding((int)(5 * d), (int)(7 * d), (int)(5 * d), (int)(9 * d));

        // 1) Top Tone + Clipboard Toolbar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding((int)(4 * d), 0, (int)(4 * d), (int)(6 * d));

        toneStreetBtn = makePill("شوارع", true, d);
        toneCasualBtn = makePill("شبابي", false, d);
        toneGamingBtn = makePill("ألعاب", false, d);
        clipToggleBtn = makePill("الحافظة", false, d);

        toneStreetBtn.setOnClickListener(v -> setTone("street"));
        toneCasualBtn.setOnClickListener(v -> setTone("casual"));
        toneGamingBtn.setOnClickListener(v -> setTone("gaming"));
        clipToggleBtn.setOnClickListener(v -> toggleClipboardPanel());

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));

        topBar.addView(toneStreetBtn);
        topBar.addView(toneCasualBtn);
        topBar.addView(toneGamingBtn);
        topBar.addView(spacer);
        topBar.addView(clipToggleBtn);
        rootView.addView(topBar);

        // 2) Live Arabic Input Rectangle Box above the keys (translates automatically into the app's text field)
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackgroundResource(R.drawable.bg_translate_box);
        box.setPadding((int)(12 * d), (int)(8 * d), (int)(8 * d), (int)(8 * d));
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        boxLp.setMargins((int)(2 * d), 0, (int)(2 * d), (int)(7 * d));
        box.setLayoutParams(boxLp);

        arabicBoxText = new TextView(this);
        arabicBoxText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        arabicBoxText.setText("اكتب بالعربي هنا ويترجم تلقائياً...");
        arabicBoxText.setTextColor(Color.parseColor("#B3FFF8F0"));
        arabicBoxText.setTextSize(14f);
        arabicBoxText.setMaxLines(2);
        arabicBoxText.setEllipsize(TextUtils.TruncateAt.START);

        clearBtn = new TextView(this);
        clearBtn.setText("مسح");
        clearBtn.setTextColor(Color.parseColor("#2C1E10"));
        clearBtn.setTextSize(11.5f);
        clearBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clearBtn.setBackgroundResource(R.drawable.bg_key_accent);
        clearBtn.setPadding((int)(10 * d), (int)(5 * d), (int)(10 * d), (int)(5 * d));
        clearBtn.setOnClickListener(v -> resetTranslationBox());

        box.addView(arabicBoxText);
        box.addView(clearBtn);
        rootView.addView(box);

        // 3) Keys Container
        keysContainer = new LinearLayout(this);
        keysContainer.setOrientation(LinearLayout.VERTICAL);
        rootView.addView(keysContainer);

        // 4) Clipboard Panel (hidden by default)
        clipboardScroll = new ScrollView(this);
        clipboardScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int)(210 * d)));
        clipboardScroll.setVisibility(View.GONE);
        clipboardList = new LinearLayout(this);
        clipboardList.setOrientation(LinearLayout.VERTICAL);
        clipboardScroll.addView(clipboardList);
        rootView.addView(clipboardScroll);

        renderKeyboard();
        return rootView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        resetTranslationBox();
    }

    private void resetTranslationBox() {
        translateSeq.incrementAndGet();
        mainHandler.removeCallbacks(autoTranslateTask);
        arBuffer.setLength(0);
        committedEnLen = 0;
        if (arabicBoxText != null) {
            arabicBoxText.setText("اكتب بالعربي هنا ويترجم تلقائياً...");
            arabicBoxText.setTextColor(Color.parseColor("#88FFF8F0"));
        }
    }

    private TextView makePill(String text, boolean active, float d) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding((int)(10 * d), (int)(5 * d), (int)(10 * d), (int)(5 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd((int)(6 * d));
        tv.setLayoutParams(lp);
        stylePill(tv, active);
        return tv;
    }

    private void stylePill(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_key_accent : R.drawable.bg_key_action);
        tv.setTextColor(active ? Color.parseColor("#2C1E10") : Color.parseColor("#E6FFF8F0"));
    }

    private void setTone(String tone) {
        currentTone = tone;
        stylePill(toneStreetBtn, "street".equals(tone));
        stylePill(toneCasualBtn, "casual".equals(tone));
        stylePill(toneGamingBtn, "gaming".equals(tone));
        scheduleAutoTranslate();
    }

    private void toggleClipboardPanel() {
        showingClipboard = !showingClipboard;
        stylePill(clipToggleBtn, showingClipboard);
        keysContainer.setVisibility(showingClipboard ? View.GONE : View.VISIBLE);
        clipboardScroll.setVisibility(showingClipboard ? View.VISIBLE : View.GONE);
        if (showingClipboard) renderClips();
    }

    private void renderClips() {
        float d = getResources().getDisplayMetrics().density;
        clipboardList.removeAllViews();
        if (clipHistory.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("الحافظة فارغة — أي نص تنسخه أو تترجمه ينحفظ هنا تلقائياً.");
            empty.setTextColor(Color.parseColor("#99FFF8F0"));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, (int)(40 * d), 0, 0);
            clipboardList.addView(empty);
            return;
        }
        for (String item : clipHistory) {
            TextView row = new TextView(this);
            row.setText(item);
            row.setTextColor(Color.WHITE);
            row.setTextSize(13.5f);
            row.setMaxLines(2);
            row.setEllipsize(TextUtils.TruncateAt.END);
            row.setBackgroundResource(R.drawable.bg_key_letter);
            row.setPadding((int)(12 * d), (int)(10 * d), (int)(12 * d), (int)(10 * d));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, (int)(6 * d));
            row.setLayoutParams(lp);
            row.setOnClickListener(v -> {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) ic.commitText(item, 1);
                toggleClipboardPanel();
            });
            clipboardList.addView(row);
        }
    }

    private void renderKeyboard() {
        keysContainer.removeAllViews();
        if ("AR".equals(mode)) {
            addRow(new String[]{"ض","ص","ث","ق","ف","غ","ع","ه","خ","ح","ج","د"}, false);
            addRow(new String[]{"ش","س","ي","ب","ل","ا","ت","ن","م","ك","ط"}, false);
            addRow(new String[]{"ذ","ء","ؤ","ر","ى","ة","و","ز","ظ","ئ","⌫"}, false);
            addBottomRow("123", "EN", "مسافة", "إرسال");
        } else if ("EN".equals(mode)) {
            String[] r1 = {"q","w","e","r","t","y","u","i","o","p"};
            String[] r2 = {"a","s","d","f","g","h","j","k","l"};
            String[] r3 = {"⇧","z","x","c","v","b","n","m","⌫"};
            if (shiftOn) {
                for (int i = 0; i < r1.length; i++) r1[i] = r1[i].toUpperCase();
                for (int i = 0; i < r2.length; i++) r2[i] = r2[i].toUpperCase();
                for (int i = 1; i < r3.length - 1; i++) r3[i] = r3[i].toUpperCase();
            }
            addRow(r1, false);
            addRow(r2, false);
            addRow(r3, false);
            addBottomRow("123", "AR", "Space", "Send");
        } else {
            addRow(new String[]{"1","2","3","4","5","6","7","8","9","0"}, false);
            addRow(new String[]{"@","#","$","%","&","-","+","(",")","/"}, false);
            addRow(new String[]{"*","\"","'",":",";","!","؟","?","⌫"}, false);
            addBottomRow("AR", "EN", "Space", "Send");
        }
    }

    private void addRow(String[] keys, boolean isAction) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int)(45 * d));
        rlp.setMargins(0, 0, 0, (int)(5 * d));
        row.setLayoutParams(rlp);

        for (String k : keys) {
            boolean special = "⌫".equals(k) || "⇧".equals(k);
            TextView tv = new TextView(this);
            tv.setText(k);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(special ? 17f : 17.5f);
            tv.setBackgroundResource(special || isAction ? R.drawable.bg_key_action : R.drawable.bg_key_letter);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, special ? 1.35f : 1f);
            klp.setMargins((int)(2 * d), 0, (int)(2 * d), 0);
            tv.setLayoutParams(klp);
            attachFastTouch(tv, () -> handleKey(k));
            row.addView(tv);
        }
        keysContainer.addView(row);
    }

    private void addBottomRow(String leftMode, String langToggle, String spaceLabel, String enterLabel) {
        float d = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int)(45 * d));
        row.setLayoutParams(rlp);

        row.addView(makeBottomKey(leftMode, 1.3f, false, () -> { mode = leftMode; renderKeyboard(); }));
        row.addView(makeBottomKey(langToggle, 1.2f, false, () -> { mode = langToggle; renderKeyboard(); }));
        row.addView(makeBottomKey(spaceLabel, 3.6f, true, () -> handleKey(" ")));
        row.addView(makeBottomKey(".", 0.9f, true, () -> handleKey(".")));
        row.addView(makeBottomKey(enterLabel, 1.7f, false, () -> {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.performEditorAction(EditorInfo.IME_ACTION_SEND);
            resetTranslationBox();
        }));
        keysContainer.addView(row);
    }

    private TextView makeBottomKey(String label, float weight, boolean letterStyle, Runnable action) {
        float d = getResources().getDisplayMetrics().density;
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(14f);
        tv.setBackgroundResource(letterStyle ? R.drawable.bg_key_letter : R.drawable.bg_key_action);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
        lp.setMargins((int)(2 * d), 0, (int)(2 * d), 0);
        tv.setLayoutParams(lp);
        attachFastTouch(tv, action);
        return tv;
    }

    private void attachFastTouch(View v, Runnable action) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.setAlpha(0.6f);
                    action.run();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.setAlpha(1.0f);
                    return true;
            }
            return false;
        });
    }

    private void handleKey(String k) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;

        if ("⇧".equals(k)) {
            shiftOn = !shiftOn;
            renderKeyboard();
            return;
        }

        // In AR mode: type Arabic inside the rectangle box above keys & auto-translate into the app
        if ("AR".equals(mode)) {
            if ("⌫".equals(k)) {
                if (arBuffer.length() > 0) {
                    arBuffer.deleteCharAt(arBuffer.length() - 1);
                    updateArabicBox();
                    if (arBuffer.length() == 0) {
                        if (committedEnLen > 0) {
                            ic.deleteSurroundingText(committedEnLen, 0);
                            committedEnLen = 0;
                        }
                        translateSeq.incrementAndGet();
                        mainHandler.removeCallbacks(autoTranslateTask);
                    } else {
                        scheduleAutoTranslate();
                    }
                } else {
                    ic.deleteSurroundingText(1, 0);
                }
                return;
            }
            arBuffer.append(k);
            updateArabicBox();
            scheduleAutoTranslate();
            return;
        }

        // In EN / 123 mode: type directly into the app
        if ("⌫".equals(k)) {
            ic.deleteSurroundingText(1, 0);
            return;
        }
        ic.commitText(k, 1);
    }

    private void updateArabicBox() {
        if (arabicBoxText == null) return;
        if (arBuffer.length() == 0) {
            arabicBoxText.setText("اكتب بالعربي هنا ويترجم تلقائياً...");
            arabicBoxText.setTextColor(Color.parseColor("#88FFF8F0"));
        } else {
            arabicBoxText.setText(arBuffer.toString());
            arabicBoxText.setTextColor(Color.parseColor("#FFF8F0"));
        }
    }

    private void scheduleAutoTranslate() {
        mainHandler.removeCallbacks(autoTranslateTask);
        mainHandler.postDelayed(autoTranslateTask, AUTO_TRANSLATE_DELAY_MS);
    }

    private void addClip(String txt) {
        if (txt == null || txt.trim().isEmpty()) return;
        String clean = txt.trim();
        clipHistory.remove(clean);
        clipHistory.add(0, clean);
        if (clipHistory.size() > 25) clipHistory.remove(clipHistory.size() - 1);
        try {
            JSONArray arr = new JSONArray();
            for (String s : clipHistory) arr.put(s);
            prefs.edit().putString("clips", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void loadClips() {
        clipHistory.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString("clips", "[]"));
            for (int i = 0; i < arr.length(); i++) clipHistory.add(arr.getString(i));
        } catch (Exception ignored) {}
    }

    private boolean containsArabic(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0600 && c <= 0x06FF) return true;
        }
        return false;
    }
}
