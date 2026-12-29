package com.example.ui.zayon;
import org.junit.Test;
import static org.junit.Assert.*;

public class AngleTextureProfileTest {
    private static final String GAME="com.example.testgame";
    @Test public void detectsSystemAngleInAbiRootAndLegacyEglDirectory() throws Exception {
        java.io.File root=java.nio.file.Files.createTempDirectory("angle-root").toFile();
        java.io.File nested=java.nio.file.Files.createTempDirectory("angle-egl").toFile();
        java.io.File half=java.nio.file.Files.createTempDirectory("angle-half").toFile();
        try {
            assertTrue(new java.io.File(root,"libEGL_angle.so").createNewFile());
            assertFalse(AngleTextureProfile.systemLibrariesPresent(root));
            assertTrue(new java.io.File(root,"libGLESv2_angle.so").createNewFile());
            assertTrue(AngleTextureProfile.systemLibrariesPresent(root));
            java.io.File egl=new java.io.File(nested,"egl");
            assertTrue(egl.mkdir());
            assertTrue(new java.io.File(egl,"libEGL_angle.so").createNewFile());
            assertTrue(new java.io.File(egl,"libGLESv2_angle.so").createNewFile());
            assertTrue(AngleTextureProfile.systemLibrariesPresent(nested));
            assertTrue(new java.io.File(half,"egl").mkdir());
            assertTrue(new java.io.File(half,"libEGL_angle.so").createNewFile());
            assertTrue(new java.io.File(new java.io.File(half,"egl"),"libGLESv2_angle.so").createNewFile());
            assertFalse(AngleTextureProfile.systemLibrariesPresent(half));
        } finally {
            for(java.io.File dir:new java.io.File[]{root,nested,half}) {
                java.io.File egl=new java.io.File(dir,"egl");
                for(java.io.File where:new java.io.File[]{dir,egl}) {
                    new java.io.File(where,"libEGL_angle.so").delete();
                    new java.io.File(where,"libGLESv2_angle.so").delete();
                }
                egl.delete();dir.delete();
            }
        }
    }
    @Test public void extremeAppliesOnlyToRequestedPackage() {
        AngleTextureProfile p=AngleTextureProfile.create(GAME,4,true,true,"com.other.app","native","oldFeature");
        assertNotNull(p);
        assertArrayEquals(new String[]{"com.other.app,"+GAME,"native,angle","oldFeature,forceTextureLodOffset4:forceNearestFiltering:forceNearestMipFiltering"},p.after);
        assertArrayEquals(new String[]{"com.other.app","native","oldFeature"},p.before);
        assertFalse(AngleTextureProfile.apply(p.before,p.after).contains("setprop"));
    }
    @Test public void replaceExistingTargetAndKeepOtherFeatures() {
        AngleTextureProfile p=AngleTextureProfile.create(GAME,3,false,true,GAME+",com.other.app","native,angle",
                "forceTextureLodOffset4:keepMe:forceNearestFiltering,other");
        assertNotNull(p);
        assertArrayEquals(new String[]{GAME+",com.other.app","angle,angle","keepMe:forceTextureLodOffset3:forceNearestMipFiltering,other"},p.after);
    }
    @Test public void missingSettingsPadFeatureListWithoutShiftingIndex() {
        AngleTextureProfile p=AngleTextureProfile.create(GAME,4,false,false,"com.one.app,com.two.app","native,default","null");
        assertNotNull(p);assertEquals(",,forceTextureLodOffset4",p.after[2]);
        AngleTextureProfile empty=AngleTextureProfile.create(GAME,4,false,false,"null","null","null");
        assertNotNull(empty);assertEquals(GAME,empty.after[0]);
        assertTrue(AngleTextureProfile.restore(empty.before,empty.after).contains("settings delete global angle_egl_features"));
    }
    @Test public void malformedParallelListsAreNotOverwritten(){
        assertNull(AngleTextureProfile.create(GAME,4,true,true,"com.one.app","null","null"));
        assertNull(AngleTextureProfile.create(GAME,4,true,true,GAME+","+GAME,"angle,native","a,b"));
        assertNull(AngleTextureProfile.create(GAME,4,true,true,"null","null","a"));
    }
    @Test public void changedReadbackDoesNotConfirm(){
        AngleTextureProfile p=AngleTextureProfile.create(GAME,4,true,false,"null","null","null");
        assertTrue(AngleTextureProfile.matches(p.after,p.after.clone()));
        assertFalse(AngleTextureProfile.matches(p.after,p.before));
        assertFalse(AngleTextureProfile.matches(p.after,null));
    }
}
