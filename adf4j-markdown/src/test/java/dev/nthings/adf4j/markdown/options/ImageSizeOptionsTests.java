package dev.nthings.adf4j.markdown.options;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.adf4j.markdown.AdfToMarkdown;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/// `imageSizeAttributes` writes the size of an image.
class ImageSizeOptionsTests {

  @Test
  void the_size_uses_ascii_digits_whatever_the_default_locale() {
    var document =
        """
        {"type":"doc","version":1,"content":[{"type":"mediaSingle","content":[
          {"type":"media","attrs":{"type":"external","url":"https://x.example/a.png",
            "width":640,"height":480}}]}]}""";
    var converter = AdfToMarkdown.builder().markdown(m -> m.imageSizeAttributes(true)).build();
    var before = Locale.getDefault();
    Locale.setDefault(Locale.forLanguageTag("ar-EG"));
    try {
      assertThat(converter.convert(document).body()).endsWith("{width=640 height=480}");
    } finally {
      Locale.setDefault(before);
    }
  }
}
