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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.openqa.selenium.virtualauthenticator.Credential;
import org.openqa.selenium.virtualauthenticator.VirtualAuthenticator;
import org.openqa.selenium.virtualauthenticator.VirtualAuthenticatorOptions;

/**
 * A virtual WebAuthn authenticator of the {@link HtmlUnitDriver}; a {@link VirtualAuthenticator}
 * backed by the virtual authenticator of HtmlUnit.
 *
 * @author Ronald Brill
 */
public class HtmlUnitVirtualAuthenticator implements VirtualAuthenticator {

    private final org.htmlunit.webauthn.VirtualAuthenticator authenticator_;

    /**
     * Ctor.
     *
     * @param authenticator the HtmlUnit authenticator
     */
    HtmlUnitVirtualAuthenticator(final org.htmlunit.webauthn.VirtualAuthenticator authenticator) {
        authenticator_ = authenticator;
    }

    /**
     * Returns the HtmlUnit authenticator.
     *
     * @return the HtmlUnit authenticator
     */
    public org.htmlunit.webauthn.VirtualAuthenticator getHtmlUnitAuthenticator() {
        return authenticator_;
    }

    @Override
    public String getId() {
        return authenticator_.getId();
    }

    @Override
    public void addCredential(final Credential credential) {
        authenticator_.addCredential(toHtmlUnit(credential));
    }

    @Override
    public List<Credential> getCredentials() {
        final List<Credential> credentials = new ArrayList<>();
        for (final org.htmlunit.webauthn.Credential credential : authenticator_.getCredentials()) {
            credentials.add(toSelenium(credential));
        }
        return credentials;
    }

    @Override
    public void removeCredential(final byte[] credentialId) {
        authenticator_.removeCredential(credentialId);
    }

    @Override
    public void removeCredential(final String credentialId) {
        authenticator_.removeCredential(credentialId);
    }

    @Override
    public void removeAllCredentials() {
        authenticator_.removeAllCredentials();
    }

    @Override
    public void setUserVerified(final boolean verified) {
        authenticator_.setUserVerified(verified);
    }

    /**
     * Converts the Selenium options into the HtmlUnit options.
     *
     * @param options the Selenium options
     * @return the HtmlUnit options
     */
    static org.htmlunit.webauthn.VirtualAuthenticatorOptions toHtmlUnit(final VirtualAuthenticatorOptions options) {
        final Map<String, Object> map = options.toMap();
        final org.htmlunit.webauthn.VirtualAuthenticatorOptions result =
                new org.htmlunit.webauthn.VirtualAuthenticatorOptions();

        final Object protocol = map.get("protocol");
        for (final org.htmlunit.webauthn.VirtualAuthenticatorOptions.Protocol value
                : org.htmlunit.webauthn.VirtualAuthenticatorOptions.Protocol.values()) {
            if (value.getId().equals(protocol)) {
                result.setProtocol(value);
            }
        }

        final Object transport = map.get("transport");
        for (final org.htmlunit.webauthn.VirtualAuthenticatorOptions.Transport value
                : org.htmlunit.webauthn.VirtualAuthenticatorOptions.Transport.values()) {
            if (value.getId().equals(transport)) {
                result.setTransport(value);
            }
        }

        return result
                .setHasResidentKey(Boolean.TRUE.equals(map.get("hasResidentKey")))
                .setHasUserVerification(Boolean.TRUE.equals(map.get("hasUserVerification")))
                .setIsUserConsenting(Boolean.TRUE.equals(map.get("isUserConsenting")))
                .setIsUserVerified(Boolean.TRUE.equals(map.get("isUserVerified")));
    }

    private static org.htmlunit.webauthn.Credential toHtmlUnit(final Credential credential) {
        if (credential.isResidentCredential()) {
            return org.htmlunit.webauthn.Credential.createResidentCredential(credential.getId(),
                    credential.getRpId(), credential.getPrivateKey(), credential.getUserHandle(),
                    credential.getSignCount());
        }
        return org.htmlunit.webauthn.Credential.createNonResidentCredential(credential.getId(),
                credential.getRpId(), credential.getPrivateKey(), credential.getSignCount());
    }

    private static Credential toSelenium(final org.htmlunit.webauthn.Credential credential) {
        if (credential.isResidentCredential()) {
            return Credential.createResidentCredential(credential.getId(), credential.getRpId(),
                    credential.getPrivateKey(), credential.getUserHandle(), credential.getSignCount());
        }
        return Credential.createNonResidentCredential(credential.getId(), credential.getRpId(),
                credential.getPrivateKey(), credential.getSignCount());
    }
}
