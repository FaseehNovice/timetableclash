# Data Structures Used by TimeTableClash

The project uses **no Java collection classes**: no `java.util.List`, `ArrayList`, `Map`, `HashMap`, `Set`, `HashSet`, `Stack`, `Properties`, `Arrays`, `Collections` or streams. Every list, map, set and stack comes from the project's own package, `src/datastructures/`.

The package is based on Shaheer Zeb's implementations at [github.com/Shaheer-Zeb/data-structures-implementation](https://github.com/Shaheer-Zeb/data-structures-implementation) (`src/linear/`). Bugs found in them were fixed, and a few methods the app needs were added; the tables below list what changed in each class.

From `java.util` the code uses only interfaces and helpers that are not collections: `Comparator` (how to order two things), `Iterator` (so `for (x : list)` works), `Objects.equals` and `NoSuchElementException`.

## 1. Summary

| Class | Built on | Used for | Main operations and cost |
|---|---|---|---|
| `ArrayList<T>` | a growable array | every list in the app: courses, slots, timetable items, rows of the course list | `add` O(1) amortized, `get` O(1), `remove(i)` O(n), `contains` O(n), `sort` O(n log n) |
| `HashMap<K, V>` | an array of buckets, each an `ArrayList` of entries (separate chaining), plus an insertion-order list | lookups by id: course by id, slots by course, slots by lab/theory part, the clash graph | `put`, `get`, `containsKey` O(1) average; `remove` O(n) (keeps the order list); `keys()`, `values()` O(n) |
| `HashSet<T>` | a `HashMap<T, Boolean>` | "have I seen this?" checks: selected course ids, used slot ids, seen signatures | `add`, `contains` O(1) average; `remove` O(n) |
| `Stack<T>` | a growable array | undo and redo history | `push`, `pop`, `peek` O(1) amortized |
| plain arrays | – | fixed-size data: the optimizer's assignment, lane numbers in the grid, table columns | O(1) |
| records | – | immutable data: `Course`, `LabTheory`, `TimetableSlot`, … | – |

## 2. `ArrayList<T>`

A list backed by an array `T[] arr` and a count `size`. When the array is full, `ensureCapacity` copies it into one twice as large, so adding is O(1) on average.

### What was taken from the repository, and what changed

| Repository version | Problem | Now |
|---|---|---|
| The iterator's position was a field of the *list* (`iteratorCurrentIndex`) and was never reset | A second `for` loop over the same list saw nothing, and nested loops (`for a : list` inside `for b : list`) stopped early. The clash finder and scorer loop like this | Each iterator has its own `current` field |
| `get` returned `null` for a bad index; `replace` accepted `index == size` | Bugs hide as `null` | Both throw `IndexOutOfBoundsException` |
| `contains` / `indexOf` called `arr[i].equals(obj)` | `NullPointerException` when the list holds `null` | `Objects.equals(arr[i], obj)` |
| `addStart` checked `size > capacity` and grew by one each time | Wrong check, slow growth | Grows like `add`, then shifts |
| `toArray` used `java.util.Arrays.copyOf` | `Arrays` is a `java.util` collection helper | `toArray(T[] target)` with `System.arraycopy` |
| — | The app sorts often | **`sort(Comparator)`** added: merge sort |
| — | | `of(...)`, `addAll`, `copy`, `getLast`, `removeLast`, `toString` added; `remove(T)` returns whether it removed |

### `sort`: merge sort

```java
private void mergeSort(int from, int to, T[] buffer, Comparator<? super T> comparator) {
    if (to - from < 2) return;
    int middle = (from + to) >>> 1;
    mergeSort(from, middle, buffer, comparator);      // sort the left half
    mergeSort(middle, to, buffer, comparator);        // sort the right half
    // merge: repeatedly take the smaller front element of the two halves
    while (left < middle && right < to)
        buffer[out++] = comparator.compare(arr[left], arr[right]) <= 0 ? arr[left++] : arr[right++];
    ...
}
```

- **O(n log n)** in every case, with one extra array of size n.
- **Stable**: `<= 0` takes from the left half on a tie, so equal elements keep their order. The app relies on this: for example the optimizer's fallback sorts tasks by how few slots they have, and tasks with the same count must stay in the order they were built.

### Where it is used

Everywhere a list is needed. Examples:

- DAOs return `ArrayList<Intake>`, `ArrayList<Course>`, `ArrayList<LabTheory>`, `ArrayList<TimetableSlot>`.
- `Timetable` holds an `ArrayList<TimetableItem>` and hands out copies (`items()` returns `items.copy()`), so nobody can change a timetable after it is made.
- `TimetableOptimizer` keeps the slots chosen so far in `chosen`, adding with `add` and undoing with `removeLast` as it backtracks.
- `CourseListPanel` keeps its table rows in an `ArrayList<Row>`.

