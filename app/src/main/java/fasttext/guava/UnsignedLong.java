package fasttext.guava;

/**
 * 极简版 {@code com.google.common.primitives.UnsignedLong}：以 long 存无符号 64 位数值，
 * 提供 fasttext4j 用到的加/减/乘/取模。加、减、乘都按 2^64 溢出回绕，取模按无符号运算。
 */
public final class UnsignedLong implements Comparable<UnsignedLong> {

  private final long value;

  private UnsignedLong(long value) {
    this.value = value;
  }

  public static UnsignedLong fromLongBits(long bits) {
    return new UnsignedLong(bits);
  }

  public static UnsignedLong valueOf(long value) {
    return new UnsignedLong(value);
  }

  /** 解析无符号十进制字符串（guava {@code valueOf(String)} 兼容）。 */
  public static UnsignedLong valueOf(String string) {
    if (string == null || string.isEmpty()) {
      throw new NumberFormatException("string is null or empty");
    }
    if (string.charAt(0) == '-') {
      throw new NumberFormatException("string [" + string + "] is negative");
    }
    long result = Long.parseUnsignedLong(string);
    return new UnsignedLong(result);
  }

  public UnsignedLong plus(UnsignedLong val) {
    return fromLongBits(this.value + val.value);
  }

  public UnsignedLong minus(UnsignedLong val) {
    return fromLongBits(this.value - val.value);
  }

  public UnsignedLong times(UnsignedLong val) {
    return fromLongBits(this.value * val.value);
  }

  public UnsignedLong mod(UnsignedLong divisor) {
    if (divisor.value < 0) {
      // 除数 >= 2^63（无符号视角）
      return compareTo(divisor) < 0 ? this : this.minus(divisor);
    }
    long rem = Long.remainderUnsigned(this.value, divisor.value);
    return fromLongBits(rem);
  }

  public UnsignedLong dividedBy(UnsignedLong divisor) {
    if (divisor.value < 0) {
      return compareTo(divisor) < 0 ? fromLongBits(0) : fromLongBits(1);
    }
    long quot = Long.divideUnsigned(this.value, divisor.value);
    return fromLongBits(quot);
  }

  @Override
  public int compareTo(UnsignedLong o) {
    return Long.compareUnsigned(this.value, o.value);
  }

  public int intValue() {
    return (int) value;
  }

  public long longValue() {
    return value;
  }

  public double doubleValue() {
    double d = (double) (value >>> 1);
    return (value & 1) == 1 ? d * 2 + 1 : d * 2;
  }

  @Override
  public String toString() {
    return Long.toUnsignedString(value);
  }

  @Override
  public int hashCode() {
    return (int) (value ^ (value >>> 32));
  }

  @Override
  public boolean equals(Object obj) {
    return obj instanceof UnsignedLong && ((UnsignedLong) obj).value == this.value;
  }
}
