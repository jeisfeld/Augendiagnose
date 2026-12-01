package de.jeisfeld.augendiagnose.test;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.SystemClock;
import android.preference.PreferenceManager;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;

import java.util.Map;
import java.util.Set;

import de.jeisfeld.augendiagnoselib.Application;
import de.jeisfeld.augendiagnoselib.R;

import static org.junit.Assert.fail;
import static org.junit.Assume.assumeTrue;

abstract class DeviceTest {
    final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    final Context context = instrumentation.getTargetContext();
    final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
    private Map<String, ?> originalPreferences;

    @Before
    public void prepareDevice() {
        assumeTrue("Runtime permission setup requires API 28+", Build.VERSION.SDK_INT >= 28);
        originalPreferences = preferences.getAll();
        for (String permission : Application.getRequiredPermissions()) {
            grantPermission(permission);
        }
    }

    @After
    @SuppressWarnings("unchecked")
    public void restorePreferences() {
        if (originalPreferences == null) {
            return;
        }
        SharedPreferences.Editor editor = preferences.edit().clear();
        for (Map.Entry<String, ?> entry : originalPreferences.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (value instanceof Boolean) {
                editor.putBoolean(key, (Boolean) value);
            }
            else if (value instanceof String) {
                editor.putString(key, (String) value);
            }
            else if (value instanceof Integer) {
                editor.putInt(key, (Integer) value);
            }
            else if (value instanceof Long) {
                editor.putLong(key, (Long) value);
            }
            else if (value instanceof Float) {
                editor.putFloat(key, (Float) value);
            }
            else {
                editor.putStringSet(key, (Set<String>) value);
            }
        }
        editor.commit();
    }

    final void grantPermission(String permission) {
        if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            instrumentation.getUiAutomation().grantRuntimePermission(context.getPackageName(), permission);
        }
    }

    final void requirePhotoFolderGrant() {
        if (Build.VERSION.SDK_INT >= 29) {
            String uri = preferences.getString(context.getString(R.string.key_internal_uri_extsdcard_photos), null);
            if (uri == null || context.getContentResolver().getPersistedUriPermissions().stream()
                    .noneMatch(grant -> grant.isWritePermission() && uri.equals(grant.getUri().toString()))) {
                fail("Select a writable Eye Photo folder in the app before running on API 29+");
            }
        }
    }

    final Intent activityIntent(Class<?> activity) {
        return new Intent(context, activity);
    }

    static String argument(String key) {
        return InstrumentationRegistry.getArguments().getString(key);
    }

    static void await(String description, Condition condition) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 30_000;
        do {
            if (condition.isMet()) {
                return;
            }
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        fail("Timed out waiting for " + description);
    }

    interface Condition {
        boolean isMet() throws Exception;
    }
}
