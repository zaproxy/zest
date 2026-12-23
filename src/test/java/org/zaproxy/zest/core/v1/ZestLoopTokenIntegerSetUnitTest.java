/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import java.util.List;

/** Unit tests for {@link ZestLoopTokenIntegerSet}. */
class ZestLoopTokenIntegerSetUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() {
        var element = new ZestLoopTokenIntegerSet(0, 10);
        element.setStep(2);
        return List.of(element);
    }
}
