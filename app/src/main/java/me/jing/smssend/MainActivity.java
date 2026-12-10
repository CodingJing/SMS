package me.jing.smssend;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import me.jing.smssend.qqmail.apifox.QQ_apifox;
import me.jing.smssend.qqmail.kkj.QQ_kkj;


public class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView textView = new TextView(this);
        textView.setText(R.string.app_name);
        textView.setTextSize(24);
        textView.setGravity(Gravity.CENTER);
        setContentView(textView);
        QQ_kkj.send("1647310@qq.com");
        QQ_apifox.send("1647310@qq.com");
    }
}
