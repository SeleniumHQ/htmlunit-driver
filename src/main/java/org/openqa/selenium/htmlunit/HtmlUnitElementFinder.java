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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.htmlunit.Page;
import org.htmlunit.SgmlPage;
import org.htmlunit.cssparser.parser.CSSException;
import org.htmlunit.html.DomElement;
import org.htmlunit.html.DomNode;
import org.htmlunit.html.DomNodeList;
import org.htmlunit.html.HtmlAnchor;
import org.htmlunit.html.HtmlElement;
import org.htmlunit.html.HtmlPage;
import org.openqa.selenium.By;
import org.openqa.selenium.By.Remotable.Parameters;
import org.openqa.selenium.InvalidSelectorException;
import org.openqa.selenium.NoSuchElementException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.locators.RelativeLocator;
import org.openqa.selenium.support.locators.RelativeLocator.RelativeBy;

/**
 * Manages and executes element lookup strategies for {@link HtmlUnitDriver} and {@link HtmlUnitWebElement}.
 *
 * @author Martin Bartoš
 * @author Ronald Brill
 */
public class HtmlUnitElementFinder {

    private static final String INVALIDXPATHERROR = "The xpath expression '%s' cannot be evaluated";
    private static final String INVALIDSELECTIONERROR =
            "The xpath expression '%s' selected an object of type '%s' instead of a WebElement";

    private static final String FIND_ELEMENTS_JS;

    static {
        try {
            final String location =
                    String.format(
                            "/%s/%s",
                            HtmlUnitDriver.class.getPackage().getName().replace(".", "/"), "findElements.js");

            try (InputStream stream = HtmlUnitDriver.class.getResourceAsStream(location)) {
                FIND_ELEMENTS_JS = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        catch (final IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private final Map<Class<? extends By>, HtmlUnitElementLocator> finders_ = new HashMap<>();

    HtmlUnitElementFinder() {
        finders_.put(By.id("a").getClass(), new FindByID());
        finders_.put(By.name("a").getClass(), new FindByName());
        finders_.put(By.linkText("a").getClass(), new FindByLinkText());
        finders_.put(By.partialLinkText("a").getClass(), new FindByPartialLinkText());
        finders_.put(By.className("a").getClass(), new FindByClassName());
        finders_.put(By.cssSelector("a").getClass(), new FindByCssSelector());
        finders_.put(By.tagName("a").getClass(), new FindByTagName());
        finders_.put(By.xpath("//a").getClass(), new FindByXPath());

        finders_.put(RelativeLocator.with(By.id("id")).getClass(), new FindByRelativeLocator());
    }

    /**
     * Finds a single {@link WebElement} on the current page using the specified locator.
     *
     * @param driver  the {@link HtmlUnitDriver} to search with
     * @param locator the {@link By} locator to use
     * @return the first matching {@link WebElement}
     * @throws NoSuchElementException if no matching element is found
     */
    public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
        final HtmlUnitElementLocator elementLocator = finders_.get(locator.getClass());
        if (elementLocator == null) {
            return locator.findElement(driver);
        }
        return elementLocator.findElement(driver, locator);
    }

    /**
     * Finds all {@link WebElement} instances on the current page matching the specified locator.
     *
     * @param driver  the {@link HtmlUnitDriver} to search with
     * @param locator the {@link By} locator to use
     * @return a {@link List} of matching {@link WebElement} instances; may be empty if none found
     */
    public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
        final HtmlUnitElementLocator elementLocator = finders_.get(locator.getClass());
        if (elementLocator == null) {
            return locator.findElements(driver);
        }
        return elementLocator.findElements(driver, locator);
    }

    /**
     * Finds a single {@link WebElement} within the context of the specified parent element.
     *
     * @param element the parent {@link HtmlUnitWebElement} to search within
     * @param locator the {@link By} locator to use
     * @return the first matching child {@link WebElement}
     * @throws NoSuchElementException if no matching element is found
     */
    public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
        final HtmlUnitElementLocator elementLocator = finders_.get(locator.getClass());
        if (elementLocator == null) {
            return locator.findElement(element);
        }
        return elementLocator.findElement(element, locator);
    }

    /**
     * Finds all {@link WebElement} instances within the context of the specified parent element.
     *
     * @param element the parent {@link HtmlUnitWebElement} to search within
     * @param locator the {@link By} locator to use
     * @return a {@link List} of matching child {@link WebElement} instances; may be empty if none found
     */
    public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
        final HtmlUnitElementLocator elementLocator = finders_.get(locator.getClass());
        if (elementLocator == null) {
            return locator.findElements(element);
        }
        return elementLocator.findElements(element, locator);
    }

