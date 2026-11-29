package com.vanipy.tindak;
import org.junit.Test;
import static org.junit.Assert.*;
/** Current release identity must not silently revert to the historical app. */
public class AndroidIdentityTest {
    @Test public void currentBuildUsesVanipy() {
        assertEquals("com.vanipy.tindak", BuildConfig.APPLICATION_ID);
        assertEquals("com.vanipy.tindak", MainActivity.class.getPackage().getName());
    }
}
