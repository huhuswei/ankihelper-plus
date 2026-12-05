package fasttext.guava;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** 极简版 {@code com.google.common.primitives.Ints}。 */
public final class Ints {

  private Ints() {
  }

  public static int[] toArray(Collection<Integer> collection) {
    if (collection == null || collection.isEmpty()) {
      return new int[0];
    }
    int[] out = new int[collection.size()];
    int i = 0;
    for (Integer v : collection) {
      out[i++] = v;
    }
    return out;
  }

  public static List<Integer> asList(int[] backingArray) {
    if (backingArray == null) {
      return null;
    }
    List<Integer> list = new ArrayList<>(backingArray.length);
    for (int v : backingArray) {
      list.add(v);
    }
    return list;
  }

  public static int[] concat(int[]... arrays) {
    int total = 0;
    for (int[] a : arrays) {
      total += a.length;
    }
    int[] out = Arrays.copyOf(arrays.length == 0 ? new int[0] : arrays[0], total);
    int pos = arrays.length == 0 ? 0 : arrays[0].length;
    for (int k = 1; k < arrays.length; k++) {
      System.arraycopy(arrays[k], 0, out, pos, arrays[k].length);
      pos += arrays[k].length;
    }
    return out;
  }
}
