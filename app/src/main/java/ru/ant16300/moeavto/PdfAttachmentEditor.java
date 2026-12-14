package ru.ant16300.moeavto;

import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import org.json.*;
import java.io.*;
import java.util.*;

final class PdfAttachmentEditor {
    private PdfAttachmentEditor(){}
    private static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    static void menu(MainActivity a,JSONObject record){
        String car=record.optString("car"),event=record.optString("id");
        List<JSONObject> list=PdfAttachments.list(a.notebook,car,event);
        List<String> options=new ArrayList<>();
        options.add("Фото чека или заказ-наряда");
        options.add("Добавить PDF");
        for(JSONObject n:list)options.add(n.optString("title"));
        new AlertDialog.Builder(a).setTitle("Вложения").setItems(options.toArray(new String[0]),(d,i)->{
            JSONObject target=PdfAttachments.target(a.events,car,event);
            if(target==null)return;
            if(i==0)a.photoActions(target,"event",a::history);
            else if(i==1)a.choosePdf(car,event);
            else actions(a,list.get(i-2));
        }).setNegativeButton("Закрыть",null).show();
    }
    private static void actions(MainActivity a,JSONObject note){
        String car=note.optString("car"),event=note.optString("eventId"),id=note.optString("attachmentId");
        new AlertDialog.Builder(a).setTitle(note.optString("title")).setItems(new String[]{"Открыть PDF","Удалить PDF"},(d,i)->{
            if(i==0)open(a,note);
            else new AlertDialog.Builder(a).setTitle("Удалить вложение?")
                .setMessage("Запись журнала и остальные вложения сохранятся.")
                .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(dialog,which)->{
                    if(a.persist(()->PdfAttachments.remove(a.notebook,car,event,id)))a.history();
                }).show();
        }).show();
    }
    static void importFile(MainActivity a,Uri uri,String car,String event){
        if(PdfAttachments.target(a.events,car,event)==null)return;
        Toast.makeText(a,"Проверяем PDF…",Toast.LENGTH_SHORT).show();
        IO.execute(()->{
            try{
                ContentResolver resolver=a.getContentResolver();
                String mime=resolver.getType(uri);
                if(mime!=null&&!"application/pdf".equalsIgnoreCase(mime)&&!"application/octet-stream".equalsIgnoreCase(mime))
                    throw new IOException("Not PDF");
                String name="Документ.pdf";
                try(Cursor cursor=resolver.query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                    if(cursor!=null&&cursor.moveToFirst()&&!cursor.isNull(0))name=cursor.getString(0);
                }catch(RuntimeException ignored){}
                JSONArray parts;
                try(InputStream input=resolver.openInputStream(uri)){
                    if(input==null)throw new IOException("No stream");
                    parts=PdfAttachments.encode(car,event,name,input);
                }
                // Refuse an import that would make a complete backup too large.
                try(GarageStore store=new GarageStore(a.getApplicationContext())){
                    BackupArchive.ensureRoomForAttachments(store.load(),parts);
                }
                a.runOnUiThread(()->{
                    if(a.isFinishing()||a.isDestroyed()||PdfAttachments.target(a.events,car,event)==null)return;
                    try{
                        BackupArchive.ensureRoomForAttachments(new GarageStore.Snapshot(
                            a.cars,a.events,a.selected,a.theme,a.notebook),parts);
                    }catch(BackupArchive.ArchiveTooLargeException error){
                        toast(a,"Недостаточно места в полной резервной копии для этого PDF. Удалите ненужные вложения.");return;
                    }catch(JSONException error){
                        toast(a,"Не удалось проверить размер резервной копии.");return;
                    }
                    if(a.persist(()->{for(int j=0;j<parts.length();j++)a.notebook.put(parts.getJSONObject(j));})){
                        a.history();toast(a,"PDF добавлен");
                    }
                });
            }catch(BackupArchive.ArchiveTooLargeException error){
                a.runOnUiThread(()->toast(a,"Этот PDF не помещается в полную резервную копию. Удалите ненужные вложения."));
            }catch(IOException|JSONException|RuntimeException error){
                a.runOnUiThread(()->toast(a,"Не удалось добавить PDF. Проверьте файл (до 20 МиБ)."));
            }
        });
    }
    private static void open(MainActivity a,JSONObject note){
        JSONArray parts=PdfAttachments.parts(a.notebook,note.optString("car"),note.optString("eventId"),note.optString("attachmentId"));
        IO.execute(()->{
            File file=null;
            try{
                File directory=new File(a.getCacheDir(),"pdf-open");
                if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("No cache");
                File[] old=directory.listFiles();
                if(old!=null)for(File previous:old)if(previous.lastModified()<System.currentTimeMillis()-86400000L)previous.delete();
                file=File.createTempFile("document-",".pdf",directory);
                try(OutputStream output=new BufferedOutputStream(new FileOutputStream(file))){PdfAttachments.decodeTo(parts,output);}
                Uri uri=FileProvider.getUriForFile(a,a.getPackageName()+".reports",file);
                Intent intent=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/pdf")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                intent.setClipData(ClipData.newRawUri("PDF",uri));
                a.runOnUiThread(()->{
                    if(a.isFinishing()||a.isDestroyed())return;
                    try{a.startActivity(Intent.createChooser(intent,"Открыть PDF"));}
                    catch(ActivityNotFoundException|SecurityException e){toast(a,"На устройстве нет доступного приложения для PDF");}
                });
            }catch(IOException|JSONException|RuntimeException error){
                if(file!=null)file.delete();
                a.runOnUiThread(()->toast(a,"Не удалось открыть PDF"));
            }
        });
    }
    private static void toast(MainActivity a,String text){
        if(!a.isFinishing()&&!a.isDestroyed())Toast.makeText(a,text,Toast.LENGTH_LONG).show();
    }
}
