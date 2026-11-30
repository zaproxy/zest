/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link ZestComment}. */
class ZestCommentUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        return List.of(new ZestComment("comment"));
    }

    @Test
    void shouldDeepCopyIndexAndEnabledState() {
        // Given
        ZestComment comment = new ZestComment(5);
        comment.setComment("comment");
        comment.setEnabled(false);
        // When
        ZestComment copy = comment.deepCopy();
        // Then
        assertEquals("comment", copy.getComment());
        assertEquals(5, copy.getIndex());
        assertFalse(copy.isEnabled());
    }
}
