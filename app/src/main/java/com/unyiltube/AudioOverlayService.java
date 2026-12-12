package com.unyilaudio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.media.audiofx.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.content.pm.PackageManager;

public class AudioOverlayService extends Service {
 private static final String CH="unyilaudio_eq_service";
 private static Equalizer systemEq; private static BassBoost systemBassBoost; private static LoudnessEnhancer systemLoudnessEnhancer; private static Virtualizer systemVirtualizer; private static PresetReverb systemReverb; private static Visualizer visualizer; private static AudioOverlayService instance;
 private static volatile float[] spectrumLevels=new float[64];
 private WindowManager windowManager; private View floatingView; private TextView powerButton; private boolean overlayAdded=false;
 public static synchronized Equalizer getEqualizer(){if(systemEq==null)try{systemEq=new Equalizer(0,0);systemEq.setEnabled(true);}catch(Exception e){systemEq=null;}return systemEq;}
 public static synchronized BassBoost getBassBoost(){if(systemBassBoost==null)try{systemBassBoost=new BassBoost(0,0);systemBassBoost.setEnabled(true);}catch(Exception e){systemBassBoost=null;}return systemBassBoost;}
 public static synchronized LoudnessEnhancer getLoudnessEnhancer(){if(systemLoudnessEnhancer==null)try{systemLoudnessEnhancer=new LoudnessEnhancer(0);systemLoudnessEnhancer.setEnabled(false);}catch(Exception e){systemLoudnessEnhancer=null;}return systemLoudnessEnhancer;}
 public static synchronized Virtualizer getVirtualizer(){if(systemVirtualizer==null)try{systemVirtualizer=new Virtualizer(0,0);systemVirtualizer.setEnabled(false);}catch(Exception e){systemVirtualizer=null;}return systemVirtualizer;}
 public static synchronized PresetReverb getReverb(){if(systemReverb==null)try{systemReverb=new PresetReverb(0,0);systemReverb.setEnabled(false);}catch(Exception e){systemReverb=null;}return systemReverb;}
 public static float[] getSpectrumLevels(){return spectrumLevels.clone();}
 public static synchronized void startVisualizer(){
  if(instance==null||visualizer!=null)return;
  if(instance.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
  try{visualizer=new Visualizer(0);visualizer.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
   visualizer.setDataCaptureListener(new Visualizer.OnDataCaptureListener(){
    public void onWaveFormDataCapture(Visualizer v,byte[] data,int rate){}
    public void onFftDataCapture(Visualizer v,byte[] fft,int rate){int n=spectrumLevels.length,bins=fft.length/2;float[] next=new float[n];for(int i=0;i<n;i++){int bin=1+(int)((long)i*(bins-2)/n);if(bin<1||bin>=bins)continue;float re=fft[2*bin],im=fft[2*bin+1],mag=(float)Math.sqrt(re*re+im*im);next[i]=Math.min(1f,(float)(Math.log1p(mag)/Math.log(128)));}spectrumLevels=next;}
   },Visualizer.getMaxCaptureRate()/2,false,true);visualizer.setEnabled(true);
  }catch(Exception e){if(visualizer!=null){try{visualizer.release();}catch(Exception ignored){}visualizer=null;}}
 }
 private static synchronized void stopVisualizer(){if(visualizer!=null){try{visualizer.setEnabled(false);visualizer.release();}catch(Exception ignored){}visualizer=null;}}
 private void ensureAudioEffects(){android.content.SharedPreferences p=getSharedPreferences("unyilaudio_settings",MODE_PRIVATE);Equalizer e=getEqualizer();if(e!=null)try{e.setEnabled(p.getBoolean("eq_on",true));short count=e.getNumberOfBands();for(short band=0;band<count;band++){int saved=p.getInt("band_"+band,e.getBandLevel(band));short[] range=e.getBandLevelRange();e.setBandLevel(band,(short)Math.max(range[0],Math.min(range[1],saved)));}}catch(Exception ignored){}BassBoost b=getBassBoost();if(b!=null)try{b.setEnabled(p.getBoolean("bass_boost_on",false));}catch(Exception ignored){}Virtualizer v=getVirtualizer();if(v!=null)try{v.setEnabled(p.getBoolean("virtualizer_on",false));v.setStrength((short)p.getInt("virtualizer_strength",500));}catch(Exception ignored){}PresetReverb r=getReverb();if(r!=null)try{r.setPreset((short)p.getInt("reverb_preset",0));r.setEnabled(p.getBoolean("reverb_on",false));}catch(Exception ignored){}LoudnessEnhancer le=getLoudnessEnhancer();if(le!=null)try{int g=p.getBoolean("power_boost_on",true)?Math.max(-1200,Math.min(600,p.getInt("control_volume_boost",3)*100)):0;le.setTargetGain(g);le.setEnabled(p.getBoolean("power_boost_on",true)&&g!=0);}catch(Exception ignored){}}
 private void toggleEq(){android.content.SharedPreferences p=getSharedPreferences("unyilaudio_settings",MODE_PRIVATE);if(p.getBoolean("settings_locked",false)){if(powerButton!=null)Toast.makeText(this,"Pengaturan terkunci. Buka kunci dari aplikasi UNYIL AUDIO.",Toast.LENGTH_SHORT).show();return;}boolean on=!p.getBoolean("eq_on",true);p.edit().putBoolean("eq_on",on).apply();Equalizer e=getEqualizer();if(e!=null)try{e.setEnabled(on);}catch(Exception ignored){}if(powerButton!=null){powerButton.setText(on?"EQ  ON":"EQ  OFF");powerButton.setTextColor(on?Color.rgb(80,255,140):Color.LTGRAY);}}
 private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius*getResources().getDisplayMetrics().density);d.setStroke((int)(getResources().getDisplayMetrics().density),Color.rgb(45,100,145));return d;}
 private void addFloatingPanel(){
  if(overlayAdded||!Settings.canDrawOverlays(this))return;
  windowManager=(WindowManager)getSystemService(WINDOW_SERVICE);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.HORIZONTAL);root.setGravity(Gravity.CENTER_VERTICAL);root.setPadding(10,7,8,7);root.setBackground(bg(Color.rgb(10,19,34),28));
  TextView drag=new TextView(this);drag.setText("✥ UNYIL");drag.setTextColor(Color.WHITE);drag.setTextSize(13);drag.setTypeface(null,1);drag.setPadding(5,8,10,8);root.addView(drag);
  powerButton=new TextView(this);powerButton.setTextSize(12);powerButton.setTypeface(null,1);powerButton.setGravity(Gravity.CENTER);powerButton.setPadding(13,10,13,10);powerButton.setBackground(bg(Color.rgb(22,66,52),20));root.addView(powerButton);
  TextView close=new TextView(this);close.setText("  ×");close.setTextColor(Color.LTGRAY);close.setTextSize(19);close.setPadding(4,2,2,2);root.addView(close);
  powerButton.setOnClickListener(v->toggleEq());close.setOnClickListener(v->removeFloatingPanel());
  final WindowManager.LayoutParams lp=new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,Build.VERSION.SDK_INT>=26?WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY:WindowManager.LayoutParams.TYPE_PHONE,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
  lp.gravity=Gravity.TOP|Gravity.END;lp.x=12;lp.y=180;
  drag.setOnTouchListener(new View.OnTouchListener(){int sx,sy;float tx,ty;public boolean onTouch(View v,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){sx=lp.x;sy=lp.y;tx=e.getRawX();ty=e.getRawY();return true;}if(e.getAction()==MotionEvent.ACTION_MOVE){lp.x=Math.max(0,sx+(int)(tx-e.getRawX()));lp.y=Math.max(0,sy+(int)(e.getRawY()-ty));try{windowManager.updateViewLayout(root,lp);}catch(Exception ignored){}return true;}return e.getAction()==MotionEvent.ACTION_UP||e.getAction()==MotionEvent.ACTION_CANCEL;}});
  try{windowManager.addView(root,lp);floatingView=root;overlayAdded=true;toggleButtonText();}catch(Exception ignored){}
 }
 private void toggleButtonText(){if(powerButton!=null){boolean on=getSharedPreferences("unyilaudio_settings",MODE_PRIVATE).getBoolean("eq_on",true);powerButton.setText(on?"EQ  ON":"EQ  OFF");powerButton.setTextColor(on?Color.rgb(80,255,140):Color.LTGRAY);}}
 private void removeFloatingPanel(){if(windowManager!=null&&floatingView!=null)try{windowManager.removeView(floatingView);}catch(Exception ignored){}floatingView=null;powerButton=null;overlayAdded=false;}
 @Override public void onCreate(){super.onCreate();instance=this;ensureAudioEffects();startVisualizer();if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CH,"UNYILAUDIO EQ",NotificationManager.IMPORTANCE_LOW);((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);Notification n=new Notification.Builder(this,CH).setContentTitle("UNYILAUDIO EQ aktif").setContentText("Panel kontrol audio mengambang aktif").setSmallIcon(android.R.drawable.ic_media_play).build();startForeground(7,n);}addFloatingPanel();}
 @Override public int onStartCommand(Intent i,int flags,int id){ensureAudioEffects();addFloatingPanel();toggleButtonText();return START_STICKY;}
 @Override public void onDestroy(){removeFloatingPanel();stopVisualizer();instance=null;synchronized(AudioOverlayService.class){if(systemEq!=null){try{systemEq.setEnabled(false);systemEq.release();}catch(Exception ignored){}systemEq=null;}if(systemBassBoost!=null){try{systemBassBoost.setEnabled(false);systemBassBoost.release();}catch(Exception ignored){}systemBassBoost=null;}if(systemLoudnessEnhancer!=null){try{systemLoudnessEnhancer.setEnabled(false);systemLoudnessEnhancer.release();}catch(Exception ignored){}systemLoudnessEnhancer=null;}if(systemVirtualizer!=null){try{systemVirtualizer.setEnabled(false);systemVirtualizer.release();}catch(Exception ignored){}systemVirtualizer=null;}if(systemReverb!=null){try{systemReverb.setEnabled(false);systemReverb.release();}catch(Exception ignored){}systemReverb=null;}}super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}