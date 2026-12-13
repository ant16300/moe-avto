package ru.ant16300.moeavto;

import android.content.Context;
import android.graphics.Bitmap;
import ai.onnxruntime.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.Locale;

final class PilotBackgroundRemover implements PhotoSupport.BackgroundRemover {
    private final Context context;
    PilotBackgroundRemover(Context context){this.context=context.getApplicationContext();}
    @Override public Bitmap remove(Bitmap source) throws Exception {
        byte[] model;
        try(InputStream in=context.getAssets().open("segmentation/u2netp.onnx");
            ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            for(int n;(n=in.read(buf))!=-1;){
                if(out.size()+n>6000000)throw new IOException("Model too large");
                out.write(buf,0,n);
            }
            model=out.toByteArray();
        }
        StringBuilder digest=new StringBuilder();
        for(byte b:MessageDigest.getInstance("SHA-256").digest(model))
            digest.append(String.format(Locale.ROOT,"%02x",b&255));
        if(!"309c8469258dda742793dce0ebea8e6dd393174f89934733ecc8b14c76f4ddd8".contentEquals(digest))
            throw new IOException("Model integrity check failed");
        OrtEnvironment env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            try(OrtSession session=env.createSession(model,options);
                OnnxTensor tensor=OnnxTensor.createTensor(env,PersonalPhotoMask.input(source),new long[]{1,3,320,320})){
                String input=session.getInputNames().iterator().next();
                String output=session.getOutputNames().iterator().next();
                try(OrtSession.Result result=session.run(Collections.singletonMap(input,tensor),Collections.singleton(output))){
                    Object value=result.get(0).getValue();
                    if(!(value instanceof float[][][][]))throw new IOException("Invalid output type");
                    float[][][][] raw=(float[][][][])value;
                    if(raw.length!=1||raw[0].length!=1||raw[0][0].length!=320)throw new IOException("Invalid output dimensions");
                    float[] mask=new float[320*320];
                    for(int y=0;y<320;y++){
                        if(raw[0][0][y].length!=320)throw new IOException("Invalid mask row");
                        System.arraycopy(raw[0][0][y],0,mask,y*320,320);
                    }
                    return PersonalPhotoMask.apply(source,mask);
                }
            }
        }
    }
}
