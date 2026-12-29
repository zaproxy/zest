/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.NoSuchSessionException;
import org.openqa.selenium.NoSuchWindowException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriver.TargetLocator;
import org.zaproxy.zest.test.v1.TestRuntime;

/** Unit tests for {@link ZestClientWindowHandle}. */
class ZestClientWindowHandleUnitTest extends BaseZestElementTests {

    private static final String HANDLE = "handle";

    private ZestRuntime runtime;

    @BeforeEach
    void setUp() {
        runtime = mock(ZestRuntime.class);
        when(runtime.replaceVariablesInString(anyString(), anyBoolean()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        ZestClientWindowHandle element = new ZestClientWindowHandle("windowHandle", "url", true);
        element.setWaitForMsec(1000);
        element.setNewest(true);
        return List.of(element);
    }

    @Test
    void shouldHaveDefaultValues() {
        // Given / When
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "url", false);
        // Then
        assertThat(element.getWaitForMsec()).isZero();
        assertThat(element.isNewest()).isFalse();
    }

    @Test
    void shouldCreateWithWaitForMsec() {
        // Given / When
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "url", true, 1500);
        // Then
        assertThat(element.getWindowHandle()).isEqualTo(HANDLE);
        assertThat(element.getUrl()).isEqualTo("url");
        assertThat(element.isRegex()).isTrue();
        assertThat(element.getWaitForMsec()).isEqualTo(1500);
    }

