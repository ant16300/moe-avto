package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LauncherIconTest {
    @Test public void actualLauncherDrawableHasAdaptiveLayers() {
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Drawable drawable=context.getDrawable(R.mipmap.ic_car);
        assertTrue("Launcher must load the adaptive drawable on API 26+", drawable instanceof AdaptiveIconDrawable);
        AdaptiveIconDrawable icon=(AdaptiveIconDrawable)drawable;
        assertNotNull(icon.getBackground());
        assertNotNull(icon.getForeground());
        if (Build.VERSION.SDK_INT>=33) assertNotNull("Themed icon layer",icon.getMonochrome());
        Bitmap bitmap=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
        icon.setBounds(0,0,96,96);
        icon.draw(new Canvas(bitmap));
        assertTrue("Icon center is opaque",android.graphics.Color.alpha(bitmap.getPixel(48,48))>240);
        bitmap.recycle();
    }
}
