package dev.nthings.adf4j.wasm;

import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSString;

/// Copies text between JavaScript and Java. `JSString.asString` and `JSString.of` do the same, but
/// they look up an export of the module for each character, and the second reads each one through a
/// JavaScript `Proxy`. That took almost half of the time of a conversion.
///
/// The scripts use `runtime` and `conversion`, which GraalVM defines around them and does not
/// document. The tests of the npm package fail if a new version changes them.
final class JsText {

  private JsText() {}

  @JS(
      args = "text",
      value =
          """
      const exports = runtime.data.wasm.instance.exports;
      const write = exports['array.char.write'];
      const { length } = text;
      const chars = exports['array.char.create'](length);
      for (let i = 0; i < length; i++) {
        write(chars, i, text.charCodeAt(i));
      }
      return conversion.toProxy(exports['string.fromchars'](chars));
      """)
  static native String toJava(JSString text);

  @JS(
      args = "text",
      value =
          """
      const exports = runtime.data.wasm.instance.exports;
      const read = exports['array.char.read'];
      const chars = exports['string.tochars'](text[runtime.symbol.javaNative]);
      const length = exports['array.length'](chars);
      // String.fromCharCode takes its characters as arguments, and their number is limited.
      const units = new Uint16Array(Math.min(length, 8192));
      let result = '';
      for (let start = 0; start < length; start += units.length) {
        const count = Math.min(units.length, length - start);
        for (let i = 0; i < count; i++) {
          units[i] = read(chars, start + i);
        }
        result += String.fromCharCode.apply(null, units.subarray(0, count));
      }
      return result;
      """)
  static native JSString toJavaScript(String text);
}