    @Test
    void shouldDeepCopy() {
        // Given
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "url", true, 1500);
        element.setNewest(true);
        element.setEnabled(false);
        // When
        ZestClientWindowHandle copy = (ZestClientWindowHandle) element.deepCopy();
        // Then
        assertThat(copy).isNotSameAs(element);
        assertThat(copy.getWindowHandle()).isEqualTo(HANDLE);
        assertThat(copy.getUrl()).isEqualTo("url");
        assertThat(copy.isRegex()).isTrue();
        assertThat(copy.getWaitForMsec()).isEqualTo(1500);
        assertThat(copy.isNewest()).isTrue();
        assertThat(copy.isEnabled()).isFalse();
    }

    @Test
    void shouldBindWindowMatchingUrl() throws Exception {
        // Given
        WebDriver wd = driver("w1", "http://a.example/", "w2", "http://b.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://b.example/", false);
        // When
        String result = element.invoke(runtime);
        // Then
        assertThat(result).isEqualTo(HANDLE);
        verify(runtime).addWebDriver(HANDLE, wd);
        verify(wd.switchTo()).window("w2");
    }

    @Test
    void shouldBindWindowMatchingRegex() throws Exception {
        // Given
        WebDriver wd = driver("w1", "http://a.example/", "w2", "http://b.example/path");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, ".*b\\..*", true);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd);
    }

    @Test
    void shouldStopLookingAfterFirstMatch() throws Exception {
        // Given
        WebDriver wd1 = driver("w1", "http://a.example/");
        WebDriver wd2 = driver("w2", "http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd1, wd2));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://a.example/", false);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd1);
        verify(runtime, never()).addWebDriver(HANDLE, wd2);
        verify(wd2, never()).getWindowHandles();
    }

    @Test
    void shouldFailImmediatelyIfNoMatchAndNoWait() {
        // Given
        WebDriver wd = driver("w1", "http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://b.example/", false);
        // When / Then
        assertThrows(ZestClientFailException.class, () -> element.invoke(runtime));
        verify(runtime, times(1)).getWebDrivers();
        verify(runtime, never()).addWebDriver(anyString(), any());
    }

    @Test
    void shouldWaitForWindowMatchingUrl() throws Exception {
        // Given
        WebDriver wd1 = driver("w1", "http://a.example/");
        WebDriver wd2 = driver("w1", "http://a.example/", "w2", "http://b.example/");
        when(runtime.getWebDrivers())
                .thenReturn(List.of(wd1))
                .thenReturn(List.of(wd1))
                .thenReturn(List.of(wd2));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://b.example/", false, 5000);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime, times(3)).getWebDrivers();
        verify(runtime).addWebDriver(HANDLE, wd2);
    }

    @Test
    void shouldFailAfterWaitingForWindow() {
        // Given
        WebDriver wd = driver("w1", "http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://b.example/", false, 500);
        long start = System.currentTimeMillis();
        // When / Then
        assertThrows(ZestClientFailException.class, () -> element.invoke(runtime));
        assertThat(System.currentTimeMillis() - start).isGreaterThanOrEqualTo(500);
        verify(runtime, atLeast(2)).getWebDrivers();
        verify(runtime, never()).addWebDriver(anyString(), any());
    }

    @Test
    void shouldBindNewestWindow() throws Exception {
        // Given
        WebDriver wd = mock(WebDriver.class);
        when(runtime.getNewestWindow()).thenReturn(wd);
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "ignored", false);
        element.setNewest(true);
        // When
        String result = element.invoke(runtime);
        // Then
        assertThat(result).isEqualTo(HANDLE);
        verify(runtime).addWebDriver(HANDLE, wd);
        verify(runtime, never()).getWebDrivers();
    }

    @Test
    void shouldIgnoreUrlInNewestMode() throws Exception {
        // Given
        WebDriver wd = mock(WebDriver.class);
        when(runtime.getNewestWindow()).thenReturn(wd);
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, true);
        element.setNewest(true);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd);
    }

    @Test
    void shouldFailIfNoNewestWindowAndNoWait() {
        // Given
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, false);
        element.setNewest(true);
        // When
        ZestClientFailException e =
                assertThrows(ZestClientFailException.class, () -> element.invoke(runtime));
        // Then
        assertThat(e.getMessage()).contains("newest");
        verify(runtime, times(1)).getNewestWindow();
        verify(runtime, never()).addWebDriver(anyString(), any());
    }

    @Test
    void shouldWaitForNewestWindow() throws Exception {
        // Given
        WebDriver wd = mock(WebDriver.class);
        when(runtime.getNewestWindow()).thenReturn(null, null, wd);
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, false, 5000);
        element.setNewest(true);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime, times(3)).getNewestWindow();
        verify(runtime).addWebDriver(HANDLE, wd);
    }

    @Test
    void shouldKeepWaitingIfNewestWindowClosesWhenFound() throws Exception {
        // Given
        WebDriver closed = mock(WebDriver.class);
        when(closed.getCurrentUrl()).thenThrow(new NoSuchWindowException("w2"));
        WebDriver wd = mock(WebDriver.class);
        when(runtime.getNewestWindow()).thenReturn(closed, wd);
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, false, 5000);
        element.setNewest(true);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime, times(2)).getNewestWindow();
        verify(runtime).addWebDriver(HANDLE, wd);
        verify(runtime, never()).addWebDriver(HANDLE, closed);
    }

    @Test
    void shouldSerializeAndDeserializeYaml() {
        // Given
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "url", true, 1500);
        element.setNewest(true);
        // When
        ZestClientWindowHandle converted =
                (ZestClientWindowHandle) ZestYaml.fromString(ZestYaml.toString(element));
        // Then
        assertThat(converted.getWaitForMsec()).isEqualTo(1500);
        assertThat(converted.isNewest()).isTrue();
    }

    @Test
    void shouldReplaceVariablesInUrl() throws Exception {
        // Given
        WebDriver wd = driver("w1", "http://a.example/", "w2", "http://b.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        when(runtime.replaceVariablesInString("{{url}}", true)).thenReturn("http://b.example/");
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, "{{url}}", false);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd);
        verify(wd.switchTo()).window("w2");
    }

    @Test
    void shouldNotWaitIfWaitForMsecIsNegative() {
        // Given
        WebDriver wd = driver("w1", "http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://b.example/", false, -1);
        // When / Then
        assertThrows(ZestClientFailException.class, () -> element.invoke(runtime));
        verify(runtime, times(1)).getWebDrivers();
    }

    @Test
    void shouldFailAndKeepInterruptFlagIfInterruptedWhileWaiting() {
        // Given
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, false, 60_000);
        element.setNewest(true);
        Thread.currentThread().interrupt();
        try {
            // When / Then
            assertThrows(ZestClientFailException.class, () -> element.invoke(runtime));
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            verify(runtime, times(1)).getNewestWindow();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void shouldSkipDriverFailingToProvideWindows() throws Exception {
        // Given
        WebDriver failing = mock(WebDriver.class);
        when(failing.getWindowHandles()).thenThrow(new NoSuchSessionException("quit"));
        WebDriver wd = driver("w1", "http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(failing, wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://a.example/", false);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd);
    }

    @Test
    void shouldSkipWindowFailingToSwitch() throws Exception {
        // Given
        WebDriver wd = driver("w1", "http://a.example/", "w2", "http://a.example/");
        when(wd.switchTo().window("w1")).thenThrow(new NoSuchWindowException("w1"));
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://a.example/", false);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime).addWebDriver(HANDLE, wd);
        assertThat(wd.getWindowHandle()).isEqualTo("w2");
    }

    @Test
    void shouldRetryAfterWindowFailureWhileWaiting() throws Exception {
        // Given
        WebDriver wd = driver("w1", "http://a.example/");
        when(wd.getCurrentUrl())
                .thenThrow(new NoSuchWindowException("w1"))
                .thenReturn("http://a.example/");
        when(runtime.getWebDrivers()).thenReturn(List.of(wd));
        ZestClientWindowHandle element =
                new ZestClientWindowHandle(HANDLE, "http://a.example/", false, 5000);
        // When
        element.invoke(runtime);
        // Then
        verify(runtime, times(2)).getWebDrivers();
        verify(runtime).addWebDriver(HANDLE, wd);
    }

    @Test
    void shouldFailNewestModeIfRuntimeDoesNotSupportIt() {
        // Given
        ZestClientWindowHandle element = new ZestClientWindowHandle(HANDLE, null, false);
        element.setNewest(true);
        // When / Then
        assertThrows(ZestClientFailException.class, () -> element.invoke(new TestRuntime()));
    }

    /**
     * Creates a mocked {@code WebDriver} with the given windows.
     *
     * @param windows pairs of window handle and URL.
     */
    private static WebDriver driver(String... windows) {
        WebDriver wd = mock(WebDriver.class);
        TargetLocator targetLocator = mock(TargetLocator.class);
        when(wd.switchTo()).thenReturn(targetLocator);
        Set<String> handles = new LinkedHashSet<>();
        String[] current = {null};
        for (int i = 0; i < windows.length; i += 2) {
            String handle = windows[i];
            handles.add(handle);
            when(targetLocator.window(handle))
                    .thenAnswer(
                            invocation -> {
                                current[0] = handle;
                                return wd;
                            });
        }
        when(wd.getWindowHandles()).thenReturn(handles);
        when(wd.getWindowHandle()).thenAnswer(invocation -> current[0]);
        when(wd.getCurrentUrl())
                .thenAnswer(
                        invocation -> {
                            for (int i = 0; i < windows.length; i += 2) {
                                if (windows[i].equals(current[0])) {
                                    return windows[i + 1];
                                }
                            }
                            return null;
                        });
        return wd;
    }
}
