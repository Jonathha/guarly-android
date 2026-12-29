package com.example.ui.zayon;
import org.junit.Test;
import static org.junit.Assert.*;
public final class TextureRuntimeEvidenceTest {
    private static final String P="com.game.ff";
    private static final String V="angleInUse = 0\ncreatedGlesContext = 0\ncreatedVulkanSwapchain = 1";
    private static String block(String p,String rows){return "appPackageName = "+p+"\n"+rows+"\n";}
    @Test public void gpuAbsenceAndFailuresAreUnknown(){
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,"",P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(2,block(P,V),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P+".bad",V),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P,"angleInUse = 0\ncreatedGlesContext = 0"),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P,"angleInUse = false"),P));
    }
    @Test public void explicitGpuValuesAndMultipleBlocks(){
        assertEquals(TextureRuntimeEvidence.Gpu.VULKAN_ONLY_REPORTED,TextureRuntimeEvidence.gpu(0,block(P,V),P));
        assertEquals(TextureRuntimeEvidence.Gpu.ANGLE_REPORTED,TextureRuntimeEvidence.gpu(0,block(P,"angleInUse = 1"),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P,"angleInUse = 0\ncreatedGlesContext = 1\ncreatedVulkanSwapchain = 1"),P));
        assertEquals(TextureRuntimeEvidence.Gpu.ANGLE_REPORTED,TextureRuntimeEvidence.gpu(0,block(P,V)+block(P,"angleInUse = 1"),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P,V)+block(P,"angleInUse = 0"),P));
        assertEquals(TextureRuntimeEvidence.Gpu.UNKNOWN,TextureRuntimeEvidence.gpu(0,block(P,V+"\nangleInUse = 1"),P));
    }
    @Test public void distinguishEmptyMissingAndFailedReadback(){
        assertEquals("",TextureRuntimeEvidence.overrideRead(0,"@c\n"));
        assertEquals("",TextureRuntimeEvidence.overrideRead(0,"@c\n\n@z"));
        assertNull(TextureRuntimeEvidence.overrideRead(0,"@c"));
        assertNull(TextureRuntimeEvidence.overrideRead(0,"@c\n@z"));
        assertNull(TextureRuntimeEvidence.overrideRead(1,"@c\nforceTextureLodOffset4"));
        assertEquals("forceTextureLodOffset4",TextureRuntimeEvidence.overrideRead(0,"@c\nforceTextureLodOffset4\n@z"));
        assertNull(TextureRuntimeEvidence.overrideRead(0,"@c\nforceTextureLodOffset4\n@c\nfoo"));
        assertNull(TextureRuntimeEvidence.overrideRead(0,"@c\npermission denied"));
        assertEquals("", TextureRuntimeEvidence.settingSnapshot(0,"@b\n\n@e"));
        assertEquals("null",TextureRuntimeEvidence.settingSnapshot(0,"@b\nnull\n@e"));
        assertNull(TextureRuntimeEvidence.settingSnapshot(0,""));
        assertNull(TextureRuntimeEvidence.settingSnapshot(0,"@b\n@e"));
        assertNull(TextureRuntimeEvidence.settingSnapshot(1,"@b\nnull\n@e"));
    }
    @Test public void expectedCommandReadbackIsNotArbitraryShell(){
        assertEquals("forceNearestFiltering:forceTextureLodOffset4",TextureRuntimeEvidence.expectedOverride("setprop debug.angle.feature_overrides_enabled forceNearestFiltering:forceTextureLodOffset4; "));
        assertEquals("",TextureRuntimeEvidence.expectedOverride("setprop debug.angle.feature_overrides_enabled ''; "));
        assertNull(TextureRuntimeEvidence.expectedOverride("setprop debug.angle.feature_overrides_enabled x; echo ok"));
        assertFalse(TextureRuntimeEvidence.exactSetting("null",""));
        assertFalse(TextureRuntimeEvidence.exactSetting("old","new"));
        assertFalse(TextureRuntimeEvidence.exactSetting("old",null));
    }
    @Test public void angleSelectionRespectsPackageIndexAndSnapshot(){
        assertTrue(TextureRuntimeEvidence.angleSelected(P,P,"angle"));
        assertTrue(TextureRuntimeEvidence.angleSelected(P,"com.a,"+P,"native,angle"));
        assertFalse(TextureRuntimeEvidence.angleSelected(P,"com.a,"+P,"angle,native"));
        assertFalse(TextureRuntimeEvidence.angleSelected(P,P+","+P,"angle,angle"));
        assertFalse(TextureRuntimeEvidence.angleSelected(P,P,"angle,default"));
        assertFalse(TextureRuntimeEvidence.angleSelected(P,P+".a","angle"));
        assertFalse(TextureRuntimeEvidence.exactSetting("null",""));
        assertEquals("settings delete global angle_gl_driver_selection_values",TextureRuntimeEvidence.settingRestoreCommand(false,"null"));
        assertEquals("settings put global angle_gl_driver_selection_pkgs ''",TextureRuntimeEvidence.settingRestoreCommand(true,""));
        assertEquals("settings put global angle_gl_driver_selection_pkgs 'a'\\''b'",TextureRuntimeEvidence.settingRestoreCommand(true,"a'b"));
    }
    @Test public void readbackControlsCommitAndRestoreOnly(){
        assertTrue(TextureRuntimeEvidence.restorationConfirmed(0,3,"","",P,P,"native","native"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(1,3,"","",P,P,"native","native"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(0,3,"old","new",P,P,"native","native"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(0,3,"","",P,P,"native","angle"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(0,3,"","",P,null,"native","native"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(0,1,null,null,"null","","native","native"));
        assertFalse(TextureRuntimeEvidence.restorationConfirmed(0,2,"null","",null,null,null,null));
        assertTrue(TextureRuntimeEvidence.restorationConfirmed(0,2,"null","null",null,null,null,null));
        assertNull(TextureRuntimeEvidence.overrideRestoreCommand(null));
        assertEquals("setprop debug.angle.feature_overrides_enabled 'null'",TextureRuntimeEvidence.overrideRestoreCommand("null"));
        assertTrue(TextureRuntimeEvidence.applicationConfirmed(0,P,"a","a",P,"angle"));
        assertFalse(TextureRuntimeEvidence.applicationConfirmed(1,P,"a","a",P,"angle"));
        assertFalse(TextureRuntimeEvidence.applicationConfirmed(0,P,"a","b",P,"angle"));
        assertFalse(TextureRuntimeEvidence.applicationConfirmed(0,P,"a","a",P,"native"));
        assertFalse(TextureRuntimeEvidence.applicationConfirmed(0,P,null,"",P,"angle"));
    }
}
