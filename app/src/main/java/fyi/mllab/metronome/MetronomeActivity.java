package fyi.mllab.metronome;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.view.ViewCompat;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

abstract class MetronomeActivity extends Activity {
    static final int CANVAS = 0xff151c36;
    static final int PAD = 0xff252f55;
    static final int INK = 0xfff1f0ff;
    static final int MUTED = 0xffbdc7ed;
    static final int PEACH = 0xffffbd9b;
    static final int LINE = 0xff566798;
    static final String FLASH = "full_screen_flash";
    static final String NOTICE = "flash_notice_acknowledged";
    static final String TEMPO = "tempo";
    static final int NAV_METRONOME = 1;
    static final int NAV_LYRICS = 2;
    static final int NAV_TUNER = 3;
    static final int NAV_SETTINGS = 4;
    static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    SharedPreferences preferences;
    private BottomNavigationView bottomNav;
    private int selectedNavigationItemId;

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        preferences = getSharedPreferences("metronome", MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);
    }

    @SuppressWarnings("deprecation")
    void fitSystemBars(View view, int horizontal, int vertical) {
        view.setOnApplyWindowInsetsListener((target, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                var controller = target.getWindowInsetsController();
                if (controller != null) {
                    controller.setSystemBarsAppearance(0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
                target.setPadding(safe.left + dp(horizontal), safe.top + dp(vertical),
                        safe.right + dp(horizontal), safe.bottom + dp(vertical));
            } else {
                target.setPadding(insets.getSystemWindowInsetLeft() + dp(horizontal),
                        insets.getSystemWindowInsetTop() + dp(vertical),
                        insets.getSystemWindowInsetRight() + dp(horizontal),
                        insets.getSystemWindowInsetBottom() + dp(vertical));
            }
            return insets;
        });
    }

    boolean flashEnabled() {
        return preferences.getBoolean(FLASH, true);
    }

    LinearLayout screenHeader(int titleResource, View action) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(24), 0, dp(24), 0);
        header.setMinimumHeight(dp(64));

        TextView title = label(titleResource, 24, INK, "sans-serif-medium");
        title.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        header.addView(title, new LinearLayout.LayoutParams(0, MATCH, 1));
        if (action != null) header.addView(action, new LinearLayout.LayoutParams(WRAP, WRAP));
        return header;
    }

    BottomNavigationView bottomNavigation(int selectedItemId) {
        BottomNavigationView navigation = new BottomNavigationView(this);
        bottomNav = navigation;
        selectedNavigationItemId = selectedItemId;
        navigation.setBackgroundTintList(ColorStateList.valueOf(CANVAS));
        navigation.setItemIconTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{PEACH, MUTED}));
        navigation.setItemTextColor(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[0]},
                new int[]{PEACH, MUTED}));
        navigation.setItemRippleColor(ColorStateList.valueOf(0x33ffffff));
        navigation.setItemActiveIndicatorColor(ColorStateList.valueOf(PAD));
        navigation.setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        navigation.setItemHorizontalTranslationEnabled(false);
        navigation.setItemIconSize(dp(24));
        navigation.setItemPaddingTop(dp(12));
        navigation.setItemPaddingBottom(dp(16));
        navigation.setMinimumHeight(dp(80));
        ViewCompat.setOnApplyWindowInsetsListener(navigation, (view, insets) -> insets);
        navigation.getMenu().add(0, NAV_METRONOME, 0, R.string.nav_metronome).setIcon(R.drawable.ic_metronome);
        navigation.getMenu().add(0, NAV_LYRICS, 1, R.string.nav_lyrics).setIcon(R.drawable.ic_lyrics);
        navigation.getMenu().add(0, NAV_TUNER, 2, R.string.nav_tuner).setIcon(R.drawable.ic_tuner);
        navigation.getMenu().add(0, NAV_SETTINGS, 3, R.string.settings).setIcon(R.drawable.ic_settings);
        ViewGroup items = navigation.getMenuViewGroup();
        items.setMinimumHeight(dp(80));
        for (int index = 0; index < items.getChildCount(); index++) {
            items.getChildAt(index).setMinimumHeight(dp(80));
        }
        navigation.setSelectedItemId(selectedItemId);
        navigation.setOnItemSelectedListener(item -> {
            if (item.getItemId() == selectedNavigationItemId) return true;
            if (this instanceof MainActivity main) {
                main.selectDestination(item.getItemId());
                return true;
            }
            return false;
        });
        return navigation;
    }

    void setBottomNavigationSelection(int itemId) {
        selectedNavigationItemId = itemId;
        if (bottomNav != null) bottomNav.setSelectedItemId(itemId);
    }

    void setBottomNavigationVisible(boolean visible) {
        if (bottomNav != null) bottomNav.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    TextView label(int text, int size, int color, String font) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(font, Typeface.NORMAL));
        return view;
    }

    Button button(int text, int color, int fill, int radius) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(15);
        button.setTextColor(color);
        button.setAllCaps(false);
        button.setMinWidth(dp(48));
        button.setMinimumWidth(dp(48));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(16), 0, dp(16), 0);
        button.setStateListAnimator(null);
        button.setBackground(ripple(fill, radius));
        return button;
    }

    RippleDrawable ripple(int fill, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x19ffffff),
                fill == Color.TRANSPARENT ? null : shape(fill, radius),
                shape(Color.WHITE, radius));
    }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        return background;
    }
}
