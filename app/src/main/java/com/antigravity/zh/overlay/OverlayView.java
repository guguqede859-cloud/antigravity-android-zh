package com.antigravity.zh.overlay;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;

import java.util.Collections;
import java.util.List;

/**
 * Lightweight, non-touchable Accessibility overlay view rendering localized Chinese labels
 * over Antigravity UI elements in either Cover Card mode (style 0) or Compact Pill mode (style 1).
 */
public final class OverlayView extends View {

    public static final int STYLE_COVER_BOX = 0;
    public static final int STYLE_COMPACT_PILL = 1;

    public static final class OverlayItem {
        public final Rect bounds;
        public final String translatedText;
        public final boolean isDark;
        public final int style;
        public final int opacity;

        public OverlayItem(Rect bounds, String translatedText, boolean isDark, int style, int opacity) {
            this.bounds = new Rect(bounds);
            this.translatedText = translatedText != null ? translatedText : "";
            this.isDark = isDark;
            this.style = style;
            this.opacity = Math.max(20, Math.min(100, opacity));
        }
    }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF drawRect = new RectF();
    private final int[] screenOffset = new int[2];

    private final float dp1;
    private final float dp2;
    private final float dp4;
    private final float dp6;
    private final float dp8;
    private final float dp42;
    private final float dp160;
    private final float dp200;
    private final float minSingleLineSp;
    private final float maxSingleLineSp;
    private final float pillTextSp;
    private final float multilineMaxSp;

    private List<OverlayItem> items = Collections.emptyList();

    public OverlayView(Context context) {
        super(context);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);

        dp1 = dp(1f);
        dp2 = dp(2f);
        dp4 = dp(4f);
        dp6 = dp(6f);
        dp8 = dp(8f);
        dp42 = dp(42f);
        dp160 = dp(160f);
        dp200 = dp(200f);

