package ru.ant16300.moeavto;

import android.content.Context;
import android.util.Base64;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Test-only copy of an earlier bundled photo; never read from production assets. */
final class LegacyPhotoFixture {
    private LegacyPhotoFixture(){}
    private static String read(String name) throws Exception {
        Context test=InstrumentationRegistry.getInstrumentation().getContext();
        try(InputStream in=test.getAssets().open("legacy-photo/"+name);
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;){
                if(out.size()+n>500000)throw new IllegalStateException("Oversized legacy fixture");
                out.write(buf,0,n);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    static JSONObject credit() throws Exception {
        return new JSONObject(read("credit.json"));
    }
    static String encoded() throws Exception {
        byte[] bytes=Base64.decode(read("photo.b64"),Base64.DEFAULT);
        StringBuilder hash=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))
            hash.append(String.format(Locale.ROOT,"%02x",b&255));
        if(!hash.toString().equals(credit().getString("sha256")))
            throw new IllegalStateException("Legacy fixture hash mismatch");
        return Base64.encodeToString(bytes,Base64.NO_WRAP);
    }
}
