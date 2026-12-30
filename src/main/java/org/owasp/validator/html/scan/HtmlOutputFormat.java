package org.owasp.validator.html.scan;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Immutable effective settings for HTML output. The builder starts with the active defaults of the
 * historical OutputFormat. XML-only properties and encoding-name lookup internals are deliberately
 * excluded.
 */
public final class HtmlOutputFormat {
  private final Charset encoding;
  private final String doctypePublic;
  private final String doctypeSystem;
  private final boolean omitDocumentType;
  private final boolean omitComments;
  private final boolean preserveEmptyAttributes;
  private final boolean preserveSpace;
  private final int indent;
  private final int lineWidth;
  private final String lineSeparator;

  private HtmlOutputFormat(Builder builder) {
    encoding = builder.encoding;
    doctypePublic = builder.doctypePublic;
    doctypeSystem = builder.doctypeSystem;
    omitDocumentType = builder.omitDocumentType;
    omitComments = builder.omitComments;
    preserveEmptyAttributes = builder.preserveEmptyAttributes;
    preserveSpace = builder.preserveSpace;
    indent = builder.indent;
    lineWidth = builder.lineWidth;
    lineSeparator = builder.lineSeparator;
  }

  public static Builder builder() {
    return new Builder();
  }

  public Charset getEncoding() {
    return encoding;
  }

  public String getDoctypePublic() {
    return doctypePublic;
  }

  public String getDoctypeSystem() {
    return doctypeSystem;
  }

  public boolean isOmitDocumentType() {
    return omitDocumentType;
  }

  public boolean isOmitComments() {
    return omitComments;
  }

  public boolean isPreserveEmptyAttributes() {
    return preserveEmptyAttributes;
  }

  public boolean isPreserveSpace() {
    return preserveSpace;
  }

  public boolean isIndenting() {
    return indent > 0;
  }

  public int getIndent() {
    return indent;
  }

  public int getLineWidth() {
    return lineWidth;
  }

  public String getLineSeparator() {
    return lineSeparator;
  }

  /** Builder setters are independent: setting indentation does not reset line width. */
  public static final class Builder {
    private Charset encoding = StandardCharsets.UTF_8;
    private String doctypePublic;
    private String doctypeSystem;
    private boolean omitDocumentType;
    private boolean omitComments;
    private boolean preserveEmptyAttributes;
    private boolean preserveSpace;
    private int indent;
    private int lineWidth = 72;
    private String lineSeparator = "\n";

    private Builder() {}

    public Builder encoding(Charset value) {
      encoding = Objects.requireNonNull(value, "encoding");
      return this;
    }

    public Builder doctype(String publicId, String systemId) {
      doctypePublic = publicId;
      doctypeSystem = systemId;
      return this;
    }

    public Builder omitDocumentType(boolean value) {
      omitDocumentType = value;
      return this;
    }

    public Builder omitComments(boolean value) {
      omitComments = value;
      return this;
    }

    public Builder preserveEmptyAttributes(boolean value) {
      preserveEmptyAttributes = value;
      return this;
    }

    public Builder preserveSpace(boolean value) {
      preserveSpace = value;
      return this;
    }

    public Builder indent(int value) {
      indent = Math.max(0, value);
      return this;
    }

    public Builder lineWidth(int value) {
      lineWidth = Math.max(0, value);
      return this;
    }

    public Builder lineSeparator(String value) {
      lineSeparator = value == null ? "\n" : value;
      return this;
    }

    public HtmlOutputFormat build() {
      return new HtmlOutputFormat(this);
    }
  }
}
