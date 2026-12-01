package de.jeisfeld.augendiagnose.test;

import android.app.Activity;
import android.content.ContextWrapper;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.SeekBar;

import androidx.test.core.app.ActivityScenario;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import de.jeisfeld.augendiagnoselib.R;
import de.jeisfeld.augendiagnoselib.activities.DisplayOneActivity;
import de.jeisfeld.augendiagnoselib.activities.DisplayTwoActivity;
import de.jeisfeld.augendiagnoselib.activities.OrganizeNewPhotosActivity;
import de.jeisfeld.augendiagnoselib.components.OverlayPinchImageView;
import de.jeisfeld.augendiagnoselib.components.VerticalSeekBar;
import de.jeisfeld.augendiagnoselib.util.PreferenceUtil;
import de.jeisfeld.augendiagnoselib.util.imagefile.EyePhoto;
import de.jeisfeld.augendiagnoselib.util.imagefile.EyePhoto.RightLeft;
import de.jeisfeld.augendiagnoselib.util.imagefile.EyePhotoPair;
import de.jeisfeld.augendiagnoselib.util.imagefile.JpegMetadata;
import de.jeisfeld.augendiagnoselib.util.imagefile.JpegMetadataUtil;
import de.jeisfeld.augendiagnoselib.util.imagefile.JpegSynchronizationUtil;

import static org.junit.Assert.*;

public class PhotoWorkflowTest extends DeviceTest {
    private static final String PERSON = "Fixture Person";
    private static final Date CAPTURE_DAY = new GregorianCalendar(2024, Calendar.JUNE, 12).getTime();
    private File root;
    private File input;
    private File library;

