package me.jing.smssend.qqmail.apifox;

import android.util.Log;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Response;

/** Apifox 邮箱验证码接口的一行调用入口。 */
public final class QQ_apifox {
    private static final String TAG = "qqmail_apifox";
    private static final String BASE_URL = "https://api.apifox.com";
    private static final ApifoxEmailCaptchaClient CLIENT =
            new ApifoxEmailCaptchaClient(BASE_URL, ApifoxEmailCaptchaClient.newDeviceId());

    private QQ_apifox() {
    }

    /**
     * 异步发送一次登录/注册邮箱验证码。
     *
     * <p>返回的 Call 可用于取消请求；不需要取消时可以忽略返回值。</p>
     */
    public static Call send(String email) {
        try {
            Call call = CLIENT.newSendCodeCall(email);
            call.enqueue(new Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    if (!call.isCanceled()) {
                        Log.e(TAG, "Apifox 邮箱验证码请求失败", e);
                    }
                }

                @Override
                public void onResponse(Call call, Response response) {
                    try (Response ignored = response) {
                        if (!response.isSuccessful()) {
                            Log.e(TAG, "Apifox 邮箱验证码请求失败，HTTP " + response.code());
                        }
                    }
                }
            });
            return call;
        } catch (IOException e) {
            throw new IllegalStateException("创建 Apifox 邮箱验证码请求失败", e);
        }
    }
}
