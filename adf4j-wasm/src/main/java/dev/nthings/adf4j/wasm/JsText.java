package dev.nthings.adf4j.wasm;

import java.util.Arrays;
import org.graalvm.webimage.api.JS;
import org.graalvm.webimage.api.JSNumber;
import org.graalvm.webimage.api.JSString;

/// Copies text between JavaScript and Java. `JSString.asString` and `JSString.of` look up an
/// export for each character and read through a JavaScript `Proxy`. Packing three UTF-16 code
/// units (48 bits, exact in IEEE-754 float64) into each `double` cuts JS<->WASM boundary calls by
/// 3x compared to per-char transfers.
///
/// The scripts use `runtime`, which GraalVM defines around them and does not document. The tests of
/// the npm package fail if a new version changes it.
final class JsText {

  private JsText() {}

  static String toJava(JSString text) {
    var length = text.length();
    if (length == 0) {
      return "";
    }
    var packed = new double[(length + 2) / 3];
    packFromJs(text, packed);
    var chars = new char[packed.length * 3];
    for (var i = 0; i < packed.length; i++) {
      var bits = (long) packed[i];
      var j = i * 3;
      chars[j] = (char) (bits >>> 32);
      chars[j + 1] = (char) (bits >>> 16);
      chars[j + 2] = (char) bits;
    }
    return new String(chars, 0, length);
  }

  static JSString toJavaScript(String text) {
    var length = text.length();
    var packed = new double[(length + 2) / 3];
    // Zeros fill the last triple.
    var chars = Arrays.copyOf(text.toCharArray(), packed.length * 3);
    for (var i = 0; i < packed.length; i++) {
      var j = i * 3;
      packed[i] = (double) (((long) chars[j] << 32) | ((long) chars[j + 1] << 16) | chars[j + 2]);
    }
    return unpackToJs(packed, JSNumber.of(length));
  }

  @JS(
      args = {"text", "packed"},
      value =
          """
      const write = runtime.data.wasm.instance.exports['array.double.write'];
      const arr = packed[runtime.symbol.javaNative];
      // charCodeAt gives NaN past the end, and zeros fill the last triple.
      for (let i = 0, j = 0; j < text.length; i++, j += 3) {
        write(
          arr,
          i,
          text.charCodeAt(j) * 4294967296
            + (text.charCodeAt(j + 1) || 0) * 65536
            + (text.charCodeAt(j + 2) || 0)
        );
      }
      """)
  private static native void packFromJs(JSString text, double[] packed);

  @JS(
      args = {"packed", "length"},
      value =
          """
      const read = runtime.data.wasm.instance.exports['array.double.read'];
      const arr = packed[runtime.symbol.javaNative];
      // String.fromCharCode takes its characters as arguments, and their number is limited.
      // 8190 is divisible by 3, so every chunk starts on a triple boundary.
      const units = new Uint16Array(Math.min(length, 8190));
      let result = '';
      for (let start = 0; start < length; start += units.length) {
        const count = Math.min(units.length, length - start);
        const firstWord = start / 3;
        // The array ignores writes past its end, and `subarray` leaves out the padding.
        for (let i = 0, j = 0; j < count; i++, j += 3) {
          const v = read(arr, firstWord + i);
          const lo = v >>> 0;
          units[j] = (v / 4294967296) | 0;
          units[j + 1] = lo >>> 16;
          units[j + 2] = lo & 0xffff;
        }
        result += String.fromCharCode.apply(null, units.subarray(0, count));
      }
      return result;
      """)
  private static native JSString unpackToJs(double[] packed, JSNumber length);
}
