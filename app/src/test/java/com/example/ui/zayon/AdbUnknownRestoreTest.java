package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import com.zayon.optimize.core.ZyCore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, application=Application.class, shadows={AdbUnknownRestoreTest.Core.class,AdbUnknownRestoreTest.Backend.class})
public class AdbUnknownRestoreTest {
    @Implements(ZyCore.class)
    public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f){throw new AssertionError("restore must not call a cloud native library");}
    }

    @Implements(PrivilegeManager.class)
    public static class Backend {
        static int exit;
        static String current;
        static boolean missingReadback;
        static int writes;
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) {
            return new PrivilegeManager(context);
        }
        @Implementation protected ShellBackend n() {
            return new ShellBackend() {
                public int a(){return 2;}
                public iu b(String command){return new iu(exit,"");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command) {
            if (command.equals("settings get system show_touches")) {
                // A successful read proves the actual setting, not just shell exit.
                return new iu(exit, exit == 0 && !missingReadback ? current : "");
            }
            if (command.equals("settings put system show_touches '1'")) {
                writes++;
                if (exit == 0) current = "1";
                return new iu(exit, "");
            }
            throw new AssertionError("Unexpected restore command: " + command);
        }
    }

    @Test public void unknownRestoreKeepsOriginalSnapshotUntilConfirmedResponse() {
        ShowTouchesHelper helper=new ShowTouchesHelper(ApplicationProvider.getApplicationContext());
        helper.prefs.edit().putString("orig","1").putBoolean("applied",true).commit();
        Backend.current="0";
        Backend.missingReadback=false;
        Backend.writes=0;
        Backend.exit=iu.UNKNOWN;
        helper.restoreShowTouches();
        assertEquals("1",helper.prefs.getString("orig",null));
        assertTrue(helper.prefs.getBoolean("applied",false));
        assertEquals("0", Backend.current);
        Backend.exit=0;
        helper.restoreShowTouches();
        assertEquals("1", Backend.current);
        assertFalse(helper.prefs.contains("orig"));
        assertFalse(helper.prefs.contains("applied"));
    }

    @Test public void successfulRestoreWithoutReadbackKeepsSnapshotUntilObserved() {
        ShowTouchesHelper helper=new ShowTouchesHelper(ApplicationProvider.getApplicationContext());
        helper.prefs.edit().putString("orig","1").putBoolean("applied",true).commit();
        Backend.current="0"; Backend.exit=0; Backend.missingReadback=true; Backend.writes=0;
        helper.restoreShowTouches();
        assertEquals("1",Backend.current);
        assertEquals(1,Backend.writes);
        assertEquals("1",helper.prefs.getString("orig",null));
        assertTrue(helper.prefs.getBoolean("applied",false));
        Backend.missingReadback=false;
        helper.restoreShowTouches();
        assertEquals(1,Backend.writes); // already restored; do not dispatch another write
        assertFalse(helper.prefs.contains("orig"));
        assertFalse(helper.prefs.contains("applied"));
    }
}
