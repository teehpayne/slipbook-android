package com.slipbook.android;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;

import java.io.IOException;

final class ReceiptImages {
    private ReceiptImages() {}

    static Bitmap open(ContentResolver resolver, Uri uri) throws IOException {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
            int longestSide = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
            if (longestSide > 2400) {
                double scale = 2400.0 / longestSide;
                decoder.setTargetSize(Math.max(1, (int) (info.getSize().getWidth() * scale)),
                        Math.max(1, (int) (info.getSize().getHeight() * scale)));
            }
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }

    static Bitmap sample() {
        Bitmap bitmap = Bitmap.createBitmap(900, 810, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.drawColor(Color.rgb(249, 246, 231));
        Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setColor(Color.rgb(30, 34, 30));
        ink.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        ink.setTextSize(64);
        canvas.drawText("MAPLE CORNER", 70, 115, ink);
        ink.setTypeface(Typeface.MONOSPACE);
        ink.setTextSize(36);
        canvas.drawText("SAMPLE RECEIPT", 70, 186, ink);
        canvas.drawLine(70, 230, 830, 230, ink);
        canvas.drawText("COFFEE", 70, 325, ink);
        canvas.drawText("4.50", 690, 325, ink);
        canvas.drawText("SANDWICH", 70, 405, ink);
        canvas.drawText("9.50", 690, 405, ink);
        canvas.drawText("TAX", 70, 485, ink);
        canvas.drawText("1.12", 690, 485, ink);
        canvas.drawLine(70, 540, 830, 540, ink);
        ink.setTextSize(48);
        ink.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        canvas.drawText("TOTAL  $15.12", 70, 640, ink);
        return bitmap;
    }
}
