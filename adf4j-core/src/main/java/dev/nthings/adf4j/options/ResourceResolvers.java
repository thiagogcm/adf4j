package dev.nthings.adf4j.options;

import org.jspecify.annotations.Nullable;

/// Renderer-neutral Java callbacks for external resources, page trees, and AST excerpts.
///
/// Output renderers such as Markdown and HTML share these callbacks. A null or blank URL
/// declines. Empty page-tree or excerpt content suppresses output.
public record ResourceResolvers(
    @Nullable FileResolver fileResolver,
    @Nullable PageLinkResolver pageLinkResolver,
    @Nullable PageTreeResolver pageTreeResolver,
    @Nullable ExcerptContentResolver excerptContentResolver) {

  public static ResourceResolvers defaults() {
    return new ResourceResolvers(null, null, null, null);
  }

  public ResourceResolvers withFileResolver(@Nullable FileResolver value) {
    return new ResourceResolvers(value, pageLinkResolver, pageTreeResolver, excerptContentResolver);
  }

  public ResourceResolvers withPageLinkResolver(@Nullable PageLinkResolver value) {
    return new ResourceResolvers(fileResolver, value, pageTreeResolver, excerptContentResolver);
  }

  public ResourceResolvers withPageTreeResolver(@Nullable PageTreeResolver value) {
    return new ResourceResolvers(fileResolver, pageLinkResolver, value, excerptContentResolver);
  }

  public ResourceResolvers withExcerptContentResolver(@Nullable ExcerptContentResolver value) {
    return new ResourceResolvers(fileResolver, pageLinkResolver, pageTreeResolver, value);
  }
}
