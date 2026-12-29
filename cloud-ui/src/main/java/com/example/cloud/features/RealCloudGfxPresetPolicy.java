package com.example.cloud.features;

import com.example.cloud.ui.CloudGfxPresetPolicy;

/** Mapping of the existing user-selected preset to the installed graphics contract. */
public final class RealCloudGfxPresetPolicy implements CloudGfxPresetPolicy {
    @Override
    public Values resolve(int resolutionPercent, int saturationTenths, int colorOption, int fpsOption) {
        return new Values(resolutionPercent, saturationTenths,
                colorOption == 0 ? -1 : colorOption, fpsOption >= 3 ? 4 : fpsOption);
    }
}
