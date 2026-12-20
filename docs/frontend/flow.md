# Frontend flow

What the UI does, step by step, for each user action. Backend steps are named but explained in [../backend/flow.md](../backend/flow.md).

Notation: **[EDT]** = Swing's UI thread, **[BG]** = a background `SwingWorker` thread.

---

## 1. Startup

```
[main]  Main.main
          └─ SwingUtilities.invokeLater ──► [EDT]
[EDT]   Theme.apply()                          dark theme
        DatabaseConfig.load + connection test  (failure → error dialog, exit)
        new MainFrame(repository)
          ├─ build CourseSelectionPanel (left) + TimetablePanel (right)
          ├─ wire()                            register every listener (below)
          ├─ history.reset(empty)
          ├─ refresh()                         grid shows "Choose a session and intake year…"
          └─ loadIntakes()  ─────────────────► [BG] timetableService.getIntakes()
        showMaximized()                         window appears
[EDT]   done(): selectionPanel.setIntakes(list)
          ├─ fill Year dropdown (distinct years of FA/SP intakes, newest first)
          └─ intakeChanged()  → step 2
```

## 2. Choosing Session and Year → loading an intake

```
[EDT] seasonBox / yearBox changes → CourseSelectionPanel.intakeChanged()
        ├─ find the intake whose year matches and whose season() is Fall (FA…) or Spring (SP…)
        ├─ none → "There is no Spring 2027 intake…" and listener(null)
        └─ found → label "Loading FA24…" → intakeListener.accept(intake)
                                                    │
[EDT] MainFrame.loadCatalog(intake)  ◄──────────────┘
        ├─ catalogRequest++ ; optimizeRequest++      (invalidate anything still running)
        ├─ clear catalog, selection and timetable ; history.reset ; refresh()
        ├─ selectionPanel.showLoading("Loading courses for FA24…")
        └─ SwingWorker ─► [BG] timetableService.loadCatalog(intake)     (4 SQL queries)
[EDT] done():
        ├─ request != catalogRequest? → ignore (user already picked another intake)
        ├─ error → "Could not load courses: …" (red)
        └─ ok:
             catalog = result
             selected = empty                                ← nothing pre-selected
             selectionPanel.setCatalog(catalog, selected)    builds a CourseCard per course
             freshHistory = true
             optimize()  → step 3
```

## 3. Optimizing

Triggered by: loading an intake, clicking a course card, "Select all core", "Clear", or the **Optimize** button.

```
[EDT] MainFrame.optimize()
        ├─ catalog == null → return
        ├─ request = ++optimizeRequest
        ├─ snapshot the selection (copy)
        └─ SwingWorker ─► [BG] timetableService.optimize(catalog, selection)   (no SQL)
[EDT] done():
        ├─ request != optimizeRequest → ignore (a newer click or an undo happened meanwhile)
        ├─ current = result.timetable()
        ├─ optimizedSnapshot = (current, selection)          ← what Reset returns to
        ├─ freshHistory ? history.reset(it) : history.push(it)
        ├─ refresh()                                         → step 8
        └─ message:
             no courses   → "Select courses on the left…" (blue)
             clash-free   → "Optimal timetable: 6 course(s) over 4 day(s), 30 min of gaps, 09:00–14:00." (green)
             not possible → "No clash-free timetable exists…" (red)
```

## 4. Clicking a course card

```
[EDT] CourseCard.mouseReleased (not on the ≡ handle, didn't move more than 4 px)
        └─ onToggle → CourseSelectionPanel.toggle(card)
              ├─ add or remove the id in its own `selected` set ; repaint the card
              ├─ update "N course(s) selected · M credit hours"
              └─ fireSelection() → selectionListener → MainFrame:
                    selected = new set ; optimize()   → step 3
```
"Select all core" adds every compulsory course, and "Clear" empties the selection. Both end in `fireSelection()` too.

The search box rebuilds the card list on every keystroke, keeping cards whose title or code contains the text. It doesn't change the selection.

## 5. Drag and drop

There are three drag sources and one drop target:

| Drag from | Started by | Payload |
|---|---|---|
| Course card handle `≡` | `CourseCard.mouseDragged` (moved > 3 px) | `COURSE:<courseId>` |
| Course list row | `JTable` built-in drag (`setDragEnabled(true)`) | `COURSE:<courseId>` |
| Class block on the grid | `TimetableGrid.mouseDragged` (moved > 4 px) | `SESSION:<courseId>:<labTheoryId>:<occurrence>` |

Each source uses a `PayloadTransferHandler`, which puts the encoded `DragPayload` text (e.g. `timetable-drag:COURSE:17:0:0`) on the drag-and-drop clipboard as a plain string.

```
[EDT] TimetableGrid.DropListener.dragEnter
        ├─ decode the payload (not ours → reject)
        ├─ activeDrag = payload
        └─ repaint → offeredSlots(): every slot of that course not already on the timetable
                     (for a SESSION drag: only slots of the same lab/theory part)
                     drawn as teal dashed boxes "Theory · 09:00–10:30"
      dragOver (mouse moves)
        └─ slotAt(point): convert x/y to day + time, find the course's slot
           covering that time → highlight it solid
      dragExit → clear highlights
      drop
        ├─ target = slotAt(drop point)
        └─ dropHandler.drop(payload, target) → MainFrame.handleDrop
[EDT] MainFrame.handleDrop(payload, target)
        ├─ target == null → "X is not offered at that time. Drop it on one of the highlighted slots." (amber)
        ├─ COURSE  → placementService.placeCourse(current, catalog, target)
        ├─ SESSION → find the block in `current` → placementService.moveItem(...)
        ├─ rejected → show its message (amber), nothing changes
        └─ success:
             current = result.timetable()
             course was not selected → select it + selectionPanel.setSelectedSilently(...)
             history.push ; refresh()
             message green, or red if the drop created a clash
```
The drop does **not** re-run the optimizer. The student's manual choice is kept as it is.

