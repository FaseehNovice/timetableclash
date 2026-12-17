package datastructures;

import java.util.Comparator;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;

public class ArrayList<T> implements Iterable<T> {
    private static final int DEFAULT_SIZE = 10;
    private static final int GROWING_FACTOR = 2;

    private T[] arr;
    private int size;

    @SuppressWarnings("unchecked")
    public ArrayList(int capacity) {
        arr = (T[]) new Object[capacity > 0 ? capacity : DEFAULT_SIZE];
    }

    public ArrayList() {
        this(DEFAULT_SIZE);
    }

    @SafeVarargs
    public static <T> ArrayList<T> of(T... elements) {
        ArrayList<T> list = new ArrayList<>(Math.max(1, elements.length));
        for (T element : elements) {
            list.add(element);
        }
        return list;
    }

    public void add(T obj) {
        ensureCapacity(size + 1);
        arr[size++] = obj;
    }

    public void addStart(T obj) {
        ensureCapacity(size + 1);
        System.arraycopy(arr, 0, arr, 1, size);
        arr[0] = obj;
        size++;
    }

    public void addAll(ArrayList<T> other) {
        ensureCapacity(size + other.size);
        for (int i = 0; i < other.size; i++) {
            arr[size++] = other.arr[i];
        }
    }

    public void replace(int index, T obj) {
        checkIndex(index);
        arr[index] = obj;
    }

    public T get(int index) {
        checkIndex(index);
        return arr[index];
    }

    public T getLast() {
        return get(size - 1);
    }

    public void clear() {
        for (int i = 0; i < size; i++) {
            arr[i] = null;
        }
        size = 0;
    }

    public boolean contains(T obj) {
        return indexOf(obj) >= 0;
    }

    public int indexOf(T obj) {
        for (int i = 0; i < size; i++) {
            if (Objects.equals(arr[i], obj)) {
                return i;
            }
        }
        return -1;
    }

    public int lastIndexOf(T obj) {
        for (int i = size - 1; i >= 0; i--) {
            if (Objects.equals(arr[i], obj)) {
                return i;
            }
        }
        return -1;
    }

    public T remove(int index) {
        checkIndex(index);
        T obj = arr[index];
        int numMoved = size - index - 1;
        if (numMoved > 0) {
            System.arraycopy(arr, index + 1, arr, index, numMoved);
        }
        arr[--size] = null;
        return obj;
    }

    public boolean remove(T obj) {
        int index = indexOf(obj);
        if (index < 0) {
            return false;
        }
        remove(index);
        return true;
    }

    public T removeLast() {
        return remove(size - 1);
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    public void ensureCapacity(int minimumCapacity) {
        if (minimumCapacity > arr.length) {
            int capacity = Math.max(minimumCapacity, arr.length * GROWING_FACTOR);
            @SuppressWarnings("unchecked")
            T[] resized = (T[]) new Object[capacity];
            System.arraycopy(arr, 0, resized, 0, size);
            arr = resized;
        }
    }

    public void trimToSize() {
        @SuppressWarnings("unchecked")
        T[] trimmed = (T[]) new Object[Math.max(1, size)];
        System.arraycopy(arr, 0, trimmed, 0, size);
        arr = trimmed;
    }

    public ArrayList<T> copy() {
        ArrayList<T> copy = new ArrayList<>(Math.max(1, size));
        copy.addAll(this);
        return copy;
    }

    public T[] toArray(T[] target) {
        System.arraycopy(arr, 0, target, 0, size);
        return target;
    }

    public void sort(Comparator<? super T> comparator) {
        if (size < 2) {
            return;
        }
        @SuppressWarnings("unchecked")
        T[] buffer = (T[]) new Object[size];
        mergeSort(0, size, buffer, comparator);
    }

    private void mergeSort(int from, int to, T[] buffer, Comparator<? super T> comparator) {
        if (to - from < 2) {
            return;
        }
        int middle = (from + to) >>> 1;
        mergeSort(from, middle, buffer, comparator);
        mergeSort(middle, to, buffer, comparator);
        int left = from;
        int right = middle;
        int out = from;
        while (left < middle && right < to) {
            buffer[out++] = comparator.compare(arr[left], arr[right]) <= 0
                    ? arr[left++] : arr[right++];
        }
        while (left < middle) {
            buffer[out++] = arr[left++];
        }
        while (right < to) {
            buffer[out++] = arr[right++];
        }
        System.arraycopy(buffer, from, arr, from, to - from);
    }

    private void checkIndex(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Index " + index + ", size " + size);
        }
    }

    @Override
    public Iterator<T> iterator() {
        return new ArrayListIterator();
    }

    private class ArrayListIterator implements Iterator<T> {
        private int current;

        @Override
        public boolean hasNext() {
            return current < size;
        }

        @Override
        public T next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return arr[current++];
        }
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("[");
        for (int i = 0; i < size; i++) {
            text.append(i == 0 ? "" : ", ").append(arr[i]);
        }
        return text.append(']').toString();
    }
}
