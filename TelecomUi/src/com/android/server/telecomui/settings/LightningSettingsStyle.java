/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.telecomui.settings;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.AbsListView;
import android.widget.Adapter;
import android.widget.BaseAdapter;
import android.widget.HeaderViewListAdapter;
import android.widget.ListAdapter;
import android.widget.TextView;

import com.android.server.telecomui.R;

public final class LightningSettingsStyle {

  private static final int[] STYLE_ATTRS = {R.attr.lightningSettings};

  private LightningSettingsStyle() {}

  public static void register(Application application) {
    application.registerActivityLifecycleCallbacks(
        new Application.ActivityLifecycleCallbacks() {
          @Override
          public void onActivityPostCreated(Activity activity, Bundle bundle) {
            if (isStyled(activity)) {
              apply(activity);
            }
          }

          @Override
          public void onActivityCreated(Activity activity, Bundle bundle) {}

          @Override
          public void onActivityStarted(Activity activity) {}

          @Override
          public void onActivityResumed(Activity activity) {}

          @Override
          public void onActivityPaused(Activity activity) {}

          @Override
          public void onActivityStopped(Activity activity) {}

          @Override
          public void onActivitySaveInstanceState(Activity activity, Bundle bundle) {}

          @Override
          public void onActivityDestroyed(Activity activity) {}
        });
  }

  private static boolean isStyled(Activity activity) {
    TypedArray a = activity.getTheme().obtainStyledAttributes(STYLE_ATTRS);
    boolean styled = a.getBoolean(0, false);
    a.recycle();
    return styled;
  }

  public static void apply(Activity activity) {
    View decor = activity.getWindow().getDecorView();
    if (decor.getTag(R.id.lightning_styled) != null) {
      return;
    }
    decor.setTag(R.id.lightning_styled, Boolean.TRUE);
    activity.getWindow().setBackgroundDrawable(new BackdropDrawable(activity));
    Styler styler = new Styler(activity, decor);
    decor.getViewTreeObserver().addOnPreDrawListener(styler);
  }

  private static Typeface systemTypeface(String name, String fallback) {
    Resources system = Resources.getSystem();
    int id = system.getIdentifier(name, "string", "android");
    String family = id != 0 ? system.getString(id) : null;
    return Typeface.create(family != null && !family.isEmpty() ? family : fallback,
        Typeface.NORMAL);
  }

  private static final class Styler implements ViewTreeObserver.OnPreDrawListener {

    private final Context context;
    private final View decor;
    private final Typeface headline;
    private final Typeface headlineMedium;
    private final int gap;
    private final int actionBarTitleId;

    Styler(Context context, View decor) {
      this.context = context;
      this.decor = decor;
      headline = systemTypeface("config_headlineFontFamily", "sans-serif");
      headlineMedium = systemTypeface("config_headlineFontFamilyMedium", "sans-serif-medium");
      gap = context.getResources().getDimensionPixelSize(R.dimen.lightning_row_gap);
      actionBarTitleId = Resources.getSystem().getIdentifier("action_bar_title", "id", "android");
    }

    @Override
    public boolean onPreDraw() {
      if (actionBarTitleId != 0) {
        View title = decor.findViewById(actionBarTitleId);
        if (title instanceof TextView && ((TextView) title).getTypeface() != headline) {
          ((TextView) title).setTypeface(headline);
        }
      }
      return visit(decor);
    }

    private boolean visit(View view) {
      boolean draw = true;
      if (view instanceof AbsListView) {
        draw = styleList((AbsListView) view);
      } else if ("lightning_section".equals(view.getTag()) && view instanceof TextView) {
        applyTypeface((TextView) view, headlineMedium);
      }
      if (view instanceof ViewGroup) {
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
          draw &= visit(group.getChildAt(i));
        }
      }
      return draw;
    }

