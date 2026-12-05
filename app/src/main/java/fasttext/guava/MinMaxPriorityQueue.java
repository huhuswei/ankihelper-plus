package fasttext.guava;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 极简版 {@code com.google.common.collect.MinMaxPriorityQueue}：内部按给定 Comparator 升序排列，
 * {@code peekFirst()}/{@code pollFirst()} 取队首（Comparator 序最小），
 * {@code peekLast()}/{@code pollLast()} 取队尾（Comparator 序最大），与 Guava 语义一致，
 * 且提供 Guava 风格的 {@code orderedBy(...).expectedSize(...).create()} 构造链。
 */
public final class MinMaxPriorityQueue<E> {

  private final Comparator<? super E> comparator;
  private final List<E> elements = new ArrayList<>();

  private MinMaxPriorityQueue(Comparator<? super E> comparator) {
    this.comparator = comparator;
  }

  public static <B> Builder<B> orderedBy(Comparator<B> comparator) {
    return new Builder<>(comparator);
  }

  public static final class Builder<B> {
    private final Comparator<B> comparator;

    private Builder(Comparator<B> comparator) {
      this.comparator = comparator;
    }

    public Builder<B> expectedSize(int expectedSize) {
      return this;
    }

    public MinMaxPriorityQueue<B> create() {
      return new MinMaxPriorityQueue<>(comparator);
    }
  }

  public boolean add(E element) {
    int idx = Collections.binarySearch(elements, element, comparator);
    if (idx < 0) {
      idx = -idx - 1;
    }
    elements.add(idx, element);
    return true;
  }

  public boolean offer(E element) {
    return add(element);
  }

  public E peekFirst() {
    return elements.isEmpty() ? null : elements.get(0);
  }

  public E peekLast() {
    return elements.isEmpty() ? null : elements.get(elements.size() - 1);
  }

  public E pollFirst() {
    return elements.isEmpty() ? null : elements.remove(0);
  }

  public E pollLast() {
    return elements.isEmpty() ? null : elements.remove(elements.size() - 1);
  }

  public boolean remove(E element) {
    return elements.remove(element);
  }

  public int size() {
    return elements.size();
  }

  public boolean isEmpty() {
    return elements.isEmpty();
  }

  public void clear() {
    elements.clear();
  }
}
