package com.unyilaudio;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.MotionEvent;
import android.view.Gravity;
import android.widget.*;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.view.inputmethod.EditorInfo;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.PresetReverb;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.os.Build;
import android.Manifest;
import android.content.pm.PackageManager;
import java.util.Locale;
import android.speech.tts.TextToSpeech;

public class MainActivity extends Activity {
    private static final int BG=Color.rgb(7,13,25), CARD=Color.rgb(17,28,46), WHITE=Color.WHITE;
    private AudioManager audioManager;
    private SharedPreferences prefs;
    private Equalizer eq;
    private BassBoost bassBoost;
    private LoudnessEnhancer loudnessEnhancer;
    private PresetReverb reverb;
    private boolean reverbOn=false;
    private boolean overlayPrompted=false;
    private boolean settingsLocked=false;
    private Button saveButton, lockButton;
    private WebView youtubeWebView;
    private MediaPlayer samplePlayer;
    private TextToSpeech sampleTts;
    private boolean sampleTtsReady=false;
    private int pendingSampleSlot=-1;
    private int selectedSampleSlot=0;
    private static final int SAMPLE_PICK_REQUEST=811;
    private final String[] sampleNames={"KETAWA BOCIL","SAYA AKAN LAWAN","KETAWA SERAM","HIHU","SUARA KENTUT","THANK YOU"};
    private final java.util.ArrayList<MountainEqView> graphViews=new java.util.ArrayList<>();
    private LinearLayout panel, strip;
    private short[] range, levels;
    private static final int EQ_POINTS=16;
    private static final int[] EQ_FREQS={20,31,63,125,250,500,1000,2000,3000,4000,6000,8000,10000,12500,16000,20000};
    private short[] eqCurve;
    private float[] eqPositions;
    private short bands;
    private int gain=3;
    private boolean eqOn=true, powerBoostOn=false, bassBoostOn=false, masterPowerOn=true;
    private final int[] rgb={Color.rgb(255,55,95),Color.rgb(255,145,35),Color.rgb(255,220,45),Color.rgb(65,230,115),Color.rgb(35,205,255),Color.rgb(65,115,255),Color.rgb(180,75,255),Color.rgb(255,65,190)};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        audioManager=(AudioManager)getSystemService(AUDIO_SERVICE);
        prefs=getSharedPreferences("unyilaudio_settings",MODE_PRIVATE);
        sampleTts=new TextToSpeech(this,status->{
            sampleTtsReady=(status==TextToSpeech.SUCCESS);
            if(sampleTtsReady){
                int languageResult=sampleTts.setLanguage(new Locale("id","ID"));
                if(languageResult==TextToSpeech.LANG_MISSING_DATA || languageResult==TextToSpeech.LANG_NOT_SUPPORTED)
                    sampleTts.setLanguage(Locale.getDefault());
                if(pendingSampleSlot>=0){int slot=pendingSampleSlot;pendingSampleSlot=-1;runOnUiThread(()->playBuiltInSample(slot));}
            }
        });
        // Layout portrait: YouTube di bagian atas, seluruh kontrol mixer di bawah.
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(8),dp(7),dp(8),dp(7));
        root.setBackgroundColor(BG);

        View youtube=createYouTubeSection();
        root.addView(youtube,new LinearLayout.LayoutParams(-1,0,0.56f));

        LinearLayout mixerColumn=new LinearLayout(this);
        mixerColumn.setOrientation(LinearLayout.VERTICAL);
        mixerColumn.setPadding(0,dp(5),0,0);
        root.addView(mixerColumn,new LinearLayout.LayoutParams(-1,0,0.44f));

        LinearLayout header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label("♫  UNYILAUDIO",20,WHITE,true), audio=label("",20,Color.rgb(35,220,120),true);
        header.addView(title); header.addView(audio); header.addView(label("   ● DSP MIXER",10,Color.rgb(65,230,115),true));
        mixerColumn.addView(header,new LinearLayout.LayoutParams(-1,dp(34)));

        LinearLayout actionRow=new LinearLayout(this); actionRow.setGravity(Gravity.CENTER); actionRow.setPadding(0,dp(3),0,dp(3));
        saveButton=new Button(this); saveButton.setText("SIMPAN PERMANEN"); saveButton.setTextSize(10); saveButton.setAllCaps(false); saveButton.setMinWidth(0); saveButton.setMinimumWidth(0);
        lockButton=new Button(this); lockButton.setText("KUNCI"); lockButton.setTextSize(10); lockButton.setAllCaps(false); lockButton.setMinWidth(0); lockButton.setMinimumWidth(0);
        actionRow.addView(saveButton,new LinearLayout.LayoutParams(0,dp(38),1));
        actionRow.addView(lockButton,new LinearLayout.LayoutParams(0,dp(38),1));
        mixerColumn.addView(actionRow);
        saveButton.setOnClickListener(v->{
            boolean ok=saveAllSettings();
            Toast.makeText(this,ok?"Pengaturan berhasil disimpan permanen":"Gagal menyimpan pengaturan",Toast.LENGTH_SHORT).show();
        });
        lockButton.setOnClickListener(v->{
            settingsLocked=!settingsLocked; prefs.edit().putBoolean("settings_locked",settingsLocked).commit(); applySettingsLock();
            Toast.makeText(this,settingsLocked?"Pengaturan terkunci, tombol ON/OFF tetap aktif":"Pengaturan dibuka",Toast.LENGTH_SHORT).show();
        });
        settingsLocked=prefs.getBoolean("settings_locked",false);
        TextView sub=label("PRO MUSIC EQUALIZER  •  BASS / MID / HIGH",10,Color.LTGRAY,true);
        sub.setPadding(dp(5),dp(3),0,dp(4)); mixerColumn.addView(sub);
        ScrollView scroll=new ScrollView(this);
        panel=new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(3),dp(4),dp(3),dp(10));
        scroll.addView(panel);
        mixerColumn.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        setContentView(root);
        buildMixer();
        applySettingsLock();
        startOverlayService();
        if(Build.VERSION.SDK_INT>=23 && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},701); else AudioOverlayService.startVisualizer();
    }

    // Bagian YouTube di posisi paling atas; pencarian dan navigasi berjalan di dalam aplikasi.
    private View createYouTubeSection(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(1);
        card.setPadding(dp(8),dp(7),dp(8),dp(8));
        card.setBackground(round(Color.rgb(16,25,40),15));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.setMargins(0,dp(7),0,dp(8));
        TextView heading=label("▶  YOUTUBE",15,Color.WHITE,true);
        card.addView(heading,new LinearLayout.LayoutParams(-1,dp(28)));

        youtubeWebView=new WebView(this);
        WebSettings settings=youtubeWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        // Gunakan ukuran asli kolom tengah, jangan mengecilkan halaman agar seluruh halaman muat.
        settings.setLoadWithOverviewMode(false);
        settings.setUseWideViewPort(false);
        settings.setSupportZoom(false);
        youtubeWebView.setWebChromeClient(new WebChromeClient());
        youtubeWebView.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){
                super.onPageFinished(view,url);
                String fitScript = "(function(){"
                    + "var meta=document.querySelector('meta[name=viewport]');"
                    + "if(!meta){meta=document.createElement('meta');meta.name='viewport';document.head.appendChild(meta);}"
                    + "meta.content='width=device-width, initial-scale=1.0, maximum-scale=1.0';"
                    + "var css='html,body{width:100%!important;max-width:100%!important;margin:0!important;padding:0!important;overflow-x:hidden!important;background:#000!important;}'+"
                    + "'ytm-player,#player,#player-container-id,.player-container,#movie_player,.html5-video-player{width:100%!important;max-width:none!important;margin-left:0!important;margin-right:0!important;margin-top:30px!important;background:#000!important;}'+"
                    + "'.html5-video-container{width:100%!important;height:auto!important;max-width:none!important;position:relative!important;}'+"
                    + "'video{width:100%!important;height:auto!important;max-height:100%!important;aspect-ratio:auto!important;object-fit:contain!important;object-position:center center!important;position:relative!important;}'+"
                    + "'.html5-video-container{display:flex!important;align-items:center!important;justify-content:center!important;overflow:visible!important;}'+"
                    + "'ytm-player,#player-container-id,.player-container{position:relative!important;top:auto!important;bottom:auto!important;z-index:auto!important;}'+"
                    + "'body,html{overflow-y:auto!important;}';"
                    + "var style=document.getElementById('unyil-player-fit');"
                    + "if(!style){style=document.createElement('style');style.id='unyil-player-fit';document.head.appendChild(style);}"
                    + "style.textContent=css;"
                    + "})();";
                view.evaluateJavascript(fitScript,null);
            }
        });
        youtubeWebView.setBackgroundColor(Color.BLACK);
        // Pastikan gerakan jari pada seek bar diterima WebView, bukan ditahan parent.
        youtubeWebView.setOnTouchListener((v,event)->{
            if(v.getParent()!=null) v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        youtubeWebView.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams webLp=new LinearLayout.LayoutParams(-1,0,1f);
        webLp.height=0;
        card.addView(youtubeWebView,webLp);
        card.setGravity(Gravity.FILL);
        youtubeWebView.loadUrl("https://www.youtube.com/");
        return card;
    }

    // Sample Pad: pilih audio dari HP, lalu putar langsung dari kolom kanan.
    private View createSamplePadSection(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8),dp(8),dp(8),dp(8));
        card.setBackground(round(Color.rgb(16,25,40),15));
        TextView heading=label("♫  SAMPLE PAD",15,Color.rgb(65,230,160),true);
        card.addView(heading,new LinearLayout.LayoutParams(-1,dp(32)));
        card.addView(label("Pilih suara, lalu PUTAR",10,Color.LTGRAY,false));

        int[] tileColors={
            Color.rgb(220,65,105), Color.rgb(40,125,220),
            Color.rgb(125,75,195), Color.rgb(25,155,135),
            Color.rgb(220,125,35), Color.rgb(185,75,145)
        };
        for(int rowIndex=0;rowIndex<3;rowIndex++){
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp=new LinearLayout.LayoutParams(-1,0,1f);
            rowLp.setMargins(0,dp(6),0,0);
            card.addView(row,rowLp);
            for(int col=0;col<2;col++){
                final int slot=rowIndex*2+col;
                LinearLayout tile=new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setPadding(dp(5),dp(5),dp(5),dp(5));
                tile.setBackground(round(tileColors[slot],12));
                LinearLayout.LayoutParams tileLp=new LinearLayout.LayoutParams(0,-1,1f);
                tileLp.setMargins(col==0?0:dp(6),0,0,0);
                row.addView(tile,tileLp);

                String saved=prefs.getString("sample_uri_"+slot,"");
                TextView name=label(saved.isEmpty()?sampleNames[slot]:sampleNames[slot]+" ✓",12,WHITE,true);
                name.setGravity(Gravity.CENTER);
                name.setMaxLines(2);
                tile.addView(name,new LinearLayout.LayoutParams(-1,0,1f));

                Button choose=new Button(this);
                choose.setText("PILIH");
                choose.setTextSize(9);
                choose.setAllCaps(false);
                Button play=new Button(this);
                play.setText("▶ PUTAR");
                play.setTextSize(9);
                play.setAllCaps(false);
                LinearLayout actions=new LinearLayout(this);
                actions.setOrientation(LinearLayout.VERTICAL);
                actions.addView(choose,new LinearLayout.LayoutParams(-1,dp(34)));
                actions.addView(play,new LinearLayout.LayoutParams(-1,dp(34)));
                tile.addView(actions,new LinearLayout.LayoutParams(-1,-2));

                choose.setOnClickListener(v->{
                    selectedSampleSlot=slot;
                    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    pick.addCategory(Intent.CATEGORY_OPENABLE);
                    pick.setType("audio/*");
                    pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(pick,SAMPLE_PICK_REQUEST);
                });
                play.setOnClickListener(v->playSample(slot));
            }
        }
        Button stop=new Button(this);
        stop.setText("■ STOP SAMPLE");
        stop.setAllCaps(false);
        stop.setOnClickListener(v->stopSample());
        LinearLayout.LayoutParams stopLp=new LinearLayout.LayoutParams(-1,dp(42));
        stopLp.setMargins(0,dp(7),0,0);
        card.addView(stop,stopLp);
        return card;
    }

    private void playSample(int slot){
        String uriText=prefs.getString("sample_uri_"+slot,"");
        if(uriText.isEmpty()){
            playBuiltInSample(slot);
            return;
        }
        try{
            stopSample();
            samplePlayer=new MediaPlayer();
            samplePlayer.setAudioStreamType(AudioManager.STREAM_MUSIC);
            samplePlayer.setDataSource(this,Uri.parse(uriText));
            samplePlayer.setOnPreparedListener(mp->mp.start());
            samplePlayer.setOnCompletionListener(mp->stopSample());
            samplePlayer.setOnErrorListener((mp,what,extra)->{stopSample();Toast.makeText(this,"Audio tidak dapat diputar",Toast.LENGTH_SHORT).show();return true;});
            samplePlayer.prepareAsync();
        }catch(Exception e){stopSample();Toast.makeText(this,"Gagal membuka audio",Toast.LENGTH_SHORT).show();}
    }

    // Suara bawaan memakai Text-to-Speech Android agar Sample Pad langsung berisi.
    // Pengguna tetap dapat mengganti setiap tombol dengan rekaman sendiri melalui PILIH.
    private void playBuiltInSample(int slot){
        if(!sampleTtsReady || sampleTts==null){
            pendingSampleSlot=slot;
            Toast.makeText(this,"Menyiapkan suara Sample Pad...",Toast.LENGTH_SHORT).show();
            if(sampleTts==null){sampleTtsReady=false;sampleTts=new TextToSpeech(this,status->{sampleTtsReady=(status==TextToSpeech.SUCCESS);if(sampleTtsReady){sampleTts.setLanguage(new Locale("id","ID"));int queued=pendingSampleSlot;pendingSampleSlot=-1;if(queued>=0)runOnUiThread(()->playBuiltInSample(queued));}});}
            return;
        }
        stopSample();
        sampleTts.stop();
        String phrase;
        float pitch=1.0f, rate=1.0f;
        Locale language=new Locale("id","ID");
        switch(slot){
            case 0: phrase="Hahaha! Hihihi!"; pitch=1.55f; rate=1.08f; break;
            case 1: phrase="Saya akan lawan!"; pitch=0.92f; rate=0.94f; break;
            case 2: phrase="Hahahahaha..."; pitch=1.72f; rate=0.78f; break;
            case 3: phrase="Hihu! Hihu!"; pitch=1.35f; rate=1.12f; break;
            case 4: phrase="Prrrrt!"; pitch=0.72f; rate=0.82f; break;
            default: phrase="Thank you!"; language=Locale.US; pitch=1.0f; rate=0.95f; break;
        }
        int lang=sampleTts.setLanguage(language);
        if(lang==TextToSpeech.LANG_MISSING_DATA || lang==TextToSpeech.LANG_NOT_SUPPORTED){
            sampleTts.setLanguage(Locale.getDefault());
        }
        sampleTts.setPitch(pitch);
        sampleTts.setSpeechRate(rate);
        sampleTts.speak(phrase,TextToSpeech.QUEUE_FLUSH,null,"unyil_sample_"+slot);
    }

    private void stopSample(){
        if(samplePlayer!=null){try{if(samplePlayer.isPlaying())samplePlayer.stop();}catch(Exception ignored){}try{samplePlayer.release();}catch(Exception ignored){}samplePlayer=null;}
    }

    @Override public void onBackPressed(){
        if(youtubeWebView!=null&&youtubeWebView.canGoBack())youtubeWebView.goBack();
        else super.onBackPressed();
    }

    // Simpan seluruh nilai aktif ke SharedPreferences secara sinkron agar aman saat aplikasi ditutup.
    private boolean saveAllSettings(){
        try{
            android.content.SharedPreferences.Editor e=prefs.edit();
            e.putBoolean("settings_locked",settingsLocked)
             .putBoolean("eq_on",eqOn)
             .putBoolean("power_boost_on",powerBoostOn)
             .putBoolean("bass_boost_on",bassBoostOn)
             .putBoolean("reverb_on",reverbOn)
             .putInt("control_volume_boost",gain)
             .putInt("control_volume",audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
             .putInt("control_sub_bass",prefs.getInt("control_sub_bass",0))
             .putInt("control_bass",prefs.getInt("control_bass",0))
             .putInt("control_mid",prefs.getInt("control_mid",0))
             .putInt("control_treble",prefs.getInt("control_treble",prefs.getInt("control_high",0)))
             .putInt("control_high",prefs.getInt("control_treble",prefs.getInt("control_high",0)))
             .putInt("control_bass_boost",prefs.getInt("control_bass_boost",0))
             .putLong("last_manual_save",System.currentTimeMillis());
            if(levels!=null)for(int i=0;i<levels.length;i++)e.putInt("band_"+i,levels[i]);
            if(eqCurve!=null)for(int i=0;i<eqCurve.length;i++)e.putInt("eq_point_"+i,eqCurve[i]);
            if(eqPositions!=null)for(int i=0;i<eqPositions.length;i++)e.putFloat("eq_x_"+i,eqPositions[i]);
            // commit() juga menunggu penulisan perubahan apply() yang sudah diantrikan.
            return e.commit();
        }catch(Exception ex){return false;}
    }

    private void applySettingsLock(){
        if(lockButton!=null)lockButton.setText(settingsLocked?"BUKA KUNCI":"KUNCI");
        if(panel!=null)setSettingsLocked(panel,settingsLocked);
    }
    // Kunci hanya pengaturan dan slider. Switch ON/OFF tetap bisa disentuh.
    private void setSettingsLocked(View view,boolean locked){
        if(view instanceof Switch){
            view.setEnabled(true);
            return;
        }
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)setSettingsLocked(group.getChildAt(i),locked);
        }
        // Jangan matikan container agar Switch anak tetap menerima sentuhan.
        if(!(view instanceof android.view.ViewGroup))view.setEnabled(!locked);
    }
    private static final int OVERLAY_PERMISSION_REQUEST=702;
    private void startOverlayService(){
        if(Build.VERSION.SDK_INT>=23 && !Settings.canDrawOverlays(this)){
            if(!overlayPrompted){
                overlayPrompted=true;
                Intent permission=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()));
                startActivityForResult(permission,OVERLAY_PERMISSION_REQUEST);
            }
            return;
        }
        Intent i=new Intent(this,AudioOverlayService.class);
        if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==OVERLAY_PERMISSION_REQUEST){
            overlayPrompted=false;
            if(Build.VERSION.SDK_INT<23 || Settings.canDrawOverlays(this)) startOverlayService();
            else Toast.makeText(this,"Izin tampil di atas aplikasi lain harus diaktifkan agar panel UNYIL AUDIO muncul.",Toast.LENGTH_LONG).show();
        }
        else if(requestCode==SAMPLE_PICK_REQUEST && resultCode==RESULT_OK && data!=null && data.getData()!=null){
            Uri uri=data.getData();
            try{
                getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prefs.edit().putString("sample_uri_"+selectedSampleSlot,uri.toString()).commit();
                Toast.makeText(this,"Audio tersimpan di SAMPLE "+(selectedSampleSlot+1),Toast.LENGTH_SHORT).show();
            }catch(Exception e){Toast.makeText(this,"Tidak bisa menyimpan akses audio",Toast.LENGTH_SHORT).show();}
        }
    }
    @Override protected void onResume(){super.onResume();startOverlayService();if(Build.VERSION.SDK_INT<23||checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)AudioOverlayService.startVisualizer();}
    // Simpan otomatis saat aplikasi ditinggalkan atau masuk ke latar belakang.
    @Override protected void onPause(){saveAllSettings();super.onPause();}
    @Override protected void onStop(){saveAllSettings();super.onStop();}
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==701&&grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED)AudioOverlayService.startVisualizer();}

    private void buildMixer(){
        panel.removeAllViews();
        try{
            eq=AudioOverlayService.getEqualizer(); range=eq.getBandLevelRange(); bands=eq.getNumberOfBands(); levels=new short[bands];
            masterPowerOn=prefs.getBoolean("master_power_on",true); eqOn=prefs.getBoolean("eq_on",true); powerBoostOn=prefs.getBoolean("power_boost_on",true); bassBoostOn=prefs.getBoolean("bass_boost_on",false);
            loudnessEnhancer=AudioOverlayService.getLoudnessEnhancer();
            if(eq!=null)eq.setEnabled(eqOn&&masterPowerOn);
            for(short i=0;i<bands;i++){levels[i]=(short)prefs.getInt("band_"+i,eq.getBandLevel(i)); eq.setBandLevel(i,levels[i]);}
            eqCurve=new short[EQ_POINTS]; eqPositions=new float[EQ_POINTS];
            for(int i=0;i<EQ_POINTS;i++){
                eqCurve[i]= (short)prefs.getInt("eq_point_"+i,levelForFrequency(EQ_FREQS[i]));
                float def=(float)(Math.log(EQ_FREQS[i]/20.0)/Math.log(1000.0));
                eqPositions[i]=prefs.getFloat("eq_x_"+i,def);
            }
            // Pulihkan level band tersimpan; jangan timpa dengan kurva awal saat aplikasi dibuka.
            panel.addView(label("16-BAND SLIDER EQUALIZER",16,WHITE,true));
            panel.addView(label("16 slider frekuensi • audio kiri + kanan (L + R)",11,Color.LTGRAY,false));
            addStudioConsole();
            addEffectSwitches();
            addPresetControls();
            addBandSliderControls();
            addFilterControls();
            addSpatialEffects();
        }catch(Exception e){panel.addView(label("Equalizer sistem tidak tersedia pada HP ini.",13,Color.YELLOW,false));}
    }

    private short levelForFrequency(int frequency){
        if(bands<=0)return 0;
        short nearest=0; int distance=Integer.MAX_VALUE;
        for(short i=0;i<bands;i++){
            int hz=Math.max(1,eq.getCenterFreq(i)/1000);
            int d=Math.abs((int)Math.round(Math.log(hz)-Math.log(frequency)));
            if(d<distance){distance=d;nearest=levels[i];}
        }
        return nearest;
    }

    private final String[] presetNames={"Normal","Classical","Dance","Straight","Folk","Heavy Metal","Hip Hop","Jazz","Pop","Rock","Acoustic","Bass Boost","Treble Boost","Vocal Boost","Headphone","Deep","Electronic","Latin","Loud","Lounge","Piano","R&B","Soft","Party"};
    private final int[][] presetCurves={
      {0,0,0,0,0,0,0,0,0,0},{4,3,1,0,-1,-1,2,3,3,2},{5,4,2,0,1,2,4,5,4,3},
      {0,0,0,0,0,0,0,0,0,0},{2,1,0,1,2,1,0,1,2,2},{5,4,3,1,-1,1,3,4,5,4},
      {5,4,2,1,-1,1,3,4,4,3},{3,2,1,0,-1,1,2,3,3,2},{2,3,4,2,0,0,2,3,3,2},
      {4,3,2,0,-1,1,3,4,4,3},{1,2,3,2,0,1,2,2,1,1},{6,5,4,2,0,0,1,1,0,-1},
      {-2,-1,0,1,2,3,4,5,6,6},{-1,-1,0,2,4,4,3,1,0,-1},{2,2,1,0,1,2,3,3,2,1},
      {5,4,3,2,0,-1,0,2,3,3},{4,3,1,0,1,3,4,4,3,2},{3,3,2,1,0,1,2,3,3,2},
      {5,4,3,2,1,2,3,4,4,3},{1,2,2,1,0,1,2,2,1,0},
      {3,2,1,2,3,3,2,1,0,-1},{4,3,2,1,0,1,3,4,3,2},
      {-1,0,1,1,0,0,1,1,0,-1},{4,3,2,1,0,2,4,5,4,3}
    };

    // Panel utama bergaya perangkat equalizer studio seperti referensi pengguna.
    private void addStudioConsole(){
        LinearLayout shell=new LinearLayout(this);shell.setOrientation(1);
        shell.setPadding(dp(7),dp(7),dp(7),dp(9));
        shell.setBackground(round(Color.rgb(13,16,23),18));
        LinearLayout.LayoutParams outer=new LinearLayout.LayoutParams(-1,-2);
        outer.setMargins(0,dp(6),0,dp(10));panel.addView(shell,0,outer);

        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label("UNYIL  •  AUDIO POWER",13,Color.WHITE,true);
        top.addView(brand,new LinearLayout.LayoutParams(0,dp(40),1));
        masterPowerOn=prefs.getBoolean("master_power_on",true);
        Switch power=new Switch(this);
        power.setTextOn("ON"); power.setTextOff("OFF"); power.setShowText(true);
        power.setChecked(masterPowerOn);
        power.setTextColor(Color.WHITE);
        top.addView(power,new LinearLayout.LayoutParams(-2,dp(40)));
        power.setOnCheckedChangeListener((buttonView,isChecked)->{
            masterPowerOn=isChecked;
            prefs.edit().putBoolean("master_power_on",masterPowerOn).commit();
            applyMasterPower();
            Toast.makeText(this,masterPowerOn?"AUDIO POWER ON":"AUDIO POWER OFF",Toast.LENGTH_SHORT).show();
        });
        shell.addView(top);

        WaveStrip wave=new WaveStrip();
        LinearLayout.LayoutParams waveLp=new LinearLayout.LayoutParams(-1,dp(90));
        waveLp.setMargins(0,dp(3),0,dp(5));shell.addView(wave,waveLp);

        SpectrumBarsView spectrum=new SpectrumBarsView();
        LinearLayout.LayoutParams spectrumLp=new LinearLayout.LayoutParams(-1,dp(88));
        spectrumLp.setMargins(0,dp(5),0,dp(5));shell.addView(spectrum,spectrumLp);

        LinearLayout faders=new LinearLayout(this);faders.setGravity(Gravity.CENTER);faders.setPadding(dp(3),dp(8),dp(3),dp(2));
        faders.setBackground(round(Color.rgb(20,26,36),10));shell.addView(faders,new LinearLayout.LayoutParams(-1,dp(268)));
        String[] labels={"SUB","LOW","MID","HIGH","AIR"};
        for(int i=0;i<5;i++){
            final int faderIndex=i;
            final int bandIndex=Math.min(bands-1,Math.max(0,(int)Math.round(i*(bands-1)/4.0)));
            // Simpan nilai setiap fader studio dengan kunci terpisah agar tidak tertimpa kontrol EQ lain.
            int savedFader=Math.max(range[0],Math.min(range[1],prefs.getInt("studio_fader_"+faderIndex,levels[bandIndex])));
            levels[bandIndex]=(short)savedFader;
            try{eq.setBandLevel((short)bandIndex,(short)savedFader);}catch(Exception ignored){}
            LinearLayout slot=new LinearLayout(this);slot.setOrientation(1);slot.setGravity(Gravity.CENTER);
            TextView cap=label(labels[i],9,Color.LTGRAY,true);cap.setGravity(Gravity.CENTER);slot.addView(cap);
            VerticalFader fader=new VerticalFader(range[0],range[1],savedFader,Color.rgb(0,190,255));
            fader.setOnValueChanged(v->{
                levels[bandIndex]=(short)v;
                applyEq();
                // commit() menulis langsung sebelum pengguna keluar dari aplikasi.
                prefs.edit().putInt("studio_fader_"+faderIndex,v).putInt("band_"+bandIndex,v).commit();
                // SUB, LOW/BASS, dan MID ikut menaikkan penguatan volume saat fader dinaikkan.
                if(faderIndex<=2)applyOutputGain();
            });
            slot.addView(fader,new LinearLayout.LayoutParams(dp(35),dp(218)));
            LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(0,-1,1);faders.addView(slot,sl);
        }
        TextView hint=label("PRESET  •  EQ  •  HPF / LPF",9,Color.rgb(145,165,185),true);
        hint.setGravity(Gravity.CENTER);hint.setPadding(0,dp(7),0,0);shell.addView(hint);
    }


    private void updateMasterPowerLabel(TextView power){
        power.setText(masterPowerOn?"● ON":"● OFF");
        power.setTextColor(masterPowerOn?Color.rgb(65,240,100):Color.rgb(255,85,85));
    }
    private void applyMasterPower(){
        try{if(eq!=null)eq.setEnabled(masterPowerOn&&eqOn);}catch(Exception ignored){}
        try{if(bassBoost==null)bassBoost=AudioOverlayService.getBassBoost();if(bassBoost!=null)bassBoost.setEnabled(masterPowerOn&&bassBoostOn);}catch(Exception ignored){}
        try{if(reverb==null)reverb=AudioOverlayService.getReverb();if(reverb!=null)reverb.setEnabled(masterPowerOn&&reverbOn);}catch(Exception ignored){}
        if(loudnessEnhancer==null)loudnessEnhancer=AudioOverlayService.getLoudnessEnhancer();
        applyOutputGain();
        try{AudioOverlayService.getVirtualizer().setEnabled(masterPowerOn&&prefs.getBoolean("virtualizer_on",false));}catch(Exception ignored){}
    }

    private void addConsoleKnob(LinearLayout parent,String name,int min,int max,int initial,int color,java.util.function.IntConsumer action){
        LinearLayout slot=new LinearLayout(this);slot.setOrientation(1);slot.setGravity(Gravity.CENTER);
        RotaryKnob knob=new RotaryKnob(min,max,Math.max(min,Math.min(max,initial)),color,"",v->action.accept(v));
        slot.addView(knob,new LinearLayout.LayoutParams(dp(91),dp(91)));
        TextView t=label(name,11,Color.WHITE,true);t.setGravity(Gravity.CENTER);
        slot.addView(t,new LinearLayout.LayoutParams(-1,dp(24)));
        parent.addView(slot,new LinearLayout.LayoutParams(0,-1,1));
    }

    private class SpectrumBarsView extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] colors={0xffff315b,0xffff8a24,0xffffdf35,0xff45ef78,0xff20dfff,0xff477cff,0xffbd55ff};
        SpectrumBarsView(){super(MainActivity.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float w=getWidth(),h=getHeight();
            paint.setColor(Color.rgb(22,28,37));c.drawRoundRect(0,0,w,h,dp(8),dp(8),paint);
            float[] levels=AudioOverlayService.getSpectrumLevels();
            int count=32;float gap=dp(3);float barW=Math.max(dp(2),(w-gap*(count+1))/count);
            for(int n=0;n<count;n++){
                int idx=Math.min(levels.length-1,(int)((long)n*levels.length/count));
                float level=levels[idx];
                float boost=(float)(0.10+0.90*level);
                float barH=Math.max(dp(3),(h-dp(16))*boost);
                float x=gap+n*(barW+gap),y=(h-barH)/2f;
                paint.setColor(colors[Math.min(colors.length-1,n*colors.length/count)]);
                paint.setShadowLayer(dp(5),0,0,paint.getColor());
                c.drawRoundRect(x,y,x+barW,y+barH,dp(3),dp(3),paint);
                paint.clearShadowLayer();
            }
            postInvalidateDelayed(35);
        }
    }

    private class WaveStrip extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        WaveStrip(){super(MainActivity.this);setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        protected void onDraw(Canvas c){
            super.onDraw(c);float mid=getHeight()/2f;
            p.setColor(Color.rgb(22,26,36));c.drawRoundRect(0,0,getWidth(),getHeight(),dp(8),dp(8),p);
            int[] cs={Color.RED,0xffff8a00,Color.YELLOW,Color.GREEN,Color.CYAN,Color.BLUE,0xffd000ff};
            float[] spectrum=AudioOverlayService.getSpectrumLevels();int count=65;float gap=getWidth()/(float)count;
            for(int i=0;i<count;i++){
                float level=spectrum[Math.min(spectrum.length-1,(int)((long)i*spectrum.length/count))];
                float h=dp(5)+(getHeight()*.44f)*level;
                p.setColor(cs[Math.min(6,i*7/count)]);p.setStrokeWidth(Math.max(dp(1),gap*.48f));p.setStrokeCap(Paint.Cap.ROUND);
                p.setShadowLayer(dp(5),0,0,p.getColor());c.drawLine(i*gap+gap/2,mid-h,i*gap+gap/2,mid+h,p);p.clearShadowLayer();
            }
            p.setColor(Color.argb(100,255,255,255));p.setStrokeWidth(dp(1));c.drawLine(0,mid,getWidth(),mid,p);
            postInvalidateDelayed(40);
        }
    }

    private void addPresetControls(){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(10),dp(9),dp(10),dp(9));card.setBackground(round(CARD,15));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(7),0,dp(7));panel.addView(card,lp);
        card.addView(label("24 PRESET SUARA",14,WHITE,true));
        Spinner sp=new Spinner(this);sp.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presetNames));
        sp.setSelection(Math.max(0,Math.min(23,prefs.getInt("selected_preset",0))));card.addView(sp);
        // Abaikan callback pertama saat layar dibuka agar kurva EQ khusus tidak tertimpa preset.
        final boolean[] firstPresetCallback={true};
        sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
          public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){
            if(firstPresetCallback[0]){firstPresetCallback[0]=false;prefs.edit().putInt("selected_preset",pos).apply();return;}
            prefs.edit().putInt("selected_preset",pos).apply();applyPreset(pos);saveAllSettings();
          }
          public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
    }
    private void applyPreset(int preset){
        if(eqCurve==null||range==null)return;
        int[] curve=presetCurves[Math.max(0,Math.min(23,preset))];
        for(int i=0;i<EQ_POINTS;i++){
            float pos=(float)i*(curve.length-1)/(EQ_POINTS-1);
            int lo=(int)Math.floor(pos), hi=Math.min(curve.length-1,lo+1);
            float frac=pos-lo;
            int v=Math.round((curve[lo]*(1f-frac)+curve[hi]*frac)*100f);
            eqCurve[i]=(short)Math.max(range[0],Math.min(range[1],v));
            prefs.edit().putInt("eq_point_"+i,eqCurve[i]).apply();
        }
        updateLevelsFromCurve();applyEq();for(MountainEqView g:graphViews)g.invalidate();
    }
    private void addSpatialEffects(){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(10),dp(8),dp(10),dp(10));card.setBackground(round(CARD,15));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(7),0,dp(7));panel.addView(card,lp);
        card.addView(label("EFEK REVERB",14,WHITE,true));
        reverb=AudioOverlayService.getReverb();reverbOn=prefs.getBoolean("reverb_on",false);
        addEffectToggle(card,"REVERB","reverb_on",reverbOn,on->{reverbOn=on;try{if(reverb!=null)reverb.setEnabled(masterPowerOn&&on);}catch(Exception ignored){}});
        Spinner rv=new Spinner(this);String[] names={"No Reverb","Small Room","Medium Room","Large Room","Medium Hall","Large Hall","Plate"};
        short[] vals={PresetReverb.PRESET_NONE,PresetReverb.PRESET_SMALLROOM,PresetReverb.PRESET_MEDIUMROOM,PresetReverb.PRESET_LARGEROOM,PresetReverb.PRESET_MEDIUMHALL,PresetReverb.PRESET_LARGEHALL,PresetReverb.PRESET_PLATE};
        rv.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        int saved=prefs.getInt("reverb_preset",0),idx=0;for(int i=0;i<vals.length;i++)if(vals[i]==saved)idx=i;rv.setSelection(idx);card.addView(rv);
        rv.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
          public void onItemSelected(android.widget.AdapterView<?> a,View v,int pos,long id){try{if(reverb!=null){reverb.setPreset(vals[pos]);reverb.setEnabled(masterPowerOn&&reverbOn);}}catch(Exception ignored){}prefs.edit().putInt("reverb_preset",vals[pos]).apply();}
          public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
    }

    private void addEffectSwitches(){
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(dp(10),dp(8),dp(10),dp(8)); card.setBackground(round(CARD,14));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(7),0,dp(7)); panel.addView(card,lp);
        card.addView(label("KONTROL EFEK AUDIO",14,WHITE,true));
        addEffectToggle(card,"EQUALIZER","eq_on",eqOn,on->{eqOn=on;applyEq();});
        addEffectToggle(card,"POWER BOOST","power_boost_on",powerBoostOn,on->{powerBoostOn=on;applyOutputGain();});
        addEffectToggle(card,"BASS BOOST","bass_boost_on",bassBoostOn,on->{bassBoostOn=on;if(bassBoost!=null)try{bassBoost.setEnabled(masterPowerOn&&on);}catch(Exception ignored){}});
    }
    private void addEffectToggle(LinearLayout parent,String title,String key,boolean initial,java.util.function.Consumer<Boolean> changed){
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(4),dp(3),dp(4),dp(3));
        TextView name=label(title,12,WHITE,true); row.addView(name,new LinearLayout.LayoutParams(0,dp(42),1));
        Switch sw=new Switch(this);
        sw.setChecked(initial);
        sw.setText(initial?"ON":"OFF");
        sw.setTextColor(initial?Color.rgb(65,230,115):Color.rgb(255,90,90));
        sw.setOnCheckedChangeListener((button,on)->{
            button.setText(on?"ON":"OFF");
            button.setTextColor(on?Color.rgb(65,230,115):Color.rgb(255,90,90));
            prefs.edit().putBoolean(key,on).apply();
            changed.accept(on);
        });
        row.addView(sw); parent.addView(row);
    }

    // Equalizer 16-band berbentuk slider vertikal, tanpa grafik kurva.
    private void addBandSliderControls(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(1);
        card.setPadding(dp(8),dp(8),dp(8),dp(8));
        card.setBackground(round(CARD,16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(7),0,dp(7));
        panel.addView(card,lp);
        card.addView(label("♫  16-BAND GRAPHIC EQ",13,Color.rgb(40,220,255),true));
        card.addView(label("Geser tiap frekuensi naik/turun • tersimpan otomatis",9,Color.LTGRAY,false));
        HorizontalScrollView horizontal=new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(true);
        LinearLayout bandsRow=new LinearLayout(this);
        bandsRow.setOrientation(LinearLayout.HORIZONTAL);
        bandsRow.setGravity(Gravity.CENTER_VERTICAL);
        String[] names={"20","31","63","125","250","500","1k","2k","3k","4k","6k","8k","10k","12.5k","16k","20k"};
        for(int i=0;i<EQ_POINTS;i++){
            final int point=i;
            LinearLayout slot=new LinearLayout(this);
            slot.setOrientation(LinearLayout.VERTICAL);
            slot.setGravity(Gravity.CENTER);
            slot.setPadding(dp(2),dp(4),dp(2),dp(4));
            TextView value=label(Math.round(eqCurve[i]/100f)+" dB",9,Color.rgb(40,220,255),true);
            value.setGravity(Gravity.CENTER);
            slot.addView(value,new LinearLayout.LayoutParams(dp(48),dp(22)));
            VerticalFader slider=new VerticalFader(range[0],range[1],eqCurve[i],rgb[i%rgb.length]);
            slider.setOnValueChanged(v->{
                eqCurve[point]=(short)v;
                value.setText(Math.round(v/100f)+" dB");
                prefs.edit().putInt("eq_point_"+point,v).commit();
                updateLevelsFromCurve();
                applyEq();
                saveAllSettings();
            });
            slot.addView(slider,new LinearLayout.LayoutParams(dp(38),dp(150)));
            TextView frequency=label(names[i],9,WHITE,true);
            frequency.setGravity(Gravity.CENTER);
            slot.addView(frequency,new LinearLayout.LayoutParams(dp(48),dp(22)));
            bandsRow.addView(slot,new LinearLayout.LayoutParams(dp(52),-2));
        }
        horizontal.addView(bandsRow);
        card.addView(horizontal,new LinearLayout.LayoutParams(-1,dp(205)));
    }

    private void updateLevelsFromCurve(){
        if(eq==null||bands<=0||eqCurve==null)return;
        for(short band=0;band<bands;band++){
            int hz=Math.max(20,eq.getCenterFreq(band)/1000);
            double logHz=Math.log(hz), value=eqCurve[0];
            for(int p=0;p<EQ_POINTS-1;p++){
                double a=Math.log(EQ_FREQS[p]),b=Math.log(EQ_FREQS[p+1]);
                if(logHz>=a && logHz<=b){
                    double t=(logHz-a)/(b-a);
                    value=eqCurve[p]+(eqCurve[p+1]-eqCurve[p])*t;
                    break;
                }
                if(logHz>Math.log(EQ_FREQS[EQ_POINTS-1]))value=eqCurve[EQ_POINTS-1];
            }
            levels[band]=(short)Math.max(range[0],Math.min(range[1],Math.round(value)));
        }
    }

    private class MountainEqView extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final short[] values;
        private final float[] positions;
        private final int min,max,lineColor;
        private final java.util.function.BiConsumer<Integer,Integer> changed;
        private int active=-1;
        private float graphScale=1f;
        private final android.view.ScaleGestureDetector scaleDetector;
        MountainEqView(short[] values,float[] positions,int min,int max,int color,java.util.function.BiConsumer<Integer,Integer> changed){
            super(MainActivity.this); this.values=values;this.positions=positions;this.min=min;this.max=max;this.lineColor=color;this.changed=changed;
            scaleDetector=new android.view.ScaleGestureDetector(MainActivity.this,new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener(){
                public boolean onScale(android.view.ScaleGestureDetector detector){graphScale=Math.max(0.70f,Math.min(1.75f,graphScale*detector.getScaleFactor()));android.view.ViewGroup.LayoutParams lp=getLayoutParams();if(lp!=null){lp.height=dp(Math.round(248*graphScale));setLayoutParams(lp);requestLayout();}return true;}
            });
            setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        }
        private float xFor(int i){float left=dp(39),right=getWidth()-dp(8);return left+(right-left)*positions[i];}
        private float yFor(int v){float top=dp(18),bottom=getHeight()-dp(38);return bottom-(float)(v-min)/Math.max(1,max-min)*(bottom-top);}
        protected void onDraw(Canvas c){
            super.onDraw(c);
            float left=dp(39),right=getWidth()-dp(8),top=dp(18),bottom=getHeight()-dp(38);
            paint.setTextSize(dp(9));paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setTextAlign(Paint.Align.RIGHT);paint.setColor(Color.LTGRAY);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));
            for(int n=0;n<5;n++){
                float y=top+(bottom-top)*n/4f;
                paint.setColor(Color.rgb(43,61,83));c.drawLine(left,y,right,y,paint);
                int db=(int)Math.round((max-(max-min)*n/4.0)/100.0);
                paint.setStyle(Paint.Style.FILL);paint.setColor(Color.LTGRAY);
                c.drawText((db>0?"+":"")+db,left-dp(5),y+dp(3),paint);
                paint.setStyle(Paint.Style.STROKE);
            }
            String[] freqLabels={"20","50","100","200","500","1k","2k","5k","10k","20k"};
            double[] freqValues={20,50,100,200,500,1000,2000,5000,10000,20000};
            paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(dp(8));paint.setColor(Color.LTGRAY);
            for(int i=0;i<freqValues.length;i++){
                float x=left+(float)(Math.log(freqValues[i]/20.0)/Math.log(1000.0))*(right-left);
                c.drawLine(x,top,x,bottom,paint);
                c.drawText(freqLabels[i],x,getHeight()-dp(20),paint);
            }
            paint.setTextAlign(Paint.Align.LEFT);paint.setTextSize(dp(8));c.drawText("dB",dp(2),dp(11),paint);
            paint.setTextAlign(Paint.Align.RIGHT);c.drawText("Hz",right,getHeight()-dp(5),paint);
            if(values.length==0)return;
            float[] live=AudioOverlayService.getSpectrumLevels();
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setAlpha(105);
            for(int i=0;i<live.length;i++){
                float x=left+(right-left)*i/(float)(live.length-1);
                float h=live[i]*(bottom-top)*.34f;
                paint.setColor(rgb[Math.min(rgb.length-1,i*rgb.length/live.length)]);
                c.drawLine(x,bottom,x,bottom-h,paint);
            }
            paint.setAlpha(255);
            android.graphics.Path curve=new android.graphics.Path();
            curve.moveTo(xFor(0),yFor(values[0]));
            for(int i=1;i<values.length;i++)curve.lineTo(xFor(i),yFor(values[i]));
            android.graphics.Path fill=new android.graphics.Path(curve);
            fill.lineTo(xFor(values.length-1),bottom);fill.lineTo(xFor(0),bottom);fill.close();
            paint.setStyle(Paint.Style.FILL);paint.setColor(lineColor);paint.setAlpha(38);c.drawPath(fill,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(lineColor);paint.setAlpha(255);c.drawPath(curve,paint);
            for(int i=0;i<values.length;i++){
                paint.setStyle(Paint.Style.FILL);paint.setColor(lineColor);c.drawCircle(xFor(i),yFor(values[i]),dp(5),paint);
                paint.setColor(Color.WHITE);c.drawCircle(xFor(i),yFor(values[i]),dp(2),paint);
            }
            postInvalidateDelayed(40);
        }
        public boolean onTouchEvent(MotionEvent e){
            if(!isEnabled())return false;
            scaleDetector.onTouchEvent(e);
            if(e.getPointerCount()>1 || e.getAction()==MotionEvent.ACTION_POINTER_DOWN || e.getAction()==MotionEvent.ACTION_POINTER_UP){active=-1;getParent().requestDisallowInterceptTouchEvent(true);return true;}
            float left=dp(39),right=getWidth()-dp(8),usable=Math.max(1,right-left);
            float top=dp(18),bottom=getHeight()-dp(38);
            if(e.getAction()==MotionEvent.ACTION_DOWN){
                getParent().requestDisallowInterceptTouchEvent(true);
                active=0;float best=Float.MAX_VALUE;
                for(int i=0;i<values.length;i++){
                    float dx=e.getX()-xFor(i),dy=e.getY()-yFor(values[i]);
                    float d=dx*dx+dy*dy;
                    if(d<best){best=d;active=i;}
                }
                invalidate();return true;
            }
            if(e.getAction()==MotionEvent.ACTION_MOVE && active>=0 && active<values.length){
                float x=Math.max(left,Math.min(right,e.getX()));
                float pos=(x-left)/usable;
                float gap=values.length<=1?0:Math.min(0.025f,0.8f/(values.length-1));
                float minPos=active==0?0:positions[active-1]+gap;
                float maxPos=active==values.length-1?1:positions[active+1]-gap;
                positions[active]=Math.max(minPos,Math.min(maxPos,pos));
                float ratio=1-Math.max(0,Math.min(1,(e.getY()-top)/Math.max(1,bottom-top)));
                int v=min+Math.round(ratio*(max-min));
                values[active]=(short)v;
                final int idx=active;
                prefs.edit().putFloat("eq_x_"+idx,positions[idx]).apply();
                changed.accept(idx,v);invalidate();return true;
            }
            if(e.getAction()==MotionEvent.ACTION_UP || e.getAction()==MotionEvent.ACTION_CANCEL){
                getParent().requestDisallowInterceptTouchEvent(false);
                if(e.getAction()==MotionEvent.ACTION_UP)performClick();active=-1;return true;
            }
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }

    // HPF/LPF di sini adalah pendekatan memakai band-band EQ bawaan perangkat,
    // bukan filter DSP penuh. Hasil dan cakupan aplikasi lain bergantung pada Android/OEM.
    private void addFilterControls(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(1);
        card.setPadding(dp(10),dp(8),dp(10),dp(10));
        card.setBackground(round(CARD,16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.setMargins(0,dp(8),0,dp(8));
        panel.addView(card,lp);
        TextView heading=label("◉  HPF / LPF  •  FILTER EQ",15,WHITE,true);
        card.addView(heading);
        TextView hint=label("Rentang frekuensi sampai 20 kHz",10,Color.LTGRAY,false);
        card.addView(hint);
        addOneFilter("HPF  •  HIGH PASS FILTER","hpf",20,1000,80,true);
        addOneFilter("LPF  •  LOW PASS FILTER","lpf",1000,20000,18000,false);
    }
    private void addOneFilter(String title,String key,int minHz,int maxHz,int defaultHz,boolean highPass){
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(dp(10),dp(8),dp(10),dp(8)); card.setBackground(round(CARD,12));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2); cardLp.setMargins(dp(2),dp(5),dp(2),dp(5)); panel.addView(card,cardLp);
        LinearLayout head=new LinearLayout(this); head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name=label(title,12,WHITE,true); head.addView(name,new LinearLayout.LayoutParams(0,dp(34),1));
        CheckBox enabled=new CheckBox(this); enabled.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.rgb(65,230,115)));
        boolean on=prefs.getBoolean(key+"_on",false);
        enabled.setChecked(on);
        enabled.setText(on?"ON":"OFF");
        enabled.setTextColor(on?Color.rgb(65,230,115):Color.rgb(255,90,90));
        head.addView(enabled); card.addView(head);
        int saved=Math.max(minHz,Math.min(maxHz,prefs.getInt(key+"_hz",defaultHz)));
        TextView value=label(saved+" Hz",12,Color.rgb(65,230,220),true); card.addView(value);
        SeekBar freq=new SeekBar(this); freq.setMax(1000); freq.setProgress(freqToProgress(saved,minHz,maxHz)); card.addView(freq);
        LinearLayout slopeRow=new LinearLayout(this); slopeRow.setGravity(Gravity.CENTER_VERTICAL);
        slopeRow.addView(label("Slope",11,Color.LTGRAY,false));
        Spinner slope=new Spinner(this); String[] slopes={"6 dB/oct","12 dB/oct","18 dB/oct","24 dB/oct"};
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,slopes); slope.setAdapter(adapter);
        int slopeValue=prefs.getInt(key+"_slope",12); slope.setSelection(slopeValue/6-1);
        slopeRow.addView(slope,new LinearLayout.LayoutParams(dp(150),dp(42))); card.addView(slopeRow);
        enabled.setOnCheckedChangeListener((b,checked)->{
            enabled.setText(checked?"ON":"OFF");
            enabled.setTextColor(checked?Color.rgb(65,230,115):Color.rgb(255,90,90));
            prefs.edit().putBoolean(key+"_on",checked).apply();
            applyEq();
        });
        freq.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int p,boolean user){int hz=progressToFreq(p,minHz,maxHz);value.setText(hz+" Hz");if(user){prefs.edit().putInt(key+"_hz",hz).apply();applyEq();}}
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){}
        });
        slope.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> a,View v,int position,long id){prefs.edit().putInt(key+"_slope",(position+1)*6).apply();applyEq();}
            public void onNothingSelected(android.widget.AdapterView<?> a){}
        });
    }
    private int freqToProgress(int hz,int min,int max){double p=Math.log((double)hz/min)/Math.log((double)max/min);return (int)Math.round(p*1000);}
    private int progressToFreq(int p,int min,int max){return (int)Math.round(min*Math.pow((double)max/min,p/1000.0));}
    private void applyEq(){
        if(eq==null||levels==null)return;
        try{eq.setEnabled(eqOn&&masterPowerOn);}catch(Exception ignored){}
        boolean hOn=prefs.getBoolean("hpf_on",false), lOn=prefs.getBoolean("lpf_on",false);
        int hHz=prefs.getInt("hpf_hz",80), lHz=prefs.getInt("lpf_hz",18000);
        int hSlope=prefs.getInt("hpf_slope",12), lSlope=prefs.getInt("lpf_slope",12);
        for(short i=0;i<bands;i++){
            double hz=Math.max(1,eq.getCenterFreq(i)/1000.0); double cut=0;
            if(hOn && hz<hHz) cut-=hSlope*(Math.log(hHz/hz)/Math.log(2));
            if(lOn && hz>lHz) cut-=lSlope*(Math.log(hz/lHz)/Math.log(2));
            int v=(int)Math.round(levels[i]+cut*100);
            v=Math.max(range[0],Math.min(range[1],v));
            try{eq.setBandLevel(i,(short)v);}catch(Exception ignored){}
        }
    }
    private void addTitle(String s){TextView t=label("🎚  "+s,16,WHITE,true);t.setPadding(dp(5),dp(12),dp(5),dp(5));panel.addView(t);}
    private interface Change{void set(int v);}
    private void addSlider(String name,int min,int max,int initial,Change action,String suffix){
        String key="control_"+name.toLowerCase(Locale.US).replace(" ","_");
        int savedValue=prefs.getInt(key,key.equals("control_treble")?prefs.getInt("control_high",initial):initial);
        int value=Math.max(min,Math.min(max,savedValue));
        int color=rgb[Math.abs(name.hashCode())%rgb.length];

        LinearLayout card=new LinearLayout(this);
        card.setOrientation(1);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(13),dp(11),dp(13),dp(12));
        card.setBackground(round(CARD,17));
        LinearLayout.LayoutParams cardLp=new LinearLayout.LayoutParams(-1,-2);
        cardLp.setMargins(0,dp(6),0,dp(6));
        panel.addView(card,cardLp);

        TextView title=label(name,13,WHITE,true);
        title.setGravity(Gravity.CENTER);
        card.addView(title,new LinearLayout.LayoutParams(-1,dp(25)));

        TextView val=label(value+suffix,20,color,true);
        val.setGravity(Gravity.CENTER);
        card.addView(val,new LinearLayout.LayoutParams(-1,dp(31)));

        RotaryKnob knob=new RotaryKnob(min,max,value,color,suffix,v->{
            val.setText(v+suffix);
            action.set(v);
            android.content.SharedPreferences.Editor save=prefs.edit().putInt(key,v);
            if(key.equals("control_treble"))save.putInt("control_high",v);
            // commit() memastikan nilai knob langsung tersimpan ke memori permanen.
            save.commit();
        });
        LinearLayout.LayoutParams knobLp=new LinearLayout.LayoutParams(dp(184),dp(184));
        knobLp.gravity=Gravity.CENTER;
        card.addView(knob,knobLp);

        LinearLayout scale=new LinearLayout(this);
        scale.setGravity(Gravity.CENTER_VERTICAL);
        TextView low=label(min+suffix,10,Color.LTGRAY,false);
        TextView rangeLabel=label("PUTAR 270°",10,Color.rgb(145,165,190),true);
        rangeLabel.setGravity(Gravity.CENTER);
        TextView high=label(max+suffix,10,Color.LTGRAY,false);
        high.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        scale.addView(low,new LinearLayout.LayoutParams(0,dp(20),1));
        scale.addView(rangeLabel,new LinearLayout.LayoutParams(0,dp(20),2));
        scale.addView(high,new LinearLayout.LayoutParams(0,dp(20),1));
        card.addView(scale);
        action.set(value);
    }

    private class RotaryKnob extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int min,max,accent;
        private final String suffix;
        private final java.util.function.IntConsumer listener;
        private int value;
        private float downAngle,downValue;
        private boolean dragging=false;
        private final int[] colors={Color.rgb(255,45,105),Color.rgb(255,150,35),Color.rgb(255,225,45),Color.rgb(55,235,125),Color.rgb(35,210,255),Color.rgb(75,105,255),Color.rgb(190,70,255),Color.rgb(255,55,190)};
        RotaryKnob(int min,int max,int value,int accent,String suffix,java.util.function.IntConsumer listener){
            super(MainActivity.this);this.min=min;this.max=max;this.value=value;this.accent=accent;this.suffix=suffix;this.listener=listener;
            setLayerType(View.LAYER_TYPE_SOFTWARE,null);
            setContentDescription("Rotary control");
        }
        private float angleAt(float x,float y){return (float)Math.toDegrees(Math.atan2(y-getHeight()/2f,x-getWidth()/2f));}
        private float normAngle(float a){if(a<0)a+=360;if(a<135)a+=360;return Math.max(135,Math.min(405,a));}
        private float valueAngle(){return 135f+270f*(value-min)/Math.max(1f,max-min);}
        protected void onDraw(Canvas c){
            super.onDraw(c);
            float cx=getWidth()/2f,cy=getHeight()/2f;
            float radius=Math.min(getWidth(),getHeight())*.39f;
            float ring=dp(9);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(ring);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(Color.rgb(39,53,74));
            c.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,135,270,false,p);
            p.setShader(new android.graphics.SweepGradient(cx,cy,colors,null));
            c.drawArc(cx-radius,cy-radius,cx+radius,cy+radius,135,270,false,p);
            p.setShader(null);
            p.setStrokeWidth(dp(2));p.setColor(Color.argb(85,255,255,255));
            for(int i=0;i<=30;i++){
                float a=(float)Math.toRadians(135+i*9);
                float r1=radius+dp(9),r2=radius+dp(i%5==0?17:13);
                c.drawLine(cx+(float)Math.cos(a)*r1,cy+(float)Math.sin(a)*r1,cx+(float)Math.cos(a)*r2,cy+(float)Math.sin(a)*r2,p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setShader(new android.graphics.RadialGradient(cx-radius*.22f,cy-radius*.28f,radius*1.8f,new int[]{Color.rgb(65,82,108),Color.rgb(20,29,45),Color.rgb(8,13,23)},null,android.graphics.Shader.TileMode.CLAMP));
            c.drawCircle(cx,cy,radius-dp(5),p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(Color.rgb(93,112,143));c.drawCircle(cx,cy,radius-dp(5),p);
            float a=(float)Math.toRadians(valueAngle());
            float px=cx+(float)Math.cos(a)*(radius-dp(20)),py=cy+(float)Math.sin(a)*(radius-dp(20));
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(4));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(accent);
            p.setShadowLayer(dp(7),0,0,accent);c.drawLine(cx,cy,px,py,p);p.clearShadowLayer();
            p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);c.drawCircle(px,py,dp(5),p);
            p.setColor(Color.rgb(7,13,25));c.drawCircle(cx,cy,dp(8),p);
        }
        public boolean onTouchEvent(MotionEvent e){
            if(!isEnabled())return false;
            float angle=normAngle(angleAt(e.getX(),e.getY()));
            if(e.getAction()==MotionEvent.ACTION_DOWN){
                getParent().requestDisallowInterceptTouchEvent(true);
                downAngle=angle;downValue=value;dragging=true;return true;
            }
            if(e.getAction()==MotionEvent.ACTION_MOVE&&dragging){
                float delta=angle-downAngle;
                int next=Math.max(min,Math.min(max,Math.round(downValue+delta/270f*(max-min))));
                if(next!=value){value=next;listener.accept(value);invalidate();}
                return true;
            }
            if(e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL){
                dragging=false;getParent().requestDisallowInterceptTouchEvent(false);
                if(e.getAction()==MotionEvent.ACTION_UP)performClick();return true;
            }
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
    private void applyGain(){applyOutputGain();}
    private void applyOutputGain(){
        if(loudnessEnhancer==null) loudnessEnhancer=AudioOverlayService.getLoudnessEnhancer();
        if(loudnessEnhancer==null)return;
        try{
            // Tambahan gain mengikuti posisi fader SUB, LOW/BASS, dan MID.
            // Nilai fader positif memberi dorongan sampai maksimum +6 dB.
            int linkedGainMb=0;
            if(range!=null && range[1]>0){
                int total=0;
                for(int i=0;i<3;i++){
                    int fader=prefs.getInt("studio_fader_"+i,0);
                    total+=Math.max(0,Math.min(range[1],fader));
                }
                linkedGainMb=(int)Math.round((total/(3.0*range[1]))*600.0);
            }
            int gainMb=powerBoostOn?Math.max(-1200,Math.min(1200,gain*100+linkedGainMb)):0;
            loudnessEnhancer.setTargetGain(gainMb);
            loudnessEnhancer.setEnabled(masterPowerOn&&powerBoostOn&&gainMb!=0);
        }catch(Exception ignored){}
    }
    private void applyRange(int low,int high,int db){int safeDb=Math.max(-12,Math.min(12,db));String controlKey=null;if(low==20&&high==60)controlKey="control_sub_bass";else if(low==60&&high==250)controlKey="control_bass";else if(low==250&&high==4000)controlKey="control_mid";else if(low==4000&&high==20000)controlKey="control_treble";android.content.SharedPreferences.Editor save=prefs.edit();if(controlKey!=null){save.putInt(controlKey,safeDb);if(controlKey.equals("control_treble"))save.putInt("control_high",safeDb);}if(eq!=null){for(short i=0;i<bands;i++){int hz=eq.getCenterFreq(i)/1000;if(hz>=low&&hz<high){int v=Math.max(range[0],Math.min(range[1],safeDb*100));levels[i]=(short)v;try{eq.setBandLevel(i,(short)v);}catch(Exception ignored){}save.putInt("band_"+i,v);}}applyEq();}save.commit();}
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    private GradientDrawable round(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(r));d.setStroke(dp(1),Color.rgb(48,68,96));return d;}
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private class VerticalFader extends View{
        Paint p=new Paint(3);int min,max,value,color;java.util.function.IntConsumer listener;
        VerticalFader(int min,int max,int value,int color){super(MainActivity.this);this.min=min;this.max=max;this.value=value;this.color=color;}
        void setOnValueChanged(java.util.function.IntConsumer l){listener=l;}
        void setLinkedValue(int v){value=v;invalidate();}
        protected void onDraw(Canvas c){float x=getWidth()/2f,top=dp(8),bottom=getHeight()-dp(8);p.setStrokeWidth(dp(7));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(Color.rgb(48,62,84));c.drawLine(x,top,x,bottom,p);float y=bottom-(float)(value-min)/Math.max(1,max-min)*(bottom-top);p.setColor(color);c.drawLine(x,y,x,bottom,p);c.drawCircle(x,y,dp(7),p);p.setColor(WHITE);c.drawCircle(x,y,dp(3),p);}
        public boolean onTouchEvent(MotionEvent e){
            if(!isEnabled())return false;
            int action=e.getAction();
            if(action==MotionEvent.ACTION_DOWN)getParent().requestDisallowInterceptTouchEvent(true);
            if(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_MOVE){
                float top=dp(8),bottom=getHeight()-dp(8);
                float r=1-Math.max(0,Math.min(1,(e.getY()-top)/(bottom-top)));
                value=min+Math.round(r*(max-min));
                if(listener!=null)listener.accept(value);
                invalidate();return true;
            }
            if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
                getParent().requestDisallowInterceptTouchEvent(false);
                if(action==MotionEvent.ACTION_UP)performClick();
                return true;
            }
            return true;
        }
        public boolean performClick(){super.performClick();return true;}
    }
    @Override protected void onDestroy(){stopSample();if(sampleTts!=null){sampleTts.stop();sampleTts.shutdown();sampleTts=null;}if(youtubeWebView!=null)youtubeWebView.destroy();super.onDestroy();}
}