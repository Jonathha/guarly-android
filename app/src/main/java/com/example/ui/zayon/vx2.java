package com.example.ui.zayon;

import java.util.concurrent.atomic.AtomicBoolean;

/** Installed shell process handle. Catalog querying/presentation was split
 * into PlaytimeCollector and the protected CloudGameCatalog. */
public final class vx2 implements ShellProcessHandle {
    public final /* synthetic */ int h;
    public Object i;
    public Object j;

    public /* synthetic */ vx2(int i, Object obj, Object obj2, boolean z) {
        this.h = i;
        this.j = obj;
        this.i = obj2;
    }

    public /* synthetic */ vx2(Object obj, int i, Object obj2) {
        this.h = i;
        this.i = obj;
        this.j = obj2;
    }

    @Override // com.example.ui.zayon.ShellProcessHandle
    public final boolean alive() {
        return !((AtomicBoolean) this.i).get();
    }

    @Override // com.example.ui.zayon.ShellProcessHandle
    public final void close() {
        try {
            ((java.lang.Process) this.j).destroy();
        } catch (RuntimeException unused) {
        }
    }
}
