package dev.nthings.adf4j.internal.render;

import dev.nthings.adf4j.ast.AdfDocument;

/// Renderer backend for {@link dev.nthings.adf4j.internal.engine.AdfPipeline}. Returns only the
/// body. Diagnostics, unresolved lookups, and effects go to the environment's
/// {@link RenderEvents}; the pipeline reads them. Stateless: per-call state arrives in
/// {@link RenderEnvironment}.
@FunctionalInterface
public interface AdfDocumentRenderer {
  String render(AdfDocument document, RenderEnvironment environment);
}
