package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import com.example.data.logs.AppLogStore;
import java.io.IOException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, application = Application.class)
public class AdbShellDiagnosticsTest {
    @Test public void realTransportFailurePersistsOnlySafeDiagnostic() {
        Context context = ApplicationProvider.getApplicationContext();
        AppLogStore.install(context);
        // These phrases deliberately do not match credential regexes. The logging
        // call must avoid including raw commands or exception messages at all.
        String rawCommand = "echo private command phrase alpha";
        String rawMessage = "private exception phrase beta";
        iu result = AdbShellBackend.executeCommand(true, rawCommand, ignored -> {
            throw new IOException(rawMessage);
        });
        assertEquals(iu.UNKNOWN, result.b);
        String copied = AppLogStore.buildCopyPayload(context).getText();
        assertTrue(copied, copied.contains("Transporte ADB interrompido: IOException"));
        assertFalse(copied.contains(rawCommand));
        assertFalse(copied.contains(rawMessage));
    }
}
