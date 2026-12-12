package com.unyiltube;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.Button;
import android.widget.TextView;
import android.widget.SeekBar;
import android.widget.ScrollView;
import android.widget.Toast;
import android.media.AudioManager;
import android.media.audiofx.Equalizer;
import android.media.audiofx.BassBoost;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;

public class MainActivity extends Activity {
    private GeckoView browser;
    private GeckoSession session;
    private static GeckoRuntime runtime;
    private EditText address;
    private AudioManager audioManager;
    private Equalizer equalizer;
    private BassBoost bassBoost;
    private LinearLayout audioPanel;
    private boolean panelBuilt = false;
    private short[] bandRange;

    private interface Change { void apply(int value); }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 23, 42));

        TextView logo = new TextView(this);
        logo.setText("▶ UNYILTUBE");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(23);
        logo.setPadding(16, 12, 16, 8);
        root.addView(logo);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setText("https://www.youtube.com");
        address.setHint("Cari video atau alamat website");
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setPadding(14, 8, 14, 8);
        root.addView(address);

        Button go = new Button(this);
        go.setText("BUKA WEBSITE");
        root.addView(go);

        browser = new GeckoView(this);
        root.addView(browser, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        Button audioToggle = new Button(this);
        audioToggle.setText("PENGATURAN AUDIO");
        root.addView(audioToggle);

        ScrollView scroll = new ScrollView(this);
        audioPanel = new LinearLayout(this);
        audioPanel.setOrientation(LinearLayout.VERTICAL);
        audioPanel.setPadding(12, 8, 12, 12);
        audioPanel.setBackgroundColor(Color.rgb(24, 35, 54));
        audioPanel.setVisibility(View.GONE);
        scroll.addView(audioPanel);
        root.addView(scroll, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 230));

        setContentView(root);

        if (runtime == null) runtime = GeckoRuntime.create(this);
        session = new GeckoSession();
        session.open(runtime);
        browser.setSession(session);
        session.loadUri("https://www.youtube.com");

        go.setOnClickListener(v -> bukaWebsite());
        address.setOnEditorActionListener((v, action, event) -> {
            bukaWebsite();
            return true;
        });
        audioToggle.setOnClickListener(v -> {
            if (!panelBuilt) buildAudioPanel();
            audioPanel.setVisibility(audioPanel.getVisibility() == View.VISIBLE
                ? View.GONE : View.VISIBLE);
        });
    }

    private void bukaWebsite() {
        String text = address.getText().toString().trim();
        if (text.isEmpty()) return;
        if (text.contains(" ") || !text.contains(".")) {
            text = "https://www.google.com/search?q=" + android.net.Uri.encode(text);
        } else if (!text.startsWith("http://") && !text.startsWith("https://")) {
            text = "https://" + text;
        }
        session.loadUri(text);
    }

    private void buildAudioPanel() {
        panelBuilt = true;
        addLabel("EFEK AUDIO ANDROID");
        try {
            // Sesi 0 meminta efek pada output mix; Android/perangkat boleh menolak.
            equalizer = new Equalizer(0, 0);
            equalizer.setEnabled(true);
            bandRange = equalizer.getBandLevelRange();
            int bands = equalizer.getNumberOfBands();
            addLabel("Equalizer tersedia: " + bands + " band pada HP ini");
            addLabel("Geser tiap frekuensi untuk mengatur suara:");
            for (short i = 0; i < bands; i++) {
                final short band = i;
                int frequency = equalizer.getCenterFreq(band) / 1000;
                addSlider(frequency + " Hz", bandRange[0], bandRange[1],
                    equalizer.getBandLevel(band),
                    value -> setBand(band, value));
            }
        } catch (Exception e) {
            addLabel("Equalizer sistem tidak tersedia atau ditolak oleh HP.");
        }

        try {
            bassBoost = new BassBoost(0, 0);
            bassBoost.setEnabled(true);
            addSlider("Bass Boost", 0, 1000, 0, value -> {
                try { bassBoost.setStrength((short) value); }
                catch (Exception ignored) { }
            });
        } catch (Exception e) {
            addLabel("Bass Boost tidak didukung perangkat.");
        }

        int maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        addSlider("Volume media perangkat", 0, maxVolume, currentVolume,
            value -> audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0));

        addLabel("Gain, Sub Bass, Bass, Mid, Treble dapat diatur melalui band frekuensi di atas.");
        addLabel("32 band dan Compressor belum tersedia secara konsisten pada efek bawaan Android.");
        addLabel("Efek sesi 0 mungkin tidak memproses audio GeckoView di semua HP dan dapat memengaruhi aplikasi lain.");
    }

    private void setBand(short band, int value) {
        if (equalizer == null) return;
        try { equalizer.setBandLevel(band, (short) value); }
        catch (Exception ignored) { }
    }

    private void addLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(Color.WHITE);
        label.setTextSize(13);
        label.setPadding(4, 8, 4, 4);
        audioPanel.addView(label);
    }

    private void addSlider(String name, int min, int max, int initial, Change change) {
        TextView label = new TextView(this);
        label.setText(name + ": " + initial);
        label.setTextColor(Color.WHITE);
        audioPanel.addView(label);

        SeekBar seek = new SeekBar(this);
        seek.setMax(Math.max(1, max - min));
        seek.setProgress(Math.max(0, Math.min(max - min, initial - min)));
        audioPanel.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int value = progress + min;
                label.setText(name + ": " + value);
                if (fromUser) change.apply(value);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
    }

    @Override
    protected void onDestroy() {
        if (equalizer != null) {
            try { equalizer.setEnabled(false); equalizer.release(); } catch (Exception ignored) { }
            equalizer = null;
        }
        if (bassBoost != null) {
            try { bassBoost.setEnabled(false); bassBoost.release(); } catch (Exception ignored) { }
            bassBoost = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (session != null && session.getNavigationDelegate() != null) {
            session.goBack();
        } else {
            super.onBackPressed();
        }
    }
}