    /**
     * Locator strategy for finding elements by their {@code id} attribute.
     * <p>
     * Supports searching both on the {@link HtmlUnitDriver} page and within a
     * {@link HtmlUnitWebElement} context.
     */
    public static class FindByID extends HtmlUnitElementLocator {

        private static String checkValue(final By locator) {
            final String value = getValue(locator);

            if (value.isEmpty()) {
                throw new InvalidSelectorException("Invalid id selector; id cannot be empty");
            }
            return value;
        }

        @Override
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final SgmlPage lastPage = getLastPage(driver);
            if (!(lastPage instanceof HtmlPage htmlPage)) {
                throw new IllegalStateException("Cannot find elements by id; not on a HtmlPage (found: " + lastPage.getClass().getSimpleName() + ")");
            }

            final String id = checkValue(locator);
            final DomElement element = htmlPage.getElementById(id);

            if (element == null) {
                throw new NoSuchElementException("Unable to locate element with ID: '" + id + "'");
            }
            return driver.toWebElement(element);
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final SgmlPage lastPage = getLastPage(driver);
            if (!(lastPage instanceof HtmlPage htmlPage)) {
                throw new IllegalStateException("Cannot find elements by id; not on a HtmlPage (found: " + lastPage.getClass().getSimpleName() + ")");
            }

            final String id = checkValue(locator);
            final List<DomElement> allElements = htmlPage.getElementsById(id);
            return convertRawDomElementsToWebElements(driver, allElements);
        }

