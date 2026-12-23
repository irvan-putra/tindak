package com.vanipy.tindak;

import java.io.File;
import java.io.IOException;

/** Files produced by Robolectric screenshot tests, kept under the ignored app build directory. */
final class TestRenderFiles {
    private static final String OUTPUT_DIR_PROPERTY = "tindak.test.render.dir";

    private TestRenderFiles() {}

    static File outputFile(String filename) throws IOException {
        File dir = new File(System.getProperty(OUTPUT_DIR_PROPERTY, "build/test-renders"));
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new IOException("Could not create test render directory: " + dir);
        }
        return new File(dir, filename);
    }
}