## 3. `HashMap<K, V>`

A hash table with **separate chaining**: `buckets` is an array; bucket `i` is an `ArrayList` of the entries whose key hashes to `i`.

```
key ──hashCode()──► (hash & 0x7fffffff) % capacity ──► bucket ──► scan the bucket's entries with Objects.equals
```

When the number of entries reaches 75 % of the bucket count (the load factor), `resize` doubles the bucket array and re-inserts every entry, so buckets stay short and `get` stays O(1) on average.

### What changed from the repository

| Repository version | Problem | Now |
|---|---|---|
| `Math.abs(hash) % capacity` | `Math.abs(Integer.MIN_VALUE)` is negative, so a key with that hash gave a negative index and crashed | `(hash & 0x7fffffff) % capacity` clears the sign bit |
| No way to list the keys or values | The app must loop over groups (e.g. a course's slots grouped by section) | `keys()` and `values()` added |
| Keys came out in bucket order | The app depends on order: the student's own section must come first because the database sorted it first | The map keeps an extra `entries` list in **insertion order**; `keys()` and `values()` follow it (like `java.util.LinkedHashMap`) |
| `resize` re-ran `put` for every entry | Worked, but recounted the size | Re-buckets the existing entries directly |
| — | | `getOrDefault` added |

### Where it is used

| Map | In | Purpose |
|---|---|---|
| `courseById`, `labTheoryById` | `CourseCatalog` | Find a course or lab/theory part by id in O(1) |
| `slotsByCourse`, `labTheoryByCourse` | `CourseCatalog` | All slots (or parts) of one course |
| `byLabTheory` | `TimetableOptimizer` | The candidate slots for each lab/theory part: the search asks this for every task at every step |
| `sections` (section name → slots) | `PlacementService`, `TimetableService.withoutDuplicateSections` | A course's slots grouped by section, in database order |
| `byDay` | `ScheduleScorer` | Classes of each day, to measure gaps |
| clash graph | `ClashAnalyzer.findClashes` | See section 6 |
| `cards`, `earlier` | `CourseSelectionPanel` | Course card per course id; earlier-semester cards grouped by semester |

## 4. `HashSet<T>`

A set stored as the keys of a `HashMap<T, Boolean>`. `add(x)` is `map.put(x, TRUE) == null`: true if `x` was new.

Changes from the repository: `add` and `remove` return whether the set changed (the code uses `if (seen.add(signature))`), a copy constructor, `values()`, and it is `Iterable` (in insertion order).

| Set | In | Purpose |
|---|---|---|
| `selected` | `MainFrame`, `CourseSelectionPanel`, `EditSnapshot` | Ids of the selected courses, in the order they were selected |
| `usedSlotIds` | `TimetableOptimizer.Search` | A slot is used at most once |
| `seen` signatures | `TimetableService.withoutDuplicateSections` | Skip a section whose classes are identical to one already kept |
| `clashing` | `TimetableGrid` | Which blocks to paint red |
| `days` | `MainFrame.refresh` | Count the distinct days in the timetable |

## 5. `Stack<T>`: undo and redo

A last-in-first-out stack on an array. Changes from the repository: the array **grows** instead of printing "Stack Overflow"; `peek` returns `arr[top - 1]` (it returned `arr[top]`, one past the top); `pop` and `peek` on an empty stack throw a clear error; `isEmpty`, `size` and `clear` added.

`TimetableEditHistory` uses two stacks and a `current` snapshot:

```
            push(new)                  undo()                    redo()
undo: [a, b]   → [a, b, c]       [a, b, c] → [a, b]          [a, b] → [a, b, c]
current: c     → d               d         → c               c      → d
redo: [x]      → []              []        → [d]             [d]    → []
```

- **push** (after an edit): current goes onto the undo stack; the redo stack is cleared (a new edit makes the old "future" unreachable).
- **undo**: current goes onto the redo stack; the top of the undo stack becomes current.
- **redo**: the reverse.
- `canUndo()` is `!undoStack.isEmpty()`. All operations are O(1).

Snapshots (`EditSnapshot`) never change after they are made, so the same object can sit on a stack and be the current state without copying.

## 6. The clash graph: `HashMap<TimetableItem, ArrayList<TimetableItem>>`

`ClashAnalyzer.findClashes(items)` compares every pair of classes in the timetable (O(n²); n is at most about 20) and, for each overlapping pair, records each class in the other's list. The result is an **adjacency list of an undirected graph**: classes are nodes, overlaps are edges.

- `clashes.keys()` = the classes that clash with something (painted red by the grid).
- `clashes.get(item)` = what it clashes with (used by the course list to mark a row).
- `clashes.size()` = the "n clashing class(es)" in the summary.

## 7. The optimizer's search structures

`TimetableOptimizer` turns every weekly class into a **task** (`record Task(courseId, labTheoryId, occurrence)`): "2 × theory + 1 × lab" is three tasks, kept in an `ArrayList<Task>`.

| Structure | Type | Purpose |
|---|---|---|
| `assigned` | `TimetableSlot[]`, one cell per task | `assigned[i]` is the slot chosen for task `i`, or `null`. A plain array: tasks are numbered, so no hashing is needed |
| `chosen` | `ArrayList<TimetableSlot>` | The chosen slots, to test a new slot for overlaps |
| `usedSlotIds` | `HashSet<Integer>` | No slot is used twice |
| `byLabTheory` | `HashMap<Integer, ArrayList<TimetableSlot>>` | Candidate slots for a task's lab/theory part |
| `best`, `bestMetrics` | `Timetable`, `ScheduleMetrics` | The best complete timetable found so far |

The search is **recursive backtracking**: the call stack itself is the stack of decisions. Each level sets `assigned[i]`, adds to `chosen` and `usedSlotIds`, recurses, then removes them again. The recursion depth is the number of tasks (about 15), so it never overflows.

## 8. Plain arrays

| Array | Where | Why an array |
|---|---|---|
| `TimetableSlot[] assigned` | `TimetableOptimizer` | Fixed number of tasks, indexed by task number |
| `int[] lanes` | `TimetableGrid.computeLayout` | Lane of each class in a cluster of overlapping classes |
| `String[] DAYS` | `TeachingDay` | The six teaching days, fixed |
| `String[] COLUMNS`, `double[] WIDTHS`, `String[] cells` | `CourseListPanel` | Fixed table columns |
| `T[] arr` | inside `ArrayList`, `Stack` | The storage itself |

## 9. Records as data

The data types in `model` are Java **records**: immutable, with `equals` and `hashCode` generated from their fields. That is what lets them be `HashMap` keys and `HashSet` members.

| Record | Holds |
|---|---|
| `Intake` | id, name (FA24), year, current semester, program name |
| `Course` | id, code, title, credit hours, compulsory, earlier semester (0 = current) |
| `LabTheory` | id, course id, LAB/THEORY, minutes, sessions per week |
| `TimetableSlot` | one real class: course, lab/theory part, teacher, semester, section name, day, start, end |
| `TimetableItem` | a slot in the student's timetable + which occurrence (1st or 2nd weekly class) it fills |
| `EditSnapshot` | a timetable + the selected course ids (one undo step) |
| `OptimizationResult`, `ScheduleMetrics`, `PlacementResult` | results handed back to the UI |

`Timetable` and `CourseCatalog` are final classes that copy their lists in and out, so they cannot be changed either.

## 10. Data flow through the structures

```
MySQL rows
  └─► DAO: ArrayList<Intake / Course / LabTheory / TimetableSlot>
        └─► TimetableService.loadCatalog
              withoutDuplicateSections  (HashMap section → slots, HashSet signatures)
              └─► CourseCatalog  (HashMaps: course by id, slots by course, …)
                    └─► TimetableOptimizer (Task list, TimetableSlot[], HashSet, HashMap by part)
                          └─► Timetable (ArrayList<TimetableItem>)
                                ├─► ClashAnalyzer → clash graph (HashMap)
                                ├─► TimetableGrid / CourseListPanel (ArrayList rows)
                                └─► EditSnapshot → TimetableEditHistory (two Stacks)
```

## 11. Complexity and trade-offs

- **Lookups by id are O(1)** thanks to `CourseCatalog`'s maps. Earlier versions scanned the whole course list with a stream for each lookup.
- **`HashMap.remove` is O(n)** because it also removes the entry from the insertion-order list. The app removes rarely (undoing a search step removes one id from a set of about 15), so keeping order is worth it.
- **Copies are cheap but not free.** `Timetable.items()` and `CourseCatalog.slots()` return copies to keep the objects unchangeable. The lists are small (tens to a few hundred elements).
- **Merge sort over quicksort**: stable and never O(n²); the extra array is small.
- **Measured**: loading an intake and optimizing all its core courses takes 40–120 ms, including the SQL.

## 12. Source map

| File | Contents |
|---|---|
| `src/datastructures/ArrayList.java` | growable array list, merge sort |
| `src/datastructures/HashMap.java` | separate-chaining hash map with insertion order |
| `src/datastructures/HashSet.java` | set on top of `HashMap` |
| `src/datastructures/Stack.java` | growable array stack |
| `src/service/TimetableEditHistory.java` | undo/redo with two stacks |
| `src/scheduling/ClashAnalyzer.java` | the clash graph |
| `src/scheduling/TimetableOptimizer.java` | search structures |
| `src/model/CourseCatalog.java` | id indexes |
