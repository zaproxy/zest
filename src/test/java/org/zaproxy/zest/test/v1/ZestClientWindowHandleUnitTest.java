/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.test.v1;

import static fi.iki.elonen.NanoHTTPD.newFixedLengthResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import fi.iki.elonen.NanoHTTPD.IHTTPSession;
import fi.iki.elonen.NanoHTTPD.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.zaproxy.zest.core.v1.ZestActionSleep;
import org.zaproxy.zest.core.v1.ZestClientElementAssign;
import org.zaproxy.zest.core.v1.ZestClientElementClick;
import org.zaproxy.zest.core.v1.ZestClientFailException;
import org.zaproxy.zest.core.v1.ZestClientSwitchToFrame;
import org.zaproxy.zest.core.v1.ZestClientWindowClose;
import org.zaproxy.zest.core.v1.ZestClientWindowHandle;
import org.zaproxy.zest.core.v1.ZestScript;
import org.zaproxy.zest.impl.ZestBasicRunner;
import org.zaproxy.zest.testutils.NanoServerHandler;

/** Tests {@link ZestClientWindowHandle} with a browser. */
class ZestClientWindowHandleUnitTest extends ClientBasedTest {

    private static final String MAIN_HANDLE = "main";
    private static final String POPUP_HANDLE = "popup";
    private static final String OTHER_POPUP_HANDLE = "otherPopup";
    private static final String TEMP_HANDLE = "temp";

    private static final String PATH_MAIN = "/main.html";
    private static final String PATH_POPUP1 = "/popup1.html";
    private static final String PATH_POPUP2 = "/popup2.html";
    private static final String PATH_FRAME = "/frame.html";
    private static final String PATH_SELF_CLOSE = "/selfclose.html";

    private static final int DELAY_MSEC = 1500;
    private static final int WAIT_FOR_MSEC = 15_000;

    @BeforeEach
    void setUp() {
        servePage(
                PATH_MAIN,
                """
                <html>
                  <body>
                    <p id="name">main</p>
                    <a id="open1" href="%s" target="_blank">Popup 1</a>
                    <a id="open2" href="%s" target="_blank">Popup 2</a>
                    <button id="delayed" onclick="setTimeout(() => window.open('%s'), %d)">
                      Delayed
                    </button>
                    <button id="selfClose" onclick="window.open('%s')">Self close</button>
                    <iframe src="%s"></iframe>
                  </body>
                </html>
                """
                        .formatted(
                                PATH_POPUP1,
                                PATH_POPUP2,
                                PATH_POPUP1,
                                DELAY_MSEC,
                                PATH_SELF_CLOSE,
                                PATH_FRAME));
        servePage(PATH_POPUP1, "<html><body><p id=\"name\">popup1</p></body></html>");
        servePage(PATH_POPUP2, "<html><body><p id=\"name\">popup2</p></body></html>");
        servePage(
                PATH_SELF_CLOSE,
                """
                <html>
                  <body onload="setTimeout(() => window.close(), %d)">
                    <p id="name">selfclose</p>
                  </body>
                </html>
                """
                        .formatted(DELAY_MSEC));
        servePage(PATH_FRAME, "<html><body><p id=\"name\">frame</p></body></html>");
        runner = new ZestBasicRunner();
    }

    @Test
    void shouldBindNewestWindowAndSwitchBetweenHandles() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("open1"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        script.add(assignName("mainName", MAIN_HANDLE));
        script.add(assignName("popupNameAgain", POPUP_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("popupName")).isEqualTo("popup1");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
        assertThat(runner.getVariable("popupNameAgain")).isEqualTo("popup1");
    }

    @Test
    void shouldFailToFindDelayedWindowByUrlWithoutWait() {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("delayed"));
        script.add(urlWindowHandle(POPUP_HANDLE, 0));
        // When / Then
        assertThrows(ZestClientFailException.class, () -> runner.run(script, null));
    }

