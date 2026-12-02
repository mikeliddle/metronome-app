package fyi.mllab.metronome;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;

public final class SettingsActivity extends MetronomeActivity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(CANVAS);
        fitSystemBars(scroll, 24, 8);

        LinearLayout content = column();
        scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
        var back = button(R.string.back_to_metronome, MUTED, Color.TRANSPARENT, 12);
        back.setOnClickListener(v -> finish());
        var backParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        backParams.gravity = Gravity.START;
        content.addView(back, backParams);

        var heading = label(R.string.settings, 32, INK, "sans-serif-medium");
        heading.setPadding(0, dp(20), 0, dp(24));
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        content.addView(heading);

        Switch flash = new Switch(this);
        flash.setText(R.string.full_screen_flash);
        flash.setTextColor(INK);
        flash.setTextSize(18);
        flash.setMinHeight(dp(56));
        flash.setChecked(flashEnabled());
        flash.setOnCheckedChangeListener((control, enabled) ->
                preferences.edit().putBoolean(FLASH, enabled).apply());
        content.addView(flash, new LinearLayout.LayoutParams(MATCH, WRAP));

        var description = label(R.string.flash_settings_description, 15, MUTED, "sans-serif");
        description.setPadding(0, dp(4), 0, dp(16));
        content.addView(description, new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(scroll);
    }
}
