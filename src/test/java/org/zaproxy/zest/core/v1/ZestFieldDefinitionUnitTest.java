/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import java.util.List;

/** Unit tests for {@link ZestFieldDefinition}. */
class ZestFieldDefinitionUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        var element = new ZestFieldDefinition("formName", "fieldName");
        element.setFormIndex(1);
        return List.of(element);
    }
}
