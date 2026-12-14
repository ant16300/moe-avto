package ru.ant16300.moeavto;

import org.json.*;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class PdfAttachmentsTest {
 @Test public void chunkedPdfSurvivesEncryptedBackupAndScopedDelete()throws Exception{
    byte[] data=new byte[600000];
    byte[] header="%PDF-1.4\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    byte[] footer="\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    System.arraycopy(header,0,data,0,header.length);
    System.arraycopy(footer,0,data,data.length-footer.length,footer.length);
    JSONArray first=PdfAttachments.encode("a","e","../чек.pdf",data);
    JSONArray second=PdfAttachments.encode("a","f","заказ.pdf",data);
    assertTrue(first.length()>1);
    JSONArray notes=new JSONArray();
    for(JSONArray group:new JSONArray[]{first,second})for(int i=0;i<group.length();i++)notes.put(group.getJSONObject(i));
    JSONArray cars=new JSONArray().put(new JSONObject().put("id","a").put("name","Test").put("km",100));
    JSONArray events=new JSONArray();
    for(String id:new String[]{"e","f"})events.put(new JSONObject().put("id",id).put("car","a")
        .put("type","Ремонт").put("time",1000).put("km",100).put("cost",50));
    GarageStore.Snapshot snapshot=new GarageStore.Snapshot(cars,events,0,"dark",notes);
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    BackupArchive.write(out,snapshot,"test-password".toCharArray());
    GarageStore.Snapshot restored=BackupArchive.read(new ByteArrayInputStream(out.toByteArray()),"test-password".toCharArray());
    JSONObject head=PdfAttachments.list(restored.notebook,"a","e").get(0);
    assertArrayEquals(data,PdfAttachments.decode(PdfAttachments.parts(restored.notebook,"a","e",head.getString("attachmentId"))));
    PdfAttachments.removeForEvent(restored.notebook,"a","e");
    assertTrue(PdfAttachments.list(restored.notebook,"a","e").isEmpty());
    assertEquals(1,PdfAttachments.list(restored.notebook,"a","f").size());
    PdfAttachments.validate(events,restored.notebook);
    restored.notebook.getJSONObject(0).put("data","AAAA");
    try{PdfAttachments.validate(events,restored.notebook);fail("Corrupt chunk accepted");}
    catch(JSONException expected){}
 }
 @Test public void streamsLargerPdfWithoutPreviousEightMegabyteQuota()throws Exception{
    final int size=12*1024*1024;
    byte[] head="%PDF-1.4\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    byte[] tail="\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    InputStream source=new InputStream(){
        int offset;
        @Override public int read(){
            if(offset>=size)return -1;
            int at=offset++;
            return (at<head.length?head[at]:at>=size-tail.length?tail[at-(size-tail.length)]:0)&255;
        }
        @Override public int read(byte[] b,int off,int len){
            if(offset>=size)return -1;
            int count=Math.min(len,size-offset);
            java.util.Arrays.fill(b,off,off+count,(byte)0);
            for(int i=0;i<count;i++){
                int at=offset+i;
                if(at<head.length)b[off+i]=head[at];
                else if(at>=size-tail.length)b[off+i]=tail[at-(size-tail.length)];
            }
            offset+=count;return count;
        }
    };
    JSONArray chunks=PdfAttachments.encode("a","e","large.pdf",source);
    assertEquals(size,chunks.getJSONObject(0).getInt("size"));
    final long[] written={0};
    PdfAttachments.decodeTo(chunks,new OutputStream(){
        @Override public void write(int value){written[0]++;}
        @Override public void write(byte[] b,int off,int len){written[0]+=len;}
    });
    assertEquals(size,written[0]);
    JSONArray cars=new JSONArray().put(new JSONObject().put("id","a").put("name","Test").put("km",100));
    JSONArray events=new JSONArray().put(new JSONObject().put("id","e").put("car","a")
        .put("type","Ремонт").put("time",1000).put("km",100).put("cost",50));
    PdfAttachments.validate(events,chunks);
    // Capacity is derived from the archive and existing records, not MAX_TOTAL.
    GarageStore.Snapshot snapshot=new GarageStore.Snapshot(cars,events,0,"dark",new JSONArray());
    if(Runtime.getRuntime().maxMemory()/4>20L*1024*1024)
        BackupArchive.ensureRoomForAttachments(snapshot,chunks);
 }
 @Test public void rejectsWrongFileAndOversize()throws Exception{
    for(byte[] bytes:new byte[][]{"not pdf".getBytes(),"%PDF-1.4 incomplete".getBytes()}){
        try{PdfAttachments.read(new ByteArrayInputStream(bytes));fail("Invalid PDF accepted");}
        catch(IOException expected){}
    }
    InputStream oversized=new InputStream(){
        int left=PdfAttachments.MAX_FILE+1;
        @Override public int read(){return left-- >0?0:-1;}
        @Override public int read(byte[] b,int off,int len){
            if(left<=0)return -1;int n=Math.min(left,len);left-=n;return n;
        }
    };
    try{PdfAttachments.encode("a","e","large.pdf",oversized);fail("Oversized PDF accepted");}
    catch(IOException expected){}
 }
}
