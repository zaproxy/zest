/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.impl;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Stack;
import javax.script.ScriptEngineFactory;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebDriverException;
import org.zaproxy.zest.core.v1.ZestAction;
import org.zaproxy.zest.core.v1.ZestActionFailException;
import org.zaproxy.zest.core.v1.ZestAssertFailException;
import org.zaproxy.zest.core.v1.ZestAssertion;
import org.zaproxy.zest.core.v1.ZestAssignFailException;
import org.zaproxy.zest.core.v1.ZestAssignment;
import org.zaproxy.zest.core.v1.ZestAuthentication;
import org.zaproxy.zest.core.v1.ZestClient;
import org.zaproxy.zest.core.v1.ZestClientFailException;
import org.zaproxy.zest.core.v1.ZestComment;
import org.zaproxy.zest.core.v1.ZestConditional;
import org.zaproxy.zest.core.v1.ZestControlLoopBreak;
import org.zaproxy.zest.core.v1.ZestControlLoopNext;
import org.zaproxy.zest.core.v1.ZestControlReturn;
import org.zaproxy.zest.core.v1.ZestInvalidCommonTestException;
import org.zaproxy.zest.core.v1.ZestLoop;
import org.zaproxy.zest.core.v1.ZestRequest;
import org.zaproxy.zest.core.v1.ZestResponse;
import org.zaproxy.zest.core.v1.ZestRunner;
import org.zaproxy.zest.core.v1.ZestRuntime;
import org.zaproxy.zest.core.v1.ZestScript;
import org.zaproxy.zest.core.v1.ZestStatement;
import org.zaproxy.zest.core.v1.ZestVariables;
import org.zaproxy.zest.core.v1.ZestYaml;

public class ZestBasicRunner implements ZestRunner, ZestRuntime {

    public static class Default {
        public static final int TIMEOUT_IN_SECONDS = 30;

        private Default() {}
    }

    private ScriptEngineFactory scriptEngineFactory = null;
    private ZestHttpClient httpclient;
    private boolean stopOnAssertFail = true;
    private boolean stopOnTestFail = true;
    private Writer outputWriter = null;
    private boolean debug = false;

    private ZestVariables variables;
    private ZestRequest lastRequest = null;
    private ZestResponse lastResponse = null;
    private String result = null;
    private String proxyStr = "";

    private Stack<ZestLoop<?>> loops = new Stack<>();
    private boolean skipStatements = false;

    private Map<String, WindowBinding> webDriverMap = new HashMap<>();

    /**
     * The windows of the WebDrivers, in the order they were found (oldest first). The windows found
     * in the same refresh keep the order the WebDriver lists them in.
     */
    private Map<String, WebDriver> knownWindows = new LinkedHashMap<>();

    /**
     * New Zest basic runner with default settings.
     *
     * @since 0.14.0
     */
    public ZestBasicRunner() {
        this(Default.TIMEOUT_IN_SECONDS, false);
    }

    /**
     * New Zest basic runner with custom settings
     *
     * @since 0.14.0
     */
    public ZestBasicRunner(Integer timeoutInSeconds, boolean skipSSLCertificateCheck) {
        int timeout = (timeoutInSeconds == null) ? Default.TIMEOUT_IN_SECONDS : timeoutInSeconds;
        setHttpClient(new ComponentsHttpClient(timeout, skipSSLCertificateCheck));
    }

    /**
     * @since 0.14.0
     */
    public ZestBasicRunner(ZestHttpClient httpclient) {
        setHttpClient(httpclient);
    }

    /**
     * @since 0.14.0
     */
    public ZestBasicRunner(ScriptEngineFactory factory, ZestHttpClient httpclient) {
        setHttpClient(httpclient);
        this.scriptEngineFactory = factory;
    }

    public ZestBasicRunner(ScriptEngineFactory factory) {
        this();
        this.scriptEngineFactory = factory;
    }

    @Override
    public String run(ZestScript script, Map<String, String> params)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    IOException,
                    ZestInvalidCommonTestException,
                    ZestAssignFailException,
                    ZestClientFailException {

        return this.run(script, null, params);
    }

