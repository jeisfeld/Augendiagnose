package de.jeisfeld.augendiagnose.test;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

final class SyntheticEye {
    static final int WIDTH = 360;
    static final int HEIGHT = 240;

    private SyntheticEye() {
    }

    static File write(File folder, String filename, boolean warmIris) throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            canvas.drawColor(Color.rgb(174, 136, 116));
            paint.setColor(Color.rgb(232, 224, 213));
            canvas.drawOval(new RectF(26, 46, 334, 200), paint);
            paint.setColor(Color.rgb(36, 41, 47));
            canvas.drawCircle(180, 120, 71, paint);
            paint.setColor(warmIris ? Color.rgb(175, 91, 47) : Color.rgb(47, 105, 175));
            canvas.drawCircle(180, 120, 65, paint);
            paint.setColor(Color.rgb(19, 20, 23));
            canvas.drawCircle(warmIris ? 172 : 188, 116, 22, paint);

            File file = new File(folder, filename);
            try (FileOutputStream stream = new FileOutputStream(file)) {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                    throw new IOException("Could not encode " + filename);
                }
            }
            return file;
        }
        finally {
            bitmap.recycle();
        }
    }
}
