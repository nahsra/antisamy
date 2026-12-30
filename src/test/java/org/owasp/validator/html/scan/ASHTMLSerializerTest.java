package org.owasp.validator.html.scan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.junit.Before;
import org.junit.Test;
import org.owasp.validator.html.InternalPolicy;
import org.owasp.validator.html.Policy;
import org.owasp.validator.html.test.TestPolicy;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.AttributesImpl;

/** Exercises serialization directly, without parser normalization or policy filtering. */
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
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().build();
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
    assertEquals(
        "<pre>" + whitespace + "</pre>",
        serialize(policy, true, false).trim());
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
  public void saxWritesLeadingCommentsAfterDoctypeBeforeFirstElement() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().omitDocumentType(false).build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    saxComment(serializer, " first ");
    saxComment(serializer, " second ");
    serializer.startElement("", "div", "div", new AttributesImpl());
    serializer.endElement("", "div", "div");
    serializer.endDocument();

    assertEquals(
        "<!DOCTYPE HTML PUBLIC \"-//W3C//DTD HTML 4.01//EN\" "
            + "\"http://www.w3.org/TR/html4/strict.dtd\">\n"
            + "<!-- first --><!-- second --><div></div>",
        output.toString());
  }

  @Test
  public void saxWritesLeadingCommentsWhenDoctypeIsOmitted() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    saxComment(serializer, " before ");
    serializer.startElement("", "div", "div", new AttributesImpl());
    serializer.endElement("", "div", "div");
    serializer.endDocument();

    assertEquals("<!-- before --><div></div>", output.toString());
  }

  @Test
  public void saxDefersCommentsBetweenTopLevelElementsUntilEndDocument() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    serializer.startElement("", "div", "div", new AttributesImpl());
    serializer.endElement("", "div", "div");
    saxComment(serializer, " between ");
    serializer.startElement("", "br", "br", new AttributesImpl());
    serializer.endElement("", "br", "br");
    serializer.endDocument();

    // Preserve Xerces' fragment-ordering quirk: this comment follows both root elements.
    assertEquals("<div></div><br/><!-- between -->", output.toString());
  }

  @Test
  public void saxFlushesTrailingCommentsAtEndDocument() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    serializer.startElement("", "div", "div", new AttributesImpl());
    serializer.endElement("", "div", "div");
    saxComment(serializer, " first ");
    saxComment(serializer, " second ");
    serializer.endDocument();

    assertEquals("<div></div><!-- first --><!-- second -->", output.toString());
  }

  @Test
  public void saxFlushesCommentOnlyInputWithoutAddingDoctype() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().omitDocumentType(false).build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    saxComment(serializer, " first ");
    saxComment(serializer, " second ");
    serializer.endDocument();

    // Without an element there is no doctype, but endDocument must still emit the comments.
    assertEquals("<!-- first --><!-- second -->", output.toString());
  }

  @Test
  public void saxFormatsPendingCommentsOnSeparateLines() throws Exception {
    StringWriter output = new StringWriter();
    HtmlOutputFormat format = formatBuilder().indent(2).build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(output, format, policy);

    serializer.startDocument();
    saxComment(serializer, " first ");
    saxComment(serializer, " second ");
    serializer.startElement("", "div", "div", new AttributesImpl());
    serializer.endElement("", "div", "div");
    saxComment(serializer, " last ");
    serializer.endDocument();

    assertEquals(
        "<!-- first -->\n<!-- second -->\n<div></div>\n<!-- last -->\n", output.toString());
  }

  private void saxComment(ASHTMLSerializer serializer, String value) throws SAXException {
    char[] chars = value.toCharArray();
    serializer.comment(chars, 0, chars.length);
  }

  @Test
  public void usesHtml4NamesForInternationalEntities() throws Exception {
    fragment.appendChild(
        document.createTextNode("\u00a0\u00e4\u20ac\u03a3\u2014\u4e2d\uD83D\uDC95\u0160\u0161"));

    assertEquals(
        "&nbsp;&auml;&euro;&Sigma;&mdash;\u4e2d\uD83D\uDC95\u0160\u0161",
        serialize(
            policy.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, "true"), false, false));
  }

  @Test
  public void formattedTextKeepsHistoricalLineWidthAndIndentation() throws Exception {
    Element div = document.createElement("div");
    div.appendChild(document.createTextNode(String.join(" ", Collections.nCopies(20, "word"))));
    fragment.appendChild(div);

    assertEquals(
        "<div>"
            + String.join(" ", Collections.nCopies(13, "word"))
            + "\n  "
            + String.join(" ", Collections.nCopies(7, "word"))
            + "</div>\n",
        serialize(policy, true, false));
  }

  @Test
  public void propagatesDomWriterFailures() {
    fragment.appendChild(document.createTextNode("text"));
    HtmlOutputFormat format = formatBuilder().build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(failingWriter(), format, policy);

    assertThrows(IOException.class, () -> serializer.serialize(fragment));
  }

  @Test
  public void propagatesSaxWriterFailures() {
    HtmlOutputFormat format = formatBuilder().build();
    ASHTMLSerializer serializer = new ASHTMLSerializer(failingWriter(), format, policy);

    assertThrows(
        org.xml.sax.SAXException.class,
        () -> {
          serializer.startDocument();
          serializer.characters("text".toCharArray(), 0, 4);
          serializer.endDocument();
        });
  }

  private Writer failingWriter() {
    return new Writer() {
      @Override
      public void write(char[] chars, int offset, int length) throws IOException {
        throw new IOException("expected write failure");
      }

      @Override
      public void flush() throws IOException {
        throw new IOException("expected flush failure");
      }

      @Override
      public void close() {}
    };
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
    HtmlOutputFormat outputFormat =
        formatBuilder().indent(indent ? 2 : 0).preserveSpace(preserveSpace).build();
    StringWriter output = new StringWriter();
    new ASHTMLSerializer(output, outputFormat, configured).serialize(fragment);
    return output.toString();
  }

  private HtmlOutputFormat.Builder formatBuilder() {
    return HtmlOutputFormat.builder()
        .omitDocumentType(true)
        .preserveEmptyAttributes(true)
        .preserveSpace(false)
        .indent(0);
  }
}
