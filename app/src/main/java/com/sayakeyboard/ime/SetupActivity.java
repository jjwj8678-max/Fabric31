package com.sayakeyboard.ime;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SetupActivity extends AppCompatActivity {
    private static final String PREFS = "saya_keyboard_prefs";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        float d = getResources().getDisplayMetrics().density;
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#16120E"));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding((int)(20 * d), (int)(28 * d), (int)(20 * d), (int)(28 * d));
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("Saya Keyboard");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("كيبورد الترجمة الفورية من العربي والعراقي إلى إنجليزية الشوارع الأصلية");
        sub.setTextColor(Color.parseColor("#B0FFF8F0"));
        sub.setTextSize(13.5f);
        sub.setPadding(0, (int)(6 * d), 0, (int)(22 * d));
        root.addView(sub);

        TextView step1 = makeButton("1. تفعيل Saya Keyboard من إعدادات النظام", true, d);
        step1.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        root.addView(step1);

        TextView step2 = makeButton("2. اختيار Saya Keyboard كلوحة افتراضية", false, d);
        step2.setOnClickListener(v -> {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        });
        root.addView(step2);

        TextView keyLabel = new TextView(this);
        keyLabel.setText("مفتاح الترجمة الذكية (اختياري إذا دمجته بالكود):");
        keyLabel.setTextColor(Color.parseColor("#E7BC86"));
        keyLabel.setTextSize(13f);
        keyLabel.setTypeface(Typeface.DEFAULT_BOLD);
        keyLabel.setPadding(0, (int)(18 * d), 0, (int)(8 * d));
        root.addView(keyLabel);

        EditText keyInput = new EditText(this);
        keyInput.setHint("AIza...");
        keyInput.setText(prefs.getString("user_api_key", ""));
        keyInput.setTextColor(Color.WHITE);
        keyInput.setHintTextColor(Color.parseColor("#66FFFFFF"));
        keyInput.setBackgroundResource(R.drawable.bg_glass_card);
        keyInput.setPadding((int)(14 * d), (int)(12 * d), (int)(14 * d), (int)(12 * d));
        root.addView(keyInput);

        TextView saveBtn = makeButton("حفظ المفتاح", true, d);
        saveBtn.setOnClickListener(v -> {
            prefs.edit().putString("user_api_key", keyInput.getText().toString().trim()).apply();
            Toast.makeText(this, "تم الحفظ بنجاح", Toast.LENGTH_SHORT).show();
        });
        root.addView(saveBtn);

        TextView testLabel = new TextView(this);
        testLabel.setText("جرّب الكيبورد هنا مباشرة:");
        testLabel.setTextColor(Color.WHITE);
        testLabel.setTextSize(14f);
        testLabel.setTypeface(Typeface.DEFAULT_BOLD);
        testLabel.setPadding(0, (int)(20 * d), 0, (int)(8 * d));
        root.addView(testLabel);

        EditText testBox = new EditText(this);
        testBox.setHint("اضغط هنا واكتب بالعربي وشاهد الترجمة فوق الكيبورد...");
        testBox.setTextColor(Color.WHITE);
        testBox.setHintTextColor(Color.parseColor("#77FFFFFF"));
        testBox.setBackgroundResource(R.drawable.bg_glass_card);
        testBox.setPadding((int)(14 * d), (int)(14 * d), (int)(14 * d), (int)(14 * d));
        root.addView(testBox);

        setContentView(scroll);
    }

    private TextView makeButton(String text, boolean accent, float d) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(14f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(accent ? Color.parseColor("#2C1E10") : Color.WHITE);
        tv.setBackgroundResource(accent ? R.drawable.bg_key_accent : R.drawable.bg_glass_card);
        tv.setPadding((int)(14 * d), (int)(14 * d), (int)(14 * d), (int)(14 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, (int)(10 * d), 0, 0);
        tv.setLayoutParams(lp);
        return tv;
    }
}
