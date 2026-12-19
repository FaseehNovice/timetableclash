# How the optimizer works (short version)

The optimizer tries every way your chosen courses can fit together without a clash, gives each finished timetable a penalty score, and shows you the one with the lowest score. It works in three stages.

For the step-by-step version, with a worked example and measured speed, see [backend/optimization.md](backend/optimization.md).

## 1. Getting the options (database, once per intake)

When you pick an intake, `TimetableService.loadCatalog` loads the timetable slots it can choose from:

- **Candidate slots:** every real class of your courses that you could attend: from your semester or a lower one, the right length, and between 09:00 and 20:00.
  - When several sections share one combined class with the same times and teacher, only one copy is kept, so the optimizer doesn't try identical choices again and again.

## 2. Turning courses into "tasks"

Each course has lab/theory parts (`lab_theory` table) saying how many classes a week it needs. For example, "theory: 2 × 90 min + lab: 1 × 180 min" becomes **3 tasks**. The optimizer's job is to fill every task with one real slot.

## 3. The search (`TimetableOptimizer`, in memory, no SQL)

It is a **backtracking search**: place one class, then the next, and when it gets stuck, undo the last choice and try another. Four rules keep it fast.

1. **Hardest task first.** At each step it counts how many slots could still fill each unfilled task, then works on the task with the fewest. If any task has **zero** options left, it gives up on that path at once instead of discovering the problem later.

2. **A slot must be compatible** (`ConstraintValidator.isCompatible`) to be tried:
   - it doesn't overlap a class you already have (back-to-back is fine);
   - it's valid on its own (`isValidSlot`): right length, teaching hours, on the half hour, and not from a higher semester than yours.

3. **One section per course.** Once a course's first class is taken from, say, `FA24-BCS-A`, all its other classes must come from that same section (`sectionName`). This matches how you register in real life.

4. **No duplicate orderings.** Two classes of the same lab/theory part (theory 1 and theory 2) are interchangeable. They are always picked in slot-id order, so "Mon + Wed" and "Wed + Mon" aren't searched twice.

Within a task it tries **earlier time slots first**, so good timetables turn up early.

### Scoring (`ScheduleScorer`)

Every finished, clash-free timetable gets a penalty, and **lower is better**:

| What | Penalty | Meaning |
|---|---|---|
| each day you have to come in | 10,000 | fewest days matters most |
| each minute of gap between classes on a day | 100 | then fewest free periods |
| each minute a class starts after 15:00 | 20 | avoid late classes |
| how late your earliest class starts | 2 per minute | prefer starting early |
| how late your last class ends | 1 per minute | prefer finishing early |

So one day fewer always beats any realistic amount of gap or lateness: 10,000 points outweighs 100 minutes of gap. The search remembers the **best** timetable it has found and returns it.

### Safety limits

- **Budget:** at most 50,000 search steps. On the real data every intake, with all its core courses, is optimized in well under a tenth of a second.
- **No clash-free timetable possible** (for example, two courses only ever taught at the same time): the greedy **best effort** fallback takes over. It places classes one by one, always picking the slot that adds the fewest clashes and then the best score. The clashing classes are shown in **red**, with a message.

## After it finishes

- The best timetable appears on the grid.
- **Other Option** rows (`PlacementService.availableOptions`) list sections of your courses that would also fit without a clash. They weren't chosen only because they score worse. Drag one onto the grid to switch to that section.
- Every change is recorded on the undo stack, so undo and redo work.

## In one sentence

An exhaustive search made fast by doing the hardest task first, rejecting dead ends early and skipping duplicates, with a penalty score that values fewest days first, then fewest gaps, then early hours.
