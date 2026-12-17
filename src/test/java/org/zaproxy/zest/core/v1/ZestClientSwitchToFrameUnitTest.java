/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openqa.selenium.By;
import org.openqa.selenium.NoSuchFrameException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.zaproxy.zest.impl.ZestBasicRunner;
import org.zaproxy.zest.test.v1.ClientBasedTest;
import org.zaproxy.zest.testutils.NanoServerHandler;

/** Unit tests for {@link ZestClientSwitchToFrame}. */
class ZestClientSwitchToFrameUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        return List.of(new ZestClientSwitchToFrame("windowHandle", 1, "frame", true, 2));
    }

    @Test
    void shouldNotWaitByDefault() {
        // Given / When
        ZestClientSwitchToFrame switchToFrame = new ZestClientSwitchToFrame();
        // Then
        assertThat(switchToFrame.getWaitForMsec()).isZero();
    }

    @Test
    void shouldNotWaitWithConstructorWithoutWait() {
        // Given / When
        ZestClientSwitchToFrame switchToFrame =
                new ZestClientSwitchToFrame("windowHandle", 1, "frame", false);
        // Then
        assertThat(switchToFrame.getWaitForMsec()).isZero();
    }

    @Test
    void shouldCreateWithWait() {
        // Given / When
        ZestClientSwitchToFrame switchToFrame =
                new ZestClientSwitchToFrame("windowHandle", 1, "frame", false, 1000);
        // Then
        assertThat(switchToFrame.getWaitForMsec()).isEqualTo(1000);
    }

    @Test
    void shouldSetWaitForMsec() {
        // Given
        ZestClientSwitchToFrame switchToFrame = new ZestClientSwitchToFrame();
        // When
        switchToFrame.setWaitForMsec(1000);
        // Then
        assertThat(switchToFrame.getWaitForMsec()).isEqualTo(1000);
    }

    @Test
    void shouldDeepCopy() {
        // Given
        ZestClientSwitchToFrame switchToFrame =
                new ZestClientSwitchToFrame("windowHandle", 1, "frame", true, 1000);
        switchToFrame.setEnabled(false);
        // When
        ZestClientSwitchToFrame copy = (ZestClientSwitchToFrame) switchToFrame.deepCopy();
        // Then
        assertThat(copy.isEnabled()).isFalse();
        assertThat(copy.getWindowHandle()).isEqualTo("windowHandle");
        assertThat(copy.getFrameIndex()).isEqualTo(1);
        assertThat(copy.getFrameName()).isEqualTo("frame");
        assertThat(copy.isParent()).isTrue();
        assertThat(copy.getWaitForMsec()).isEqualTo(1000);
    }

    @Nested
    class DynamicFrame extends ClientBasedTest {

        private static final String WINDOW_HANDLE = "windowHandle";
        private static final String PATH_SERVER_FILE = "/test.html";
        private static final String FRAME_CONTENT = "in frame";

        static Stream<Arguments> cases() {
            return Stream.of("Firefox", "Chrome")
                    .flatMap(
                            browser ->
                                    Stream.of(
                                            Arguments.of(browser, 0, null),
                                            Arguments.of(browser, -1, "frame")));
        }

        @ParameterizedTest(name = "{0} index={1} name={2}")
        @MethodSource("cases")
        void shouldWaitForFrame(String browser, int index, String name) throws Exception {
            // Given
            ZestScript script =
                    setup(browser, 500, new ZestClientSwitchToFrame("", index, name, false, 5000));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, null);
            // Then
            assertThat(frameContent()).isEqualTo(FRAME_CONTENT);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Firefox", "Chrome"})
        void shouldWaitForFrameWithNameFromVariable(String browser) throws Exception {
            // Given
            ZestScript script =
                    setup(
                            browser,
                            500,
                            new ZestClientSwitchToFrame("", -1, "{{frameVar}}", false, 5000));
            runner = new ZestBasicRunner();
            // When
            runner.run(script, Map.of("frameVar", "frame"));
            // Then
            assertThat(frameContent()).isEqualTo(FRAME_CONTENT);
        }

        @ParameterizedTest(name = "{0} index={1} name={2}")
        @MethodSource("cases")
        void shouldFailIfFrameNotAvailableInTime(String browser, int index, String name) {
            // Given
            ZestClientSwitchToFrame switchToFrame =
                    new ZestClientSwitchToFrame("", index, name, false, 250);
            ZestScript script = setup(browser, 5000, switchToFrame);
            runner = new ZestBasicRunner();
            // When
            ZestClientFailException e =
                    assertThrows(ZestClientFailException.class, () -> runner.run(script, null));
            // Then
            assertThat(e.getElement()).isSameAs(switchToFrame);
            assertThat(e.getCause()).isInstanceOf(TimeoutException.class);
        }

        @ParameterizedTest(name = "{0} index={1} name={2}")
        @MethodSource("cases")
        void shouldFailIfFrameNotAvailableWithoutWait(String browser, int index, String name) {
            // Given
            ZestClientSwitchToFrame switchToFrame =
                    new ZestClientSwitchToFrame("", index, name, false, 0);
            ZestScript script = setup(browser, 5000, switchToFrame);
            runner = new ZestBasicRunner();
            // When
            ZestClientFailException e =
                    assertThrows(ZestClientFailException.class, () -> runner.run(script, null));
            // Then
            assertThat(e.getElement()).isSameAs(switchToFrame);
            assertThat(e.getCause()).isInstanceOf(NoSuchFrameException.class);
        }

        private ZestScript setup(
                String browser, int frameDelayMs, ZestClientSwitchToFrame switchToFrame) {
            String html =
                    """
                    <html>
                      <body>
                        <script>
                          setTimeout(() => {
                            const frame = document.createElement('iframe');
                            frame.name = 'frame';
                            frame.srcdoc = "<div id='content'>%s</div>";
                            document.body.appendChild(frame);
                          }, %d);
                        </script>
                      </body>
                    </html>
                    """
                            .formatted(FRAME_CONTENT, frameDelayMs);
            server.addHandler(
                    new NanoServerHandler(PATH_SERVER_FILE) {
                        @Override
                        protected Response serve(IHTTPSession session) {
                            return newFixedLengthResponse(html);
                        }
                    });
            ZestScript script = new ZestScript();
            script.add(
                    new ZestClientLaunch(WINDOW_HANDLE, browser, getServerUrl(PATH_SERVER_FILE)));
            switchToFrame.setWindowHandle(WINDOW_HANDLE);
            script.add(switchToFrame);
            return script;
        }

        private String frameContent() {
            return new WebDriverWait(runner.getWebDriver(WINDOW_HANDLE), Duration.ofSeconds(5))
                    .until(ExpectedConditions.presenceOfElementLocated(By.id("content")))
                    .getText();
        }
    }
}
