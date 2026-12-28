# Frontend code, explained

A file-by-file walkthrough of the `ui` package. `MainFrame` gets the most detail because it's the bridge to the backend. For the painting-heavy classes, the explanation covers each method and the non-obvious lines. Lines that only set colors or fonts are summarized.

---

## 1. `MainFrame.java`: window and controller

[MainFrame.java](../../src/ui/MainFrame.java)

### Fields

```java
private final TimetableService timetableService;          // backend: load + optimize
private final PlacementService placementService = new PlacementService();   // backend: drag-and-drop
private final TimetableEditHistory history = new TimetableEditHistory();    // backend: undo/redo
private final CourseSelectionPanel selectionPanel = new CourseSelectionPanel(); // left view
private final TimetablePanel timetablePanel = new TimetablePanel();             // right view
private final AdvisorChatPanel advisorPanel = new AdvisorChatPanel();           // advisor drawer (far right)

private CourseCatalog catalog;                 // loaded intake (null while loading)
private HashSet<Integer> selected = new HashSet<>();     // selected course ids (datastructures.HashSet)
private Timetable current = Timetable.empty(); // what is on screen
private EditSnapshot optimizedSnapshot;        // last optimizer result, for Reset
private int catalogRequest;                    // stale-result guards (see flow.md)
private int optimizeRequest;
private boolean freshHistory;                  // first optimize after loading resets history
```

### Constructor

```java
timetableService = new TimetableService(repository);
setTitle("COMSATS Timetable Optimizer  ·  " + timetableService.sourceName());  // "… · MySQL database"
setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);    // closing the window ends the program
setMinimumSize(new Dimension(1100, 700));
int leftWidth = Math.max(390, Math.min(520, (int) (screenWidth * 0.27)));  // left panel: 27% of screen, 390–520 px
add(selectionPanel, BorderLayout.WEST);
add(timetablePanel, BorderLayout.CENTER);
add(advisorPanel, BorderLayout.EAST);              // hidden until the Advisor button is pressed
wire();                                            // connect events
history.reset(new EditSnapshot(current, selected)); // history starts with the empty timetable
refresh();                                         // draw the empty state
loadIntakes();                                     // fetch intakes in the background
```

### `wire()`: connecting views to actions

```java
selectionPanel.setIntakeListener(new Consumer<Intake>() {          // Session/Year changed
    public void accept(Intake intake) { loadCatalog(intake); }
});
selectionPanel.setSelectionListener(new Consumer<HashSet<Integer>>() {   // cards toggled
    public void accept(HashSet<Integer> ids) { selected = new HashSet<>(ids); optimize(); }
});
timetablePanel.grid().setDropHandler(new TimetableGrid.DropHandler() {   // dropped on the grid
    public boolean drop(DragPayload payload, TimetableSlot slot) { return handleDrop(payload, slot); }
});
timetablePanel.courseList().setRemoveListener(new IntConsumer() {        // 🗑 clicked
    public void accept(int courseId) { removeCourse(courseId); }
});

// One ActionListener for the four buttons; each button's action command names it.
ActionListener actions = new ActionListener() {
    public void actionPerformed(ActionEvent event) { runCommand(event.getActionCommand()); }
};
timetablePanel.optimizeButton().setActionCommand("optimize");   // likewise "undo", "redo", "reset"
timetablePanel.optimizeButton().addActionListener(actions);     // likewise the other three
bind(root, Ctrl+Z, "undo");                                     // keyboard shortcuts work
bind(root, Ctrl+Y, "redo");                                     // anywhere in the window
```
`runCommand(command)` calls `optimize()`, `undo()`, `redo()` or `reset()` by name. The code has no lambdas or method references: every callback is an **anonymous class** that implements the listener interface. `bind` registers the key in the root pane's `WHEN_IN_FOCUSED_WINDOW` input map, so the shortcut works whichever component has focus.

### `loadIntakes()` and `loadCatalog(intake)`

Both follow the background-work pattern:

