package ui;

import ai.AdvisorClient;
import ai.AdvisorConfig;
import ai.AdvisorContextBuilder;
import ai.AdvisorException;
import ai.AdvisorMessage;
import datastructures.ArrayList;
import datastructures.HashMap;
import datastructures.HashSet;
import model.CourseCatalog;
import model.Timetable;
import model.TimetableItem;
import ui.components.CustomButton;
import ui.components.PlaceholderField;
import ui.components.RoundedPanel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

public final class AdvisorChatPanel extends JPanel {
    private final AdvisorClient client = new AdvisorClient();
    private final ArrayList<AdvisorMessage> history = new ArrayList<>();
    private final int expandedWidth;

    private final RoundedPanel drawer = new RoundedPanel(new BorderLayout(0, 10),
            UIUtils.SURFACE, 14);
    private final JTextPane chat = new JTextPane();
    private final StyledDocument document = chat.getStyledDocument();
    private final PlaceholderField input = new PlaceholderField("Ask about your courses…");
    private final CustomButton sendButton = new CustomButton("Send");
    private final CustomButton newChatButton = CustomButton.secondary("New chat");
    private final CustomButton hideButton = CustomButton.secondary("Hide");
    private final CustomButton checkAgainButton = CustomButton.secondary("Check again");
    private final JLabel status = new JLabel();
    private final Timer cooldownTimer;
    private final Timer elapsedTimer;

    private boolean expanded;
    private boolean busy;
    private int request;
    private SwingWorker<String, Void> worker;
    private long askedAt;
    private int cooldownLeft;
    private String cooldownReason = "";
    private String configProblem;
    private int thinkingStart = -1;
    private String pendingNote;

    private CourseCatalog catalog;
    private Timetable timetable = Timetable.empty();
    private HashSet<Integer> selected = new HashSet<>();
    private HashMap<TimetableItem, ArrayList<TimetableItem>> clashes = new HashMap<>();
    private int advisedIntakeId = -1;

