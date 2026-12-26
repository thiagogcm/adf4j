/// Atlassian Document Format AST, parsing, writing and analysis. The qualified exports are not
/// API. They serve only the sibling adf4j modules.
@SuppressWarnings("module") // The sibling modules compile after this one.
module dev.nthings.adf4j.core {
  requires org.jspecify;

  exports dev.nthings.adf4j;
  exports dev.nthings.adf4j.ast;
  exports dev.nthings.adf4j.metadata;
  exports dev.nthings.adf4j.options;
  exports dev.nthings.adf4j.result;
  exports dev.nthings.adf4j.internal to
      dev.nthings.adf4j.markdown,
      dev.nthings.adf4j.validation;
  exports dev.nthings.adf4j.internal.analyze to
      dev.nthings.adf4j.markdown;
  exports dev.nthings.adf4j.internal.engine to
      dev.nthings.adf4j.markdown;
  exports dev.nthings.adf4j.internal.json to
      dev.nthings.adf4j.markdown,
      dev.nthings.adf4j.validation;
  exports dev.nthings.adf4j.internal.parser to
      dev.nthings.adf4j.validation;
  exports dev.nthings.adf4j.internal.render to
      dev.nthings.adf4j.markdown;
  exports dev.nthings.adf4j.internal.resource to
      dev.nthings.adf4j.markdown;
  exports dev.nthings.adf4j.internal.writer to
      dev.nthings.adf4j.validation;
}
