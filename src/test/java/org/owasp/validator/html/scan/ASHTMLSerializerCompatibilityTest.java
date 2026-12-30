/*
This is used to test parity with the old-xerces implementation.
Add xerces dependency to the pom.xml file, uncomment this file and ASHTMLSerializerOld.java to run tests in this file
 */
/*
package org.owasp.validator.html.scan;

import static org.junit.Assert.assertEquals;

import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.apache.xml.serialize.OutputFormat;
import org.htmlunit.cyberneko.xerces.dom.DocumentImpl;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.owasp.validator.html.Policy;
import org.owasp.validator.html.test.TestPolicy;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.ContentHandler;
import org.xml.sax.ext.LexicalHandler;
import org.xml.sax.helpers.AttributesImpl;

*/
/** Retains the old serializer as an independent oracle during the migration. *//*

@SuppressWarnings("deprecation")
@RunWith(Parameterized.class)
public class ASHTMLSerializerCompatibilityTest {
  private final TestPolicy policy;
  private final HtmlOutputFormat format;
  private final OutputFormat legacyFormat;

  public ASHTMLSerializerCompatibilityTest(
      String name, TestPolicy policy, HtmlOutputFormat format, OutputFormat legacyFormat) {
    this.policy = policy;
    this.format = format;
    this.legacyFormat = legacyFormat;
  }

  @Parameterized.Parameters(name = "{0}")
  public static Collection<Object[]> formats() throws Exception {
    List<Object[]> result = new ArrayList<>();
    TestPolicy base = TestPolicy.getInstance();
    result.add(
        new Object[] {"defaults", base, HtmlOutputFormat.builder().build(), new OutputFormat()});
    for (boolean indent : new boolean[] {false, true}) {
      for (boolean preserve : new boolean[] {false, true}) {
        for (boolean omitDoctype : new boolean[] {false, true}) {
          for (boolean entities : new boolean[] {false, true}) {
            TestPolicy policy =
                base.cloneWithDirective(Policy.FORMAT_OUTPUT, Boolean.toString(indent))
                    .cloneWithDirective(Policy.PRESERVE_SPACE, Boolean.toString(preserve))
                    .cloneWithDirective(
                        Policy.OMIT_DOCTYPE_DECLARATION, Boolean.toString(omitDoctype))
                    .cloneWithDirective(
                        Policy.ENTITY_ENCODE_INTL_CHARS, Boolean.toString(entities));
            // Deliberately reproduce the original factory independently, including setter order.
            OutputFormat old = new OutputFormat();
            old.setOmitXMLDeclaration(policy.isOmitXmlDeclaration());
            old.setOmitDocumentType(policy.isOmitDoctypeDeclaration());
            old.setPreserveEmptyAttributes(true);
            old.setPreserveSpace(policy.isPreserveSpace());
            if (policy.isFormatOutput()) {
              old.setLineWidth(80);
              old.setIndenting(true);
              old.setIndent(2);
            }
            result.add(
                new Object[] {
                  "policy indent="
                      + indent
                      + " preserve="
                      + preserve
                      + " omitDoctype="
                      + omitDoctype
                      + " entities="
                      + entities,
                  policy,
                  new AntiSamyDOMScanner(policy).getOutputFormat(),
                  old
                });
          }
        }
      }
    }
    add(result, base, "omit comments", HtmlOutputFormat.builder().omitComments(true).build());
    add(
        result,
        base,
        "preserve empty attributes",
        HtmlOutputFormat.builder().preserveEmptyAttributes(true).build());
    add(
        result,
        base,
        "CRLF formatted",
        HtmlOutputFormat.builder().indent(4).lineSeparator("\r\n").build());
    add(result, base, "CRLF unformatted", HtmlOutputFormat.builder().lineSeparator("\r\n").build());
    add(
        result,
        base,
        "narrow wrapping",
        HtmlOutputFormat.builder().indent(3).lineWidth(24).build());
    add(
        result,
        base,
        "explicit width 80",
        HtmlOutputFormat.builder().indent(2).lineWidth(80).build());
    add(result, base, "no wrapping", HtmlOutputFormat.builder().indent(5).lineWidth(0).build());
    add(
        result,
        base,
        "indentation cap",
        HtmlOutputFormat.builder().indent(20).lineWidth(24).build());
    add(
        result,
        base,
        "public only",
        HtmlOutputFormat.builder().doctype("-//Example//EN", null).build());
    add(
        result,
        base,
        "system only",
        HtmlOutputFormat.builder().doctype(null, "https://example.test/a.dtd").build());
    add(
        result,
        base,
        "doctype escaping",
        HtmlOutputFormat.builder()
            .indent(2)
            .doctype("quote\"\u00e4", "https://example.test/a.dtd")
            .build());
    add(
        result,
        base,
        "ASCII",
        HtmlOutputFormat.builder().encoding(StandardCharsets.US_ASCII).build());
    add(
        result,
        base,
        "Latin-1",
        HtmlOutputFormat.builder().encoding(StandardCharsets.ISO_8859_1).build());
    add(
        result,
        base,
        "UTF-16",
        HtmlOutputFormat.builder().encoding(StandardCharsets.UTF_16).build());
    add(
        result,
        base,
        "UTF-16BE",
        HtmlOutputFormat.builder().encoding(StandardCharsets.UTF_16BE).build());
    add(
        result,
        base,
        "UTF-16LE",
        HtmlOutputFormat.builder().encoding(StandardCharsets.UTF_16LE).build());
    add(
        result,
        base.cloneWithDirective(Policy.ENTITY_ENCODE_INTL_CHARS, "true"),
        "ASCII with entities",
        HtmlOutputFormat.builder().encoding(StandardCharsets.US_ASCII).build());
    add(
        result,
        base,
        "combined",
        HtmlOutputFormat.builder()
            .indent(4)
            .lineWidth(32)
            .lineSeparator("\r\n")
            .omitComments(true)
            .preserveSpace(true)
            .preserveEmptyAttributes(true)
            .omitDocumentType(true)
            .build());
    OutputFormat unused = new OutputFormat();
    unused.setMethod("xml");
    unused.setVersion("1.1");
    unused.setMediaType("application/xml");
    unused.setOmitXMLDeclaration(true);
    unused.setStandalone(true);
    unused.setCDataElements(new String[] {"div", "b"});
    unused.setNonEscapingElements(new String[] {"div", "b"});
    unused.setAllowJavaNames(true);
    result.add(
        new Object[] {
          "unused options do not affect HTML", base, HtmlOutputFormat.builder().build(), unused
        });
    return result;
  }

  private static void add(
      List<Object[]> cases, TestPolicy policy, String name, HtmlOutputFormat format) {
    OutputFormat old = new OutputFormat();
    old.setEncoding(format.getEncoding().name());
    old.setDoctype(format.getDoctypePublic(), format.getDoctypeSystem());
    old.setOmitDocumentType(format.isOmitDocumentType());
    old.setOmitComments(format.isOmitComments());
    old.setPreserveEmptyAttributes(format.isPreserveEmptyAttributes());
    old.setPreserveSpace(format.isPreserveSpace());
    old.setIndent(format.getIndent());
    old.setLineWidth(format.getLineWidth());
    old.setLineSeparator(format.getLineSeparator());
    cases.add(new Object[] {name, policy, format, old});
  }

  @Test
  public void domOutputMatchesOldImplementation() throws Exception {
    DocumentFragment input = fixture();
    StringWriter expected = new StringWriter();
    StringWriter actual = new StringWriter();
    new ASHTMLSerializerOld(expected, legacyFormat, policy).serialize(input);
    new ASHTMLSerializer(actual, format, policy).serialize(input);
    assertEquals(expected.toString(), actual.toString());
  }

  @Test
  public void saxOutputMatchesOldImplementation() throws Exception {
    DocumentFragment input = fixture();
    StringWriter expected = new StringWriter();
    StringWriter actual = new StringWriter();
    emit(input, new ASHTMLSerializerOld(expected, legacyFormat, policy));
    emit(input, new ASHTMLSerializer(actual, format, policy));
    assertEquals(expected.toString(), actual.toString());
  }

  private DocumentFragment fixture() {
    Document doc = new DocumentImpl();
    DocumentFragment fragment = doc.createDocumentFragment();
    fragment.appendChild(doc.createComment(" before root "));
    Element div = doc.createElement("div");
    div.setAttribute("title", "");
    div.setAttribute("data-value", "\"<&\u00e4\u4e2d\uD83D\uDC95");
    fragment.appendChild(div);
    div.appendChild(doc.createTextNode("start \t\n \u00e4 \u20ac \u4e2d \uD83D\uDC95 "));
    div.appendChild(doc.createComment(" nested "));
    Element nested = doc.createElement("div");
    div.appendChild(nested);
    Element bold = doc.createElement("b");
    nested.appendChild(bold);
    bold.appendChild(doc.createTextNode(String.join(" ", Collections.nCopies(24, "words"))));
    Element anchor = doc.createElement("a");
    anchor.setAttribute("href", "https://example.test/?q=\"<x>\"&next=1");
    div.appendChild(anchor);
    div.appendChild(doc.createElement("br"));
    Element input = doc.createElement("input");
    input.setAttribute("disabled", "disabled");
    input.setAttribute("value", "");
    div.appendChild(input);
    Element pre = doc.createElement("pre");
    pre.appendChild(doc.createTextNode("first\n  second\tlast"));
    div.appendChild(pre);
    Element style = doc.createElement("style");
    style.appendChild(doc.createTextNode("p:before { content: \"<&>\"; }"));
    div.appendChild(style);
    fragment.appendChild(doc.createComment(" after root "));
    fragment.appendChild(doc.createElement("hr"));
    return fragment;
  }

  private static void emit(DocumentFragment fragment, ContentHandler handler) throws Exception {
    handler.startDocument();
    for (Node node = fragment.getFirstChild(); node != null; node = node.getNextSibling()) {
      emitNode(node, handler);
    }
    handler.endDocument();
  }

  private static void emitNode(Node node, ContentHandler handler) throws Exception {
    switch (node.getNodeType()) {
      case Node.ELEMENT_NODE:
        AttributesImpl attributes = new AttributesImpl();
        NamedNodeMap source = node.getAttributes();
        for (int i = 0; i < source.getLength(); i++) {
          Node attribute = source.item(i);
          attributes.addAttribute(
              "", "", attribute.getNodeName(), "CDATA", attribute.getNodeValue());
        }
        handler.startElement("", node.getNodeName(), node.getNodeName(), attributes);
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
          emitNode(child, handler);
        }
        handler.endElement("", node.getNodeName(), node.getNodeName());
        break;
      case Node.TEXT_NODE:
        // Split callbacks deliberately: layout and escaping must not depend on SAX chunk
        // boundaries.
        char[] chars = node.getNodeValue().toCharArray();
        for (int offset = 0; offset < chars.length; offset += 3) {
          handler.characters(chars, offset, Math.min(3, chars.length - offset));
        }
        break;
      case Node.COMMENT_NODE:
        char[] comment = node.getNodeValue().toCharArray();
        ((LexicalHandler) handler).comment(comment, 0, comment.length);
        break;
      default:
        throw new AssertionError("Unexpected fixture node: " + node.getNodeType());
    }
  }
}
*/