        minSingleLineSp = sp(8.5f);
        maxSingleLineSp = sp(16f);
        pillTextSp = sp(10.5f);
        multilineMaxSp = sp(13.5f);

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(1f, dp1 * 0.8f));
        textPaint.setTextAlign(Paint.Align.LEFT);
    }

    public static boolean isDarkMode(Context context) {
        if (context == null || context.getResources() == null) {
            return true;
        }
        int nightMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return nightMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public void setItems(List<OverlayItem> newItems) {
        if (newItems == null || newItems.isEmpty()) {
            this.items = Collections.emptyList();
        } else {
            this.items = newItems;
        }
        invalidate();
    }

    public void clear() {
        if (!items.isEmpty()) {
            items = Collections.emptyList();
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (items.isEmpty()) {
            return;
        }

        int viewW = getWidth();
        int viewH = getHeight();
        if (viewW <= 0 || viewH <= 0) {
            return;
        }

        // Convert screen-space AccessibilityNodeInfo bounds to this view's local canvas coordinates.
        getLocationOnScreen(screenOffset);
        float offsetX = screenOffset[0];
        float offsetY = screenOffset[1];

        for (int i = 0; i < items.size(); i++) {
            OverlayItem item = items.get(i);
            if (item == null || item.translatedText.isEmpty()) {
                continue;
            }
            if (item.style == STYLE_COMPACT_PILL) {
                drawCompactPill(canvas, item, offsetX, offsetY, viewW, viewH);
            } else {
                drawCoverCard(canvas, item, offsetX, offsetY, viewW, viewH);
            }
        }
    }

    private void drawCoverCard(
            Canvas canvas,
            OverlayItem item,
            float offsetX,
            float offsetY,
            int viewW,
            int viewH) {
        float left = Math.max(0f, item.bounds.left - offsetX);
        float top = Math.max(0f, item.bounds.top - offsetY);
        float right = Math.min(viewW, item.bounds.right - offsetX);
        float bottom = Math.min(viewH, item.bounds.bottom - offsetY);
        float w = right - left;
        float h = bottom - top;
        if (w < dp8 || h < dp8) {
            return;
        }

        int alpha = Math.round(255f * item.opacity / 100f);
        if (item.isDark) {
            fillPaint.setColor(Color.argb(alpha, 0x1E, 0x1F, 0x24));
            strokePaint.setColor(Color.argb(Math.min(alpha, 150), 0x3A, 0x3E, 0x4A));
            textPaint.setColor(Color.rgb(0xEC, 0xEF, 0xF4));
        } else {
            fillPaint.setColor(Color.argb(alpha, 0xF7, 0xF8, 0xFA));
            strokePaint.setColor(Color.argb(Math.min(alpha, 170), 0xD4, 0xD8, 0xE2));
            textPaint.setColor(Color.rgb(0x18, 0x1A, 0x1F));
        }

        drawRect.set(left, top, right, bottom);
        float radius = Math.min(dp6, h * 0.25f);
        canvas.drawRoundRect(drawRect, radius, radius, fillPaint);
        canvas.drawRoundRect(drawRect, radius, radius, strokePaint);

        float padX = Math.min(dp4, w * 0.12f);
        float padY = Math.min(dp2, h * 0.12f);
        float availW = w - padX * 2f;
        float availH = h - padY * 2f;
        if (availW <= dp4 || availH <= dp4) {
            return;
        }

        String text = item.translatedText;
        boolean forceMultiline = text.indexOf('\n') >= 0 || h >= dp42;

        if (!forceMultiline) {
            drawAdaptiveSingleLine(canvas, text, left + padX, top + padY, availW, availH, w < dp160);
            return;
        }

        // Tall container or explicit multiline text: try single line first if no newline and fits well.
        if (text.indexOf('\n') < 0) {
            textPaint.setTextSize(Math.min(multilineMaxSp, Math.max(minSingleLineSp, availH * 0.36f)));
            if (textPaint.measureText(text) <= availW) {
                drawAdaptiveSingleLine(canvas, text, left + padX, top + padY, availW, availH, w < dp160);
                return;
            }
        }

        drawMultilineClipped(canvas, text, left + padX, top + padY, availW, availH);
    }

    private void drawAdaptiveSingleLine(
            Canvas canvas,
            String rawText,
            float x,
            float y,
            float availW,
            float availH,
            boolean centerHorizontally) {
        String singleLine = rawText.replace('\n', ' ').trim();
        if (singleLine.isEmpty()) {
            return;
        }

        float size = Math.min(maxSingleLineSp, Math.max(minSingleLineSp, availH * 0.62f));
        textPaint.setTextSize(size);

        float measured = textPaint.measureText(singleLine);
        while (measured > availW && size > minSingleLineSp) {
            size = Math.max(minSingleLineSp, size - 1f);
            textPaint.setTextSize(size);
            measured = textPaint.measureText(singleLine);
        }

        CharSequence drawText = singleLine;
        if (measured > availW) {
            drawText = TextUtils.ellipsize(singleLine, textPaint, availW, TextUtils.TruncateAt.END);
            measured = textPaint.measureText(drawText, 0, drawText.length());
        }

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;
        float baselineY = y + (availH - textH) * 0.5f - fm.ascent;
        float drawX = centerHorizontally ? (x + Math.max(0f, (availW - measured) * 0.5f)) : x;

        canvas.save();
        canvas.clipRect(x - dp1, y - dp1, x + availW + dp1, y + availH + dp1);
        canvas.drawText(drawText, 0, drawText.length(), drawX, baselineY, textPaint);
        canvas.restore();
    }

    private void drawMultilineClipped(
            Canvas canvas,
            String text,
            float x,
            float y,
            float availW,
            float availH) {
        int widthInt = Math.max(1, (int) Math.floor(availW));
        float size = Math.min(multilineMaxSp, Math.max(minSingleLineSp, availH * 0.28f));
        textPaint.setTextSize(size);

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float lineHeight = Math.max(1f, (fm.descent - fm.ascent) * 1.15f);
        int maxLines = Math.max(1, (int) Math.floor(availH / lineHeight));

        StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), textPaint, widthInt)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setMaxLines(maxLines)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build();

        float yOffset = Math.max(0f, (availH - layout.getHeight()) * 0.5f);

        canvas.save();
        canvas.clipRect(x, y, x + availW, y + availH);
        canvas.translate(x, y + yOffset);
        layout.draw(canvas);
        canvas.restore();
    }

    private void drawCompactPill(
            Canvas canvas,
            OverlayItem item,
            float offsetX,
            float offsetY,
            int viewW,
            int viewH) {
        String singleLine = item.translatedText.replace('\n', ' ').trim();
        if (singleLine.isEmpty()) {
            return;
        }

        textPaint.setTextSize(pillTextSp);
        float maxPillTextW = Math.min(viewW - dp8 * 3f, Math.max(item.bounds.width(), dp200));
        if (maxPillTextW <= dp8) {
            return;
        }

        CharSequence label = TextUtils.ellipsize(
                singleLine, textPaint, maxPillTextW, TextUtils.TruncateAt.END);
        float textW = textPaint.measureText(label, 0, label.length());
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textH = fm.descent - fm.ascent;

        float pillW = textW + dp6 * 2f;
        float pillH = textH + dp2 * 2.5f;

        float anchorX = item.bounds.left - offsetX;
        float anchorY = item.bounds.top - offsetY;

        // Keep pill inside visible viewport bounds.
        if (anchorX + pillW > viewW - dp4) {
            anchorX = viewW - dp4 - pillW;
        }
        if (anchorX < dp4) {
            anchorX = dp4;
        }
        if (anchorY + pillH > viewH - dp4) {
            anchorY = viewH - dp4 - pillH;
        }
        if (anchorY < dp4) {
            anchorY = dp4;
        }

        int alpha = Math.round(255f * item.opacity / 100f);
        if (item.isDark) {
            fillPaint.setColor(Color.argb(alpha, 0x16, 0x1B, 0x26));
            strokePaint.setColor(Color.argb(Math.min(alpha, 190), 0x4C, 0x6E, 0xF5));
            textPaint.setColor(Color.rgb(0xF8, 0xFA, 0xFC));
        } else {
            fillPaint.setColor(Color.argb(alpha, 0xFF, 0xFF, 0xFF));
            strokePaint.setColor(Color.argb(Math.min(alpha, 180), 0x3B, 0x5B, 0xDB));
            textPaint.setColor(Color.rgb(0x1A, 0x1D, 0x24));
        }

        drawRect.set(anchorX, anchorY, anchorX + pillW, anchorY + pillH);
        float radius = pillH * 0.5f;
        canvas.drawRoundRect(drawRect, radius, radius, fillPaint);
        canvas.drawRoundRect(drawRect, radius, radius, strokePaint);

        float baselineY = anchorY + (pillH - textH) * 0.5f - fm.ascent;
        canvas.drawText(label, 0, label.length(), anchorX + dp6, baselineY, textPaint);
    }

    private float dp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics());
    }

    private float sp(float value) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, value, getResources().getDisplayMetrics());
    }
}
