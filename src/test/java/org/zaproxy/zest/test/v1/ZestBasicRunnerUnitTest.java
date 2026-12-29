/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.test.v1;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.byLessThan;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import fi.iki.elonen.NanoHTTPD;
import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.NoSuchWindowException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriver.TargetLocator;
import org.openqa.selenium.WebDriverException;
import org.zaproxy.zest.core.v1.ZestAssignString;
import org.zaproxy.zest.core.v1.ZestClient;
import org.zaproxy.zest.core.v1.ZestClientAssignCookie;
import org.zaproxy.zest.core.v1.ZestClientElementAssign;
import org.zaproxy.zest.core.v1.ZestClientElementClear;
import org.zaproxy.zest.core.v1.ZestClientElementClick;
import org.zaproxy.zest.core.v1.ZestClientElementMouseOver;
import org.zaproxy.zest.core.v1.ZestClientElementScroll;
import org.zaproxy.zest.core.v1.ZestClientElementScrollTo;
import org.zaproxy.zest.core.v1.ZestClientElementSendKeys;
import org.zaproxy.zest.core.v1.ZestClientElementSubmit;
import org.zaproxy.zest.core.v1.ZestClientScreenshot;
import org.zaproxy.zest.core.v1.ZestClientSwitchToFrame;
import org.zaproxy.zest.core.v1.ZestClientWindowClose;
import org.zaproxy.zest.core.v1.ZestClientWindowHandle;
import org.zaproxy.zest.core.v1.ZestClientWindowOpenUrl;
import org.zaproxy.zest.core.v1.ZestClientWindowResize;
import org.zaproxy.zest.core.v1.ZestComment;
import org.zaproxy.zest.core.v1.ZestConditional;
import org.zaproxy.zest.core.v1.ZestExpressionClientElementExists;
import org.zaproxy.zest.core.v1.ZestLoopClientElements;
import org.zaproxy.zest.core.v1.ZestRequest;
import org.zaproxy.zest.core.v1.ZestResponse;
import org.zaproxy.zest.core.v1.ZestRuntime;
import org.zaproxy.zest.core.v1.ZestScript;
import org.zaproxy.zest.core.v1.ZestStatement;
import org.zaproxy.zest.impl.ZestBasicRunner;
import org.zaproxy.zest.testutils.HTTPDTestServer;
import org.zaproxy.zest.testutils.HTTPDTestServer.Request;
import org.zaproxy.zest.testutils.NanoServerHandler;

/** Unit test for {@code ZestBasicRunner}. */
class ZestBasicRunnerUnitTest extends ServerBasedTest {

    private static final String PATH_SERVER_FILE = "/test";
    private static final String PATH_SERVER_REDIRECT = "/redirect";

    private NanoServerHandler fileHandler;
    private NanoServerHandler redirectHandler;
    private HTTPDTestServer proxy;

    @BeforeEach
    void startProxy() throws IOException {
        proxy = new HTTPDTestServer(0);
        proxy.start();
    }

    @AfterEach
    void stopProxy() {
        if (proxy != null) {
            proxy.stop();
        }
    }

    @BeforeEach
    void before() {
        fileHandler =
                new NanoServerHandler(PATH_SERVER_FILE) {
                    @Override
                    protected boolean handles(IHTTPSession session) {
                        return session.getUri().endsWith(getName());
                    }

                    @Override
                    protected Response serve(IHTTPSession session) {
                        Response response =
                                newFixedLengthResponse(
                                        Response.Status.NOT_FOUND,
                                        NanoHTTPD.MIME_PLAINTEXT,
                                        "This is the response");
                        response.addHeader("Name", "value");
                        response.addHeader("Server", "abc");
                        return response;
                    }
                };
        proxy.addHandler(fileHandler);
        server.addHandler(fileHandler);

        redirectHandler =
                new NanoServerHandler(PATH_SERVER_REDIRECT) {
                    @Override
                    protected boolean handles(IHTTPSession session) {
                        return session.getUri().endsWith(getName());
                    }

                    @Override
                    protected Response serve(IHTTPSession session) {
                        Response response =
                                newFixedLengthResponse(
                                        Response.Status.REDIRECT, NanoHTTPD.MIME_PLAINTEXT, "");
                        response.addHeader("Location", PATH_SERVER_FILE);
                        return response;
                    }
                };
        proxy.addHandler(redirectHandler);
        server.addHandler(redirectHandler);
    }

