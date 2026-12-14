package ru.ant16300.moeavto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Offline page-by-page preview, with bounded bitmap memory and no persistent plaintext copy. */
final class RepairPdfViewer {
    private RepairPdfViewer() {}
    private static final int EDGE = 1440;

    static final class Rendered {
        final Bitmap image;
        final int count;
        Rendered(Bitmap image,int count){this.image=image;this.count=count;}
    }

    static Rendered render(Context context,byte[] bytes,int index) throws IOException {
        File temporary=File.createTempFile("repair-pdf-",".tmp",context.getCacheDir());
        try {
            try(FileOutputStream output=new FileOutputStream(temporary)){output.write(bytes);}
            ParcelFileDescriptor fd=ParcelFileDescriptor.open(temporary,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try {renderer=new PdfRenderer(fd);}
            catch(IOException|RuntimeException error){fd.close();throw error;}
            // The open descriptor keeps the file readable after unlinking it.
            temporary.delete();
            try(PdfRenderer pdf=renderer){
                int count=pdf.getPageCount();
                if(index<0||index>=count)throw new IOException("Invalid PDF page");
                try(PdfRenderer.Page page=pdf.openPage(index)){
                    int width=page.getWidth(),height=page.getHeight();
                    if(width<=0||height<=0)throw new IOException("Invalid page size");
                    double factor=(double)EDGE/Math.max(width,height);
                    Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)Math.round(width*factor)),
                            Math.max(1,(int)Math.round(height*factor)),Bitmap.Config.ARGB_8888);
                    try {
                        bitmap.eraseColor(Color.WHITE);
                        page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        return new Rendered(bitmap,count);
                    }catch(RuntimeException error){bitmap.recycle();throw error;}
                }
            }
        }finally{if(temporary.exists()&&!temporary.delete())android.util.Log.w("MoeAvto","Temporary PDF cleanup failed");}
    }

    static void checkReadable(Context context,byte[] bytes) throws IOException {
        Rendered result=render(context,bytes,0);
        result.image.recycle();
    }

    static void show(Activity activity,JSONObject attachment) {
        final byte[] bytes;
        try{bytes=RepairAttachment.decode(attachment);}
        catch(org.json.JSONException error){Toast.makeText(activity,"PDF повреждён",Toast.LENGTH_LONG).show();return;}
        LinearLayout layout=new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        TextView status=new TextView(activity);
        status.setText("Открытие документа…");
        layout.addView(status);
        ImageView image=new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int height=(int)(activity.getResources().getDisplayMetrics().heightPixels*0.52);
        layout.addView(image,new LinearLayout.LayoutParams(-1,height));
        LinearLayout navigation=new LinearLayout(activity);
        Button prev=new Button(activity), next=new Button(activity);
        prev.setText("Назад");next.setText("Далее");
        navigation.addView(prev,new LinearLayout.LayoutParams(0,-2,1));
        navigation.addView(next,new LinearLayout.LayoutParams(0,-2,1));
        layout.addView(navigation);
        AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(attachment.optString("title"))
                .setView(layout).setPositiveButton("Закрыть",null).create();
        class Viewer {
            int index=0;
            Bitmap displayed;
            void load(int target){
                prev.setEnabled(false);next.setEnabled(false);
                boolean queued=PhotoSupport.enqueuePhotoTask(()->{
                    Rendered rendered=null;
                    try{rendered=render(activity.getApplicationContext(),bytes,target);}
                    catch(IOException|RuntimeException error){}
                    final Rendered page=rendered;
                    activity.runOnUiThread(()->{
                        if(!dialog.isShowing()||activity.isDestroyed()){
                            if(page!=null)page.image.recycle();return;
                        }
                        if(page==null){status.setText("Не удалось открыть страницу");prev.setEnabled(index>0);return;}
                        Bitmap old=displayed;
                        displayed=page.image;image.setImageBitmap(displayed);
                        if(old!=null)old.recycle();
                        index=target;status.setText("Страница "+(index+1)+" из "+page.count);
                        prev.setEnabled(index>0);next.setEnabled(index+1<page.count);
                    });
                });
                if(!queued){status.setText("Обработка файла занята. Откройте документ ещё раз.");}
            }
        }
        Viewer viewer=new Viewer();
        prev.setOnClickListener(v->viewer.load(viewer.index-1));
        next.setOnClickListener(v->viewer.load(viewer.index+1));
        dialog.setOnDismissListener(d->{image.setImageDrawable(null);if(viewer.displayed!=null)viewer.displayed.recycle();viewer.displayed=null;});
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        viewer.load(0);
    }
}
