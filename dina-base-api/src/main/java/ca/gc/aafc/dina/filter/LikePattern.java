package ca.gc.aafc.dina.filter;

import java.util.regex.Pattern;

/**
 * Pattern of a LIKE, ILIKE, NOT_LIKE or NOT_ILIKE filter where '%' matches zero or more characters
 * and '_' matches exactly one character.
 *
 * A pattern in double quotes can contain any character, and a backslash escapes the next character:
 * "%a\_b%" matches the text a_b and "%\"%" a double quote. In an unquoted pattern a backslash has no
 * special meaning.
 *
 * Package-protected, implementation details.
 *
 * @param text the pattern, without the surrounding quotes
 * @param escaped true if {@link #ESCAPE_CHARACTER} escapes the next character
 */
record LikePattern(String text, boolean escaped) {

  static final char ESCAPE_CHARACTER = '\\';

  private static final char QUOTE = '"';

  /**
   * Creates a pattern from the value of a filter.
   *
   * @param value the value, in double quotes or not
   * @return the pattern
   * @throws IllegalArgumentException if a quoted pattern ends with an escape character that escapes nothing
   */
  static LikePattern of(String value) {
    if (value.length() < 2 || value.charAt(0) != QUOTE || value.charAt(value.length() - 1) != QUOTE) {
      return new LikePattern(value, false);
    }

    String text = value.substring(1, value.length() - 1);
    int position = 0;
    while (position < text.length()) {
      position += text.charAt(position) == ESCAPE_CHARACTER ? 2 : 1;
    }
    if (position > text.length()) {
      throw new IllegalArgumentException("Pattern ends with an escape character: " + value);
    }
    return new LikePattern(text, true);
  }

  /**
   * Returns the regular expression that is equivalent to this pattern.
   */
  String toRegex() {
    // '%' and '_' are the wildcards of a LIKE pattern. Every other character must match itself, including the
    // ones that are special in a regex, like '.', '(' or '+'. Pattern.quote takes care of that by putting a text
    // between \Q and \E, where a regex reads everything literally.
    //
    // A wildcard has to stay outside of \Q and \E, otherwise it would be read literally too. That's why the
    // pattern is translated one character at a time:
    //   %                    becomes .*
    //   _                    becomes .
    //   any other character  is put between \Q and \E
    // For example, foo%bar becomes \Qf\E\Qo\E\Qo\E.*\Qb\E\Qa\E\Qr\E
    //
    // Putting the whole pattern between \Q and \E, then replacing % with \E.*\Q and _ with \E.\Q, looks simpler.
    // It's equivalent as long as nothing is escaped, but a replacement can't tell an escaped wildcard from a real
    // one. The pattern "a\_b" must only match the text a_b, and with a replacement it would match a\xb instead.
    // Here "literal" is true for the character after an escape character, so "a\_b" becomes \Qa\E\Q_\E\Qb\E
    StringBuilder regex = new StringBuilder();
    boolean literal = false;
    // code points instead of chars, a character like an emoji is made of 2 chars. Putting each of them between
    // \Q and \E would split the character, and the pattern would never match it.
    for (int character : text.codePoints().toArray()) {
      if (escaped && !literal && character == ESCAPE_CHARACTER) {
        literal = true;
      } else {
        if (!literal && character == '%') {
          regex.append(".*");
        } else if (!literal && character == '_') {
          regex.append('.');
        } else {
          regex.append(Pattern.quote(Character.toString(character)));
        }
        literal = false;
      }
    }
    return regex.toString();
  }
}
