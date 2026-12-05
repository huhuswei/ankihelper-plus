package fasttext.guava;

/**
 * 极简版 {@code com.google.common.base.Preconditions}（仅 fasttext4j 用到的 API），
 * 用于避免引入完整 Guava 依赖。
 */
public final class Preconditions {

  private Preconditions() {
  }

  public static void checkArgument(boolean expression) {
    if (!expression) {
      throw new IllegalArgumentException();
    }
  }

  public static void checkArgument(boolean expression, Object errorMessage) {
    if (!expression) {
      throw new IllegalArgumentException(String.valueOf(errorMessage));
    }
  }

  public static void checkState(boolean expression) {
    if (!expression) {
      throw new IllegalStateException();
    }
  }

  public static void checkState(boolean expression, Object errorMessage) {
    if (!expression) {
      throw new IllegalStateException(String.valueOf(errorMessage));
    }
  }

  public static int checkPositionIndex(int index, int size) {
    return checkPositionIndex(index, size, "index");
  }

  public static int checkPositionIndex(int index, int size, Object errorMessage) {
    if (index < 0 || index >= size) {
      throw new IndexOutOfBoundsException(badPositionIndex(index, size, errorMessage));
    }
    return index;
  }

  private static String badPositionIndex(int index, int size, Object errorMessage) {
    if (index < 0) {
      return String.valueOf(errorMessage) + " (" + index + ") must not be negative";
    } else if (size < 0) {
      throw new IllegalArgumentException("negative size: " + size);
    } else {
      return String.valueOf(errorMessage) + " (" + index + ") must be less than size (" + size + ")";
    }
  }
}
