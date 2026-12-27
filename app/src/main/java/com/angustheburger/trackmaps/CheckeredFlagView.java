package com.angustheburger.trackmaps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

public class CheckeredFlagView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean greenFlag;

    public CheckeredFlagView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
    }

    public void setGreenFlag(boolean green) {
        if (greenFlag != green) {
            greenFlag = green;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) return;
        if (greenFlag) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF22C55E);
            rect.set(0f, 0f, getWidth(), getHeight());
            canvas.drawRect(rect, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            paint.setColor(0xFF166534);
            rect.set(0.5f, 0.5f, getWidth() - 0.5f, getHeight() - 0.5f);
            canvas.drawRect(rect, paint);
            return;
        }
        float cellW = getWidth() / 4f;
        float cellH = getHeight() / 2f;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(((row + col) % 2 == 0) ? 0xFFF2F5F9 : 0xFF0B0F14);
                rect.set(col * cellW, row * cellH, (col + 1) * cellW, (row + 1) * cellH);
                canvas.drawRect(rect, paint);
            }
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        paint.setColor(0xFF334155);
        rect.set(0.5f, 0.5f, getWidth() - 0.5f, getHeight() - 0.5f);
        canvas.drawRect(rect, paint);
    }
}
