/// Atlassian Document Format processing for Java; exports only the API packages.
module dev.nthings.adf4j {
  requires org.jspecify;
  requires com.networknt.schema;
  requires tools.jackson.core;
  requires tools.jackson.databind;
  requires org.commonmark;
  requires org.commonmark.ext.gfm.alerts;
  requires org.commonmark.ext.gfm.strikethrough;
  requires org.commonmark.ext.gfm.tables;
  requires org.commonmark.ext.image.attributes;
  requires org.commonmark.ext.task.list.items;
  requires org.jsoup;

  exports dev.nthings.adf4j;
  exports dev.nthings.adf4j.ast;
  exports dev.nthings.adf4j.options;
  exports dev.nthings.adf4j.result;
  exports dev.nthings.adf4j.metadata;
  exports dev.nthings.adf4j.markdown;
  exports dev.nthings.adf4j.validation;
}
