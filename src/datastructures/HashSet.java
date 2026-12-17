package datastructures;

import java.util.Iterator;

public class HashSet<T> implements Iterable<T> {
    private final HashMap<T, Boolean> map = new HashMap<>();

    public HashSet() {
    }

    public HashSet(HashSet<T> other) {
        for (T value : other) {
            map.put(value, Boolean.TRUE);
        }
    }

    public boolean contains(T obj) {
        return map.containsKey(obj);
    }

    public boolean add(T obj) {
        return map.put(obj, Boolean.TRUE) == null;
    }

    public boolean remove(T obj) {
        return map.remove(obj) != null;
    }

    public int size() {
        return map.size();
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public void clear() {
        map.clear();
    }

    public ArrayList<T> values() {
        return map.keys();
    }

    @Override
    public Iterator<T> iterator() {
        return values().iterator();
    }
}
