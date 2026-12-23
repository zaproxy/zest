/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.core.v1;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Unit tests for {@link ZestLoopTokenFileSet}. */
class ZestLoopTokenFileSetUnitTest extends BaseZestElementTests {

    @Override
    protected List<ZestElement> getElementsForSerialization() throws Exception {
        Path file = Files.createTempFile("ZestLoopTokenFileSetUnitTest", "");
        return List.of(new ZestLoopTokenFileSet(file.toAbsolutePath().toString()));
    }
}
