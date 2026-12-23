package app.clipalarm;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

/**
 * YouTube's mobile site inside the app. Two uses: pick a video (the *Use this clip* button
 * takes the one on screen), and sign in, which stores YouTube's cookies where the alarm player
 * reads them, so Premium removes the ads there. Above the page, for picking: a search box that
 * also takes a pasted link, and quick searches (Piano, Nature, Lo-Fi) as chips.
 */
public class BrowseActivity extends Activity {
    static final String EXTRA_SIGN_IN = "app.clipalarm.extra.SIGN_IN";
    static final String RESULT_VIDEO_ID = "app.clipalarm.extra.RESULT_VIDEO_ID";
    static final String RESULT_START = "app.clipalarm.extra.RESULT_START";
    private static final String STATE_ADDRESS = "address";

    static final String YOUTUBE = YouTubeSearch.HOME;
    /** What the quick-search chips look for on YouTube. */
    private static final String PIANO = "gentle piano wake up music";
    private static final String NATURE = "morning birds nature sounds";
    private static final String LOFI = "lofi morning music";
    static final String SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&continue=" + Uri.encode(YOUTUBE);

    private WebView web;
    private Button use;
    private Drawable useIcon;
    private EditText search;
    private RadioGroup chips;
    private TextView hint;
    private ProgressBar progress;
    private boolean signIn;
    private VideoLink current;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browse);
        Ui.bottomBar(this, findViewById(R.id.bottom_bar));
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
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                recreate(); // at the same address, with a new WebView
                return true; // handled: else Android ends the app, and an alarm that rings with it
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
        useIcon = Ui.icon(use, R.drawable.ic_done, 0);
        setUsable(false);
        use.setOnClickListener(v -> {
            if (current == null) return;
            setResult(RESULT_OK, new Intent()
                    .putExtra(RESULT_VIDEO_ID, current.id)
                    .putExtra(RESULT_START, current.startSeconds));
            finish();
        });
        findViewById(R.id.browse_tools).setVisibility(signIn ? View.GONE : View.VISIBLE);
        search = findViewById(R.id.browse_search);
        search.setOnEditorActionListener((v, action, event) -> {
            // The keyboard's search key, or Enter on a hardware keyboard (down, then up).
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER;
            if (action != EditorInfo.IME_ACTION_SEARCH && !enter) return false;
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            String address = YouTubeSearch.address(v.getText().toString());
            if (address != null) {
                chips.clearCheck();
                open(address);
            }
            return true;
        });
        chips = findViewById(R.id.browse_chips);
        quickSearch(R.id.chip_all, null);
        quickSearch(R.id.chip_piano, PIANO);
        quickSearch(R.id.chip_nature, NATURE);
        quickSearch(R.id.chip_lofi, LOFI);
        done.setVisibility(signIn ? View.VISIBLE : View.GONE);
        done.setOnClickListener(v -> {
            CookieManager.getInstance().flush();
            finish();
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }

        String address = savedInstanceState == null ? null : savedInstanceState.getString(STATE_ADDRESS);
        web.loadUrl(address != null ? address : signIn ? SIGN_IN_URL : YOUTUBE);
    }

    private void onAddress(String url) {
        current = VideoLink.parse(url);
        setUsable(current != null);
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

    /** *Use this clip* works only while a video is open; its check mark dims with its text. */
    private void setUsable(boolean usable) {
        use.setEnabled(usable);
        if (useIcon != null) {
            useIcon.setTint(use.getCurrentTextColor());
            use.invalidate();
        }
    }

    /** A chip: YouTube's results for {@code words}, or its home page for null. */
    private void quickSearch(int chip, String words) {
        findViewById(chip).setOnClickListener(v -> {
            search.setText("");
            open(words == null ? YOUTUBE : YouTubeSearch.address(words));
        });
    }

    private void open(String address) {
        search.clearFocus();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(search.getWindowToken(), 0);
        progress.setVisibility(View.VISIBLE);
        web.loadUrl(address);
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
        // Not WebView's whole history: some 45 videos of it are more than Android lets a screen
        // keep, and it ends an app that tries.
        out.putString(STATE_ADDRESS, web.getUrl());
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
