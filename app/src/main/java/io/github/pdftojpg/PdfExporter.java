package io.github.pdftojpg;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

final class PdfExporter {
    private static final int DPI = 180;
    private static final int MAX_WIDTH = 3200;
    private static final int MAX_HEIGHT = 16000;
    private static final int MAX_PIXELS = 12_000_000;
    private static final String FOLDER = Environment.DIRECTORY_PICTURES + "/PDF to JPG/";
    private static final int JPEG_QUALITY = 90;
    private static final Uri IMAGES = MediaStore.Images.Media.getContentUri(
            MediaStore.VOLUME_EXTERNAL_PRIMARY);

    interface Progress {
        void update(int rendered, int total);
    }

    private final ContentResolver resolver;
    private final File cache;

    PdfExporter(Context context) {
        resolver = context.getContentResolver();
        cache = context.getCacheDir();
    }

    void export(Uri input, Progress progress) throws IOException {
        String filename = documentName(input) + ".jpg";
        File temp = null;
        ParcelFileDescriptor source = null;
        try {
            source = resolver.openFileDescriptor(input, "r");
            if (source == null) throw new IOException("Couldn’t read this PDF.");
            if (!isSeekable(source)) {
                source.close();
                source = null;
                temp = File.createTempFile("pdf-", ".tmp", cache);
                try (InputStream in = resolver.openInputStream(input);
                     OutputStream out = new FileOutputStream(temp)) {
                    if (in == null) throw new IOException("Couldn’t read this PDF.");
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
                }
                source = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY);
            }

            PdfRenderer renderer = openRenderer(source);
            source = null; // The renderer owns the descriptor after a successful open.
            try (PdfRenderer document = renderer) {
                renderDocument(document, filename, progress);
            }
        } catch (SecurityException error) {
            throw new IOException("Android couldn’t access the PDF or save to Pictures.", error);
        } catch (RuntimeException error) {
            throw new IOException("Couldn’t finish converting this PDF.", error);
        } finally {
            try {
                if (source != null) source.close();
            } finally {
                if (temp != null) temp.delete();
            }
        }
    }

    private static PdfRenderer openRenderer(ParcelFileDescriptor source) throws IOException {
        try {
            return new PdfRenderer(source);
        } catch (SecurityException locked) {
            throw new IOException("This PDF is password-protected. Unlock it first.", locked);
        } catch (IOException invalid) {
            throw new IOException("Couldn’t open this file as a PDF.", invalid);
        }
    }

    private static boolean isSeekable(ParcelFileDescriptor descriptor) {
        try {
            Os.lseek(descriptor.getFileDescriptor(), 0, OsConstants.SEEK_CUR);
            return true;
        } catch (ErrnoException error) {
            return false;
        }
    }

    private String documentName(Uri input) {
        String name = null;
        try (Cursor cursor = resolver.query(input, new String[]{OpenableColumns.DISPLAY_NAME},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) name = cursor.getString(0);
        } catch (RuntimeException ignored) {
            // Some providers supply the PDF stream without file metadata.
        }
        if (name == null) return "Document";
        name = name.replaceFirst("(?i)\\.pdf$", "")
                .replaceAll("[^\\p{L}\\p{N} _.-]", "_")
                .replaceAll("^[. ]+|[. ]+$", "");
        if (name.isEmpty()) return "Document";
        int count = name.codePointCount(0, name.length());
        return name.substring(0, name.offsetByCodePoints(0, Math.min(count, 45)));
    }

    private void renderDocument(PdfRenderer document, String filename, Progress progress)
            throws IOException {
        int count = document.getPageCount();
        if (count < 1) throw new IOException("This PDF has no pages.");
        if (count >= MAX_HEIGHT) throw new IOException("This PDF has too many pages for one JPG.");
        progress.update(0, count);

        int[] widths = new int[count];
        int[] heights = new int[count];
        for (int i = 0; i < count; i++) {
            try (PdfRenderer.Page page = document.openPage(i)) {
                widths[i] = page.getWidth();
                heights[i] = page.getHeight();
                if (widths[i] < 1 || heights[i] < 1) {
                    throw new IOException("A page has invalid dimensions.");
                }
            }
        }

        // Find the largest common scale within the bitmap limits, including
        // rounding each page up to a whole number of pixels.
        double low = 0;
        double high = DPI / 72.0;
        for (int attempt = 0; attempt < 30; attempt++) {
            double scale = (low + high) / 2;
            int width = imageWidth(widths, scale);
            long height = imageHeight(heights, scale);
            if (width <= MAX_WIDTH && height <= MAX_HEIGHT && width * height <= MAX_PIXELS) {
                low = scale;
            } else {
                high = scale;
            }
        }

        int width = imageWidth(widths, low);
        int height = (int) imageHeight(heights, low);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.WHITE);
            int top = 0;
            for (int i = 0; i < count; i++) {
                int pageWidth = pixels(widths[i], low);
                int pageHeight = pixels(heights[i], low);
                int left = (width - pageWidth) / 2;
                Rect clip = new Rect(left, top, left + pageWidth, top + pageHeight);
                Matrix transform = new Matrix();
                transform.setScale((float) low, (float) low);
                transform.postTranslate(left, top);
                try (PdfRenderer.Page page = document.openPage(i)) {
                    page.render(bitmap, clip, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
                top += pageHeight;
                progress.update(i + 1, count);
            }
            writeImage(bitmap, filename);
        } finally {
            bitmap.recycle();
        }
    }

    private static int pixels(int points, double scale) {
        return Math.max(1, (int) Math.ceil(points * scale));
    }

    private static int imageWidth(int[] widths, double scale) {
        int result = 0;
        for (int width : widths) result = Math.max(result, pixels(width, scale));
        return result;
    }

    private static long imageHeight(int[] heights, double scale) {
        long result = 0;
        for (int height : heights) result += pixels(height, scale);
        return result;
    }

    private void writeImage(Bitmap bitmap, String filename) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, filename);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, FOLDER);
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri image = resolver.insert(IMAGES, values);
        if (image == null) throw new IOException("Couldn’t create a JPG in Pictures.");

        boolean published = false;
        try {
            try (OutputStream stream = resolver.openOutputStream(image)) {
                if (stream == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) {
                    throw new IOException("Couldn’t write the JPG.");
                }
            }
            values.clear();
            values.put(MediaStore.Images.Media.IS_PENDING, 0);
            published = resolver.update(image, values, null, null) == 1;
            if (!published) throw new IOException("Couldn’t save the JPG in Pictures.");
        } finally {
            if (!published) resolver.delete(image, null, null);
        }
    }
}
