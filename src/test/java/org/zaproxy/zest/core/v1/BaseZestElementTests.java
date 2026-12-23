/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import java.util.List;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** Common tests for {@link ZestElement} implementations. */
@TestInstance(Lifecycle.PER_CLASS)
abstract class BaseZestElementTests {

    private static final String[] IGNORED_FIELDS = {"previous", "next"};

    /**
     * Gets the Zest elements to use for (de)serialization tests.
     *
     * @return the Zest elements.
     * @throws Exception if an error occurred while creating the elements.
     * @see #shouldSerializeAndDeserializeJson(ZestElement)
     */
    protected abstract List<ZestElement> getElementsForSerialization() throws Exception;

    @ParameterizedTest
    @MethodSource("getElementsForSerialization")
    void shouldSerializeAndDeserializeJson(ZestElement element) {
        // Given / When
        String json = assertDoesNotThrow(() -> ZestJSON.toString(element));
        ZestElement convertedElement = ZestJSON.fromString(json);
        // Then
        assertThat(ZestJSON.toString(convertedElement)).isEqualTo(json);
        assertThat(convertedElement)
                .usingRecursiveComparison()
                .ignoringFields(getSerializationIgnoreFields())
                .isEqualTo(element);
    }

    protected String[] getSerializationIgnoreFields() {
        return IGNORED_FIELDS;
    }

    protected static <T extends ZestStatement> T disabled(T element) {
        element.setEnabled(false);
        return element;
    }
}
