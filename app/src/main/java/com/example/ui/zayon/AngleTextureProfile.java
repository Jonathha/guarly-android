package com.example.ui.zayon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Android 15 GraphicsEnvironment reads these three parallel per-package settings at process start.
 * This changes the selected GLES driver/features, not game files. Readback is not rendering proof. */
public final class AngleTextureProfile {
    public static final String PACKAGES = "angle_gl_driver_selection_pkgs";
    public static final String DRIVERS = "angle_gl_driver_selection_values";
    public static final String FEATURES = "angle_egl_features";
    public static final String[] KEYS = {PACKAGES, DRIVERS, FEATURES};
    private static final String LOD = "forceTextureLodOffset";
    private static final String NEAREST = "forceNearestFiltering", NEAREST_MIP = "forceNearestMipFiltering";

    /** Android ships system ANGLE in either the ABI directory itself or its egl subdirectory. */
    public static boolean systemLibrariesPresent(java.io.File abiDirectory) {
        return anglePair(abiDirectory) || anglePair(new java.io.File(abiDirectory,"egl"));
    }

    private static boolean anglePair(java.io.File directory) {
        return new java.io.File(directory,"libEGL_angle.so").isFile()
                && new java.io.File(directory,"libGLESv2_angle.so").isFile();
    }

    public final String[] before, after;
    private AngleTextureProfile(String[] before, String[] after) { this.before=before; this.after=after; }
    public static AngleTextureProfile create(String pkg, int level, boolean sharp, boolean stepped,
                                      String packages, String drivers, String features) {
        if (pkg==null || !pkg.matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+") || level<0 || level>4
                || packages==null || drivers==null || features==null) return null;
        List<String> p=list(packages), d=list(drivers), f=list(features);
        if(p.size()!=d.size() || f.size()>p.size()) return null;
        // An omitted features suffix means no override for the corresponding packages.
        while(f.size()<p.size())f.add("");
        int index=-1; Set<String> unique=new LinkedHashSet<>();
        for(int i=0;i<p.size();i++){
            if(!p.get(i).matches("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+") || !unique.add(p.get(i))
                    || d.get(i).isEmpty())return null;
            if(pkg.equals(p.get(i)))index=i;
        }
        if(index<0){index=p.size();p.add(pkg);d.add("angle");f.add("");}
        else d.set(index,"angle");
        Set<String> selected=new LinkedHashSet<>();
        for(String name:f.get(index).split(":",-1)){
            if(name.isEmpty())continue;
            if(!name.matches("[A-Za-z0-9_]+"))return null;
            if(name.matches("forceTextureLodOffset[1-4]|force_texture_lod_offset_[1-4]")
                    || name.equals(NEAREST)||name.equals(NEAREST_MIP)
                    ||name.equals("force_nearest_filtering")||name.equals("force_nearest_mip_filtering"))continue;
            selected.add(name);
        }
        if(level>0)selected.add(LOD+level);
        if(sharp)selected.add(NEAREST);
        if(stepped)selected.add(NEAREST_MIP);
        f.set(index,String.join(":",selected));
        return new AngleTextureProfile(new String[]{packages,drivers,features},
                new String[]{String.join(",",p),String.join(",",d),String.join(",",f)});
    }
    private static List<String> list(String raw){
        return new ArrayList<>(raw.isEmpty()||"null".equals(raw)?java.util.Collections.emptyList():Arrays.asList(raw.split(",",-1)));
    }
    public static String quote(String value){return "'"+value.replace("'","'\\''")+"'";}
    public static String write(String key,String value){
        return "null".equals(value)?"settings delete global "+key:
                "settings put global "+key+" "+quote(value);
    }
    public static String check(String key,String value){return "[ \"$(settings get global "+key+")\" = "+quote(value)+" ]";}
    public static String apply(String[] before,String[] after){
        List<String> checks=new ArrayList<>(),writes=new ArrayList<>();
        for(int i=0;i<KEYS.length;i++) {checks.add(check(KEYS[i],before[i]));writes.add(write(KEYS[i],after[i]));}
        return String.join(" && ",checks)+" && "+String.join(" && ",writes);
    }
    /** The watchdog and explicit restoration only undo our observed writes. If a setting changed
     * externally, do not overwrite it; an unchanged/partially applied tuple can safely be restored. */
    public static String restore(String[] before,String[] after){
        List<String> checks=new ArrayList<>(),writes=new ArrayList<>();
        for(int i=0;i<KEYS.length;i++){
            checks.add("("+check(KEYS[i],after[i])+" || "+check(KEYS[i],before[i])+")");
            writes.add(write(KEYS[i],before[i]));
        }
        // Keep the parallel lists consistent: check the tuple before writing any member.
        return String.join(" && ",checks)+" && "+String.join(" && ",writes);
    }
    public static boolean matches(String[] expected,String[] actual){return Arrays.equals(expected,actual);}
}
