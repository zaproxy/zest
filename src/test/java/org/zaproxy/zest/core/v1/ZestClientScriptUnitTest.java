/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openqa.selenium.JavascriptException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.NoSuchSessionException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.zaproxy.zest.impl.ZestBasicRunner;
import org.zaproxy.zest.test.v1.ClientBasedTest;
import org.zaproxy.zest.testutils.NanoServerHandler;

/** Unit tests for {@link ZestClientScript}. */
class ZestClientScriptUnitTest extends BaseZestElementTests {

    private static final String WINDOW_HANDLE = "windowHandle";

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        return List.of(
                disabled(
                        new ZestClientScript(
                                WINDOW_HANDLE,
                                "return arguments[0];",
                                List.of("a", "b"),
                                "variableName")),
                new ZestClientScript(
                        WINDOW_HANDLE, "return arguments[0];", List.of(), "variableName"),
                new ZestClientScript(WINDOW_HANDLE, "return arguments[0];", null, "variableName"));
    }

    @Test
    void shouldNotBePassive() {
        // Given / When
        ZestClientScript clientScript = new ZestClientScript();
        // Then
        assertEquals(false, clientScript.isPassive());
    }

    @Test
    void shouldHaveNoValuesByDefault() {
        // Given / When
        ZestClientScript clientScript = new ZestClientScript();
        // Then
        assertNull(clientScript.getWindowHandle());
        assertNull(clientScript.getScript());
        assertNull(clientScript.getArguments());
        assertNull(clientScript.getVariableName());
        assertEquals(true, clientScript.isEnabled());
    }

    @Test
    void shouldConstructWithValues() {
        // Given / When
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, "script", "variableName");
        // Then
        assertEquals(WINDOW_HANDLE, clientScript.getWindowHandle());
        assertEquals("script", clientScript.getScript());
        assertNull(clientScript.getArguments());
        assertEquals("variableName", clientScript.getVariableName());
    }

    @Test
    void shouldConstructWithArguments() {
        // Given
        List<String> arguments = List.of("a", "b");
        // When
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, "script", arguments, "variableName");
        // Then
        assertEquals(WINDOW_HANDLE, clientScript.getWindowHandle());
        assertEquals("script", clientScript.getScript());
        assertEquals(arguments, clientScript.getArguments());
        assertEquals("variableName", clientScript.getVariableName());
    }

    @Test
    void shouldSetValues() {
        // Given
        List<String> arguments = List.of("a", "b");
        ZestClientScript clientScript = new ZestClientScript();
        // When
        clientScript.setWindowHandle(WINDOW_HANDLE);
        clientScript.setScript("script");
        clientScript.setArguments(arguments);
        clientScript.setVariableName("variableName");
        clientScript.setEnabled(false);
        // Then
        assertEquals(WINDOW_HANDLE, clientScript.getWindowHandle());
        assertEquals("script", clientScript.getScript());
        assertEquals(arguments, clientScript.getArguments());
        assertEquals("variableName", clientScript.getVariableName());
        assertEquals(false, clientScript.isEnabled());
    }

    @Test
    void shouldDeepCopy() {
        // Given
        ZestClientScript original =
                new ZestClientScript(WINDOW_HANDLE, "script", List.of("a", "b"), "variableName");
        original.setEnabled(false);
        // When
        ZestClientScript copy = original.deepCopy();
        // Then
        assertThat(copy).isNotSameAs(original);
        assertThat(copy.getArguments()).isNotSameAs(original.getArguments());
        assertThat(copy).usingRecursiveComparison().isEqualTo(original);
    }

    @Test
    void shouldDeepCopyWithoutArguments() {
        // Given
        ZestClientScript original = new ZestClientScript(WINDOW_HANDLE, "script", "variableName");
        // When
        ZestClientScript copy = original.deepCopy();
        // Then
        assertThat(copy).usingRecursiveComparison().isEqualTo(original);
    }

    @Test
    void shouldFailWhenInvokingWithNullRuntime() {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = null;
        // When / Then
        assertThrows(NullPointerException.class, () -> clientScript.invoke(runtime));
    }

    @Test
    void shouldFailToInvokeIfWindowHandleNotAvailable() {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = mock(ZestRuntime.class);
        // When / Then
        assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
    }

    @Test
    void shouldFailToInvokeIfClientDoesNotExecuteJavaScript() {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = mock(ZestRuntime.class);
        when(runtime.getWebDriver(WINDOW_HANDLE)).thenReturn(mock(WebDriver.class));
        // When / Then
        assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldFailToInvokeIfNoScript(String script) {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, script, null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        // When / Then
        assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
    }

    static Stream<Arguments> scriptFailures() {
        return Stream.of(
                Arguments.of(
                        new JavascriptException("error"), "Error while executing the script: "),
                Arguments.of(
                        new NoSuchSessionException("error"),
                        "Failed to execute the script in the client: "),
                Arguments.of(
                        new WebDriverException("error"),
                        "Failed to execute the script in the client: "));
    }

    @ParameterizedTest
    @MethodSource("scriptFailures")
    void shouldFailToInvokeIfScriptFails(WebDriverException exception, String messagePrefix) {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenThrow(exception);
        // When
        ZestClientFailException e =
                assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
        // Then
        assertThat(e).hasMessage(messagePrefix + "error").hasCause(exception);
    }

    @Test
    void shouldReplaceVariablesInArgumentsNotInScript() throws Exception {
        // Given
        String script = "return '{{var}}' + arguments[0] + arguments[1];";
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, script, List.of("{{var}}", "b"), null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(runtime.replaceVariablesInString("{{var}}", false)).thenReturn("value");
        // When
        clientScript.invoke(runtime);
        // Then
        verify(jsExecutor(runtime)).executeScript(script, "value", "b");
        verify(runtime, never()).replaceVariablesInString(script, false);
    }

    @Test
    void shouldExecuteScriptWithoutArguments() throws Exception {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        // When
        clientScript.invoke(runtime);
        // Then
        verify(jsExecutor(runtime)).executeScript("script", new Object[0]);
    }

    static Stream<Arguments> results() {
        return Stream.of(
                Arguments.of("string", "string"),
                Arguments.of("", ""),
                Arguments.of(1L, "1"),
                Arguments.of(1.5, "1.5"),
                Arguments.of(Boolean.TRUE, "true"),
                Arguments.of(List.of(1L, "a"), "[1,\"a\"]"),
                Arguments.of(Map.of("a", 1L), "{\"a\":1}"));
    }

    @ParameterizedTest
    @MethodSource("results")
    void shouldSetVariableWithResult(Object result, String expectedValue) throws Exception {
        // Given
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, "script", "variableName");
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenReturn(result);
        // When
        String value = clientScript.invoke(runtime);
        // Then
        assertEquals(expectedValue, value);
        verify(runtime).setVariable("variableName", expectedValue);
    }

    @Test
    void shouldNotSetVariableIfNoResult() throws Exception {
        // Given
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, "script", "variableName");
        ZestRuntime runtime = runtimeWithJsExecutor();
        // When
        String value = clientScript.invoke(runtime);
        // Then
        assertNull(value);
        verify(runtime, never()).setVariable(any(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldNotSetVariableIfNoVariableName(String variableName) throws Exception {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", variableName);
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenReturn("value");
        // When
        String value = clientScript.invoke(runtime);
        // Then
        assertEquals("value", value);
        verify(runtime, never()).setVariable(any(), any());
    }

    @Test
    void shouldNotConvertResultToJsonIfNoVariableName() throws Exception {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        Object unconvertible = new Object();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenReturn(unconvertible);
        // When
        String value = clientScript.invoke(runtime);
        // Then
        assertEquals(String.valueOf(unconvertible), value);
    }

    @Test
    void shouldFailIfResultNotConvertibleToJson() {
        // Given
        ZestClientScript clientScript =
                new ZestClientScript(WINDOW_HANDLE, "script", "variableName");
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenReturn(new Unconvertible());
        // When / Then
        assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
        verify(runtime, never()).setVariable(any(), any());
    }

    @Test
    void shouldUseExceptionTypeInMessageIfNoExceptionMessage() {
        // Given
        ZestClientScript clientScript = new ZestClientScript(WINDOW_HANDLE, "script", null);
        ZestRuntime runtime = runtimeWithJsExecutor();
        when(jsExecutor(runtime).executeScript(anyString(), any(Object[].class)))
                .thenThrow(new NoSuchSessionException((String) null));
        // When
        ZestClientFailException e =
                assertThrows(ZestClientFailException.class, () -> clientScript.invoke(runtime));
        // Then
        assertThat(e)
                .hasMessage("Failed to execute the script in the client: NoSuchSessionException");
    }

    /** A bean that fails to be converted to JSON. */
    public static class Unconvertible {

        public String getValue() {
            throw new IllegalStateException();
        }
    }

    private static ZestRuntime runtimeWithJsExecutor() {
        ZestRuntime runtime = mock(ZestRuntime.class);
        when(runtime.getWebDriver(WINDOW_HANDLE))
                .thenReturn(
                        mock(
                                WebDriver.class,
                                withSettings().extraInterfaces(JavascriptExecutor.class)));
        when(runtime.replaceVariablesInString(anyString(), anyBoolean()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        return runtime;
    }

    private static JavascriptExecutor jsExecutor(ZestRuntime runtime) {
        return (JavascriptExecutor) runtime.getWebDriver(WINDOW_HANDLE);
    }

    @Nested
    class Browser extends ClientBasedTest {

        private static final String PATH_SERVER_FILE = "/test.html";

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldAssignResultWithReplacedVariablesInArguments(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(new ZestAssignString("suffix", "-'\"\\suffix"));
            script.add(
                    new ZestClientScript(
                            WINDOW_HANDLE,
                            "return document.title + arguments[0];",
                            List.of("{{suffix}}"),
                            "result"));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result")).isEqualTo("Title-'\"\\suffix");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldAssignNumberResult(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(new ZestClientScript(WINDOW_HANDLE, "return 1 + 2;", "result"));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result")).isEqualTo("3");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldAssignJsonResult(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(
                    new ZestClientScript(
                            WINDOW_HANDLE, "return [1, 'a', {b: true}, null];", "result"));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result")).isEqualTo("[1,\"a\",{\"b\":true},null]");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldAssignElementResultAsJson(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(
                    new ZestClientScript(
                            WINDOW_HANDLE, "return document.getElementById('field');", "result"));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result"))
                    .startsWith("{\"element-6066-11e4-a52e-4f735466cecf\":\"");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldNotChangeVariableIfNoResult(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(new ZestAssignString("result", "unchanged"));
            script.add(new ZestClientScript(WINDOW_HANDLE, "document.title;", "result"));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result")).isEqualTo("unchanged");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldModifyPage(String browser) throws Exception {
            // Given
            ZestScript script = script(browser);
            script.add(new ZestAssignString("val", "changed"));
            script.add(
                    new ZestClientScript(
                            WINDOW_HANDLE,
                            "document.getElementById('field').value = arguments[0];",
                            List.of("{{val}}"),
                            null));
            ZestClientElementAssign assign =
                    new ZestClientElementAssign("result", WINDOW_HANDLE, "id", "field");
            assign.setAttribute("value");
            script.add(assign);
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(runner.getVariable("result")).isEqualTo("changed");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldFailIfScriptThrows(String browser) {
            // Given
            ZestScript script = script(browser);
            script.add(new ZestClientScript(WINDOW_HANDLE, "throw new Error('x');", "result"));
            runner = new ZestBasicRunner();
            // When
            ZestClientFailException e =
                    assertThrows(ZestClientFailException.class, () -> runner.run(script, null));
            // Then
            assertThat(e).hasMessageStartingWith("Error while executing the script: ");
        }

        private ZestScript script(String browser) {
            server.addHandler(
                    new NanoServerHandler(PATH_SERVER_FILE) {
                        @Override
                        protected Response serve(IHTTPSession session) {
                            return newFixedLengthResponse(
                                    "<html><head><title>Title</title></head><body>"
                                            + "<input id='field' value='initial'>"
                                            + "</body></html>");
                        }
                    });
            ZestScript script = new ZestScript();
            script.add(
                    new ZestClientLaunch(WINDOW_HANDLE, browser, getServerUrl(PATH_SERVER_FILE)));
            return script;
        }
    }
}
