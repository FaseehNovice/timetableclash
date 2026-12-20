# How Fasha works (the AI course advisor)

**Fasha** is a chatbot in the main window that helps a student decide whether to **drop or keep** a course and **which courses to pick**. It was built by **Faseeh Ur Rehman and Shaheer Zeb Khan**. It works for every program and university whose timetables are in the database, because it only ever looks at the intake on screen.

Fasha only **advises**. It never changes the selection or the timetable, and it never writes to the database. The student acts on the advice with the normal controls: course cards, drag and drop, and Delete.

For the class-by-class details, see [backend/architecture.md](backend/architecture.md) (`ai` package), [frontend/code-explained.md](frontend/code-explained.md) §9 and [frontend/flow.md](frontend/flow.md) §9.

## 1. Setting it up

Fasha uses Google's free Gemini model **`gemini-3.5-flash`**. The model is fixed in the code (`AdvisorConfig.MODEL`) and has no fallback. Its only setting is a free Google AI Studio key in `.env`, the same file as the admin login:

```
GEMINI_API_KEY=your-free-ai-studio-key
```

- Without a key, the rest of the app works as usual and Fasha says it is off.
- `.env` is read again for every question, so after adding the key, click **Check again**. No restart is needed.
- The key is sent in a request header, never in a URL, a message or a log.

## 2. Using it

Click **Fasha** next to **Optimize** to open the chat on the right; **Hide** closes it. Type a question and press **Send** or Enter. For example:

- "Should I drop Machine Learning?"
- "Which electives should I take?"
- "Why does my timetable clash?"

While Fasha is working, the chat shows "Fasha is thinking… (12 s)" and **Send** becomes **Stop**. The conversation stays when you switch intake, and only **New chat** clears it.

## 3. What happens when you ask (four parts)

| Part | Class | Job |
|---|---|---|
| The chat | `ui.AdvisorChatPanel` | Shows messages, keeps the history, runs the request in a `SwingWorker` so the window never freezes |
| The snapshot | `ai.AdvisorContextBuilder` | Writes what is on screen as plain text |
| The request | `ai.AdvisorClient` | Sends the instructions, the snapshot and the chat to Gemini, then reads the answer |
| The settings | `ai.AdvisorConfig` | Reads `GEMINI_API_KEY` from `.env` |

### The snapshot: what Fasha knows

After every change, `MainFrame.refresh()` passes Fasha the catalog, the timetable, the selected courses and the clash map from `ClashAnalyzer`. When you send a question, `AdvisorContextBuilder.build(...)` turns these into text like this:

```
Program: BS Computer Science | Intake: FA24 (Fall 2024) | Current semester: 5

COURSE CATALOG
- CSC301 | Operating Systems | 4 CH | compulsory | Theory 2x90min + Lab 1x180min | 1 section(s) | SELECTED
- CSC462 | Machine Learning | 3 CH | elective | Theory 2x90min | 1 section(s) | SELECTED

CURRENT SELECTION
2 course(s), 7 credit hours (4 compulsory, 3 elective)
Courses with a lab: 1 | weekly lab time: 3h | weekly theory time: 6h

WEEKLY TIMETABLE
Monday:
  CSC301 Operating Systems, Theory, Mon 09:00-10:30, section FA24-BCS-A | Dr A
Days on campus: 2 | free days: Tuesday, Thursday, Friday, Saturday
Idle gaps between classes: 0 min per week | ...

CLASHES
- CSC301 ... Mon 09:00-10:30 ... OVERLAPS CSC462 ... Mon 10:00-11:30 ...
```

The gaps and days come from `ScheduleScorer`. Only reading is involved: the optimizer is never run or changed. The snapshot ends by listing what it does **not** contain (prerequisites, grades, deadlines, fees), so the model doesn't guess them. It is capped at 14,000 characters.

### The instructions: how Fasha behaves

`AdvisorClient.SYSTEM_PROMPT` is sent with every question. It tells the model:

- **Who it is.** Its name is Fasha, it was built by Faseeh Ur Rehman and Shaheer Zeb Khan, and it serves any program or university in the database. It must not assume one beyond what the snapshot says.
- **Stay grounded.** Mention only courses, sections, teachers and times that appear in the snapshot, and never invent any.
- **Drop or continue.** Weigh the credit-hour load, compulsory or repeat courses against electives, lab workload, and whether dropping (or switching section) fixes a clash.
- **What to pick.** Compulsory and repeat courses come first, then electives that fit without clashes. Warn against too many labs or credit hours.
- **Clashes.** Name the overlapping classes and the options for fixing them.
- **Be brief.** About 180 words, ending with a reminder to confirm add/drop deadlines with the student's own university's academic advisor or office.

### The request

`AdvisorClient.ask` makes **one** HTTPS POST to `…/v1beta/models/gemini-3.5-flash:generateContent` with `java.net.http.HttpClient`:

- `systemInstruction`: the instructions above plus the snapshot;
- `contents`: the last 16 chat messages, starting with a student message;
- `temperature` 0.3 (steady answers), up to 2,048 output tokens.

It waits up to 8 s to connect and 60 s for the answer. The JSON is written and read by a small hand-written parser (`AdvisorClient.Json`), so no library is needed. In line with the project's rules, all lists use the `datastructures` package and there are no `java.util` collections.

## 4. When something goes wrong

The unanswered question stays on screen but is removed from the history, and Fasha says why (`AdvisorException.Reason`):

| Reason | Cause | What Fasha does |
|---|---|---|
| `NOT_CONFIGURED` | No key, or Google rejected it | Sending is off until **Check again** finds a key |
| `RATE_LIMITED` | HTTP 429: the free quota is used up | Countdown (Google's wait time, or 60 s), then sending is allowed again |
| `BUSY` | HTTP 5xx or no answer in 60 s: the model is overloaded | Says so; you can ask again at once |
| `OFFLINE` | No connection | 10-second countdown |
| `BLOCKED` | The model refused to answer | Asks you to rephrase |
| `FAILED` | Any other error | Shows the error |

## 5. Privacy

The course list and timetable shown on screen are sent to Google to get an answer: course codes, titles, sections, times and teacher names. No student name or other personal detail is sent, because the app has none. Fasha's greeting tells the student this.

## In one sentence

Fasha turns what is on screen into a short text snapshot, sends it to the free `gemini-3.5-flash` model with strict instructions to use only that snapshot, and shows the advice. It changes nothing.
