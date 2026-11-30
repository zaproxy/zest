/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/. */
package org.zaproxy.zest.test.v1;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.zaproxy.zest.core.v1.ZestAssignReplace;
import org.zaproxy.zest.core.v1.ZestJSON;
import org.zaproxy.zest.core.v1.ZestResponse;
import org.zaproxy.zest.core.v1.ZestVariables;

/** */
class ZestAssignReplaceUnitTest {

    /**
     * Method testSimpleCase.
     *
     * @throws Exception
     */
    @Test
    void testSimpleCase() throws Exception {
        ZestAssignReplace ast = new ZestAssignReplace();
        ZestResponse resp =
                new ZestResponse(
                        null, "Header prefix12345postfix", "Body Prefix54321Postfix", 200, 0);
        TestRuntime rt = new TestRuntime(resp);

        ast.setVariableName(ZestVariables.RESPONSE_HEADER);
        ast.setReplace("12345");
        ast.setReplacement("ABC");
        assertEquals("Header prefixABCpostfix", ast.assign(resp, rt));

        ast.setVariableName(ZestVariables.RESPONSE_BODY);
        ast.setReplace("54321");
        ast.setReplacement("ZZZZ");
        assertEquals("Body PrefixZZZZPostfix", ast.assign(resp, rt));

        ast.setVariableName(ZestVariables.RESPONSE_HEADER);
        ast.setReplace("1.*5");
        ast.setReplacement("ABC");
        ast.setRegex(true);
        assertEquals("Header prefixABCpostfix", ast.assign(resp, rt));
    }

    @Test
    void testSerialization() {
        ZestAssignReplace assign = new ZestAssignReplace("var", "aaa", "bbb", false, true);

        String str = ZestJSON.toString(assign);

        ZestAssignReplace assign2 = (ZestAssignReplace) ZestJSON.fromString(str);

        assertEquals(assign.getElementType(), assign2.getElementType());
        assertEquals(assign.getVariableName(), assign2.getVariableName());
        assertEquals(assign.getReplace(), assign2.getReplace());
        assertEquals(assign.getReplacement(), assign2.getReplacement());
        assertEquals(assign.isCaseExact(), assign2.isCaseExact());
        assertEquals(assign.isRegex(), assign2.isRegex());
    }

    @Test
    void shouldReplaceStringWithDifferentCaseWhenUsingPlainStringReplacementWithoutExactCase()
            throws Exception {
        // Given
        boolean regex = false;
        boolean exactCase = false;
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "XyZ", "123", regex, exactCase);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "Xyz xyz"));
        // Then
        assertEquals(assignment, "123 123");
    }

    @Test
    void shouldReplaceStringWithDifferentCaseWhenUsingRegexReplacementWithoutExactCase()
            throws Exception {
        // Given
        boolean regex = true;
        boolean exactCase = false;
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "Xy[Z]", "123", regex, exactCase);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "Xyz xyz"));
        // Then
        assertEquals(assignment, "123 123");
    }

    @Test
    void shouldReplaceStringWithExactCaseWhenUsingPlainStringReplacementWithExactCase()
            throws Exception {
        // Given
        boolean regex = false;
        boolean exactCase = true;
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "Xyz", "123", regex, exactCase);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "Xyz xyz"));
        // Then
        assertEquals(assignment, "123 xyz");
    }

    @Test
    void shouldReplaceStringWithExactCaseWhenUsingRegexReplacementWithExactCase() throws Exception {
        // Given
        boolean regex = true;
        boolean exactCase = true;
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "Xy[z]", "123", regex, exactCase);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "Xyz xyz"));
        // Then
        assertEquals(assignment, "123 xyz");
    }

    private static TestRuntime createRuntime(String varName, String varValue) {
        TestRuntime runtime = new TestRuntime();
        runtime.setVariable(varName, varValue);
        return runtime;
    }

    @Test
    void shouldReplaceWithLiteralDollarAndBackslashIfNotRegex() throws Exception {
        // Given
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "price", "$1\\", false, false);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "The price"));
        // Then
        assertEquals("The $1\\", assignment);
    }

    @Test
    void shouldReplaceWithGroupReferenceIfRegex() throws Exception {
        // Given
        String varName = "VarName";
        ZestAssignReplace assign = new ZestAssignReplace(varName, "(a+)b", "$1c", true, false);
        // When
        String assignment = assign.assign(null, createRuntime(varName, "xaab"));
        // Then
        assertEquals("xaac", assignment);
    }
}
