package de.jeisfeld.augendiagnose.test;

import android.Manifest;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.BitmapFactory;
import android.view.View;
import android.view.SurfaceView;

import androidx.test.core.app.ActivityScenario;

import org.junit.Test;

import java.io.File;
import java.util.EnumSet;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import de.jeisfeld.augendiagnoselib.R;
import de.jeisfeld.augendiagnoselib.activities.CameraActivity;
import de.jeisfeld.augendiagnoselib.activities.OrganizeNewPhotosActivity;
import de.jeisfeld.augendiagnoselib.util.PreferenceUtil;
import de.jeisfeld.augendiagnoselib.util.imagefile.EyePhoto.RightLeft;
import de.jeisfeld.augendiagnoselib.util.imagefile.FileUtil;
import de.jeisfeld.augendiagnoselib.util.imagefile.JpegMetadataUtil;
import de.jeisfeld.augendiagnoselib.util.imagefile.JpegSynchronizationUtil;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class CameraWorkflowTest extends DeviceTest {
    @Test
    public void capturesAndAcceptsBothEyes() throws Exception {
        assumeTrue("Enable with -e camera true on a camera-equipped test device",
                "true".equals(argument("camera")));
        assertTrue("A rear camera is required", context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA));
        requirePhotoFolderGrant();
        grantPermission(Manifest.permission.CAMERA);

        File folder = new File(context.getCacheDir(), "capture-" + UUID.randomUUID());
        assertTrue(folder.mkdir());
        PreferenceUtil.setSharedPreferenceString(R.string.key_folder_photos, folder.getAbsolutePath());
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_eye_sequence_choice, false);
        PreferenceUtil.setSharedPreferenceIntString(R.string.key_camera_api_version, 1);
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_tip_camera, true);
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_tip_organizephotos, true);
        PreferenceUtil.setSharedPreferenceString(R.string.key_store_option, "1");

        File staging = FileUtil.getTempCameraFolder();
        File[] stagedBeforeTest = staging.listFiles();
        assertNotNull(stagedBeforeTest);
        assertEquals("Use a test installation with no pending captures", 0, stagedBeforeTest.length);

        Instrumentation.ActivityMonitor organizer = instrumentation.addMonitor(
                OrganizeNewPhotosActivity.class.getName(), null, false);
        Intent intent = activityIntent(CameraActivity.class);
        // Same destination extra used by CameraActivity.startActivity(Activity, String).
        intent.putExtra("de.jeisfeld.augendiagnoselib.PHOTOFOLDER", folder.getAbsolutePath());
        try (ActivityScenario<CameraActivity> camera = ActivityScenario.launch(intent)) {
            capture(camera, staging, RightLeft.RIGHT);
            capture(camera, staging, RightLeft.LEFT);
            assertNotNull("Accepting both exposures opens Organize",
                    instrumentation.waitForMonitorWithTimeout(organizer, 30_000));

            File[] files = folder.listFiles((dir, name) -> name.endsWith(".jpg"));
            assertNotNull(files);
            assertEquals(2, files.length);
            EnumSet<RightLeft> sides = EnumSet.noneOf(RightLeft.class);
            for (File file : files) {
                JpegMetadataUtil.checkJpeg(file.getAbsolutePath());
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
                assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0);
                sides.add(JpegMetadataUtil.getMetadata(file.getAbsolutePath()).getRightLeft());
            }
            assertEquals(EnumSet.of(RightLeft.RIGHT, RightLeft.LEFT), sides);
        }
        finally {
            if (organizer.getLastActivity() != null) {
                instrumentation.runOnMainSync(organizer.getLastActivity()::finish);
            }
            instrumentation.removeMonitor(organizer);
            await("camera metadata writes to finish", () -> !JpegSynchronizationUtil.isSaving());
            PhotoWorkflowTest.deleteTree(folder);
            PhotoWorkflowTest.deleteTree(staging);
        }
    }

    private static void capture(ActivityScenario<CameraActivity> camera, File staging, RightLeft side) throws Exception {
        AtomicBoolean clicked = new AtomicBoolean();
        await("camera controls for " + side, () -> {
            camera.onActivity(activity -> {
                View trigger = activity.findViewById(R.id.buttonCameraTrigger);
                SurfaceView preview = activity.findViewById(R.id.camera1_preview);
                if (trigger != null && trigger.isShown() && trigger.isEnabled()
                        && preview != null && preview.isShown() && preview.getHolder().getSurface().isValid()) {
                    PhotoWorkflowTest.click(trigger);
                    clicked.set(true);
                }
            });
            return clicked.get();
        });
        await("review screen for " + side, () -> {
            AtomicBoolean reviewing = new AtomicBoolean();
            camera.onActivity(activity -> reviewing.set(activity.findViewById(R.id.buttonCameraAccept).isShown()));
            return reviewing.get();
        });
        await("persisted " + side + " camera JPEG", () -> {
            File[] files = staging.listFiles((dir, name) -> name.endsWith(".jpg"));
            if (files == null || JpegSynchronizationUtil.isSaving()) {
                return false;
            }
            for (File file : files) {
                try {
                    if (JpegMetadataUtil.getMetadata(file.getAbsolutePath()).getRightLeft() == side) {
                        return true;
                    }
                }
                catch (java.io.IOException | org.apache.commons.imaging.ImageReadException e) {
                    // The save task can still be writing the raw exposure.
                }
            }
            return false;
        });
        camera.onActivity(activity -> PhotoWorkflowTest.click(activity.findViewById(R.id.buttonCameraAccept)));
    }
}
