package com.example.ui.zayon;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import com.example.cloud.features.RealCloudGameEffects;
import com.zayon.optimize.core.ZyCore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import static org.junit.Assert.*;

/** Actual host boundary and signed-module implementation, with deterministic
 * Android setting readback and native return simulation (not hardware proof). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, application=Application.class, shadows={
        NetworkGraphicsModuleBoundaryTest.Module.class,
        NetworkGraphicsModuleBoundaryTest.Native.class,
        NetworkGraphicsModuleBoundaryTest.Backend.class})
public final class NetworkGraphicsModuleBoundaryTest {
    static CloudGameEffects activeEffects;
    static final Map<String,String> settings = new HashMap<>();
    static final List<String> nativeCalls = new ArrayList<>();
    static final List<String> shellCalls = new ArrayList<>();
    static boolean premium;

    @Implements(className="com.example.cloud.ui.CloudUiRuntime")
    public static class Module {
        @Implementation protected static CloudGameEffects gameEffectsOrNull() { return activeEffects; }
    }
    @Implements(ZyCore.class)
    public static class Native {
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static int vxReason() { nativeCalls.add("reason"); return 0; }
        @Implementation protected static void vxHint(int hint) { nativeCalls.add("hint:"+hint); }
        @Implementation protected static boolean vxState() { nativeCalls.add("state"); return true; }
        @Implementation protected static boolean premiumVerified(){ nativeCalls.add("premium");return premium; }
        @Implementation protected static boolean featureActive(int feature){ nativeCalls.add("feature:"+feature);return false; }
        @Implementation protected static String ovCmd(int a,int b,int c,int d,String e,String f){
            nativeCalls.add(a+":"+b);
            if (a==8) return "dns-command";
            if (a==9) return "scan-command";
            return "";
        }
    }
    @Implements(PrivilegeManager.class)
    public static class Backend {
        @Implementation protected void __constructor__(Context context) {}
        @Implementation protected static PrivilegeManager e(Context context) { return new PrivilegeManager(context); }
        @Implementation protected ShellBackend n() {
            return new ShellBackend() {
                public int a(){return 3;}
                public iu b(String command){return new iu("");}
                public byte[] c(String command){return null;}
                public ShellProcessHandle d(String command,ShellLineCallback lines,Runnable end){return null;}
            };
        }
        @Implementation protected iu l(String command) {
            shellCalls.add(command);
            if (command.startsWith("settings get ")) return new iu(settings.getOrDefault(command.substring(13),"null"));
            if (command.startsWith("settings delete ")) {settings.remove(command.substring(16));return new iu("");}
            if (command.startsWith("settings put ")) {
                String input=command.substring(13);
                int split=input.indexOf(" '");
                if(split<0||!input.endsWith("'")) return new iu(1,"");
                settings.put(input.substring(0,split),input.substring(split+2,input.length()-1));
                return new iu("");
            }
            // An unknown DNS dispatch must retain its journal without declaring
            // the network confirmed or waiting for physical connectivity.
            if(command.equals("dns-command"))return new iu(iu.UNKNOWN,"");
            if(command.equals("scan-command"))return new iu("");
            return new iu(1,"");
        }
    }

    Context context;
    NetworkOptimizer owner;
    SharedPreferences network, scan, gfx;

    @Before public void setup() {
        context=RuntimeEnvironment.getApplication();
        for(String name: List.of("zayon_network","zayon_scan_guard","zayon_gfx_state","zayon_gfx_keep","zayon_gfx_game"))
            context.getSharedPreferences(name,0).edit().clear().commit();
        network=context.getSharedPreferences("zayon_network",0);
        scan=context.getSharedPreferences("zayon_scan_guard",0);
        gfx=context.getSharedPreferences("zayon_gfx_state",0);
        owner=new NetworkOptimizer(context, ()->{});
        owner.active=true;
        activeEffects=null;
        premium=false;
        GfxProfileApplier.i=-1;
        settings.clear();nativeCalls.clear();shellCalls.clear();
    }
    @After public void close() {owner.workerExecutor.shutdownNow();activeEffects=null;GfxProfileApplier.i=-1;}

    private void recoverableNetwork() {
        network.edit().putBoolean("scan",true).putInt("dns",2).putBoolean("dns_applied",true)
                .putString("prev_mode","opportunistic").putString("prev_spec","null").commit();
        scan.edit().putBoolean("saved",true).putStringSet("holders",Set.of("net"))
                .putString("prev_wifi","1").putString("prev_ble","1").commit();
        settings.put("global private_dns_mode","hostname");
        settings.put("global private_dns_specifier","dns.google");
        settings.put("global wifi_scan_always_enabled","0");
        settings.put("global ble_scan_always_enabled","0");
    }

    private void assertRestoredNetwork() {
        assertEquals("opportunistic",settings.get("global private_dns_mode"));
        assertFalse(settings.containsKey("global private_dns_specifier"));
        assertEquals("1",settings.get("global wifi_scan_always_enabled"));
        assertEquals("1",settings.get("global ble_scan_always_enabled"));
        assertFalse(network.contains("dns_applied"));assertFalse(scan.contains("saved"));
        assertTrue(network.getBoolean("scan",false));assertEquals(2,network.getInt("dns",0));
        assertTrue(nativeCalls.isEmpty());
    }

    @Test public void absentCloudOrLostAccessStillRestoreExactNetworkSettings() {
        recoverableNetwork();owner.sync();assertRestoredNetwork();
        recoverableNetwork();activeEffects=new RealCloudGameEffects();owner.setAccessCheck(()->false);
        owner.sync();assertRestoredNetwork();
    }

    @Test public void replacedOwnerCannotRestoreOrApplyGlobalSettings() {
        recoverableNetwork();owner.setOwnerCheck(()->false);
        owner.sync();
        assertTrue(shellCalls.isEmpty());assertTrue(nativeCalls.isEmpty());
        assertTrue(network.getBoolean("dns_applied",false));assertTrue(scan.getBoolean("saved",false));
    }

    @Test public void currentModuleOwnsActiveNetworkPlanningAndUnknownDispatchRetainsBackup() {
        network.edit().putBoolean("scan",true).putInt("dns",2).commit();
        owner.sync();assertTrue(nativeCalls.isEmpty());assertTrue(shellCalls.isEmpty());
        assertFalse(NetworkOptimizer.awaitConfirmation(
                ()->{fail("no module may poll");return true;}, ()->false, ()->0L, delay->{fail("no module may wait");}));

        activeEffects=new RealCloudGameEffects();owner.sync();
        assertEquals(List.of("9:0","8:2"),nativeCalls);
        assertTrue(shellCalls.contains("scan-command"));assertTrue(shellCalls.contains("dns-command"));
        assertTrue(network.getBoolean("dns_applied",false));assertNull(owner.appliedDnsHost);
    }

    @Test public void activeGraphicsCapabilitiesAbsentWithoutCurrentModuleButRestoreStillRuns() {
        GfxProfileApplier.A(context);
        assertFalse(GfxProfileApplier.legacyGraphicsControlsAvailable());
        assertFalse(GfxProfileApplier.hasTextureAccess(new GfxGameConfig()));
        assertFalse(GfxProfileApplier.textureSupported(context,"com.example.game"));
        assertFalse(GfxProfileApplier.scopedAngleTexture());
        assertFalse(GfxProfileApplier.a(null));
        assertEquals(0,GfxProfileApplier.z(context));
        assertTrue(nativeCalls.isEmpty());assertEquals(-1,GfxProfileApplier.i);

        gfx.edit().putBoolean("applied",true).putInt("mask",32).putString("o_gd","null").commit();
        settings.put("global updatable_driver_production_opt_in_apps","com.example.game");
        GfxProfileApplier.s(context,()->false);
        assertFalse(settings.containsKey("global updatable_driver_production_opt_in_apps"));
        assertFalse(gfx.contains("applied"));assertTrue(nativeCalls.isEmpty());

        activeEffects=new RealCloudGameEffects();
        GfxProfileApplier.A(context);GfxProfileApplier.A(context);
        assertEquals(List.of("reason","hint:0"),nativeCalls);
        assertTrue(activeEffects.textureBadgeSupported(context));
        premium=true;
        assertTrue(GfxProfileApplier.legacyGraphicsControlsAvailable());
        assertTrue(GfxProfileApplier.hasTextureAccess(new GfxGameConfig()));
        assertFalse(GfxProfileApplier.scopedAngleTexture()); // fixture SDK 34
        CloudGameEffects stale=activeEffects;
        activeEffects=null;
        int calls=nativeCalls.size();
        assertFalse(stale.textureBadgeSupported(context));
        assertFalse(stale.legacyGraphicsControlsAvailable());
        assertFalse(GfxProfileApplier.textureSupported(context,"com.example.game"));
        assertEquals(calls,nativeCalls.size());
    }
}
