package com.opencheps.ui;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.opencheps.R;
import com.opencheps.util.LocalImage;
import com.opencheps.util.Prefs;

import java.io.File;

public class SetupActivity extends AppCompatActivity {
    private static final int BACKGROUND = 0xFF101012;
    private static final int SURFACE = 0xFF1C1C20;
    private static final int BORDER = 0xFF3D3D45;
    private static final int ACCENT = 0xFFF0F0F3;
    private static final int WHITE = 0xFFF5F5F7;
    private static final int MUTED = 0xFFB4B4BD;
    private static final int[] AVATARS = {
        R.drawable.setup_knight, R.drawable.avatar_0, R.drawable.avatar_1,
        R.drawable.avatar_2, R.drawable.avatar_3, R.drawable.avatar_4
    };

    private SharedPreferences prefs;
    private int step;
    private boolean german;
    private LinearLayout body;
    private LinearLayout footer;
    private EditText nameInput;
    private ImageView profileImage;
    private final ImageView[] avatarChoices = new ImageView[AVATARS.length];

    private final ActivityResultLauncher<String> notifications = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), granted -> render());
    private final ActivityResultLauncher<Intent> overlay = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), result -> render());
    private final ActivityResultLauncher<String> photo = registerForActivityResult(
        new ActivityResultContracts.GetContent(), this::usePhoto);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = Prefs.get(this);
        if (Prefs.streamPrivacy(this)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (prefs.getBoolean(Prefs.KEY_SETUP, false)) {
            finishSetup();
            return;
        }
        step = state == null ? 0 : state.getInt("step");
        german = "de".equals(prefs.getString(Prefs.KEY_LANGUAGE, "en"));
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        render();
    }

    private void render() {
        if (prefs == null || isFinishing()) return;
        nameInput = null;
        profileImage = null;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        LinearLayout page = column();
        page.setBackgroundColor(BACKGROUND);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(24), dp(18), dp(24), dp(24));
        page.setFocusableInTouchMode(true);
        scroll.addView(page);

        // A maximum width keeps the layout readable in landscape and on tablets.
        body = column();
        footer = column();
        int width = Math.min(dp(440), Math.max(1, getResources().getDisplayMetrics().widthPixels - dp(48)));
        page.addView(body, new LinearLayout.LayoutParams(width, -2));
        page.addView(new View(this), new LinearLayout.LayoutParams(1, dp(24), 1));
        page.addView(footer, new LinearLayout.LayoutParams(width, -2));
        setContentView(scroll);

        header();
        switch (step) {
            case 0: showLanguage(); break;
            case 1: showProfile(); break;
            case 2: showPermissions(); break;
            default: showReady();
        }
    }

    private void header() {
        LinearLayout row = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.setup_knight);
        row.addView(logo, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView wordmark = label("OpenCheps", 17, WHITE);
        bold(wordmark);
        LinearLayout.LayoutParams wordmarkParams = new LinearLayout.LayoutParams(0, -2, 1);
        wordmarkParams.leftMargin = dp(10);
        row.addView(wordmark, wordmarkParams);
        if (step > 0) {
            TextView counter = label((step + 1) + " / 4", 14, MUTED);
            counter.setContentDescription(t("Step ", "Schritt ") + (step + 1) + t(" of 4", " von 4"));
            row.addView(counter);
        }
        body.addView(row);
        gap(body, 16);

        LinearLayout progress = row();
        progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        for (int i = 0; i < 4; i++) {
            View bar = new View(this);
            bar.setBackground(shape(i <= step ? ACCENT : BORDER, 3, 0));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(3), 1);
            if (i > 0) params.leftMargin = dp(6);
            progress.addView(bar, params);
        }
        body.addView(progress);
        gap(body, 26);
    }

    private void showLanguage() {
        hero(false);
        heading("Choose your language", "Wähle deine Sprache");
        languageOption("Deutsch", R.drawable.setup_flag_de, "de");
        gap(body, 10);
        languageOption("English", R.drawable.setup_flag_en, "en");
    }

    private void languageOption(String name, int flagRes, String language) {
        Button option = button(name, false, () -> {
            prefs.edit().putString(Prefs.KEY_LANGUAGE, language).apply();
            german = "de".equals(language);
            advance();
        });
        option.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        android.graphics.drawable.Drawable flag = getDrawable(flagRes);
        flag.setBounds(0, 0, dp(38), dp(26));
        option.setCompoundDrawablesRelative(flag, null, null, null);
        option.setCompoundDrawablePadding(dp(14));
        body.addView(option);
    }

    private void showProfile() {
        heading(t("Make it yours", "Mach es zu deinem."),
            t("Choose a picture and a display name. Your profile stays on this device.",
              "Wähle ein Bild und einen Anzeigenamen. Dein Profil bleibt auf diesem Gerät."));

        LinearLayout preview = row();
        preview.setBackground(shape(SURFACE, 24, BORDER));
        preview.setPadding(dp(14), dp(14), dp(14), dp(14));
        profileImage = new ImageView(this);
        profileImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        profileImage.setBackground(shape(BACKGROUND, 50, 0));
        profileImage.setClipToOutline(true);
        preview.addView(profileImage, new LinearLayout.LayoutParams(dp(60), dp(60)));

        LinearLayout field = column();
        LinearLayout.LayoutParams fieldParams = new LinearLayout.LayoutParams(0, -2, 1);
        fieldParams.leftMargin = dp(14);
        preview.addView(field, fieldParams);
        TextView nameLabel = label(t("Display name (optional)", "Anzeigename (optional)"), 13, MUTED);
        field.addView(nameLabel);
        nameInput = new EditText(this);
        nameInput.setId(View.generateViewId());
        nameLabel.setLabelFor(nameInput.getId());
        nameInput.setSingleLine(true);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        nameInput.setTextColor(WHITE);
        nameInput.setHintTextColor(MUTED);
        nameInput.setTextSize(18);
        nameInput.setHint(t("Your name", "Dein Name"));
        nameInput.setText(prefs.getString(Prefs.KEY_PROFILE, ""));
        nameInput.setBackgroundColor(Color.TRANSPARENT);
        nameInput.setPadding(0, dp(4), 0, dp(4));
        nameInput.setMinHeight(dp(48));
        nameInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.addView(nameInput, new LinearLayout.LayoutParams(-1, -2));
        body.addView(preview);
        gap(body, 18);

        for (int start = 0; start < AVATARS.length; start += 3) {
            LinearLayout choices = row();
            choices.setGravity(Gravity.CENTER);
            for (int i = start; i < start + 3; i++) {
                final int choice = i;
                ImageView avatar = new ImageView(this);
                avatarChoices[i] = avatar;
                avatar.setImageResource(AVATARS[i]);
                avatar.setScaleType(ImageView.ScaleType.FIT_CENTER);
                avatar.setPadding(dp(8), dp(8), dp(8), dp(8));
                avatar.setContentDescription(t("Avatar ", "Avatar ") + (i + 1));
                avatar.setFocusable(true);
                avatar.setOnClickListener(v -> {
                    prefs.edit().putInt(Prefs.KEY_AVATAR, choice).apply();
                    new File(getFilesDir(), "avatar.jpg").delete();
                    refreshAvatar();
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(60), dp(60));
                params.setMargins(dp(10), 0, dp(10), dp(8));
                choices.addView(avatar, params);
            }
            body.addView(choices);
        }
        refreshAvatar();
        body.addView(button(t("Choose a photo", "Eigenes Foto wählen"), false,
            () -> photo.launch("image/*")));
        navigation(t("Continue", "Weiter"), this::advance);
    }

    private void refreshAvatar() {
        int selected = prefs.getInt(Prefs.KEY_AVATAR, 0);
        if (selected == -1) {
            profileImage.setImageBitmap(BitmapFactory.decodeFile(new File(getFilesDir(), "avatar.jpg").getPath()));
        } else {
            profileImage.setImageResource(AVATARS[Math.max(0, Math.min(selected, AVATARS.length - 1))]);
        }
        for (int i = 0; i < avatarChoices.length; i++) {
            ImageView avatar = avatarChoices[i];
            avatar.setSelected(i == selected);
            avatar.setBackground(interactive(i == selected ? 0xFF32323A : SURFACE, 50,
                i == selected ? ACCENT : BORDER));
        }
    }

    private void usePhoto(Uri uri) {
        if (uri == null) return;
        if (LocalImage.save(this, uri, "avatar.jpg")) {
            prefs.edit().putInt(Prefs.KEY_AVATAR, -1).apply();
            if (profileImage != null) refreshAvatar();
        } else {
            Toast.makeText(this, t("Couldn’t open this photo.", "Dieses Foto konnte nicht geöffnet werden."),
                Toast.LENGTH_SHORT).show();
        }
    }

    private void showPermissions() {
        heading(t("Set up analysis", "Analyse einrichten"),
            t("OpenCheps analyses the board on your device. Android asks before each screen capture session.",
              "OpenCheps analysiert das Brett auf deinem Gerät. Android fragt vor jeder Bildschirmaufnahme nach."));
        permission(t("Overlay", "Overlay"),
            t("Shows move hints directly on the board.", "Zeigt Zughinweise direkt auf dem Brett."),
            Settings.canDrawOverlays(this), () -> overlay.launch(new Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gap(body, 12);
            permission(t("Notifications", "Benachrichtigungen"),
                t("Optional. See when analysis is running.", "Optional. Zeigt dir, wenn die Analyse läuft."),
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
                () -> notifications.launch(Manifest.permission.POST_NOTIFICATIONS));
        }
        navigation(t("Continue", "Weiter"), this::advance);
    }

    private void permission(String title, String detail, boolean allowed, Runnable request) {
        LinearLayout card = column();
        card.setBackground(shape(SURFACE, 22, BORDER));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView caption = label(title, 18, WHITE);
        bold(caption);
        card.addView(caption);
        gap(card, 4);
        card.addView(label(detail, 14, MUTED));
        gap(card, 10);
        Button action = button(allowed ? t("✓  Allowed", "✓  Erlaubt") : t("Allow", "Erlauben"), false, request);
        action.setContentDescription(title + ": " + action.getText());
        if (allowed) {
            action.setEnabled(false);
            action.setTextColor(ACCENT);
        }
        card.addView(action);
        body.addView(card);
    }

    private void showReady() {
        hero(true);
        heading(t("Ready to analyse", "Bereit für die Analyse"),
            t("Open the app and start analysis when you’re ready. Use move hints for practice or where engine assistance is allowed.",
              "Starte die Analyse, wenn du so weit bist. Nutze Zughinweise beim Üben oder wenn Engine-Hilfe erlaubt ist."));
        navigation(t("Open OpenCheps", "OpenCheps öffnen"), this::finishSetup);
    }

    private void hero(boolean ready) {
        ImageView artwork = new ImageView(this);
        artwork.setImageResource(ready ? R.drawable.setup_ready : R.drawable.setup_board);
        artwork.setScaleType(ImageView.ScaleType.FIT_CENTER);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF32323B, 0xFF19191E});
        background.setCornerRadius(dp(30));
        artwork.setBackground(background);
        artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(artwork, new LinearLayout.LayoutParams(-1, dp(152)));
        gap(body, 22);
    }

    private void heading(String title, String detail) {
        TextView heading = label(title, 34, WHITE);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        heading.setLetterSpacing(-0.035f);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        body.addView(heading);
        gap(body, 8);
        TextView description = label(detail, 16, MUTED);
        description.setLineSpacing(dp(2), 1);
        body.addView(description);
        gap(body, 22);
    }

    private void navigation(String title, Runnable action) {
        footer.addView(button(title, true, action));
        gap(footer, 6);
        Button back = button(t("Back", "Zurück"), false, this::goBack);
        back.setBackground(interactive(BACKGROUND, 28, 0));
        footer.addView(back);
    }

    private Button button(String title, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(title);
        button.setTextSize(16);
        button.setTextColor(primary ? BACKGROUND : WHITE);
        button.setLetterSpacing(0);
        button.setMinHeight(dp(54));
        button.setPadding(dp(18), dp(10), dp(18), dp(10));
        button.setBackgroundTintList(null);
        button.setBackground(interactive(primary ? ACCENT : SURFACE, 28, primary ? 0 : BORDER));
        button.setStateListAnimator(null);
        button.setOnClickListener(v -> action.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return button;
    }

    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        if (stroke != 0) background.setStroke(dp(1), stroke);
        return background;
    }

    private RippleDrawable interactive(int color, int radius, int stroke) {
        return new RippleDrawable(ColorStateList.valueOf(0x408B8B9A), shape(color, radius, stroke), null);
    }

    private TextView label(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private void bold(TextView view) {
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private void gap(LinearLayout target, int height) {
        target.addView(new View(this), new LinearLayout.LayoutParams(1, dp(height)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private String t(String english, String deutsch) {
        return german ? deutsch : english;
    }

    private void saveName() {
        if (nameInput != null) {
            prefs.edit().putString(Prefs.KEY_PROFILE, nameInput.getText().toString().trim()).apply();
        }
    }

    private void leaveStep() {
        saveName();
        if (nameInput != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(nameInput.getWindowToken(), 0);
        }
    }

    private void advance() {
        leaveStep();
        step++;
        render();
    }

    private void goBack() {
        leaveStep();
        step--;
        render();
    }

    private void finishSetup() {
        prefs.edit().putBoolean(Prefs.KEY_SETUP, true).putBoolean(Prefs.KEY_ONBOARDED, true).apply();
        startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        saveName();
        state.putInt("step", step);
        super.onSaveInstanceState(state);
    }

    @Override public void onBackPressed() {
        if (step > 0) goBack();
        else super.onBackPressed();
    }
}