    @Test
    void shouldFailToRunNonPassiveStatementsInPassiveScripts() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        script.setType(ZestScript.Type.Passive);
        script.add(new ZestRequest());
        ZestBasicRunner runner = new ZestBasicRunner();
        // When / Then
        assertThrows(
                IllegalArgumentException.class,
                () -> runner.run(script, new HashMap<String, String>()));
    }

    @Test
    void shouldSendAndReceiveHttpMessage() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_FILE));
        String method = "POST";
        request.setMethod(method);
        request.setUrl(url);
        String headers =
                "User-Agent: xyz\r\n"
                        + "Content-Type: application/x-www-form-urlencoded\r\n"
                        + "Host: "
                        + getHostPort()
                        + "\r\n"
                        + "Content-Length: 7\r\n";
        request.setHeaders(headers);
        String data = "a=b&c=d";
        request.setData(data);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getTimestamp()).isCloseTo(System.currentTimeMillis(), byLessThan(2000L));
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        assertThat(request.getHeaders()).isEqualTo(headers);
        assertThat(request.getData()).isEqualTo(data);

        ZestResponse response = runner.getLastResponse();
        assertThat(response).isNotNull();
        assertThat(response.getStatusCode()).isEqualTo(404);
        assertThat(response.getUrl()).isEqualTo(url);
        assertThat(response.getHeaders())
                .startsWith("HTTP/1.1 404 Not Found\r\n")
                .contains("Name: value\r\n")
                .contains("Server: abc\r\n");
        assertThat(response.getBody()).isEqualTo("This is the response");
    }

    @Test
    void shouldSendRequestWithoutGeneratedUserAgentHeader() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        request.setMethod("GET");
        request.setUrl(createUrl(getServerUrl(PATH_SERVER_FILE)));
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        assertThat(runner.getLastRequest().getHeaders()).doesNotContain("User-Agent");
    }

    @Test
    void shouldSendRequestWithoutGeneratedContentTypeHeader() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        request.setMethod("POST");
        request.setUrl(createUrl(getServerUrl(PATH_SERVER_FILE)));
        request.setData("Content Request Body");
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        assertThat(runner.getLastRequest().getHeaders()).doesNotContain("Content-Type");
    }

    @Test
    void shouldSendRequestWithoutGeneratedAcceptEncodingHeader() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        request.setMethod("GET");
        request.setUrl(createUrl(getServerUrl(PATH_SERVER_FILE)));
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        assertThat(runner.getLastRequest().getHeaders()).doesNotContain("Accept-Encoding");
    }

    @Test
    void shouldSendRequestWithoutGeneratedConnectionHeader() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        request.setMethod("GET");
        request.setUrl(createUrl(getServerUrl(PATH_SERVER_FILE)));
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        assertThat(runner.getLastRequest().getHeaders()).doesNotContain("Connection");
    }

    @Test
    void shouldSendPutRequestWithBody() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_FILE));
        String method = "PUT";
        request.setMethod(method);
        request.setUrl(url);
        String data = "Content Request Body";
        request.setData(data);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        assertThat(request.getData()).isEqualTo(data);
        Request actualRequest = assertThat(server.getRequests()).hasSize(1).actual().get(0);
        assertThat(actualRequest.method()).isEqualTo("PUT");
        assertThat(actualRequest.body()).isEqualTo(data);
    }

    @Test
    void shouldSendRequestThroughConfiguredProxy() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_FILE));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        runner.setProxy("localhost", proxy.getListeningPort());
        // When
        runner.run(script, new HashMap<String, String>());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        Request actualRequest = assertThat(proxy.getRequests()).hasSize(1).actual().get(0);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
    }

    @Test
    void shouldNoLongerSendRequestThroughProxyIfUnset() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_FILE));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.setProxy("localhost", proxy.getListeningPort());
        runner.run(script, Collections.emptyMap());
        runner.setProxy("", 0);
        runner.run(script, Collections.emptyMap());
        // Then
        Request actualRequest = assertThat(proxy.getRequests()).hasSize(1).actual().get(0);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
        actualRequest = assertThat(server.getRequests()).hasSize(1).actual().get(0);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
    }

    @Test
    void shouldFollowRedirectsByDefault() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_REDIRECT));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, Collections.emptyMap());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        var requests = assertThat(server.getRequests()).hasSize(2).actual();
        assertThat(requests.get(0).uri()).endsWith(PATH_SERVER_REDIRECT);
        assertThat(requests.get(1).uri()).endsWith(PATH_SERVER_FILE);
    }

    @Test
    void shouldNotFollowRedirectsIfDisabled() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_REDIRECT));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        request.setFollowRedirects(false);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        runner.run(script, Collections.emptyMap());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        Request serverRequest = assertThat(server.getRequests()).hasSize(1).actual().get(0);
        assertThat(serverRequest.uri()).isEqualTo(PATH_SERVER_REDIRECT);
    }

    @Test
    void shouldFollowRedirectsThroughConfiguredProxy() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_REDIRECT));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        runner.setProxy("localhost", proxy.getListeningPort());
        // When
        runner.run(script, Collections.emptyMap());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        var requests = assertThat(proxy.getRequests()).hasSize(2).actual();
        Request actualRequest = requests.get(0);
        assertThat(actualRequest.uri()).endsWith(PATH_SERVER_REDIRECT);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
        actualRequest = requests.get(1);
        assertThat(actualRequest.uri()).endsWith(PATH_SERVER_FILE);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
    }

    @Test
    void shouldNotFollowRedirectsIfDisabledThroughConfiguredProxy() throws Exception {
        ZestScript script = new ZestScript();
        ZestRequest request = new ZestRequest();
        URL url = createUrl(getServerUrl(PATH_SERVER_REDIRECT));
        String method = "GET";
        request.setMethod(method);
        request.setUrl(url);
        request.setFollowRedirects(false);
        script.add(request);
        ZestBasicRunner runner = new ZestBasicRunner();
        runner.setProxy("localhost", proxy.getListeningPort());
        // When
        runner.run(script, Collections.emptyMap());
        // Then
        request = runner.getLastRequest();
        assertThat(request).isNotNull();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getUrl()).isEqualTo(url);
        Request actualRequest = assertThat(proxy.getRequests()).hasSize(1).actual().get(0);
        assertThat(actualRequest.uri()).endsWith(PATH_SERVER_REDIRECT);
        assertThat(actualRequest.headers()).contains(Map.entry("host", getHostPort()));
    }

    @Test
    void shouldDefaultToNoStatementDelay() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        script.add(new ZestComment("1"));
        script.add(new ZestComment("2"));
        script.add(new ZestComment("3"));
        ZestBasicRunner runner = new ZestBasicRunner();
        // When
        long startTime = System.currentTimeMillis();
        runner.run(script, Collections.emptyMap());
        long endTime = System.currentTimeMillis();
        // Then
        assertThat(script.getStatementDelay()).isEqualTo(0);
        assertTrue(endTime - startTime < 50);
    }

    @Test
    void shouldApplyStatementDelay() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        script.add(new ZestComment("1"));
        script.add(new ZestComment("2"));
        script.add(new ZestComment("3"));
        ZestBasicRunner runner = new ZestBasicRunner();
        script.setOptions(Map.of(ZestScript.STATEMENT_DELAY_MS, "100"));
        // When
        long startTime = System.currentTimeMillis();
        runner.run(script, Collections.emptyMap());
        long endTime = System.currentTimeMillis();
        // Then
        assertThat(script.getStatementDelay()).isEqualTo(100);
        assertTrue(endTime - startTime >= 300);
    }

    @Test
    void shouldNotApplyStatementDelayToDisabledStatements() throws Exception {
        // Given
        ZestScript script = new ZestScript();
        script.add(disable(new ZestComment("1")));
        script.add(disable(new ZestComment("2")));
        script.add(disable(new ZestComment("3")));
        ZestBasicRunner runner = new ZestBasicRunner();
        script.setOptions(Map.of(ZestScript.STATEMENT_DELAY_MS, "100"));
        // When
        long startTime = System.currentTimeMillis();
        runner.run(script, Collections.emptyMap());
        long endTime = System.currentTimeMillis();
        // Then
        assertThat(script.getStatementDelay()).isEqualTo(100);
        assertTrue(endTime - startTime < 50);
    }

    /** Unit test for the window tracking of {@link ZestBasicRunner}. */
    @Nested
    class Windows {

        private ZestBasicRunner runner;

        @BeforeEach
        void setUp() {
            runner = new ZestBasicRunner();
        }

        @Test
        void shouldSwitchToBoundWindowIfNotCurrent() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            // When
            WebDriver wd = runner.getWebDriver("main");
            // Then
            assertThat(wd).isSameAs(browser.driver);
            verify(browser.targetLocator).window("w1");
            assertThat(browser.current).isEqualTo("w1");
        }

        @Test
        void shouldNotSwitchIfBoundWindowIsCurrent() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            // When
            WebDriver wd = runner.getWebDriver("main");
            // Then
            assertThat(wd).isSameAs(browser.driver);
            verify(browser.targetLocator, never()).window(anyString());
        }

        @Test
        void shouldReturnNullIfBoundWindowNoLongerExists() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup", browser.driver);
            browser.close("w2");
            browser.current = "w1";
            // When
            WebDriver wd = runner.getWebDriver("popup");
            // Then
            assertThat(wd).isNull();
            assertThat(browser.current).isEqualTo("w1");
        }

        @Test
        void shouldNotCloseOtherWindowWhenClosingHandleOfClosedWindow() throws Exception {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup", browser.driver);
            browser.close("w2");
            browser.current = "w1";
            // When
            runner.handleClient(null, new ZestClientWindowClose("popup", 0));
            // Then
            verify(browser.driver, never()).close();
            assertThat(browser.current).isEqualTo("w1");
        }

        @Test
        void shouldReturnNullForUnknownHandle() {
            assertThat(runner.getWebDriver("unknown")).isNull();
        }

        @Test
        void shouldGetNewestWindow() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            runner.getNewestWindow();
            browser.open("w3");
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isSameAs(browser.driver);
            assertThat(browser.current).isEqualTo("w3");
        }

        @Test
        void shouldKeepDiscoveryOrderRegardlessOfHandlesOrder() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w3");
            runner.getNewestWindow();
            browser.handles.clear();
            browser.handles.add("w1");
            browser.handles.add("w2");
            browser.handles.add("w3");
            // When
            runner.getNewestWindow();
            // Then
            assertThat(browser.current).isEqualTo("w2");
        }

        @Test
        void shouldOrderWindowsFoundTogetherAsListedByDriver() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w3");
            browser.open("w2");
            // When
            runner.getNewestWindow();
            // Then
            assertThat(browser.current).isEqualTo("w2");
        }

        @Test
        void shouldNotQueryWindowsWhenHandlingClients() throws Exception {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            clearInvocations(browser.driver);
            // When
            runner.handleClient(null, new NoOpClient());
            // Then
            verify(browser.driver, never()).getWindowHandles();
        }

        @Test
        void shouldSkipWindowsBoundToOtherHandles() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.open("w3");
            browser.current = "w3";
            runner.addWebDriver("popup1", browser.driver);
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isSameAs(browser.driver);
            assertThat(browser.current).isEqualTo("w2");
        }

        @Test
        void shouldSkipWindowBoundToAnyHandle() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup", browser.driver);
            browser.current = "w1";
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isNull();
            assertThat(browser.current).isEqualTo("w1");
        }

        @Test
        void shouldReturnNullIfNoUnboundWindow() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isNull();
        }

        @Test
        void shouldIgnoreClosedWindows() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            runner.getNewestWindow();
            browser.open("w3");
            runner.getNewestWindow();
            browser.close("w3");
            // When
            runner.getNewestWindow();
            // Then
            assertThat(browser.current).isEqualTo("w2");
        }

        @Test
        void shouldGetNewestWindowAcrossDrivers() {
            // Given
            FakeBrowser browser1 = new FakeBrowser("a1");
            runner.addWebDriver("main1", browser1.driver);
            FakeBrowser browser2 = new FakeBrowser("b1");
            runner.addWebDriver("main2", browser2.driver);
            browser2.open("b2");
            runner.getNewestWindow();
            browser1.open("a2");
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isSameAs(browser1.driver);
            assertThat(browser1.current).isEqualTo("a2");
        }

        @Test
        void shouldReturnNullAfterRemovingHandle() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            // When
            runner.removeWebDriver("main");
            // Then
            assertThat(runner.getWebDriver("main")).isNull();
        }

        @Test
        void shouldUseWindowOfRemovedHandleAsNewest() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup", browser.driver);
            runner.removeWebDriver("popup");
            browser.current = "w1";
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isSameAs(browser.driver);
            assertThat(browser.current).isEqualTo("w2");
        }

        @Test
        void shouldKeepWindowExcludedWhileOtherHandleBound() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup1", browser.driver);
            runner.addWebDriver("popup2", browser.driver);
            runner.removeWebDriver("popup1");
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isNull();
        }

        @Test
        void shouldDropWindowsOfDriversNoLongerBound() {
            // Given
            FakeBrowser browser1 = new FakeBrowser("a1");
            runner.addWebDriver("main1", browser1.driver);
            browser1.open("a2");
            runner.getNewestWindow();
            FakeBrowser browser2 = new FakeBrowser("b1");
            runner.addWebDriver("main2", browser2.driver);
            runner.removeWebDriver("main1");
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isNull();
        }

        @Test
        void shouldNotSwitchIfWindowUnknownWhenAdded() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            browser.current = "closed";
            runner.addWebDriver("main", browser.driver);
            browser.current = "w1";
            // When
            WebDriver wd = runner.getWebDriver("main");
            // Then
            assertThat(wd).isSameAs(browser.driver);
            verify(browser.targetLocator, never()).window(anyString());
        }

        @Test
        void shouldReturnDistinctWebDrivers() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            browser.current = "w2";
            runner.addWebDriver("popup", browser.driver);
            // When / Then
            assertThat(runner.getWebDrivers()).containsExactly(browser.driver);
        }

        @Test
        void shouldIgnoreDriversThatFailToProvideWindows() {
            // Given
            FakeBrowser browser = new FakeBrowser("w1");
            runner.addWebDriver("main", browser.driver);
            browser.open("w2");
            when(browser.driver.getWindowHandles()).thenThrow(new NoSuchWindowException("quit"));
            // When
            WebDriver wd = runner.getNewestWindow();
            // Then
            assertThat(wd).isNull();
        }

        private static class FakeBrowser {

            private final WebDriver driver;
            private final TargetLocator targetLocator;
            private final Set<String> handles = new LinkedHashSet<>();
            private String current;

            FakeBrowser(String initialWindow) {
                driver = mock(WebDriver.class, withSettings().defaultAnswer(RETURNS_DEEP_STUBS));
                targetLocator = mock(TargetLocator.class);
                when(driver.switchTo()).thenReturn(targetLocator);
                when(driver.getWindowHandles())
                        .thenAnswer(invocation -> new LinkedHashSet<>(handles));
                when(driver.getWindowHandle())
                        .thenAnswer(
                                invocation -> {
                                    if (!handles.contains(current)) {
                                        throw new NoSuchWindowException(current);
                                    }
                                    return current;
                                });
                when(targetLocator.window(anyString()))
                        .thenAnswer(
                                invocation -> {
                                    String window = invocation.getArgument(0);
                                    if (!handles.contains(window)) {
                                        throw new NoSuchWindowException(window);
                                    }
                                    current = window;
                                    return driver;
                                });
                open(initialWindow);
                current = initialWindow;
            }

            void open(String window) {
                handles.add(window);
            }

            void close(String window) {
                handles.remove(window);
            }
        }

        private static class NoOpClient extends ZestClient {

            @Override
            public String invoke(ZestRuntime runtime) {
                return null;
            }

            @Override
            public ZestStatement deepCopy() {
                return new NoOpClient();
            }

            @Override
            public boolean isPassive() {
                return true;
            }
        }
    }

    /**
     * Tests that the client statements act on the window of their handle, switching back and forth
     * between two windows of the same browser.
     */
    @Nested
    class WindowSwitchingClient extends ClientBasedTest {

        private static final String MAIN = "main";
        private static final String POPUP = "popup";

        private static final String PATH_MAIN = "/main.html";
        private static final String PATH_POPUP = "/popup.html";
        private static final String PATH_OPENED = "/opened.html";

        private static final int WAIT_FOR_MSEC = 15_000;

        @BeforeEach
        void setUp() {
            String popupUrl = "http://localhost:" + server.getListeningPort() + PATH_POPUP;
            servePage(
                    PATH_MAIN,
                    page(
                            "main",
                            "red",
                            "<li id=\"m1\">m1</li>",
                            "<button id=\"openPopup\" onclick=\"window.open('"
                                    + popupUrl
                                    + "', 'popup', 'width=600,height=500')\">Open</button>"),
                    "c=main");
            servePage(
                    PATH_POPUP,
                    page(
                            "popup",
                            "blue",
                            "<li id=\"p1\">p1</li><li id=\"p2\">p2</li>",
                            "<p id=\"popupOnly\">popup only</p>"),
                    "c=popup");
            servePage(PATH_OPENED, "<html><body><p id=\"name\">opened</p></body></html>", null);
            servePage(
                    "/mainframe.html",
                    "<html><body><p id=\"name\">main-frame</p></body></html>",
                    null);
            servePage(
                    "/popupframe.html",
                    "<html><body><p id=\"name\">popup-frame</p></body></html>",
                    null);
            runner = new ZestBasicRunner();
        }

        /**
         * A statement that changes the page, with a JavaScript expression that reads its effect.
         *
         * @param before the value before the statement, per handle.
         * @param after the value after the statement, in both windows.
         */
        record ChangingCase(
                String name,
                Function<String, ZestStatement> statement,
                String probe,
                Function<String, String> before,
                String after) {

            @Override
            public String toString() {
                return name;
            }
        }

        static Stream<ChangingCase> changingStatements() {
            return Stream.of(
                    new ChangingCase(
                            "click",
                            h -> new ZestClientElementClick(h, "id", "btn"),
                            "document.getElementById('clicked').textContent",
                            h -> "no",
                            "yes"),
                    new ChangingCase(
                            "sendKeys",
                            h -> new ZestClientElementSendKeys(h, "id", "field", "x"),
                            "document.getElementById('field').value",
                            h -> "",
                            "x"),
                    new ChangingCase(
                            "clear",
                            h -> new ZestClientElementClear(h, "id", "prefilled"),
                            "document.getElementById('prefilled').value",
                            h -> "initial",
                            ""),
                    new ChangingCase(
                            "submit",
                            h -> new ZestClientElementSubmit(h, "id", "formField"),
                            "new URLSearchParams(location.search).get('submitted') || 'no'",
                            h -> "no",
                            "yes"),
                    new ChangingCase(
                            "mouseOver",
                            h -> new ZestClientElementMouseOver(h, "id", "hover"),
                            "document.getElementById('hovered').textContent",
                            h -> "no",
                            "yes"),
                    new ChangingCase(
                            "scroll",
                            h -> new ZestClientElementScroll(h, "id", "scroller", 0, 100),
                            "String(document.getElementById('scroller').scrollTop)",
                            h -> "0",
                            "100"),
                    new ChangingCase(
                            "scrollTo",
                            h -> new ZestClientElementScrollTo(h, "id", "bottom"),
                            "String(window.scrollY > 0)",
                            h -> "false",
                            "true"),
                    new ChangingCase(
                            "openUrl",
                            h -> new ZestClientWindowOpenUrl(h, "{{openedUrl}}"),
                            "location.pathname",
                            h -> MAIN.equals(h) ? PATH_MAIN : PATH_POPUP,
                            PATH_OPENED),
                    new ChangingCase(
                            "resize",
                            h -> new ZestClientWindowResize(h, 700, 500),
                            "String(window.outerWidth === 700)",
                            h -> "false",
                            "true"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("changingStatements")
        void shouldChangeOnlyWindowOfHandle(ChangingCase c) throws Exception {
            // Given
            ZestScript script = scriptWithPopup();
            script.add(new ZestAssignString("openedUrl", getServerUrl(PATH_OPENED)));
            script.add(probe(MAIN, "main0", c.probe()));
            script.add(c.statement().apply(POPUP));
            script.add(probe(MAIN, "main1", c.probe()));
            script.add(awaitProbe(POPUP, "popup1", c.probe(), c.after()));
            script.add(c.statement().apply(MAIN));
            script.add(awaitProbe(POPUP, "popup2", c.probe(), c.after()));
            script.add(awaitProbe(MAIN, "main2", c.probe(), c.after()));
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("main0")).isEqualTo(c.before().apply(MAIN));
            assertThat(runner.getVariable("main1"))
                    .as("main changed by popup statement")
                    .isEqualTo(c.before().apply(MAIN));
            assertThat(runner.getVariable("popup1")).isEqualTo(c.after());
            assertThat(runner.getVariable("popup2")).isEqualTo(c.after());
            assertThat(runner.getVariable("main2")).isEqualTo(c.after());
        }

        /**
         * A statement that reads from the page into a variable.
         *
         * @param normalise converts the variable value into the expected value.
         */
        record ReadingCase(
                String name,
                BiFunction<String, String, List<ZestStatement>> statements,
                Function<String, String> normalise,
                String main,
                String popup) {

            @Override
            public String toString() {
                return name;
            }
        }

        static Stream<ReadingCase> readingStatements() {
            return Stream.of(
                    new ReadingCase(
                            "elementAssign",
                            (h, v) -> List.of(new ZestClientElementAssign(v, h, "id", "name")),
                            Function.identity(),
                            "main",
                            "popup"),
                    new ReadingCase(
                            "assignCookie",
                            (h, v) -> List.of(new ZestClientAssignCookie(h, v, "c")),
                            Function.identity(),
                            "main",
                            "popup"),
                    new ReadingCase(
                            "screenshot",
                            (h, v) -> List.of(new ZestClientScreenshot(h, null, v)),
                            WindowSwitchingClient::backgroundColour,
                            "red",
                            "blue"),
                    new ReadingCase(
                            "elementExists",
                            (h, v) -> {
                                ZestConditional conditional =
                                        new ZestConditional(
                                                new ZestExpressionClientElementExists(
                                                        h, "id", "popupOnly"));
                                conditional.addIf(new ZestAssignString(v, "true"));
                                conditional.addElse(new ZestAssignString(v, "false"));
                                return List.of(conditional);
                            },
                            Function.identity(),
                            "false",
                            "true"),
                    new ReadingCase(
                            "loopClientElements",
                            (h, v) -> {
                                ZestLoopClientElements loop =
                                        new ZestLoopClientElements(
                                                "item", h, "cssSelector", "li", "id");
                                loop.addStatement(new ZestAssignString(v, "{{" + v + "}}{{item}}"));
                                return List.of(new ZestAssignString(v, ""), loop);
                            },
                            Function.identity(),
                            "m1",
                            "p1p2"));
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("readingStatements")
        void shouldReadFromWindowOfHandle(ReadingCase c) throws Exception {
            // Given
            ZestScript script = scriptWithPopup();
            script.add(probe(MAIN, "prime", "'main'"));
            c.statements().apply(POPUP, "popup1").forEach(script::add);
            c.statements().apply(MAIN, "main1").forEach(script::add);
            c.statements().apply(POPUP, "popup2").forEach(script::add);
            c.statements().apply(MAIN, "main2").forEach(script::add);
            // When
            runner.run(script, null);
            // Then
            assertThat(c.normalise().apply(runner.getVariable("popup1"))).isEqualTo(c.popup());
            assertThat(c.normalise().apply(runner.getVariable("main1"))).isEqualTo(c.main());
            assertThat(c.normalise().apply(runner.getVariable("popup2"))).isEqualTo(c.popup());
            assertThat(c.normalise().apply(runner.getVariable("main2"))).isEqualTo(c.main());
        }

        @Test
        void shouldSwitchToFrameOfWindowOfHandle() throws Exception {
            // Given
            ZestScript script = scriptWithPopup();
            script.add(new ZestClientSwitchToFrame(POPUP, 0, null, false));
            script.add(new ZestClientElementAssign("popupFrame", POPUP, "id", "name"));
            script.add(new ZestClientSwitchToFrame(MAIN, 0, null, false));
            script.add(new ZestClientElementAssign("mainFrame", MAIN, "id", "name"));
            script.add(new ZestClientSwitchToFrame(POPUP, 0, null, false));
            script.add(new ZestClientElementAssign("popupFrameAgain", POPUP, "id", "name"));
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("popupFrame")).isEqualTo("popup-frame");
            assertThat(runner.getVariable("mainFrame")).isEqualTo("main-frame");
            assertThat(runner.getVariable("popupFrameAgain")).isEqualTo("popup-frame");
        }

        private ZestScript scriptWithPopup() {
            ZestScript script = new ZestScript();
            script.add(new TestClientLaunch(MAIN, PATH_MAIN));
            script.add(new ZestClientElementClick(MAIN, "id", "openPopup"));
            ZestClientWindowHandle windowHandle =
                    new ZestClientWindowHandle(POPUP, null, false, WAIT_FOR_MSEC);
            windowHandle.setNewest(true);
            script.add(windowHandle);
            // Wait for the popup to load.
            script.add(new ZestClientElementAssign("popupLoaded", POPUP, "id", "name"));
            return script;
        }

        private static String page(String name, String colour, String items, String extra) {
            return """
                    <html>
                      <head><style>html, body { background: %s; }</style></head>
                      <body>
                        <p id="name">%s</p>
                        <button id="btn"
                            onclick="document.getElementById('clicked').textContent = 'yes'">
                          Click
                        </button>
                        <span id="clicked">no</span>
                        <input id="field">
                        <input id="prefilled" value="initial">
                        <form id="form" method="GET" action="">
                          <input type="hidden" name="submitted" value="yes">
                          <input id="formField" name="f">
                        </form>
                        <span id="hover"
                            onmouseover="document.getElementById('hovered').textContent = 'yes'">
                          Hover
                        </span>
                        <span id="hovered">no</span>
                        <div id="scroller" style="height: 50px; overflow: auto">
                          <div style="height: 1000px">content</div>
                        </div>
                        <ul>%s</ul>
                        %s
                        <iframe src="/%sframe.html"></iframe>
                        <div id="bottom" style="margin-top: 5000px">bottom</div>
                      </body>
                    </html>
                    """
                    .formatted(colour, name, items, extra, name);
        }

        private void servePage(String path, String content, String cookie) {
            server.addHandler(
                    new NanoServerHandler(path) {
                        @Override
                        protected Response serve(IHTTPSession session) {
                            Response response = newFixedLengthResponse(content);
                            if (cookie != null) {
                                response.addHeader("Set-Cookie", cookie);
                            }
                            return response;
                        }
                    });
        }

        private static String backgroundColour(String screenshot) {
            try {
                BufferedImage image =
                        ImageIO.read(
                                new ByteArrayInputStream(Base64.getDecoder().decode(screenshot)));
                int rgb = image.getRGB(2, 2);
                int red = (rgb >> 16) & 0xff;
                int blue = rgb & 0xff;
                return red > blue ? "red" : "blue";
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static Probe probe(String handle, String variable, String expression) {
            return new Probe(handle, variable, expression, null);
        }

        /**
         * Like {@link #probe(String, String, String)} but waits for the expected value, for
         * statements that do not wait for their effect (e.g. submit, which navigates
         * asynchronously).
         */
        private static Probe awaitProbe(
                String handle, String variable, String expression, String expected) {
            return new Probe(handle, variable, expression, expected);
        }

        /** Evaluates a JavaScript expression in the window of the handle and assigns the result. */
        private static class Probe extends ZestClient {

            private final String handle;
            private final String variable;
            private final String expression;
            private final String expected;

            Probe(String handle, String variable, String expression, String expected) {
                this.handle = handle;
                this.variable = variable;
                this.expression = expression;
                this.expected = expected;
            }

            @Override
            public String invoke(ZestRuntime runtime) {
                long deadline = System.currentTimeMillis() + WAIT_FOR_MSEC;
                String value = evaluate(runtime);
                while (expected != null
                        && !expected.equals(value)
                        && System.currentTimeMillis() < deadline) {
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    value = evaluate(runtime);
                }
                runtime.setVariable(variable, value);
                return null;
            }

            private String evaluate(ZestRuntime runtime) {
                try {
                    return String.valueOf(
                            ((JavascriptExecutor) runtime.getWebDriver(handle))
                                    .executeScript("return " + expression + ";"));
                } catch (WebDriverException e) {
                    if (expected == null) {
                        throw e;
                    }
                    // Page might be navigating, try again.
                    return null;
                }
            }

            @Override
            public ZestStatement deepCopy() {
                return new Probe(handle, variable, expression, expected);
            }

            @Override
            public boolean isPassive() {
                return true;
            }
        }
    }

    private static ZestStatement disable(ZestStatement stmt) {
        stmt.setEnabled(false);
        return stmt;
    }

    private static URL createUrl(String value) throws MalformedURLException, URISyntaxException {
        return new URI(value).toURL();
    }
}
