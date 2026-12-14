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
    @Test public void rejectsInvisibleAndOpaqueProcessorOutputs() {
        Bitmap image=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        try{
            image.eraseColor(Color.TRANSPARENT);
            assertFalse(PhotoSupport.hasUsableCutout(image));
            image.eraseColor(Color.WHITE);
            assertFalse(PhotoSupport.hasUsableCutout(image));
            image.eraseColor(Color.TRANSPARENT);
            image.setPixel(60,40,Color.WHITE);
            assertTrue(PhotoSupport.hasUsableCutout(image));
            image.setHasAlpha(false);
            assertFalse(PhotoSupport.hasUsableCutout(image));
        }finally{image.recycle();}
    }

    @Test public void unsuitablePhotosAndProcessingErrorsOfferRetryWithoutSaving() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        final String original;
        try{original=PhotoSupport.encodeArtwork(bitmap);}finally{bitmap.recycle();}
        AtomicReference<String> saved=new AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger retries=new java.util.concurrent.atomic.AtomicInteger();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            int expectedRetries=0;
            for(PhotoSupport.Rejection reason:PhotoSupport.Rejection.values()){
                ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,
                    source->{throw new PhotoSupport.UnsuitablePhoto(reason);},retries::incrementAndGet));
                await("Другое фото",true);
                onView(withText(reason.message)).inRoot(isDialog()).check(matches(isDisplayed()));
                onView(withText("Сохранить")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
                assertNull(saved.get());
                press("Другое фото");
                ins.waitForIdleSync();
                assertEquals(++expectedRetries,retries.get());
                assertNull(saved.get());
            }
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,
                source->{throw new java.io.IOException("Test failure");},retries::incrementAndGet));
            await("Другое фото",true);
            onView(withText("Не удалось обработать фото. Попробуйте ещё раз или выберите другое."))
                .inRoot(isDialog()).check(matches(isDisplayed()));
            press("Отмена");
            ins.waitForIdleSync();
            assertEquals(expectedRetries,retries.get());
            assertNull(saved.get());
        }finally{
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    @Test public void previewRequiresConsentAndCanReturnToOriginal() throws Exception {
        exercise(false);
    }
    @Test public void failedProcessorKeepsOriginalAvailable() throws Exception {
        exercise(true);
    }

    @Test public void cancelledQueuedPhotoDoesNotStartConcurrentInference() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        final String original;
        try{original=PhotoSupport.encodeArtwork(bitmap);}finally{bitmap.recycle();}
        java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger cancelledCalls=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger thirdCalls=new java.util.concurrent.atomic.AtomicInteger();
        AtomicReference<String> saved=new AtomicReference<>();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,source->{
                started.countDown();
                release.await(15,java.util.concurrent.TimeUnit.SECONDS);
                return null;
            }));
            assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));
            press("Отмена");
            ins.waitForIdleSync();
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,source->{
                cancelledCalls.incrementAndGet();
                return null;
            }));
            press("Отмена");
            ins.waitForIdleSync();
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,source->{
                thirdCalls.incrementAndGet();
                return null;
            }));
            assertEquals(0,cancelledCalls.get());
            assertEquals(0,thirdCalls.get());
            assertNull(saved.get());
            release.countDown();
            await("Сохранить",true);
            press("Сохранить");
            assertEquals(original,saved.get());
            assertEquals(0,cancelledCalls.get());
            assertEquals(1,thirdCalls.get());
        }finally{
            release.countDown();
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    @Test public void unavailableProcessorDoesNotBypassCarImportValidation() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        final String original;
        try{original=PhotoSupport.encodeArtwork(bitmap);}finally{bitmap.recycle();}
        AtomicReference<String> saved=new AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger retries=new java.util.concurrent.atomic.AtomicInteger();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,
                null,retries::incrementAndGet));
            await("Другое фото",true);
            onView(withText("Проверка фото временно недоступна. Попробуйте ещё раз или выберите другое."))
                .inRoot(isDialog()).check(matches(isDisplayed()));
            onView(withText("Сохранить")).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist());
            assertNull(saved.get());
            press("Другое фото");
            ins.waitForIdleSync();
            assertEquals(1,retries.get());
            assertNull(saved.get());
        }finally{
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    @Test public void garageRejectsUnvalidatedCutoutAndNeverOffersOriginal() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        final String original;
        try{original=PhotoSupport.encodeArtwork(bitmap);}finally{bitmap.recycle();}
        AtomicReference<String> saved=new AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.runOnMainSync(()->PhotoSupport.confirmValidatedPersonalPhoto(activity,original,saved::set,
                    source->{calls.incrementAndGet();return source;},()->{}));
            await("Другое фото",true);
            assertEquals(0,calls.get());
            assertNull(saved.get());
            press("Отмена");
            ins.waitForIdleSync();
            PhotoSupport.ValidatedBackgroundRemover processor=new PhotoSupport.ValidatedBackgroundRemover(){
                public void validate(Bitmap source) throws Exception {
                    throw new PhotoSupport.UnsuitablePhoto(PhotoSupport.Rejection.PRIVATE_DATA);
                }
                public Bitmap remove(Bitmap source){calls.incrementAndGet();return source;}
            };
            ins.runOnMainSync(()->PhotoSupport.confirmValidatedPersonalPhoto(activity,original,saved::set,processor,()->{}));
            await("Другое фото",true);
            onView(withText(PhotoSupport.Rejection.PRIVATE_DATA.message)).inRoot(isDialog()).check(matches(isDisplayed()));
            assertEquals(0,calls.get());
            assertNull(saved.get());
            press("Отмена");
            ins.waitForIdleSync();
            PhotoSupport.ValidatedBackgroundRemover valid=new PhotoSupport.ValidatedBackgroundRemover(){
                public void validate(Bitmap source){calls.incrementAndGet();}
                public Bitmap remove(Bitmap source){
                    Bitmap output=Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
                    android.graphics.Paint paint=new android.graphics.Paint();
                    paint.setColor(Color.WHITE);
                    new android.graphics.Canvas(output).drawRect(30,20,90,60,paint);
                    return output;
                }
            };
            ins.runOnMainSync(()->PhotoSupport.confirmValidatedPersonalPhoto(activity,original,saved::set,valid,()->{}));
            await("Сохранить",true);
            onView(withText("Исходное фото")).inRoot(isDialog()).check(matches(
                    androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
                    androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE)));
            press("Сохранить");
            assertEquals(1,calls.get());
            assertNotNull(saved.get());
            assertNotEquals(original,saved.get());
        }finally{
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    @Test public void unavailableProcessorOffersOnlyOriginalWithoutManualSetup() throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.WHITE);
        final String original;
        try{original=PhotoSupport.encodeArtwork(bitmap);}finally{bitmap.recycle();}
        AtomicReference<String> saved=new AtomicReference<>();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,null));
            await("Сохранить",true);
            onView(withText("Используем исходное фото")).inRoot(isDialog()).check(matches(isDisplayed()));
            assertNull(saved.get());
            press("Отмена");
            assertNull(saved.get());
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,original,saved::set,null));
            await("Сохранить",true);
            press("Сохранить");
            assertEquals(original,saved.get());
        }finally{
            ins.runOnMainSync(activity::finish);
            ins.waitForIdleSync();
        }
    }

    private void exercise(boolean fail) throws Exception {
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context context=ins.getTargetContext();
        Bitmap original=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888);
        original.eraseColor(Color.WHITE);
        final String encoded;
        try{encoded=PhotoSupport.encodeArtwork(original);}finally{original.recycle();}
        AtomicReference<String> saved=new AtomicReference<>();
        MainActivity activity=(MainActivity)ins.startActivitySync(new Intent(context,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,encoded,saved::set,source->{
                if(fail)throw new java.io.IOException("Test failure");
                Bitmap output=Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
                output.eraseColor(Color.TRANSPARENT);
                android.graphics.Paint paint=new android.graphics.Paint();
                paint.setColor(Color.WHITE);
                new android.graphics.Canvas(output).drawRect(30,20,90,60,paint);
                return output;
            }));
            await("Сохранить",true);
            assertNull(saved.get());
            if(fail){
                press("Сохранить");
                assertEquals(encoded,saved.get());
            }else{
                press("Исходное фото");
                assertEquals(encoded,saved.get());
                saved.set(null);
                ins.runOnMainSync(()->PhotoSupport.confirmPersonalPhoto(activity,encoded,saved::set,source->{
                    Bitmap output=Bitmap.createBitmap(source.getWidth(),source.getHeight(),Bitmap.Config.ARGB_8888);
                    android.graphics.Paint paint=new android.graphics.Paint();
                    paint.setColor(Color.WHITE);
                    new android.graphics.Canvas(output).drawRect(30,20,90,60,paint);
                    return output;
                }));
                await("Сохранить",true);
                assertNull(saved.get());
                press("Сохранить");
                assertNotNull(saved.get());
                assertNotEquals(encoded,saved.get());
                Bitmap result=PhotoSupport.bitmap(new JSONObject().put(PhotoSupport.KEY,saved.get()));
                assertNotNull(result);
                try{
                    assertEquals(0,Color.alpha(result.getPixel(0,0)));
                    assertEquals(255,Color.alpha(result.getPixel(60,40)));
                }finally{result.recycle();}
            }
        }finally{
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