    @Test
    void shouldWaitForDelayedWindowByUrl() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("delayed"));
        script.add(urlWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("popupName")).isEqualTo("popup1");
    }

    @Test
    void shouldFailToFindDelayedNewestWindowWithoutWait() {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("delayed"));
        script.add(newestWindowHandle(POPUP_HANDLE, 0));
        // When / Then
        assertThrows(ZestClientFailException.class, () -> runner.run(script, null));
    }

    @Test
    void shouldWaitForDelayedNewestWindow() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("delayed"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        script.add(assignName("mainName", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("popupName")).isEqualTo("popup1");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
    }

    @Test
    void shouldPickNewestAndThenNextUnboundWindow() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        // Wait for each popup with a temporary handle, to have both open (in order) and unbound.
        script.add(click("open1"));
        script.add(urlWindowHandle(TEMP_HANDLE, PATH_POPUP1));
        script.add(click("open2"));
        script.add(urlWindowHandle(TEMP_HANDLE, PATH_POPUP2));
        script.add(urlWindowHandle(TEMP_HANDLE, PATH_MAIN));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(newestWindowHandle(OTHER_POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        script.add(assignName("otherPopupName", OTHER_POPUP_HANDLE));
        script.add(assignName("mainName", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("popupName")).isEqualTo("popup2");
        assertThat(runner.getVariable("otherPopupName")).isEqualTo("popup1");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
    }

    @Test
    void shouldCloseOnlyPopupWindow() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("open1"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("mainName", MAIN_HANDLE));
        script.add(new ZestClientWindowClose(POPUP_HANDLE, 0));
        script.add(assignName("mainNameAfterClose", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
        assertThat(runner.getVariable("mainNameAfterClose")).isEqualTo("main");
        assertThat(runner.getWebDriver(MAIN_HANDLE).getWindowHandles()).hasSize(1);
    }

    @Test
    void shouldKeepFrameSelectionOfHandle() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(new ZestClientSwitchToFrame(MAIN_HANDLE, 0, null, false));
        script.add(assignName("frameName", MAIN_HANDLE));
        script.add(new ZestClientSwitchToFrame(MAIN_HANDLE, -1, null, true));
        script.add(assignName("mainName", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("frameName")).isEqualTo("frame");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
    }

    @Test
    void shouldNotReuseWindowAlreadyBoundWhenRebindingSameHandle() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("open1"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("firstPopupName", POPUP_HANDLE));
        script.add(click("open2"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("secondPopupName", POPUP_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("firstPopupName")).isEqualTo("popup1");
        assertThat(runner.getVariable("secondPopupName")).isEqualTo("popup2");
    }

    @Test
    void shouldLoseFrameSelectionAfterUsingOtherWindowOfSameDriver() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(new ZestClientSwitchToFrame(MAIN_HANDLE, 0, null, false));
        script.add(assignName("frameName", MAIN_HANDLE));
        script.add(new ZestClientSwitchToFrame(MAIN_HANDLE, -1, null, true));
        script.add(click("open1"));
        script.add(new ZestClientSwitchToFrame(MAIN_HANDLE, 0, null, false));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        script.add(assignName("mainName", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("frameName")).isEqualTo("frame");
        assertThat(runner.getVariable("popupName")).isEqualTo("popup1");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
    }

    @Test
    void shouldUseMainWindowAfterPopupClosesItself() throws Exception {
        // Given
        ZestScript script = scriptWithLaunch();
        script.add(click("selfClose"));
        script.add(newestWindowHandle(POPUP_HANDLE, WAIT_FOR_MSEC));
        script.add(assignName("popupName", POPUP_HANDLE));
        script.add(new ZestActionSleep(DELAY_MSEC * 2L));
        script.add(assignName("mainName", MAIN_HANDLE));
        // When
        runner.run(script, null);
        // Then
        assertThat(runner.getVariable("popupName")).isEqualTo("selfclose");
        assertThat(runner.getVariable("mainName")).isEqualTo("main");
        assertThat(runner.getWebDriver(MAIN_HANDLE).getWindowHandles()).hasSize(1);
        assertThat(runner.getNewestWindow()).isNull();
    }

    private void servePage(String path, String content) {
        server.addHandler(
                new NanoServerHandler(path) {
                    @Override
                    protected Response serve(IHTTPSession session) {
                        return newFixedLengthResponse(content);
                    }
                });
    }

    private ZestScript scriptWithLaunch() {
        ZestScript script = new ZestScript();
        script.add(new TestClientLaunch(MAIN_HANDLE, PATH_MAIN));
        return script;
    }

    private static ZestClientElementClick click(String id) {
        return new ZestClientElementClick(MAIN_HANDLE, "id", id);
    }

    private static ZestClientElementAssign assignName(String variable, String handle) {
        return new ZestClientElementAssign(variable, handle, "id", "name");
    }

    private ZestClientWindowHandle urlWindowHandle(String handle, int waitForMsec) {
        return new ZestClientWindowHandle(handle, getServerUrl(PATH_POPUP1), false, waitForMsec);
    }

    private ZestClientWindowHandle urlWindowHandle(String handle, String path) {
        return new ZestClientWindowHandle(handle, getServerUrl(path), false, WAIT_FOR_MSEC);
    }

    private static ZestClientWindowHandle newestWindowHandle(String handle, int waitForMsec) {
        ZestClientWindowHandle windowHandle =
                new ZestClientWindowHandle(handle, null, false, waitForMsec);
        windowHandle.setNewest(true);
        return windowHandle;
    }
}
