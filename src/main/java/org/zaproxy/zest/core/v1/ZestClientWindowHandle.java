/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import java.util.Set;
import java.util.regex.Pattern;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;

/**
 * A class which allows you to get a session associated with a popup window
 *
 * @author simon
 */
public class ZestClientWindowHandle extends ZestClient {

    private static final int WAIT_POLL_INTERVAL_MSEC = 200;

    private String windowHandle = null;
    private String url = null;
    private boolean regex = false;
    private int waitForMsec = 0;
    private boolean newest = false;

    public ZestClientWindowHandle() {
        super();
    }

    public ZestClientWindowHandle(String windowHandle, String url, boolean regex) {
        super();
        this.windowHandle = windowHandle;
        this.url = url;
        this.regex = regex;
    }

    /**
     * Constructs a {@code ZestClientWindowHandle} that waits for the window.
     *
     * @param windowHandle the handle to associate with the window.
     * @param url the URL (or regex) of the window.
     * @param regex {@code true} if the URL is a regex, {@code false} otherwise.
     * @param waitForMsec the time to wait for the window, in milliseconds.
     * @since 0.38.0
     */
    public ZestClientWindowHandle(String windowHandle, String url, boolean regex, int waitForMsec) {
        this(windowHandle, url, regex);
        this.waitForMsec = waitForMsec;
    }

    public String getWindowHandle() {
        return windowHandle;
    }

    public void setWindowHandle(String windowHandle) {
        this.windowHandle = windowHandle;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public boolean isRegex() {
        return regex;
    }

    public void setRegex(boolean regex) {
        this.regex = regex;
    }

    /**
     * Gets the time to wait for the window to be available.
     *
     * @return the time in milliseconds, {@code 0} (or negative) to not wait.
     * @since 0.38.0
     */
    public int getWaitForMsec() {
        return waitForMsec;
    }

    /**
     * Sets the time to wait for the window to be available.
     *
     * @param waitForMsec the time in milliseconds, {@code 0} (or negative) to not wait.
     * @since 0.38.0
     */
    public void setWaitForMsec(int waitForMsec) {
        this.waitForMsec = waitForMsec;
    }

    /**
     * Tells whether or not the newest window should be used, instead of matching the URL.
     *
     * @return {@code true} if the newest window should be used, {@code false} otherwise.
     * @since 0.38.0
     * @see ZestRuntime#getNewestWindow()
     */
    public boolean isNewest() {
        return newest;
    }

    /**
     * Sets whether or not the newest window should be used, instead of matching the URL.
     *
     * <p>The newest window is the most recently opened window that is not already associated with a
     * handle.
     *
     * @param newest {@code true} if the newest window should be used, {@code false} otherwise.
     * @since 0.38.0
     * @see ZestRuntime#getNewestWindow()
     */
    public void setNewest(boolean newest) {
        this.newest = newest;
    }

    @Override
    public ZestStatement deepCopy() {
        ZestClientWindowHandle copy =
                new ZestClientWindowHandle(
                        this.getWindowHandle(), this.getUrl(), this.isRegex(), this.waitForMsec);
        copy.setNewest(this.newest);
        copy.setEnabled(this.isEnabled());
        return copy;
    }

    @Override
    public boolean isPassive() {
        return false;
    }

    @Override
    public String invoke(ZestRuntime runtime) throws ZestClientFailException {
        String runUrl = newest ? null : runtime.replaceVariablesInString(this.url, true);
        Pattern p = !newest && this.isRegex() ? Pattern.compile(runUrl) : null;

        WebDriver wd = findWindow(runtime, runUrl, p);
        if (wd == null && waitForMsec > 0) {
            long deadline = System.currentTimeMillis() + waitForMsec;
            while (wd == null && System.currentTimeMillis() < deadline) {
                try {
                    Thread.sleep(WAIT_POLL_INTERVAL_MSEC);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                wd = findWindow(runtime, runUrl, p);
            }
        }

        if (wd == null) {
            String message =
                    newest
                            ? "Failed to find newest window"
                            : "Failed to find window " + this.getUrl() + " regex=" + this.isRegex();
            runtime.output(message);
            throw new ZestClientFailException(this, message);
        }

        runtime.addWebDriver(this.windowHandle, wd);
        return this.windowHandle;
    }

    private WebDriver findWindow(ZestRuntime runtime, String runUrl, Pattern p) {
        if (newest) {
            WebDriver wd = runtime.getNewestWindow();
            if (wd != null) {
                try {
                    runtime.debug(
                            "Newest window "
                                    + wd.getWindowHandle()
                                    + " url: "
                                    + wd.getCurrentUrl());
                } catch (WebDriverException e) {
                    runtime.debug("Failed to get the URL of newest window: " + e);
                    return null;
                }
            }
            return wd;
        }

        for (WebDriver wd : runtime.getWebDrivers()) {
            Set<String> handles;
            try {
                handles = wd.getWindowHandles();
            } catch (WebDriverException e) {
                runtime.debug("Failed to get the windows: " + e);
                continue;
            }
            for (String wh : handles) {
                String currentUrl;
                try {
                    currentUrl = wd.switchTo().window(wh).getCurrentUrl();
                } catch (WebDriverException e) {
                    runtime.debug("Failed to get the URL of window " + wh + ": " + e);
                    continue;
                }
                boolean matches =
                        p != null ? p.matcher(currentUrl).matches() : currentUrl.equals(runUrl);
                if (matches) {
                    runtime.debug("Matched window " + wh + " url: " + currentUrl);
                    return wd;
                }
                runtime.debug("Didnt match window " + wh + " url: " + currentUrl);
            }
        }
        return null;
    }
}
