/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.commons.lang3.ArrayUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Unit tests for {@link ZestAssignRandomInteger}. */
class ZestAssignRandomIntegerUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        return List.of(new ZestAssignRandomInteger("variableName", 4, 2));
    }

    @Override
    protected String[] getSerializationIgnoreFields() {
        return ArrayUtils.addAll(super.getSerializationIgnoreFields(), new String[] {"rnd"});
    }

    @ParameterizedTest
    @CsvSource({"5, 5", "5, 4"})
    void shouldFailIfMaxIsNotGreaterThanMin(int min, int max) {
        // Given
        ZestAssignRandomInteger assign = new ZestAssignRandomInteger("var", min, max);
        // When / Then
        assertThrows(ZestAssignFailException.class, () -> assign.assign(null, null));
    }

    @Test
    void shouldAssignValueFromMinInclusiveToMaxExclusive() throws Exception {
        // Given
        ZestAssignRandomInteger assign = new ZestAssignRandomInteger("var", 1, 3);
        for (int i = 0; i < 100; i++) {
            // When
            int value = Integer.parseInt(assign.assign(null, null));
            // Then
            assertTrue(value == 1 || value == 2);
        }
    }

    @Test
    void shouldAssignValueWhenRangeExceedsIntegerMax() throws Exception {
        // Given
        ZestAssignRandomInteger assign = new ZestAssignRandomInteger("var", -1, Integer.MAX_VALUE);
        // When
        int value = Integer.parseInt(assign.assign(null, null));
        // Then
        assertTrue(value >= -1 && value < Integer.MAX_VALUE);
    }
}
