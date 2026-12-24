package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.AdfJson;
import dev.nthings.adf4j.ast.AdfDocument;
import dev.nthings.adf4j.internal.Results;
import dev.nthings.adf4j.internal.engine.AdfPipeline;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.markdown.internal.ConversionOptionsRecord;
import dev.nthings.adf4j.markdown.internal.MarkdownAdfRenderer;
import dev.nthings.adf4j.markdown.internal.MarkdownOptionsRecord;
import dev.nthings.adf4j.markdown.internal.MarkdownOutput;
import dev.nthings.adf4j.metadata.ExcerptDefinition;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.ExcerptResolver;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeResolver;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.AnalysisResult;
import dev.nthings.adf4j.result.ParseResult;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;

/// Converts ADF to Markdown and analyzes its metadata. Immutable, so one converter serves many
/// documents and threads:
///
/// ```java
/// var converter =
///     AdfToMarkdown.builder()
///         .unknownNodes(UnknownNodePolicy.SKIP)
///         .markdown(m -> m.tableFallback(TableFallback.HTML).htmlVisualMarks(true))
///         .resolvers(r -> r.pageLinks(link -> "pages/" + link.pageId() + ".md"))
///         .build();
/// var result = converter.convert(json, DocumentContext.of(title, attachments));
/// ```
///
/// Bad input never throws. A failed result holds the error diagnostics, and its
/// {@link MarkdownResult#requireSuccess} throws them. The caller keeps callbacks thread-safe.
public final class AdfToMarkdown {
  private static final AdfPipeline PIPELINE = AdfPipeline.createDefault();
  private static final MarkdownAdfRenderer RENDERER = MarkdownAdfRenderer.createDefault();

  private final UnknownNodePolicy unknownNodes;
  private final MarkdownOptionsRecord markdown;
  private final ResourceResolvers resolvers;
  private final List<ExtensionRenderer> extensions;
  private final AdfDocumentRenderer renderer;

  private AdfToMarkdown(Builder builder) {
    this.unknownNodes = builder.unknownNodes;
    this.markdown = builder.markdown;
    this.resolvers = builder.resolvers;
    this.extensions = builder.extensions;
    this.renderer = RENDERER.forOptions(markdown, extensions);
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
    return PIPELINE.render(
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

  /// Analyzes a document that needs no {@link DocumentContext}.
  public AnalysisResult analyze(@Nullable String json) {
    return analyze(json, DocumentContext.empty());
  }

  /// Extracts metadata without rendering, so it calls no resolver and reports no loss. Null,
  /// blank, or invalid input yields empty metadata and an error diagnostic.
  public AnalysisResult analyze(@Nullable String json, DocumentContext context) {
    return analyze(AdfJson.parse(json), context);
  }

  /// Analyzes a parsed document that needs no {@link DocumentContext}.
  public AnalysisResult analyze(ParseResult parsed) {
    return analyze(parsed, DocumentContext.empty());
  }

  /// Keeps the parse diagnostics in the result.
  public AnalysisResult analyze(ParseResult parsed, DocumentContext context) {
    return PIPELINE.analyze(
        Objects.requireNonNull(parsed), Objects.requireNonNull(context), unknownNodes);
  }

  /// Analyzes a document that needs no {@link DocumentContext}.
  public AnalysisResult analyze(AdfDocument document) {
    return analyze(document, DocumentContext.empty());
  }

  public AnalysisResult analyze(AdfDocument document, DocumentContext context) {
    return analyze(new Results.Parsed(Objects.requireNonNull(document), List.of()), context);
  }

  /// Collects the settings of a converter. Each call changes only what it names, so sections can
  /// be configured in several calls.
  public static final class Builder {
    private UnknownNodePolicy unknownNodes;
    private MarkdownOptionsRecord markdown;
    private ResourceResolvers resolvers;
    private List<ExtensionRenderer> extensions;

    Builder(
        UnknownNodePolicy unknownNodes,
        MarkdownOptionsRecord markdown,
        ResourceResolvers resolvers,
        List<ExtensionRenderer> extensions) {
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
    public Builder markdown(Consumer<MarkdownOptions.Builder> section) {
      var options = new MarkdownOptions.Builder(markdown);
      section.accept(options);
      this.markdown = options.options();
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

  /// The callbacks section of a {@link Builder}. Null removes a resolver.
  public static final class Resolvers {
    private ResourceResolvers resources;
    private List<ExtensionRenderer> extensions;

    private Resolvers(ResourceResolvers resources, List<ExtensionRenderer> extensions) {
      this.resources = resources;
      this.extensions = extensions;
    }

    /// Where the files behind media and attachment macros are.
    public Resolvers files(@Nullable FileResolver resolver) {
      resources = resources.withFileResolver(resolver);
      return this;
    }

    /// Where links to other pages go.
    public Resolvers pageLinks(@Nullable PageLinkResolver resolver) {
      resources = resources.withPageLinkResolver(resolver);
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
      return this;
    }

    /// Replaces the extension renderers. They are asked in order until one answers.
    public Resolvers extensions(ExtensionRenderer... renderers) {
      return extensions(List.of(renderers));
    }

    /// Replaces the extension renderers. They are asked in order until one answers.
    public Resolvers extensions(List<ExtensionRenderer> renderers) {
      extensions = List.copyOf(renderers);
      return this;
    }
  }
}
