package io.github.doukutsu_rs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import androidx.appcompat.app.AppCompatActivity;
import java.io.File;

public class MainActivity extends AppCompatActivity {
    private boolean waitingForStoragePerm = false;

    public static File getBaseDir(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (Environment.isExternalStorageManager()) {
                return new File(Environment.getExternalStorageDirectory(), "doukutsu-rs");
            }
        } else {
            return new File(Environment.getExternalStorageDirectory(), "doukutsu-rs");
        }
        return ctx.getFilesDir();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        ActivityUtils.hideSystemBars(this);
        proceed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (waitingForStoragePerm) {
            waitingForStoragePerm = false;
            proceed();
        }
    }

    private void proceed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            messageBox(
                "Доступ к файлам",
                "Разрешите доступ ко всем файлам, чтобы игра хранила все данные, сохранения и русификатор в открытой папке doukutsu-rs в памяти телефона.",
                "Разрешить",
                "Позже",
                () -> {
                    waitingForStoragePerm = true;
                    try {
                        Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    } catch (Exception e) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                    }
                },
                () -> checkDataAndLaunch(getFilesDir())
            );
            return;
        }

        File baseDir = getBaseDir(this);
        new File(baseDir, "data").mkdirs();
        new File(baseDir, "saves").mkdirs();
        checkDataAndLaunch(baseDir);
    }

    private void checkDataAndLaunch(File baseDir) {
        var f = new File(baseDir, "data");
        var list = f.list();
        if (!f.exists() || list == null || list.length == 0) {
            messageBox(
                getString(R.string.missing_data_title),
                "Поместите файлы игры в папку doukutsu-rs/data/base/ в памяти телефона.\nСкачать бесплатную Cave Story автоматически?",
                getString(android.R.string.yes),
                getString(android.R.string.no),
                () -> {
                    Intent intent = new Intent(this, DownloadActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                    startActivity(intent);
                    this.finish();
                },
                this::launchGame
            );
        } else {
            launchGame();
        }
    }

    private void launchGame() {
        var intent = new Intent(this, GameActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        this.finish();
    }

    private void messageBox(String title, String message, String yesText, String noText, Runnable yesCallback, Runnable noCallback) {
        this.runOnUiThread(() -> {
            var alert = new AlertDialog.Builder(this);
            alert.setTitle(title);
            alert.setMessage(message);
            alert.setPositiveButton(yesText, (dialog, whichButton) -> yesCallback.run());
            alert.setNegativeButton(noText, (dialog, whichButton) -> noCallback.run());
            alert.setCancelable(false);
            alert.show();
        });
    }
}
