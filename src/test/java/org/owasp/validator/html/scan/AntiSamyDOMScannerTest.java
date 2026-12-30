package org.owasp.validator.html.scan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;
import org.owasp.validator.html.CleanResults;
import org.owasp.validator.html.Policy;
import org.owasp.validator.html.ScanException;
import org.owasp.validator.html.test.TestPolicy;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

public class AntiSamyDOMScannerTest {
  private TestPolicy policy;

  @Before
  public void setUp() throws Exception {
    policy = TestPolicy.getInstance().cloneWithDirective(Policy.FORMAT_OUTPUT, "false");
  }

  @Test
  public void rejectsNullInputWithWrappedCause() {
    ScanException exception =
        assertThrows(ScanException.class, () -> new AntiSamyDOMScanner(policy).scan(null));

    assertTrue(exception.getCause() instanceof NullPointerException);
  }

  @Test
  public void emptyInputReturnsEmptyHtmlAndFragment() throws Exception {
    AntiSamyDOMScanner scanner = new AntiSamyDOMScanner(policy);
    CleanResults result = scanner.scan("");

    assertEquals("", result.getCleanHTML());
    assertNotNull(result.getCleanXMLDocumentFragment());
    assertFalse(result.getCleanXMLDocumentFragment().hasChildNodes());
    assertTrue(result.getErrorMessages().isEmpty());
    assertSame(result, scanner.getResults());
  }

  @Test
  public void acceptsInputAtMaximumLengthAndRejectsOneCharacterMore() throws Exception {
    String input = "<b>safe</b>";
    TestPolicy limited =
        policy.cloneWithDirective(Policy.MAX_INPUT_SIZE, Integer.toString(input.length()));

    CleanResults result = new AntiSamyDOMScanner(limited).scan(input);
    assertEquals(input, result.getCleanHTML());
    assertTrue(result.getErrorMessages().isEmpty());

    ScanException exception =
        assertThrows(ScanException.class, () -> new AntiSamyDOMScanner(limited).scan(input + "x"));
    assertNotNull(exception.getMessage());
    assertFalse(exception.getMessage().isEmpty());
  }

  @Test
  public void maximumLengthCountsUtf16CodeUnits() throws Exception {
    String input = "<b>\uD83D\uDC95</b>";
    TestPolicy limited =
        policy.cloneWithDirective(Policy.MAX_INPUT_SIZE, Integer.toString(input.length() - 1));

    assertThrows(ScanException.class, () -> new AntiSamyDOMScanner(limited).scan(input));
  }

