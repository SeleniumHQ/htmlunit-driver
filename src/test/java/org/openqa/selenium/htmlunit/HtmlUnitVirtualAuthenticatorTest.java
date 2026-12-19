// Licensed to the Software Freedom Conservancy (SFC) under one
// or more contributor license agreements.  See the NOTICE file
// distributed with this work for additional information
// regarding copyright ownership.  The SFC licenses this file
// to you under the Apache License, Version 2.0 (the
// "License"); you may not use this file except in compliance
// with the License.  You may obtain a copy of the License at
//
//   https://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing,
// software distributed under the License is distributed on an
// "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
// KIND, either express or implied.  See the License for the
// specific language governing permissions and limitations
// under the License.

package org.openqa.selenium.htmlunit;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.fail;

import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.htmlunit.junit.BrowserRunner;
import org.openqa.selenium.htmlunit.junit.BrowserRunner.Alerts;
import org.openqa.selenium.virtualauthenticator.Credential;
import org.openqa.selenium.virtualauthenticator.HasVirtualAuthenticator;
import org.openqa.selenium.virtualauthenticator.VirtualAuthenticator;
import org.openqa.selenium.virtualauthenticator.VirtualAuthenticatorOptions;

/**
 * Tests for the virtual WebAuthn authenticators ({@link HasVirtualAuthenticator}).
 * The Firefox driver does not support virtual authenticators; the tests are skipped
 * for the real Firefox.
 *
 * @author Ronald Brill
 */
@RunWith(BrowserRunner.class)
public class HtmlUnitVirtualAuthenticatorTest extends WebDriverTestCase {

    private static final String HELPERS =
        "  function b64(buffer) {\n"
        + "    var bytes = new Uint8Array(buffer);\n"
        + "    var s = '';\n"
        + "    for (var i = 0; i < bytes.length; i++) { s += String.fromCharCode(bytes[i]); }\n"
        + "    return btoa(s).replace(/\\+/g, '-').replace(/\\//g, '_').replace(/=+$/, '');\n"
        + "  }\n"
        + "  function fromB64(value) {\n"
        + "    var s = atob(value.replace(/-/g, '+').replace(/_/g, '/'));\n"
        + "    var bytes = new Uint8Array(s.length);\n"
        + "    for (var i = 0; i < s.length; i++) { bytes[i] = s.charCodeAt(i); }\n"
        + "    return bytes;\n"
        + "  }\n"
        + "  function creationOptions() {\n"
        + "    return { challenge: new Uint8Array([1, 2, 3, 4]), rp: { name: 'HtmlUnit' },\n"
        + "             user: { id: new Uint8Array([5, 6, 7, 8]), name: 'joe', displayName: 'Joe' },\n"
        + "             pubKeyCredParams: [{ type: 'public-key', alg: -7 }] };\n"
        + "  }\n";

    private final List<Runnable> cleanup_ = new ArrayList<>();

