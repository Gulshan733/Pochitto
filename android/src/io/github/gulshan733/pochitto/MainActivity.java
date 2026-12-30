package io.github.gulshan733.pochitto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A full-screen window onto the deck served by the computer. */
public class MainActivity extends Activity {
    private static final int OLDEST_ENGINE = 95;
    private final Handler handler = new Handler();
    private SharedPreferences prefs;
    private WebView web;
    private TextView status;
    private int mode;
    private String manual = "";
    private String current = "";
    private int attempt;
    private boolean visible;

    private final Runnable search = new Runnable() {
        @Override public void run() { search(); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("deck", MODE_PRIVATE);
        mode = prefs.getInt("mode", Finder.AUTO);
        manual = prefs.getString("manual", "");
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        if (web == null) showSetup(true);
    }

    @Override protected void onStop() {
        visible = false;
        handler.removeCallbacks(search);
        super.onStop();
    }

    /** The connection screen. With searching on, it connects by itself as soon as the computer answers. */
    private void showSetup(boolean searching) {
        handler.removeCallbacks(search);
        attempt++;
        if (web != null) { web.destroy(); web = null; }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        int pad = dp(24);
        box.setPadding(pad, pad, pad, pad);

        box.addView(label("Pochitto", 24, "#F4F6FA"));
        status = label("", 14, "#868C98");
        box.addView(status);

        final String[] names = {"Automatic", "USB cable", "Wi-Fi"};
        LinearLayout modes = new LinearLayout(this);
        modes.setGravity(Gravity.CENTER);
        for (int i = 0; i < names.length; i++) {
            final int choice = i;
            modes.addView(button(names[i], i == mode, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mode = choice;
                    prefs.edit().putInt("mode", mode).apply();
                    showSetup(true);
                }
            }));
        }
        box.addView(modes);

        if (mode != Finder.CABLE) {
            final EditText input = new EditText(this);
            input.setHint("Address, only if it is not found");
            input.setText(manual);
            input.setSingleLine(true);
            input.setTextColor(Color.parseColor("#F4F6FA"));
            input.setHintTextColor(Color.parseColor("#5D6370"));
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            input.setGravity(Gravity.CENTER);
            box.addView(input, new LinearLayout.LayoutParams(dp(280), LinearLayout.LayoutParams.WRAP_CONTENT));
            box.addView(button("Connect to this address", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String value = input.getText().toString().trim().replaceFirst("^https?://", "").replaceFirst("/.*$", "");
                    if (value.length() > 0 && value.indexOf(':') < 0) value += ":" + Finder.PORT;
                    manual = value;
                    prefs.edit().putString("manual", value).apply();
                    showSetup(true);
                }
            }));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.parseColor("#0A0B0D"));
        scroll.addView(box);
        setContentView(scroll);

        if (searching) search();
    }

    private void search() {
        if (!visible || status == null) return;
        status.setText(mode == Finder.CABLE ? "Looking for your PC on the cable..."
                : mode == Finder.WIFI ? "Looking for your PC on Wi-Fi..." : "Looking for your PC on cable and Wi-Fi...");
        final int mine = ++attempt;
        final int wanted = mode;
        final String saved = manual.length() > 0 ? manual : prefs.getString("last", "");
        new Thread() {
            @Override public void run() {
                final String found = Finder.find(wanted, saved);
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (mine != attempt || !visible) return;
                        if (found != null) open(found);
                        else handler.postDelayed(search, 2000);
                    }
                });
            }
        }.start();
    }

    private void open(final String address) {
        handler.removeCallbacks(search);
        attempt++;
        current = address;
        if (!address.equals(Finder.USB)) prefs.edit().putString("last", address).apply();

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0A0B0D"));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setTextZoom(100);

        Matcher engine = Pattern.compile("Chrome/(\\d+)").matcher(settings.getUserAgentString());
        if (engine.find() && Integer.parseInt(engine.group(1)) < OLDEST_ENGINE) { showOldEngine(); return; }

        // Only the chosen computer's pages can load, so only they can reach this bridge.
        web.addJavascriptInterface(new Bridge(), "DeckNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return !address.equalsIgnoreCase(Uri.parse(url).getEncodedAuthority());
            }
            @SuppressWarnings("deprecation")
            @Override public void onReceivedError(WebView view, int code, String description, String url) {
                if (view == web) handler.post(new Runnable() {
                    @Override public void run() { showSetup(true); }
                });
            }
        });
        setContentView(web);
        hideBars();
        web.loadUrl("http://" + address + "/");
    }

    private final class Bridge {
        @JavascriptInterface public String getToken(String server) { return prefs.getString("token-" + server, ""); }

        @JavascriptInterface public void setToken(String server, String token) {
            prefs.edit().putString("token-" + server, token).apply();
        }

        /** The page lost the computer: if another route works, move to it. */
        @JavascriptInterface public void lost() {
            handler.post(new Runnable() {
                @Override public void run() {
                    if (web == null) return;
                    final String was = current;
                    final int wanted = mode;
                    final String saved = manual.length() > 0 ? manual : prefs.getString("last", "");
                    new Thread() {
                        @Override public void run() {
                            final String found = Finder.find(wanted, saved);
                            handler.post(new Runnable() {
                                @Override public void run() {
                                    if (found != null && web != null && current.equals(was) && !found.equals(was)) {
                                        web.destroy();
                                        web = null;
                                        open(found);
                                    }
                                }
                            });
                        }
                    }.start();
                }
            });
        }

        @SuppressWarnings("deprecation")
        @JavascriptInterface public void tick() {
            android.os.Vibrator v = (android.os.Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) v.vibrate(30);
        }

        @JavascriptInterface public void settings() {
            handler.post(new Runnable() {
                @Override public void run() { showSetup(false); status.setText("Choose how to connect"); }
            });
        }
    }

    private void showOldEngine() {
        web.destroy();
        web = null;
        new AlertDialog.Builder(this)
                .setTitle("Update Android System WebView")
                .setMessage("This phone's web engine is too old. Update \"Android System WebView\", then open Pochitto again.")
                .setCancelable(false)
                .setPositiveButton("Open store", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.webview")));
                        } catch (RuntimeException ignored) { }
                        finish();
                    }
                })
                .show();
    }

    @Override public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        showSetup(false);
        status.setText("Choose how to connect");
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && web != null) hideBars();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(search);
        if (web != null) web.destroy();
        super.onDestroy();
    }

    private Button button(String text, boolean selected, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.parseColor(selected ? "#05080B" : "#F4F6FA"));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.parseColor(selected ? "#9FD8FF" : "#1C1E24"));
        shape.setCornerRadius(dp(12));
        b.setBackground(shape);
        b.setPadding(dp(18), 0, dp(18), 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(46));
        params.setMargins(dp(4), dp(6), dp(4), dp(6));
        b.setLayoutParams(params);
        b.setOnClickListener(action);
        return b;
    }

    private TextView label(String text, int size, String color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(Color.parseColor(color));
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(4), 0, dp(10));
        return v;
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density); }
}
