package fasttext.guava;

import java.util.Collection;

/** 极简版 {@code com.google.common.primitives.Longs}。 */
public final class Longs {

  private Longs() {
  }

  public static long[] toArray(Collection<Long> collection) {
    if (collection == null || collection.isEmpty()) {
      return new long[0];
    }
    long[] out = new long[collection.size()];
    int i = 0;
    for (Long v : collection) {
      out[i++] = v;
    }
    return out;
  }
}
