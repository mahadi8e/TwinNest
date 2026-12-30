package com.twinnest.permissionprobe;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small own-code probe. No networking, SDKs or sensor/media reads. */
public final class ProbeActivity extends Activity {
    private TextView output;
    private String last = "No request yet";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        output = new TextView(this);
        output.setTextSize(18);
        root.addView(output);
        add(root, "Request camera", Manifest.permission.CAMERA, 1);
        if (Build.VERSION.SDK_INT >= 33) {
            add(root, "Request photos", Manifest.permission.READ_MEDIA_IMAGES, 2);
            add(root, "Request notifications", Manifest.permission.POST_NOTIFICATIONS, 3);
        }
        setContentView(root);
        refresh();
    }

    private void add(LinearLayout layout, String label, String permission, int code) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(v -> {
            last = "Request " + code + " started";
            refresh();
            android.util.Log.i("TN_PROBE", last);
            try {
                requestPermissions(new String[]{permission}, code);
            } catch (RuntimeException failure) {
                last = "Request threw " + failure.getClass().getSimpleName();
                android.util.Log.e("TN_PROBE", last, failure);
                refresh();
            }
        });
        layout.addView(button);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        last = "Callback " + code + ": " +
                (results.length == 0 ? "cancelled" : results[0] == PackageManager.PERMISSION_GRANTED ? "granted" : "denied");
        android.util.Log.i("TN_PROBE", last);
        refresh();
    }

    private String status(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED ? "granted" : "denied";
    }

    private void refresh() {
        if (output == null) return;
        String result = "TwinNest Permission Probe\n\nCamera: " + status(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33) result += "\nPhotos: " + status(Manifest.permission.READ_MEDIA_IMAGES)
                + "\nNotifications: " + status(Manifest.permission.POST_NOTIFICATIONS);
        output.setText(result + "\n\n" + last);
    }
}