    @Override
    public String run(ZestScript script, ZestRequest target, Map<String, String> tokens)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    ZestInvalidCommonTestException,
                    IOException,
                    ZestAssignFailException,
                    ZestClientFailException {
        List<ZestAuthentication> auth = script.getAuthentication();
        if (auth != null) {
            for (ZestAuthentication za : auth) {
                httpclient.addAuthentication(za);
            }
        }

        variables = script.getParameters().deepCopy();

        lastRequest = target;

        if (target != null) {
            this.setStandardVariables(lastRequest);

            // used in passive tests
            lastResponse = target.getResponse();
            this.setStandardVariables(lastResponse);
        } else {
            lastResponse = null;
        }

        if (tokens != null) {
            for (Map.Entry<String, String> token : tokens.entrySet()) {
                this.setVariable(token.getKey(), token.getValue());
            }
        }

        for (ZestStatement stmt : script.getStatements()) {
            lastResponse = this.runStatement(script, stmt, lastResponse);
            if (result != null) {
                // A return statement has been used, return the value it set
                return result;
            }
        }

        return null;
    }

    @Override
    public ZestResponse runStatement(ZestScript script, ZestStatement stmt, ZestResponse lastRes)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    ZestInvalidCommonTestException,
                    IOException,
                    ZestAssignFailException,
                    ZestClientFailException {
        if (skipStatements || !stmt.isEnabled()) {
            return lastRes;
        }
        if (script.isPassive() && !stmt.isPassive()) {
            throw new IllegalArgumentException(
                    stmt.getElementType() + " not allowed in passive scripts");
        }
        if (script.getStatementDelay() > 0) {
            try {
                this.debug(stmt.getIndex() + " Statement delay: " + script.getStatementDelay());
                Thread.sleep(script.getStatementDelay());
            } catch (InterruptedException e) {
                // Ignore
            }
        }

        if (stmt instanceof ZestRequest) {
            this.lastRequest = ((ZestRequest) stmt).deepCopy();
            this.lastRequest.replaceTokens(this.variables);
            this.debug(this.lastRequest.getMethod() + " : " + this.lastRequest.getUrl());
            this.lastResponse = send(this.lastRequest);

            // Set up the 'standard' variables
            this.setStandardVariables(lastRequest);
            this.setStandardVariables(lastResponse);

            handleResponse(this.lastRequest, this.lastResponse);
            return this.lastResponse;

        } else if (stmt instanceof ZestConditional) {
            ZestConditional zc = (ZestConditional) stmt;
            if (zc.isTrue(this)) {
                this.debug(stmt.getIndex() + " Conditional TRUE: " + zc.getClass().getName());
                for (ZestStatement ifStmt : zc.getIfStatements()) {
                    lastResponse = this.runStatement(script, ifStmt, lastResponse);
                }
            } else {
                this.debug(stmt.getIndex() + " Conditional FALSE: " + zc.getClass().getName());
                for (ZestStatement elseStmt : zc.getElseStatements()) {
                    lastResponse = this.runStatement(script, elseStmt, lastResponse);
                }
            }
        } else if (stmt instanceof ZestAction) {
            handleAction(script, (ZestAction) stmt, lastResponse);
        } else if (stmt instanceof ZestAssignment) {
            handleAssignment(script, (ZestAssignment) stmt, lastResponse);
        } else if (stmt instanceof ZestLoop) {
            lastResponse = handleLoop(script, (ZestLoop<?>) stmt, lastResponse);
        } else if (stmt instanceof ZestControlLoopBreak) {
            debug(stmt.getIndex() + " Break");
            handleControlLoopBreak();
        } else if (stmt instanceof ZestControlLoopNext) {
            debug(stmt.getIndex() + " Next");
            handleControlLoopNext();
        } else if (stmt instanceof ZestControlReturn) {
            // Exits the script
            ZestControlReturn zr = (ZestControlReturn) stmt;
            result = this.variables.replaceInString(zr.getValue(), false);
            debug(stmt.getIndex() + " Return " + result);
            return null;
        } else if (stmt instanceof ZestComment) {
            // Nothing to do
            debug(stmt.getIndex() + " Comment " + ((ZestComment) stmt).getComment());
        } else if (stmt instanceof ZestClient) {
            ZestClient zc = (ZestClient) stmt;
            this.handleClient(script, zc);
        }
        return lastResponse;
    }

