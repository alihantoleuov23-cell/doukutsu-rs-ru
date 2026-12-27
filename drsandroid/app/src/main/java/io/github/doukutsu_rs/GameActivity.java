package io.github.doukutsu_rs;

import static android.os.Build.VERSION.SDK_INT;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.DisplayCutout;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.File;
import java.util.Arrays;

public class GameActivity extends org.libsdl.app.SDLActivity {
    private int[] displayInsets = new int[]{0, 0, 0, 0};
    private TouchControlsView touchOverlay;

    @Override
    protected String[] getLibraries() {
        return new String[] {
            "SDL2",
            "drsandroid"
        };
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        touchOverlay = new TouchControlsView(this);
        addContentView(
            touchOverlay,
            new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        );
    }

    @Override
    protected void onPause() {
        if (touchOverlay != null) {
            touchOverlay.releaseAll();
        }
        super.onPause();
    }

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        this.updateCutouts();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        this.updateCutouts();
    }

    private void updateCutouts() {
        Arrays.fill(this.displayInsets, 0);
        WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
        if (insets != null) {
            this.displayInsets[0] = Math.max(this.displayInsets[0], insets.getStableInsetLeft());
            this.displayInsets[1] = Math.max(this.displayInsets[1], insets.getStableInsetTop());
            this.displayInsets[2] = Math.max(this.displayInsets[2], insets.getStableInsetRight());
            this.displayInsets[3] = Math.max(this.displayInsets[3], insets.getStableInsetBottom());

            if (SDK_INT >= Build.VERSION_CODES.P) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    this.displayInsets[0] = Math.max(this.displayInsets[0], cutout.getSafeInsetLeft());
                    this.displayInsets[1] = Math.max(this.displayInsets[1], cutout.getSafeInsetTop());
                    this.displayInsets[2] = Math.max(this.displayInsets[2], cutout.getSafeInsetRight());
                    this.displayInsets[3] = Math.max(this.displayInsets[3], cutout.getSafeInsetBottom());
                }
            }
        }
    }

    public void openDir(String path) {
        var uri = DocumentsContract.buildDocumentUri(BuildConfig.DOCUMENTS_AUTHORITY, path);
        var file = new File(path);

        if (!file.isDirectory()) {
            Toast.makeText(getApplicationContext(), R.string.dir_not_found, Toast.LENGTH_LONG).show();
            return;
        }

        var intent = new Intent(Intent.ACTION_VIEW);
        intent.addCategory(Intent.CATEGORY_DEFAULT);
        intent.setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR);
        intent.setFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

        try {
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(getApplicationContext(), R.string.no_app_found_to_open_dir, Toast.LENGTH_LONG).show();
        }
    }
}
