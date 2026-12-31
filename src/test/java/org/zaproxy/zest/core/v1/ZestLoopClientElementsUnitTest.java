/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.apache.commons.lang3.ArrayUtils;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ZestLoopClientElements}. */
class ZestLoopClientElementsUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        var element =
                new ZestLoopClientElements(
                        "variableName", "windowHandle", "xapth", "element", "attribute");
        element.addStatement(new ZestComment("Comment A"));
        element.addStatement(new ZestComment("Comment B"));
        return List.of(element);
    }

    @Override
    protected String[] getSerializationIgnoreFields() {
        return ArrayUtils.addAll(
                super.getSerializationIgnoreFields(),
                new String[] {"set.loop", "statements.previous"});
    }

    @Test
    void shouldDeepCopyLoopThatHasNotRun() {
        // Given
        ZestLoopClientElements loop =
                new ZestLoopClientElements(
                        "variableName", "windowHandle", "xpath", "element", "attribute");
        loop.addStatement(new ZestComment("Comment"));
        // When
        ZestLoopClientElements copy = loop.deepCopy();
        // Then
        assertEquals("variableName", copy.getVariableName());
        assertEquals("element", copy.getElement());
        assertEquals(1, copy.getStatements().size());
        assertEquals("windowHandle", copy.getWindowHandle());
        assertEquals("xpath", copy.getType());
        assertEquals("attribute", copy.getAttribute());
    }
}
