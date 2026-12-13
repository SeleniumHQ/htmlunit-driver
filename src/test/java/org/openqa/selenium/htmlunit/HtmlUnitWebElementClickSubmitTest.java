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

import org.junit.Test;
import org.junit.runner.RunWith;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.htmlunit.junit.BrowserRunner;
import org.openqa.selenium.htmlunit.junit.BrowserRunner.Alerts;
import org.openqa.selenium.interactions.Actions;

/**
 * Tests for the events fired by {@link HtmlUnitWebElement#click()} and
 * {@link HtmlUnitWebElement#submit()} - mainly the {@code isTrusted} flag
 * and the {@code submitter}.
 *
 * <p>Real browser expectations: a WebDriver click is a user interaction,
 * the events are trusted. {@code WebElement.submit()} is implemented by Selenium
 * as a script dispatching an (untrusted) submit event followed by
 * {@code HTMLFormElement.submit()} - no button is clicked.</p>
 *
 * @author Ronald Brill
 */
@RunWith(BrowserRunner.class)
public class HtmlUnitWebElementClickSubmitTest extends WebDriverTestCase {

    private static final String FORM_LISTENERS =
            "  function init() {\n"
            + "    var f = document.getElementById('f');\n"
            + "    f.addEventListener('submit', function(e) {\n"
            + "      log('submit ' + e.isTrusted + ' ' + (e.submitter ? e.submitter.id : e.submitter));\n"
            + "      e.preventDefault();\n"
            + "    });\n"
            + "    var buttons = f.querySelectorAll('input[type=submit],button');\n"
            + "    for (var i = 0; i < buttons.length; i++) {\n"
            + "      buttons[i].addEventListener('click', function(e) {\n"
            + "        log('click ' + e.isTrusted + ' ' + e.target.id);\n"
            + "      });\n"
            + "    }\n"
            + "  }\n";

    private static String formPage(final String formContent) {
        return "<html><head>\n"
                + "<script>\n"
                + LOG_TITLE_FUNCTION
                + FORM_LISTENERS
                + "</script>\n"
                + "</head>\n"
                + "<body onload='init()'>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + formContent
                + "</form>\n"
                + "</body></html>";
    }

