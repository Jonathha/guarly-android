package com.example.ui.zayon;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
/** Readback/telemetry evidence only; never claims visual texture was applied. */
public final class TextureRuntimeEvidence {
    public enum Gpu { ANGLE_REPORTED, VULKAN_ONLY_REPORTED, UNKNOWN }
    private static final Pattern PROP_VALUE=Pattern.compile("[A-Za-z0-9_.,:]{0,91}");
    private static final Pattern SETPROP=Pattern.compile("^\\s*setprop\\s+debug\\.angle\\.feature_overrides_enabled\\s+(?:'([A-Za-z0-9_.,:]{0,91})'|\"([A-Za-z0-9_.,:]{0,91})\"|([A-Za-z0-9_.,:]{1,91}))\\s*;?\\s*$");
    // ws2.l strips final line terminator: @c\n is explicit empty, @c alone missing.
    static String overrideRead(int exit,String output) {
        if(exit!=0||output==null)return null;
        String[] rows=output.replace("\r\n","\n").split("\n",-1);
        if(rows.length<2||!"@c".equals(rows[0].trim()))return null;
        String value=rows[1].trim();if(!PROP_VALUE.matcher(value).matches())return null;
        int next=2;if(next<rows.length&&"@z".equals(rows[next].trim()))next++;
        for(;next<rows.length;next++)if(!rows[next].trim().isEmpty())return null;
        return value;
    }
    static String expectedOverride(String command){
        if(command==null)return null;Matcher m=SETPROP.matcher(command);if(!m.matches())return null;
        return m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3);
    }
    // A bounded, explicit marker pair distinguishes an empty setting from missing stdout.
    static String settingSnapshot(int exit,String output){
        if(exit!=0||output==null||output.length()>4*1024*1024)return null;
        String[] rows=output.replace("\r\n","\n").split("\n",-1);
        if(rows.length<3||!"@b".equals(rows[0])||!"@e".equals(rows[2]))return null;
        for(int i=3;i<rows.length;i++)if(!rows[i].isEmpty())return null;
        return rows[1];
    }
    static boolean exactSetting(String expected,String actual){return expected!=null&&expected.equals(actual);}
    static String overrideRestoreCommand(String value){
        if(value==null||!PROP_VALUE.matcher(value).matches())return null;
        return "setprop debug.angle.feature_overrides_enabled '"+value+"'";
    }
    static String settingRestoreCommand(boolean pkgs,String value){
        if(value==null||value.indexOf('\n')>=0||value.indexOf('\r')>=0||value.indexOf(0)>=0)return null;
        String key="angle_gl_driver_selection_"+(pkgs?"pkgs":"values");
        if("null".equals(value))return "settings delete global "+key;
        return "settings put global "+key+" '"+value.replace("'", "'\\''")+"'";
    }
    static boolean angleSelected(String pkg,String pkgs,String values){
        if(pkg==null||pkg.isEmpty()||pkgs==null||values==null)return false;
        String[] p=pkgs.split(",",-1),v=values.split(",",-1);if(p.length!=v.length)return false;
        int found=0;for(int i=0;i<p.length;i++){
            if(p[i].isEmpty()||v[i].isEmpty())return false;
            if(pkg.equals(p[i])){if(!"angle".equals(v[i]))return false;found++;}
        }
        return found==1;
    }
    static boolean restorationConfirmed(int exit,int mask,String oldOverride,String actualOverride,String oldPkgs,String actualPkgs,String oldValues,String actualValues){
        return exit==0&&((mask&2)==0||exactSetting(oldOverride,actualOverride))
                &&((mask&1)==0||exactSetting(oldPkgs,actualPkgs)&&exactSetting(oldValues,actualValues));
    }
    static boolean applicationConfirmed(int exit,String pkg,String expectedOverride,String actualOverride,String actualPkgs,String actualValues){
        return exit==0&&exactSetting(expectedOverride,actualOverride)&&angleSelected(pkg,actualPkgs,actualValues);
    }
    private static final class Block {
        Integer angle,gles,vulkan;boolean invalid;
        void put(String key,String val){
            if(!"angleInUse".equals(key)&&!"createdGlesContext".equals(key)&&!"createdVulkanSwapchain".equals(key))return;
            if(!"0".equals(val)&&!"1".equals(val)){invalid=true;return;}
            int n=Integer.parseInt(val);Integer prev="angleInUse".equals(key)?angle:"createdGlesContext".equals(key)?gles:vulkan;
            if(prev!=null&&prev!=n)invalid=true;
            if("angleInUse".equals(key))angle=n;else if("createdGlesContext".equals(key))gles=n;else vulkan=n;
        }
        boolean angleReported(){return !invalid&&Integer.valueOf(1).equals(angle);}
        boolean vulkanOnly(){return !invalid&&Integer.valueOf(0).equals(angle)&&Integer.valueOf(0).equals(gles)&&Integer.valueOf(1).equals(vulkan);}
    }
    public static Gpu gpu(int exit,String dump,String pkg){
        if(exit!=0||dump==null||pkg==null||pkg.isEmpty()||dump.length()>4*1024*1024)return Gpu.UNKNOWN;
        int matches=0,only=0;boolean angle=false;Block current=null;
        for(String row:dump.split("\n",-1)){
            int sep=row.indexOf('=');if(sep<0)continue;String key=row.substring(0,sep).trim(),val=row.substring(sep+1).trim();
            if("appPackageName".equals(key)){
                if(current!=null){matches++;angle|=current.angleReported();if(current.vulkanOnly())only++;}
                current=pkg.equals(val)?new Block():null;
            }else if(current!=null)current.put(key,val);
        }
        if(current!=null){matches++;angle|=current.angleReported();if(current.vulkanOnly())only++;}
        if(angle)return Gpu.ANGLE_REPORTED;
        return matches>0&&only==matches?Gpu.VULKAN_ONLY_REPORTED:Gpu.UNKNOWN;
    }
}
