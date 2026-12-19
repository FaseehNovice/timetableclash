

### What algorithm is used?
A **depth-first backtracking search** (a constraint-satisfaction search) with:
- **most-constrained task first**: place the class with the fewest options next,
- **forward checking**: abandon a branch as soon as any class has no options left,
- **earliest slots first**: good timetables are found early,
- **symmetry breaking**: interchangeable classes are tried in one order only,

plus a **greedy fallback** that minimizes clashes when no clash-free timetable exists. Line by line: [backend/optimization.md](backend/optimization.md).

score = 10,000 × days on campus
      +    100 × minutes of gaps between classes
      +     20 × minutes of classes starting after 15:00
      +      2 × minutes from 09:00 to the week's first class
      +      1 × minutes from 09:00 to the week's last class end

So: fewest days first, then fewest gaps, then avoid late afternoons, then start and end early. There's a worked example in [optimization.md §6](backend/optimization.md#worked-example).

### What exactly counts as a clash?
Two chosen classes on the same day where each starts before the other ends (`ConflictDetector.overlaps`). Teachers are not checked: every slot is a real class from the published timetable, so its teacher is already scheduled for exactly that time.

Back-to-back classes (10:30 end, 10:30 start) are **not** a clash.


### How do undo and redo work?
With two stacks (`TimetableEditHistory`): every edit pushes the old state onto the undo stack and empties the redo stack; Undo moves the current state to the redo stack and pops the undo stack; Redo does the reverse.
