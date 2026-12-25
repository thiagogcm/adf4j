package dev.nthings.adf4j.internal.engine;

import dev.nthings.adf4j.internal.AttachmentInventory;
import dev.nthings.adf4j.internal.analyze.AdfDocumentAnalyzer;
import dev.nthings.adf4j.internal.render.AdfDocumentRenderer;
import dev.nthings.adf4j.internal.render.RenderEnvironment;
import dev.nthings.adf4j.internal.render.RenderEvents;
import dev.nthings.adf4j.internal.resource.ResourceResolver;
import dev.nthings.adf4j.internal.resource.ResourceResolvers;
import dev.nthings.adf4j.metadata.ContentMetadata;
import dev.nthings.adf4j.options.DocumentContext;
import dev.nthings.adf4j.options.UnknownNodePolicy;
import dev.nthings.adf4j.result.Diagnostic;
import dev.nthings.adf4j.result.ParseResult;
import dev.nthings.adf4j.result.UnresolvedResource;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/// Analyzes and renders a parsed document, for every renderer backend.
public final class AdfPipeline {

  /// Builds a backend's public result; failures get an empty body and nothing unresolved.
  @FunctionalInterface
  public interface ResultFactory<R> {
    R create(
        String body,
        ContentMetadata metadata,
        List<Diagnostic> diagnostics,
        List<UnresolvedResource> unresolved);
  }

  private AdfPipeline() {}

  public static <R> R render(
      ParseResult parsed,
      DocumentContext context,
      UnknownNodePolicy unknownNodePolicy,
      ResourceResolvers resolvers,
      AdfDocumentRenderer renderer,
      ResultFactory<R> factory) {
    var document = parsed.document();
    // Failed parsing yields a failed result without invoking the renderer, even with a title set.
    if (document == null) {
      return factory.create("", ContentMetadata.empty(), parsed.diagnostics(), List.of());
    }
    var attachments = AttachmentInventory.from(context.attachments());
    var events = new RenderEvents(unknownNodePolicy);
    var resources = new ResourceResolver(resolvers, events.callbacks(), document, context);
    var facts =
        AdfDocumentAnalyzer.analyze(
            document, unknownNodePolicy, attachments, resources::cardTitle, Set.of());
    var environment =
        new RenderEnvironment(
            facts.outline(),
            context,
            unknownNodePolicy,
            attachments,
            resources,
            events,
            facts.outline().anchors());
    var body = renderer.render(document, environment);
    // Only visited content contributes render diagnostics.
    var rendered = events.diagnostics();
    var errors = rendered.stream().filter(d -> d.severity() == Diagnostic.Severity.ERROR).toList();
    if (!errors.isEmpty()) {
      // The body is discarded, so what else it lost is of no interest.
      return factory.create("", facts.metadata(), concat(parsed.diagnostics(), errors), List.of());
    }
    return factory.create(
        body, facts.metadata(), concat(parsed.diagnostics(), rendered), events.unresolved());
  }

  private static List<Diagnostic> concat(List<Diagnostic> earlier, List<Diagnostic> later) {
    return Stream.concat(earlier.stream(), later.stream()).toList();
  }
}
