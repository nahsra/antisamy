package org.owasp.validator.html.scan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.owasp.validator.html.Policy;
import org.owasp.validator.html.test.TestPolicy;

public class HtmlOutputFormatTest {
  @Test
  public void defaultsMatchHistoricalValues() {
    HtmlOutputFormat format = HtmlOutputFormat.builder().build();

    assertEquals(StandardCharsets.UTF_8, format.getEncoding());
    assertNull(format.getDoctypePublic());
    assertNull(format.getDoctypeSystem());
    assertFalse(format.isOmitDocumentType());
    assertFalse(format.isOmitComments());
    assertFalse(format.isPreserveEmptyAttributes());
    assertFalse(format.isPreserveSpace());
    assertFalse(format.isIndenting());
    assertEquals(0, format.getIndent());
    assertEquals(72, format.getLineWidth());
    assertEquals("\n", format.getLineSeparator());
  }

  @Test
  public void policyOverridesKeepHistoricalEffectiveValues() throws Exception {
    TestPolicy policy =
        TestPolicy.getInstance()
            .cloneWithDirective(Policy.FORMAT_OUTPUT, "true")
            .cloneWithDirective(Policy.PRESERVE_SPACE, "true")
            .cloneWithDirective(Policy.OMIT_DOCTYPE_DECLARATION, "true");
    HtmlOutputFormat format = new AntiSamyDOMScanner(policy).getOutputFormat();

    assertTrue(format.isIndenting());
    assertEquals(2, format.getIndent());
    assertEquals(72, format.getLineWidth());
    assertTrue(format.isPreserveSpace());
    assertTrue(format.isPreserveEmptyAttributes());
    assertTrue(format.isOmitDocumentType());
    assertFalse(format.isOmitComments());
    assertEquals(StandardCharsets.UTF_8, format.getEncoding());
    assertEquals("\n", format.getLineSeparator());
    assertNull(format.getDoctypePublic());
    assertNull(format.getDoctypeSystem());
  }

  @Test
  public void builtFormatsAreIndependentOfLaterBuilderChanges() {
    HtmlOutputFormat.Builder builder =
        HtmlOutputFormat.builder()
            .lineWidth(80)
            .indent(2)
            .encoding(StandardCharsets.US_ASCII)
            .doctype("public", "system")
            .omitComments(true)
            .omitDocumentType(true)
            .preserveEmptyAttributes(true)
            .preserveSpace(true)
            .lineSeparator("\r\n");
    HtmlOutputFormat first = builder.build();
    builder
        .lineWidth(0)
        .indent(0)
        .encoding(StandardCharsets.UTF_8)
        .doctype(null, null)
        .omitComments(false)
        .omitDocumentType(false)
        .preserveEmptyAttributes(false)
        .preserveSpace(false)
        .lineSeparator(null)
        .build();

    assertEquals(80, first.getLineWidth());
    assertEquals(2, first.getIndent());
    assertEquals(StandardCharsets.US_ASCII, first.getEncoding());
    assertEquals("public", first.getDoctypePublic());
    assertEquals("system", first.getDoctypeSystem());
    assertEquals("\r\n", first.getLineSeparator());
    assertTrue(first.isOmitComments());
    assertTrue(first.isOmitDocumentType());
    assertTrue(first.isPreserveSpace());
    assertTrue(first.isPreserveEmptyAttributes());
  }
}