    @Before
    public void preparePhotos() {
        root = new File(context.getCacheDir(), "workflow-" + UUID.randomUUID());
        input = new File(root, "input");
        library = new File(root, "library");
        assertTrue(input.mkdirs());
        assertTrue(library.mkdir());
        PreferenceUtil.setSharedPreferenceString(R.string.key_folder_photos, library.getAbsolutePath());
        PreferenceUtil.setSharedPreferenceString(R.string.key_store_option, "1");
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_tip_organizephotos, true);
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_tip_displaydetails, true);
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_tip_overlay_guided, true);
        PreferenceUtil.setSharedPreferenceBoolean(R.string.key_guided_topo_setup, true);
        PreferenceUtil.removeSharedPreference(R.string.key_internal_show_utilities_fullscreen);
    }

    @After
    public void removePhotos() throws Exception {
        if (root != null) {
            await("JPEG writes to finish", () -> !JpegSynchronizationUtil.isSaving());
            deleteTree(root);
        }
    }

    @Test
    public void organizesAndSwapsEyeSides() throws Exception {
        requirePhotoFolderGrant();
        File first = SyntheticEye.write(input, "first.jpg", true);
        File second = SyntheticEye.write(input, "second.jpg", false);
        assertTrue(first.setLastModified(CAPTURE_DAY.getTime()));
        assertTrue(second.setLastModified(CAPTURE_DAY.getTime() + 2_000));

        AtomicReference<Intent> intent = new AtomicReference<>();
        OrganizeNewPhotosActivity.startActivity(captureIntent(intent), input.getAbsolutePath(), false,
                OrganizeNewPhotosActivity.NextAction.NEXT_IMAGES);
        try (ActivityScenario<OrganizeNewPhotosActivity> scenario = ActivityScenario.launch(intent.get())) {
            scenario.onActivity(activity -> {
                EditText name = activity.findViewById(R.id.editName);
                name.setText(PERSON);
                click(activity.findViewById(R.id.buttonOrganizeSwitch));
                click(activity.findViewById(R.id.buttonOrganizeOk));
            });

            EyePhoto right = photo(PERSON, CAPTURE_DAY, RightLeft.RIGHT);
            EyePhoto left = photo(PERSON, CAPTURE_DAY, RightLeft.LEFT);
            assertFalse(first.exists());
            assertFalse(second.exists());
            JpegMetadata rightMetadata = readSaved(right);
            JpegMetadata leftMetadata = readSaved(left);
            assertEquals(PERSON, rightMetadata.getPerson());
            assertEquals(PERSON, leftMetadata.getPerson());
            assertEquals(RightLeft.RIGHT, rightMetadata.getRightLeft());
            assertEquals(RightLeft.LEFT, leftMetadata.getRightLeft());
            assertTrue(Color.blue(irisPixel(right)) > Color.red(irisPixel(right)));
            assertTrue(Color.red(irisPixel(left)) > Color.blue(irisPixel(left)));
        }
    }

    @Test
    public void changesPairDateAndPersonWithoutLosingComments() throws Exception {
        EyePhoto right = createOrganizedPhoto(RightLeft.RIGHT);
        EyePhoto left = createOrganizedPhoto(RightLeft.LEFT);
        for (EyePhoto eye : new EyePhoto[]{right, left}) {
            JpegMetadata metadata = readSaved(eye);
            metadata.setComment("Keep this comment");
            JpegMetadataUtil.changeMetadata(eye.getAbsolutePath(), metadata);
        }
        EyePhotoPair pair = new EyePhotoPair();
        pair.setEyePhoto(right);
        pair.setEyePhoto(left);
        assertTrue(pair.isComplete());
        assertFalse(pair.isDateChangeable(CAPTURE_DAY));

        Date newDate = new GregorianCalendar(2024, Calendar.JULY, 8).getTime();
        assertTrue(pair.isDateChangeable(newDate));
        assertTrue(pair.changeDate(newDate));
        JpegMetadata renamedDate = readSaved(photo(PERSON, newDate, RightLeft.RIGHT));
        assertEquals(newDate, renamedDate.getOrganizeDate());
        assertFalse(right.exists());
        assertFalse(left.exists());

        for (RightLeft side : new RightLeft[]{RightLeft.RIGHT, RightLeft.LEFT}) {
            EyePhoto dated = photo(PERSON, newDate, side);
            assertTrue(dated.changePersonName("Renamed Person"));
            File renamed = new File(new File(library, PERSON),
                    photo("Renamed Person", newDate, side).getFilename());
            JpegMetadata saved = readSaved(new EyePhoto(renamed));
            assertEquals("Renamed Person", saved.getPerson());
            assertEquals(newDate, saved.getOrganizeDate());
            assertEquals(side, saved.getRightLeft());
            assertEquals("Keep this comment", saved.getComment());
            assertFalse(dated.exists());
        }
    }

    @Test
    public void guidesIrisAndPupilAndRestoresPhotoEdits() throws Exception {
        EyePhoto photo = createOrganizedPhoto(RightLeft.RIGHT);
        AtomicReference<Intent> intent = new AtomicReference<>();
        DisplayOneActivity.startActivity(captureIntent(intent), photo.getAbsolutePath());

        try (ActivityScenario<DisplayOneActivity> scenario = ActivityScenario.launch(intent.get())) {
            awaitImage(scenario);
            assertViewerFillsWindow(scenario);
            scenario.onActivity(activity -> click(activity.findViewById(R.id.buttonGuidedTopoSetup)));
            instrumentation.waitForIdleSync();
            scenario.onActivity(activity -> {
                OverlayPinchImageView image = activity.findViewById(R.id.mainImage);
                View guide = activity.findViewById(R.id.buttonGuidedTopoSetup);
                click(guide); // Accept iris alignment.
                click(guide); // Accept pupil alignment.
                assertTrue(image.getMetadata().hasOverlayPosition());
                assertNotNull(image.getMetadata().getPupilSize());
            });
            instrumentation.waitForIdleSync();

            scenario.onActivity(activity -> {
                OverlayPinchImageView image = activity.findViewById(R.id.mainImage);
                int original = bitmapPixel(image);
                View overlay = activity.findViewById(R.id.toggleButtonOverlay1);
                Bitmap beforeOverlay = ((BitmapDrawable) image.getDrawable()).getBitmap().copy(Bitmap.Config.ARGB_8888, false);
                try {
                    click(overlay);
                    assertFalse("Overlay changes rendered pixels",
                            beforeOverlay.sameAs(((BitmapDrawable) image.getDrawable()).getBitmap()));
                    click(overlay);
                }
                finally {
                    beforeOverlay.recycle();
                }
                moveSlider(activity.findViewById(R.id.seekBarBrightness));
                moveSlider(activity.findViewById(R.id.seekBarContrast));
                assertNotEquals("Color settings change the visible image", original, bitmapPixel(image));
                image.storeColorSettings(false);

                float scaleBefore = imageScale(image);
                spreadFingers(image);
                assertTrue("A two-pointer spread zooms in", imageScale(image) > scaleBefore);
                image.storePositionZoom(false);
                click(activity.findViewById(R.id.buttonComment));
            });
            scenario.onActivity(activity -> {
                View editor = activity.findViewById(R.id.fragment_edit);
                EditText comment = editor.findViewById(R.id.input_edit_comment);
                comment.setText("Synthetic eye, edited");
                click(editor.findViewById(R.id.buttonOk));
            });
            assertViewerFillsWindow(scenario);

            JpegMetadata saved = readSaved(photo);
            assertTrue(saved.hasOverlayPosition());
            assertTrue(saved.hasBrightnessContrast());
            assertTrue(saved.hasViewPosition());
            assertTrue(saved.getPupilSize() > 0);
            assertEquals("Synthetic eye, edited", saved.getComment());
        }

        try (ActivityScenario<DisplayOneActivity> reopened = ActivityScenario.launch(intent.get())) {
            awaitImage(reopened);
            reopened.onActivity(activity -> {
                OverlayPinchImageView image = activity.findViewById(R.id.mainImage);
                assertTrue(image.getMetadata().hasViewPosition());
                assertEquals("Synthetic eye, edited", image.getMetadata().getComment());
                assertTrue(image.getMetadata().hasBrightnessContrast());
            });
        }
    }

    @Test
    public void zoomingOneComparisonPhotoLeavesTheOtherUnchanged() throws Exception {
        EyePhoto right = createOrganizedPhoto(RightLeft.RIGHT);
        EyePhoto left = createOrganizedPhoto(RightLeft.LEFT);
        AtomicReference<Intent> intent = new AtomicReference<>();
        DisplayTwoActivity.startActivity(captureIntent(intent), right.getAbsolutePath(), left.getAbsolutePath(), true);

        try (ActivityScenario<DisplayTwoActivity> scenario = ActivityScenario.launch(intent.get())) {
            AtomicBoolean ready = new AtomicBoolean();
            await("both comparison photos", () -> {
                scenario.onActivity(activity -> ready.set(isLoaded(comparisonImage(activity.findViewById(R.id.fragment_image1)))
                        && isLoaded(comparisonImage(activity.findViewById(R.id.fragment_image2)))));
                return ready.get();
            });
            assertViewerFillsWindow(scenario);
            scenario.onActivity(activity -> {
                OverlayPinchImageView first = comparisonImage(activity.findViewById(R.id.fragment_image1));
                OverlayPinchImageView second = comparisonImage(activity.findViewById(R.id.fragment_image2));
                float firstScale = imageScale(first);
                Matrix secondMatrix = new Matrix(second.getImageMatrix());
                spreadFingers(first);
                assertTrue(imageScale(first) > firstScale);
                assertEquals(secondMatrix, second.getImageMatrix());
            });
        }
    }

    private static void assertViewerFillsWindow(ActivityScenario<? extends Activity> scenario) throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }

        AtomicBoolean barsHidden = new AtomicBoolean();
        await("immersive mode", () -> {
            scenario.onActivity(activity -> {
                WindowInsets insets = activity.getWindow().getDecorView().getRootWindowInsets();
                barsHidden.set(insets != null && !insets.isVisible(WindowInsets.Type.statusBars())
                        && !insets.isVisible(WindowInsets.Type.navigationBars())
                        && !insets.isVisible(WindowInsets.Type.ime()));
            });
            return barsHidden.get();
        });
        scenario.onActivity(activity -> {
            ViewGroup content = activity.findViewById(android.R.id.content);
            View viewer = content.getChildAt(0);
            int[] location = new int[2];
            viewer.getLocationInWindow(location);
            int windowHeight = activity.getWindowManager().getCurrentWindowMetrics().getBounds().height();
            assertEquals("The viewer reaches the bottom of the window", windowHeight, location[1] + viewer.getHeight());
            assertEquals("No bottom padding with the keyboard hidden", 0, viewer.getPaddingBottom());
        });
    }

    private static OverlayPinchImageView comparisonImage(View fragment) {
        return fragment.findViewById(R.id.mainImage);
    }

    private ContextWrapper captureIntent(AtomicReference<Intent> result) {
        return new ContextWrapper(context) {
            @Override
            public void startActivity(Intent intent) {
                result.set(intent);
            }
        };
    }

    private EyePhoto createOrganizedPhoto(RightLeft side) throws Exception {
        EyePhoto photo = photo(PERSON, CAPTURE_DAY, side);
        File target = new File(photo.getAbsolutePath());
        File folder = target.getParentFile();
        assertTrue(folder.isDirectory() || folder.mkdir());
        SyntheticEye.write(folder, target.getName(), side == RightLeft.RIGHT);
        JpegMetadata metadata = new JpegMetadata();
        photo.updateMetadataWithDefaults(metadata);
        JpegMetadataUtil.changeMetadata(photo.getAbsolutePath(), metadata);
        return photo;
    }

    private EyePhoto photo(String person, Date date, RightLeft side) {
        return new EyePhoto(new File(library, person).getAbsolutePath(), person, date, side, "jpg");
    }

    private static JpegMetadata readSaved(EyePhoto photo) throws Exception {
        // Read the file itself, bypassing the in-memory queue of pending writes.
        await("metadata writes for " + photo.getFilename(), () -> !JpegSynchronizationUtil.isSaving());
        assertTrue(photo.getFilename(), photo.exists());
        return JpegMetadataUtil.getMetadata(photo.getAbsolutePath());
    }

    private static int irisPixel(EyePhoto photo) {
        Bitmap bitmap = BitmapFactory.decodeFile(photo.getAbsolutePath());
        assertNotNull(bitmap);
        try {
            assertEquals(SyntheticEye.WIDTH, bitmap.getWidth());
            assertEquals(SyntheticEye.HEIGHT, bitmap.getHeight());
            return bitmap.getPixel(221, 130);
        }
        finally {
            bitmap.recycle();
        }
    }

    static void click(View view) {
        assertNotNull(view);
        assertTrue("Visible " + view.getResources().getResourceEntryName(view.getId()), view.isShown());
        assertTrue("Enabled " + view.getResources().getResourceEntryName(view.getId()), view.isEnabled());
        assertTrue(view.performClick());
    }

    private static void awaitImage(ActivityScenario<DisplayOneActivity> scenario) throws Exception {
        AtomicBoolean loaded = new AtomicBoolean();
        await("an initialized image view", () -> {
            scenario.onActivity(activity -> {
                OverlayPinchImageView image = activity.findViewById(R.id.mainImage);
                loaded.set(isLoaded(image));
            });
            return loaded.get();
        });
    }

    private static boolean isLoaded(OverlayPinchImageView image) {
        return image != null && image.getWidth() > 0 && image.getDrawable() instanceof BitmapDrawable;
    }

    private static int bitmapPixel(OverlayPinchImageView view) {
        Bitmap bitmap = ((BitmapDrawable) view.getDrawable()).getBitmap();
        return bitmap.getPixel(bitmap.getWidth() / 2, bitmap.getHeight() / 3);
    }

    private static float imageScale(OverlayPinchImageView view) {
        float[] values = new float[9];
        view.getImageMatrix().getValues(values);
        return values[Matrix.MSCALE_X];
    }

    private static void moveSlider(SeekBar slider) {
        assertTrue(slider.isShown());
        int before = slider.getProgress();
        long time = SystemClock.uptimeMillis();
        boolean vertical = slider instanceof VerticalSeekBar;
        float x = slider.getWidth() * (vertical ? 0.5f : 0.75f);
        float y = slider.getHeight() * (vertical ? 0.25f : 0.5f);
        sendTouch(slider, time, time, MotionEvent.ACTION_DOWN, x, y);
        sendTouch(slider, time, time + 16, MotionEvent.ACTION_UP, x, y);
        assertNotEquals(before, slider.getProgress());
    }

    private static void sendTouch(View view, long down, long when, int action, float x, float y) {
        MotionEvent event = MotionEvent.obtain(down, when, action, x, y, 0);
        try {
            view.dispatchTouchEvent(event);
        }
        finally {
            event.recycle();
        }
    }

    private static void spreadFingers(View view) {
        long down = SystemClock.uptimeMillis();
        float center = view.getWidth() / 2f;
        float y = view.getHeight() / 2f;
        float halfSpan = view.getWidth() * 0.45f;
        float initialDistance = halfSpan * 0.2f;
        sendTouch(view, down, down, MotionEvent.ACTION_DOWN, center - initialDistance, y);
        MotionEvent.PointerProperties[] properties = new MotionEvent.PointerProperties[2];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[2];
        for (int i = 0; i < 2; i++) {
            properties[i] = new MotionEvent.PointerProperties();
            properties[i].id = i;
            properties[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].pressure = 1;
            coords[i].size = 1;
            coords[i].y = y;
        }
        int secondPointer = 1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT;
        int[] actions = {MotionEvent.ACTION_POINTER_DOWN | secondPointer, MotionEvent.ACTION_MOVE,
                MotionEvent.ACTION_MOVE, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_UP | secondPointer};
        float[] distances = {initialDistance, halfSpan * 0.45f, halfSpan * 0.7f, halfSpan, halfSpan};
        for (int frame = 0; frame < actions.length; frame++) {
            coords[0].x = center - distances[frame];
            coords[1].x = center + distances[frame];
            MotionEvent event = MotionEvent.obtain(down, down + (frame + 1) * 16L, actions[frame], 2,
                    properties, coords, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
            try {
                view.dispatchTouchEvent(event);
            }
            finally {
                event.recycle();
            }
        }
        sendTouch(view, down, down + 96, MotionEvent.ACTION_UP, coords[0].x, y);
    }

    static void deleteTree(File file) {
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteTree(child);
            }
        }
        assertTrue("Delete test fixture " + file, !file.exists() || file.delete());
    }
}
