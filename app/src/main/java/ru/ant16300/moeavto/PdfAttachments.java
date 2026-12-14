package ru.ant16300.moeavto;

import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

final class PdfAttachments {
    static final int MAX_FILE=4*1024*1024, MAX_TOTAL=8*1024*1024;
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
    static byte[] read(InputStream input)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[32768];int count;
        while((count=input.read(buffer))!=-1){
            if(count==0)continue;
            if(out.size()>MAX_FILE-count)throw new IOException("PDF too large");
            out.write(buffer,0,count);
        }
        byte[] result=out.toByteArray();checkPdf(result);return result;
    }
    static void checkPdf(byte[] bytes)throws IOException{
        if(bytes.length<10||bytes.length>MAX_FILE||!new String(bytes,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))
            throw new IOException("Not PDF");
        String tail=new String(bytes,Math.max(0,bytes.length-2048),Math.min(2048,bytes.length),StandardCharsets.ISO_8859_1);
        if(!tail.contains("%%EOF"))throw new IOException("Incomplete PDF");
    }
    private static String hash(byte[] bytes){
        try{
            byte[] sum=MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder result=new StringBuilder(64);
            for(byte b:sum)result.append(String.format(Locale.ROOT,"%02x",b&255));
            return result.toString();
        }catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    static JSONArray encode(String car,String event,String name,byte[] data)throws IOException,JSONException{
        checkPdf(data);
        if(car.isEmpty()||event.isEmpty())throw new IOException("Missing target");
        String id=UUID.randomUUID().toString(), digest=hash(data);
        JSONArray result=new JSONArray();
        for(int offset=0,part=0;offset<data.length;offset+=CHUNK,part++){
            int length=Math.min(CHUNK,data.length-offset);
            result.put(new JSONObject().put("kind","pdfChunk").put("id",UUID.randomUUID().toString())
                .put("car",car).put("eventId",event).put("attachmentId",id).put("title",safeName(name))
                .put("part",part).put("size",data.length).put("sha256",digest)
                .put("data",Base64.encodeToString(data,offset,length,Base64.NO_WRAP)));
        }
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
    static long total(JSONArray notes){
        long sum=0;
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(isChunk(n)&&n.optInt("part",-1)==0)sum+=Math.max(0,n.optInt("size",0));
        }
        return sum;
    }
    static byte[] decode(JSONArray parts)throws IOException,JSONException{
        if(parts.length()==0)throw new IOException("No PDF chunks");
        JSONObject first=parts.getJSONObject(0);
        int size=first.getInt("size");
        if(size<10||size>MAX_FILE||parts.length()!=(size+CHUNK-1)/CHUNK)throw new IOException("Invalid PDF size");
        byte[] result=new byte[size];boolean[] found=new boolean[parts.length()];
        for(int i=0;i<parts.length();i++){
            JSONObject n=parts.getJSONObject(i);
            int part=n.getInt("part");
            if(!isChunk(n)||part<0||part>=found.length||found[part]||n.getInt("size")!=size
                ||!first.getString("attachmentId").equals(n.getString("attachmentId"))
                ||!first.getString("eventId").equals(n.getString("eventId"))
                ||!first.getString("car").equals(n.getString("car"))
                ||!first.getString("title").equals(n.getString("title"))
                ||!first.getString("sha256").equals(n.getString("sha256")))throw new IOException("Invalid PDF chunk");
            String encoded=n.getString("data");
            if(encoded.length()>((CHUNK+2)/3)*4)throw new IOException("Oversized PDF chunk");
            byte[] bytes;
            try{bytes=Base64.decode(encoded,Base64.NO_WRAP);}catch(IllegalArgumentException ex){throw new IOException("Invalid PDF encoding",ex);}
            int offset=part*CHUNK,expected=Math.min(CHUNK,size-offset);
            if(bytes.length!=expected)throw new IOException("Invalid PDF chunk length");
            System.arraycopy(bytes,0,result,offset,expected);found[part]=true;
        }
        checkPdf(result);
        if(!hash(result).equals(first.getString("sha256")))throw new IOException("PDF checksum mismatch");
        return result;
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
        long size=0;
        for(int i=0;i<notes.length();i++){
            JSONObject n=notes.optJSONObject(i);
            if(!isChunk(n))continue;
            String id=n.getString("attachmentId");
            if(id.isEmpty()||target(events,n.getString("car"),n.getString("eventId"))==null)
                throw new JSONException("Orphan PDF attachment");
            JSONArray group=groups.get(id);
            if(group==null){
                int bytes=n.getInt("size");
                if(bytes<10||bytes>MAX_FILE||(size+=bytes)>MAX_TOTAL)throw new JSONException("PDF storage limit exceeded");
                group=new JSONArray();groups.put(id,group);
            }
            group.put(n);
        }
        for(JSONArray group:groups.values()){
            try{decode(group);}catch(IOException error){throw new JSONException("Invalid PDF attachment: "+error.getMessage());}
        }
    }
}