```java
new SwingWorker<CourseCatalog, Void>() {
    protected CourseCatalog doInBackground() throws Exception {   // [BG thread]
        return timetableService.loadCatalog(intake);              // SQL happens here
    }
    protected void done() {                                       // [EDT]
        if (request != catalogRequest) return;                    // outdated, ignore
        try {
            catalog = get();                                      // the result, or rethrows the error
            …
        } catch (Exception ex) {
            showMessage("Could not load courses: " + rootMessage(ex), Kind.ERROR);
        }
    }
}.execute();
```
After a successful load:

```java
selected = new HashSet<>();                     // nothing pre-selected
selectionPanel.setCatalog(catalog, selected);    // build the cards
freshHistory = true;
optimize();
```

### `optimize()`

```java
int request = ++optimizeRequest;
CourseCatalog snapshotCatalog = catalog;
HashSet<Integer> snapshotSelection = new HashSet<>(selected);     // copy: `selected` may change meanwhile
… doInBackground: return timetableService.optimize(snapshotCatalog, snapshotSelection);
… done():
    if (request != optimizeRequest) return;
    OptimizationResult result = get();
    current = result.timetable();                              // the best timetable
    optimizedSnapshot = new EditSnapshot(current, snapshotSelection);
    if (freshHistory) { history.reset(optimizedSnapshot); freshHistory = false; }
    else { history.push(optimizedSnapshot); }
    refresh();
    // message: empty / "Optimal timetable: …" (SUCCESS) / result.problem() (ERROR)
```
The worker works on **copies** of the catalog reference and the selection, so nothing the user does on the EDT can change its input halfway through.

### `handleDrop(payload, target)`

Returns `true` when the timetable changed. That value tells the drag system whether the drop succeeded.

```java
if (target == null) → warning "… is not offered at that time …", return false
if (payload.kind() == COURSE)  result = placementService.placeCourse(current, catalog, target);
else {
    TimetableItem source = the first item in current.items() that payload.matches(item)
    if (source == null) → warning "That class is no longer on the timetable.", return false
    result = placementService.moveItem(current, catalog, source, target);
}
if (!result.success()) → warning result.message(), return false
current = result.timetable();
if (result.courseAdded()) {                       // dragged in an unselected course
    selected.add(payload.courseId());
    selectionPanel.setSelectedSilently(selected); // tick its card without re-optimizing
}
history.push(new EditSnapshot(current, selected));
refresh();
showMessage(result.message(), result.clash() ? Kind.ERROR : Kind.SUCCESS);
return true;
```

### `removeCourse(courseId)`

```java
if (catalog == null || !selected.contains(courseId)) return;
optimizeRequest++;                                  // a running optimize must not bring it back
ArrayList<TimetableItem> kept = …every item of another course…;
current = new Timetable(kept);                      // drop that course's classes
selected.remove(courseId);
selectionPanel.setSelectedSilently(selected);       // untick the card
history.push(new EditSnapshot(current, selected));  // so Undo restores it
refresh();
showMessage(title + " removed from the timetable. Press Undo (Ctrl+Z) to bring it back.", Kind.INFO);
```

### `undo()`, `redo()`, `reset()`, `restore(snapshot, message)`

