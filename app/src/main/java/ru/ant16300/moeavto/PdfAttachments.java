package ru.ant16300.moeavto;

import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

final class PdfAttachments {
    static final int MAX_FILE=20*1024*1024;
    private static final int CHUNK=192*1024;
    private PdfAttachments(){}
    static boolean isChunk(JSONObject n){return n!=null&&"pdfChunk".equals(n.optString("kind"));}
    static boolean belongs(JSONObject n,String car,String event){
        return isChunk(n)&&car.equals(n.optString("car"))&&event.equals(n.optString("eventId"));
    }
    static String safeName(String value){
        String name=value==null?"":value.replaceAll("[\\p{Cntrl}/\\\\]","_").trim();
        if(name.toLowerCase(Locale.ROOT).endsWith(".pdf"))name=name.substring(0,name.length()-4);
        if(name.length()>100)name=name.substring(0,100);
        return (name.isEmpty()?"Документ":name)+".pdf";
    }
    private static MessageDigest digest(){
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private static String hex(byte[] sum){
        StringBuilder result=new StringBuilder(64);
        for(byte b:sum)result.append(String.format(Locale.ROOT,"%02x",b&255));
        return result.toString();
    }
    // Validate header and trailing EOF marker without allocating the whole file.
    private static final class PdfCheck {
        final byte[] head=new byte[5],tail=new byte[2048];
        int size;
        final MessageDigest digest=PdfAttachments.digest();
        void add(byte[] bytes,int count)throws IOException{
            if(count<0||size>MAX_FILE-count)throw new IOException("PDF too large");
            if(size<head.length)System.arraycopy(bytes,0,head,size,Math.min(count,head.length-size));
            if(count>=tail.length)System.arraycopy(bytes,count-tail.length,tail,0,tail.length);
            else {
                int previous=Math.min(size,tail.length-count);
                System.arraycopy(tail,Math.min(size,tail.length)-previous,tail,0,previous);
                System.arraycopy(bytes,0,tail,previous,count);
            }
            digest.update(bytes,0,count);size+=count;
        }
        String finish()throws IOException{
            if(size<10||!new String(head,StandardCharsets.US_ASCII).equals("%PDF-"))
                throw new IOException("Not PDF");
            if(!new String(tail,0,Math.min(size,tail.length),StandardCharsets.ISO_8859_1).contains("%%EOF"))
                throw new IOException("Incomplete PDF");
            return hex(digest.digest());
        }
    }
    static byte[] read(InputStream input)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        PdfCheck check=new PdfCheck();
        byte[] buffer=new byte[32768];int count;
        while((count=input.read(buffer))!=-1){
            if(count==0)continue;
            check.add(buffer,count);out.write(buffer,0,count);
        }
        check.finish();return out.toByteArray();
    }
    static JSONArray encode(String car,String event,String name,byte[] data)throws IOException,JSONException{
        return encode(car,event,name,new ByteArrayInputStream(data));
    }
    // Only one raw chunk is held at a time; JSON chunks are kept for the
    // existing transactional garage store and encrypted backup format.
    static JSONArray encode(String car,String event,String name,InputStream input)throws IOException,JSONException{
        if(car.isEmpty()||event.isEmpty())throw new IOException("Missing target");
        String id=UUID.randomUUID().toString();
        JSONArray result=new JSONArray();PdfCheck check=new PdfCheck();
        byte[] buffer=new byte[CHUNK];int part=0;
        while(true){
            int count=0;
            while(count<buffer.length){
                int n=input.read(buffer,count,buffer.length-count);
                if(n<0)break;
                if(n==0){int value=input.read();if(value<0)break;buffer[count++]=(byte)value;}
                else count+=n;
            }
            if(count==0)break;
            check.add(buffer,count);
            result.put(new JSONObject().put("kind","pdfChunk").put("id",UUID.randomUUID().toString())
                .put("car",car).put("eventId",event).put("attachmentId",id).put("title",safeName(name))
                .put("part",part++).put("data",Base64.encodeToString(buffer,0,count,Base64.NO_WRAP)));
            if(count<buffer.length)break;
        }
        String digest=check.finish();
        for(int i=0;i<result.length();i++)result.getJSONObject(i).put("size",check.size).put("sha256",digest);
        return result;
    }
    static List<JSONObject> list(JSONArray notes,String car,String event){
        List<JSONObject> result=new ArrayList<>();
        if(event.isEmpty())return result;
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(belongs(n,car,event)&&n.optInt("part",-1)==0)result.add(n);
        }
        return result;
    }
    static byte[] decode(JSONArray parts)throws IOException,JSONException{
        ByteArrayOutputStream output=new ByteArrayOutputStream();
        decodeTo(parts,output);
        return output.toByteArray();
    }
    static void decodeTo(JSONArray parts,OutputStream output)throws IOException,JSONException{
        if(parts.length()==0)throw new IOException("No PDF chunks");
        JSONObject first=parts.getJSONObject(0);
        int size=first.getInt("size");
        if(size<10||size>MAX_FILE||parts.length()!=(size+CHUNK-1)/CHUNK)throw new IOException("Invalid PDF size");
        JSONObject[] ordered=new JSONObject[parts.length()];
        for(int i=0;i<parts.length();i++){
            JSONObject n=parts.getJSONObject(i);
            int part=n.getInt("part");
            if(!isChunk(n)||part<0||part>=ordered.length||ordered[part]!=null||n.getInt("size")!=size
                ||!first.getString("attachmentId").equals(n.getString("attachmentId"))
                ||!first.getString("eventId").equals(n.getString("eventId"))
                ||!first.getString("car").equals(n.getString("car"))
                ||!first.getString("title").equals(n.getString("title"))
                ||!first.getString("sha256").equals(n.getString("sha256")))throw new IOException("Invalid PDF chunk");
            ordered[part]=n;
        }
        PdfCheck check=new PdfCheck();
        for(int part=0;part<ordered.length;part++){
            String encoded=ordered[part].getString("data");
            if(encoded.length()>((CHUNK+2)/3)*4)throw new IOException("Oversized PDF chunk");
            byte[] bytes;
            try{bytes=Base64.decode(encoded,Base64.NO_WRAP);}catch(IllegalArgumentException ex){throw new IOException("Invalid PDF encoding",ex);}
            int expected=Math.min(CHUNK,size-part*CHUNK);
            if(bytes.length!=expected)throw new IOException("Invalid PDF chunk length");
            check.add(bytes,bytes.length);
            if(output!=null)output.write(bytes);
        }
        if(!check.finish().equals(first.getString("sha256")))throw new IOException("PDF checksum mismatch");
    }
    static JSONArray parts(JSONArray notes,String car,String event,String attachment){
        JSONArray result=new JSONArray();
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(belongs(n,car,event)&&attachment.equals(n.optString("attachmentId")))result.put(n);
        }
        return result;
    }
    static void remove(JSONArray notes,String car,String event,String attachment){
        for(int i=notes.length()-1;i>=0;i--){
            JSONObject n=notes.optJSONObject(i);
            if(belongs(n,car,event)&&(attachment==null||attachment.equals(n.optString("attachmentId"))))notes.remove(i);
        }
    }
    static void removeForEvent(JSONArray notes,String car,String event){
        if(!event.isEmpty())remove(notes,car,event,null);
    }
    static JSONObject target(JSONArray events,String car,String event){
        if(event.isEmpty())return null;
        for(int i=0;i<events.length();i++){
            JSONObject e=events.optJSONObject(i);
            if(e!=null&&car.equals(e.optString("car"))&&event.equals(e.optString("id"))&&!MileageRules.isReading(e))return e;
        }
        return null;
    }
    // Validate all associations and checksums before restoring any garage data.
    static void validate(JSONArray events,JSONArray notes)throws JSONException{
        Map<String,JSONArray> groups=new HashMap<>();
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(!isChunk(n))continue;
            String id=n.getString("attachmentId");
            if(id.isEmpty()||target(events,n.getString("car"),n.getString("eventId"))==null)
                throw new JSONException("Orphan PDF attachment");
            JSONArray group=groups.get(id);
            if(group==null){
                int bytes=n.getInt("size");
                if(bytes<10||bytes>MAX_FILE)throw new JSONException("PDF storage limit exceeded");
                group=new JSONArray();groups.put(id,group);
            }
            group.put(n);
        }
        for(JSONArray group:groups.values()){
            try{decodeTo(group,null);}catch(IOException error){throw new JSONException("Invalid PDF attachment: "+error.getMessage());}
        }
    }
}
