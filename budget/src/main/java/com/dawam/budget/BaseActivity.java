package com.dawam.budget;

import android.app.Activity;

/** أساس كل الشاشات: يطلب قفل التطبيق عند الحاجة */
public class BaseActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        Lock.onResume(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Lock.onPause();
    }
}