    private boolean styleList(AbsListView list) {
      if (list.getTag(R.id.lightning_styled) == null) {
        list.setTag(R.id.lightning_styled, Boolean.TRUE);
        float density = context.getResources().getDisplayMetrics().density;
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, Math.round(8 * density), 0, Math.round(32 * density));
        if (list instanceof android.widget.ListView) {
          ((android.widget.ListView) list).setDivider(null);
          ((android.widget.ListView) list).setDividerHeight(0);
        }
      }
      ListAdapter adapter = list.getAdapter();
      if (adapter == null) {
        return true;
      }
      if (useGlassLayouts(adapter)) {
        Adapter inner = adapter instanceof HeaderViewListAdapter
            ? ((HeaderViewListAdapter) adapter).getWrappedAdapter() : adapter;
        if (inner instanceof BaseAdapter) {
          ((BaseAdapter) inner).notifyDataSetChanged();
        }
        return false;
      }
      groupRows(list, adapter);
      return true;
    }

    private boolean useGlassLayouts(Adapter adapter) {
      boolean changed = false;
      for (int i = 0; i < adapter.getCount(); i++) {
        Object item = adapter.getItem(i);
        if (!(item instanceof Preference)) {
          continue;
        }
        Preference preference = (Preference) item;
        int target = preference instanceof PreferenceCategory
            ? R.layout.lightning_preference_category : R.layout.lightning_preference;
        int current = preference.getLayoutResource();
        if (current == target || !isFrameworkLayout(current)) {
          continue;
        }
        preference.setLayoutResource(target);
        changed = true;
      }
      return changed;
    }

    private boolean isFrameworkLayout(int id) {
      if (id == 0) {
        return false;
      }
      try {
        return "android".equals(context.getResources().getResourcePackageName(id));
      } catch (Resources.NotFoundException e) {
        return false;
      }
    }

    private void groupRows(AbsListView list, Adapter adapter) {
      int first = list.getFirstVisiblePosition();
      int count = adapter.getCount();
      for (int i = 0; i < list.getChildCount(); i++) {
        int position = first + i;
        if (position >= count) {
          break;
        }
        View child = list.getChildAt(i);
        View row = child.findViewById(R.id.lightning_row);
        if (row == null) {
          continue;
        }
        boolean top = position == 0 || isBreak(adapter.getItem(position - 1));
        boolean bottom = position == count - 1 || isBreak(adapter.getItem(position + 1));
        int background;
        if (top && bottom) {
          background = R.drawable.lightning_row_single;
        } else if (top) {
          background = R.drawable.lightning_row_top;
        } else if (bottom) {
          background = R.drawable.lightning_row_bottom;
        } else {
          background = R.drawable.lightning_row_middle;
        }
        Object current = row.getTag(R.id.lightning_row_background);
        if (!(current instanceof Integer) || (Integer) current != background) {
          row.setBackgroundResource(background);
          row.setTag(R.id.lightning_row_background, background);
          row.setClipToOutline(true);
        }
        int padTop = top ? 0 : gap;
        if (child.getPaddingTop() != padTop) {
          child.setPaddingRelative(child.getPaddingStart(), padTop, child.getPaddingEnd(),
              child.getPaddingBottom());
        }
        View title = row.findViewById(android.R.id.title);
        if (title instanceof TextView) {
          applyTypeface((TextView) title, headlineMedium);
        }
      }
    }

    private static boolean isBreak(Object item) {
      return item == null || item instanceof PreferenceCategory;
    }

    private static void applyTypeface(TextView view, Typeface typeface) {
      if (view.getTypeface() != typeface) {
        view.setTypeface(typeface);
      }
    }
  }

  private static final class BackdropDrawable extends Drawable {

    private static final float[][] LAYOUT = {
      {0.08f, 0.11f, 0.92f},
      {0.92f, 0.36f, 0.77f},
      {0.20f, 0.70f, 0.62f},
    };

    private final int background;
    private final Path[] shapes = new Path[3];
    private final int[] colors = new int[3];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float blur;

    BackdropDrawable(Context context) {
      background = context.getColor(R.color.lightning_background);
      int[] paths = {
        R.string.lightning_path_cookie, R.string.lightning_path_clover, R.string.lightning_path_sunny
      };
      int[] tints = {
        R.color.lightning_blob_primary, R.color.lightning_blob_secondary,
        R.color.lightning_blob_tertiary
      };
      for (int i = 0; i < shapes.length; i++) {
        shapes[i] = parsePath(context.getString(paths[i]));
        colors[i] = context.getColor(tints[i]);
      }
      blur = context.getResources().getDimension(R.dimen.lightning_backdrop_blur_radius);
    }

    private static Path parsePath(String data) {
      Path path = new Path();
      String[] tokens = data.trim().split("(?=[MLZ])");
      for (String token : tokens) {
        if (token.isEmpty()) {
          continue;
        }
        char command = token.charAt(0);
        if (command == 'Z') {
          path.close();
          continue;
        }
        String[] values = token.substring(1).trim().split("[\\s,]+");
        float x = Float.parseFloat(values[0]);
        float y = Float.parseFloat(values[1]);
        if (command == 'M') {
          path.moveTo(x, y);
        } else {
          path.lineTo(x, y);
        }
      }
      return path;
    }

    @Override
    public void draw(Canvas canvas) {
      Rect bounds = getBounds();
      canvas.drawColor(background);
      int width = bounds.width();
      int height = bounds.height();
      if (width == 0 || height == 0) {
        return;
      }
      for (int i = 0; i < shapes.length; i++) {
        float[] spec = LAYOUT[i];
        float size = spec[2] * width;
        float scale = size / 100f;
        canvas.save();
        canvas.translate(bounds.left + spec[0] * width, bounds.top + spec[1] * height);
        canvas.rotate(i * 40f);
        canvas.scale(scale, scale);
        canvas.translate(-50f, -50f);
        paint.setColor(colors[i]);
        paint.setMaskFilter(new BlurMaskFilter(blur / scale, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(shapes[i], paint);
        canvas.restore();
      }
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter colorFilter) {}

    @Override
    public int getOpacity() {
      return PixelFormat.OPAQUE;
    }
  }
}