    @Override
    public String handleAction(ZestScript script, ZestAction action, ZestResponse lastResponse)
            throws ZestActionFailException {
        this.debug(action.getIndex() + " Action invoke: " + action.getClass().getName());
        try {
            String result = action.invoke(lastResponse, this);
            if (result != null) {
                this.debug(action.getIndex() + " Action result: " + result);
            }
            return result;
        } catch (ZestActionFailException e) {
            this.output(e.getMessage());
            throw e;
        }
    }

    @Override
    public String handleAssignment(
            ZestScript script, ZestAssignment assign, ZestResponse lastResponse)
            throws ZestAssignFailException {
        try {
            String result = assign.assign(lastResponse, this);
            // Replace any variables
            this.setVariable(
                    assign.getVariableName(), this.replaceVariablesInString(result, false));
            if (result != null) {
                this.debug(
                        assign.getIndex()
                                + " Assign: "
                                + assign.getVariableName()
                                + " = "
                                + result);
            }
            return result;
        } catch (ZestAssignFailException e) {
            this.output(e.getMessage());
            throw e;
        }
    }

    @Override
    public ZestResponse handleLoop(ZestScript script, ZestLoop<?> loop, ZestResponse lastResponse)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    ZestInvalidCommonTestException,
                    IOException,
                    ZestAssignFailException,
                    ZestClientFailException {
        try {
            loop.init(this);
            String token = "";
            if (loop.getCurrentToken() == null) {
                // no elements in set
                return lastResponse;
            }
            this.setVariable(loop.getVariableName(), loop.getCurrentToken().toString());
            loops.push(loop);
            while (loop.hasMoreElements()) {
                String loopOutput =
                        loop.getIndex()
                                + " Loop "
                                + loop.getVariableName()
                                + " iteration: "
                                + loop.getCurrentIndex();
                if (!token.equals(loop.getCurrentToken().toString())) {
                    token = loop.getCurrentToken().toString();
                    loopOutput += ", Current Token: " + token;
                    this.setVariable(loop.getVariableName(), token);
                }
                this.debug(loopOutput);
                lastResponse = this.runStatement(script, loop.nextElement(), lastResponse);
                if (skipStatements) { // a LoopControl occurred
                    skipStatements = false;
                }
            }
            if (!loops.isEmpty() && loops.peek().equals(loop)) {
                loops.pop();
            }
            this.setVariable(loop.getVariableName(), "");
            return lastResponse;
        } catch (ZestAssertFailException
                | ZestActionFailException
                | ZestInvalidCommonTestException
                | IOException
                | ZestAssignFailException
                | ZestClientFailException e) {
            this.output(e.getMessage());
            throw e;
        }
    }

    public void handleControlLoopBreak() {
        ZestLoop<?> lastLoop = loops.pop();
        lastLoop.onControlBreak();
        this.skipStatements = true;
    }

    public void handleControlLoopNext() {
        loops.peek().onControlNext();
        this.skipStatements = true;
    }

    @Override
    public String handleClient(ZestScript script, ZestClient client)
            throws ZestClientFailException {
        this.debug(client.getIndex() + " Client invoke: " + client.getClass().getName());
        try {
            String result = client.invoke(this);
            if (result != null) {
                this.debug(client.getIndex() + " Client result: " + result);
            }
            return result;
        } catch (ZestClientFailException e) {
            this.output(e.getMessage());
            throw e;
        }
    }

