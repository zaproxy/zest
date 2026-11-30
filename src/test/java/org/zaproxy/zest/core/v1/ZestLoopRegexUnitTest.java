/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ZestLoopRegex}. */
class ZestLoopRegexUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        var element = new ZestLoopRegex("variableName", "inputVariableName", "regex", 1, true);
        element.addStatement(new ZestComment("Comment 1"));
        element.addStatement(new ZestComment("Comment 2"));
        return List.of(element);
    }

    @Test
    void shouldDeepCopyLoopThatHasNotRun() {
        // Given
        ZestLoopRegex loop =
                new ZestLoopRegex("variableName", "inputVariableName", "regex", 1, true);
        loop.addStatement(new ZestComment("Comment"));
        // When
        ZestLoopRegex copy = loop.deepCopy();
        // Then
        assertEquals("variableName", copy.getVariableName());
        assertEquals("regex", copy.getRegex());
        assertEquals(1, copy.getStatements().size());
        assertEquals("inputVariableName", copy.getInputVariableName());
        assertEquals(1, copy.getGroupIndex());
        assertEquals(true, copy.isCaseExact());
    }
}
