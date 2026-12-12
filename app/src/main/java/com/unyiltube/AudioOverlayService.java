package com.unyilaudio;

import android.app.*;
import android.content.*;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;
import android.media.audiofx.LoudnessEnhancer;
import android.os.*;
import android.content.SharedPreferences;

public class AudioOverlayService extends Service {
    private static final String CH="unyilaudio_eq_service";
    private static Equalizer systemEq;
    private static BassBoost systemBassBoost;
    private static LoudnessEnhancer systemLoudnessEnhancer;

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

    public static synchronized LoudnessEnhancer getLoudnessEnhancer() {
        if(systemLoudnessEnhancer==null) { try { systemLoudnessEnhancer=new LoudnessEnhancer(0); systemLoudnessEnhancer.setEnabled(false); } catch(Exception e) { systemLoudnessEnhancer=null; } }
        return systemLoudnessEnhancer;
    }

    private void ensureAudioEffects() {
        SharedPreferences p=getSharedPreferences("unyilaudio_settings",MODE_PRIVATE);
        Equalizer e=getEqualizer();
        if(e!=null) try { e.setEnabled(p.getBoolean("eq_on",true)); } catch(Exception ignored) {}
        BassBoost b=getBassBoost();
        if(b!=null) try { b.setEnabled(p.getBoolean("bass_boost_on",false)); } catch(Exception ignored) {}
        LoudnessEnhancer le=getLoudnessEnhancer();
        if(le!=null) try { int gainMb=p.getBoolean("power_boost_on",true)?Math.max(-1200,Math.min(600,p.getInt("control_gain",3)*100)):0; le.setTargetGain(gainMb); le.setEnabled(p.getBoolean("power_boost_on",true)&&gainMb!=0); } catch(Exception ignored) {}
    }

    @Override public void onCreate() {
        super.onCreate();
        ensureAudioEffects();
        if(Build.VERSION.SDK_INT>=26) {
            NotificationChannel c=new NotificationChannel(CH,"UNYILAUDIO EQ",NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
            Notification n=new Notification.Builder(this,CH)
                .setContentTitle("UNYILAUDIO EQ aktif")
                .setContentText("Layanan equalizer berjalan di latar belakang")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .build();
            startForeground(7,n);
        }
    }

    @Override public int onStartCommand(Intent i,int flags,int startId) {
        ensureAudioEffects();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        synchronized(AudioOverlayService.class) {
            if(systemEq!=null) { try { systemEq.setEnabled(false); systemEq.release(); } catch(Exception ignored) {} systemEq=null; }
            if(systemBassBoost!=null) { try { systemBassBoost.setEnabled(false); systemBassBoost.release(); } catch(Exception ignored) {} systemBassBoost=null; }
            if(systemLoudnessEnhancer!=null) { try { systemLoudnessEnhancer.setEnabled(false); systemLoudnessEnhancer.release(); } catch(Exception ignored) {} systemLoudnessEnhancer=null; }
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
