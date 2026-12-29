package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import com.example.cloud.ui.CloudNativeLibraries;
import com.example.license.GameSpaceSession;
import com.example.license.LicenseClient;
import com.zayon.optimize.core.ZyCore;
import com.zayon.optimize.overlay.OverlayService;
import com.example.ui.zayon.gamespace.GameSpaceActivity;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static org.junit.Assert.*;

/** Tests the host restoration dispatcher, not the opaque ARM64 implementation. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={GfxRecoveryLifecycleTest.Core.class,GfxRecoveryLifecycleTest.Shell.class})
public class GfxRecoveryLifecycleTest {
    private static final String DRIVER="global updatable_driver_production_opt_in_apps";
    private static final String WA="global window_animation_scale";
    private static final String TA="global transition_animation_scale";
    private static final String AD="global animator_duration_scale";
    private static final String PEAK="system peak_refresh_rate";
    private static final String MIN="system min_refresh_rate";
    private static final String SENTINEL="fixture-opaque-restore";
    private static final Map<String,String> settings=new ConcurrentHashMap<>();
    private static final Map<String,Integer> writes=new ConcurrentHashMap<>();
    private static final Set<String> noMutation=new HashSet<>();
    private static volatile PrivilegeStateListener registered;
    private static volatile boolean shellAvailable;
    private static boolean opaqueReady, connectOnRegister;
    private static int opaqueExit, opaqueDispatches;
    private static final java.util.concurrent.atomic.AtomicInteger transportQueries = new java.util.concurrent.atomic.AtomicInteger();

    @Implements(ZyCore.class) public static class Core {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static String vxCmd(int a,int b,int c,int d,String e,String f) {
            throw new UnsatisfiedLinkError("fixture models unavailable opaque motor");
        }
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f) {
            if (!opaqueReady) throw new UnsatisfiedLinkError("fixture models unloaded engine");
            if (a==21 && b==0 && c==0 && d==0 && e==null && f==null) return SENTINEL;
            throw new AssertionError("Unexpected native operation");
        }
    }

    @Implements(PrivilegeManager.class) public static class Shell {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) { transportQueries.incrementAndGet(); return new PrivilegeManager(context); }
        @Implementation protected void b(PrivilegeStateListener listener) {
            registered=listener;
            if(connectOnRegister) shellAvailable=true;
        }
        @Implementation protected void i(PrivilegeStateListener listener) {
            if(registered==listener) registered=null;
        }
        @Implementation protected ShellBackend n() {
            if (!shellAvailable) return null;
            return new ShellBackend() {
                public int a(){return 3;}
                public iu b(String command){throw new AssertionError("Unexpected backend dispatch");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback cb,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command) {
            assertTrue(shellAvailable);
            if (command.equals(SENTINEL)) { opaqueDispatches++; return new iu(opaqueExit, ""); }
            if (command.startsWith("settings get ")) {
                String key=command.substring("settings get ".length());
                assertTrue("Unexpected read: "+key,settings.containsKey(key));
                return new iu(settings.get(key));
            }
            Matcher put=Pattern.compile("settings put (.+) '([^']*)'").matcher(command);
            String key,value;
            if (put.matches()) { key=put.group(1); value=put.group(2); }
            else if (command.startsWith("settings delete ")) { key=command.substring("settings delete ".length()); value="null"; }
            else throw new AssertionError("Unexpected shell command: "+command);
            assertTrue("Unexpected write: "+key,settings.containsKey(key));
            writes.merge(key,1,Integer::sum);
            if (!noMutation.contains(key)) settings.put(key,value);
            return new iu("");
        }
    }

    private Context context;
    private SharedPreferences journal;
    private static void grant(long offsetMs) {
        GameSpaceSession.INSTANCE.set(new LicenseClient.GrantDeadline(System.currentTimeMillis()+offsetMs,SystemClock.elapsedRealtime()+offsetMs));
    }
    private void cleanup() { GfxProfileApplier.s(context,()->false); }
    private void coldProcessFixture() {
        // Keep committed preference bytes; discard the process-local grant and engine.
        GameSpaceSession.INSTANCE.set(null); opaqueReady=false; ZyCore.a=false;
        journal=context.getSharedPreferences("zayon_gfx_state",0);
    }
    @Before public void setUp() {
        context=RuntimeEnvironment.getApplication();
        for(String name:new String[]{"zayon_gfx_state","zayon_gfx_keep","zayon_gfx_game"})
            assertTrue(context.getSharedPreferences(name,0).edit().clear().commit());
        journal=context.getSharedPreferences("zayon_gfx_state",0);
        settings.clear(); writes.clear(); noMutation.clear(); shellAvailable=true;
        opaqueReady=false; opaqueExit=iu.UNKNOWN; opaqueDispatches=0; ZyCore.a=false;
        GameSpaceSession.INSTANCE.set(null);
        resetOverlayFixture(); transportQueries.set(0);
    }
    private void resetOverlayFixture() {
        OverlayService.s=null; OverlayService.p=false; OverlayService.q=false;
        GameSpaceActivity.launchingOverlay=false; registered=null; connectOnRegister=false;
    }
    @After public void tearDown() { GameSpaceSession.INSTANCE.set(null); opaqueReady=false; ZyCore.a=false; resetOverlayFixture(); }

    @Test public void expiredKeyAndColdProcessRestoreTypedSettingsRetainOpaqueUntilRetry() {
        grant(60000); assertTrue(GameSpaceSession.confirmed());
        settings.put(DRIVER,"com.fixture.game"); settings.put(WA,"0"); settings.put(TA,"0"); settings.put(AD,"0");
        assertTrue(journal.edit().putBoolean("applied",true).putBoolean("commandPending",true)
                .putString("pkg","com.fixture.game").putInt("mask",2|32|512)
                .putString("o_gd","null").putString("o_wa","1.0")
                .putString("o_ta","0.5").putString("o_ad","1").commit());
        grant(-1); assertFalse(GameSpaceSession.confirmed());
        assertNull(CloudNativeLibraries.libraryFileOrNull("zycore"));
        assertNull(CloudNativeLibraries.verifiedModuleTokenOrNull());
        assertThrows(IllegalStateException.class,()->ZyCore.start(context));
        assertFalse(ZyCore.a);
        coldProcessFixture();
        cleanup();
        assertEquals("null",settings.get(DRIVER)); assertEquals("1.0",settings.get(WA));
        assertEquals("0.5",settings.get(TA)); assertEquals("1",settings.get(AD));
        assertEquals(2,journal.getInt("mask",0)); assertTrue(journal.getBoolean("applied",false));
        assertTrue(journal.getBoolean("commandPending",false)); assertEquals(0,opaqueDispatches);
        assertTrue(GfxProfileApplier.b(context));
        cleanup();
        for(String key:new String[]{DRIVER,WA,TA,AD}) assertEquals(Integer.valueOf(1),writes.get(key));
        assertEquals(0,opaqueDispatches);
        grant(60000); assertTrue(GameSpaceSession.confirmed());
        assertNull(CloudNativeLibraries.libraryFileOrNull("zycore"));
        assertThrows(IllegalStateException.class,()->ZyCore.start(context));
        // Fixture represents later availability without loading real native code.
        opaqueReady=true;
        cleanup(); assertEquals(1,opaqueDispatches); assertTrue(journal.getBoolean("applied",false));
        assertEquals(2,journal.getInt("mask",0));
        opaqueExit=0;
        cleanup(); assertEquals(2,opaqueDispatches); assertTrue(journal.getAll().isEmpty());
        assertFalse(GfxProfileApplier.b(context));
    }

    @Test public void unavailableShellAndFailedReadbackPreserveTypedJournalUntilConfirmed() {
        settings.put(DRIVER,"com.fixture.game"); settings.put(WA,"0"); settings.put(TA,"0"); settings.put(AD,"0");
        assertTrue(journal.edit().putBoolean("applied",true).putInt("mask",32|512)
                .putString("o_gd","null").putString("o_wa","1").putString("o_ta","1").putString("o_ad","1").commit());
        coldProcessFixture(); shellAvailable=false; cleanup();
        assertEquals(32|512,journal.getInt("mask",0)); assertTrue(writes.isEmpty());
        shellAvailable=true; noMutation.add(DRIVER); cleanup();
        assertEquals(32,journal.getInt("mask",0)); assertEquals("com.fixture.game",settings.get(DRIVER));
        assertTrue(journal.getBoolean("applied",false));
        noMutation.clear(); cleanup();
        assertEquals("null",settings.get(DRIVER)); assertTrue(journal.getAll().isEmpty());
        assertEquals(Integer.valueOf(1),writes.get(WA)); assertEquals(0,opaqueDispatches);
    }

    @Test public void typedRefreshSnapshotRestoresButOpaqueModeRemainsPending() {
        settings.put(PEAK,"120"); settings.put(MIN,"120");
        assertTrue(journal.edit().putBoolean("applied",true).putInt("mask",1)
                .putString("saved_peak_safe","60.0").putString("saved_min_safe","null")
                .putString("o_peak","legacy-opaque-peak").putString("o_min","legacy-opaque-min")
                .putString("o_user","legacy-opaque-mode").commit());
        coldProcessFixture(); cleanup();
        assertEquals("60.0",settings.get(PEAK)); assertEquals("null",settings.get(MIN));
        assertEquals(1,journal.getInt("mask",0)); assertTrue(journal.getBoolean("applied",false));
        assertEquals("legacy-opaque-mode",journal.getString("o_user",null));
        cleanup(); assertEquals(Integer.valueOf(1),writes.get(PEAK)); assertEquals(Integer.valueOf(1),writes.get(MIN));
        assertEquals(0,opaqueDispatches);
    }

    private void waitForCleanup() throws InterruptedException {
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while(journal.getBoolean("applied",false) && System.nanoTime()<deadline) Thread.sleep(10);
    }
    @Test public void globalOnlyColdRecoveryRegistersTransportListenerAndGuardsActiveLaunch() throws Exception {
        settings.put(DRIVER,"com.fixture.game");
        assertTrue(journal.edit().putBoolean("applied",true).putInt("mask",32).putString("o_gd","null").commit());
        coldProcessFixture(); shellAvailable=false;
        assertTrue(OverlayService.hasPendingRecovery(context));
        GameSpaceActivity.launchingOverlay=true;
        OverlayService.recoverPending(context);
        assertNull(registered); assertTrue(writes.isEmpty());
        GameSpaceActivity.launchingOverlay=false;
        OverlayService.recoverPending(context);
        assertNotNull(registered); assertTrue(journal.getBoolean("applied",false));
        PrivilegeStateListener listener=registered;
        shellAvailable=true; OverlayService.p=true; listener.a();
        assertSame(listener,registered); assertTrue(writes.isEmpty());
        OverlayService.p=false; listener.a();
        waitForCleanup();
        assertEquals("null",settings.get(DRIVER)); assertTrue(journal.getAll().isEmpty());
        assertNull(registered); assertFalse(OverlayService.hasPendingRecovery(context));
        listener.a();
        assertEquals(Integer.valueOf(1), writes.get(DRIVER));
    }

    @Test public void noPendingRecoveryDoesNotAcquireTransport() {
        shellAvailable=false; OverlayService.recoverPending(context);
        assertNull(registered); assertTrue(writes.isEmpty()); assertEquals(0,opaqueDispatches);
        assertEquals(0,transportQueries.get());
    }

    @Test public void transportAvailableDuringListenerRegistrationStillRecovers() throws Exception {
        settings.put(DRIVER,"com.fixture.game");
        assertTrue(journal.edit().putBoolean("applied",true).putInt("mask",32).putString("o_gd","null").commit());
        shellAvailable=false; connectOnRegister=true;
        OverlayService.recoverPending(context); waitForCleanup();
        assertEquals("null",settings.get(DRIVER)); assertTrue(journal.getAll().isEmpty());
        assertNull(registered); assertFalse(OverlayService.hasPendingRecovery(context));
    }

    @Test public void coldProcessPreservesEveryOpaqueMaskAndGameJournal() {
        for(int bit:new int[]{2,4,16,64,128,256}) {
            assertTrue(journal.edit().clear().putBoolean("applied",true).putInt("mask",bit).putString("pkg","com.fixture.game").commit());
            coldProcessFixture(); cleanup(); assertEquals(bit,journal.getInt("mask",0)); assertTrue(journal.getBoolean("applied",false));
        }
        assertTrue(journal.edit().clear().putBoolean("applied",true).putBoolean("commandPending",true).putInt("mask",8).putString("pkg","com.fixture.game").commit());
        coldProcessFixture(); cleanup();
        assertTrue(journal.getBoolean("applied",false));
        assertTrue(context.getSharedPreferences("zayon_gfx_game",0).contains("com.fixture.game"));
        assertEquals(0,opaqueDispatches); assertTrue(writes.isEmpty());
    }

    @Test public void mappedMotorCanRestoreAfterExpiryWithoutLoadingNewProtectedCode() {
        grant(60000); opaqueReady=true;
        assertTrue(journal.edit().putBoolean("applied",true).putInt("mask",2).commit());
        grant(-1); assertFalse(GameSpaceSession.confirmed()); assertNull(CloudNativeLibraries.verifiedModuleTokenOrNull());
        opaqueExit=0; cleanup();
        assertEquals(1,opaqueDispatches); assertTrue(journal.getAll().isEmpty());
    }
}