    @Override
    public void output(String str) {
        if (this.outputWriter != null) {
            try {
                this.outputWriter.append(str);
                this.outputWriter.append("\n");
                this.outputWriter.flush();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public void debug(String str) {
        if (debug && this.outputWriter != null) {
            try {
                this.outputWriter.append("DEBUG: ");
                this.outputWriter.append(str);
                this.outputWriter.append("\n");
                this.outputWriter.flush();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    public ZestResponse send(ZestRequest request) throws IOException {
        return httpclient.send(request);
    }

    @Override
    public void handleResponse(ZestRequest request, ZestResponse response)
            throws ZestAssertFailException {
        boolean passed = true;
        for (ZestAssertion za : request.getAssertions()) {
            if (za.isValid(this)) {
                this.responsePassed(request, response, za);
            } else {
                passed = false;
                this.responseFailed(request, response, za);
            }
        }

        if (passed) {
            this.responsePassed(request, response);
        } else {
            this.responseFailed(request, response);
        }
    }

    @Override
    public void responsePassed(
            ZestRequest request, ZestResponse response, ZestAssertion assertion) {
        this.debug("Assertion PASSED: " + assertion.getClass().getName());
    }

    @Override
    public void responseFailed(ZestRequest request, ZestResponse response, ZestAssertion assertion)
            throws ZestAssertFailException {
        this.debug(request.getIndex() + " Assertion FAILED: " + assertion.getClass().getName());
        if (this.getStopOnAssertFail()) {
            throw new ZestAssertFailException(assertion);
        }
    }

    @Override
    public void responsePassed(ZestRequest request, ZestResponse response) {
        this.debug(request.getIndex() + " Response PASSED");
    }

    @Override
    public void responseFailed(ZestRequest request, ZestResponse response) {
        this.debug(request.getIndex() + " Response FAILED");
    }

    @Override
    public String runScript(Reader reader, Map<String, String> params)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    IOException,
                    ZestInvalidCommonTestException,
                    ZestAssignFailException,
                    ZestClientFailException {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader fr = new BufferedReader(reader)) {
            String line;
            while ((line = fr.readLine()) != null) {
                sb.append(line);
            }
        }
        return run((ZestScript) ZestYaml.fromString(sb.toString()), params);
    }

    @Override
    public String runScript(String script, Map<String, String> params)
            throws ZestAssertFailException,
                    ZestActionFailException,
                    IOException,
                    ZestInvalidCommonTestException,
                    ZestAssignFailException,
                    ZestClientFailException {
        return run((ZestScript) ZestYaml.fromString(script), params);
    }

    @Override
    public void setStopOnAssertFail(boolean stop) {
        stopOnAssertFail = stop;
    }

    @Override
    public void setStopOnTestFail(boolean stop) {
        stopOnTestFail = stop;
    }

    @Override
    public boolean getStopOnAssertFail() {
        return stopOnAssertFail;
    }

    @Override
    public boolean getStopOnTestFail() {
        return stopOnTestFail;
    }

    @Override
    public void setOutputWriter(Writer writer) {
        this.outputWriter = writer;
    }

    @Override
    public void setProxy(String host, int port) {
        // TODO support credentials
        httpclient.setProxy(host, port);
        if (host == null) {
            this.proxyStr = "";
        } else {
            this.proxyStr = host + ":" + port;
        }
    }

    @Override
    public String getProxy() {
        return this.proxyStr;
    }

    @Override
    public String getVariable(String name) {
        return this.variables.getVariable(name);
    }

    @Override
    public Map<String, String> getVariables() {
        return this.variables.getVariablesMap();
    }

    @Override
    public void setVariable(String name, String value) {
        if (this.debug) {
            String val = value;
            if (val != null) {
                if (val.length() > 80) {
                    val = val.substring(0, 80) + "...";
                }
                // Put on one line and strip duplicate whitespace - this is just for basic debuging
                val = val.replace("\n", "\\n");
                val = val.replace("\r", "\\r");
                val = val.replaceAll("\\s", " ");
            }
            this.debug("Set " + name + " = " + val);
        }
        this.variables.setVariable(name, value);
    }

    /**
     * Sets the standard variables for a request.
     *
     * @param request the new standard variables
     */
    @Override
    public void setStandardVariables(ZestRequest request) {
        if (request != null) {
            if (request.getUrl() != null) {
                this.setVariable(ZestVariables.REQUEST_URL, request.getUrl().toString());
            }
            this.setVariable(ZestVariables.REQUEST_HEADER, request.getHeaders());
            this.setVariable(ZestVariables.REQUEST_METHOD, request.getMethod());
            this.setVariable(ZestVariables.REQUEST_BODY, request.getData());
        }
    }

    /**
     * Sets the standard variables for a response.
     *
     * @param response the new standard variables
     */
    @Override
    public void setStandardVariables(ZestResponse response) {
        if (response != null) {
            if (response.getUrl() != null) {
                this.setVariable(ZestVariables.RESPONSE_URL, response.getUrl().toString());
            }
            this.setVariable(ZestVariables.RESPONSE_HEADER, response.getHeaders());
            this.setVariable(ZestVariables.RESPONSE_BODY, response.getBody());
        }
    }

    /**
     * @since 0.14.0
     */
    public void setHttpClient(ZestHttpClient httpclient) {
        this.httpclient = httpclient;
        this.httpclient.init(this);
    }

    @Override
    public ZestResponse getLastResponse() {
        return lastResponse;
    }

    @Override
    public ZestRequest getLastRequest() {
        return lastRequest;
    }

    @Override
    public String replaceVariablesInString(String str, boolean urlEncode) {
        return this.variables.replaceInString(str, urlEncode);
    }

    @Override
    public void setScriptEngineFactory(ScriptEngineFactory factory) {
        this.scriptEngineFactory = factory;
    }

    @Override
    public ScriptEngineFactory getScriptEngineFactory() {
        if (this.scriptEngineFactory == null) {
            this.scriptEngineFactory = new ZestScriptEngineFactory();
        }
        return this.scriptEngineFactory;
    }

    @Override
    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    @Override
    public boolean isDebug() {
        return debug;
    }

    @Override
    public void addWebDriver(String handle, WebDriver wd) {
        webDriverMap.put(handle, new WindowBinding(wd, getCurrentWindow(wd)));
        ZestUtils.turnOnImplicitWait(wd);
        refreshWindows();
    }

    @Override
    public void removeWebDriver(String handle) {
        webDriverMap.remove(handle);
    }

    /**
     * Gets the {@code WebDriver} associated with the given handle.
     *
     * <p>The {@code WebDriver} is switched to the window associated with the handle, if not already
     * in that window. Switching windows resets the frame selection, so a frame selected for a
     * handle is lost after using another handle (in other window) of the same {@code WebDriver}.
     */
    @Override
    public WebDriver getWebDriver(String handle) {
        WindowBinding binding = webDriverMap.get(handle);
        if (binding == null) {
            return null;
        }
        WebDriver wd = binding.driver();
        String window = binding.window();
        if (window != null && !window.equals(getCurrentWindow(wd))) {
            try {
                wd.switchTo().window(window);
            } catch (WebDriverException e) {
                debug("Failed to switch to window " + window + " of " + handle + ": " + e);
                return null;
            }
        }
        return wd;
    }

    @Override
    public List<WebDriver> getWebDrivers() {
        List<WebDriver> list = new ArrayList<>();
        for (WindowBinding binding : this.webDriverMap.values()) {
            if (list.stream().noneMatch(wd -> wd == binding.driver())) {
                list.add(binding.driver());
            }
        }
        return list;
    }

    @Override
    public WebDriver getNewestWindow() {
        refreshWindows();
        Set<String> boundWindows = new HashSet<>();
        for (WindowBinding binding : webDriverMap.values()) {
            if (binding.window() != null) {
                boundWindows.add(binding.window());
            }
        }

        List<Map.Entry<String, WebDriver>> windows = new ArrayList<>(knownWindows.entrySet());
        for (int i = windows.size() - 1; i >= 0; i--) {
            Map.Entry<String, WebDriver> entry = windows.get(i);
            if (boundWindows.contains(entry.getKey())) {
                continue;
            }
            try {
                return entry.getValue().switchTo().window(entry.getKey());
            } catch (WebDriverException e) {
                debug("Failed to switch to window " + entry.getKey() + ": " + e);
            }
        }
        return null;
    }

    /**
     * Refreshes the windows of the WebDrivers, keeping the order in which they were found and
     * removing the ones that no longer exist.
     */
    private void refreshWindows() {
        Map<String, WebDriver> currentWindows = new HashMap<>();
        List<String> newWindows = new ArrayList<>();
        for (WebDriver wd : getWebDrivers()) {
            Set<String> handles;
            try {
                handles = wd.getWindowHandles();
            } catch (WebDriverException e) {
                continue;
            }
            if (handles == null) {
                continue;
            }
            for (String wh : handles) {
                currentWindows.put(wh, wd);
                if (!knownWindows.containsKey(wh)) {
                    newWindows.add(wh);
                }
            }
        }
        knownWindows.keySet().retainAll(currentWindows.keySet());
        newWindows.forEach(wh -> knownWindows.put(wh, currentWindows.get(wh)));
    }

    private static String getCurrentWindow(WebDriver wd) {
        try {
            return wd.getWindowHandle();
        } catch (WebDriverException e) {
            return null;
        }
    }

    private record WindowBinding(WebDriver driver, String window) {}
}
