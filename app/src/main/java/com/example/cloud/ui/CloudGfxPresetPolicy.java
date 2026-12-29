package com.example.cloud.ui;

/**
 * Transforms an explicitly selected graphics preset into the four existing
 * configuration values. The host owns capabilities, saved state, authorization
 * and application/recovery; a policy never performs a system operation.
 */
public interface CloudGfxPresetPolicy {
    Values resolve(int resolutionPercent, int saturationTenths, int colorOption, int fpsOption);

    final class Values {
        public final int resolutionPercent;
        public final int saturationTenths;
        public final int colorMode;
        public final int fpsMode;

        public Values(int resolutionPercent, int saturationTenths, int colorMode, int fpsMode) {
            this.resolutionPercent = resolutionPercent;
            this.saturationTenths = saturationTenths;
            this.colorMode = colorMode;
            this.fpsMode = fpsMode;
        }
    }
}
