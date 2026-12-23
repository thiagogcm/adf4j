package dev.nthings.adf4j.ast;

/// A `dataConsumer` mark linking a node to the data source it derives from. It is non-visual.
/// Output drops the mark and keeps the content.
public record DataConsumer(Attributes attrs) implements MediaMark {

  @Override
  public String type() {
    return "dataConsumer";
  }
}