    /**
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("click true b")
    public void clickButtonIsTrusted() throws Exception {
        final String html = "<html><head>\n"
                + "<script>\n"
                + LOG_TITLE_FUNCTION
                + "</script>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <button id='b' type='button' onclick='log(\"click \" + event.isTrusted + \" \" + this.id)'>"
                + "button</button>\n"
                + "</body></html>";

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("b")).click();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("click true b")
    public void actionsClickButtonIsTrusted() throws Exception {
        final String html = "<html><head>\n"
                + "<script>\n"
                + LOG_TITLE_FUNCTION
                + "</script>\n"
                + "</head>\n"
                + "<body>\n"
                + "  <button id='b' type='button' onclick='log(\"click \" + event.isTrusted + \" \" + this.id)'>"
                + "button</button>\n"
                + "</body></html>";

        final WebDriver driver = loadPage2(html);
        new Actions(driver).click(driver.findElement(By.id("b"))).perform();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * Clicking a submit button submits the form; all events are trusted
     * and the submitter is the button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true s", "submit true s"})
    public void clickSubmitButton() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("s")).click();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * Clicking a submit button element submits the form; all events are trusted
     * and the submitter is the button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true b", "submit true b"})
    public void clickSubmitButtonElement() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <button id='b' type='submit' name='sub' value='go'>go</button>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("b")).click();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} called on a text field of a form having a submit button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitFromTextField() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} called on a text field of a form having a submit button element.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitFromTextFieldButtonElement() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <button id='b' type='submit' name='sub' value='go'>go</button>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} called on the form itself.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitFromForm() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("f")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} called on the submit button itself.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitFromSubmitButton() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("s")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} for a form with a hidden submit button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitHiddenSubmitButton() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go' style='display: none'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} for a form with a disabled submit button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitDisabledSubmitButton() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go' disabled>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code submit()} for a form without any submit button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitWithoutSubmitButton() throws Exception {
        final String html = formPage(
                "  <input id='t' type='text' name='q' value='abc'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * The parameters sent when using {@code submit()}; Selenium does not click
     * a submit button, so the name/value of the button is not part of the request.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("?q=abc")
    public void submitParameters() throws Exception {
        final String html = "<html><head></head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "</body></html>";
        final String second = "<html><head>\n"
                + "<script>document.title = location.search + '\\u00a7';</script>\n"
                + "</head><body></body></html>";
        getMockWebConnection().setResponse(URL_SECOND, second);

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        // the navigation is async (e.g. submit() is a script in real browsers)
        verifyTitle2(5 * DEFAULT_WAIT_TIME, driver, getExpectedAlerts());
    }

    /**
     * The parameters sent when clicking the submit button; the name/value
     * of the button is part of the request.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("?q=abc&sub=go")
    public void clickSubmitParameters() throws Exception {
        final String html = "<html><head></head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "</body></html>";
        final String second = "<html><head>\n"
                + "<script>document.title = location.search + '\\u00a7';</script>\n"
                + "</head><body></body></html>";
        getMockWebConnection().setResponse(URL_SECOND, second);

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("s")).click();

        // the navigation is async (e.g. submit() is a script in real browsers)
        verifyTitle2(5 * DEFAULT_WAIT_TIME, driver, getExpectedAlerts());
    }

    /**
     * An {@code onsubmit} handler returning {@code false} cancels the submit.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("onsubmit")
    public void submitCanceledByOnsubmitReturnFalse() throws Exception {
        final String html = "<html><head>\n"
                + "<script>\n"
                + LOG_TITLE_FUNCTION
                + "</script>\n"
                + "</head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "' onsubmit='log(\"onsubmit\"); return false;'>\n"
                + "  <input id='t' type='text' name='q' value='abc'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "</body></html>";

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * {@code HTMLFormElement.submit()} does not validate the form.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("?q=")
    public void submitDoesNotValidate() throws Exception {
        final String html = "<html><head></head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + "  <input id='t' type='text' name='q' value='' required>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "</body></html>";
        final String second = "<html><head>\n"
                + "<script>document.title = location.search + '\\u00a7';</script>\n"
                + "</head><body></body></html>";
        getMockWebConnection().setResponse(URL_SECOND, second);

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();

        // the navigation is async (e.g. submit() is a script in real browsers)
        verifyTitle2(5 * DEFAULT_WAIT_TIME, driver, getExpectedAlerts());
    }

    /**
     * Selenium looks for a form ancestor; an input associated with a form
     * only by the {@code form} attribute can't be submitted.
     *
     * @throws Exception if the test fails
     */
    @Test(expected = UnsupportedOperationException.class)
    public void submitInputAssociatedByFormAttribute() throws Exception {
        final String html = "<html><head></head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "<input id='t' type='text' name='q' value='abc' form='f'>\n"
                + "</body></html>";

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).submit();
    }

    /**
     * {@code submit()} for an element nested in a form.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit false undefined")
    public void submitFromNestedElement() throws Exception {
        final String html = formPage(
                "  <div><span id='sp'>text</span></div>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n");

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("sp")).submit();

        verifyTitle2(driver, getExpectedAlerts());
    }

    private static final String ENTER_LISTENERS =
            "  function init() {\n"
            + "    var f = document.getElementById('f');\n"
            + "    f.addEventListener('submit', function(e) {\n"
            + "      log('submit ' + e.isTrusted + ' ' + (e.submitter ? e.submitter.id : e.submitter));\n"
            + "      e.preventDefault();\n"
            + "    });\n"
            + "    var buttons = f.querySelectorAll('input[type=submit],input[type=image],button');\n"
            + "    for (var i = 0; i < buttons.length; i++) {\n"
            + "      buttons[i].addEventListener('mousedown', function(e) { log('mousedown ' + e.target.id); });\n"
            + "      buttons[i].addEventListener('mouseup', function(e) { log('mouseup ' + e.target.id); });\n"
            + "      buttons[i].addEventListener('focus', function(e) { log('focus ' + e.target.id); });\n"
            + "      buttons[i].addEventListener('click', function(e) {\n"
            + "        log('click ' + e.isTrusted + ' ' + e.target.id);\n"
            + "      });\n"
            + "    }\n"
            + "  }\n";

    private static String enterPage(final String formContent) {
        return "<html><head>\n"
                + "<script>\n"
                + LOG_TITLE_FUNCTION
                + ENTER_LISTENERS
                + "</script>\n"
                + "</head>\n"
                + "<body onload='init()'>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + formContent
                + "</form>\n"
                + "</body></html>";
    }

    private void enter(final String formContent) throws Exception {
        final WebDriver driver = loadPage2(enterPage(formContent));
        driver.findElement(By.id("t")).sendKeys("x", Keys.ENTER);

        verifyTitle2(driver, getExpectedAlerts());
    }

    /**
     * ENTER clicks the default button; there are no mouse events and the focus is not moved.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true s", "submit true s"})
    public void enterClicksDefaultButton() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "  <input id='s2' type='submit' name='sub2' value='go2'>\n");
    }

    /**
     * A button element without type attribute is a submit button.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true b", "submit true b"})
    public void enterClicksDefaultButtonWithoutType() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <button id='b' name='sub' value='go'>go</button>\n");
    }

    /**
     * The default button is the first submit button in tree order.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true b", "submit true b"})
    public void enterDefaultButtonTreeOrder() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <button id='b' type='submit' name='sub' value='go'>go</button>\n"
                + "  <input id='s' type='submit' name='sub2' value='go2'>\n");
    }

    /**
     * A hidden default button is still used.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts({"click true s", "submit true s"})
    public void enterHiddenDefaultButton() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <input id='s' type='submit' name='sub' value='go' style='display: none'>\n");
    }

    /**
     * A disabled default button prevents the implicit submission.
     *
     * @throws Exception if the test fails
     */
    @Test
    public void enterDisabledDefaultButton() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <input id='s' type='submit' name='sub' value='go' disabled>\n"
                + "  <input id='s2' type='submit' name='sub2' value='go2'>\n");
    }

    /**
     * Without a submit button, a form with only one field blocking the implicit
     * submission is submitted.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("submit true null")
    public void enterWithoutButtonOneField() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <input type='checkbox' name='c'>\n");
    }

    /**
     * Without a submit button, a form with more than one field blocking the implicit
     * submission is not submitted.
     *
     * @throws Exception if the test fails
     */
    @Test
    public void enterWithoutButtonTwoFields() throws Exception {
        enter("  <input id='t' type='text' name='q'>\n"
                + "  <input type='email' name='q2'>\n");
    }

    /**
     * The name/value of the default button is part of the request.
     *
     * @throws Exception if the test fails
     */
    @Test
    @Alerts("?q=x&sub=go")
    public void enterParameters() throws Exception {
        final String html = "<html><head></head>\n"
                + "<body>\n"
                + "<form id='f' action='" + URL_SECOND + "'>\n"
                + "  <input id='t' type='text' name='q'>\n"
                + "  <input id='s' type='submit' name='sub' value='go'>\n"
                + "</form>\n"
                + "</body></html>";
        final String second = "<html><head>\n"
                + "<script>document.title = location.search + '\\u00a7';</script>\n"
                + "</head><body></body></html>";
        getMockWebConnection().setResponse(URL_SECOND, second);

        final WebDriver driver = loadPage2(html);
        driver.findElement(By.id("t")).sendKeys("x", Keys.ENTER);

        // the navigation is async (e.g. submit() is a script in real browsers)
        verifyTitle2(5 * DEFAULT_WAIT_TIME, driver, getExpectedAlerts());
    }
}
