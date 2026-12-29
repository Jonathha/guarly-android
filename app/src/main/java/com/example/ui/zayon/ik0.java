package com.example.ui.zayon;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;

public final /* synthetic */ class ik0 implements Runnable {
    public final /* synthetic */ int h;
    public final /* synthetic */ Object i;
    public final /* synthetic */ Object j;

    public /* synthetic */ ik0(Object obj, int i, Object obj2) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
    }

    @Override // java.lang.Runnable
    public final void run() {
        boolean z;
        switch (this.h) {
            case 17:
                DisplayResolutionApplier.h((dt0) this.i, DisplayResolutionApplier.k((Context) this.j), false);
                return;
            case 20:
                InputStream inputStream = (InputStream) this.i;
                BlockingQueue blockingQueue = (BlockingQueue) this.j;
                String str5 = RootShellBackend.g;
                try {
                    BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
                    while (true) {
                        try {
                            String line = bufferedReader.readLine();
                            if (line == null) {
                                bufferedReader.close();
                                blockingQueue.add(str5);
                                return;
                            }
                            blockingQueue.add(line);
                        } catch (Throwable th) {
                            try {
                                bufferedReader.close();
                                throw th;
                            } catch (Throwable th2) {
                                th.addSuppressed(th2);
                                throw th;
                            }
                        }
                    }
                } catch (Exception unused4) {
                } catch (Throwable th3) {
                    blockingQueue.add(str5);
                    throw th3;
                }
                break;
            case 21:
                try {
                    ((StringBuilder) this.i).append(ws2.l(((Process) this.j).getErrorStream()));
                    return;
                } catch (IOException | RuntimeException unused5) {
                    return;
                }
            case 22:
                AtomicBoolean atomicBoolean2 = (AtomicBoolean) this.i;
                Runnable runnable = (Runnable) this.j;
                atomicBoolean2.set(true);
                if (runnable != null) {
                    runnable.run();
                    return;
                }
                return;
            default:
                return;
        }
    }
}
