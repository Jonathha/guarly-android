package com.example.cloud.features;

import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/** Existing active DNS choice and bounded confirmation policy (not restoration). */
public final class CloudNetworkPolicy {
    private CloudNetworkPolicy() {}
    private static final String[] DNS_HOSTS = {null, "one.one.one.one", "dns.google"};

    static String dnsHost(int mode) {
        return mode >= 1 && mode < DNS_HOSTS.length ? DNS_HOSTS[mode] : null;
    }

    public static boolean awaitConfirmation(BooleanSupplier confirmed, BooleanSupplier destroyed,
                                     LongSupplier uptimeMillis, LongConsumer sleep) {
        long deadline = uptimeMillis.getAsLong() + 8000L;
        while (uptimeMillis.getAsLong() < deadline && !destroyed.getAsBoolean()) {
            try {
                if (confirmed.getAsBoolean()) return true;
            } catch (RuntimeException ignored) {
                // The network may disappear between querying and reading it.
            }
            // No active network is an ordinary failed poll. It must also sleep.
            sleep.accept(500L);
        }
        return false;
    }

}
