package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import com.zayon.optimize.core.ZyCore;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implements;
import org.robolectric.annotation.Implementation;
import static org.junit.Assert.*;

/** Recovery works without a loaded module/native binary and never executes an untrusted journal. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=Application.class,shadows={EffectRecoveryTest.Shell.class,EffectRecoveryTest.NoNative.class})
public class EffectRecoveryTest {
    static String current;
    static boolean ignoreMutation;
    static int writes;

    @Implements(ZyCore.class) public static class NoNative {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f) {
            throw new AssertionError("Recovery invoked protected native");
        }
    }

    @Implements(PrivilegeManager.class) public static class Shell {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) { return new PrivilegeManager(context); }
        @Implementation protected ShellBackend n() {
            return new ShellBackend() {
                public int a(){return 3;}
                public iu b(String command){return new iu("");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command) {
            if (command.equals("settings get system show_touches")) return new iu(current);
            if (command.equals("settings put system show_touches '0'")) {
                writes++; if (!ignoreMutation) current="0"; return new iu("");
            }
            if (command.equals("settings delete system show_touches")) {
                writes++; if (!ignoreMutation) current="null"; return new iu("");
            }
            throw new AssertionError("Unexpected command: " + command);
        }
    }

    ShowTouchesHelper helper;

    @Before public void setup() {
        helper = new ShowTouchesHelper(RuntimeEnvironment.getApplication());
        helper.prefs.edit().clear().commit();
        current="1"; writes=0; ignoreMutation=false;
    }

    @Test public void appliesNoEffectWithoutVerifiedRuntime() {
        assertFalse(helper.applyShowTouches());
        assertEquals(0,writes);
        assertFalse(helper.prefs.contains("applied"));
    }

    @Test public void exactRestoreWithoutCloudOrNative() {
        helper.prefs.edit().putBoolean("applied",true).putString("orig","0").commit();
        helper.restoreShowTouches();
        assertEquals("0",current);
        assertEquals(1,writes);
        assertFalse(helper.prefs.contains("applied"));
    }

    @Test public void originalAbsentSettingIsDeleted() {
        helper.prefs.edit().putBoolean("applied",true).putString("orig","null").commit();
        helper.restoreShowTouches();
        assertEquals("null",current);
        assertFalse(helper.prefs.contains("applied"));
    }

    @Test public void failedReadbackPreservesJournal() {
        ignoreMutation=true;
        helper.prefs.edit().putBoolean("applied",true).putString("orig","0").commit();
        helper.restoreShowTouches();
        assertEquals("1",current);
        assertTrue(helper.prefs.getBoolean("applied",false));
        assertEquals("0",helper.prefs.getString("orig",null));
    }

    @Test public void unknownOrInvalidBackupDoesNotWrite() {
        helper.prefs.edit().putBoolean("applied",true).commit();
        helper.restoreShowTouches();
        helper.prefs.edit().putString("orig","0; unexpected").commit();
        helper.restoreShowTouches();
        assertEquals(0,writes);
        assertTrue(helper.prefs.getBoolean("applied",false));
    }
}
