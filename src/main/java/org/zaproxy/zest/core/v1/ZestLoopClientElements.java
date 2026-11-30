/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

/** This class represent a loop through a set of client elements */
public class ZestLoopClientElements extends ZestLoop<String> {

    private ZestLoopTokenClientElementsSet set = null;

    public ZestLoopClientElements(
            String variableName,
            String windowHandle,
            String type,
            String element,
            String attribute) {
        super(variableName);
        this.set = new ZestLoopTokenClientElementsSet(this, windowHandle, type, element, attribute);
    }

    /** Instantiates a new loop of client elements. */
    public ZestLoopClientElements() {
        this.set = new ZestLoopTokenClientElementsSet(this, "", "", "", "");
    }

    /**
     * Instantiates a new loop of client elements.
     *
     * @param index the index of the statement
     */
    private ZestLoopClientElements(int index) {
        super(index);
    }

    @Override
    public ZestLoopClientElements deepCopy() {
        ZestLoopClientElements copy;
        copy = new ZestLoopClientElements(this.getIndex());
        copy.setVariableName(getVariableName());
        // The set refers to its loop, and the state is only created when the loop runs
        copy.set =
                new ZestLoopTokenClientElementsSet(
                        copy, getWindowHandle(), getType(), getElement(), getAttribute());
        copy.setStatements(this.copyStatements());
        copy.setEnabled(this.isEnabled());
        return copy;
    }

    @Override
    public ZestLoopStateClientElements getCurrentState() {
        return (ZestLoopStateClientElements) super.getCurrentState();
    }

    @Override
    public ZestLoopTokenClientElementsSet getSet() {
        return this.set;
    }

    @Override
    public boolean isLastState() {
        return super.getCurrentState().isLastState(getSet());
    }

    @Override
    public void increase() {
        super.getCurrentState().increase(getSet());
    }

    @Override
    public void toLastState() {
        getCurrentState().toLastState(getSet());
    }

    @Override
    public String getCurrentToken() {
        if (super.getCurrentToken() == null) {
            super.init(getSet(), getStatements());
        }
        return super.getCurrentToken();
    }

    public boolean loop() {
        return super.loop(getSet());
    }

    public void endLoop() {
        super.endLoop(getSet());
    }

    public String getWindowHandle() {
        return getSet().getWindowHandle();
    }

    public String getElement() {
        return getSet().getElement();
    }

    public String getType() {
        return getSet().getType();
    }

    public String getAttribute() {
        return getSet().getAttribute();
    }

    public void setWindowHandle(String windowHandle) {
        getSet().setWindowHandle(windowHandle);
    }

    public void setElement(String element) {
        getSet().setElement(element);
    }

    public void setType(String type) {
        getSet().setType(type);
    }

    public void setAttribute(String attribute) {
        getSet().setAttribute(attribute);
    }
}
