package datastructures;

import java.util.Objects;

public class HashMap<K, V> {
    private static final int DEFAULT_CAPACITY = 16;
    private static final float DEFAULT_LOAD_FACTOR = 0.75f;

    private ArrayList<Entry<K, V>>[] buckets;
    private final ArrayList<Entry<K, V>> entries = new ArrayList<>();
    private int capacity;
    private final float loadFactor;

    private static final class Entry<K, V> {
        private final K key;
        private V value;

        private Entry(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    public HashMap() {
        this(DEFAULT_CAPACITY, DEFAULT_LOAD_FACTOR);
    }

    public HashMap(int initialCapacity) {
        this(initialCapacity, DEFAULT_LOAD_FACTOR);
    }

    public HashMap(int initialCapacity, float loadFactor) {
        this.capacity = initialCapacity > 0 ? initialCapacity : DEFAULT_CAPACITY;
        this.loadFactor = loadFactor > 0 ? loadFactor : DEFAULT_LOAD_FACTOR;
        this.buckets = createBucketArray(this.capacity);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private ArrayList<Entry<K, V>>[] createBucketArray(int size) {
        return (ArrayList<Entry<K, V>>[]) new ArrayList[size];
    }

    private int getBucketIndex(K key, int bucketCount) {
        if (key == null) {
            return 0;
        }
        return (key.hashCode() & 0x7fffffff) % bucketCount;
    }

    private Entry<K, V> findEntry(K key) {
        ArrayList<Entry<K, V>> bucket = buckets[getBucketIndex(key, capacity)];
        if (bucket == null) {
            return null;
        }
        for (int i = 0; i < bucket.size(); i++) {
            if (Objects.equals(bucket.get(i).key, key)) {
                return bucket.get(i);
            }
        }
        return null;
    }

    public V put(K key, V value) {
        Entry<K, V> existing = findEntry(key);
        if (existing != null) {
            V oldValue = existing.value;
            existing.value = value;
            return oldValue;
        }
        Entry<K, V> entry = new Entry<>(key, value);
        addToBucket(buckets, capacity, entry);
        entries.add(entry);
        if ((float) entries.size() / capacity >= loadFactor) {
            resize(capacity * 2);
        }
        return null;
    }

    private void addToBucket(ArrayList<Entry<K, V>>[] target, int bucketCount, Entry<K, V> entry) {
        int index = getBucketIndex(entry.key, bucketCount);
        if (target[index] == null) {
            target[index] = new ArrayList<>(4);
        }
        target[index].add(entry);
    }

    public V get(K key) {
        Entry<K, V> entry = findEntry(key);
        return entry == null ? null : entry.value;
    }

    public V getOrDefault(K key, V defaultValue) {
        Entry<K, V> entry = findEntry(key);
        return entry == null ? defaultValue : entry.value;
    }

    public boolean containsKey(K key) {
        return findEntry(key) != null;
    }

    public V remove(K key) {
        ArrayList<Entry<K, V>> bucket = buckets[getBucketIndex(key, capacity)];
        if (bucket == null) {
            return null;
        }
        for (int i = 0; i < bucket.size(); i++) {
            Entry<K, V> entry = bucket.get(i);
            if (Objects.equals(entry.key, key)) {
                bucket.remove(i);
                removeFromOrder(entry);
                return entry.value;
            }
        }
        return null;
    }

    private void removeFromOrder(Entry<K, V> entry) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i) == entry) {
                entries.remove(i);
                return;
            }
        }
    }

    public void clear() {
        buckets = createBucketArray(capacity);
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public ArrayList<K> keys() {
        ArrayList<K> keys = new ArrayList<>(Math.max(1, entries.size()));
        for (Entry<K, V> entry : entries) {
            keys.add(entry.key);
        }
        return keys;
    }

    public ArrayList<V> values() {
        ArrayList<V> values = new ArrayList<>(Math.max(1, entries.size()));
        for (Entry<K, V> entry : entries) {
            values.add(entry.value);
        }
        return values;
    }

    private void resize(int newCapacity) {
        ArrayList<Entry<K, V>>[] resized = createBucketArray(newCapacity);
        for (Entry<K, V> entry : entries) {
            addToBucket(resized, newCapacity, entry);
        }
        buckets = resized;
        capacity = newCapacity;
    }
}
