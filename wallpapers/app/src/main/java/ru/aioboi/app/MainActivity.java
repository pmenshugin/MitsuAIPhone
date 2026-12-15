package ru.aioboi.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(17, 19, 34));
        getWindow().setNavigationBarColor(Color.rgb(17, 19, 34));
        getWindow().getDecorView().setSystemUiVisibility(0);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(28), dp(24), dp(24));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.rgb(17, 19, 34));

        TextView title = new TextView(this);
        title.setText("AI ОБОИ"); title.setTextSize(30); title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER); title.setLetterSpacing(0.08f);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(64)));

        TextView subtitle = new TextView(this);
        subtitle.setText("Опиши обои своей мечты"); subtitle.setTextSize(17);
        subtitle.setTextColor(Color.LTGRAY); subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, new LinearLayout.LayoutParams(-1, dp(48)));

        EditText prompt = new EditText(this);
        prompt.setHint("Например: неоновый город под дождём, кинематографичный стиль...");
        prompt.setTextColor(Color.WHITE); prompt.setHintTextColor(Color.GRAY);
        prompt.setTextSize(16); prompt.setGravity(Gravity.TOP);
        prompt.setPadding(dp(16), dp(16), dp(16), dp(16));
        prompt.setMinLines(4); prompt.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(120, 120, 170)));
        LinearLayout.LayoutParams promptParams = new LinearLayout.LayoutParams(-1, dp(150));
        promptParams.topMargin = dp(20); root.addView(prompt, promptParams);

        Button generate = new Button(this);
        generate.setText("Создать обои");
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(56));
        buttonParams.topMargin = dp(22); root.addView(generate, buttonParams);

        TextView status = new TextView(this);
        status.setText("Локальный ИИ-движок готовится к подключению.\nГенерация будет выполняться на телефоне без платных API.");
        status.setTextSize(14); status.setTextColor(Color.rgb(190, 195, 215));
        status.setGravity(Gravity.CENTER); status.setPadding(dp(8), dp(20), dp(8), dp(8));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        TextView footer = new TextView(this);
        footer.setText("Версия 0.1 • Huawei / EMUI 15"); footer.setTextColor(Color.GRAY);
        footer.setTextSize(12); footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = new LinearLayout.LayoutParams(-1, -2);
        footerParams.topMargin = dp(30); root.addView(footer, footerParams);

        generate.setOnClickListener(v -> {
            if (prompt.getText().toString().trim().isEmpty()) {
                Toast.makeText(this, "Сначала опиши, какие обои хочешь", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Движок локальной генерации ещё подключается — изображение пока не создано", Toast.LENGTH_LONG).show();
            }
        });
        setContentView(root);
    }
}
