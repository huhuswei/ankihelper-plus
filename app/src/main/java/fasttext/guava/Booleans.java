package fasttext.guava;

import java.util.Collection;

/** 极简版 {@code com.google.common.primitives.Booleans}。 */
public final class Booleans {

  private Booleans() {
  }

  public static boolean[] toArray(Collection<Boolean> collection) {
    if (collection == null || collection.isEmpty()) {
      return new boolean[0];
    }
    boolean[] out = new boolean[collection.size()];
    int i = 0;
    for (Boolean v : collection) {
      out[i++] = v;
    }
    return out;
  }
}
