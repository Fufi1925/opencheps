package com.opencheps.ui;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import org.json.JSONArray;
import org.json.JSONObject;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.opencheps.R;
import com.opencheps.capture.ScreenCaptureService;
import com.opencheps.util.LocalImage;
import com.opencheps.util.Prefs;

public class MainActivity extends AppCompatActivity {
    public static final String ACTION_SHOW_ANALYSIS = "com.opencheps.SHOW_ANALYSIS";
    private com.google.android.material.tabs.TabLayout settingsTabs;
    private Button btnOverlay,btnStart,btnStop;
    private TextView status,analysisStatus,analysisMove,thinkLabel,profileName,greeting;
    private TextView statSessions,statMoves,statAnalyses,profileSessions,profileAnalyses;
    private RadioGroup sideGroup;
    private SeekBar thinkBar;
    private SwitchCompat moveText,turnControls,stats;
    private BottomNavigationView nav;
    private ScrollView scroll;
    private SharedPreferences prefs;
    private MediaProjectionManager mpm;
    private boolean binding,starting;
    private String tr(String s){return com.opencheps.util.LocaleText.t(this,s);}
    @Override protected void attachBaseContext(android.content.Context c){super.attachBaseContext(com.opencheps.util.LocaleText.wrap(c));}
    private boolean imageForPost;
    private String draftImage="";
    private static final int[] AVATARS={R.drawable.brand_knight,R.drawable.avatar_0,R.drawable.avatar_1,R.drawable.avatar_2,R.drawable.avatar_3,R.drawable.avatar_4};
    private final ActivityResultLauncher<String> photoPicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
        if(uri==null){if(imageForPost)composePost();return;}
        String filename=imageForPost?"post_"+java.util.UUID.randomUUID()+".jpg":"avatar.jpg";
        if(!LocalImage.save(this, uri, filename)){toast(tr("Unable to read image"));if(imageForPost)composePost();return;}
        if(imageForPost){if(!draftImage.isEmpty())new File(getFilesDir(),draftImage).delete();draftImage=filename;composePost();}
        else{prefs.edit().putInt(Prefs.KEY_AVATAR,-1).apply();updateAvatar();}
    });
    private final ActivityResultLauncher<String> notificationPermission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{});
    private final ActivityResultLauncher<Intent> overlayPermission=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{refresh();});
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){@Override public void run(){refresh();handler.postDelayed(this,500);}};
    private final ActivityResultLauncher<Intent> projectionLauncher=registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),r->{
            if(r.getResultCode()!=Activity.RESULT_OK||r.getData()==null){starting=false;refresh();toast(tr("Screen capture not granted"));return;}
            if(ScreenCaptureService.isRunning()){starting=false;refresh();return;}
            Intent svc=new Intent(this,ScreenCaptureService.class);
            svc.putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,r.getResultCode());
            svc.putExtra(ScreenCaptureService.EXTRA_RESULT_DATA,r.getData());
            svc.putExtra(ScreenCaptureService.EXTRA_USER_SIDE,Prefs.userSide(this));
            try{startForegroundService(svc);starting=true;handler.postDelayed(()->{starting=false;refresh();},2000);refresh();moveTaskToBack(true);}
            catch(Exception e){starting=false;refresh();toast(tr("Could not start analysis"));}
        });

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!Prefs.get(this).getBoolean(Prefs.KEY_SETUP,false)){startActivity(new Intent(this,SetupActivity.class));finish();return;}
        setContentView(R.layout.activity_main);
        prefs=Prefs.get(this);
        applyWindowPrivacy(getWindow());
        if(state!=null){imageForPost=state.getBoolean("imageForPost");draftImage=state.getString("draftImage","");draftText=state.getString("draftText","");}
        mpm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        btnOverlay=findViewById(R.id.btnOverlay);btnStart=findViewById(R.id.btnStart);btnStop=findViewById(R.id.btnStop);
        status=findViewById(R.id.status);analysisStatus=findViewById(R.id.analysisStatus);analysisMove=findViewById(R.id.analysisMove);
        thinkLabel=findViewById(R.id.thinkLabel);profileName=findViewById(R.id.profileName);greeting=findViewById(R.id.greeting);
        statSessions=findViewById(R.id.statSessions);statMoves=findViewById(R.id.statMoves);statAnalyses=findViewById(R.id.statAnalyses);
        profileSessions = findViewById(R.id.profileSessions);
        profileAnalyses = findViewById(R.id.profileAnalyses);
        sideGroup=findViewById(R.id.sideGroup);thinkBar=findViewById(R.id.thinkBar);
        moveText=findViewById(R.id.switchMoveText);turnControls=findViewById(R.id.switchTurnControls);stats=findViewById(R.id.switchStats);
        nav=findViewById(R.id.bottomNav);scroll=findViewById(R.id.pageScroll);
        thinkBar.setMax(2700);loadPrefs();
        nav.setOnItemSelectedListener(item->{showPage(item.getItemId());return true;});
        nav.setSelectedItemId(ACTION_SHOW_ANALYSIS.equals(getIntent().getAction()) ? R.id.navAnalysis
                : state == null ? R.id.navHome : state.getInt("tab", R.id.navHome));
        showPage(nav.getSelectedItemId());
        setupOverlaySettings(state);
        findViewById(R.id.homeAnalysis).setOnClickListener(v -> nav.setSelectedItemId(R.id.navAnalysis));
        findViewById(R.id.homeSettings).setOnClickListener(v -> nav.setSelectedItemId(R.id.navSettings));
        findViewById(R.id.profileSettings).setOnClickListener(v->nav.setSelectedItemId(R.id.navSettings));
        findViewById(R.id.btnProfilePosts).setOnClickListener(v->nav.setSelectedItemId(R.id.navPosts));
        btnOverlay.setOnClickListener(v->requestOverlay());
        btnStart.setOnClickListener(v->{
            if(starting||ScreenCaptureService.isRunning())return;
            if(!Settings.canDrawOverlays(this)){nav.setSelectedItemId(R.id.navSettings);return;}
            starting=true;refresh();projectionLauncher.launch(mpm.createScreenCaptureIntent());
        });
        btnStop.setOnClickListener(v->{stopService(new Intent(this,ScreenCaptureService.class));starting=false;refresh();});
        sideGroup.setOnCheckedChangeListener((group, id) -> {
            if (!binding) Prefs.setUserSide(this,
                    id == R.id.sideBlack ? "b" : id == R.id.sideWhite ? "w" : Prefs.AUTO_SIDE);
        });
        thinkBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int v,boolean user){int ms=v+300;thinkLabel.setText(tr("Think time: ")+ms+" ms");if(!binding)prefs.edit().putInt(Prefs.KEY_THINK_MS,ms).apply();}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        });
        moveText.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_MOVE_TEXT,v).apply();});
        turnControls.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_TURN_CONTROLS,v).apply();});
        stats.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_STATS,v).apply();});
        findViewById(R.id.btnEditProfile).setOnClickListener(v->editProfile());
        findViewById(R.id.btnDeleteProfile).setOnClickListener(v->confirm(tr("Remove local profile?"),tr("Your display name and profile picture will be removed. Local drafts remain."),()->{prefs.edit().remove(Prefs.KEY_PROFILE).remove(Prefs.KEY_ONBOARDED).remove(Prefs.KEY_AVATAR).apply();new File(getFilesDir(),"avatar.jpg").delete();updateAvatar();refresh();}));
        findViewById(R.id.btnResetStats).setOnClickListener(v->confirm(tr("Clear statistics?"),tr("Stored session, move and analysis counts will be removed."),()->{Prefs.resetStats(this);refresh();}));
        findViewById(R.id.btnResetSettings).setOnClickListener(v->confirm(tr("Reset preferences?"),tr("Engine, player and overlay settings will return to defaults."),()->{
            prefs.edit().remove(Prefs.KEY_USER_SIDE).remove(Prefs.KEY_THINK_MS).remove(Prefs.KEY_MOVE_TEXT).remove(Prefs.KEY_TURN_CONTROLS).remove(Prefs.KEY_STATS).remove(Prefs.KEY_STATUS).remove(Prefs.KEY_SIDE).remove(Prefs.KEY_SOURCE).remove(Prefs.KEY_TARGET)
                    .remove(Prefs.KEY_SYSTEM_STATUS).remove(Prefs.KEY_PANEL_WIDTH)
                    .remove(Prefs.KEY_PANEL_OPACITY).remove(Prefs.KEY_HIGHLIGHT_COLOR)
                    .remove(Prefs.KEY_HIGHLIGHT_WEIGHT).remove(Prefs.KEY_SHOW_HIGHLIGHTS).remove(Prefs.KEY_STREAM_PRIVACY).apply();
            applyWindowPrivacy(getWindow());
            loadPrefs();loadExtraToggles();loadOverlayAppearance();refresh();
        }));
        findViewById(R.id.btnGithub).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/Fufi1925/opencheps")));}catch(Exception e){toast(tr("No browser available"));}});
        findViewById(R.id.btnLanguage).setOnClickListener(v -> showProtectedDialog(
            new AlertDialog.Builder(this).setTitle(tr("Choose language"))
                .setItems(new String[]{"Deutsch", tr("English")}, (dialog, choice) -> {
                    prefs.edit().putString(Prefs.KEY_LANGUAGE, choice == 0 ? "de" : "en").apply();
                    recreate();
                }).create()));
        findViewById(R.id.btnAvatar).setOnClickListener(v->chooseAvatar());
        findViewById(R.id.btnNewPost).setOnClickListener(v->composePost());
        findViewById(R.id.btnNotifications).setOnClickListener(v->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        bindToggle(R.id.switchStatus,Prefs.KEY_STATUS);bindToggle(R.id.switchSide,Prefs.KEY_SIDE);
        bindToggle(R.id.switchSource,Prefs.KEY_SOURCE);bindToggle(R.id.switchTarget,Prefs.KEY_TARGET);
        bindToggle(R.id.switchHighlights, Prefs.KEY_SHOW_HIGHLIGHTS);
        updateAvatar();renderPosts();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (nav != null && ACTION_SHOW_ANALYSIS.equals(intent.getAction())) {
            nav.setSelectedItemId(R.id.navAnalysis);
        }
    }

    private void setupOverlaySettings(Bundle state) {
        settingsTabs = findViewById(R.id.settingsTabs);
        settingsTabs.addTab(settingsTabs.newTab().setText(R.string.settings_general));
        settingsTabs.addTab(settingsTabs.newTab().setText(R.string.settings_overlay_tab));
        settingsTabs.addTab(settingsTabs.newTab().setText("Beta"));
        settingsTabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout.OnTabSelectedListener() {
            @Override public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) {
                int tabIndex = tab.getPosition();
                findViewById(R.id.settingsGeneral).setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
                findViewById(R.id.settingsOverlay).setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
                findViewById(R.id.settingsBeta).setVisibility(tabIndex == 2 ? View.VISIBLE : View.GONE);
                scroll.scrollTo(0, 0);
            }
            @Override public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
            @Override public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) {}
        });
        if (state != null) settingsTabs.selectTab(settingsTabs.getTabAt(state.getInt("settingsTab")));

        bindAppearanceSlider(R.id.panelWidth, R.id.panelWidthLabel, R.string.overlay_width,
                Prefs.KEY_PANEL_WIDTH, 240, 344, 4);
        bindAppearanceSlider(R.id.panelOpacity, R.id.panelOpacityLabel, R.string.overlay_opacity,
                Prefs.KEY_PANEL_OPACITY, 40, 100, 5);
        bindAppearanceSlider(R.id.highlightWeight, R.id.highlightWeightLabel, R.string.overlay_weight,
                Prefs.KEY_HIGHLIGHT_WEIGHT, 50, 150, 5);
        findViewById(R.id.highlightColor).setOnClickListener(v ->
            HighlightColorSheet.open(this, Prefs.highlightColor(this), color -> {
                prefs.edit().putInt(Prefs.KEY_HIGHLIGHT_COLOR, color).apply();
                updateHighlightColor();
            }));
        SwitchCompat privacy = findViewById(R.id.switchStreamPrivacy);
        privacy.setOnCheckedChangeListener((button, checked) -> {
            if (binding) return;
            prefs.edit().putBoolean(Prefs.KEY_STREAM_PRIVACY, checked).apply();
            applyWindowPrivacy(getWindow());
        });
        SwitchCompat live = findViewById(R.id.switchSystemStatus);
        live.setOnCheckedChangeListener((button, checked) -> {
            if (binding) return;
            prefs.edit().putBoolean(Prefs.KEY_SYSTEM_STATUS, checked).apply();
            if (checked && android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
            }
        });
        findViewById(R.id.btnLiveNotifications).setOnClickListener(v ->
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
        loadOverlayAppearance();
    }

    private void bindAppearanceSlider(int id, int labelId, int format, String key, int min, int max, int step) {
        SeekBar slider = findViewById(id);
        TextView label = findViewById(labelId);
        slider.setMax((max - min) / step);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = min + progress * step;
                label.setText(getString(format, value));
                if (fromUser) prefs.edit().putInt(key, value).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
    }

    private void setAppearanceSlider(int id, int labelId, int format, int value, int min, int step) {
        ((SeekBar) findViewById(id)).setProgress((value - min) / step);
        ((TextView) findViewById(labelId)).setText(getString(format, value));
    }

    private void updateHighlightColor() {
        Button button = findViewById(R.id.highlightColor);
        int color = Prefs.highlightColor(this);
        button.setText(getString(R.string.overlay_color,
                String.format(java.util.Locale.ROOT, "#%06X", color & 0xFFFFFF)));
        android.graphics.drawable.GradientDrawable dot = new android.graphics.drawable.GradientDrawable();
        dot.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setBounds(0, 0, dp(18), dp(18));
        button.setCompoundDrawablesRelative(dot, null, null, null);
        button.setCompoundDrawablePadding(dp(8));
    }

    private void applyWindowPrivacy(android.view.Window window) {
        if (window == null) return;
        int secure = android.view.WindowManager.LayoutParams.FLAG_SECURE;
        if (Prefs.streamPrivacy(this)) window.addFlags(secure);
        else window.clearFlags(secure);
    }

    private BottomSheetDialog protectedSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        applyWindowPrivacy(dialog.getWindow());
        return dialog;
    }

    private void showProtectedDialog(AlertDialog dialog) {
        applyWindowPrivacy(dialog.getWindow());
        dialog.show();
    }

    private void loadOverlayAppearance() {
        setAppearanceSlider(R.id.panelWidth, R.id.panelWidthLabel, R.string.overlay_width,
                prefs.getInt(Prefs.KEY_PANEL_WIDTH, Prefs.PANEL_WIDTH_DEFAULT), 240, 4);
        setAppearanceSlider(R.id.panelOpacity, R.id.panelOpacityLabel, R.string.overlay_opacity,
                prefs.getInt(Prefs.KEY_PANEL_OPACITY, Prefs.PANEL_OPACITY_DEFAULT), 40, 5);
        setAppearanceSlider(R.id.highlightWeight, R.id.highlightWeightLabel, R.string.overlay_weight,
                prefs.getInt(Prefs.KEY_HIGHLIGHT_WEIGHT, Prefs.HIGHLIGHT_WEIGHT_DEFAULT), 50, 5);
        updateHighlightColor();
        binding = true;
        ((SwitchCompat) findViewById(R.id.switchStreamPrivacy)).setChecked(Prefs.streamPrivacy(this));
        ((SwitchCompat) findViewById(R.id.switchSystemStatus)).setChecked(
                prefs.getBoolean(Prefs.KEY_SYSTEM_STATUS, false));
        binding = false;
    }

    private void showPage(int id){
        findViewById(R.id.pageHome).setVisibility(id==R.id.navHome?View.VISIBLE:View.GONE);
        findViewById(R.id.pageAnalysis).setVisibility(id==R.id.navAnalysis?View.VISIBLE:View.GONE);
        findViewById(R.id.pageSettings).setVisibility(id==R.id.navSettings?View.VISIBLE:View.GONE);
        findViewById(R.id.pageProfile).setVisibility(id==R.id.navProfile?View.VISIBLE:View.GONE);
        findViewById(R.id.pagePosts).setVisibility(id==R.id.navPosts?View.VISIBLE:View.GONE);
        scroll.scrollTo(0,0);refresh();

        if(id==R.id.navPosts)renderPosts();
    }
    private void loadPrefs(){
        binding=true;
        String side = Prefs.userSide(this);
        sideGroup.check("b".equals(side) ? R.id.sideBlack : "w".equals(side) ? R.id.sideWhite : R.id.sideAuto);
        int ms=Math.max(300,Math.min(3000,Prefs.thinkMs(this)));thinkBar.setProgress(ms-300);thinkLabel.setText(tr("Think time: ")+ms+" ms");
        moveText.setChecked(prefs.getBoolean(Prefs.KEY_MOVE_TEXT,true));turnControls.setChecked(prefs.getBoolean(Prefs.KEY_TURN_CONTROLS,true));stats.setChecked(prefs.getBoolean(Prefs.KEY_STATS,true));binding=false;
    }
    private void refresh(){
        if(nav==null)return;
        boolean running=ScreenCaptureService.isRunning(),allowed=Settings.canDrawOverlays(this);
        if(running)starting=false;
        String current=running?com.opencheps.util.LocaleText.status(this,ScreenCaptureService.getSessionStatus()):starting?tr("Starting…"):tr("Idle");
        status.setText(current);analysisStatus.setText(current);
        String move=running?com.opencheps.util.LocaleText.status(this,ScreenCaptureService.getSessionMove()):"";
        analysisMove.setText(move.isEmpty()?tr("No active recommendation"):move);
        btnOverlay.setEnabled(!allowed);btnOverlay.setText(allowed?tr("Overlay permission granted"):tr("Grant overlay permission"));
        btnStart.setVisibility(running ? View.GONE : View.VISIBLE);
        btnStart.setEnabled(!running && !starting);
        btnStop.setVisibility(running ? View.VISIBLE : View.GONE);
        statSessions.setText(Long.toString(prefs.getLong(Prefs.KEY_SESSIONS,0L)));statMoves.setText(Long.toString(prefs.getLong(Prefs.KEY_MOVES,0L)));statAnalyses.setText(Long.toString(prefs.getLong(Prefs.KEY_ANALYSES,0L)));
        profileSessions.setText(statSessions.getText());
        profileAnalyses.setText(statAnalyses.getText());
        String name=prefs.getString(Prefs.KEY_PROFILE,"").trim();profileName.setText(name.isEmpty()?tr("Guest"):name);greeting.setText(name.isEmpty()?tr("Ready to practice"):tr("Welcome, ")+name);
    }
    private void requestOverlay(){if(!Settings.canDrawOverlays(this))overlayPermission.launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
    private void bindToggle(int id,String key){SwitchCompat v=findViewById(id);v.setChecked(prefs.getBoolean(key,true));v.setOnCheckedChangeListener((b,on)->{if(!binding)prefs.edit().putBoolean(key,on).apply();});}
    private void loadExtraToggles(){binding=true;int[] ids={R.id.switchStatus,R.id.switchSide,R.id.switchSource,R.id.switchTarget,R.id.switchHighlights};String[] keys={Prefs.KEY_STATUS,Prefs.KEY_SIDE,Prefs.KEY_SOURCE,Prefs.KEY_TARGET,Prefs.KEY_SHOW_HIGHLIGHTS};for(int i=0;i<ids.length;i++)((SwitchCompat)findViewById(ids[i])).setChecked(prefs.getBoolean(keys[i],true));binding=false;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout sheetBody(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(24),dp(20),dp(24),dp(28));return l;}
    private TextView heading(String value){TextView t=new TextView(this);t.setText(value);t.setTextSize(24);t.setTextColor(0xFFFAFAFA);return t;}
    private TextView detail(String value){TextView t=new TextView(this);t.setText(value);t.setTextSize(14);t.setTextColor(0xFFB0B0B5);t.setPadding(0,dp(8),0,dp(12));return t;}
    private Button action(String title,Runnable run){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->run.run());return b;}
    private void updateAvatar(){ImageView v=findViewById(R.id.profileAvatar);int n=prefs.getInt(Prefs.KEY_AVATAR,0);File f=new File(getFilesDir(),"avatar.jpg");if(n==-1&&f.exists())v.setImageBitmap(BitmapFactory.decodeFile(f.getPath()));else v.setImageResource(AVATARS[Math.max(0,Math.min(n,AVATARS.length-1))]);}
    private void chooseAvatar(){BottomSheetDialog dialog=protectedSheet();LinearLayout l=sheetBody();l.addView(heading(tr("Profile picture")));l.addView(detail(tr("Choose a preset or a photo from your device.")));LinearLayout row=new LinearLayout(this);for(int i=0;i<AVATARS.length;i++){final int index=i;ImageView image=new ImageView(this);image.setImageResource(AVATARS[i]);image.setContentDescription("Avatar "+(i+1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(60),1);lp.setMargins(dp(3),0,dp(3),0);row.addView(image,lp);image.setOnClickListener(v->{prefs.edit().putInt(Prefs.KEY_AVATAR,index).apply();new File(getFilesDir(),"avatar.jpg").delete();updateAvatar();dialog.dismiss();});}l.addView(row);l.addView(action(tr("Choose photo"),()->{dialog.dismiss();imageForPost=false;photoPicker.launch("image/*");}));dialog.setContentView(l);dialog.show();}
    private JSONArray posts(){try{return new JSONArray(prefs.getString(Prefs.KEY_POSTS,"[]"));}catch(Exception e){return new JSONArray();}}
    private String draftText="";
    private void composePost(){BottomSheetDialog dialog=protectedSheet();LinearLayout l=sheetBody();l.addView(heading(tr("Create post")));l.addView(detail(tr("Private local draft. Public uploads are coming soon.")));EditText body=new EditText(this);body.setHint(tr("Write something…"));body.setText(draftText);body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});l.addView(body);if(!draftImage.isEmpty()){ImageView image=new ImageView(this);image.setImageBitmap(BitmapFactory.decodeFile(new File(getFilesDir(),draftImage).getPath()));image.setAdjustViewBounds(true);image.setMaxHeight(dp(200));l.addView(image);}l.addView(action(tr("Choose image"),()->{draftText=body.getText().toString();dialog.dismiss();imageForPost=true;photoPicker.launch("image/*");}));l.addView(action(tr("Save locally"),()->{String text=body.getText().toString().trim();if(text.isEmpty()&&draftImage.isEmpty()){body.setError(tr("Add text or a picture"));return;}try{JSONArray a=posts();JSONObject item=new JSONObject();item.put("text",text);item.put("image",draftImage);item.put("time",System.currentTimeMillis());a.put(item);prefs.edit().putString(Prefs.KEY_POSTS,a.toString()).apply();draftImage="";draftText="";dialog.dismiss();renderPosts();}catch(Exception e){toast(tr("Unable to save draft"));}}));l.addView(action(tr("Discard"),()->{if(!draftImage.isEmpty())new File(getFilesDir(),draftImage).delete();draftImage="";draftText="";dialog.dismiss();}));dialog.setContentView(l);dialog.show();}
    private void renderPosts(){LinearLayout list=findViewById(R.id.postList);list.removeAllViews();JSONArray a=posts();((TextView)findViewById(R.id.profilePostCount)).setText(Integer.toString(a.length()));if(a.length()==0){list.addView(detail(tr("No posts yet.")));return;}for(int i=a.length()-1;i>=0;i--){JSONObject item=a.optJSONObject(i);if(item==null)continue;final int index=i;LinearLayout c=sheetBody();c.setBackgroundResource(R.drawable.dashboard_card);c.addView(detail(item.optString("text")));String img=item.optString("image");if(!img.isEmpty()&&new File(getFilesDir(),img).exists()){ImageView v=new ImageView(this);v.setImageBitmap(BitmapFactory.decodeFile(new File(getFilesDir(),img).getPath()));v.setAdjustViewBounds(true);v.setMaxHeight(dp(220));c.addView(v);}c.addView(action(tr("Delete draft"),()->confirm(tr("Delete draft?"),tr("This removes the local post."),()->{JSONArray current=posts();JSONObject removed=current.optJSONObject(index);if(removed!=null){String image=removed.optString("image");if(!image.isEmpty())new File(getFilesDir(),image).delete();}current.remove(index);prefs.edit().putString(Prefs.KEY_POSTS,current.toString()).apply();renderPosts();})));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);list.addView(c,lp);}}
    private void editProfile(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint(tr("Display name"));input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});input.setText(prefs.getString(Prefs.KEY_PROFILE,""));
        showProtectedDialog(new AlertDialog.Builder(this).setTitle(tr("Edit local profile")).setView(input).setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Save"),(d,w)->{prefs.edit().putString(Prefs.KEY_PROFILE,input.getText().toString().trim()).apply();refresh();}).create());
    }
    private void confirm(String title,String message,Runnable action){showProtectedDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton(tr("Cancel"),null).setPositiveButton(tr("Confirm"),(d,w)->action.run()).create());}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override protected void onResume(){super.onResume();if(nav==null)return;loadPrefs();loadExtraToggles();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(nav==null)return;b.putInt("tab",nav.getSelectedItemId());if(settingsTabs!=null)b.putInt("settingsTab",settingsTabs.getSelectedTabPosition());b.putBoolean("imageForPost",imageForPost);b.putString("draftImage",draftImage);b.putString("draftText",draftText);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}