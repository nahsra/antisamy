package org.owasp.validator.html.scan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import org.apache.xml.serialize.OutputFormat;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.junit.Before;
import org.junit.Test;
import org.owasp.validator.html.InternalPolicy;
import org.owasp.validator.html.Policy;
import org.owasp.validator.html.test.TestPolicy;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.xml.sax.helpers.AttributesImpl;

/** Exercises serialization directly, without parser normalization or policy filtering. */
@SuppressWarnings("deprecation")
public class ASHTMLSerializerTest {
  private TestPolicy policy;
  private Document document;
  private DocumentFragment fragment;

  @Before
  public void setUp() throws Exception {
    policy = TestPolicy.getInstance();
    document = new DocumentImpl();
    fragment = document.createDocumentFragment();
  }

  @Test
  public void escapesUriWithoutTruncatingAtQuotesOrDoubleEncoding() throws Exception {
    Element anchor = document.createElement("a");
    anchor.setAttribute("href", "https://example.com/?q=\"<tag>\"&next=1");
    anchor.appendChild(document.createTextNode("link"));
    fragment.appendChild(anchor);

    assertEquals(
        "<a href=\"https://example.com/?q=&quot;&lt;tag&gt;&quot;&amp;next=1\">link</a>",
        serialize(policy, false, false));
  }

  @Test
  public void saxEventsEscapeUriAndCloseEmptyElementsLikeDomSerialization() throws Exception {
    OutputFormat format = new OutputFormat();
    format.setOmitXMLDeclaration(true);
    format.setOmitDocumentType(true);
    StringWriter output = new StringWriter();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);
    AttributesImpl attributes = new AttributesImpl();
    attributes.addAttribute("", "href", "href", "CDATA", "https://example.com/?q=\"x\"&next=1");

    serializer.startDocument();
    serializer.startElement("", "a", "a", attributes);
    char[] text = "link & text".toCharArray();
    serializer.characters(text, 0, text.length);
    serializer.endElement("", "a", "a");
    serializer.startElement("", "br", "br", new AttributesImpl());
    serializer.endElement("", "br", "br");
    serializer.endDocument();

    assertEquals(
        "<a href=\"https://example.com/?q=&quot;x&quot;&amp;next=1\">link &amp; text</a><br/>",
        output.toString());
  }

  @Test
  public void escapesTextAndOrdinaryAttributesInBothEntityModes() throws Exception {
    Element div = document.createElement("div");
    div.setAttribute("title", "\"<&\u00e4");
    div.appendChild(document.createTextNode("<&>\u00e4"));
    fragment.appendChild(div);

    for (boolean encode : new boolean[] {false, true}) {
      TestPolicy configured =
          policy.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, Boolean.toString(encode));
      String international = encode ? "&auml;" : "\u00e4";
      assertEquals(
          "<div title=\"&quot;&lt;&amp;"
              + international
              + "\">&lt;&amp;&gt;"
              + international
              + "</div>",
          serialize(configured, false, false));
    }
  }

  @Test
  public void distinguishesLiteralEntityTextFromAnActualEntityCharacter() throws Exception {
    fragment.appendChild(document.createTextNode("&amp; \u00a0"));
    TestPolicy configured = policy.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, "true");

    assertEquals("&amp;amp; &nbsp;", serialize(configured, false, false));
  }

  @Test
  public void preservesEmptyOrdinaryAttributesAndMinimizesBooleanAttributes() throws Exception {
    Element input = document.createElement("input");
    input.setAttribute("title", "");
    input.setAttribute("disabled", "disabled");
    fragment.appendChild(input);

    String output = serialize(policy, false, false);
    assertTrue(output.contains("title=\"\""));
    assertTrue(output.contains(" disabled"));
    assertFalse(output.contains("disabled="));
    assertTrue(output.endsWith("/>"));
  }

  @Test
  public void closingTagPolicyOverridesVoidElementSyntax() throws Exception {
    fragment.appendChild(document.createElement("br"));

    assertEquals("<br/>", serialize(closingPolicy(false), false, false));
    assertEquals("<br></br>", serialize(closingPolicy(true), false, false));
  }

  @Test
  public void emptyNonVoidElementsKeepExplicitClosingTags() throws Exception {
    fragment.appendChild(document.createElement("div"));
    fragment.appendChild(document.createElement("a"));

    assertEquals("<div></div><a></a>", serialize(policy, false, false));
  }

  @Test
  public void preservesWhitespaceInsidePreWhenIndenting() throws Exception {
    Element pre = document.createElement("pre");
    String whitespace = "  first\n\tsecond  ";
    pre.appendChild(document.createTextNode(whitespace));
    fragment.appendChild(pre);

    assertEquals("<pre>" + whitespace + "</pre>", serialize(policy, true, false).trim());
  }

  @Test
  public void preservesRawStyleContent() throws Exception {
    Element style = document.createElement("style");
    String css = "p:before { content: \"<&>\"; }";
    style.appendChild(document.createTextNode(css));
    fragment.appendChild(style);

    assertEquals("<style>" + css + "</style>", serialize(policy, false, false));
  }

  @Test
  public void commentsOnlyFragmentIsNotDropped() throws Exception {
    fragment.appendChild(document.createComment(" first "));
    fragment.appendChild(document.createComment(" second "));

    assertEquals("<!-- first --><!-- second -->", serialize(policy, false, false));
  }

  @Test
  public void mixedFragmentPreservesOrderAcrossOutputOptions() throws Exception {
    fragment.appendChild(document.createTextNode("before "));
    fragment.appendChild(document.createComment(" middle "));
    Element bold = document.createElement("b");
    bold.appendChild(document.createTextNode("\u00e4 & after"));
    fragment.appendChild(bold);

    for (boolean encode : new boolean[] {false, true}) {
      for (boolean indent : new boolean[] {false, true}) {
        for (boolean preserveSpace : new boolean[] {false, true}) {
          TestPolicy configured =
              policy.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, Boolean.toString(encode));
          String output = serialize(configured, indent, preserveSpace);
          assertEquals(
              "before <!-- middle --><b>" + (encode ? "&auml;" : "\u00e4") + " &amp; after</b>",
              output.trim());
        }
      }
    }
  }

  private InternalPolicy closingPolicy(boolean requireClosing) throws Exception {
    String xml =
        "<anti-samy-rules><directives/><common-regexps/><common-attributes/>"
            + "<global-tag-attributes/><tag-rules/><css-rules/>"
            + "<allowed-empty-tags><literal-list><literal value=\"br\"/>"
            + "</literal-list></allowed-empty-tags><require-closing-tags><literal-list>"
            + (requireClosing ? "<literal value=\"br\"/>" : "")
            + "</literal-list></require-closing-tags></anti-samy-rules>";
    return (InternalPolicy)
        Policy.getInstance(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
  }

  private String serialize(InternalPolicy configured, boolean indent, boolean preserveSpace)
      throws Exception {
    OutputFormat format = new OutputFormat();
    format.setOmitXMLDeclaration(true);
    format.setOmitDocumentType(true);
    format.setPreserveEmptyAttributes(true);
    if (indent) {
      format.setIndenting(true);
      format.setIndent(2);
    }
    format.setPreserveSpace(preserveSpace);
    StringWriter output = new StringWriter();
    new ASHTMLSerializer(output, format, configured).serialize(fragment);
    return output.toString();
  }
}