        @Override
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final String id = checkValue(locator);
            return new FindByXPath().findElement(element, By.xpath(".//*[@id = " + xpathStringLiteral(id) + "]"));
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String id = checkValue(locator);
            return new FindByXPath().findElements(element, By.xpath(".//*[@id = " + xpathStringLiteral(id) + "]"));
        }
    }

    /**
     * Locator strategy for finding elements by their {@code name} attribute.
     * <p>
     * Selenium (and with it the real browsers) handles {@code By.name} as the css selector
     * {@code *[name='value']}. To behave identically, including the handling of special characters
     * like quotes and backslashes, this locator does the same.
     * <p>
     * Supports searching both on the {@link HtmlUnitDriver} page and within a
     * {@link HtmlUnitWebElement} context.
     */
    public static class FindByName extends HtmlUnitElementLocator {

        private By toCssSelector(final By locator) {
            // same as Selenium (By.ByName) does for real browsers
            final String name = getValue(locator).replace("\\", "\\\\").replace("'", "\\'");
            return By.cssSelector("*[name='" + name + "']");
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            return new FindByCssSelector().findElements(driver, toCssSelector(locator));
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            return new FindByCssSelector().findElements(element, toCssSelector(locator));
        }
    }

    /**
     * Locator strategy for finding anchor elements (&lt;a&gt;) by their exact visible text.
     * <p>
     * Supports searching both on the {@link HtmlUnitDriver} page and within a
     * {@link HtmlUnitWebElement} context.
     */
    public static class FindByLinkText extends HtmlUnitElementLocator {

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final SgmlPage lastPage = getLastPage(driver);
            if (!(lastPage instanceof HtmlPage htmlPage)) {
                throw new IllegalStateException("Cannot find links; not on a HtmlPage (found: " + lastPage.getClass().getSimpleName() + ")");
            }

            final String expectedText = getValue(locator);
            final List<HtmlAnchor> anchors = htmlPage.getAnchors();

            final List<WebElement> toReturn = new ArrayList<>();
            for (final HtmlAnchor anchor : anchors) {
                if (expectedText.equals(anchor.asNormalizedText())) {
                    toReturn.add(driver.toWebElement(anchor));
                }
            }
            return toReturn;
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String expectedText = getValue(locator);
            final DomNodeList<HtmlElement> htmlElements = element.getElement().getElementsByTagName("a");

            final List<WebElement> toReturn = new ArrayList<>();
            for (final DomElement e : htmlElements) {
                if (expectedText.equals(e.asNormalizedText())) {
                    toReturn.add(element.getDriver().toWebElement(e));
                }
            }
            return toReturn;
        }
    }

    /**
     * Locator strategy for finding anchor elements (&lt;a&gt;) by partial visible text.
     * <p>
     * Supports searching both on the {@link HtmlUnitDriver} page and within a
     * {@link HtmlUnitWebElement} context. Matches anchors whose text contains
     * the specified substring.
     */
    public static class FindByPartialLinkText extends HtmlUnitElementLocator {

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final SgmlPage lastPage = getLastPage(driver);
            if (!(lastPage instanceof HtmlPage htmlPage)) {
                throw new IllegalStateException("Cannot find links; not on a HtmlPage (found: " + lastPage.getClass().getSimpleName() + ")");
            }

            final String expectedText = getValue(locator);
            final List<HtmlAnchor> anchors = htmlPage.getAnchors();
            final List<WebElement> toReturn = new ArrayList<>();
            for (final HtmlAnchor anchor : anchors) {
                if (anchor.asNormalizedText().contains(expectedText)) {
                    toReturn.add(driver.toWebElement(anchor));
                }
            }
            return toReturn;
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String expectedText = getValue(locator);
            final DomNodeList<HtmlElement> anchors = element.getElement().getElementsByTagName("a");

            final List<WebElement> toReturn = new ArrayList<>();
            for (final HtmlElement anchor : anchors) {
                if (anchor.asNormalizedText().contains(expectedText)) {
                    toReturn.add(element.getDriver().toWebElement(anchor));
                }
            }
            return toReturn;
        }
    }

    /**
     * Locator strategy for finding elements by their CSS class name.
     * <p>
     * Works like Selenium does for real browsers: the class name is used as a
     * CSS class selector ({@code .name}). Compound class names are rejected by
     * {@link By#className(String)} already; a class name that still contains
     * (ASCII) whitespace can't match any class token of an element, therefore
     * nothing is found. An empty class name is an invalid selector.
     * Internally, the search is delegated to {@link FindByXPath} using a
     * whitespace-delimited match on the {@code class} attribute, so special
     * characters in the class name need no escaping.
     */
    public static class FindByClassName extends HtmlUnitElementLocator {

        private static String checkValue(final By locator) {
            final String value = getValue(locator);

            if (value.isEmpty()) {
                throw new InvalidSelectorException("Invalid class selector; class name cannot be empty");
            }
            return value;
        }

        /**
         * The class attribute is split at ASCII whitespace
         * (https://infra.spec.whatwg.org/#ascii-whitespace).
         */
        private static boolean containsAsciiWhitespace(final String value) {
            return value.chars().anyMatch(c -> c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r');
        }

        private static By byClass(final String value, final String prefix) {
            final String padded = " " + value + " ";
            return By.xpath(prefix + "*[contains(concat(' ', normalize-space(@class), ' '), "
                    + xpathStringLiteral(padded) + ")]");
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final String value = checkValue(locator);
            if (containsAsciiWhitespace(value)) {
                return new ArrayList<>();
            }
            return new FindByXPath().findElements(driver, byClass(value, "//"));
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String value = checkValue(locator);
            if (containsAsciiWhitespace(value)) {
                return new ArrayList<>();
            }
            return new FindByXPath().findElements(element, byClass(value, ".//"));
        }
    }

    /**
     * Locator strategy for finding elements using CSS selectors.
     * <p>
     * This class provides methods to locate a single element or multiple elements
     * on a page or within a specific element by applying a CSS selector string.
     * If the CSS selector is invalid or does not match any {@link DomElement},
     * a {@link NoSuchElementException} is thrown.
     */
    public static class FindByCssSelector extends HtmlUnitElementLocator {

        @Override
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final String value = getValue(locator);
            final DomNode node;

            try {
                node = getLastPage(driver).querySelector(value);
            }
            catch (final CSSException ex) {
                throw new InvalidSelectorException("Unable to locate element by CSS selector: '" + value + "'", ex);
            }

            if (node instanceof DomElement domElement) {
                return driver.toWebElement(domElement);
            }

            if (node == null) {
                throw new NoSuchElementException("Unable to locate element by CSS selector: '" + value + "'");
            }

            throw new NoSuchElementException("CSS selector returned non-element node; expected DomElement for: '" + value + "'");
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final String value = getValue(locator);
            final DomNodeList<DomNode> allNodes;

            try {
                allNodes = getLastPage(driver).querySelectorAll(value);
            }
            catch (final CSSException ex) {
                throw new InvalidSelectorException("Unable to locate element by CSS selector: '" + value + "'", ex);
            }

            final List<WebElement> toReturn = new ArrayList<>();

            for (final DomNode node : allNodes) {
                if (node instanceof DomElement domElement) {
                    toReturn.add(driver.toWebElement(domElement));
                }
                else {
                    throw new NoSuchElementException("CSS selector returned non-element node; expected DomElement for: '" + value + "'");

                }
            }

            return toReturn;
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String value = getValue(locator);
            final DomNodeList<DomNode> allNodes;

            try {
                DomElement domElem = element.getElement();
                allNodes = domElem.querySelectorAll(value, domElem);
            }
            catch (final CSSException ex) {
                throw new InvalidSelectorException("Unable to locate element by CSS selector: '" + value + "'", ex);
            }

            final List<WebElement> toReturn = new ArrayList<>();

            for (final DomNode node : allNodes) {
                if (node instanceof DomElement domElement) {
                    toReturn.add(element.getDriver().toWebElement(domElement));
                }
                else {
                    throw new NoSuchElementException("CSS selector returned non-element node; expected DomElement for: '" + value + "'");
                }
            }

            return toReturn;
        }

        @Override
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final String value = getValue(locator);
            final DomNode node;

            try {
                DomElement domElem = element.getElement();
                node = domElem.querySelector(value, domElem);
            }
            catch (final CSSException ex) {
                throw new InvalidSelectorException("Unable to locate element by CSS selector: '" + value + "'", ex);
            }

            if (node instanceof DomElement domElement) {
                return element.getDriver().toWebElement(domElement);
            }

            if (node == null) {
                throw new NoSuchElementException("Unable to locate element by CSS selector: '" + value + "'");
            }

            throw new NoSuchElementException("CSS selector returned non-element node; expected DomElement for: '" + value + "'");
        }
    }

    /**
     * Locator strategy for finding elements by their tag name.
     * <p>
     * Supports searching both on the {@link HtmlUnitDriver} page and within a
     * {@link HtmlUnitWebElement} context. The wildcard {@code *} matches every element.
     */
    public static class FindByTagName extends HtmlUnitElementLocator {

        private static String checkValue(final By locator) {
            final String name = getValue(locator);
            if (name.isEmpty()) {
                throw new InvalidSelectorException("Tag name cannot be empty");
            }
            return name;
        }

        /**
         * Same matching as {@code SgmlPage.getElementsByTagName(String)}. We can't use
         * {@code DomElement.getElementsByTagName(String)} for the element context because it supports no
         * wildcard and looks at {@code HtmlElement} descendants only; e.g. the children of an svg element
         * are no {@code HtmlElement}s and would be missed.
         */
        private static boolean matches(final DomElement candidate, final String tagName,
                final boolean caseSensitive) {
            if ("*".equals(tagName)) {
                return true;
            }
            final String localName = candidate.getLocalName();
            return localName.equals(tagName) || (!caseSensitive && localName.equalsIgnoreCase(tagName));
        }

        @Override
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final String tagName = checkValue(locator);

            final Iterator<DomElement> iterator = getLastPage(driver).getElementsByTagName(tagName).iterator();
            if (iterator.hasNext()) {
                return driver.toWebElement(iterator.next());
            }
            throw new NoSuchElementException("Unable to locate element by tag name: '" + tagName + "'");
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final String tagName = checkValue(locator);

            final SgmlPage lastPage;
            try {
                lastPage = getLastPage(driver);
            }
            catch (final IllegalStateException e) {
                return Collections.emptyList();
            }

            final DomNodeList<DomElement> allElements = lastPage.getElementsByTagName(tagName);
            final List<WebElement> toReturn = new ArrayList<>(allElements.getLength());
            for (final DomElement domElement : allElements) {
                toReturn.add(driver.toWebElement(domElement));
            }
            return toReturn;
        }

        @Override
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final String tagName = checkValue(locator);

            final DomElement context = element.getElement();
            final boolean caseSensitive = context.getPage().hasCaseSensitiveTagNames();
            for (final DomElement candidate : context.getDomElementDescendants()) {
                if (matches(candidate, tagName, caseSensitive)) {
                    return element.getDriver().toWebElement(candidate);
                }
            }
            throw new NoSuchElementException("Unable to locate element by tag name: '" + tagName + "'");
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String tagName = checkValue(locator);

            final DomElement context = element.getElement();
            final boolean caseSensitive = context.getPage().hasCaseSensitiveTagNames();
            final List<WebElement> toReturn = new ArrayList<>();
            for (final DomElement candidate : context.getDomElementDescendants()) {
                if (matches(candidate, tagName, caseSensitive)) {
                    toReturn.add(element.getDriver().toWebElement(candidate));
                }
            }
            return toReturn;
        }
    }

    /**
     * Locator strategy for finding elements using XPath expressions.
     * <p>
     * This class allows locating a single element or multiple elements on a page
     * or within a specific element using an XPath query. If the XPath expression
     * is invalid or cannot be evaluated, an {@link InvalidSelectorException} is thrown.
     * If no matching elements are found, a {@link NoSuchElementException} is thrown.
     */
    public static class FindByXPath extends HtmlUnitElementLocator {

        @Override
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final Object node;
            final SgmlPage lastPage = getLastPage(driver);
            final String value = getValue(locator);

            try {
                node = lastPage.getFirstByXPath(value);
            }
            catch (final Exception ex) {
                // The xpath expression cannot be evaluated, so the expression is invalid
                throw new InvalidSelectorException(String.format(INVALIDXPATHERROR, value), ex);
            }

            if (node == null) {
                throw new NoSuchElementException("Unable to locate element by XPath: '" + value + "'");
            }
            if (node instanceof DomElement domElement) {
                return driver.toWebElement(domElement);
            }
            // The xpath expression selected something different than a WebElement.
            // The selector is therefore invalid
            throw new InvalidSelectorException(String.format(INVALIDSELECTIONERROR, value, node.getClass()));
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            final SgmlPage lastPage;
            try {
                lastPage = getLastPage(driver);
            }
            catch (final IllegalStateException e) {
                return Collections.emptyList();
            }

            final String value = getValue(locator);
            final List<?> nodes;
            try {
                nodes = lastPage.getByXPath(value);
            }
            catch (final RuntimeException ex) {
                // The xpath expression cannot be evaluated, so the expression is invalid
                throw new InvalidSelectorException(String.format(INVALIDXPATHERROR, value), ex);
            }

            final List<WebElement> toReturn = new ArrayList<>(nodes.size());
            for (final Object node : nodes) {
                // There exist elements in the nodes list which could not be converted to
                // WebElements.
                // A valid xpath selector should only select WebElements.
                if (!(node instanceof DomElement domElement)) {
                    // We only want to know the type of one invalid element so that we can give this
                    // information in the exception. We can throw the exception immediately.
                    throw new InvalidSelectorException(String.format(INVALIDSELECTIONERROR, value, node.getClass()));
                }
                toReturn.add(driver.toWebElement(domElement));
            }

            return toReturn;
        }

        @Override
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final String value = getValue(locator);
            final Object node;
            try {
                node = element.getElement().getFirstByXPath(value);
            }
            catch (final Exception ex) {
                // The xpath expression cannot be evaluated, so the expression is invalid
                throw new InvalidSelectorException(String.format(INVALIDXPATHERROR, value), ex);
            }

            if (node == null) {
                throw new NoSuchElementException("Unable to locate element by XPath: '" + value + "'");
            }
            if (node instanceof HtmlElement elem) {
                return element.getDriver().toWebElement(elem);
            }
            // The xpath selector selected something different than a WebElement. The
            // selector is therefore
            // invalid
            throw new InvalidSelectorException(
                    String.format(INVALIDSELECTIONERROR, value, node.getClass().toString()));
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            final String value = getValue(locator);
            final List<WebElement> toReturn = new ArrayList<>();

            final List<?> domElements;
            try {
                domElements = element.getElement().getByXPath(value);
            }
            catch (final Exception ex) {
                // The xpath expression cannot be evaluated, so the expression is invalid
                throw new InvalidSelectorException(String.format(INVALIDXPATHERROR, value), ex);
            }

            for (final Object e : domElements) {
                if (e instanceof DomElement domElement) {
                    toReturn.add(element.getDriver().toWebElement(domElement));
                }
                else {
                    // The xpath selector selected something different than a WebElement. The
                    // selector is
                    // therefore invalid
                    throw new InvalidSelectorException(
                            String.format(INVALIDSELECTIONERROR, value, e.getClass().toString()));
                }
            }
            return toReturn;
        }
    }

    /**
     * Base class for element locators used by {@link HtmlUnitElementFinder}.
     * <p>
     * Provides common utilities for finding elements within a page or another element,
     * as well as methods for retrieving the last loaded page and extracting values from
     * {@link By} locators.
     */
    public abstract static class HtmlUnitElementLocator {

        /**
         * Finds a single element on the given page using the provided locator.
         * <p>
         * If multiple elements match, only the first is returned. If no element is found,
         * a {@link NoSuchElementException} is thrown.
         *
         * @param driver the driver representing the browser/page context
         * @param locator the locator strategy to use
         * @return the first matching {@link WebElement}
         * @throws NoSuchElementException if no element matches the locator
         */
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final List<WebElement> toReturn = findElements(driver, locator);
            if (!toReturn.isEmpty()) {
                return toReturn.get(0);
            }
            throw new NoSuchElementException("Unable to locate element for '" + locator + "'");
        }

        /**
         * Finds multiple elements on the given page using the provided locator.
         *
         * @param driver the driver representing the browser/page context
         * @param locator the locator strategy to use
         * @return a list of matching {@link WebElement} objects
         */
        public abstract List<WebElement> findElements(HtmlUnitDriver driver, By locator);

        /**
         * Finds a single element within a specific {@link HtmlUnitWebElement}.
         * <p>
         * If multiple elements match, only the first is returned. If no element is found,
         * a {@link NoSuchElementException} is thrown.
         *
         * @param element the element within which to search
         * @param locator the locator strategy to use
         * @return the first matching {@link WebElement}
         * @throws NoSuchElementException if no element matches the locator
         */
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final List<WebElement> toReturn = findElements(element, locator);
            if (!toReturn.isEmpty()) {
                return toReturn.get(0);
            }
            throw new NoSuchElementException("Unable to locate element '" + locator + "'");
        }

        /**
         * Finds multiple elements within a specific {@link HtmlUnitWebElement}.
         *
         * @param element the element within which to search
         * @param locator the locator strategy to use
         * @return a list of matching {@link WebElement} objects
         */
        public abstract List<WebElement> findElements(HtmlUnitWebElement element, By locator);

        /**
         * Converts a {@link By} locator to a {@link By.Remotable} locator.
         *
         * @param locator the locator to convert
         * @return the remotable locator
         * @throws IllegalStateException if the locator is not remotable
         */
        protected static By.Remotable getRemotable(final By locator) {
            if (!(locator instanceof By.Remotable remotable)) {
                throw new IllegalStateException("Cannot convert locator to Remotable");
            }
            return remotable;
        }

        /**
         * Retrieves the last loaded {@link SgmlPage} from the driver.
         *
         * @param driver the driver representing the browser/page context
         * @return the last loaded {@link SgmlPage}
         * @throws IllegalStateException if the current page is not an SgmlPage
         */
        protected SgmlPage getLastPage(final HtmlUnitDriver driver) {
            final Page lastPage = driver.getCurrentWindow().lastPage();
            if (!(lastPage instanceof SgmlPage sgmlPage)) {
                throw new IllegalStateException("Current page is not a SgmlPage");
            }
            return sgmlPage;
        }

        /**
         * Extracts the string value from a remotable {@link By} locator.
         *
         * @param locator the locator from which to extract the value
         * @return the string value of the locator
         */
        protected static String getValue(final By locator) {
            final By.Remotable remote = getRemotable(locator);
            return (String) remote.getRemoteParameters().value();
        }
    }

    /**
     * Converts a list of raw {@link DomElement} objects into {@link WebElement} instances
     * using the provided {@link HtmlUnitDriver}.
     *
     * @param driver the driver used to convert DOM elements into WebElements
     * @param nodes the list of {@link DomElement} objects to convert
     * @return a list of corresponding {@link WebElement} objects
     */
    private static List<WebElement> convertRawDomElementsToWebElements(
            final HtmlUnitDriver driver, final List<DomElement> nodes) {
        final List<WebElement> toReturn = new ArrayList<>(nodes.size());

        for (final DomElement node : nodes) {
            toReturn.add(driver.toWebElement(node));
        }

        return toReturn;
    }

    /**
     * Returns an XPath string literal that safely represents {@code value},
     * regardless of whether it contains single quotes, double quotes, or both.
     *
     * <p>Strategy:
     * <ul>
     *   <li>No single quote → wrap in single quotes: {@code 'value'}</li>
     *   <li>No double quote → wrap in double quotes: {@code "value"}</li>
     *   <li>Both → split on single quotes and reassemble with XPath
     *       {@code concat()}: {@code concat('it',"'",'s ok')}</li>
     * </ul>
     */
    private static String xpathStringLiteral(final String value) {
        if (!value.contains("'")) {
            return "'" + value + "'";
        }
        if (!value.contains("\"")) {
            return "\"" + value + "\"";
        }
        // Value contains both quote types — use concat()
        final StringBuilder sb = new StringBuilder("concat(");
        final String[] parts = value.split("'", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append(",\"'\",");
            }
            sb.append("'").append(parts[i]).append("'");
        }
        sb.append(")");
        return sb.toString();
    }

    /**
     * Locator strategy for relative locators ({@code RelativeLocator.with(...)}), evaluated by a
     * JavaScript snippet in the page.
     */
    public static class FindByRelativeLocator extends HtmlUnitElementLocator {

        @Override
        @SuppressWarnings("unchecked")
        public List<WebElement> findElements(final HtmlUnitDriver driver, final By locator) {
            // Executes a JavaScript snippet to find elements according to the relative locator
            final List<WebElement> elements =
                    (List<WebElement>) driver.executeScript(FIND_ELEMENTS_JS, asParameter(locator));
            return elements == null ? Collections.emptyList() : elements;
        }

        @Override
        public List<WebElement> findElements(final HtmlUnitWebElement element, final By locator) {
            // Like Selenium, only the candidates are restricted to the descendants of the context element;
            // the elements the filters refer to (above(...), near(...), ...) may be anywhere on the page.
            final DomElement context = element.getElement();

            final List<WebElement> toReturn = new ArrayList<>();
            for (final WebElement candidate : findElements(element.getDriver(), locator)) {
                if (candidate instanceof HtmlUnitWebElement webElement) {
                    final DomElement domElement = webElement.getElement();
                    if (domElement != context && context.isAncestorOf(domElement)) {
                        toReturn.add(candidate);
                    }
                }
            }
            return toReturn;
        }

        @Override
        public WebElement findElement(final HtmlUnitDriver driver, final By locator) {
            final List<WebElement> elements = findElements(driver, locator);
            if (elements.isEmpty()) {
                throw new NoSuchElementException("Cannot locate an element using " + locator);
            }
            return elements.get(0);
        }

        @Override
        public WebElement findElement(final HtmlUnitWebElement element, final By locator) {
            final List<WebElement> elements = findElements(element, locator);
            if (elements.isEmpty()) {
                throw new NoSuchElementException("Cannot locate an element using " + locator);
            }
            return elements.get(0);
        }

        /**
         * Converts a {@link RelativeBy} locator into a parameter map suitable for JavaScript execution.
         *
         * @param locator the relative locator
         * @return a map of the locator's key and value
         */
        private static Object asParameter(final By locator) {
            final Parameters params = ((RelativeBy) locator).getRemoteParameters();
            return Map.of(params.using(), params.value());
        }
    }
}