    public AdvisorChatPanel() {
        super(new BorderLayout());
        setOpaque(false);
        setBorder(BorderFactory.createEmptyBorder(16, 0, 14, 14));
        int screenWidth = Toolkit.getDefaultToolkit().getScreenSize().width;
        expandedWidth = Math.max(330, Math.min(420, (int) (screenWidth * 0.22)));
        setPreferredSize(new Dimension(expandedWidth, 100));

        buildDrawer();
        add(drawer, BorderLayout.CENTER);

        cooldownTimer = new Timer(1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                tickCooldown();
            }
        });
        elapsedTimer = new Timer(1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                updateThinking();
            }
        });
        wire();
        appendNote("Hi, I'm Fasha! Ask me whether to drop or continue a course, which electives to"
                + " pick, or why your timetable clashes. I use the courses and timetable on"
                + " screen and only advise: you make the changes yourself.\n"
                + "Your course list and timetable (no personal details) are sent to Google"
                + " Gemini to answer.");
        checkConfig();
        setExpanded(false);
    }

    public void setContext(CourseCatalog catalog, Timetable timetable,
                           HashSet<Integer> selected,
                           HashMap<TimetableItem, ArrayList<TimetableItem>> clashes) {
        this.catalog = catalog;
        this.timetable = timetable == null ? Timetable.empty() : timetable;
        this.selected = selected == null ? new HashSet<>() : new HashSet<>(selected);
        this.clashes = clashes == null ? new HashMap<>() : clashes;
        if (catalog != null && catalog.intake().id() != advisedIntakeId) {
            if (advisedIntakeId != -1) {
                note("Now looking at intake " + catalog.intake().name() + ".");
            }
            advisedIntakeId = catalog.intake().id();
        }
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        this.expanded = expanded;
        setVisible(expanded);
        if (expanded) {
            checkConfig();
            input.requestFocusInWindow();
        }
        Container parent = getParent();
        if (parent != null) {
            parent.revalidate();
            parent.repaint();
        }
    }

    private void buildDrawer() {
        drawer.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel header = new JPanel(new BorderLayout(8, 0));
        header.setOpaque(false);
        JLabel title = new JLabel("Fasha");
        title.setFont(UIUtils.font(16, Font.BOLD));
        title.setForeground(UIUtils.TEXT);
        header.add(title, BorderLayout.CENTER);
        JPanel headerActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 4));
        headerActions.setOpaque(false);
        newChatButton.setToolTipText("Forget this conversation and start again");
        hideButton.setToolTipText("Close Fasha (the conversation is kept)");
        headerActions.add(newChatButton);
        headerActions.add(hideButton);
        header.add(headerActions, BorderLayout.EAST);
        drawer.add(header, BorderLayout.NORTH);

        chat.setEditable(false);
        chat.setBackground(UIUtils.BACKGROUND);
        chat.setForeground(UIUtils.TEXT);
        chat.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        chat.setFont(UIUtils.font(13, Font.PLAIN));
        JScrollPane scroll = new JScrollPane(chat);
        Theme.styleScrollPane(scroll);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createLineBorder(UIUtils.SURFACE_LIGHT));
        drawer.add(scroll, BorderLayout.CENTER);

        JPanel south = new JPanel(new BorderLayout(0, 8));
        south.setOpaque(false);
        JPanel inputRow = new JPanel(new BorderLayout(8, 0));
        inputRow.setOpaque(false);
        inputRow.add(input, BorderLayout.CENTER);
        inputRow.add(sendButton, BorderLayout.EAST);
        south.add(inputRow, BorderLayout.CENTER);

        JPanel statusRow = new JPanel(new BorderLayout(8, 0));
        statusRow.setOpaque(false);
        status.setFont(UIUtils.font(11, Font.PLAIN));
        status.setForeground(UIUtils.MUTED);
        statusRow.add(status, BorderLayout.CENTER);
        checkAgainButton.setToolTipText("Read .env again after adding GEMINI_API_KEY");
        JPanel checkRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        checkRow.setOpaque(false);
        checkRow.add(checkAgainButton);
        statusRow.add(checkRow, BorderLayout.SOUTH);
        south.add(statusRow, BorderLayout.SOUTH);
        drawer.add(south, BorderLayout.SOUTH);
    }

    private void wire() {
        sendButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (busy) {
                    stop();
                } else {
                    ask(input.getText());
                }
            }
        });
        input.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                ask(input.getText());
            }
        });
        newChatButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                resetConversation();
            }
        });
        hideButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                setExpanded(false);
            }
        });
        checkAgainButton.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent event) {
                checkConfig();
            }
        });
    }

    private void ask(String rawQuestion) {
        String question = rawQuestion == null ? "" : rawQuestion.strip();
        if (question.isEmpty() || !canSend()) {
            return;
        }
        if (catalog == null) {
            appendNote("Choose a session and intake year on the left first, so I can see"
                    + " your courses.");
            return;
        }
        input.setText("");
        appendMessage(true, question);
        history.add(AdvisorMessage.user(question));

        String snapshot = AdvisorContextBuilder.build(catalog, timetable, selected, clashes);
        ArrayList<AdvisorMessage> conversation = history.copy();
        int thisRequest = ++request;
        busy = true;
        askedAt = System.currentTimeMillis();
        showThinking();
        elapsedTimer.restart();
        updateControls();

        worker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() throws Exception {
                AdvisorConfig config = AdvisorConfig.load();
                return client.ask(config, snapshot, conversation);
            }

            @Override
            protected void done() {
                if (thisRequest != request) {
                    return;
                }
                finishRequest();
                try {
                    String reply = get();
                    history.add(AdvisorMessage.model(reply));
                    appendMessage(false, reply);
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    if (cause instanceof AdvisorException) {
                        failed((AdvisorException) cause);
                    } else {
                        failed(new AdvisorException(AdvisorException.Reason.FAILED,
                                "Fasha failed: " + describe(cause)));
                    }
                } catch (CancellationException ex) {
                    dropLastQuestion();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    dropLastQuestion();
                }
                flushPendingNote();
                updateControls();
            }
        };
        worker.execute();
    }

    private void stop() {
        if (!busy) {
            return;
        }
        request++;
        if (worker != null) {
            worker.cancel(true);
        }
        finishRequest();
        dropLastQuestion();
        appendNote("Stopped. The question was not answered.");
        flushPendingNote();
        updateControls();
    }

    private void finishRequest() {
        busy = false;
        worker = null;
        elapsedTimer.stop();
        hideThinking();
    }

    private void failed(AdvisorException error) {
        dropLastQuestion();
        appendError(error.getMessage());
        switch (error.reason()) {
            case NOT_CONFIGURED:
                configProblem = error.getMessage();
                break;
            case RATE_LIMITED:
                startCooldown(error.retryAfterSeconds(), "Free quota reached.");
                break;
            case OFFLINE:
                startCooldown(error.retryAfterSeconds(), "No connection.");
                break;
            default:
                break;
        }
        updateControls();
    }

    private void dropLastQuestion() {
        if (!history.isEmpty() && history.getLast().fromUser()) {
            history.removeLast();
        }
    }

    private boolean canSend() {
        return !busy && cooldownLeft == 0 && configProblem == null;
    }

    private void checkConfig() {
        AdvisorConfig config = AdvisorConfig.load();
        configProblem = config.isConfigured() ? null : config.problem();
        updateControls();
    }

    private void startCooldown(int seconds, String reason) {
        cooldownLeft = Math.max(1, seconds);
        cooldownReason = reason;
        cooldownTimer.restart();
        updateControls();
    }

    private void tickCooldown() {
        cooldownLeft = Math.max(0, cooldownLeft - 1);
        if (cooldownLeft == 0) {
            cooldownTimer.stop();
        }
        updateControls();
    }

    private void updateControls() {
        sendButton.setText(busy ? "Stop" : "Send");
        sendButton.setToolTipText(busy ? "Stop waiting for this answer" : null);
        sendButton.setEnabled(busy || canSend());
        checkAgainButton.setVisible(configProblem != null);
        Color color = UIUtils.MUTED;
        String text = null;
        if (configProblem != null) {
            text = "Fasha is off. " + configProblem;
            color = UIUtils.WARNING;
        } else if (cooldownLeft > 0) {
            text = cooldownReason + " You can ask again in " + cooldownLeft + " s.";
            color = UIUtils.WARNING;
        }
        status.setVisible(text != null);
        if (text == null) {
            return;
        }
        int wrapWidth = Math.max(200, expandedWidth - 70);
        status.setText("<html><div style='width:" + wrapWidth + "px'>" + escapeHtml(text)
                + "</div></html>");
        status.setForeground(color);
    }

    private void resetConversation() {
        if (busy) {
            request++;
            if (worker != null) {
                worker.cancel(true);
            }
            finishRequest();
        }
        history.clear();
        thinkingStart = -1;
        pendingNote = null;
        try {
            document.remove(0, document.getLength());
        } catch (BadLocationException ignored) {
        }
        appendNote("New conversation started.");
        updateControls();
    }

    private void note(String text) {
        if (busy) {
            pendingNote = pendingNote == null ? text : pendingNote + "\n" + text;
        } else {
            appendNote(text);
        }
    }

    private void flushPendingNote() {
        if (pendingNote != null) {
            appendNote(pendingNote);
            pendingNote = null;
        }
    }

    private void appendMessage(boolean fromUser, String text) {
        appendText(fromUser ? "You\n" : "Fasha\n",
                style(fromUser ? UIUtils.ACCENT : UIUtils.SUCCESS, 12, true, false));
        if (fromUser) {
            appendText(text + "\n\n", style(UIUtils.TEXT, 13, false, false));
        } else {
            appendFormatted(text);
            appendText("\n\n", style(UIUtils.TEXT, 13, false, false));
        }
        scrollToEnd();
    }

    private void appendNote(String text) {
        appendText(text + "\n\n", style(UIUtils.MUTED, 12, false, true));
        scrollToEnd();
    }

    private void appendError(String text) {
        appendText(text + "\n\n", style(new Color(252, 165, 165), 12, false, false));
        scrollToEnd();
    }

    private void appendFormatted(String text) {
        SimpleAttributeSet plain = style(UIUtils.TEXT, 13, false, false);
        SimpleAttributeSet bold = style(UIUtils.TEXT, 13, true, false);
        String[] lines = text.replace("\r", "").split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            boolean heading = false;
            String trimmed = line.stripLeading();
            if (trimmed.startsWith("* ") || trimmed.startsWith("- ")) {
                line = "  • " + trimmed.substring(2);
            } else if (trimmed.startsWith("#")) {
                line = trimmed.replaceFirst("^#+\\s*", "");
                heading = true;
            }
            String[] pieces = line.split("\\*\\*", -1);
            for (int p = 0; p < pieces.length; p++) {
                boolean strong = heading || p % 2 == 1;
                appendText(pieces[p], strong ? bold : plain);
            }
            if (i < lines.length - 1) {
                appendText("\n", plain);
            }
        }
    }

    private void showThinking() {
        thinkingStart = document.getLength();
        appendText(thinkingText(), style(UIUtils.MUTED, 12, false, true));
        scrollToEnd();
    }

    private void updateThinking() {
        if (!busy || thinkingStart < 0) {
            return;
        }
        try {
            document.remove(thinkingStart, document.getLength() - thinkingStart);
        } catch (BadLocationException ignored) {
        }
        appendText(thinkingText(), style(UIUtils.MUTED, 12, false, true));
        scrollToEnd();
    }

    private String thinkingText() {
        long seconds = (System.currentTimeMillis() - askedAt) / 1000;
        return "Fasha is thinking… (" + seconds + " s)\n\n";
    }

    private void hideThinking() {
        if (thinkingStart < 0) {
            return;
        }
        try {
            document.remove(thinkingStart, document.getLength() - thinkingStart);
        } catch (BadLocationException ignored) {
        }
        thinkingStart = -1;
    }

    private void appendText(String text, SimpleAttributeSet attributes) {
        try {
            document.insertString(document.getLength(), text, attributes);
        } catch (BadLocationException ignored) {
        }
    }

    private void scrollToEnd() {
        chat.setCaretPosition(document.getLength());
    }

    private static SimpleAttributeSet style(Color color, int size, boolean bold, boolean italic) {
        SimpleAttributeSet attributes = new SimpleAttributeSet();
        StyleConstants.setForeground(attributes, color);
        StyleConstants.setFontFamily(attributes, "Segoe UI");
        StyleConstants.setFontSize(attributes, size);
        StyleConstants.setBold(attributes, bold);
        StyleConstants.setItalic(attributes, italic);
        return attributes;
    }

    private static String escapeHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private static String describe(Throwable error) {
        if (error == null) {
            return "unknown error.";
        }
        return error.getMessage() == null ? error.getClass().getSimpleName()
                : error.getMessage();
    }
}
