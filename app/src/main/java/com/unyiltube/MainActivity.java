package com.unyiltube;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.view.MotionEvent;
import android.view.Gravity;
import android.widget.*;
import android.media.AudioManager;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.SharedPreferences;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(7, 13, 25);
    private static final int CARD = Color.rgb(17, 28, 46);
    private static final int GREEN = Color.rgb(30, 235, 91);
    private static final int WHITE = Color.WHITE;
    private GeckoView browser;
    private GeckoSession session;
    private static GeckoRuntime runtime;
    private EditText address;
    private AudioManager audioManager;
    private SharedPreferences audioPrefs;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private LinearLayout audioPanel;
    private LinearLayout mixerStrip;
    private HorizontalScrollView mixerScroll;
    private TextView bandInfo;
    private short[] bandRange;
    private short[] bandLevels;
    private int bands;
    private int gainDb = 0;
    private int bassBoostValue = 0;
    private boolean panelVisible = true;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        audioManager = (AudioManager)getSystemService(AUDIO_SERVICE);
        audioPrefs = getSharedPreferences("unyiltube_audio_settings", MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(6));
        root.setBackgroundColor(BG);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = label("▶  UNYIL", 23, WHITE, true);
        TextView tube = label("TUBE", 23, Color.RED, true);
        header.addView(logo);
        header.addView(tube);
        TextView status = label("  ● SIAP", 12, GREEN, true);
        header.addView(status);
        header.setPadding(dp(6), dp(4), dp(6), dp(8));
        root.addView(header);

        LinearLayout addressRow = new LinearLayout(this);
        addressRow.setGravity(Gravity.CENTER_VERTICAL);
        address = new EditText(this);
        address.setSingleLine(true);
        address.setText("https://www.youtube.com");
        address.setTextColor(WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setTextSize(13);
        address.setPadding(dp(10), 0, dp(10), 0);
        address.setBackground(round(CARD, 14));
        addressRow.addView(address, new LinearLayout.LayoutParams(0, dp(46), 1));
        Button go = button("BUKA", GREEN);
        addressRow.addView(go, new LinearLayout.LayoutParams(dp(78), dp(46)));
        root.addView(addressRow);

        browser = new GeckoView(this);
        root.addView(browser, new LinearLayout.LayoutParams(-1, 0, 1.15f));

        Button toggle = button("♫  PENGATURAN AUDIO  ⌃", Color.rgb(35, 70, 115));
        LinearLayout.LayoutParams toggleParams = new LinearLayout.LayoutParams(-1, dp(46));
        toggleParams.topMargin = dp(7);
        root.addView(toggle, toggleParams);

        ScrollView panelScroll = new ScrollView(this);
        panelScroll.setFillViewport(true);
        audioPanel = new LinearLayout(this);
        audioPanel.setOrientation(LinearLayout.VERTICAL);
        audioPanel.setPadding(dp(4), dp(8), dp(4), dp(12));
        panelScroll.addView(audioPanel);
        root.addView(panelScroll, new LinearLayout.LayoutParams(-1, 0, 1.15f));

        setContentView(root);

        if (runtime == null) runtime = GeckoRuntime.create(this);
        session = new GeckoSession();
        session.open(runtime);
        browser.setSession(session);
        session.loadUri("https://www.youtube.com");
        go.setOnClickListener(v -> bukaWebsite());
        address.setOnEditorActionListener((v, action, event) -> { bukaWebsite(); return true; });
        toggle.setOnClickListener(v -> {
            panelVisible = !panelVisible;
            panelScroll.setVisibility(panelVisible ? View.VISIBLE : View.GONE);
            toggle.setText(panelVisible ? "♫  PENGATURAN AUDIO  ⌃" : "♫  PENGATURAN AUDIO  ⌄");
        });
        buildAudioPanel();
    }

    private void bukaWebsite() {
        String text = address.getText().toString().trim();
        if (text.isEmpty()) return;
        if (text.contains(" ") || !text.contains(".")) text = "https://www.google.com/search?q=" + android.net.Uri.encode(text);
        else if (!text.startsWith("http://") && !text.startsWith("https://")) text = "https://" + text;
        session.loadUri(text);
    }

    private void buildAudioPanel() {
        audioPanel.removeAllViews();
        addSectionTitle("PENGATURAN AUDIO");
        try {
            equalizer = new Equalizer(0, 0);
            equalizer.setEnabled(true);
            bandRange = equalizer.getBandLevelRange();
            bands = equalizer.getNumberOfBands();
            bandLevels = new short[bands];
            for (short i = 0; i < bands; i++) {
                bandLevels[i] = (short) audioPrefs.getInt("eq_band_" + i, equalizer.getBandLevel(i));
                setBand(i, bandLevels[i]);
            }
            bandInfo = label("Equalizer HP: " + bands + " band tersedia", 12, Color.LTGRAY, false);
            audioPanel.addView(bandInfo);
            addVerticalBands();

            addSectionTitle("DIGITAL MIXER — KONTROL NADA");
            addSlider("Gain / Preamp", -12, 12, 0, value -> {
                gainDb = value;
                applyGain();
            }, " dB");
            addSlider("Sub Bass", -12, 12, 0, value -> applyRange(20, 60, value), " dB");
            addSlider("Bass", -12, 12, 0, value -> applyRange(60, 250, value), " dB");
            addSlider("Mid", -12, 12, 0, value -> applyRange(250, 4000, value), " dB");
            addSlider("Treble", -12, 12, 0, value -> applyRange(4000, 20000, value), " dB");
        } catch (Exception e) {
            audioPanel.addView(label("Equalizer sistem tidak tersedia pada HP ini.", 13, Color.YELLOW, false));
        }

        try {
            bassBoost = new BassBoost(0, 0);
            bassBoost.setEnabled(true);
            addSlider("Bass Boost", 0, 1000, 0, value -> {
                bassBoostValue = value;
                try { if (bassBoost != null) bassBoost.setStrength((short)value); } catch (Exception ignored) {}
            }, "%");
        } catch (Exception e) {
            audioPanel.addView(label("Bass Boost tidak didukung perangkat.", 12, Color.LTGRAY, false));
        }

        int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        addSlider("Volume Media", 0, max, current, value ->
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0),
            " / " + max);

        LinearLayout note = new LinearLayout(this);
        note.setOrientation(LinearLayout.VERTICAL);
        note.setPadding(dp(12), dp(10), dp(12), dp(10));
        note.setBackground(round(Color.rgb(8, 55, 43), 14));
        note.addView(label("COMPRESSOR / LIMITER", 14, GREEN, true));
        note.addView(label("Belum didukung secara konsisten oleh efek audio bawaan Android, jadi belum diaktifkan agar tidak menampilkan kontrol palsu.", 11, Color.LTGRAY, false));
        audioPanel.addView(note);
        audioPanel.addView(label("Catatan: jumlah band mengikuti kemampuan HP. Efek audio sistem mungkin tidak memproses suara GeckoView pada semua perangkat.", 11, Color.LTGRAY, false));
    }

    private void addVerticalBands() {
        if (bands <= 0) return;
        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setHorizontalScrollBarEnabled(true);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.BOTTOM);
        row.setPadding(dp(5), dp(8), dp(5), dp(4));
        for (short i = 0; i < bands; i++) {
            final short band = i;
            int hz = equalizer.getCenterFreq(band) / 1000;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            TextView val = label(String.valueOf(bandLevels[i] / 100) + "dB", 10, rgbColor(i), true);
            int bandColor = rgbColor(i);
            VerticalFader fader = new VerticalFader(this, bandRange[0], bandRange[1], bandLevels[i], bandColor);
            fader.setOnValueChanged(value -> {
                setBand(band, value);
                val.setText(String.valueOf(value / 100) + "dB");
                bandLevels[band] = (short)value;
                audioPrefs.edit().putInt("eq_band_" + band, value).apply();
            });
            cell.addView(val);
            cell.addView(fader, new LinearLayout.LayoutParams(dp(25), dp(132)));
            TextView freq = label(hz >= 1000 ? String.format(Locale.US, "%.1fk", hz / 1000f) : hz + "", 9, Color.LTGRAY, false);
            cell.addView(freq);
            row.addView(cell, new LinearLayout.LayoutParams(dp(39), -2));
        }
        horizontal.addView(row);
        audioPanel.addView(horizontal);
    }

    private void applyGain() {
        if (equalizer == null || bandLevels == null) return;
        for (short i = 0; i < bands; i++) {
            int value = Math.max(bandRange[0], Math.min(bandRange[1], bandLevels[i] + gainDb * 100));
            try { equalizer.setBandLevel(i, (short)value); } catch (Exception ignored) {}
        }
    }

    private void applyRange(int lowHz, int highHz, int db) {
        if (equalizer == null) return;
        for (short i = 0; i < bands; i++) {
            int hz = equalizer.getCenterFreq(i) / 1000;
            if (hz >= lowHz && hz < highHz) {
                int value = Math.max(bandRange[0], Math.min(bandRange[1], db * 100));
                setBand(i, value);
                bandLevels[i] = (short)value;
                audioPrefs.edit().putInt("eq_band_" + i, value).apply();
            }
        }
    }

    private void setBand(short band, int value) {
        try { if (equalizer != null) equalizer.setBandLevel(band, (short)value); } catch (Exception ignored) {}
    }

    private void addSlider(String name, int min, int max, int initial, ValueChange change, String suffix) {
        if (mixerStrip == null) {
            mixerScroll = new HorizontalScrollView(this);
            mixerScroll.setHorizontalScrollBarEnabled(true);
            mixerStrip = new LinearLayout(this);
            mixerStrip.setOrientation(LinearLayout.HORIZONTAL);
            mixerStrip.setGravity(Gravity.BOTTOM);
            mixerStrip.setPadding(dp(3), dp(8), dp(3), dp(8));
            mixerScroll.addView(mixerStrip);
            audioPanel.addView(mixerScroll, new LinearLayout.LayoutParams(-1, -2));
        }

        String key = "slider_" + name.toLowerCase(Locale.US).replaceAll("[^a-z0-9]+", "_");
        int restored = Math.max(min, Math.min(max, audioPrefs.getInt(key, initial)));

        LinearLayout channel = new LinearLayout(this);
        channel.setOrientation(LinearLayout.VERTICAL);
        channel.setGravity(Gravity.CENTER_HORIZONTAL);
        channel.setPadding(dp(5), dp(8), dp(5), dp(8));
        channel.setBackground(round(CARD, 12));
        LinearLayout.LayoutParams channelParams = new LinearLayout.LayoutParams(dp(82), dp(202));
        channelParams.setMargins(dp(3), 0, dp(3), 0);
        mixerStrip.addView(channel, channelParams);

        int channelColor = rgbColor(mixerStrip.getChildCount() + 1);
        TextView valueText = label(String.valueOf(restored) + suffix, 11, channelColor, true);
        valueText.setGravity(Gravity.CENTER);
        channel.addView(valueText, new LinearLayout.LayoutParams(-1, dp(24)));

        VerticalFader fader = new VerticalFader(this, min, max, restored, channelColor);
        fader.setOnValueChanged(value -> {
            valueText.setText(value + suffix);
            change.changed(value);
            audioPrefs.edit().putInt(key, value).apply();
        });
        channel.addView(fader, new LinearLayout.LayoutParams(dp(42), 0, 1));

        TextView nameText = label(name, 10, WHITE, true);
        nameText.setGravity(Gravity.CENTER);
        nameText.setMaxLines(2);
        channel.addView(nameText, new LinearLayout.LayoutParams(-1, dp(38)));

        change.changed(restored);
    }

    private void addSectionTitle(String text) {
        TextView t = label("🎚  " + text, 18, WHITE, true);
        t.setPadding(dp(7), dp(5), dp(7), dp(9));
        audioPanel.addView(t);
    }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private Button button(String text, int color) {
        Button b = new Button(this); b.setText(text); b.setTextColor(WHITE);
        b.setTextSize(12); b.setAllCaps(false); b.setBackground(round(color, 13));
        return b;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), Color.rgb(48, 68, 96)); return d;
    }
    private int dp(float value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }
    private interface ValueChange { void changed(int value); }

    private int rgbColor(int index) {
        int[] colors = { Color.rgb(255, 55, 95), Color.rgb(255, 145, 35), Color.rgb(255, 220, 45), Color.rgb(65, 230, 115), Color.rgb(35, 205, 255), Color.rgb(65, 115, 255), Color.rgb(180, 75, 255), Color.rgb(255, 65, 190) };
        return colors[Math.floorMod(index, colors.length)];
    }

    private class VerticalFader extends View {
        private final Paint paint = new Paint(3);
        private final int accentColor;
        private final int min, max;
        private int value;
        private java.util.function.IntConsumer listener;
        VerticalFader(android.content.Context c, int min, int max, int initial, int accentColor) {
            super(c); this.min=min; this.max=max; this.value=initial; this.accentColor=accentColor;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }
        void setOnValueChanged(java.util.function.IntConsumer l) { listener=l; }
        protected void onDraw(Canvas c) {
            super.onDraw(c);
            float cx=getWidth()/2f, top=dp(7), bottom=getHeight()-dp(7);
            paint.setColor(Color.rgb(48, 62, 84)); paint.setStrokeWidth(dp(7)); paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawLine(cx, top, cx, bottom, paint);
            float ratio=(float)(value-min)/Math.max(1,max-min);
            float y=bottom-ratio*(bottom-top);
            paint.setColor(accentColor); c.drawLine(cx, y, cx, bottom, paint);
            paint.setColor(accentColor); c.drawCircle(cx,y,dp(7),paint);
            paint.setColor(WHITE); c.drawCircle(cx,y,dp(3),paint);
        }
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction()==MotionEvent.ACTION_DOWN || e.getAction()==MotionEvent.ACTION_MOVE || e.getAction()==MotionEvent.ACTION_UP) {
                float top=dp(7), bottom=getHeight()-dp(7);
                float ratio=1f-Math.max(0f,Math.min(1f,(e.getY()-top)/(bottom-top)));
                value=min+Math.round(ratio*(max-min));
                if(listener!=null) listener.accept(value);
                invalidate(); return true;
            }
            return true;
        }
    }

    @Override protected void onDestroy() {
        if (equalizer != null) { try { equalizer.setEnabled(false); equalizer.release(); } catch (Exception ignored) {} equalizer=null; }
        if (bassBoost != null) { try { bassBoost.setEnabled(false); bassBoost.release(); } catch (Exception ignored) {} bassBoost=null; }
        super.onDestroy();
    }
    @Override public void onBackPressed() {
        if (session != null && session.getNavigationDelegate() != null) session.goBack();
        else super.onBackPressed();
    }
}