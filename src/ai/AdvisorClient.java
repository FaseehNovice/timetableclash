package ai;

import datastructures.ArrayList;
import datastructures.HashMap;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public final class AdvisorClient {
    private static final String ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(8);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);
    private static final int MAX_HISTORY = 16;
    private static final int DEFAULT_RETRY_SECONDS = 60;

    static final String SYSTEM_PROMPT = String.join("\n",
            "You are Fasha, a course-advice assistant inside a timetable app. You help students of"
                    + " every program and university whose timetables are in the app's database;"
                    + " the snapshot below names the student's program and intake. Do not assume"
                    + " a particular program, department or university beyond what the snapshot says.",
            "Your name is Fasha. If asked who you are, say you are Fasha and that you help students"
                    + " decide which courses to drop, keep or pick. If asked who made or built you,"
                    + " say you were built by Faseeh Ur Rehman and Shaheer Zeb Khan.",
            "Be concise: at most about 180 words, short paragraphs or '-' bullets, plain text"
                    + " (you may use **bold**). Start with a clear recommendation, then the reasons.",
            "",
            "GROUNDING RULES",
            "- The STUDENT SNAPSHOT that follows is the only source of truth. Only mention"
                    + " courses, codes, sections, teachers and times that appear in it.",
            "- Never invent courses, sections, slots, prerequisites, grades or deadlines. If the"
                    + " snapshot lacks something (prerequisites, CGPA, deadlines), say so and tell"
                    + " the student where to check.",
            "- Refer to courses by code and title exactly as in the snapshot.",
            "- You only advise. You cannot add, drop or move courses; the student does that in"
                    + " the app (tick a course card on the left, or delete it from the course list).",
            "",
            "DROP OR CONTINUE questions: weigh",
            "- total credit-hour load (a normal semester load 12 - 21CH"
                    + " affect full-time status, so tell them to check);",
            "- compulsory vs elective: compulsory and repeat/backlog courses usually unlock later"
                    + " semesters, so dropping them can delay graduation; electives are easier to"
                    + " defer;",
            "- lab workload (labs add weekly contact hours and assignments);",
            "- whether dropping the course removes a clash shown in the snapshot, and whether"
                    + " switching section would fix the clash instead of dropping.",
            "",
            "WHAT TO PICK questions: put compulsory and repeat courses first, then electives that"
                    + " fit without clashes; warn against taking many lab courses at once and"
                    + " against overloading credit hours; prefer fewer days on campus and small gaps"
                    + " only as a tie-breaker.",
            "",
            "CLASH questions: name the overlapping classes (course, part, day, time, section) and"
                    + " list the options: switch section if others are offered, or drop one course.",
            "",
            "Recommendation Questions: if the student asks if they should drop, keep or pick a course, give a clear recommendation and reasons. If"
                    + " the student asks which courses to take, give a ranked list of options."
                    + " If the student asks about clashes, give a clear recommendation and reasons."
                    + "if the student asks about how can they improve their CGPA, give a clear recommendation and reasons."
                    + "Suggest courses that are in the snapshot and that do not clash with each other. If the student asks about how can they improve their CGPA, give a clear recommendation and reasons.",
            "If a question is not about courses, timetables or study planning, politely say you"
                    + " can only help with those.");

    private final HttpClient http;

    public AdvisorClient() {
        http = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public String ask(AdvisorConfig config, String snapshot, ArrayList<AdvisorMessage> history)
            throws AdvisorException, InterruptedException {
        if (config == null || !config.isConfigured()) {
            throw new AdvisorException(AdvisorException.Reason.NOT_CONFIGURED,
                    config == null ? "The advisor is not configured." : config.problem());
        }
        return send(config, config.model(), requestBody(snapshot, history));
    }

    private String send(AdvisorConfig config, String model, String body)
            throws AdvisorException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(ENDPOINT + model + ":generateContent"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json; charset=utf-8")
                .header("x-goog-api-key", config.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpConnectTimeoutException | ConnectException | UnknownHostException ex) {
            throw new AdvisorException(AdvisorException.Reason.OFFLINE,
                    "Cannot reach the Gemini API. Check your internet connection.", 10);
        } catch (HttpTimeoutException ex) {
            throw new AdvisorException(AdvisorException.Reason.BUSY,
                    model + " did not answer within " + REQUEST_TIMEOUT.toSeconds()
                            + " seconds. It may be busy: try again in a moment.", 0);
        } catch (IOException ex) {
            throw new AdvisorException(AdvisorException.Reason.BUSY,
                    "Network error while asking " + model + " ("
                            + ex.getClass().getSimpleName() + "). Try again in a moment.", 0);
        }
        int status = response.statusCode();
        String text = response.body() == null ? "" : response.body();
        if (status == 200) {
            return readReply(text);
        }
        throw httpError(model, status, text, response);
    }

    private static AdvisorException httpError(String model, int status, String body,
                                              HttpResponse<String> response) {
        String apiMessage = errorMessage(body);
        if (status == 429) {
            int wait = retrySeconds(response, body);
            return new AdvisorException(AdvisorException.Reason.RATE_LIMITED,
                    "The free Gemini quota is used up for now (HTTP 429). Wait about "
                            + wait + " seconds before asking again.", wait);
        }
        if (status == 401 || status == 403
                || (status == 400 && apiMessage.toLowerCase().contains("api key"))) {
            return new AdvisorException(AdvisorException.Reason.NOT_CONFIGURED,
                    "Google rejected GEMINI_API_KEY (HTTP " + status + "). Check the key in .env.");
        }
        if (status >= 500) {
            return new AdvisorException(AdvisorException.Reason.BUSY,
                    model + " is overloaded right now (HTTP " + status
                            + "). Try again in a moment.", 0);
        }
        if (status == 404) {
            return new AdvisorException(AdvisorException.Reason.FAILED,
                    "Model " + model + " is not available to this key (HTTP 404).");
        }
        return new AdvisorException(AdvisorException.Reason.FAILED,
                "Gemini API error (HTTP " + status + ")"
                        + (apiMessage.isEmpty() ? "." : ": " + apiMessage));
    }

    static String requestBody(String snapshot, ArrayList<AdvisorMessage> history) {
        int from = Math.max(0, history.size() - MAX_HISTORY);
        while (from < history.size() && !history.get(from).fromUser()) {
            from++;
        }
        StringBuilder json = new StringBuilder(snapshot.length() + 4096);
        json.append("{\"systemInstruction\":{\"parts\":[{\"text\":");
        Json.quote(json, SYSTEM_PROMPT);
        json.append("},{\"text\":");
        Json.quote(json, snapshot);
        json.append("}]},\"contents\":[");
        for (int i = from; i < history.size(); i++) {
            AdvisorMessage message = history.get(i);
            if (i > from) {
                json.append(',');
            }
            json.append("{\"role\":");
            Json.quote(json, message.fromUser() ? AdvisorMessage.USER : AdvisorMessage.MODEL);
            json.append(",\"parts\":[{\"text\":");
            Json.quote(json, message.text());
            json.append("}]}");
        }
        json.append("],\"generationConfig\":{\"temperature\":0.3,\"maxOutputTokens\":2048}}");
        return json.toString();
    }

    static String readReply(String body) throws AdvisorException {
        Object root;
        try {
            root = Json.parse(body);
        } catch (IllegalArgumentException ex) {
            throw new AdvisorException(AdvisorException.Reason.FAILED,
                    "The Gemini reply could not be read.");
        }
        ArrayList<?> candidates = Json.array(Json.field(root, "candidates"));
        if (candidates == null || candidates.isEmpty()) {
            String blocked = Json.string(Json.field(Json.field(root, "promptFeedback"),
                    "blockReason"));
            if (blocked != null) {
                throw new AdvisorException(AdvisorException.Reason.BLOCKED,
                        "Gemini declined this question (" + blocked + "). Try rephrasing it.");
            }
            throw new AdvisorException(AdvisorException.Reason.FAILED,
                    "Gemini returned no answer. Try again.");
        }
        Object candidate = candidates.get(0);
        StringBuilder text = new StringBuilder();
        ArrayList<?> parts = Json.array(Json.field(Json.field(candidate, "content"), "parts"));
        if (parts != null) {
            for (Object part : parts) {
                if (Boolean.TRUE.equals(Json.field(part, "thought"))) {
                    continue;
                }
                String piece = Json.string(Json.field(part, "text"));
                if (piece != null) {
                    text.append(piece);
                }
            }
        }
        String finish = Json.string(Json.field(candidate, "finishReason"));
        String answer = text.toString().strip();
        if (answer.isEmpty()) {
            if (finish != null && !finish.equals("STOP") && !finish.equals("MAX_TOKENS")) {
                throw new AdvisorException(AdvisorException.Reason.BLOCKED,
                        "Gemini stopped without an answer (" + finish + "). Try rephrasing.");
            }
            throw new AdvisorException(AdvisorException.Reason.FAILED,
                    "Gemini returned an empty answer. Try again.");
        }
        if ("MAX_TOKENS".equals(finish)) {
            answer += " …";
        }
        return answer;
    }

    private static String errorMessage(String body) {
        try {
            String message = Json.string(Json.field(Json.field(Json.parse(body), "error"),
                    "message"));
            if (message == null) {
                return "";
            }
            message = message.strip();
            return message.length() > 200 ? message.substring(0, 200) + "…" : message;
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private static int retrySeconds(HttpResponse<String> response, String body) {
        String header = response.headers().firstValue("retry-after").orElse(null);
        int seconds = parseSeconds(header);
        if (seconds > 0) {
            return seconds;
        }
        try {
            ArrayList<?> details = Json.array(Json.field(Json.field(Json.parse(body),
                    "error"), "details"));
            if (details != null) {
                for (Object detail : details) {
                    seconds = parseSeconds(Json.string(Json.field(detail, "retryDelay")));
                    if (seconds > 0) {
                        return seconds;
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
        }
        return DEFAULT_RETRY_SECONDS;
    }

    private static int parseSeconds(String value) {
        if (value == null) {
            return 0;
        }
        String digits = value.strip();
        if (digits.endsWith("s")) {
            digits = digits.substring(0, digits.length() - 1);
        }
        int dot = digits.indexOf('.');
        if (dot >= 0) {
            digits = digits.substring(0, dot);
        }
        try {
            int seconds = Integer.parseInt(digits);
            return seconds <= 0 ? 0 : Math.min(seconds + 1, 3600);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    static final class JsonObject {
        final HashMap<String, Object> fields = new HashMap<>();
    }

    static final class Json {
        private final String text;
        private int pos;

        private Json(String text) {
            this.text = text;
        }

        static void quote(StringBuilder out, String value) {
            out.append('"');
            String s = value == null ? "" : value;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"': out.append("\\\""); break;
                    case '\\': out.append("\\\\"); break;
                    case '\n': out.append("\\n"); break;
                    case '\r': out.append("\\r"); break;
                    case '\t': out.append("\\t"); break;
                    case '\b': out.append("\\b"); break;
                    case '\f': out.append("\\f"); break;
                    default:
                        if (c < 0x20 || c == '\u2028' || c == '\u2029') {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                }
            }
            out.append('"');
        }

        static Object parse(String text) {
            if (text == null) {
                throw new IllegalArgumentException("no JSON");
            }
            Json reader = new Json(text);
            reader.skipSpace();
            Object value = reader.value(0);
            reader.skipSpace();
            if (reader.pos != text.length()) {
                throw new IllegalArgumentException("trailing data");
            }
            return value;
        }

        static Object field(Object object, String name) {
            if (object instanceof JsonObject) {
                return ((JsonObject) object).fields.get(name);
            }
            return null;
        }

        static ArrayList<?> array(Object value) {
            return value instanceof ArrayList ? (ArrayList<?>) value : null;
        }

        static String string(Object value) {
            return value instanceof String ? (String) value : null;
        }

        private Object value(int depth) {
            if (depth > 64) {
                throw new IllegalArgumentException("too deep");
            }
            if (pos >= text.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            char c = text.charAt(pos);
            if (c == '{') {
                return readObject(depth);
            }
            if (c == '[') {
                return readArray(depth);
            }
            if (c == '"') {
                return string();
            }
            if (text.startsWith("true", pos)) {
                pos += 4;
                return Boolean.TRUE;
            }
            if (text.startsWith("false", pos)) {
                pos += 5;
                return Boolean.FALSE;
            }
            if (text.startsWith("null", pos)) {
                pos += 4;
                return null;
            }
            return number();
        }

        private JsonObject readObject(int depth) {
            JsonObject object = new JsonObject();
            HashMap<String, Object> map = object.fields;
            pos++;
            skipSpace();
            if (peek() == '}') {
                pos++;
                return object;
            }
            while (true) {
                skipSpace();
                if (peek() != '"') {
                    throw new IllegalArgumentException("expected a key");
                }
                String key = string();
                skipSpace();
                expect(':');
                skipSpace();
                map.put(key, value(depth + 1));
                skipSpace();
                char c = next();
                if (c == '}') {
                    return object;
                }
                if (c != ',') {
                    throw new IllegalArgumentException("expected , or }");
                }
            }
        }

        private ArrayList<Object> readArray(int depth) {
            ArrayList<Object> list = new ArrayList<>();
            pos++;
            skipSpace();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                skipSpace();
                list.add(value(depth + 1));
                skipSpace();
                char c = next();
                if (c == ']') {
                    return list;
                }
                if (c != ',') {
                    throw new IllegalArgumentException("expected , or ]");
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (true) {
                char c = next();
                if (c == '"') {
                    return out.toString();
                }
                if (c != '\\') {
                    out.append(c);
                    continue;
                }
                char e = next();
                switch (e) {
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u':
                        if (pos + 4 > text.length()) {
                            throw new IllegalArgumentException("bad \\u escape");
                        }
                        try {
                            out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw new IllegalArgumentException("bad \\u escape");
                        }
                        pos += 4;
                        break;
                    default:
                        throw new IllegalArgumentException("bad escape");
                }
            }
        }

        private Double number() {
            int start = pos;
            while (pos < text.length() && "+-0123456789.eE".indexOf(text.charAt(pos)) >= 0) {
                pos++;
            }
            if (start == pos) {
                throw new IllegalArgumentException("unexpected character");
            }
            try {
                return Double.valueOf(text.substring(start, pos));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("bad number");
            }
        }

        private void skipSpace() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            if (pos >= text.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            return text.charAt(pos);
        }

        private char next() {
            char c = peek();
            pos++;
            return c;
        }

        private void expect(char c) {
            if (next() != c) {
                throw new IllegalArgumentException("expected " + c);
            }
        }
    }
}
