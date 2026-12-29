package com.example.ui.zayon;

import android.graphics.Path;
import androidx.core.graphics.PathParser;

/** Shared 100-unit silhouette. Keep paints and animation timing local to each effect. */
public final class GuarlyMark {
    private GuarlyMark() {}

    // Upper arc, crossbar, lower arc and the two ends of the diagonal cut.
    private static final Path[] PARTS = {
        PathParser.createPathFromPathData("M10,50 C10,27.9 27.9,10 50,10 C61,10 71.4,14.4 78.9,21.8 L67.6,33 C63,28.5 56.8,25.9 50,25.9 C36.7,25.9 26,36.7 26,50 Z"),
        PathParser.createPathFromPathData("M50,44.6 H89.5 Q90.6,52 89,58.8 H50 Z"),
        PathParser.createPathFromPathData("M89,58.7 C85,76.8 69.6,90 50,90 L50,74 C60.8,74 69.7,67.8 73,58.7 Z"),
        PathParser.createPathFromPathData("M10,49.9 H26 C26,56.2 28.1,61.8 32.2,66.2 L20.9,77.4 C13.9,70.1 10,60.5 10,49.9 Z"),
        PathParser.createPathFromPathData("M50.1,90 C40.3,90 31.2,86.6 24.3,80.6 L35.6,69.4 C39.7,72.4 44.6,74 50.1,74 Z"),
    };

    public static Path part(int index) {
        return new Path(PARTS[index]);
    }

    public static Path whole() {
        Path mark = new Path();
        for (Path part : PARTS) mark.addPath(part);
        return mark;
    }
}
