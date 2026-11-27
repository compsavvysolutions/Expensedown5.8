package in.compsavvy.expense;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class RuntimeCheck {
    private boolean hasText(View v,String value){
        if(v instanceof TextView && ((TextView)v).getText().toString().equals(value))return true;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(hasText(g.getChildAt(i),value))return true;}
        return false;
    }
    @Test public void dashboardOcrAndLedger() throws Exception {
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Store store=new Store(context);store.p.edit().clear().putString("name","Test user").commit();
        Bitmap image=Bitmap.createBitmap(1080,720,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(image);canvas.drawColor(Color.rgb(20,20,25));
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.WHITE);paint.setTextSize(38);
        canvas.drawText("Paid to",80,100,paint);canvas.drawText("NANDINI SUPER MART",80,160,paint);canvas.drawText("Rs. 120",780,160,paint);canvas.drawText("Today",80,220,paint);canvas.drawText("Debited from",720,220,paint);
        canvas.drawText("Received from",80,350,paint);canvas.drawText("TEST CUSTOMER",80,410,paint);canvas.drawText("Rs. 500",780,410,paint);canvas.drawText("Today",80,470,paint);canvas.drawText("Credited to",720,470,paint);
        var reader=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            var recognized=Tasks.await(reader.process(InputImage.fromBitmap(image,0)),60,TimeUnit.SECONDS);
            try(ActivityScenario<MainActivity> scenario=ActivityScenario.launch(MainActivity.class)){
                scenario.onActivity(a->{
                    assertTrue(hasText(a.root,"Scan UPI"));assertTrue(hasText(a.root,"Voice entry"));
                    var rows=a.parsedText(recognized);assertEquals(recognized.getText(),2,rows.size());
                    assertEquals(12000,rows.get(0).paise);assertEquals(50000,rows.get(1).paise);
                    assertTrue(a.saveRow(rows.get(0),"Grocery",false,true));assertTrue(a.saveRow(rows.get(1),"Income",false,false));assertFalse(a.saveRow(rows.get(0),"Grocery",false,false));
                    LocalDate day=LocalDate.now();assertEquals(12000,a.s.total(day,day));assertEquals(50000,a.s.income(day,day));
                    assertEquals("Grocery",a.s.vendor(rows.get(0).vendor));
                    var voice=a.parseSharedCommand("Paid 250 for petrol");assertEquals(1,voice.size());assertEquals(25000,voice.get(0).paise);assertEquals("Fuel",a.suggest(voice.get(0).vendor));
                    a.render(4);assertTrue(hasText(a.root,"Start speaking"));assertTrue(hasText(a.nav,"Voice"));a.render(5);assertTrue(hasText(a.root,"Upload profile photo"));a.render(3);assertTrue(hasText(a.root,"Upload / change profile photo"));a.render(0);assertTrue(hasText(a.root,"Scan UPI"));
                });
            }
        } finally {reader.close();image.recycle();store.p.edit().clear().commit();}
    }
}
