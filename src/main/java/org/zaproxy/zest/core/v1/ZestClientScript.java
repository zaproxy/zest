/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import java.util.ArrayList;
import java.util.List;
import org.openqa.selenium.JavascriptException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.openqa.selenium.json.Json;

/**
 * A {@link ZestClient} action that executes a JavaScript script in the client.
 *
 * <p>The script can be given arguments, accessible through the {@code arguments} array (e.g. {@code
 * arguments[0]}). Variables are replaced in the arguments, not in the script, so that their values
 * do not need to be escaped.
 *
 * <p>The value returned by the script, if any, can be saved to a variable. Strings are saved as is,
 * other values (numbers, booleans, arrays, objects, and elements) are saved as JSON.
 *
 * @since 0.38.0
 */
public class ZestClientScript extends ZestClient {

    private static final Json SELENIUM_JSON = new Json();
    private static final JsonMapper JSON_MAPPER = new JsonMapper();

    private String windowHandle;
    private String script;
    private List<String> arguments;
    private String variableName;

    /** Constructs a {@code ZestClientScript} with no script nor variable name. */
    public ZestClientScript() {
        super();
    }

    /**
     * Constructs a {@code ZestClientScript} with the given script and variable name.
     *
     * @param windowHandle the window handle to obtain the client.
     * @param script the script to execute.
     * @param variableName the name of the variable where to save the value returned by the script,
     *     might be {@code null}.
     */
    public ZestClientScript(String windowHandle, String script, String variableName) {
        this(windowHandle, script, null, variableName);
    }

    /**
     * Constructs a {@code ZestClientScript} with the given script, arguments, and variable name.
     *
     * @param windowHandle the window handle to obtain the client.
     * @param script the script to execute.
     * @param arguments the arguments of the script, might be {@code null}.
     * @param variableName the name of the variable where to save the value returned by the script,
     *     might be {@code null}.
     */
    public ZestClientScript(
            String windowHandle, String script, List<String> arguments, String variableName) {
        super();
        this.windowHandle = windowHandle;
        this.script = script;
        this.arguments = arguments;
        this.variableName = variableName;
    }

    /**
     * Gets the window handle.
     *
     * @return the window handle, might be {@code null}.
     */
    public String getWindowHandle() {
        return windowHandle;
    }

    /**
     * Sets the window handle.
     *
     * @param windowHandle the new window handle.
     */
    public void setWindowHandle(String windowHandle) {
        this.windowHandle = windowHandle;
    }

    /**
     * Gets the script.
     *
     * @return the script, might be {@code null}.
     */
    public String getScript() {
        return script;
    }

    /**
     * Sets the script.
     *
     * <p>Variables are not replaced in the script, use the arguments instead.
     *
     * @param script the script.
     * @see #setArguments(List)
     */
    public void setScript(String script) {
        this.script = script;
    }

    /**
     * Gets the arguments of the script.
     *
     * @return the arguments, might be {@code null}.
     */
    public List<String> getArguments() {
        return arguments;
    }

    /**
     * Sets the arguments of the script.
     *
     * <p>Variables are replaced in the arguments before executing the script.
     *
     * @param arguments the arguments, might be {@code null}.
     */
    public void setArguments(List<String> arguments) {
        this.arguments = arguments;
    }

    /**
     * Gets the name of the variable.
     *
     * @return the name of the variable, might be {@code null}.
     */
    public String getVariableName() {
        return variableName;
    }

    /**
     * Sets the name of the variable.
     *
     * <p>The variable is not changed if the script does not return a value.
     *
     * @param variableName the name of the variable.
     */
    public void setVariableName(String variableName) {
        this.variableName = variableName;
    }

    @Override
    public String invoke(ZestRuntime runtime) throws ZestClientFailException {
        WebDriver wd = runtime.getWebDriver(this.getWindowHandle());
        if (wd == null) {
            throw new ZestClientFailException(
                    this, "No client: " + runtime.getVariable(getWindowHandle()));
        }
        if (!(wd instanceof JavascriptExecutor)) {
            throw new ZestClientFailException(
                    this,
                    "Client does not execute JavaScript: "
                            + runtime.getVariable(getWindowHandle()));
        }
        if (script == null || script.isEmpty()) {
            throw new ZestClientFailException(this, "No script specified.");
        }

        Object[] finalArguments =
                arguments == null
                        ? new Object[0]
                        : arguments.stream()
                                .map(arg -> runtime.replaceVariablesInString(arg, false))
                                .toArray();

        Object result;
        try {
            result = ((JavascriptExecutor) wd).executeScript(script, finalArguments);
        } catch (JavascriptException e) {
            throw new ZestClientFailException(
                    this, "Error while executing the script: " + getMessage(e), e);
        } catch (WebDriverException e) {
            throw new ZestClientFailException(
                    this, "Failed to execute the script in the client: " + getMessage(e), e);
        }

        if (result == null) {
            return null;
        }

        if (variableName == null || variableName.isEmpty()) {
            // Not converted to JSON, used just for logging.
            return String.valueOf(result);
        }

        String value = result instanceof String str ? str : toJson(result);
        runtime.setVariable(variableName, value);
        return value;
    }

    private static String getMessage(WebDriverException e) {
        String message = e.getRawMessage();
        return message != null ? message : e.getClass().getSimpleName();
    }

    private String toJson(Object value) throws ZestClientFailException {
        try {
            // Selenium converts its types (e.g. elements), Jackson provides the compact output.
            return JSON_MAPPER.writeValueAsString(
                    JSON_MAPPER.readTree(SELENIUM_JSON.toJson(value)));
        } catch (RuntimeException | JacksonException e) {
            throw new ZestClientFailException(this, "Failed to convert the result to JSON.", e);
        }
    }

    @Override
    public ZestClientScript deepCopy() {
        ZestClientScript copy =
                new ZestClientScript(
                        getWindowHandle(),
                        getScript(),
                        arguments != null ? new ArrayList<>(arguments) : null,
                        getVariableName());
        copy.setEnabled(isEnabled());
        return copy;
    }

    @Override
    public boolean isPassive() {
        return false;
    }
}
