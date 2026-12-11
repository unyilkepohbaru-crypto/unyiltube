
package com.unyiltube;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.Gravity;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.Button;
import android.widget.TextView;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoView;

public class MainActivity extends Activity {

    private GeckoView browser;
    private GeckoSession session;
    private static GeckoRuntime runtime;
    private EditText address;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 23, 42));

        TextView logo = new TextView(this);
        logo.setText("▶ UNYILTUBE");
        logo.setTextColor(Color.WHITE);
        logo.setTextSize(23);
        logo.setPadding(16, 16, 16, 16);

        root.addView(logo);

        address = new EditText(this);
        address.setSingleLine(true);
        address.setText("https://www.youtube.com");
        address.setHint("Cari video atau alamat website");
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.LTGRAY);
        address.setPadding(14, 10, 14, 10);
        root.addView(address);

        Button go = new Button(this);
        go.setText("BUKA WEBSITE");
        root.addView(go);

        browser = new GeckoView(this);
        root.addView(browser, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0, 1
        ));

        setContentView(root);

        if (runtime == null) {
            runtime = GeckoRuntime.create(this);
        }

        session = new GeckoSession();
        session.open(runtime);
        browser.setSession(session);

        session.loadUri("https://www.youtube.com");

        go.setOnClickListener(v -> bukaWebsite());
        address.setOnEditorActionListener((v, action, event) -> {
            bukaWebsite();
            return true;
        });
    }

    private void bukaWebsite() {
        String text = address.getText().toString().trim();

        if (text.isEmpty()) return;

        if (text.contains(" ") || !text.contains(".")) {
            text = "https://www.google.com/search?q=" +
                android.net.Uri.encode(text);
        } else if (!text.startsWith("http://") &&
                   !text.startsWith("https://")) {
            text = "https://" + text;
        }

        session.loadUri(text);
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
