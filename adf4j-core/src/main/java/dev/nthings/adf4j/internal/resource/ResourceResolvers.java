package dev.nthings.adf4j.internal.resource;

import dev.nthings.adf4j.options.ExcerptResolver;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.options.PageIdResolver;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeResolver;
import org.jspecify.annotations.Nullable;

/// The caller's renderer-neutral callbacks. An absent one declines every request.
public record ResourceResolvers(
    @Nullable FileResolver fileResolver,
    @Nullable PageLinkResolver pageLinkResolver,
    @Nullable PageIdResolver pageIdResolver,
    @Nullable PageTreeResolver pageTreeResolver,
    @Nullable ExcerptResolver excerptResolver) {

  public static ResourceResolvers none() {
    return new ResourceResolvers(null, null, null, null, null);
  }

  public ResourceResolvers withFileResolver(@Nullable FileResolver value) {
    return new ResourceResolvers(
        value, pageLinkResolver, pageIdResolver, pageTreeResolver, excerptResolver);
  }

  public ResourceResolvers withPageLinkResolver(@Nullable PageLinkResolver value) {
    return new ResourceResolvers(
        fileResolver, value, pageIdResolver, pageTreeResolver, excerptResolver);
  }

  public ResourceResolvers withPageIdResolver(@Nullable PageIdResolver value) {
    return new ResourceResolvers(
        fileResolver, pageLinkResolver, value, pageTreeResolver, excerptResolver);
  }

  public ResourceResolvers withPageTreeResolver(@Nullable PageTreeResolver value) {
    return new ResourceResolvers(
        fileResolver, pageLinkResolver, pageIdResolver, value, excerptResolver);
  }

  public ResourceResolvers withExcerptResolver(@Nullable ExcerptResolver value) {
    return new ResourceResolvers(
        fileResolver, pageLinkResolver, pageIdResolver, pageTreeResolver, value);
  }
}
