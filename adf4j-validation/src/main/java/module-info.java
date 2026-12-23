/// Atlassian Document Format validation against the bundled ADF schema.
module dev.nthings.adf4j.validation {
  requires transitive dev.nthings.adf4j.core;
  requires org.jspecify;
  requires com.networknt.schema;
  requires tools.jackson.databind;

  exports dev.nthings.adf4j.validation;
}
