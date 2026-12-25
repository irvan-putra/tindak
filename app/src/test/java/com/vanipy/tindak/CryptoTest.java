package com.vanipy.tindak;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.util.Arrays;
import java.util.Properties;
import javax.crypto.AEADBadTagException;
import org.junit.Before;
import org.junit.Test;

/**
 * The phone's half of the feed format: ECIES over P-256 with HKDF-SHA256 and
 * AES-256-GCM, decrypting what the publisher encrypted.
 *
 * The fixture in src/test/resources/feed-decrypt-fixture.properties is produced by
 * this repository's own tools/encrypt_feed.py with a throwaway key, so these
 * tests check the wire format the publisher writes rather than the Java code
 * agreeing with itself. The private key in the fixture protects nothing: it is
 * a test key for a feed that was never published.
 */
public class CryptoTest {
    private final Properties fixture = new Properties();

    @Before
    public void loadFixture() throws Exception {
        try (InputStream in = CryptoTest.class.getResourceAsStream("/feed-decrypt-fixture.properties")) {
            if (in == null) throw new IllegalStateException("fixture missing from the test classpath");
            fixture.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    public void decryptsThePayloadThePublisherWrote() throws Exception {
        PrivateKey priv = Crypto.decodePrivate(fixture.getProperty("private_key"));
        assertEquals(fixture.getProperty("plaintext"), Crypto.decrypt(fixture.getProperty("payload"), priv));
    }

    @Test
    public void generatedKeyRoundTripsThroughItsOwnEncoding() throws Exception {
        KeyPair kp = Crypto.generate();
        String encodedPrivate = Crypto.encodePrivate(kp.getPrivate());
        // The publisher is given the public half as base64url SPKI; the phone
        // stores the private half the same way and rebuilds it on every sync.
        assertEquals(kp.getPublic().getEncoded().length, Crypto.b64d(Crypto.encodePublic(kp.getPublic())).length);
        PrivateKey rebuilt = Crypto.decodePrivate(encodedPrivate);
        assertArrayEquals(kp.getPrivate().getEncoded(), rebuilt.getEncoded());
    }

    @Test
    public void anotherKeysPayloadIsRefused() throws Exception {
        // A phone paired with a different key must fail closed, not show a
        // plausible-but-wrong list: GCM authentication is what catches it.
        PrivateKey other = Crypto.generate().getPrivate();
        assertThrows(AEADBadTagException.class,
                () -> Crypto.decrypt(fixture.getProperty("payload"), other));
    }

    @Test
    public void aPayloadShorterThanTheHeaderIsRefused() {
        String tooShort = Crypto.b64e(new byte[65 + 12 + 15]);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Crypto.decrypt(tooShort, Crypto.generate().getPrivate()));
        assertEquals("payload too short", e.getMessage());
    }

    @Test
    public void anEphemeralPointWithoutItsUncompressedMarkerIsRefused() throws Exception {
        byte[] blob = Crypto.b64d(fixture.getProperty("payload"));
        blob[0] = 3; // not the uncompressed-point marker 0x04
        PrivateKey priv = Crypto.decodePrivate(fixture.getProperty("private_key"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> Crypto.decrypt(Crypto.b64e(blob), priv));
        assertEquals("bad point", e.getMessage());
    }

    @Test
    public void aTamperedCiphertextIsRefused() throws Exception {
        byte[] blob = Crypto.b64d(fixture.getProperty("payload"));
        blob[blob.length - 1] ^= 0x01; // flip one bit of the GCM tag
        PrivateKey priv = Crypto.decodePrivate(fixture.getProperty("private_key"));
        assertThrows(AEADBadTagException.class, () -> Crypto.decrypt(Crypto.b64e(blob), priv));
    }

    @Test
    public void keyDerivationMatchesThePublishersHkdf() throws Exception {
        // Same input and info as tools/encrypt_feed.py: extract with a 32-byte
        // zero salt, then one expand block. The expected bytes are that
        // Python implementation's output for ikm = 0x00..0x1f.
        byte[] ikm = new byte[32];
        for (int i = 0; i < ikm.length; i++) ikm[i] = (byte) i;
        byte[] key = Crypto.hkdf(ikm, Crypto.HKDF_INFO.getBytes(StandardCharsets.UTF_8), 32);
        assertEquals("dc93fc91362f13b387e7878f3375c7921f32ce7e9bd89b8545ec5934df56d556", hex(key));
        // A shorter key is the same block truncated, which is what len <= 32 means.
        byte[] shorter = Crypto.hkdf(ikm, Crypto.HKDF_INFO.getBytes(StandardCharsets.UTF_8), 16);
        assertArrayEquals(Arrays.copyOf(key, 16), shorter);
        assertEquals("dc93fc91362f13b387e7878f3375c792", hex(shorter));
    }

    @Test
    public void base64UrlHelpersRoundTripWithoutPadding() {
        byte[] bytes = new byte[]{(byte) 0xfb, (byte) 0xff, 0x00, 0x41};
        String encoded = Crypto.b64e(bytes);
        assertEquals("-_8AQQ", encoded);
        assertArrayEquals(bytes, Crypto.b64d(encoded));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
