package datastructures;

public class Stack<T> {
    private static final int DEFAULT_SIZE = 16;

    private T[] arr;
    private int top;

    @SuppressWarnings("unchecked")
    public Stack(int size) {
        arr = (T[]) new Object[size > 0 ? size : DEFAULT_SIZE];
    }

    public Stack() {
        this(DEFAULT_SIZE);
    }

    public void push(T object) {
        if (top == arr.length) {
            @SuppressWarnings("unchecked")
            T[] bigger = (T[]) new Object[arr.length * 2];
            System.arraycopy(arr, 0, bigger, 0, top);
            arr = bigger;
        }
        arr[top++] = object;
    }

    public T pop() {
        T value = peek();
        arr[--top] = null;
        return value;
    }

    public T peek() {
        if (top == 0) {
            throw new IllegalStateException("The stack is empty.");
        }
        return arr[top - 1];
    }

    public boolean isEmpty() {
        return top == 0;
    }

    public int size() {
        return top;
    }

    public void clear() {
        for (int i = 0; i < top; i++) {
            arr[i] = null;
        }
        top = 0;
    }
}
