package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.engine.AdfPipeline;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.internal.ConversionOptionsRecord;
import dev.nthings.adf4j.markdown.internal.ExtensionRenderers;
import dev.nthings.adf4j.markdown.internal.MarkdownAdfRenderer;
import dev.nthings.adf4j.markdown.internal.MarkdownOptions;
import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.ExcerptResolver;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.options.PageIdResolver;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeResolver;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Converts ADF to Markdown. Immutable, so one converter serves many documents and threads:
///
/// ```java
/// var converter =
///     AdfToMarkdown.builder()
///         .unknownNodes(UnknownNodePolicy.SKIP)
///         .markdown(m -> m.tableFallback(TableFallback.HTML).htmlVisualMarks(true))
///         .resolvers(r -> r.pageLinks(link -> PageLink.of("pages/" + link.pageId() + ".md")))
///         .build();
/// var result = converter.convert(json, DocumentContext.of(title, attachments));
/// ```
///
/// Bad input never throws. A failed result holds the error diagnostics, and its
/// {@link MarkdownResult#requireSuccess} throws them. The caller keeps callbacks thread-safe.
public final class AdfToMarkdown {
  private final UnknownNodePolicy unknownNodes;
  private final MarkdownOptions markdown;
  private final ResourceResolvers resolvers;
  private final ExtensionRenderers extensions;
  private final AdfDocumentRenderer renderer;

  private AdfToMarkdown(Builder builder) {
    this.unknownNodes = builder.unknownNodes;
    this.markdown = builder.markdown;
    this.resolvers = builder.resolvers;
    this.extensions = builder.extensions;
    this.renderer = MarkdownAdfRenderer.forOptions(markdown, extensions);
  }

  /// A converter with the default options and no resolvers.
  public static AdfToMarkdown create() {
    return builder().build();
  }

  /// A builder that starts from the default options and no resolvers.
  public static Builder builder() {
    return ConversionOptionsRecord.DEFAULTS.toBuilder();
  }

  /// A builder that starts from the options and resolvers of this converter.
  public Builder toBuilder() {
    return new Builder(unknownNodes, markdown, resolvers, extensions);
  }

  /// Converts a document that needs no {@link DocumentContext}.
  public MarkdownResult convert(@Nullable String json) {
    return convert(json, DocumentContext.empty());
  }

  /// Null, blank, or invalid input yields an empty body and an error diagnostic.
  public MarkdownResult convert(@Nullable String json, DocumentContext context) {
    return convert(AdfJson.parse(json), context);
  }

  /// Converts a parsed document that needs no {@link DocumentContext}.
  public MarkdownResult convert(ParseResult parsed) {
    return convert(parsed, DocumentContext.empty());
  }

  /// Keeps the parse diagnostics in the result.
  public MarkdownResult convert(ParseResult parsed, DocumentContext context) {
    return AdfPipeline.render(
        Objects.requireNonNull(parsed),
        Objects.requireNonNull(context),
        unknownNodes,
        resolvers,
        renderer,
        MarkdownOutput::new);
  }

  /// Converts a document that needs no {@link DocumentContext}.
  public MarkdownResult convert(AdfDocument document) {
    return convert(document, DocumentContext.empty());
  }

  public MarkdownResult convert(AdfDocument document, DocumentContext context) {
    return convert(new Results.Parsed(Objects.requireNonNull(document), List.of()), context);
  }

  /// Converts an excerpt that needs no {@link DocumentContext}.
  public MarkdownResult convert(ExcerptDefinition excerpt) {
    return convert(excerpt, DocumentContext.empty());
  }

  /// Converts the content of an excerpt. `context` describes the page that defines it, and its
  /// title is left out.
  public MarkdownResult convert(ExcerptDefinition excerpt, DocumentContext context) {
    return convert(new AdfDocument(1, excerpt.content()), context.withTitle(null));
  }

  /// Collects the settings of a converter. Each call changes only what it names, so sections can
  /// be configured in several calls.
  public static final class Builder {
    private UnknownNodePolicy unknownNodes;
    private MarkdownOptions markdown;
    private ResourceResolvers resolvers;
    private ExtensionRenderers extensions;

    Builder(
        UnknownNodePolicy unknownNodes,
        MarkdownOptions markdown,
        ResourceResolvers resolvers,
        ExtensionRenderers extensions) {
      this.unknownNodes = unknownNodes;
      this.markdown = markdown;
      this.resolvers = resolvers;
      this.extensions = extensions;
    }

