package com.dawam.budget;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.hardware.biometrics.BiometricManager;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/** قفل التطبيق برمز (والبصمة اختيارياً): يُطلب عند الفتح وبعد دقيقة في الخلفية */
final class Lock {
    static final long TIMEOUT_MS = 60_000;
    private static boolean unlocked;
    private static long pausedAt;

    private Lock() {
    }

    /** عند ظهور أي شاشة: إن كان القفل مفعّلاً ولم يُفتح أو طال الغياب، تُعرض شاشة القفل */
    static void onResume(Activity a) {
        Settings s = Store.get(a).settings;
        if (!s.lockOn()) return;
        long now = System.currentTimeMillis();
        if (unlocked && pausedAt > 0 && now - pausedAt > TIMEOUT_MS) unlocked = false;
        pausedAt = 0;
        if (!unlocked) {
            a.startActivity(new Intent(a, LockActivity.class).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
            a.overridePendingTransition(0, 0);
        }
    }

    static void onPause() {
        pausedAt = System.currentTimeMillis();
    }

    static void unlocked() {
        unlocked = true;
        pausedAt = 0;
    }

    static boolean check(Settings s, String pin) {
        return s.lockOn() && hash(s.pinSalt, pin).equals(s.pinHash);
    }

    static void setPin(Settings s, String pin) {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        StringBuilder salt = new StringBuilder();
        for (byte x : b) salt.append(String.format("%02x", x));
        s.pinSalt = salt.toString();
        s.pinHash = hash(s.pinSalt, pin);
        unlocked = true;
    }

    static void clear(Settings s) {
        s.pinHash = "";
        s.pinSalt = "";
    }

    static String hash(String salt, String pin) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest((salt + ":" + pin).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : h) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("deprecation")
    static boolean biometricAvailable(Context c) {
        BiometricManager bm = c.getSystemService(BiometricManager.class);
        return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
    }
}
