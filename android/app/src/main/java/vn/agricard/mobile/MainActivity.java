package vn.agricard.mobile;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;

/**
 * Android client shell for the shared responsive employee application. No card secrets in native
 * storage.
 */
public class MainActivity extends Activity {
  private WebView web;
  private ValueCallback<Uri[]> picker;
  private String server;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    getWindow().setStatusBarColor(Color.rgb(20, 83, 45));
    getWindow().setNavigationBarColor(Color.WHITE);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(Color.WHITE);
    Button settings = new Button(this);
    settings.setText("AgriCard  •  Cấu hình máy chủ");
    settings.setTextColor(Color.rgb(20, 83, 45));
    settings.setTextSize(11);
    settings.setAllCaps(false);
    root.addView(settings, new LinearLayout.LayoutParams(-1, 44));
    settings.setOnClickListener(v -> configure());
    web = new WebView(this);
    web.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setDomStorageEnabled(true);
    web.getSettings().setAllowFileAccess(false);
    web.getSettings().setAllowContentAccess(true);
    web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    web.setWebViewClient(
        new WebViewClient() {
          public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest req) {
            String host = req.getUrl().getHost();
            return host == null || !host.equals(Uri.parse(server).getHost());
          }
        });
    web.setWebChromeClient(
        new WebChromeClient() {
          public boolean onShowFileChooser(
              WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (picker != null) picker.onReceiveValue(null);
            picker = cb;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i, 71);
            return true;
          }
        });
    root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
    server = getPreferences(0).getString("server", "http://10.0.2.2:8180");
    loadServer();
  }

  private void loadServer() {
    if (Build.VERSION.SDK_INT >= 37
        && checkSelfPermission("android.permission.ACCESS_LOCAL_NETWORK")
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      requestPermissions(new String[] {"android.permission.ACCESS_LOCAL_NETWORK"}, 72);
      return;
    }
    web.loadUrl(server + "/employee");
  }

  public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(request, permissions, results);
    if (request == 72) {
      if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
        loadServer();
      else
        new AlertDialog.Builder(this)
            .setTitle("Cần quyền mạng nội bộ")
            .setMessage(
                "AgriCard cần kết nối tới máy chủ trên máy tính của bạn. Bấm Cấu hình máy chủ để"
                    + " thử lại sau khi cho phép.")
            .setPositiveButton("Đã hiểu", null)
            .show();
    }
  }

  private void configure() {
    EditText input = new EditText(this);
    input.setSingleLine(true);
    input.setText(server);
    input.setHint("http://IP-may-chu:8180");
    new AlertDialog.Builder(this)
        .setTitle("Máy chủ AgriCard")
        .setMessage(
            "Emulator: http://10.0.2.2:8180\n"
                + "USB adb reverse: http://127.0.0.1:8180\n"
                + "Máy khác: địa chỉ LAN của máy chạy BE.")
        .setView(input)
        .setNegativeButton("Hủy", null)
        .setPositiveButton(
            "Kết nối",
            (d, w) -> {
              String s = input.getText().toString().trim().replaceAll("/+$", "");
              Uri u = Uri.parse(s);
              if ((!"http".equals(u.getScheme()) && !"https".equals(u.getScheme()))
                  || u.getHost() == null) {
                Toast.makeText(this, "Địa chỉ không hợp lệ", 1).show();
                return;
              }
              server = s;
              getPreferences(0).edit().putString("server", s).apply();
              loadServer();
            })
        .show();
  }

  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == 71 && picker != null) {
      picker.onReceiveValue(
          result == RESULT_OK && data != null ? new Uri[] {data.getData()} : null);
      picker = null;
    }
  }

  public void onBackPressed() {
    if (web.canGoBack()) web.goBack();
    else super.onBackPressed();
  }
}