See [flow.md §7](flow.md#7-undo-redo-reset). `restore` increments `optimizeRequest`, sets `current` and `selected` from the snapshot, updates the cards silently and calls `refresh()`.

### `refresh()`

Recomputes everything derived from `current` and pushes it to all views (see [flow.md §8](flow.md#8-refresh-pushing-state-into-every-view)). It also calls `teachers(items)`, which picks, for each course, the teacher of its placed **theory** class (a lab teacher only if it has no theory class placed), or `catalog.primaryTeacher` when the course isn't placed. The cards then show the teacher you'd actually have.

---

## 2. `CourseSelectionPanel.java`: left panel

[CourseSelectionPanel.java](../../src/ui/CourseSelectionPanel.java)

| Member | What it does |
|---|---|
| `seasonBox`, `yearBox` | "Fall" or "Spring", and the years that have intakes |
| `cards` | `HashMap<Integer, CourseCard>`: course id → card, created once per catalog |
| `selected` | The panel's own copy of the selected ids, kept in sync by `setSelectedSilently` |
| `setIntakes(list)` | Fills the Year box with the distinct `year`s of intakes whose name starts with FA or SP (collected in a `HashSet<Integer>`, then sorted newest first). `updatingCombos = true` stops the box change from firing `intakeChanged` while filling. |
| `intakeChanged()` | Finds the intake with the chosen year whose `season()` is the chosen Fall/Spring, then calls the intake listener, or reports that there's no such intake. |
| `setCatalog(catalog, initial)` | Creates a `CourseCard` per course with one shared `Consumer<CourseCard>` (an anonymous class calling `toggle(card)`) as its click handler, sets the "FA24 · BS Computer Science · Semester 5" label, then `rebuildCards()` |
| `rebuildCards()` | Clears the list and re-adds the cards that match the search text, grouped: Core (compulsory), Elective, then Earlier: semester n in semester order (a `HashMap<Integer, ArrayList<CourseCard>>` whose keys are sorted). Shows "No course matches your search" when empty. |
| `toggle(card)` | Adds or removes the id, repaints the card, updates the status, `fireSelection()` |
| `selectCompulsory()` / `clearSelection()` | The two buttons. Both end in `fireSelection()`. |
| `fireSelection()` | Sends a **copy** of the selection to `MainFrame` |
| `setSelectedSilently(ids)` | Updates the cards and status **without** notifying `MainFrame`. Used by undo, drops and delete, which have already decided the timetable. |
| `setTeachers(map)` | Updates each card's teacher text |
| `CardListPanel` | A plain `JPanel` (vertical `BoxLayout`) inside a `JScrollPane` with no horizontal scroll bar. Cards are 260 px wide by preference and the panel is wider, so the scroll pane stretches the list to its width. Messages wrap at 240 px so a long one can't widen the list. |
| `PlaceholderField` | Text field that paints a grey italic hint ("Search courses…") while empty. It lives in `ui/components/PlaceholderField.java` so the Administration Portal's search boxes reuse it. |

---

## 3. `components/CourseCard.java`: one course

[CourseCard.java](../../src/ui/components/CourseCard.java)

**Click versus drag.** The right-most 30 px (`HANDLE_WIDTH`) is the drag handle `≡`.

```java
mousePressed:  pressPoint = point; pressOnHandle = onHandle(point);
mouseDragged:  if (pressOnHandle && moved > 3 px) {
                   transferHandler.setDragImage(snapshot());          // picture of the card follows the mouse
                   transferHandler.exportAsDrag(this, event, COPY);   // start drag-and-drop
               }
mouseReleased: if (!onHandle(pressPoint) && moved ≤ 4 px && still inside the card)
                   onToggle.accept(this);                             // it was a click → select/deselect
```
So pressing on the text and releasing toggles the course, and pressing on the handle and moving drags it. A drag that starts on the text does nothing, which avoids accidental toggles.

The transfer handler is created with an anonymous `Supplier<String>` whose `get()` returns `DragPayload.course(course.id()).encode()`, so the dragged text is `timetable-drag:COURSE:<id>:0:0`.

**Painting** (`paintComponent`):
1. Rounded background: blue tint if selected, lighter on hover.
2. If selected: blue outline and a 4 px blue stripe on the left.
3. The handle: a separator line and three horizontal strokes, brighter on hover.
4. Text on one line: course name (left), credit hours in Consolas, teacher (right). The course name gets priority for space. The teacher keeps at least about 100 px, and both are shortened with "…" (`UIUtils.ellipsize`) if needed.

---

## 4. `TimetablePanel.java`: right panel

[TimetablePanel.java](../../src/ui/TimetablePanel.java)

Builds the header (title, summary label, four buttons), the legend (Theory, Lab, Clash, Free slot while dragging) and the notification bar, then puts the grid (in a `JScrollPane` inside a `RoundedPanel`) and the course list into a custom `SplitLayout`:

```java
int topHeight = (int) Math.round(height * share);   // share = 0.60
grid card  → (0, 0, width, topHeight)
course list → (0, topHeight + gap, width, height - topHeight)
```
A fixed 60/40 split means the grid never jumps in size when messages or rows change.

`setSummary(text, hasClashes)` shows the "6 courses  ·  18 credit hours  ·  …" line, in light red when there are clashes. The getters (`grid()`, `courseList()`, `optimizeButton()`, …) let `MainFrame` reach the parts.

---

## 5. `TimetableGrid.java`: the weekly grid

[TimetableGrid.java](../../src/ui/TimetableGrid.java)

### Geometry

```java
START = 09:00, SLOT_MINUTES = 30
columns = (16:30 − 09:00) / 30 = 15 half-hour columns, three per class period
          (more, up to 20:00, only if a class of the intake ends after 16:30)
LEFT = 96 px (day names), TOP = 30 px (time labels)

slotWidth() = (width − LEFT − RIGHT_PAD) / columns   // grid stretches to the available width
rowHeight() = (height − TOP − BOTTOM_PAD) / 6        // Monday…Saturday
xFor(time)  = LEFT + minutesSince09:00 / 30 × slotWidth()
slotRect(slot) = x from start to end, y = its day's row
```
Everything is recalculated from the component's current size on every paint.

### Scrolling: a plain `JScrollPane`

The grid sits in a standard `JScrollPane` and only reports its readable minimum size:

```java
getPreferredSize() = LEFT + 22 × 34 + RIGHT_PAD  by  TOP + 6 × 48 + BOTTOM_PAD   // readable minimum
```
The scroll pane's viewport does the rest. When the visible area is bigger than that size, the viewport stretches the grid to fill it, and because every column and row is calculated from the current size, the grid fills its card exactly. When the window is smaller, the grid keeps its preferred size and the scroll bars appear. `Theme.styleScrollPane` sets the scroll step to 16 px.

### `computeLayout()`: putting overlapping blocks side by side

For each day:
1. Sort that day's classes by start time.
2. Walk through them, collecting **clusters**: groups that overlap each other directly or through a chain. A cluster ends when the next class starts after the cluster's latest end.
3. Inside a cluster, assign **lanes** greedily: each class goes into the first lane whose last class has already ended (`laneEnds`, an `ArrayList<LocalTime>`; the lane of each class is kept in an `int[]`). A new lane opens if none is free.
4. Split the row height evenly between the cluster's lanes.

Non-clashing classes get the full row height. Two clashing classes get half each, stacked, so both stay visible and clickable.

### `slotAt(point)`: which slot is under the mouse

```java
day  = floor((y − TOP) / rowHeight())
time = 09:00 + floor((x − LEFT) / slotWidth() × 30) minutes
candidates = the dragged course's slots on that day with start ≤ time < end
sort them (stable merge sort) and take the first, by:
  1. for a SESSION drag, same lab/theory part first (a theory block prefers theory slots)
  2. not already on the timetable first
  3. start time closest to the mouse
```

### `offeredSlots()`

While dragging, these are all of the dragged course's slots that aren't already placed. For a SESSION drag, only slots of the same lab/theory part count. They're painted as teal dashed boxes labelled "Theory · 09:00–10:30". The one under the mouse is filled more strongly with a solid outline.

### `paintComponent` order

1. Background.
2. `paintGridLines`: alternate day rows shaded, day names on the left, a faint line every half hour, a stronger line and a time label at each class period start (09:00, 10:30, 12:00, 13:30, 15:00, 16:30).
3. Offered-slot fills (only while dragging).
4. Class blocks (`paintBlock`). The block being dragged is drawn at 35% opacity.
5. Offered-slot outlines and labels on top.
6. The empty message, if there are no classes.

### `paintBlock`

Color: red if in the clash set, muted teal for LAB, otherwise ink blue. It draws a lighter 3 px bar on the left and a light-red border for clashes. Text is clipped to the block, up to four lines: course title, teacher, "section name · time" (time in Consolas), and "Clash". Lines that don't fit are skipped.

### Dragging a block (drag source)

```java
mousePressed:  pressedItem = itemAt(point)
mouseDragged:  moved > 4 px → draggedItem = pressedItem;
               drag image = blockImage(...) (the block, 85% opaque);
               exportHandler.exportAsDrag(this, event, MOVE)
exportDone:    draggedItem = pressedItem = null; repaint
```
The payload is `DragPayload.session(pressedItem)`.

### Receiving a drop (drop target)

The grid installs its own `java.awt.dnd.DropTarget` with a `DropListener`:

| Event | Action |
|---|---|
| `dragEnter` | Decode the text payload. If it isn't ours, reject. Otherwise set `activeDrag` and repaint to show offered slots. |
| `dragOver` | Update `hoverSlot` only when it changes (avoids needless repaints) |
| `dragExit` | Clear highlights |
| `drop` | Accept, find `slotAt(location)`, call `dropHandler.drop(payload, target)` (that's `MainFrame.handleDrop`), report success with `dropComplete(changed)`, clear |

---

## 6. `CourseListPanel.java`: the table under the grid

[CourseListPanel.java](../../src/ui/CourseListPanel.java)

The table sits in a `JScrollPane`. Columns: **🗑 (delete), Course, CH, Type (Theory/Lab), Day, Time, Teacher, Status.** `WIDTHS` gives each column a share of the width, re-applied in `doLayout()` whenever the panel is resized.

### Rows

Each row is `Row(kind, courseId, cells, clash)`, kept in an `ArrayList<Row>`, with five kinds:

| Kind | Shown as | Status |
|---|---|---|
| `HEADER` | "Selected · 6 courses, 14 classes · 2 clashing" and "Other options · …", painted across the full width | |
| `PLACED` | one row per placed class, red background if clashing, with 🗑 | `Selected` |
| `UNPLACED` | a selected course with no class placed, with 🗑 | `Selected` |
| `OPTION` | a class of another section that would fit, dimmer | `Other option` |
| `INFO` | italic hint, e.g. "No courses selected yet…" | |

`setData(...)` rebuilds the rows: the selected courses in catalog order, and for each, its classes sorted theory before lab, then by weekday and time. Then the header and options. It ends with `fireTableDataChanged()` so the table redraws.

### Painting

- `RowRenderer` colors each cell by row kind: dark red background and light red status text for clashes, grey "Selected", light blue "Other option", CH and Time in Consolas, and a blend with blue for the selected (highlighted) row. For the 🗑 column on PLACED and UNPLACED rows it shows a `TrashIcon` instead of text, red when hovered.
- `ListTable.paintComponent` paints HEADER and INFO rows over the whole row width after the normal table painting, because a `JTable` normally can't span cells.
- `TrashIcon` draws the bin with Java2D lines: lid, handle, can body and two ribs.

### Delete

A `MouseAdapter` on the table:
- `mouseMoved`: if the mouse is over the 🗑 cell of a PLACED or UNPLACED row (`deletableRowAt`), show a hand cursor and repaint that cell red.
- `mouseClicked`: on such a cell, call `removeListener.accept(courseId)`, which is `MainFrame.removeCourse`.

### Drag

`table.setDragEnabled(true)` plus a `PayloadTransferHandler` whose supplier (`selectedPayload`) returns `DragPayload.course(row.courseId)` for the selected row, or `null` for header and info rows (no drag).

---

## 7. `DragPayload.java`: the drag message

[DragPayload.java](../../src/ui/DragPayload.java)

```java
record DragPayload(Kind kind, int courseId, int labTheoryId, int occurrence)
enum Kind { COURSE, SESSION }

encode()  →  "timetable-drag:" + kind + ":" + courseId + ":" + labTheoryId + ":" + occurrence
decode(s) →  null unless s starts with "timetable-drag:" and has exactly 4 parts that parse
matches(item) → SESSION payload that points at this exact course + lab/theory part + occurrence
```
Drag-and-drop in Swing transfers data through a clipboard-like object. Encoding as a prefixed string keeps it simple and lets the grid ignore anything else dragged onto it, such as text from another program.

## 8. `components/PayloadTransferHandler.java`

A small `TransferHandler`:
- `getSourceActions` → COPY (cards, list) or MOVE (grid blocks)
- `createTransferable` → `new StringSelection(payload.get())`, or `null` to cancel the drag
- `exportDone` → runs the optional callback (the grid uses it to un-fade the dragged block)

## 9. `AdvisorChatPanel.java`: the Fasha chat drawer

[AdvisorChatPanel.java](../../src/ui/AdvisorChatPanel.java). A chatbot that helps a student of any program or university in the database decide whether to drop or keep a course and which electives to pick. It only **advises**: it never changes the selection, the timetable or the database.

- **Shown on demand.** `BorderLayout.EAST` of the main window, hidden at start. The header shows only the name "Fasha" and the **New chat** / **Hide** buttons; the system prompt tells the model its name is Fasha, that it was built by Faseeh Ur Rehman and Shaheer Zeb Khan, and that it serves every program and university whose timetables are in the database (the snapshot names which). The **Fasha** button next to **Optimize** (`TimetablePanel.advisorButton()`) calls `setExpanded(!isExpanded())`; **Hide** in the drawer's header closes it. `setExpanded` toggles visibility and `revalidate()`s the parent; the width is 22% of the screen, 330–420 px. Hiding keeps the conversation.
- **Live context.** `MainFrame.refresh()` calls `setContext(catalog, current, selected, clashes)` after every change, passing the clash map it has just built with `ClashAnalyzer`. The panel keeps a copy of the selection. Changing intake **keeps** the conversation and only adds a note "Now looking at intake …"; every question is sent with the snapshot of the intake on screen at that moment.
- **Asking.** `ask(question)` (Send or Enter) prints the question, adds it to `history` (a `datastructures.ArrayList<AdvisorMessage>`), builds the text snapshot with `AdvisorContextBuilder.build(...)` on the EDT, then runs a `SwingWorker` whose `doInBackground` reloads `.env` (`AdvisorConfig.load()`) and calls `AdvisorClient.ask(...)`. While it runs, the line "Fasha is thinking… (N s)" in the chat is rewritten every second by a `javax.swing.Timer`.
- **Status line.** The small line under the input is hidden normally. It shows only when something needs attention: "Fasha is off. …" (no key) or a countdown after a quota or connection error.
- **Stop.** While waiting, Send becomes **Stop**: it cancels the worker (interrupting `HttpClient.send`), removes the question from the history and says so.
- **Failures** (`AdvisorException.Reason`): the question is taken out of the history (it stays on screen) and the error is printed. `NOT_CONFIGURED` (no key, or key rejected) disables sending until **Check again** finds a key; `RATE_LIMITED` (HTTP 429) and `OFFLINE` start a countdown during which sending is disabled; `BUSY` (HTTP 5xx or no answer in 60 s) can be retried at once.
- **Stale answers.** A `request` counter, as in `MainFrame`: **Stop** and **New chat** increment it, so an answer still on its way is thrown away. A note that arrives while waiting (intake change) is held and printed after the answer, so it never lands inside the "thinking" line.
- **Text.** A read-only `JTextPane`; replies get light Markdown (`**bold**`, `-`/`*` bullets, `#` headings).

## 10. Small helpers

| Class | Notes |
|---|---|
| `NotificationComponent` | `show(text, kind)` sets the message and restarts a 6-second one-shot `Timer` that calls `clear()`. Painted as a rounded bar tinted by kind: SUCCESS green, INFO blue, WARNING amber, ERROR red. It always keeps its height, so the layout never shifts. |
| `CustomButton` | Paints its own rounded background, lighter on hover and dimmed when disabled. `secondary(text)` is the low-emphasis variant. |
| `RoundedPanel` | Fills a rounded rectangle behind its children |
| `Theme` | `apply()` switches to the cross-platform Metal look-and-feel and overrides `UIManager` colors, fonts and borders. The standard scroll bars get dark colours through `UIManager` (`ScrollBar.thumb`, `ScrollBar.track`, …), and the light Ocean thumb gradient is switched off. `styleScrollPane` removes the border, sets 16 px scroll steps and gives the arrow buttons a mid-tone; `styleCombo` styles combo boxes. |
| `UIUtils` | Palette constants. `font(size, style)` (Segoe UI; `Font.BOLD` gives Segoe UI Semibold and italic is ignored). `mono(size)` (Consolas, for times and credit hours). `count(n, noun)` ("1 course", "3 classes"). `formatTime` ("09:00"). `timeRange`. `titleCase` ("MONDAY" → "Monday"). `sessionLabel` ("THEORY" → "Theory"). (The day order, MONDAY = 0 … SATURDAY = 5, is `TeachingDay.indexOf`.) `blend` and `alpha` for colors. `ellipsize` shortens text with "…" to fit a pixel width. |
