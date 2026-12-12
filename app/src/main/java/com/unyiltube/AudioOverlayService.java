package com.unyilaudio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class AudioOverlayService extends Service {
    private WindowManager wm;
    private View panel;
    private AudioManager audio;
    private WindowManager.LayoutParams lp;
    private int sx,sy,tx,ty;
    private static final String CH="unyilaudio_float";
    private static Equalizer systemEq;
    private static BassBoost systemBassBoost;

    public static synchronized Equalizer getEqualizer() {
        if(systemEq==null) {
            try { systemEq=new Equalizer(0,0); systemEq.setEnabled(true); }
            catch(Exception e) { systemEq=null; }
        }
        return systemEq;
    }

    public static synchronized BassBoost getBassBoost() {
        if(systemBassBoost==null) {
            try { systemBassBoost=new BassBoost(0,0); systemBassBoost.setEnabled(true); }
            catch(Exception e) { systemBassBoost=null; }
        }
        return systemBassBoost;
    }

    private void ensureAudioEffects() {
        Equalizer e=getEqualizer();
        if(e!=null) try { e.setEnabled(true); } catch(Exception ignored) {}
        BassBoost b=getBassBoost();
        if(b!=null) try { b.setEnabled(true); } catch(Exception ignored) {}
    }

    @Override public void onCreate() {
        super.onCreate();
        audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        ensureAudioEffects();
        if(Build.VERSION.SDK_INT>=26) {
            NotificationChannel c=new NotificationChannel(CH,"UNYILAUDIO",NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
            Notification n=new Notification.Builder(this,CH)
                .setContentTitle("UNYILAUDIO EQ aktif")
                .setContentText("Equalizer berjalan di layanan latar belakang")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();
            startForeground(7,n);
        }
        if(Build.VERSION.SDK_INT<23 || Settings.canDrawOverlays(this)) show();
    }

    private void show() {
        if(panel!=null) return;
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(1);
        b.setPadding(14,12,14,12);
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(Color.rgb(12,22,38));
        bg.setCornerRadius(22);
        bg.setStroke(2,Color.rgb(45,220,130));
        b.setBackground(bg);

        TextView h=new TextView(this);
        h.setText("♫ UNYILAUDIO  •  GESER");
        h.setTextColor(Color.WHITE);
        h.setPadding(5,4,5,10);
        b.addView(h);
        h.setOnTouchListener((v,e)->{
            if(e.getAction()==MotionEvent.ACTION_DOWN) {
                sx=lp.x; sy=lp.y; tx=(int)e.getRawX(); ty=(int)e.getRawY(); return true;
            }
            if(e.getAction()==MotionEvent.ACTION_MOVE) {
                lp.x=sx+(int)e.getRawX()-tx;
                lp.y=sy+(int)e.getRawY()-ty;
                wm.updateViewLayout(panel,lp); return true;
            }
            return true;
        });

        TextView t=new TextView(this);
        t.setText("VOLUME MEDIA");
        t.setTextColor(Color.rgb(60,235,145));
        b.addView(t);
        int max=audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        SeekBar s=new SeekBar(this);
        s.setMax(max);
        s.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        b.addView(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar x,int v,boolean u){if(u)audio.setStreamVolume(AudioManager.STREAM_MUSIC,v,0);}
            public void onStartTrackingTouch(SeekBar x){}
            public void onStopTrackingTouch(SeekBar x){}
        });

        LinearLayout row=new LinearLayout(this);
        TextView open=new TextView(this);
        open.setText("BUKA MIXER");
        open.setTextColor(Color.WHITE);
        open.setPadding(8,12,12,5);
        row.addView(open);
        open.setOnClickListener(v->{
            Intent i=new Intent(this,MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        });
        TextView close=new TextView(this);
        close.setText("SEMBUNYIKAN");
        close.setTextColor(Color.RED);
        close.setPadding(12,12,8,5);
        row.addView(close);
        close.setOnClickListener(v->hideOverlay());
        b.addView(row);

        panel=b;
        int type=Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE;
        lp=new WindowManager.LayoutParams(-2,-2,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        lp.gravity=Gravity.RIGHT|Gravity.CENTER_VERTICAL;
        lp.x=12;
        wm.addView(panel,lp);
    }

    private void hideOverlay() {
        if(panel!=null) {
            try { wm.removeView(panel); } catch(Exception ignored) {}
            panel=null;
        }
        // Layanan foreground dan efek EQ tetap berjalan.
    }

    @Override public int onStartCommand(Intent i,int flags,int startId) {
        ensureAudioEffects();
        if(panel==null && (Build.VERSION.SDK_INT<23 || Settings.canDrawOverlays(this))) show();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        hideOverlay();
        synchronized(AudioOverlayService.class) {
            if(systemEq!=null) { try { systemEq.setEnabled(false); systemEq.release(); } catch(Exception ignored) {} systemEq=null; }
            if(systemBassBoost!=null) { try { systemBassBoost.setEnabled(false); systemBassBoost.release(); } catch(Exception ignored) {} systemBassBoost=null; }
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}