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
 @Test public void rejectsWrongFileAndOversize()throws Exception{
    for(byte[] bytes:new byte[][]{"not pdf".getBytes(),"%PDF-1.4 incomplete".getBytes(),new byte[PdfAttachments.MAX_FILE+1]}){
        try{PdfAttachments.read(new ByteArrayInputStream(bytes));fail("Invalid PDF accepted");}
        catch(IOException expected){}
    }
 }
}
