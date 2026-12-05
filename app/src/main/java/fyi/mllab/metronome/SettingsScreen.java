package fyi.mllab.metronome;

import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;

final class SettingsScreen extends ToolScreen {
    SettingsScreen(MainActivity host) {
        super(host);
        addView(host.screenHeader(R.string.settings, null),
                new LinearLayout.LayoutParams(MATCH, dp(64)));

        ScrollView scroll = new ScrollView(host);
        scroll.setBackgroundColor(CANVAS);
        scroll.setFillViewport(true);
        addView(scroll, new LinearLayout.LayoutParams(MATCH, 0, 1));

        LinearLayout content = column();
        content.setPadding(dp(24), dp(16), dp(24), 0);
        scroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));

        Switch flash = new Switch(host);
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
    }

    private boolean flashEnabled() {
        return preferences.getBoolean(FLASH, true);
    }
}