    /**
     * The credential created by the page is available from the authenticator.
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"created", "1", "true", "localhost", "false", "0"})
    public void createCredential() throws Exception {
        final VirtualAuthenticator authenticator = addVirtualAuthenticator(new VirtualAuthenticatorOptions());

        final String js =
            "    navigator.credentials.create({ publicKey: creationOptions() })\n"
            + "      .then(function(c) { window.credentialId = c.id; log('created'); }).catch(logEx);\n";
        final WebDriver driver = loadPage2(html(js));
        verifyTitle2(DEFAULT_WAIT_TIME, driver, getExpectedAlerts()[0]);

        final String credentialId = (String) ((JavascriptExecutor) driver)
                .executeScript("return window.credentialId;");
        final List<Credential> credentials = authenticator.getCredentials();
        final String[] expected = getExpectedAlerts();
        assertEquals(expected[1], Integer.toString(credentials.size()));
        assertEquals(expected[2], Boolean.toString(
                Base64.getUrlEncoder().withoutPadding().encodeToString(credentials.get(0).getId())
                    .equals(credentialId)));
        assertEquals(expected[3], credentials.get(0).getRpId());
        assertEquals(expected[4], Boolean.toString(credentials.get(0).isResidentCredential()));
        assertEquals(expected[5], Integer.toString(credentials.get(0).getSignCount()));
    }

    /**
     * A credential added to the authenticator is used for the login; the signature counter is incremented.
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"true", "[object AuthenticatorAssertionResponse]", "1"})
    public void addCredential() throws Exception {
        final VirtualAuthenticator authenticator = addVirtualAuthenticator(new VirtualAuthenticatorOptions());

        final byte[] credentialId = {1, 2, 3, 4, 5, 6, 7, 8};
        authenticator.addCredential(
                Credential.createNonResidentCredential(credentialId, "localhost", privateKey(), 0));

        final String id = Base64.getUrlEncoder().withoutPadding().encodeToString(credentialId);
        final String js =
            "    var options = { challenge: new Uint8Array([9, 8, 7, 6]),\n"
            + "                    allowCredentials: [{ type: 'public-key', id: fromB64('" + id + "') }] };\n"
            + "    navigator.credentials.get({ publicKey: options })\n"
            + "      .then(function(a) {\n"
            + "        log(a.id == '" + id + "');\n"
            + "        log(a.response);\n"
            + "      }).catch(logEx);\n";
        final String[] expected = getExpectedAlerts();
        verifyTitle2(DEFAULT_WAIT_TIME, loadPage2(html(js)), expected[0], expected[1]);

        assertEquals(expected[2], Integer.toString(authenticator.getCredentials().get(0).getSignCount()));
    }

    /**
     * A resident credential added to the authenticator is found without allowCredentials.
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"true", "BQYHCA"})
    public void addResidentCredential() throws Exception {
        // Chrome needs user verification for a discoverable credential
        final VirtualAuthenticator authenticator = addVirtualAuthenticator(new VirtualAuthenticatorOptions()
                .setHasResidentKey(true)
                .setHasUserVerification(true)
                .setIsUserVerified(true));

        final byte[] credentialId = {1, 2, 3, 4, 5, 6, 7, 8};
        authenticator.addCredential(Credential.createResidentCredential(
                credentialId, "localhost", privateKey(), new byte[] {5, 6, 7, 8}, 0));

        final String id = Base64.getUrlEncoder().withoutPadding().encodeToString(credentialId);
        final String js =
            "    navigator.credentials.get({ publicKey: { challenge: new Uint8Array([9, 8, 7, 6]) } })\n"
            + "      .then(function(a) {\n"
            + "        log(a.id == '" + id + "');\n"
            + "        log(b64(a.response.userHandle));\n"
            + "      }).catch(logEx);\n";
        verifyTitle2(DEFAULT_WAIT_TIME, loadPage2(html(js)), getExpectedAlerts());
    }

    /**
     * The options are passed to the authenticator; an internal transport is a platform authenticator.
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"platform", "internal"})
    public void platformAuthenticator() throws Exception {
        addVirtualAuthenticator(new VirtualAuthenticatorOptions()
                .setTransport(VirtualAuthenticatorOptions.Transport.INTERNAL));

        final String js =
            "    var options = creationOptions();\n"
            + "    options.authenticatorSelection = { authenticatorAttachment: 'platform' };\n"
            + "    navigator.credentials.create({ publicKey: options })\n"
            + "      .then(function(c) {\n"
            + "        log(c.authenticatorAttachment);\n"
            + "        log(c.response.getTransports());\n"
            + "      }).catch(logEx);\n";
        verifyTitle2(DEFAULT_WAIT_TIME, loadPage2(html(js)), getExpectedAlerts());
    }

    /**
     * Credentials can be removed by id or all at once.
     * @throws Exception if the test fails
     */
    @Test
    public void removeCredentials() throws Exception {
        final VirtualAuthenticator authenticator = addVirtualAuthenticator(new VirtualAuthenticatorOptions());

        final byte[] id1 = {1, 2, 3, 4};
        final byte[] id2 = {5, 6, 7, 8};
        final byte[] id3 = {9, 10, 11, 12};
        authenticator.addCredential(Credential.createNonResidentCredential(id1, "localhost", privateKey(), 0));
        authenticator.addCredential(Credential.createNonResidentCredential(id2, "localhost", privateKey(), 0));
        authenticator.addCredential(Credential.createNonResidentCredential(id3, "localhost", privateKey(), 0));
        assertEquals(3, authenticator.getCredentials().size());

        authenticator.removeCredential(id1);
        assertEquals(2, authenticator.getCredentials().size());

        authenticator.removeCredential(Base64.getUrlEncoder().withoutPadding().encodeToString(id2));
        assertEquals(1, authenticator.getCredentials().size());
        assertArrayEquals(id3, authenticator.getCredentials().get(0).getId());

        authenticator.removeAllCredentials();
        assertEquals(0, authenticator.getCredentials().size());
    }

