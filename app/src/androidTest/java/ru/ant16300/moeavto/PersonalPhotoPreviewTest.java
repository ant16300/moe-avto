package ru.ant16300.moeavto;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.json.JSONObject;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.*;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;

public final class PersonalPhotoPreviewTest {
    @Test public void originalPhotoCanBeSavedWithoutProcessorAndCancelDoesNotSave() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.BLUE);
        final String original;
        try { original=PhotoSupport.encodeArtwork(bitmap); } finally { bitmap.recycle(); }
        AtomicReference<String> saved=new AtomicReference<>();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            ins.runOnMainSync(()->PhotoSupport.confirmOriginalCarPhoto(activity,original,saved::set));
            await("Сохранить",true);
            onView(withContentDescription("Фото автомобиля")).inRoot(isDialog()).check(matches(isDisplayed()));
            assertNull(saved.get());
            press("Отмена");
            assertNull(saved.get());
            ins.runOnMainSync(()->PhotoSupport.confirmOriginalCarPhoto(activity,original,saved::set));
            await("Сохранить",true);
            press("Сохранить");
            assertEquals(original,saved.get());
        } finally {
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    private static void press(String text){
        onView(withText(text)).inRoot(isDialog()).perform(click());
    }
    private static void await(String text,boolean enabled){
        long deadline=SystemClock.uptimeMillis()+10000;
        AssertionError last=null;
        do{
            try{
                onView(withText(text)).inRoot(isDialog()).check(matches(
                    enabled?isEnabled():isDisplayed()));
                return;
            }catch(AssertionError e){last=e;}
            catch(androidx.test.espresso.NoMatchingViewException ignored){}
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Dialog control not ready: "+text,last);
    }
}
