package com.ikechi.studio.novareel;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.ikechi.studio.IkLog;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static final int REQUEST_PERMISSIONS = 200;
    private static final String TAG = "MainActivity";
    private boolean permissionsReady = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Initialize IkLog with instant flush
        try {
            IkLog.init(getApplication());
            IkLog.setInstantFlush(true);
            IkLog.d(TAG, "MainActivity.onCreate() started");
        } catch (Exception e) {
            android.util.Log.e(TAG, "IkLog init failed", e);
        }

        // Global uncaught exception handler
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    IkLog.e(TAG, "UNCAUGHT EXCEPTION in thread " + t.getName(), e);
                    android.util.Log.e(TAG, "UNCAUGHT EXCEPTION", e);
                } catch (Exception ignored) {}
            }
        });

        // Inflate layout with logging
        try {
            setContentView(R.layout.activity_main);
            IkLog.d(TAG, "activity_main inflated successfully");
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: Failed to inflate activity_main.xml", e);
            return;
        }

        // Check permissions and proceed
        try {
            if (hasAllRequiredPermissions()) {
                IkLog.d(TAG, "All permissions already granted");
                initializeAndLoadApp();
            } else {
                IkLog.d(TAG, "Requesting permissions");
                requestRequiredPermissions();
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: onCreate permissions/loadApp", e);
        }
    }

    private void initializeAndLoadApp() {
        try {
            IkLog.d(TAG, "initializeAndLoadApp called");
            loadAppFragment();
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: initializeAndLoadApp", e);
        }
    }

    private List<String> getRequiredPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.RECORD_AUDIO);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_VIDEO);
            perms.add(Manifest.permission.READ_MEDIA_AUDIO);
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        }
        return perms;
    }

    private boolean hasAllRequiredPermissions() {
        try {
            for (String perm : getRequiredPermissions()) {
                if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
            return true;
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: hasAllRequiredPermissions", e);
            return false;
        }
    }

    private void requestRequiredPermissions() {
        try {
            List<String> perms = getRequiredPermissions();
            List<String> requestList = new ArrayList<>();
            boolean showRationale = false;

            for (String perm : perms) {
                if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                    requestList.add(perm);
                    if (ActivityCompat.shouldShowRequestPermissionRationale(this, perm)) {
                        showRationale = true;
                    }
                }
            }

            if (!requestList.isEmpty()) {
                IkLog.d(TAG, "Requesting " + requestList.size() + " permissions");
                if (showRationale) {
                    new AlertDialog.Builder(this)
                            .setTitle("Permissions Required")
                            .setMessage("Nova Reel needs access to your device storage and microphone to play videos, " +
                                        "record voice-overs, and export files.\n\n" +
                                        "Please grant all requested permissions on the next screen.")
                            .setPositiveButton("Grant", (dialog, which) -> {
                                ActivityCompat.requestPermissions(MainActivity.this,
                                        requestList.toArray(new String[0]), REQUEST_PERMISSIONS);
                            })
                            .setCancelable(false)
                            .show();
                } else {
                    ActivityCompat.requestPermissions(this,
                            requestList.toArray(new String[0]), REQUEST_PERMISSIONS);
                }
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: requestRequiredPermissions", e);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        try {
            IkLog.d(TAG, "onRequestPermissionsResult, requestCode=" + requestCode);
            if (requestCode == REQUEST_PERMISSIONS) {
                if (hasAllRequiredPermissions()) {
                    IkLog.d(TAG, "Permissions granted, loading app");
                    initializeAndLoadApp();
                } else {
                    IkLog.d(TAG, "Permissions denied");
                    boolean permanentlyDenied = false;
                    for (String perm : permissions) {
                        if (!ActivityCompat.shouldShowRequestPermissionRationale(this, perm) &&
                                ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                            permanentlyDenied = true;
                            break;
                        }
                    }

                    if (permanentlyDenied) {
                        new AlertDialog.Builder(this)
                                .setTitle("Permissions Denied")
                                .setMessage("You have permanently denied one or more required permissions. " +
                                            "Nova Reel cannot function without them.\n\n" +
                                            "Please open Settings and enable all requested permissions.")
                                .setPositiveButton("Open Settings", (dialog, which) -> {
                                    Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                    intent.setData(Uri.parse("package:" + getPackageName()));
                                    startActivity(intent);
                                })
                                .setNegativeButton("Exit", (dialog, which) -> finish())
                                .setCancelable(false)
                                .show();
                    } else {
                        requestRequiredPermissions();
                    }
                }
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: onRequestPermissionsResult", e);
        }
    }

    private void loadAppFragment() {
        try {
            IkLog.d(TAG, "loadAppFragment: creating PlayerFragment");
            permissionsReady = true;
            if (getSupportFragmentManager().findFragmentById(R.id.container) == null) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.container, new PlayerFragment())
                        .commit();
                IkLog.d(TAG, "PlayerFragment committed successfully");
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: loadAppFragment", e);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            if (!permissionsReady && hasAllRequiredPermissions()) {
                initializeAndLoadApp();
            }
        } catch (Exception e) {
            IkLog.e(TAG, "CRASH: onResume", e);
        }
    }
}