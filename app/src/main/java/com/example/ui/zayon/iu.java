package com.example.ui.zayon;

import java.util.Objects;

public final class iu {
    /** Transport not available before dispatch; another backend may be tried. */
    public static final int UNAVAILABLE = -1;
    /** The command may have run. Do not automatically dispatch it again. */
    public static final int UNKNOWN = -2;
    public final String a;
    public final int b;

    public iu(byte[] bArr) {
        Objects.requireNonNull(bArr);
        this.a = null;
        this.b = 1;
    }

    public iu(String str, int i) {
        this.a = str;
        this.b = i;
    }

    public iu(String str) {
        this.a = str;
        this.b = 0;
    }

    public iu(int i, String str) {
        this.b = i;
        this.a = str;
    }

    public boolean a() {
        return this.b == 0;
    }
}
