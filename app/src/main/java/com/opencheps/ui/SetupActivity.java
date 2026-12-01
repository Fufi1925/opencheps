package com.opencheps.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Build;
import android.provider.Settings;
import android.net.Uri;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.InputFilter;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import com.opencheps.R;
import com.opencheps.util.Prefs;

public class SetupActivity extends AppCompatActivity {
    private SharedPreferences prefs;
    private int step=0;
    private boolean de;
    private LinearLayout body,root;
    private EditText nameInput;
    private final int[] avatars={R.drawable.brand_knight,R.drawable.avatar_0,R.drawable.avatar_1,R.drawable.avatar_2,R.drawable.avatar_3,R.drawable.avatar_4};
    private final ActivityResultLauncher<String> notifications=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->render());
    private final ActivityResultLauncher<Intent> overlay=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),r->render());
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);prefs=Prefs.get(this);
        if(prefs.getBoolean(Prefs.KEY_SETUP,false)){finishSetup();return;}
        step=b==null?0:b.getInt("step",0);
        de="de".equals(prefs.getString(Prefs.KEY_LANGUAGE,"en"));render();
    }
    private String t(String en,String german){return de?german:en;}
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String value,int size,int color){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);return v;}
    private void gap(int height){View v=new View(this);body.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    private void heading(String title,String detail){TextView h=text(title,32,0xFFFAFAFA);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);body.addView(h);gap(10);body.addView(text(detail,16,0xFFA1A1AA));gap(24);}
    private void button(String text,boolean primary,Runnable action){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(primary?Color.BLACK:Color.WHITE);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primary?0xFFF4F4F5:0xFF27272A));b.setMinHeight(dp(54));b.setOnClickListener(v->action.run());body.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private void next(){step++;render();}
    private void render(){
        if(prefs==null||isFinishing())return;
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.BLACK);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);root.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(26),dp(32),dp(26),dp(28));scroll.addView(body);setContentView(root);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.brand_knight);body.addView(logo,new LinearLayout.LayoutParams(dp(54),dp(54)));gap(24);
        if(step==0){heading("Choose your language","Wähle deine Sprache · Select your language");button("Deutsch",false,()->choose("de"));button("English",false,()->choose("en"));return;}
        LinearLayout progress=new LinearLayout(this);for(int i=1;i<=4;i++){View v=new View(this);v.setBackground(bg(i<=step?0xFFE4E4E7:0xFF292929,4));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(4),1);lp.setMargins(0,0,dp(5),0);progress.addView(v,lp);}body.addView(progress);gap(14);body.addView(text(t("STEP ","SCHRITT ")+step+" / 4",12,0xFFA1A1AA));gap(20);
        if(step==1){heading(t("Welcome to OpenCheps","Willkommen bei OpenCheps"),t("A local chess analysis assistant powered by Stockfish 18. It recognises supported boards and shows one recommended move in an overlay.","Ein lokaler Schachassistent mit Stockfish 18. Er erkennt unterstützte Bretter und zeigt einen empfohlenen Zug im Overlay."));body.addView(text(t("Use it for practice or games where engine assistance is allowed.","Nutze ihn zum Üben oder in Partien, in denen Engine-Hilfe erlaubt ist."),15,0xFFA1A1AA));gap(24);button(t("Continue","Weiter"),true,this::next);}
        else if(step==2){heading(t("Permissions","Berechtigungen"),t("You decide what to allow. Overlay is needed for analysis; notifications are optional. No screenshots are uploaded.","Du entscheidest, was du erlaubst. Das Overlay ist für die Analyse nötig, Benachrichtigungen sind optional. Screenshots werden nicht hochgeladen."));button(Settings.canDrawOverlays(this)?t("Overlay allowed","Overlay erlaubt"):t("Allow overlay","Overlay erlauben"),false,()->{if(!Settings.canDrawOverlays(this))overlay.launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));});boolean granted=Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED;button(granted?t("Notifications allowed","Benachrichtigungen erlaubt"):t("Allow notifications","Benachrichtigungen erlauben"),false,()->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)notifications.launch(android.Manifest.permission.POST_NOTIFICATIONS);});gap(14);button(t("Continue","Weiter"),true,this::next);body.addView(text(t("You can change permissions later in Settings.","Berechtigungen kannst du später in den Einstellungen ändern."),13,0xFFA1A1AA));}
        else if(step==3){heading(t("Make it yours","Dein Profil"),t("Choose a display name and an avatar. Your profile stays on this device.","Wähle einen Anzeigenamen und Avatar. Dein Profil bleibt auf diesem Gerät."));nameInput=new EditText(this);nameInput.setSingleLine(true);nameInput.setHint(t("Display name (optional)","Anzeigename (optional)"));nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});nameInput.setText(prefs.getString(Prefs.KEY_PROFILE,""));body.addView(nameInput);gap(14);for(int row=0;row<2;row++){LinearLayout line=new LinearLayout(this);for(int col=0;col<3;col++){int i=row*3+col;ImageView image=new ImageView(this);image.setImageResource(avatars[i]);image.setPadding(dp(4),dp(4),dp(4),dp(4));image.setBackground(bg(i==prefs.getInt(Prefs.KEY_AVATAR,0)?0xFF83E8BB:0xFF242424,12));image.setContentDescription(t("Avatar ","Avatar ")+(i+1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(88),1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));line.addView(image,lp);image.setOnClickListener(v->{saveName();prefs.edit().putInt(Prefs.KEY_AVATAR,i).apply();new java.io.File(getFilesDir(),"avatar.jpg").delete();render();});}body.addView(line);}gap(12);button(t("Continue","Weiter"),true,()->{saveName();next();});}
        else{heading(t("You're ready","Alles bereit"),t("Open Home and start analysis. Android will ask for screen capture permission when you start. You can personalise your overlay in Settings.","Öffne Start und starte die Analyse. Android fragt dann nach der Bildschirmaufnahme. In den Einstellungen kannst du dein Overlay anpassen."));button(t("Open OpenCheps","OpenCheps öffnen"),true,this::finishSetup);}
        gap(10);button(t("Back","Zurück"),false,()->{if(step==3)saveName();step=Math.max(0,step-1);render();});
    }
    private void choose(String lang){prefs.edit().putString(Prefs.KEY_LANGUAGE,lang).apply();de="de".equals(lang);step=1;render();}
    private void saveName(){if(nameInput!=null)prefs.edit().putString(Prefs.KEY_PROFILE,nameInput.getText().toString().trim()).apply();}
    private void finishSetup(){prefs.edit().putBoolean(Prefs.KEY_SETUP,true).putBoolean(Prefs.KEY_ONBOARDED,true).apply();startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_NEW_TASK));finish();}
    @Override protected void onSaveInstanceState(Bundle b){if(step==3)saveName();b.putInt("step",step);super.onSaveInstanceState(b);}
    @Override public void onBackPressed(){if(step>0){if(step==3)saveName();step--;render();}else super.onBackPressed();}
}