package dev.nthings.adf4j.markdown;

import dev.nthings.adf4j.options.ExcerptResolver;
import dev.nthings.adf4j.options.FileResolver;
import dev.nthings.adf4j.options.PageLinkResolver;
import dev.nthings.adf4j.options.PageTreeResolver;
import dev.nthings.adf4j.options.ResourceResolvers;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Java callbacks for Markdown conversion: renderer-neutral {@link ResourceResolvers} plus
/// Markdown-valued extension renderers.
public record ResolverHooks(
    ResourceResolvers resources, List<ExtensionRenderer> extensionRenderers) {

  public ResolverHooks {
    Objects.requireNonNull(resources, "resources");
    extensionRenderers = List.copyOf(extensionRenderers);
  }

  public static ResolverHooks defaults() {
    return new ResolverHooks(ResourceResolvers.defaults(), List.of());
  }

  public @Nullable FileResolver fileResolver() {
    return resources.fileResolver();
  }

  public @Nullable PageLinkResolver pageLinkResolver() {
    return resources.pageLinkResolver();
  }

  public @Nullable PageTreeResolver pageTreeResolver() {
    return resources.pageTreeResolver();
  }

  public @Nullable ExcerptResolver excerptResolver() {
    return resources.excerptResolver();
  }

  public ResolverHooks withResources(ResourceResolvers value) {
    return new ResolverHooks(value, extensionRenderers);
  }

  public ResolverHooks withExtensionRenderers(List<ExtensionRenderer> value) {
    return new ResolverHooks(resources, value);
  }
}
