package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

/**
 * YouTube's mobile site inside the app. Two uses: pick a video (the *Use this video* button
 * takes the one on screen), and sign in, which stores YouTube's cookies where the alarm player
 * reads them, so Premium removes the ads there.
 */
public class BrowseActivity extends Activity {
    static final String EXTRA_SIGN_IN = "app.clipalarm.extra.SIGN_IN";
    static final String RESULT_VIDEO_ID = "app.clipalarm.extra.RESULT_VIDEO_ID";
    static final String RESULT_START = "app.clipalarm.extra.RESULT_START";

    static final String YOUTUBE = "https://m.youtube.com/";
    static final String SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&continue=" + Uri.encode(YOUTUBE);

    private WebView web;
    private Button use;
    private TextView hint;
    private ProgressBar progress;
    private boolean signIn;
    private VideoLink current;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        signIn = getIntent().getBooleanExtra(EXTRA_SIGN_IN, false);
        Ui.header(this, signIn ? R.string.title_sign_in : R.string.title_browse, () -> {
            CookieManager.getInstance().flush();
            finish();
        });

        web = findViewById(R.id.browse_web);
        use = findViewById(R.id.browse_use);
        hint = findViewById(R.id.browse_hint);
        progress = findViewById(R.id.browse_progress);
        Button done = findViewById(R.id.browse_done);

        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // Videos here play only when tapped.
        settings.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                // Web pages load here; "open in the app" links (intent:, vnd.youtube:) are dropped.
                return !"https".equals(scheme) && !"http".equals(scheme);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                progress.setVisibility(View.GONE);
                onAddress(url);
                if (signIn) CookieManager.getInstance().flush();
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                // YouTube changes pages without loading them; this sees every change.
                onAddress(url);
            }
        });

        use.setVisibility(signIn ? View.GONE : View.VISIBLE);
        use.setEnabled(false);
        use.setOnClickListener(v -> {
            if (current == null) return;
            setResult(RESULT_OK, new Intent()
                    .putExtra(RESULT_VIDEO_ID, current.id)
                    .putExtra(RESULT_START, current.startSeconds));
            finish();
        });
        done.setVisibility(signIn ? View.VISIBLE : View.GONE);
        done.setOnClickListener(v -> {
            CookieManager.getInstance().flush();
            finish();
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(signIn ? SIGN_IN_URL : YOUTUBE);
        }
    }

    private void onAddress(String url) {
        current = VideoLink.parse(url);
        use.setEnabled(current != null);
        String host = url == null ? "" : String.valueOf(Uri.parse(url).getHost());
        if (host.equals("accounts.google.com")) {
            hint.setText(R.string.sign_in_hint);
            hint.setVisibility(View.VISIBLE);
        } else if (!signIn && current == null) {
            hint.setText(R.string.browse_hint);
            hint.setVisibility(View.VISIBLE);
        } else {
            hint.setVisibility(View.GONE);
        }
    }

    private void back() {
        if (web.canGoBack()) {
            web.goBack();
        } else {
            CookieManager.getInstance().flush();
            finish();
        }
    }

    // Android 12 and older only: Android 13+ uses the callback registered in onCreate.
    @SuppressLint("GestureBackNavigation")
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && keyCode == KeyEvent.KEYCODE_BACK) {
            back();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