  @Test
  public void supplementaryCharactersSurviveBothEntityEncodingModes() throws Exception {
    String text = "before \uD83D\uDC95 after";
    for (boolean encode : new boolean[] {false, true}) {
      TestPolicy configured =
          policy.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, Boolean.toString(encode));
      CleanResults result = new AntiSamyDOMScanner(configured).scan("<b>" + text + "</b>");

      assertEquals(text, result.getCleanXMLDocumentFragment().getTextContent());
      CleanResults reparsed = new AntiSamyDOMScanner(configured).scan(result.getCleanHTML());
      assertEquals(text, reparsed.getCleanXMLDocumentFragment().getTextContent());
    }
  }

  @Test
  public void removesInvalidXmlCharactersEmbeddedInOtherwiseValidText() throws Exception {
    for (char invalid : new char[] {0, 1, 0x1f, 0xfffe, 0xffff}) {
      CleanResults result =
          new AntiSamyDOMScanner(policy).scan("<b>before" + invalid + "after</b>");

      assertEquals(
          "Invalid character: " + (int) invalid, "<b>beforeafter</b>", result.getCleanHTML());
      assertEquals("beforeafter", result.getCleanXMLDocumentFragment().getTextContent());
    }
  }

  @Test
  public void removesUnpairedSurrogatesWithoutRemovingValidSupplementaryCharacters()
      throws Exception {
    for (char invalid : new char[] {0xd800, 0xdbff, 0xdc00, 0xdfff}) {
      CleanResults result =
          new AntiSamyDOMScanner(policy)
              .scan("<b>before" + invalid + "middle\uD83D\uDC95after</b>");

      assertEquals(
          "beforemiddle\uD83D\uDC95after", result.getCleanXMLDocumentFragment().getTextContent());
      assertFalse(result.getCleanHTML().indexOf(invalid) >= 0);
    }
  }

  @Test
  public void inputContainingOnlyInvalidXmlCharactersBecomesEmpty() throws Exception {
    CleanResults result = new AntiSamyDOMScanner(policy).scan("\u0000\u0001\uD888\uFFFE");

    assertEquals("", result.getCleanHTML());
    assertFalse(result.getCleanXMLDocumentFragment().hasChildNodes());
  }

  @Test
  public void validXmlWhitespaceSurvivesInvalidCharacterRemoval() throws Exception {
    TestPolicy configured = policy.cloneWithDirective(Policy.PRESERVE_SPACE, "true");
    CleanResults result =
        new AntiSamyDOMScanner(configured).scan("<pre>first\tsecond\nthird\u0001last</pre>");

    assertEquals("<pre>first\tsecond\nthirdlast</pre>", result.getCleanHTML());
    assertEquals("first\tsecond\nthirdlast", result.getCleanXMLDocumentFragment().getTextContent());
  }

  @Test
  public void acceptsExactlyMaximumDepthWithTextAtTheDeepestElement() throws Exception {
    // Text nodes count towards the scanner's depth limit as well as elements.
    StringBuilder input = new StringBuilder();
    for (int i = 0; i < 249; i++) {
      input.append("<div>");
    }
    input.append("safe");
    for (int i = 0; i < 249; i++) {
      input.append("</div>");
    }

    CleanResults result = new AntiSamyDOMScanner(policy).scan(input.toString());
    assertEquals("safe", result.getCleanXMLDocumentFragment().getTextContent());
    assertEquals(input.toString(), result.getCleanHTML());

    String tooDeep = "<div>" + input + "</div>";
    assertThrows(ScanException.class, () -> new AntiSamyDOMScanner(policy).scan(tooDeep));
  }

  @Test
  public void returnedFragmentContainsSanitizedAttributesAndChildren() throws Exception {
    CleanResults result =
        new AntiSamyDOMScanner(policy)
            .scan("<div onclick='alert(1)'>before<script>alert(2)</script><b>safe</b>after</div>");

    DocumentFragment fragment = result.getCleanXMLDocumentFragment();
    assertEquals(1, fragment.getChildNodes().getLength());
    Element div = (Element) fragment.getFirstChild();
    assertEquals("div", div.getTagName());
    assertFalse(div.hasAttribute("onclick"));
    assertEquals(0, div.getElementsByTagName("script").getLength());
    assertEquals("beforesafeafter", div.getTextContent());
    assertEquals("b", div.getChildNodes().item(1).getNodeName());
    assertEquals("<div>before<b>safe</b>after</div>", result.getCleanHTML());
  }

  @Test
  public void filteringUnknownWrappersPreservesSiblingOrder() throws Exception {
    CleanResults result =
        new AntiSamyDOMScanner(policy)
            .scan("<div>first<unknown><b>second</b>third</unknown><i>fourth</i>last</div>");

    assertEquals("<div>first<b>second</b>third<i>fourth</i>last</div>", result.getCleanHTML());
    assertEquals(
        "firstsecondthirdfourthlast", result.getCleanXMLDocumentFragment().getTextContent());
  }

  @Test
  public void commentsAndTextKeepTheirOrderInReturnedFragment() throws Exception {
    String input = "before<!-- first --><b>middle</b><!-- last -->after";
    TestPolicy configured = policy.cloneWithDirective(Policy.PRESERVE_COMMENTS, "true");
    CleanResults result = new AntiSamyDOMScanner(configured).scan(input);
    DocumentFragment fragment = result.getCleanXMLDocumentFragment();

    assertEquals(input, result.getCleanHTML());
    assertEquals(5, fragment.getChildNodes().getLength());
    assertEquals(Node.TEXT_NODE, fragment.getChildNodes().item(0).getNodeType());
    assertEquals(Node.COMMENT_NODE, fragment.getChildNodes().item(1).getNodeType());
    assertEquals(Node.ELEMENT_NODE, fragment.getChildNodes().item(2).getNodeType());
    assertEquals(Node.COMMENT_NODE, fragment.getChildNodes().item(3).getNodeType());
    assertEquals(Node.TEXT_NODE, fragment.getChildNodes().item(4).getNodeType());
  }

  @Test
  public void removedCommentsAreAbsentFromReturnedFragment() throws Exception {
    TestPolicy configured = policy.cloneWithDirective(Policy.PRESERVE_COMMENTS, "false");
    CleanResults result =
        new AntiSamyDOMScanner(configured)
            .scan("<!-- root --><div><!-- nested --><b>safe</b></div>");

    assertEquals("<div><b>safe</b></div>", result.getCleanHTML());
    DocumentFragment fragment = result.getCleanXMLDocumentFragment();
    assertEquals(1, fragment.getChildNodes().getLength());
    assertEquals(1, fragment.getFirstChild().getChildNodes().getLength());
    assertEquals("b", fragment.getFirstChild().getFirstChild().getNodeName());
  }

  @Test
  public void mixedContentSurvivesCombinationsOfOutputDirectives() throws Exception {
    String input = "before<!-- comment --><b>\u00e4 &amp; after</b>";
    for (boolean comments : new boolean[] {false, true}) {
      for (boolean entities : new boolean[] {false, true}) {
        for (boolean formatting : new boolean[] {false, true}) {
          for (boolean whitespace : new boolean[] {false, true}) {
            TestPolicy configured =
                policy
                    .cloneWithDirective(Policy.PRESERVE_COMMENTS, Boolean.toString(comments))
                    .cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, Boolean.toString(entities))
                    .cloneWithDirective(Policy.FORMAT_OUTPUT, Boolean.toString(formatting))
                    .cloneWithDirective(Policy.PRESERVE_SPACE, Boolean.toString(whitespace));
            CleanResults result = new AntiSamyDOMScanner(configured).scan(input);

            assertEquals(
                "before"
                    + (comments ? "<!-- comment -->" : "")
                    + "<b>"
                    + (entities ? "&auml;" : "\u00e4")
                    + " &amp; after</b>",
                result.getCleanHTML());
            assertEquals(
                "before\u00e4 & after", result.getCleanXMLDocumentFragment().getTextContent());
          }
        }
      }
    }
  }

  @Test
  public void declarationDirectivesDoNotDuplicateDoctypeAcrossFragmentRoots() throws Exception {
    for (boolean omitDoctype : new boolean[] {false, true}) {
      for (boolean omitXml : new boolean[] {false, true}) {
        TestPolicy configured =
            policy
                .cloneWithDirective(Policy.OMIT_DOCTYPE_DECLARATION, Boolean.toString(omitDoctype))
                .cloneWithDirective(Policy.OMIT_XML_DECLARATION, Boolean.toString(omitXml));
        String output =
            new AntiSamyDOMScanner(configured).scan("<b>first</b><i>second</i>").getCleanHTML();

        // HTML serialization does not emit an XML declaration, even when requested.
        assertFalse(output.contains("<?xml"));
        assertTrue(output.endsWith("<b>first</b><i>second</i>"));
        if (omitDoctype) {
          assertEquals("<b>first</b><i>second</i>", output);
        } else {
          assertTrue(output.startsWith("<!DOCTYPE HTML PUBLIC"));
          assertEquals(output.indexOf("<!DOCTYPE"), output.lastIndexOf("<!DOCTYPE"));
        }
      }
    }
  }
}
