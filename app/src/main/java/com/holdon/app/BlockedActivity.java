package com.holdon.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Shown instead of their chat or profile. Offers somewhere to put the words. */
public class BlockedActivity extends Activity {

    private EditText box;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(28);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad * 2, pad, pad);
        scroll.addView(col);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        TextView big = new TextView(this);
        big.setText("Not now.");
        big.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(big);

        TextView sub = new TextView(this);
        sub.setText("They haven't texted first. If they do, this unlocks by itself.\n\n"
                + "If you need to get it out, write it here. It stays on your phone, "
                + "and you can read it again in the morning.");
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        sub.setPadding(0, dp(12), 0, dp(16));
        col.addView(sub);

        box = new EditText(this);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        box.setMinLines(5);
        box.setGravity(Gravity.TOP | Gravity.START);
        box.setHint("What you wanted to say...");
        col.addView(box);

        Button keep = new Button(this);
        keep.setText("Keep it here");
        keep.setAllCaps(false);
        keep.setOnClickListener(v -> {
            String s = box.getText().toString().trim();
            if (!s.isEmpty()) {
                new Prefs(this).addDraft(System.currentTimeMillis(), s);
                Toast.makeText(this, "Saved. Read it again tomorrow.", Toast.LENGTH_LONG).show();
            }
            goHome();
        });
        col.addView(keep);

        Button close = new Button(this);
        close.setText("Close");
        close.setAllCaps(false);
        close.setOnClickListener(v -> goHome());
        col.addView(close);

        setContentView(scroll);
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
