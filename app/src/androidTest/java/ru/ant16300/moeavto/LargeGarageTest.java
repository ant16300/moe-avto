package ru.ant16300.moeavto;

import android.content.Context;
import android.os.SystemClock;
import org.json.*;
import org.junit.Test;
import java.io.*;
import java.util.UUID;
import static org.junit.Assert.*;
import androidx.test.platform.app.InstrumentationRegistry;

public final class LargeGarageTest {
 @Test public void realLargePdfSurvivesSqliteAndBackupWithoutLoadingIntoReminders()throws Exception{
    Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    String key="large-garage-"+UUID.randomUUID();
    File pdf=File.createTempFile("large-fixture-",".pdf",context.getCacheDir());
    File archive=File.createTempFile("large-backup-",".moeavto",context.getCacheDir());
    try {
      // A structurally valid one-page PDF with an uncompressed content stream.
      // No personal content. Xref offsets are generated rather than assumed.
      try(RandomAccessFile out=new RandomAccessFile(pdf,"rw")){
        out.writeBytes("%PDF-1.4\n");
        long[] offsets=new long[5];
        String[] objects={"","<< /Type /Catalog /Pages 2 0 R >>","<< /Type /Pages /Kids [3 0 R] /Count 1 >>","<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << >> >>"};
        for(int i=1;i<=3;i++){offsets[i]=out.getFilePointer();out.writeBytes(i+" 0 obj\n"+objects[i]+"\nendobj\n");}
        int length=12*1024*1024;
        offsets[4]=out.getFilePointer();out.writeBytes("4 0 obj\n<< /Length "+length+" >>\nstream\n");
        byte[] blank=new byte[32768];java.util.Arrays.fill(blank,(byte)' ');
        for(int i=0;i<length;i+=blank.length)out.write(blank,0,Math.min(blank.length,length-i));
        out.writeBytes("\nendstream\nendobj\n");
        long xref=out.getFilePointer();out.writeBytes("xref\n0 5\n0000000000 65535 f \n");
        for(int i=1;i<=4;i++)out.writeBytes(String.format(java.util.Locale.ROOT,"%010d 00000 n \n",offsets[i]));
        out.writeBytes("trailer\n<< /Size 5 /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");
      }
      try(android.graphics.pdf.PdfRenderer renderer=new android.graphics.pdf.PdfRenderer(
          android.os.ParcelFileDescriptor.open(pdf,android.os.ParcelFileDescriptor.MODE_READ_ONLY))){
        assertEquals(1,renderer.getPageCount());
      }
      JSONArray notes;
      try(InputStream input=new BufferedInputStream(new FileInputStream(pdf))){
        notes=PdfAttachments.encode("a","e","test.pdf",input);
      }
      // Restore can reorder object keys, so exercise the fallback filter too.
      JSONObject first=notes.getJSONObject(0),reordered=new JSONObject().put("id",first.getString("id"));
      java.util.Iterator<String> keys=first.keys();
      while(keys.hasNext()){String k=keys.next();if(!"id".equals(k))reordered.put(k,first.get(k));}
      notes.put(0,reordered);
      notes.put(new JSONObject().put("id","r").put("kind","reminder").put("car","a").put("title","Масло").put("km",1500));
      JSONArray cars=new JSONArray().put(new JSONObject().put("id","a").put("name","Test").put("km",1200).put("hours",50));
      JSONArray events=new JSONArray().put(new JSONObject().put("id","e").put("car","a").put("type","ТО")
          .put("cost",50).put("km",1200).put("time",1000).put("description","Original service"));
      GarageStore.Snapshot fixture=new GarageStore.Snapshot(cars,events,0,"dark",notes);
      try(GarageStore store=new GarageStore(context,key,key)){
        long start=SystemClock.elapsedRealtime();store.save(fixture);long save=SystemClock.elapsedRealtime()-start;
        start=SystemClock.elapsedRealtime();GarageStore.Snapshot reminder=store.loadForReminders();
        long reminderMs=SystemClock.elapsedRealtime()-start;
        assertEquals(1,reminder.notebook.length());
        assertEquals("r",reminder.notebook.getJSONObject(0).getString("id"));
        assertEquals(1200,reminder.cars.getJSONObject(0).getInt("km"));
        assertEquals(50,reminder.cars.getJSONObject(0).getInt("hours"));
        assertEquals(1000,reminder.events.getJSONObject(0).getLong("time"));
        assertFalse(reminder.events.getJSONObject(0).has("description"));
        start=SystemClock.elapsedRealtime();GarageStore.Snapshot full=store.load();long fullMs=SystemClock.elapsedRealtime()-start;
        assertEquals(notes.length(),full.notebook.length());
        PdfAttachments.validate(full.events,full.notebook);
        start=SystemClock.elapsedRealtime();
        try(OutputStream output=new BufferedOutputStream(new FileOutputStream(archive))){
          BackupArchive.write(output,full,"test-password".toCharArray());
        }
        long backup=SystemClock.elapsedRealtime()-start;
        full=null;
        start=SystemClock.elapsedRealtime();
        GarageStore.Snapshot restored;
        try(InputStream input=new BufferedInputStream(new FileInputStream(archive))){
          restored=BackupArchive.read(input,"test-password".toCharArray());
        }
        long restore=SystemClock.elapsedRealtime()-start;
        JSONObject head=PdfAttachments.list(restored.notebook,"a","e").get(0);
        assertEquals(pdf.length(),head.getLong("size"));
        assertEquals("Original service",restored.events.getJSONObject(0).getString("description"));
        assertEquals(notes.length(),restored.notebook.length());
        verifyPdfBytes(pdf, restored);
        android.util.Log.i("MoeAvtoPerf","large_pdf_bytes="+pdf.length()+" archive_bytes="+archive.length()
          +" save_ms="+save+" reminder_ms="+reminderMs+" full_load_ms="+fullMs+" backup_ms="+backup+" restore_ms="+restore);
        restored=null;
        // The default non-encrypted format must also preserve the actual large attachment.
        start=SystemClock.elapsedRealtime();
        try(OutputStream output=new BufferedOutputStream(new FileOutputStream(archive))){
          BackupArchive.write(output,fixture,null);
        }
        long plainWrite=SystemClock.elapsedRealtime()-start;
        try(InputStream input=new BufferedInputStream(new FileInputStream(archive))){
          assertFalse(BackupArchive.requiresPassword(input));
        }
        start=SystemClock.elapsedRealtime();
        try(InputStream input=new BufferedInputStream(new FileInputStream(archive))){
          restored=BackupArchive.read(input,null);
        }
        assertEquals(notes.length(),restored.notebook.length());
        assertEquals(fixture.cars.toString(),restored.cars.toString());
        assertEquals(fixture.events.toString(),restored.events.toString());
        assertEquals(fixture.theme,restored.theme);
        verifyPdfBytes(pdf,restored);
        android.util.Log.i("MoeAvtoPerf","plain_large_archive_bytes="+archive.length()
          +" write_ms="+plainWrite+" restore_and_verify_ms="+(SystemClock.elapsedRealtime()-start));
      }
    }finally{
      pdf.delete();archive.delete();context.deleteDatabase(key);context.deleteSharedPreferences(key);
    }
 }
 private static void verifyPdfBytes(File original, GarageStore.Snapshot restored)throws Exception{
    java.security.MessageDigest expected=java.security.MessageDigest.getInstance("SHA-256");
    try(InputStream input=new BufferedInputStream(new FileInputStream(original))){
      byte[] buffer=new byte[32768];int count;
      while((count=input.read(buffer))!=-1)expected.update(buffer,0,count);
    }
    java.security.MessageDigest actual=java.security.MessageDigest.getInstance("SHA-256");
    JSONObject head=PdfAttachments.list(restored.notebook,"a","e").get(0);
    OutputStream sink=new OutputStream(){
      @Override public void write(int ignored){}
      @Override public void write(byte[] ignored,int offset,int length){}
    };
    try(java.security.DigestOutputStream output=new java.security.DigestOutputStream(sink,actual)){
      PdfAttachments.decodeTo(PdfAttachments.parts(restored.notebook,"a","e",head.getString("attachmentId")),output);
    }
    assertArrayEquals("The recovered PDF bytes must match the source",expected.digest(),actual.digest());
 }
}
