package com.example;

import android.app.Application;
import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public class ActivationIntentTest {
    @Test public void coldAndExistingMainIntentsDeliverOnePendingRequestEach() {
        String extra = "com.zayon.optimize.OPEN_PAIR";
        Intent cold = new Intent().putExtra(extra, true);
        try (ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class, cold).create()) {
            MainActivity main = controller.get();
            assertTrue(main.hasPendingActivationRequest());
            assertFalse(main.getIntent().hasExtra(extra));
            assertTrue(main.consumeActivationRequest());
            assertFalse(main.consumeActivationRequest());

            Intent warm = new Intent().putExtra(extra, true);
            controller.newIntent(warm);
            assertTrue(main.hasPendingActivationRequest());
            assertFalse(main.getIntent().hasExtra(extra));
            assertTrue(main.consumeActivationRequest());
            assertFalse(main.hasPendingActivationRequest());
        }
    }
}
