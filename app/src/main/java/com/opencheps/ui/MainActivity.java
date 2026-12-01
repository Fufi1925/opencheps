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
import java.io.FileOutputStream;
import java.io.InputStream;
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
import com.opencheps.util.Prefs;

public class MainActivity extends AppCompatActivity {
    private Button btnOverlay,btnStart,btnStop;
    private TextView status,analysisStatus,analysisMove,thinkLabel,profileName,greeting;
    private TextView statSessions,statMoves,statAnalyses;
    private RadioGroup sideGroup;
    private SeekBar thinkBar;
    private SwitchCompat moveText,turnControls,stats;
    private BottomNavigationView nav;
    private ScrollView scroll;
    private SharedPreferences prefs;
    private MediaProjectionManager mpm;
    private boolean binding,starting;
    private BottomSheetDialog onboarding;
    private boolean imageForPost;
    private String draftImage="";
    private static final int[] AVATARS={R.drawable.brand_knight,R.drawable.avatar_0,R.drawable.avatar_1,R.drawable.avatar_2,R.drawable.avatar_3};
    private final ActivityResultLauncher<String> photoPicker=registerForActivityResult(new ActivityResultContracts.GetContent(),uri->{
        if(uri==null){if(imageForPost)composePost();return;}
        String filename=imageForPost?"post_"+java.util.UUID.randomUUID()+".jpg":"avatar.jpg";
        if(!saveImage(uri,filename)){toast("Unable to read image");if(imageForPost)composePost();return;}
        if(imageForPost){if(!draftImage.isEmpty())new File(getFilesDir(),draftImage).delete();draftImage=filename;composePost();}
        else{prefs.edit().putInt(Prefs.KEY_AVATAR,-1).apply();updateAvatar();}
    });
    private final ActivityResultLauncher<String> notificationPermission=registerForActivityResult(new ActivityResultContracts.RequestPermission(),ok->{});
    private final ActivityResultLauncher<Intent> overlayPermission=registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),result->{refresh();});
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable ticker=new Runnable(){@Override public void run(){refresh();handler.postDelayed(this,500);}};
    private final ActivityResultLauncher<Intent> projectionLauncher=registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(),r->{
            if(r.getResultCode()!=Activity.RESULT_OK||r.getData()==null){starting=false;refresh();toast("Screen capture not granted");return;}
            if(ScreenCaptureService.isRunning()){starting=false;refresh();return;}
            Intent svc=new Intent(this,ScreenCaptureService.class);
            svc.putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,r.getResultCode());
            svc.putExtra(ScreenCaptureService.EXTRA_RESULT_DATA,r.getData());
            svc.putExtra(ScreenCaptureService.EXTRA_USER_SIDE,Prefs.userSide(this));
            try{startForegroundService(svc);starting=true;handler.postDelayed(()->{starting=false;refresh();},2000);refresh();moveTaskToBack(true);}
            catch(Exception e){starting=false;refresh();toast("Could not start analysis");}
        });

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);setContentView(R.layout.activity_main);
        prefs=Prefs.get(this);
        if(state!=null){imageForPost=state.getBoolean("imageForPost");draftImage=state.getString("draftImage","");draftText=state.getString("draftText","");}
        mpm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
        btnOverlay=findViewById(R.id.btnOverlay);btnStart=findViewById(R.id.btnStart);btnStop=findViewById(R.id.btnStop);
        status=findViewById(R.id.status);analysisStatus=findViewById(R.id.analysisStatus);analysisMove=findViewById(R.id.analysisMove);
        thinkLabel=findViewById(R.id.thinkLabel);profileName=findViewById(R.id.profileName);greeting=findViewById(R.id.greeting);
        statSessions=findViewById(R.id.statSessions);statMoves=findViewById(R.id.statMoves);statAnalyses=findViewById(R.id.statAnalyses);
        sideGroup=findViewById(R.id.sideGroup);thinkBar=findViewById(R.id.thinkBar);
        moveText=findViewById(R.id.switchMoveText);turnControls=findViewById(R.id.switchTurnControls);stats=findViewById(R.id.switchStats);
        nav=findViewById(R.id.bottomNav);scroll=findViewById(R.id.pageScroll);
        thinkBar.setMax(2700);loadPrefs();
        nav.setOnItemSelectedListener(item->{showPage(item.getItemId());return true;});
        nav.setSelectedItemId(state==null?R.id.navHome:state.getInt("tab",R.id.navHome));showPage(nav.getSelectedItemId());
        findViewById(R.id.profileSettings).setOnClickListener(v->nav.setSelectedItemId(R.id.navSettings));
        findViewById(R.id.btnProfilePosts).setOnClickListener(v->nav.setSelectedItemId(R.id.navPosts));
        btnOverlay.setOnClickListener(v->requestOverlay());
        btnStart.setOnClickListener(v->{
            if(starting||ScreenCaptureService.isRunning())return;
            if(!Settings.canDrawOverlays(this)){nav.setSelectedItemId(prefs.getBoolean(Prefs.KEY_ONBOARDED,false)?R.id.navSettings:R.id.navProfile);return;}
            starting=true;refresh();projectionLauncher.launch(mpm.createScreenCaptureIntent());
        });
        btnStop.setOnClickListener(v->{stopService(new Intent(this,ScreenCaptureService.class));starting=false;refresh();});
        sideGroup.setOnCheckedChangeListener((g,id)->{if(!binding)Prefs.setUserSide(this,id==R.id.sideBlack?"b":"w");});
        thinkBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(SeekBar b,int v,boolean user){int ms=v+300;thinkLabel.setText("Think time: "+ms+" ms");if(!binding)prefs.edit().putInt(Prefs.KEY_THINK_MS,ms).apply();}
            @Override public void onStartTrackingTouch(SeekBar b){}
            @Override public void onStopTrackingTouch(SeekBar b){}
        });
        moveText.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_MOVE_TEXT,v).apply();});
        turnControls.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_TURN_CONTROLS,v).apply();});
        stats.setOnCheckedChangeListener((b,v)->{if(!binding)prefs.edit().putBoolean(Prefs.KEY_STATS,v).apply();});
        findViewById(R.id.btnEditProfile).setOnClickListener(v->editProfile());
        findViewById(R.id.btnDeleteProfile).setOnClickListener(v->confirm("Remove local profile?","Your display name and profile picture will be removed. Local drafts remain.",()->{prefs.edit().remove(Prefs.KEY_PROFILE).remove(Prefs.KEY_ONBOARDED).remove(Prefs.KEY_AVATAR).apply();new File(getFilesDir(),"avatar.jpg").delete();updateAvatar();refresh();}));
        findViewById(R.id.btnResetStats).setOnClickListener(v->confirm("Clear statistics?","Stored session, move and analysis counts will be removed.",()->{Prefs.resetStats(this);refresh();}));
        findViewById(R.id.btnResetSettings).setOnClickListener(v->confirm("Reset preferences?","Engine, player and overlay settings will return to defaults.",()->{
            prefs.edit().remove(Prefs.KEY_USER_SIDE).remove(Prefs.KEY_THINK_MS).remove(Prefs.KEY_MOVE_TEXT).remove(Prefs.KEY_TURN_CONTROLS).remove(Prefs.KEY_STATS).remove(Prefs.KEY_STATUS).remove(Prefs.KEY_SIDE).remove(Prefs.KEY_SOURCE).remove(Prefs.KEY_TARGET).apply();loadPrefs();loadExtraToggles();refresh();
        }));
        findViewById(R.id.btnGithub).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/Fufi1925/opencheps")));}catch(Exception e){toast("No browser available");}});
        findViewById(R.id.btnAvatar).setOnClickListener(v->chooseAvatar());
        findViewById(R.id.btnNewPost).setOnClickListener(v->composePost());
        findViewById(R.id.btnLogin).setOnClickListener(v->toast("Sign in · Coming soon"));
        findViewById(R.id.btnRegister).setOnClickListener(v->toast("Register · Coming soon"));
        findViewById(R.id.btnNotifications).setOnClickListener(v->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));
        bindToggle(R.id.switchStatus,Prefs.KEY_STATUS);bindToggle(R.id.switchSide,Prefs.KEY_SIDE);
        bindToggle(R.id.switchSource,Prefs.KEY_SOURCE);bindToggle(R.id.switchTarget,Prefs.KEY_TARGET);
        updateAvatar();renderPosts();
    }
    private void showPage(int id){
        findViewById(R.id.pageHome).setVisibility(id==R.id.navHome?View.VISIBLE:View.GONE);
        findViewById(R.id.pageAnalysis).setVisibility(id==R.id.navAnalysis?View.VISIBLE:View.GONE);
        findViewById(R.id.pageSettings).setVisibility(id==R.id.navSettings?View.VISIBLE:View.GONE);
        findViewById(R.id.pageProfile).setVisibility(id==R.id.navProfile?View.VISIBLE:View.GONE);
        findViewById(R.id.pagePosts).setVisibility(id==R.id.navPosts?View.VISIBLE:View.GONE);
        scroll.scrollTo(0,0);refresh();
        if(id==R.id.navProfile&&!prefs.getBoolean(Prefs.KEY_ONBOARDED,false))handler.post(()->{if(nav.getSelectedItemId()==R.id.navProfile&&!isFinishing())showOnboarding();});
        if(id==R.id.navPosts)renderPosts();
    }
    private void loadPrefs(){
        binding=true;
        sideGroup.check("b".equals(Prefs.userSide(this))?R.id.sideBlack:R.id.sideWhite);
        int ms=Math.max(300,Math.min(3000,Prefs.thinkMs(this)));thinkBar.setProgress(ms-300);thinkLabel.setText("Think time: "+ms+" ms");
        moveText.setChecked(prefs.getBoolean(Prefs.KEY_MOVE_TEXT,true));turnControls.setChecked(prefs.getBoolean(Prefs.KEY_TURN_CONTROLS,true));stats.setChecked(prefs.getBoolean(Prefs.KEY_STATS,true));binding=false;
    }
    private void refresh(){
        boolean running=ScreenCaptureService.isRunning(),allowed=Settings.canDrawOverlays(this);
        if(running)starting=false;
        String current=running?ScreenCaptureService.getSessionStatus():starting?"Starting…":"Idle";
        status.setText(current);analysisStatus.setText(current);
        String move=running?ScreenCaptureService.getSessionMove():"";
        analysisMove.setText(move.isEmpty()?"No active recommendation":move);
        btnOverlay.setEnabled(!allowed);btnOverlay.setText(allowed?"Overlay permission granted":"Grant overlay permission");
        btnStart.setEnabled(!running&&!starting);btnStop.setEnabled(running);
        statSessions.setText(Long.toString(prefs.getLong(Prefs.KEY_SESSIONS,0L)));statMoves.setText(Long.toString(prefs.getLong(Prefs.KEY_MOVES,0L)));statAnalyses.setText(Long.toString(prefs.getLong(Prefs.KEY_ANALYSES,0L)));
        String name=prefs.getString(Prefs.KEY_PROFILE,"").trim();profileName.setText(name.isEmpty()?"Guest":name);greeting.setText(name.isEmpty()?"Ready to practice":"Welcome, "+name);
    }
    private void requestOverlay(){if(!Settings.canDrawOverlays(this))overlayPermission.launch(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));}
    private void bindToggle(int id,String key){SwitchCompat v=findViewById(id);v.setChecked(prefs.getBoolean(key,true));v.setOnCheckedChangeListener((b,on)->{if(!binding)prefs.edit().putBoolean(key,on).apply();});}
    private void loadExtraToggles(){binding=true;int[] ids={R.id.switchStatus,R.id.switchSide,R.id.switchSource,R.id.switchTarget};String[] keys={Prefs.KEY_STATUS,Prefs.KEY_SIDE,Prefs.KEY_SOURCE,Prefs.KEY_TARGET};for(int i=0;i<ids.length;i++)((SwitchCompat)findViewById(ids[i])).setChecked(prefs.getBoolean(keys[i],true));binding=false;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout sheetBody(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(24),dp(20),dp(24),dp(28));return l;}
    private TextView heading(String value){TextView t=new TextView(this);t.setText(value);t.setTextSize(24);t.setTextColor(0xFFFAFAFA);return t;}
    private TextView detail(String value){TextView t=new TextView(this);t.setText(value);t.setTextSize(14);t.setTextColor(0xFFB0B0B5);t.setPadding(0,dp(8),0,dp(12));return t;}
    private Button action(String title,Runnable run){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->run.run());return b;}
    private void showOnboarding(){
        if(onboarding!=null&&onboarding.isShowing())return;
        onboarding=new BottomSheetDialog(this);
        LinearLayout l=sheetBody();l.addView(heading("Welcome to OpenCheps"));l.addView(detail("1 / 3 · Set up your local profile. No online account is needed."));
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Display name");name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});name.setText(prefs.getString(Prefs.KEY_PROFILE,""));l.addView(name);
        l.addView(action("Continue",()->{String n=name.getText().toString().trim();if(n.isEmpty()){name.setError("Enter a display name");return;}prefs.edit().putString(Prefs.KEY_PROFILE,n).apply();onboarding.dismiss();avatarSheet();}));
        l.addView(action("Not now",()->onboarding.dismiss()));onboarding.setContentView(l);onboarding.show();
    }
    private void avatarSheet(){
        onboarding=new BottomSheetDialog(this);LinearLayout l=sheetBody();l.addView(heading("Choose an avatar"));l.addView(detail("2 / 3 · Pick a suggested profile picture. You can also use your own photo later."));
        LinearLayout row=new LinearLayout(this);
        for(int i=0;i<AVATARS.length;i++){final int index=i;ImageView image=new ImageView(this);image.setImageResource(AVATARS[i]);image.setContentDescription("Select avatar "+(i+1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(60),1);lp.setMargins(dp(3),0,dp(3),0);row.addView(image,lp);image.setOnClickListener(v->{prefs.edit().putInt(Prefs.KEY_AVATAR,index).apply();new File(getFilesDir(),"avatar.jpg").delete();updateAvatar();onboarding.dismiss();permissionSheet();});}
        l.addView(row);l.addView(action("Keep current avatar",()->{onboarding.dismiss();permissionSheet();}));onboarding.setContentView(l);onboarding.show();
    }
    private void permissionSheet(){
        onboarding=new BottomSheetDialog(this);LinearLayout l=sheetBody();l.addView(heading("Permissions"));l.addView(detail("3 / 3 · Overlay is needed for analysis. Notifications are optional. Android asks separately for screen capture when you start a session."));
        l.addView(action("Allow overlay",()->requestOverlay()));
        l.addView(action("Allow notifications",()->{if(Build.VERSION.SDK_INT>=33)notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);else toast("Notifications are managed by Android settings");}));
        l.addView(action("Finish setup",()->{prefs.edit().putBoolean(Prefs.KEY_ONBOARDED,true).apply();onboarding.dismiss();refresh();}));
        onboarding.setContentView(l);onboarding.show();
    }
    private void updateAvatar(){ImageView v=findViewById(R.id.profileAvatar);int n=prefs.getInt(Prefs.KEY_AVATAR,0);File f=new File(getFilesDir(),"avatar.jpg");if(n==-1&&f.exists())v.setImageBitmap(BitmapFactory.decodeFile(f.getPath()));else v.setImageResource(AVATARS[Math.max(0,Math.min(n,AVATARS.length-1))]);}
    private void chooseAvatar(){BottomSheetDialog dialog=new BottomSheetDialog(this);LinearLayout l=sheetBody();l.addView(heading("Profile picture"));l.addView(detail("Choose a preset or a photo from your device."));LinearLayout row=new LinearLayout(this);for(int i=0;i<AVATARS.length;i++){final int index=i;ImageView image=new ImageView(this);image.setImageResource(AVATARS[i]);image.setContentDescription("Avatar "+(i+1));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(60),1);lp.setMargins(dp(3),0,dp(3),0);row.addView(image,lp);image.setOnClickListener(v->{prefs.edit().putInt(Prefs.KEY_AVATAR,index).apply();new File(getFilesDir(),"avatar.jpg").delete();updateAvatar();dialog.dismiss();});}l.addView(row);l.addView(action("Choose photo",()->{dialog.dismiss();imageForPost=false;photoPicker.launch("image/*");}));dialog.setContentView(l);dialog.show();}
    private boolean saveImage(Uri uri,String filename){
        try{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0)return false;int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>1200)sample*=2;o.inJustDecodeBounds=false;o.inSampleSize=sample;Bitmap b;try(InputStream in=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)return false;File temp=new File(getFilesDir(),filename+".tmp");boolean ok;try(FileOutputStream out=new FileOutputStream(temp)){ok=b.compress(Bitmap.CompressFormat.JPEG,88,out);}b.recycle();if(!ok){temp.delete();return false;}return temp.renameTo(new File(getFilesDir(),filename));}catch(Exception e){return false;}
    }
    private JSONArray posts(){try{return new JSONArray(prefs.getString(Prefs.KEY_POSTS,"[]"));}catch(Exception e){return new JSONArray();}}
    private String draftText="";
    private void composePost(){BottomSheetDialog dialog=new BottomSheetDialog(this);LinearLayout l=sheetBody();l.addView(heading("Create post"));l.addView(detail("Private local draft. Public uploads are coming soon."));EditText body=new EditText(this);body.setHint("Write something…");body.setText(draftText);body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});l.addView(body);if(!draftImage.isEmpty()){ImageView image=new ImageView(this);image.setImageBitmap(BitmapFactory.decodeFile(new File(getFilesDir(),draftImage).getPath()));image.setAdjustViewBounds(true);image.setMaxHeight(dp(200));l.addView(image);}l.addView(action("Choose image",()->{draftText=body.getText().toString();dialog.dismiss();imageForPost=true;photoPicker.launch("image/*");}));l.addView(action("Save locally",()->{String text=body.getText().toString().trim();if(text.isEmpty()&&draftImage.isEmpty()){body.setError("Add text or a picture");return;}try{JSONArray a=posts();JSONObject item=new JSONObject();item.put("text",text);item.put("image",draftImage);item.put("time",System.currentTimeMillis());a.put(item);prefs.edit().putString(Prefs.KEY_POSTS,a.toString()).apply();draftImage="";draftText="";dialog.dismiss();renderPosts();}catch(Exception e){toast("Unable to save draft");}}));l.addView(action("Discard",()->{if(!draftImage.isEmpty())new File(getFilesDir(),draftImage).delete();draftImage="";draftText="";dialog.dismiss();}));dialog.setContentView(l);dialog.show();}
    private void renderPosts(){LinearLayout list=findViewById(R.id.postList);list.removeAllViews();JSONArray a=posts();((TextView)findViewById(R.id.profilePostCount)).setText(a.length()+" local posts");if(a.length()==0){list.addView(detail("No posts yet."));return;}for(int i=a.length()-1;i>=0;i--){JSONObject item=a.optJSONObject(i);if(item==null)continue;final int index=i;LinearLayout c=sheetBody();c.setBackgroundResource(R.drawable.dashboard_card);c.addView(detail(item.optString("text")));String img=item.optString("image");if(!img.isEmpty()&&new File(getFilesDir(),img).exists()){ImageView v=new ImageView(this);v.setImageBitmap(BitmapFactory.decodeFile(new File(getFilesDir(),img).getPath()));v.setAdjustViewBounds(true);v.setMaxHeight(dp(220));c.addView(v);}c.addView(action("Delete draft",()->confirm("Delete draft?","This removes the local post.",()->{JSONArray current=posts();JSONObject removed=current.optJSONObject(index);if(removed!=null){String image=removed.optString("image");if(!image.isEmpty())new File(getFilesDir(),image).delete();}current.remove(index);prefs.edit().putString(Prefs.KEY_POSTS,current.toString()).apply();renderPosts();})));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);list.addView(c,lp);}}
    private void editProfile(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Display name");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});input.setText(prefs.getString(Prefs.KEY_PROFILE,""));
        new AlertDialog.Builder(this).setTitle("Edit local profile").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{prefs.edit().putString(Prefs.KEY_PROFILE,input.getText().toString().trim()).apply();refresh();}).show();
    }
    private void confirm(String title,String message,Runnable action){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->action.run()).show();}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override protected void onResume(){super.onResume();loadPrefs();loadExtraToggles();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("tab",nav.getSelectedItemId());b.putBoolean("imageForPost",imageForPost);b.putString("draftImage",draftImage);b.putString("draftText",draftText);}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}