    /// How unknown nodes render. {@link UnknownNodePolicy#PLACEHOLDER} by default.
    public Builder unknownNodes(UnknownNodePolicy policy) {
      this.unknownNodes = Objects.requireNonNull(policy, "policy");
      return this;
    }

    /// Changes how Markdown is written.
    public Builder markdown(Consumer<Markdown> section) {
      var options = new Markdown(markdown);
      section.accept(options);
      this.markdown = options.toOptions();
      return this;
    }

    /// Changes the callbacks that supply what ADF only points to.
    public Builder resolvers(Consumer<Resolvers> section) {
      var callbacks = new Resolvers(resolvers, extensions);
      section.accept(callbacks);
      this.resolvers = callbacks.resources;
      this.extensions = callbacks.extensions;
      return this;
    }

    public AdfToMarkdown build() {
      return new AdfToMarkdown(this);
    }
  }

  /// The Markdown section of a {@link Builder}: how Markdown is written.
  public static final class Markdown {
    private boolean imageSizeAttributes;
    private TableFallback tableFallback;
    private boolean htmlVisualMarks;
    private boolean collapseHardBreaks;
    private boolean escapeParentheses;

    private Markdown(MarkdownOptions options) {
      this.imageSizeAttributes = options.imageSizeAttributes();
      this.tableFallback = options.tableFallback();
      this.htmlVisualMarks = options.htmlVisualMarks();
      this.collapseHardBreaks = options.collapseHardBreaks();
      this.escapeParentheses = options.escapeParentheses();
    }

    private MarkdownOptions toOptions() {
      return new MarkdownOptions(
          imageSizeAttributes,
          tableFallback,
          htmlVisualMarks,
          collapseHardBreaks,
          escapeParentheses);
    }

    /// Whether images carry their size as `{width=W height=H}`. Off by default.
    public Markdown imageSizeAttributes(boolean value) {
      this.imageSizeAttributes = value;
      return this;
    }

    /// How a table without a header row renders. {@link TableFallback#GFM_EMPTY_HEADER} by default.
    public Markdown tableFallback(TableFallback value) {
      this.tableFallback = Objects.requireNonNull(value, "value");
      return this;
    }

    /// Whether marks that Markdown lacks, such as colors and underline, render as inline HTML. Off
    /// by default.
    public Markdown htmlVisualMarks(boolean value) {
      this.htmlVisualMarks = value;
      return this;
    }

    /// Whether hard breaks render as plain newlines instead of GFM hard breaks. Off by default.
    public Markdown collapseHardBreaks(boolean value) {
      this.collapseHardBreaks = value;
      return this;
    }

    /// Whether parentheses in text are escaped. Off by default.
    public Markdown escapeParentheses(boolean value) {
      this.escapeParentheses = value;
      return this;
    }
  }

  /// The callbacks section of a {@link Builder}. Null removes a resolver.
  public static final class Resolvers {
    private ResourceResolvers resources;
    private ExtensionRenderers extensions;

    private Resolvers(ResourceResolvers resources, ExtensionRenderers extensions) {
      this.resources = resources;
      this.extensions = extensions;
    }

    /// Where the files behind media and attachment macros are.
    public Resolvers files(@Nullable FileResolver resolver) {
      resources = resources.withFileResolver(resolver);
      return this;
    }

    /// Where links to other pages go, and what those pages are called.
    public Resolvers pageLinks(@Nullable PageLinkResolver resolver) {
      resources = resources.withPageLinkResolver(resolver);
      return this;
    }

    /// Which pages the links that name only a title mean. {@link #pageLinks} then receives them.
    public Resolvers pageIds(@Nullable PageIdResolver resolver) {
      resources = resources.withPageIdResolver(resolver);
      return this;
    }

    /// Which pages the `pagetree` and `children` macros list.
    public Resolvers pageTrees(@Nullable PageTreeResolver resolver) {
      resources = resources.withPageTreeResolver(resolver);
      return this;
    }

    /// Which excerpt an `excerpt-include` macro embeds.
    public Resolvers excerpts(@Nullable ExcerptResolver resolver) {
      resources = resources.withExcerptResolver(resolver);
      extensions = extensions.withoutConfiguredExcerpts();
      return this;
    }

    /// Replaces the extension renderers. They are asked in order until one answers.
    public Resolvers extensions(ExtensionRenderer... renderers) {
      return extensions(List.of(renderers));
    }

    /// Replaces the extension renderers. They are asked in order until one answers.
    public Resolvers extensions(List<ExtensionRenderer> renderers) {
      extensions = extensions.withRenderers(renderers);
      return this;
    }
  }
}
