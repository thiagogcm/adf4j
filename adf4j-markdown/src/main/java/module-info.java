/// Atlassian Document Format to GitHub-Flavored Markdown conversion.
module dev.nthings.adf4j.markdown {
  requires transitive dev.nthings.adf4j.core;
  requires org.jspecify;
  requires tools.jackson.core;
  requires tools.jackson.databind;
  requires org.commonmark;
  requires org.commonmark.ext.gfm.alerts;
  requires org.commonmark.ext.gfm.strikethrough;
  requires org.commonmark.ext.gfm.tables;
  requires org.commonmark.ext.image.attributes;
  requires org.commonmark.ext.task.list.items;
  requires org.jsoup;

  exports dev.nthings.adf4j.markdown;
}
