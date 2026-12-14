package ru.ant16300.moeavto;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PhotoTaskQueueTest {
    @Test public void heavyPhotoTasksAreBoundedAndSerial() throws Exception {
        CountDownLatch started=new CountDownLatch(1);
        CountDownLatch release=new CountDownLatch(1);
        CountDownLatch completed=new CountDownLatch(1);
        AtomicBoolean firstFinished=new AtomicBoolean();
        AtomicBoolean overlap=new AtomicBoolean();
        AtomicBoolean overflowRan=new AtomicBoolean();
        assertTrue(PhotoSupport.enqueuePhotoTask(()->{
            started.countDown();
            try{release.await(10,TimeUnit.SECONDS);}
            catch(InterruptedException e){Thread.currentThread().interrupt();}
            finally{firstFinished.set(true);}
        }));
        boolean queued=false;
        try{
            assertTrue(started.await(5,TimeUnit.SECONDS));
            queued=PhotoSupport.enqueuePhotoTask(()->{
                overlap.set(!firstFinished.get());
                completed.countDown();
            });
            assertTrue(queued);
            assertFalse(PhotoSupport.enqueuePhotoTask(()->overflowRan.set(true)));
            assertEquals(1,completed.getCount());
        }finally{
            release.countDown();
            if(queued)assertTrue(completed.await(5,TimeUnit.SECONDS));
        }
        assertFalse(overlap.get());
        assertFalse(overflowRan.get());
    }
}
