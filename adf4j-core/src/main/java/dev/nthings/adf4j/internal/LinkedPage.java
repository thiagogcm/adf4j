package dev.nthings.adf4j.internal;

/// The Confluence page or folder that a link names, by its id or only by its title.
public sealed interface LinkedPage {

  record ById(String id) implements LinkedPage {}

  /// `url` is the whole link, which also tells the site.
  record ByTitle(String spaceKey, String title, String url) implements LinkedPage {}
}
