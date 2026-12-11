package dev.nthings.adf4j.cli;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/// Runs {@link Main#run} with swapped system streams and captures the exit code, stdout, and
/// stderr. Streams resolve at call time, so the swap captures every write.
final class CliTestSupport {

  /// The captured outcome of one CLI invocation.
  record Result(int exitCode, String out, String err) {}

  static final String SIMPLE_DOC =
      """
      {"version":1,"type":"doc","content":[
        {"type":"heading","attrs":{"level":1},"content":[{"type":"text","text":"Hello"}]},
        {"type":"paragraph","content":[{"type":"text","text":"World"}]}
      ]}""";

  // Unknown mark: dropped with a WARNING, so hasWarnings() is true.
  static final String LOSSY_DOC =
      """
      {"version":1,"type":"doc","content":[
        {"type":"paragraph","content":[{"type":"text","text":"hi","marks":[{"type":"bogusMark"}]}]}
      ]}""";

  // Aborts under --unknown-nodes fail.
  static final String UNKNOWN_NODE_DOC =
      """
      {"version":1,"type":"doc","content":[{"type":"bogusBlock"}]}""";

  static final String MEDIA_DOC =
      """
      {"version":1,"type":"doc","content":[
        {"type":"mediaSingle","content":[
          {"type":"media","attrs":{"type":"file","id":"FILE_ID","collection":"col"}}]}
      ]}""";

  static synchronized Result run(String stdin, String... args) {
    return run(stdin, new ByteArrayOutputStream(), args);
  }

  static synchronized Result run(String stdin, OutputStream out, String... args) {
    var originalIn = System.in;
    var originalOut = System.out;
    var originalErr = System.err;
    var err = new ByteArrayOutputStream();
    int exit;
    try {
      System.setIn(new ByteArrayInputStream(stdin.getBytes(StandardCharsets.UTF_8)));
      System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
      System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
      exit = Main.run(args);
    } finally {
      System.setIn(originalIn);
      System.setOut(originalOut);
      System.setErr(originalErr);
    }
    return new Result(
        exit,
        out instanceof ByteArrayOutputStream captured
            ? captured.toString(StandardCharsets.UTF_8)
            : "",
        err.toString(StandardCharsets.UTF_8));
  }

  static Result convert(String stdin, String... args) {
    var full = new String[args.length + 1];
    full[0] = "convert";
    System.arraycopy(args, 0, full, 1, args.length);
    return run(stdin, full);
  }

  /// Empty stdin, for help and version, which read no input.
  static Result runNoInput(String... args) {
    return run("", args);
  }

  static Path write(Path dir, String name, String content) {
    try {
      var path = dir.resolve(name);
      Files.writeString(path, content);
      return path;
    } catch (Exception exception) {
      throw new RuntimeException(exception);
    }
  }

  private CliTestSupport() {}
}
