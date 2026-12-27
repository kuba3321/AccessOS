package pl.accessos;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ResultReceiver;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import android.widget.EditText;
import android.widget.SearchView;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Standalone test APK process. Platform classes only, no dependency on the target app. */
public final class Manual175Activity extends Activity {
    public static final String PKG="pl.accessos.qa.test";
    public static final String HINT176="Szukaj";
    public static final String QUERY176="Atlas testowy";
    private static final String CALLER="pl.accessos.qa";
    private static final String PAGE="https://appassets.androidplatform.net/assets/manual175.html";
    private static final String SHA="E2DB87B198F83801173DF7633E8BFE59F059E51586CCE8B8098ED2BF148E67BF";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean served=new AtomicBoolean(), failed=new AtomicBoolean();
    private final AtomicInteger blocked=new AtomicInteger();
    private byte[] bytes;
    private WebView web;
    private SearchView search;
    private int changes;
    private boolean sampledEmpty;
    private ResultReceiver receiver;

    public static boolean valid(byte[] raw) {
        if(raw==null || raw.length!=3601)return false;
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(raw);
            for(int i=0;i<digest.length;i++)
                if((digest[i]&255)!=Integer.parseInt(SHA.substring(2*i,2*i+2),16))return false;
            return true;
        } catch(Exception ignored) { return false; }
    }

    private boolean isolated() {
        return Build.VERSION.SDK_INT==36 && "ranchu".equals(Build.HARDWARE) &&
            PKG.equals(getPackageName()) && CALLER.equals(getCallingPackage()) &&
            getPackageManager().checkSignatures(PKG,CALLER)==PackageManager.SIGNATURE_MATCH &&
            checkSelfPermission(android.Manifest.permission.INTERNET)==PackageManager.PERMISSION_DENIED &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED &&
            Settings.Global.getInt(getContentResolver(),Settings.Global.AIRPLANE_MODE_ON,0)==1;
    }

    // Bundle's default framework class loader cannot load anonymous test classes.
    static ResultReceiver platformReceiver(ResultReceiver local) {
        android.os.Parcel p=android.os.Parcel.obtain();
        try {
            local.writeToParcel(p,0);
            p.setDataPosition(0);
            return ResultReceiver.CREATOR.createFromParcel(p);
        } finally { p.recycle(); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(state!=null || !isolated()) { finish(); return; }
        bytes=getIntent().getByteArrayExtra("manual");
        receiver=getIntent().getParcelableExtra("result",ResultReceiver.class);
        if(receiver==null) { finish(); return; }
        main.postDelayed(this::finish,30000);
        if(getIntent().getBooleanExtra("search176",false)) {
            if(getIntent().hasExtra("manual")) { finish(); return; }
            showSearch();
            return;
        }
        if(!valid(bytes)) { finish(); return; }
        WebView.setWebContentsDebuggingEnabled(false);
        web=new WebView(this);
        web.setSaveEnabled(false);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBlockNetworkLoads(true);
        settings.setLoadsImagesAutomatically(false);
        settings.setDomStorageEnabled(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setTextZoom(180);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage message) { return true; }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r) {
                if(r.isForMainFrame() && !r.isRedirect() && "GET".equals(r.getMethod()) &&
                    PAGE.equals(r.getUrl().toString()) && served.compareAndSet(false,true))
                    return new WebResourceResponse("text/html","UTF-8",200,"OK",
                        java.util.Map.of("Cache-Control","no-store","Content-Security-Policy",
                            "default-src 'none'; base-uri 'none'; form-action 'none'; frame-src 'none'"),
                        new ByteArrayInputStream(bytes));
                if(r.isForMainFrame())failed.set(true);
                blocked.incrementAndGet();
                return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",
                    Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) {
                failed.set(true);
                return true;
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e) {
                if(r.isForMainFrame())failed.set(true);
            }
            @Override public void onPageFinished(WebView v,String url) {
                if(v!=web || !PAGE.equals(url) || failed.get())return;
                v.requestFocus();
                v.postVisualStateCallback(0,new WebView.VisualStateCallback() {
                    @Override public void onComplete(long id) {
                        if(web==null || isFinishing())return;
                        Bundle data=new Bundle();
                        data.putParcelable("sample",platformReceiver(new ResultReceiver(main) {
                            @Override protected void onReceiveResult(int code,Bundle unused) {
                                if(code==1 || code==2)sample(code);
                            }
                        }));
                        receiver.send(0,data);
                    }
                });
            }
        });
        setContentView(web,new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            Math.round(300*getResources().getDisplayMetrics().density),android.view.Gravity.CENTER));
        web.loadUrl(PAGE);
    }

    // Alternate fixture only. No WebView, searchable provider, suggestion adapter
    // or query sent by the launcher. Android owns the native editor and its ID.
    private void showSearch() {
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        search=new SearchView(this);
        search.setIconifiedByDefault(false);
        search.setQueryHint(HINT176);
        search.setSubmitButtonEnabled(false);
        search.setSaveEnabled(false);
        search.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        search.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        int id=getResources().getIdentifier("search_src_text","id","android");
        EditText editor=search.findViewById(id);
        if(id==0 || editor==null || search.getQuery().length()!=0) { finish(); return; }
        editor.setShowSoftInputOnFocus(false);
        editor.setSaveEnabled(false);
        // Single-row, non-scrollable lists do not always expose collection metadata.
        final android.widget.ListView rows=new android.widget.ListView(this) {
            @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(info);
                info.setCollectionInfo(null);
            }
        };
        rows.setSaveEnabled(false);
        rows.setVisibility(View.GONE);
        rows.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override public boolean onQueryTextSubmit(String ignored) {
                failed.set(true);
                return true;
            }
            @Override public boolean onQueryTextChange(String value) {
                if(++changes!=1 || !sampledEmpty || !QUERY176.equals(value))failed.set(true);
                else {
                    rows.setAdapter(new android.widget.ArrayAdapter<>(Manual175Activity.this,
                        android.R.layout.simple_list_item_1,new String[]{"Góry i doliny"}));
                    rows.setVisibility(View.VISIBLE);
                }
                return true;
            }
        });
        // Keep initial input focus outside the SearchView so its own focus
        // handler cannot open an IME before the accessibility operation.
        android.widget.FrameLayout page=new android.widget.FrameLayout(this);
        page.setFocusableInTouchMode(true);
        page.addView(search,new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,android.view.Gravity.CENTER));
        android.widget.FrameLayout.LayoutParams below=new android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT,android.view.Gravity.BOTTOM);
        below.bottomMargin=Math.round(150*getResources().getDisplayMetrics().density);
        page.addView(rows,below);
        setContentView(page);
        page.requestFocus();
        search.post(() -> {
            if(isFinishing() || isDestroyed())return;
            Bundle ready=new Bundle();
            ready.putParcelable("sample",platformReceiver(new ResultReceiver(main) {
                @Override protected void onReceiveResult(int code,Bundle unused) {
                    if(search==null || isFinishing() || isDestroyed() || !isolated() ||
                        !search.hasWindowFocus() || !search.isShown() || failed.get()) {
                        receiver.send(-1,Bundle.EMPTY);
                        return;
                    }
                    Bundle proof=new Bundle();
                    if(code==1 && !sampledEmpty && changes==0 && search.getQuery().length()==0) {
                        sampledEmpty=true;
                        proof.putBoolean("empty",true);
                    } else if(code==2 && sampledEmpty) {
                        proof.putInt("changes",changes);
                        proof.putBoolean("received",changes==1 && QUERY176.contentEquals(search.getQuery()));
                    } else {
                        receiver.send(-1,Bundle.EMPTY);
                        return;
                    }
                    receiver.send(code,proof);
                }
            }));
            receiver.send(0,ready);
        });
    }

    // Independent Android viewport measurement. No DOM access or command for changing scrollY.
    private void sample(int code) {
        if(web==null || !isolated() || !served.get() || failed.get() || isFinishing() ||
            !web.hasWindowFocus() || !web.isShown() || !PAGE.equals(web.getUrl()) ||
            web.getSettings().getJavaScriptEnabled() || !web.getSettings().getBlockNetworkLoads()) {
            receiver.send(-1,Bundle.EMPTY);
            return;
        }
        Bundle data=new Bundle();
        data.putInt("y",web.getScrollY());
        data.putInt("height",web.getHeight());
        data.putBoolean("down",web.canScrollVertically(1));
        data.putInt("blocked",blocked.get());
        receiver.send(code,data);
    }

    @Override protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        if(search!=null) {
            search.setOnQueryTextListener(null);
            search=null;
        }
        if(web!=null) {
            web.stopLoading();
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();
            web=null;
        }
        if(bytes!=null)Arrays.fill(bytes,(byte)0);
        super.onDestroy();
    }
}
