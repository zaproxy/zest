/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import java.time.Duration;
import org.openqa.selenium.NoSuchFrameException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.support.ui.ExpectedCondition;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.zaproxy.zest.impl.ZestUtils;

/**
 * A class which allows you to get a session associated with a popup window
 *
 * @author simon
 */
public class ZestClientSwitchToFrame extends ZestClient {

    private String windowHandle = null;
    private int frameIndex = -1;
    private String frameName = null;
    private boolean parent = false;
    private int waitForMsec = 0;

    public ZestClientSwitchToFrame() {
        super();
    }

    /**
     * Only one of index, name or parent=true should be used
     *
     * @param windowHandle
     * @param index
     * @param name
     * @param parent
     */
    public ZestClientSwitchToFrame(String windowHandle, int index, String name, boolean parent) {
        this(windowHandle, index, name, parent, 0);
    }

    /**
     * Only one of index, name or parent=true should be used
     *
     * @param windowHandle
     * @param index
     * @param name
     * @param parent
     * @param waitForMsec the time to wait for the frame to be available, in milliseconds.
     * @since 0.38.0
     */
    public ZestClientSwitchToFrame(
            String windowHandle, int index, String name, boolean parent, int waitForMsec) {
        super();
        this.windowHandle = windowHandle;
        this.frameIndex = index;
        this.frameName = name;
        this.parent = parent;
        this.waitForMsec = waitForMsec;
    }

    public String getWindowHandle() {
        return windowHandle;
    }

    public void setWindowHandle(String windowHandle) {
        this.windowHandle = windowHandle;
    }

    @Override
    public ZestStatement deepCopy() {
        ZestClientSwitchToFrame copy =
                new ZestClientSwitchToFrame(
                        windowHandle, frameIndex, frameName, parent, waitForMsec);
        copy.setEnabled(this.isEnabled());
        return copy;
    }

    public int getFrameIndex() {
        return frameIndex;
    }

    public String getFrameName() {
        return frameName;
    }

    public boolean isParent() {
        return parent;
    }

    public void setFrameIndex(int index) {
        this.frameIndex = index;
    }

    public void setFrameName(String name) {
        this.frameName = name;
    }

    public void setParent(boolean parent) {
        this.parent = parent;
    }

    /**
     * Gets the time to wait for the frame to be available.
     *
     * <p>Not used when switching to the parent frame.
     *
     * @return the time in milliseconds, zero or negative to not wait.
     * @since 0.38.0
     * @see #setWaitForMsec(int)
     */
    public int getWaitForMsec() {
        return waitForMsec;
    }

    /**
     * Sets the time to wait for the frame to be available.
     *
     * <p>Not used when switching to the parent frame.
     *
     * @param waitForMsec the time in milliseconds, zero or negative to not wait.
     * @since 0.38.0
     * @see #getWaitForMsec()
     */
    public void setWaitForMsec(int waitForMsec) {
        this.waitForMsec = waitForMsec;
    }

    @Override
    public boolean isPassive() {
        return false;
    }

    @Override
    public String invoke(ZestRuntime runtime) throws ZestClientFailException {

        WebDriver wd = runtime.getWebDriver(this.getWindowHandle());

        if (wd == null) {
            throw new ZestClientFailException(
                    this, "No client: " + runtime.getVariable(getWindowHandle()));
        }

        if (frameIndex < 0 && isParent()) {
            wd.switchTo().parentFrame();
            return windowHandle;
        }

        String name = frameName == null ? null : runtime.replaceVariablesInString(frameName, false);
        if (waitForMsec > 0) {
            WebDriverWait wait = new WebDriverWait(wd, Duration.ofMillis(waitForMsec));
            ExpectedCondition<WebDriver> frameAvailable =
                    frameIndex >= 0
                            ? ExpectedConditions.frameToBeAvailableAndSwitchToIt(frameIndex)
                            : ExpectedConditions.frameToBeAvailableAndSwitchToIt(name);
            try {
                ZestUtils.withoutImplicitWait(wd, () -> wait.until(frameAvailable));
            } catch (TimeoutException e) {
                throw new ZestClientFailException(this, e);
            }
        } else {
            try {
                ZestUtils.withoutImplicitWait(
                        wd,
                        () ->
                                frameIndex >= 0
                                        ? wd.switchTo().frame(frameIndex)
                                        : wd.switchTo().frame(name));
            } catch (NoSuchFrameException e) {
                throw new ZestClientFailException(this, e);
            }
        }

        return this.windowHandle;
    }
}
