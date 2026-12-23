package app.clipalarm;

import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.webkit.WebView;

/**
 * The YouTube account signed in to within the app (Settings → YouTube account): the cookies that
 * YouTube's site leaves in WebView's store, which the alarm's player sends along, so Premium
 * removes the ads there. Nothing of them leaves the phone but to YouTube.
 */
final class YouTubeAccount {
    /** Google's sign-in page, which goes on to YouTube. */
    static final String SIGN_IN_URL =
            "https://accounts.google.com/ServiceLogin?service=youtube&continue=" + Uri.encode(YouTubeSearch.HOME);

    private YouTubeAccount() {}

    /** Lets the pages in {@code web} use the account. The player's is YouTube within a page of the app: a third party. */
    static void useIn(WebView web) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
    }

    /** Whether an account is signed in. Only the cookies' names are looked at. */
    static boolean signedIn() {
        String cookies = CookieManager.getInstance().getCookie("https://www.youtube.com");
        if (cookies == null) return false;
        for (String cookie : cookies.split(";")) {
            String name = cookie.trim().split("=", 2)[0];
            if (name.equals("LOGIN_INFO") || name.equals("SAPISID") || name.equals("__Secure-3PAPISID")) return true;
        }
        return false;
    }

    /** Signs out, then runs {@code then}. */
    static void signOut(Runnable then) {
        WebStorage.getInstance().deleteAllData();
        CookieManager.getInstance().removeAllCookies(done -> {
            keep();
            then.run();
        });
    }

    /** Stores the account as it is by now. WebView itself does so only from time to time. */
    static void keep() {
        CookieManager.getInstance().flush();
    }
}