    /**
     * Only an authenticator of the HtmlUnitDriver can be removed from it.
     * @throws Exception if the test fails
     */
    @Test
    public void removeForeignAuthenticator() throws Exception {
        final WebDriver driver = getWebDriver();
        Assume.assumeTrue("HtmlUnitDriver only", driver instanceof HtmlUnitDriver);

        final VirtualAuthenticator foreign = new VirtualAuthenticator() {
            @Override
            public String getId() {
                return "foreign";
            }

            @Override
            public void addCredential(final Credential credential) {
                // empty
            }

            @Override
            public List<Credential> getCredentials() {
                return new ArrayList<>();
            }

            @Override
            public void removeCredential(final byte[] credentialId) {
                // empty
            }

            @Override
            public void removeCredential(final String credentialId) {
                // empty
            }

            @Override
            public void removeAllCredentials() {
                // empty
            }

            @Override
            public void setUserVerified(final boolean verified) {
                // empty
            }
        };

        try {
            ((HasVirtualAuthenticator) driver).removeVirtualAuthenticator(foreign);
            fail("IllegalArgumentException expected");
        }
        catch (final IllegalArgumentException e) {
            // expected
        }
    }

    /**
     * An added authenticator is part of the WebClient of the HtmlUnitDriver; removing it
     * removes it from the WebClient.
     * @throws Exception if the test fails
     */
    @Test
    public void webClientAuthenticators() throws Exception {
        final WebDriver driver = getWebDriver();
        Assume.assumeTrue("HtmlUnitDriver only", driver instanceof HtmlUnitDriver);

        final HtmlUnitDriver htmlUnitDriver = (HtmlUnitDriver) driver;
        final VirtualAuthenticator authenticator =
                htmlUnitDriver.addVirtualAuthenticator(new VirtualAuthenticatorOptions());
        assertEquals(1, htmlUnitDriver.getWebClient().getVirtualAuthenticators().size());
        assertEquals(authenticator.getId(),
                htmlUnitDriver.getWebClient().getVirtualAuthenticators().get(0).getId());

        htmlUnitDriver.removeVirtualAuthenticator(authenticator);
        assertEquals(0, htmlUnitDriver.getWebClient().getVirtualAuthenticators().size());
    }

    private VirtualAuthenticator addVirtualAuthenticator(final VirtualAuthenticatorOptions options) {
        final WebDriver driver = getWebDriver();
        Assume.assumeFalse("The Firefox driver does not support virtual authenticators",
                getBrowserVersion().isFirefox() && !(driver instanceof HtmlUnitDriver));

        final HasVirtualAuthenticator hasVirtualAuthenticator = (HasVirtualAuthenticator) driver;
        final VirtualAuthenticator authenticator = hasVirtualAuthenticator.addVirtualAuthenticator(options);
        cleanup_.add(() -> hasVirtualAuthenticator.removeVirtualAuthenticator(authenticator));
        return authenticator;
    }

    private static PKCS8EncodedKeySpec privateKey() throws Exception {
        final KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        return new PKCS8EncodedKeySpec(generator.generateKeyPair().getPrivate().getEncoded());
    }

    /**
     * Removes the virtual authenticators added by the test; the drivers are reused.
     */
    @After
    public void removeVirtualAuthenticators() {
        for (final Runnable runnable : cleanup_) {
            runnable.run();
        }
        cleanup_.clear();
    }

    private static String html(final String js) {
        return "<html><head><script>\n"
            + LOG_TITLE_FUNCTION
            + HELPERS
            + "  function test() {\n"
            + "    try {\n"
            + js
            + "    } catch(e) { logEx(e); }\n"
            + "  }\n"
            + "</script></head>\n"
            + "<body onload='test()'>\n"
            + "</body></html>";
    }
}
