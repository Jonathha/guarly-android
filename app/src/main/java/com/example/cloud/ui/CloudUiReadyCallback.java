package com.example.cloud.ui;

public interface CloudUiReadyCallback {
    void onFirstHomeDraw();

    /** Visible selected route of the verified UI; not a Home health witness. */
    default void onFirstVerifiedPresentationDraw(ProvisionalHomeRoute route) {}
}
