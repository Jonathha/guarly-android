package com.example.ui.zayon.touch;

import java.util.Arrays;

/** Holds only a fresh native non-absolute-device proof, never an identity candidate. */
final class NonAbsExclusion {
    final String path;
    private final long[] stat;
    private NonAbsExclusion(String path,long[] stat){this.path=path;this.stat=stat.clone();}
    static NonAbsExclusion of(String path,long[] stat){
        return path!=null&&path.matches("/dev/input/event[0-9]{1,5}")
                &&stat!=null&&stat.length==3?new NonAbsExclusion(path,stat):null;
    }
    boolean boundTo(TouchTopologyFingerprint stamp){
        return stamp!=null&&stamp.eventMatches(path,stat[0],stat[1],stat[2]);
    }
    boolean unchanged(long[] fresh){return fresh!=null&&fresh.length==3&&Arrays.equals(stat,fresh);}
}
