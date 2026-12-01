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
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.app.ActivityCompat;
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
        prefs=Prefs.get(this);mpm=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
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
        findViewById(R.id.openAnalysis).setOnClickListener(v->nav.setSelectedItemId(R.id.navAnalysis));
        findViewById(R.id.openSettings).setOnClickListener(v->nav.setSelectedItemId(R.id.navSettings));
        btnOverlay.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        btnStart.setOnClickListener(v->{
            if(starting||ScreenCaptureService.isRunning())return;
            if(!Settings.canDrawOverlays(this)){toast("Grant overlay permission first");return;}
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
        findViewById(R.id.btnDeleteProfile).setOnClickListener(v->confirm("Remove local profile?","Only the display name will be removed.",()->{prefs.edit().remove(Prefs.KEY_PROFILE).apply();refresh();}));
        findViewById(R.id.btnResetStats).setOnClickListener(v->confirm("Clear statistics?","Stored session, move and analysis counts will be removed.",()->{Prefs.resetStats(this);refresh();}));
        findViewById(R.id.btnResetSettings).setOnClickListener(v->confirm("Reset preferences?","Engine, player and overlay settings will return to defaults.",()->{
            prefs.edit().remove(Prefs.KEY_USER_SIDE).remove(Prefs.KEY_THINK_MS).remove(Prefs.KEY_MOVE_TEXT).remove(Prefs.KEY_TURN_CONTROLS).remove(Prefs.KEY_STATS).apply();loadPrefs();refresh();
        }));
        findViewById(R.id.btnGithub).setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/Fufi1925/opencheps")));}catch(Exception e){toast("No browser available");}});
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            ActivityCompat.requestPermissions(this,new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);
    }
    private void showPage(int id){
        findViewById(R.id.pageHome).setVisibility(id==R.id.navHome?View.VISIBLE:View.GONE);
        findViewById(R.id.pageAnalysis).setVisibility(id==R.id.navAnalysis?View.VISIBLE:View.GONE);
        findViewById(R.id.pageSettings).setVisibility(id==R.id.navSettings?View.VISIBLE:View.GONE);
        findViewById(R.id.pageProfile).setVisibility(id==R.id.navProfile?View.VISIBLE:View.GONE);
        scroll.scrollTo(0,0);refresh();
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
        btnStart.setEnabled(allowed&&!running&&!starting);btnStop.setEnabled(running);
        statSessions.setText(Long.toString(prefs.getLong(Prefs.KEY_SESSIONS,0L)));statMoves.setText(Long.toString(prefs.getLong(Prefs.KEY_MOVES,0L)));statAnalyses.setText(Long.toString(prefs.getLong(Prefs.KEY_ANALYSES,0L)));
        String name=prefs.getString(Prefs.KEY_PROFILE,"").trim();profileName.setText(name.isEmpty()?"Guest":name);greeting.setText(name.isEmpty()?"Ready to practice":"Welcome, "+name);
    }
    private void editProfile(){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Display name");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});input.setText(prefs.getString(Prefs.KEY_PROFILE,""));
        new AlertDialog.Builder(this).setTitle("Edit local profile").setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{prefs.edit().putString(Prefs.KEY_PROFILE,input.getText().toString().trim()).apply();refresh();}).show();
    }
    private void confirm(String title,String message,Runnable action){new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Cancel",null).setPositiveButton("Confirm",(d,w)->action.run()).show();}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override protected void onResume(){super.onResume();loadPrefs();handler.removeCallbacks(ticker);handler.post(ticker);}
    @Override protected void onPause(){handler.removeCallbacks(ticker);super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("tab",nav.getSelectedItemId());}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
}