## 6. Deleting a course from the course list

```
[EDT] CourseListPanel mouseClicked on the 🗑 column of a "Selected" row
        └─ removeListener → MainFrame.removeCourse(courseId)
              ├─ optimizeRequest++               (cancel a running optimize)
              ├─ current = current without that course's classes
              ├─ selected.remove(id) ; selectionPanel.setSelectedSilently(selected)   (card unticks)
              ├─ history.push ; refresh()
              └─ "Calculus removed from the timetable. Press Undo (Ctrl+Z) to bring it back."
```
Like a drop, this keeps the rest of the timetable exactly as it is. Press **Optimize** to rearrange the remaining courses.

## 7. Undo, Redo, Reset

```
Undo (button or Ctrl+Z)  → history.undo()  → restore(snapshot, "Undone.")
Redo (button or Ctrl+Y)  → history.redo()  → restore(snapshot, "Redone.")
Reset                    → history.push(optimizedSnapshot) → restore(it, "Back to the optimized timetable.")

restore(snapshot):
   optimizeRequest++                       ignore any optimize still running
   current  = snapshot timetable (timetables never change, so no copy is needed)
   selected = snapshot.selection()            (a copy: later edits must not change the snapshot)
   selectionPanel.setSelectedSilently(selected)   ← "silently": does NOT fire the listener,
                                                    so no re-optimize is triggered
   refresh()
```
Undo restores the **selection too**, so undoing a card click both changes the timetable back and unticks the card.

## 8. `refresh()`: pushing state into every view

Runs after every change.

```
items   = current.items()
clashes = ClashAnalyzer.findClashes(items)                  every overlapping pair
grid.setData(catalog, items, clashes.keys())              red = in the clash set
grid.setEmptyMessage(...)
options = placementService.availableOptions(current, catalog, selected)
courseList.setData(catalog, current, selected, clashes, options)
selectionPanel.setTeachers(...)                           card shows the teacher actually placed
summary = "6 course(s)  |  18 credit hours  |  4 day(s)  |  no clashes"
enable/disable Undo, Redo, Reset, Optimize
```

## 9. Asking Fasha

```
[EDT]  refresh() ─► advisorPanel.setContext(catalog, current, selected, clashes)   after every change
         intake changed? → note "Now looking at intake …" (conversation kept)
[EDT]  "Fasha" button (next to Optimize) → setExpanded(true) → AdvisorConfig.load() (is a key set?)
[EDT]  Send / Enter → ask(question)
         ├─ no intake loaded            → note "Choose a session and intake year…", stop
         ├─ history.add(user question)
         ├─ snapshot = AdvisorContextBuilder.build(catalog, timetable, selected, clashes)
         └─ SwingWorker ─────────────► [BG] AdvisorConfig.load()        (.env read again)
                                            AdvisorClient.ask(config, snapshot, history)
                                              POST …/models/gemini-3.5-flash:generateContent
                                              (60 s limit; one model, no fallback)
[EDT]  every second: "Fasha is thinking… (N s)"; Send has become Stop
[EDT]  done(): request still current?
         ├─ yes, answer   → history.add(model reply), print it
         └─ yes, error    → drop the question from history, print the reason;
                             no key → disabled until "Check again"; 429 / offline → countdown
```

Nothing is written to the database and the selection is never changed: the student acts on the advice with the normal controls.

## Stale results

A background job can finish **after** the user has already moved on. Two counters prevent old results from overwriting new state:

| Counter | Incremented by | Checked in |
|---|---|---|
| `catalogRequest` | every `loadCatalog` | the load worker's `done()` |
| `optimizeRequest` | every `optimize`, `loadCatalog`, `restore` (undo, redo, reset), `removeCourse` | the optimize worker's `done()` |
| `AdvisorChatPanel.request` | every advisor question, **Stop**, **New chat** | the advisor worker's `done()` |

Each worker remembers the counter value it started with. In `done()`, if the value has changed since, the result is thrown away. Example: click three cards quickly. Three optimizations start, and only the last one's result is shown.

## Scrolling

Three areas scroll, each in a standard `JScrollPane` with Swing's own scroll bars. `Theme` only sets their colours, and `Theme.styleScrollPane` their border and scroll step:

| Area | What is inside | When it scrolls |
|---|---|---|
| Course cards (left) | `CardListPanel` | When the cards are taller than the panel. Width always follows the panel, so it never scrolls sideways |
| Timetable grid | `TimetableGrid` | Only when the window is smaller than the grid's readable minimum (about 34 px per half hour and 48 px per day). Otherwise the grid stretches to fill the space |
| Course list | `JTable` | When there are more rows than fit |

No custom scrolling code is involved. The grid only reports its readable minimum as `getPreferredSize()`. The `JScrollPane`'s viewport stretches it when there is more room than that, and shows scroll bars when there is less.
