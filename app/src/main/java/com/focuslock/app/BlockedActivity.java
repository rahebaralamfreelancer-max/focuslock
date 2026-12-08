package com.focuslock.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;

/** Full-screen "Instagram is locked" message, shown when Instagram is opened during lock hours. */
public class BlockedActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_blocked);
        findViewById(R.id.btnClose).setOnClickListener(v -> goHome());
    }

    @Override
    protected void onResume() {
        super.onResume();
        TextView until = findViewById(R.id.blockedUntil);
        until.setText(getString(R.string.blocked_until, Prefs.format(this, Prefs.endMin(this))));
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
        finish();
    }
}
