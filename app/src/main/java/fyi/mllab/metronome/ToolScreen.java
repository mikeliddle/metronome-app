package fyi.mllab.metronome;

import android.content.SharedPreferences;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

abstract class ToolScreen extends LinearLayout {
    static final int CANVAS = MetronomeActivity.CANVAS;
    static final int PAD = MetronomeActivity.PAD;
    static final int INK = MetronomeActivity.INK;
    static final int MUTED = MetronomeActivity.MUTED;
    static final int PEACH = MetronomeActivity.PEACH;
    static final int LINE = MetronomeActivity.LINE;
    static final int MATCH = MetronomeActivity.MATCH;
    static final int WRAP = MetronomeActivity.WRAP;
    static final String FLASH = MetronomeActivity.FLASH;
    final MainActivity host;
    final SharedPreferences preferences;

    ToolScreen(MainActivity host) {
        super(host);
        this.host = host;
        preferences = host.preferences;
        setOrientation(VERTICAL);
        setBackgroundColor(MetronomeActivity.CANVAS);
    }

    int dp(int value) {
        return host.dp(value);
    }

    LinearLayout column() {
        return host.column();
    }

    TextView label(int text, int size, int color, String font) {
        return host.label(text, size, color, font);
    }

    Button button(int text, int color, int fill, int radius) {
        return host.button(text, color, fill, radius);
    }

    String getString(int resource) {
        return host.getString(resource);
    }

    String getString(int resource, Object... arguments) {
        return host.getString(resource, arguments);
    }
}
