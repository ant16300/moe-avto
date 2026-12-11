package ru.ant16300.moeavto;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.*;
import android.text.TextWatcher;
import android.text.Editable;
import java.util.*;

final class VehicleCatalog {
 private VehicleCatalog(){}
 private static final String BRANDS="AC|Acura|Aion|Aiways|Aito|Alfa Romeo|Alpina|Alpine|AMC|Arcfox|Ariel|Aston Martin|Audi|Aurus|Avatr|BAIC|Baojun|Bentley|Bestune|BMW|Borgward|Brilliance|Bugatti|Buick|BYD|Cadillac|Caterham|Changan|Chery|Chevrolet|Chrysler|Citroën|Cupra|Dacia|Daewoo|Daihatsu|Datsun|Deepal|DeLorean|Denza|Dodge|Dongfeng|DS|Eagle|Exeed|FAW|Ferrari|Fiat|Fisker|Ford|Foton|GAC|GAZ|Geely|Genesis|GMC|Great Wall|Hafei|Haima|Haval|Hindustan|HiPhi|Holden|Honda|Hongqi|Hummer|Hyundai|iCAR|Ineos|Infiniti|Iran Khodro|Isuzu|IVECO|JAC|Jaecoo|Jaguar|Jeep|Jetour|Jetta|Jinbei|KAIYI|Karma|KGM|Kia|Koenigsegg|Lada|Lamborghini|Lancia|Land Rover|Leapmotor|Lexus|Li Auto|Lifan|Lincoln|Lotus|Lucid|Lynk & Co|Mahindra|MAN|Maserati|Maxus|Maybach|Mazda|McLaren|Mercedes-Benz|Mercury|MG|MINI|Mitsubishi|Morgan|Moskvich|Neta|NIO|Nissan|Oldsmobile|Omoda|Opel|Ora|Pagani|Perodua|Peugeot|Plymouth|Polestar|Pontiac|Porsche|Proton|RAM|Ravon|Renault|Rimac|Rivian|Rolls-Royce|Rover|Saab|Saipa|Saturn|Scion|SEAT|Seres|Skoda|Skywell|Smart|Sollers|Soueast|SsangYong|Subaru|Suzuki|Tank|Tata|Tesla|Toyota|Trabant|Triumph|UAZ|Vauxhall|Venucia|VinFast|Volkswagen|Volvo|Voyah|Wartburg|Wey|Wuling|XPeng|Yangwang|Zeekr|Zotye|ZAZ|ZX Auto|ВАЗ|ГАЗ|ЗАЗ|ЗИЛ|ИЖ|КАМАЗ|Лада|ЛуАЗ|МАЗ|Москвич|ПАЗ|РАФ|Соллерс|ТагАЗ|УАЗ|Урал|ЯМЗ|Aprilia|Bajaj|Benelli|CFMoto|Ducati|Harley-Davidson|Husqvarna|Indian|Kawasaki|KTM|Moto Guzzi|Royal Enfield|SYM|Vespa|Yamaha";
 private static final String MODELS="Lada Kalina 2|Лада Калина 2|Lada Vesta|Лада Веста|Lada Granta|Лада Гранта|ВАЗ-2107|Geely Monjaro|Geely Coolray|Toyota Camry|Toyota Corolla|Toyota RAV4|Haval Jolion|Chery Tiggo 7|Hyundai Solaris|Kia Rio|Renault Logan|Volkswagen Polo|Skoda Octavia";
 static String[] brands(){
  String[] result=BRANDS.split("\\|"); Arrays.sort(result,String.CASE_INSENSITIVE_ORDER); return result;
 }
 static String[] entries(){
  String[] result=(BRANDS+"|"+MODELS).split("\\|"); Arrays.sort(result,String.CASE_INSENSITIVE_ORDER);return result;
 }
 static void choose(Context context, AutoCompleteTextView target){
  LinearLayout box=new LinearLayout(context);box.setOrientation(LinearLayout.VERTICAL);
  int pad=(int)(16*context.getResources().getDisplayMetrics().density);box.setPadding(pad,0,pad,0);
  EditText search=new EditText(context);search.setSingleLine(true);search.setHint("Поиск марки");box.addView(search);
  ListView list=new ListView(context);
  ArrayAdapter<String> adapter=new ArrayAdapter<>(context,android.R.layout.simple_list_item_1,new ArrayList<>(Arrays.asList(brands())));
  list.setAdapter(adapter);box.addView(list,new LinearLayout.LayoutParams(-1,(int)(300*context.getResources().getDisplayMetrics().density)));
  AlertDialog dialog=new AlertDialog.Builder(context).setTitle("Марки автомобилей").setView(box)
    .setNegativeButton("Отмена",null).setNeutralButton("Своя марка",(d,i)->target.requestFocus()).create();
  search.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){adapter.getFilter().filter(s);}
   public void afterTextChanged(Editable s){}
  });
  list.setOnItemClickListener((parent,v,pos,id)->{
   String brand=adapter.getItem(pos);if(brand!=null){target.setText(brand+" ",false);target.setSelection(target.length());target.requestFocus();}
   dialog.dismiss();
  });dialog.show();
 }
}
