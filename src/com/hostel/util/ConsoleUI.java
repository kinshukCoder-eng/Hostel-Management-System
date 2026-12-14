package com.hostel.util;

import com.hostel.model.AllotmentView;
import com.hostel.model.AnalyticsSummary;
import com.hostel.model.AnalyticsSummary.RoomTypeStats;
import com.hostel.model.ComplaintView;
import com.hostel.model.FeePayment;
import com.hostel.model.PendingDueView;
import com.hostel.model.Room;
import com.hostel.model.Student;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ConsoleUI {
    // ANSI color & style codes
    public static final String RESET = "\033[0m";
    public static final String DIM = "\033[2m";
    public static final String RED = "\033[31m";
    public static final String GREEN = "\033[32m";
    public static final String YELLOW = "\033[33m";
    public static final String CYAN = "\033[36m";
    public static final String BOLD_CYAN = "\033[1;36m";
    public static final String BOLD_WHITE = "\033[1;37m";
    public static final String MUTED_GRAY = "\033[90m";

    // ANSI screen & cursor control sequences
    private static final String ALT_SCREEN_ON = "\033[?1049h";
    private static final String ALT_SCREEN_OFF = "\033[?1049l";
    private static final String HIDE_CURSOR = "\033[?25l";
    private static final String SHOW_CURSOR = "\033[?25h";
    private static final String CLEAR_IN_PLACE = "\033[H\033[J";
    private static final String CLEAR_LINE = "\033[2K";

    private static final int DEFAULT_TERMINAL_WIDTH = 120;
    private static final int MAX_CELL_WIDTH = 36;
    private static final int REFERENCE_CELL_WIDTH = 24;
    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_EMAIL_LENGTH = 100;
    private static final double MAX_DECIMAL_10_2 = 99999999.99;
    private static final Pattern ANSI_PATTERN = Pattern.compile("\033\\[[;\\d]*[ -/]*[@-~]");
    private static final Pattern MODE_CON_COLUMNS = Pattern.compile("(?i)columns\\s*:\\s*(\\d+)");
    private static final Pattern FULL_NAME_PATTERN = Pattern.compile("^(?!([A-Za-z])\\1+$)[A-Za-z]+(?: [A-Za-z]+)*$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^(?!(\\d)\\1{9})[6-9]\\d{9}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^(?!.*\\.\\.)(?=[A-Za-z0-9+_.-]*[A-Za-z])[A-Za-z0-9](?:[A-Za-z0-9+_.-]*[A-Za-z0-9])?@"
                    + "(?:(?=[A-Za-z0-9-]*[A-Za-z])[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}$");
    private static final Pattern BLOCK_PATTERN = Pattern.compile("^[A-Za-z]{1,2}$");
    private static final Pattern ROOM_NUMBER_PATTERN = Pattern.compile("^(?!0+$)\\d{2,4}$");
    private static final Pattern TWO_DECIMAL_PATTERN = Pattern.compile("^(?:\\d+(?:\\.\\d{1,2})?|\\.\\d{1,2})$");
    private static final Pattern BILLING_MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final AtomicBoolean altBufferActive = new AtomicBoolean(false);
    private static final AtomicBoolean shutdownHookRegistered = new AtomicBoolean(false);
    private static final Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8);

    public static class FormField {
        private final String label;
        private final BiFunction<String, String[], String> validator;

        public FormField(String label, Function<String, String> validator) {
            this.label = label;
            this.validator = validator != null ? (input, prev) -> validator.apply(input) : null;
        }

        public FormField(String label, BiFunction<String, String[], String> validator) {
            this.label = label;
            this.validator = validator;
        }

        public String getLabel() {
            return label;
        }

        public String validate(String input, String[] previousValues) {
            return validator != null ? validator.apply(input, previousValues) : null;
        }
    }

    /**
     * Configures Windows CMD for UTF-8 (chcp 65001), enables the Alternate Screen
     * Buffer
     * for flicker-free in-place rendering, and registers a JVM shutdown hook to
     * restore
     * the terminal cleanly on exit or Ctrl+C.
     */
    public static void setupConsole() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            try {
                new ProcessBuilder("cmd", "/c", "chcp 65001 > nul")
                        .inheritIO()
                        .start()
                        .waitFor();
            } catch (Exception ignored) {
                // Fall back gracefully if console code page cannot be changed
            }
            System.setOut(new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8));
        }

        if (shutdownHookRegistered.compareAndSet(false, true)) {
            Runtime.getRuntime().addShutdownHook(new Thread(ConsoleUI::restoreConsole, "console-ui-cleanup"));
        }

        if (altBufferActive.compareAndSet(false, true)) {
            writeOut(ALT_SCREEN_ON + HIDE_CURSOR + CLEAR_IN_PLACE);
        } else {
            writeOut(CLEAR_IN_PLACE + HIDE_CURSOR);
        }
    }

    public static void restoreConsole() {
        if (altBufferActive.compareAndSet(true, false)) {
            writeOut(ALT_SCREEN_OFF + SHOW_CURSOR + RESET);
        }
    }

    private static void writeOut(CharSequence text) {
        System.out.print(text);
        System.out.flush();
    }

    private static void appendBoxBorder(
            StringBuilder sb, String pad, char left, char fill, char right, int innerWidth) {
        sb.append(pad).append(CYAN).append(left).append(String.valueOf(fill).repeat(innerWidth))
                .append(right).append(RESET).append('\n');
    }

    private static void appendBoxRow(StringBuilder sb, String pad, char edge, String content) {
        sb.append(pad).append(CYAN).append(edge).append(RESET)
                .append(content)
                .append(CYAN).append(edge).append(RESET).append('\n');
    }

    /**
     * Dynamically detects the live terminal width on every render using 'mode con'
     * on Windows
     * (with inherited console stdin), falling back to the COLUMNS environment
     * variable and
     * finally 120 columns if detection fails.
     */
    public static int getTerminalWidth() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            try {
                Process process = new ProcessBuilder("cmd", "/c", "mode con")
                        .redirectInput(ProcessBuilder.Redirect.INHERIT)
                        .redirectErrorStream(true)
                        .start();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        Matcher matcher = MODE_CON_COLUMNS.matcher(line);
                        if (matcher.find()) {
                            int cols = Integer.parseInt(matcher.group(1));
                            if (cols >= 40) {
                                return cols;
                            }
                        }
                    }
                }
                process.waitFor();
            } catch (Exception ignored) {
                // Fall through to COLUMNS env var / default width
            }
        }

        String colsEnv = System.getenv("COLUMNS");
        if (colsEnv != null) {
            try {
                int cols = Integer.parseInt(colsEnv.trim());
                if (cols >= 40) {
                    return cols;
                }
            } catch (NumberFormatException ignored) {
                // Fall back to default width
            }
        }
        return DEFAULT_TERMINAL_WIDTH;
    }

    private static int leftPaddingLength(int contentWidth, int terminalWidth) {
        return Math.max(0, (terminalWidth - contentWidth) / 2);
    }

    private static String stripAnsi(String text) {
        return text == null ? "" : ANSI_PATTERN.matcher(text).replaceAll("");
    }

    private static int visibleLength(String text) {
        return stripAnsi(text).length();
    }

    private static String truncatePlain(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (text.length() <= maxWidth) {
            return text;
        }
        if (maxWidth <= 3) {
            return text.substring(0, Math.max(0, maxWidth));
        }
        return text.substring(0, maxWidth - 3) + "...";
    }

    private static String padRightVisible(String text, int width) {
        int len = visibleLength(text);
        if (len >= width) {
            return text;
        }
        return text + " ".repeat(width - len);
    }

    private static String centerVisible(String text, int width) {
        int len = visibleLength(text);
        if (len >= width) {
            return text;
        }
        int left = (width - len) / 2;
        int right = width - len - left;
        return " ".repeat(left) + text + " ".repeat(right);
    }

    /**
     * Builds the styled Live Stats Banner string for the main menu.
     */
    public static String formatStatsBanner(
            int totalRooms, int availableBeds, int allottedStudents, int openComplaints) {
        String bedsColor = availableBeds == 0 ? RED : (availableBeds <= 2 ? YELLOW : GREEN);
        String complaintsColor = openComplaints > 0 ? YELLOW : GREEN;
        return BOLD_WHITE + "Rooms: " + BOLD_CYAN + totalRooms + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Available Beds: " + bedsColor + availableBeds + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Allotted: " + GREEN + allottedStudents + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Open Complaints: " + complaintsColor + openComplaints + RESET;
    }

    /**
     * Displays a centered double-line main menu box with a live stats banner
     * and reads a validated numeric choice inside the box.
     */
    public static int showMenu(String title, String statsBanner, String[] options, int minOption, int maxOption) {
        int termWidth = getTerminalWidth();
        int statsLen = statsBanner != null ? visibleLength(statsBanner) : 0;
        int boxWidth = Math.max(76, Math.max(visibleLength(title), statsLen) + 8);
        int innerWidth = boxWidth - 2;
        int padLen = leftPaddingLength(boxWidth, termWidth);
        String pad = " ".repeat(padLen);

        String promptLabel = "Choose an option (" + minOption + "-" + maxOption + "): ";
        int inputWidth = innerWidth - 3 - promptLabel.length() - 2;
        int inputStartCol = padLen + 4 + promptLabel.length() + 1;

        StringBuilder sb = new StringBuilder(1024);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        appendBoxBorder(sb, pad, '╔', '═', '╗', innerWidth);
        appendBoxRow(sb, pad, '║', centerVisible(BOLD_CYAN + title + RESET, innerWidth));

        if (statsBanner != null && !statsBanner.isBlank()) {
            appendBoxBorder(sb, pad, '╠', '═', '╣', innerWidth);
            appendBoxRow(sb, pad, '║', centerVisible(statsBanner, innerWidth));
        }

        appendBoxBorder(sb, pad, '╠', '═', '╣', innerWidth);
        appendBoxRow(sb, pad, '║', " ".repeat(innerWidth));

        for (String option : options) {
            appendBoxRow(sb, pad, '║', padRightVisible("   " + styleMenuOption(option), innerWidth));
        }

        appendBoxRow(sb, pad, '║', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '╠', '═', '╣', innerWidth);
        sb.append(buildMenuPromptLine(pad, innerWidth, promptLabel, "", inputWidth)).append('\n');
        appendBoxBorder(sb, pad, '╚', '═', '╝', innerWidth);

        writeOut(sb);

        final int rowsUp = 2; // errorRow -> bottomBorder (1) -> promptRow (2)
        while (true) {
            writeOut("\033[" + rowsUp + "A\033[" + inputStartCol + "G" + SHOW_CURSOR);

            String raw = scanner.nextLine().trim();

            String error = null;
            int choice = -1;
            try {
                choice = Integer.parseInt(raw);
                if (choice < minOption || choice > maxOption) {
                    error = "Please enter a number between " + minOption + " and " + maxOption + ".";
                }
            } catch (NumberFormatException e) {
                error = "Invalid choice. Please enter a valid number.";
            }

            StringBuilder update = new StringBuilder(256);
            update.append(HIDE_CURSOR).append("\033[1A\033[1G").append(CLEAR_LINE);
            if (error == null) {
                update.append(buildMenuPromptLine(pad, innerWidth, promptLabel, String.valueOf(choice), inputWidth));
                update.append("\033[").append(rowsUp).append("B\033[1G").append(CLEAR_LINE);
                writeOut(update);
                return choice;
            } else {
                update.append(buildMenuPromptLine(pad, innerWidth, promptLabel, "", inputWidth));
                update.append("\033[").append(rowsUp).append("B\033[1G").append(CLEAR_LINE);
                String errText = RED + "✗ " + error + RESET;
                int errPad = leftPaddingLength(visibleLength(errText), termWidth);
                update.append(" ".repeat(errPad)).append(errText).append("\033[1G");
                writeOut(update);
            }
        }
    }

    private static String styleMenuOption(String option) {
        int dotIdx = option.indexOf('.');
        if (dotIdx > 0 && dotIdx <= 2) {
            String num = option.substring(0, dotIdx + 1);
            String rest = option.substring(dotIdx + 1);
            String color = num.startsWith("0") ? YELLOW : BOLD_CYAN;
            return color + num + RESET + rest;
        }
        return option;
    }

    private static String buildMenuPromptLine(String pad, int innerWidth, String promptLabel, String value,
            int inputWidth) {
        String displayVal = truncatePlain(value, Math.max(1, inputWidth));
        String content = "   " + BOLD_WHITE + promptLabel + RESET + CYAN + displayVal + RESET;
        return pad + CYAN + "║" + RESET + padRightVisible(content, innerWidth) + CYAN + "║" + RESET;
    }

    /**
     * Draws an interactive single-line boxed form first in a single flush, then
     * uses
     * ANSI cursor positioning to read and validate each field inline inside the
     * box.
     * Typing '0' at any field cancels the form and returns null.
     */
    public static String[] showForm(String title, List<FormField> fields) {
        return showForm(title, fields, null, 0);
    }

    private enum FieldState {
        PENDING, ACTIVE, DONE, ERROR
    }

    private static String[] showForm(
            String title, List<FormField> fields, String referenceHeader, int preferredBoxWidth) {
        int termWidth = getTerminalWidth();

        int labelWidth = 0;
        for (FormField field : fields) {
            labelWidth = Math.max(labelWidth, field.getLabel().length());
        }

        String cancelHint = MUTED_GRAY + "Press " + YELLOW + "0" + MUTED_GRAY + " at any field to cancel" + RESET;
        int desiredWidth = Math.max(68, Math.max(labelWidth + 34, visibleLength(cancelHint) + 10));
        int boxWidth;
        if (preferredBoxWidth > 0) {
            boxWidth = Math.min(termWidth - 4, Math.max(preferredBoxWidth, labelWidth + 44));
        } else {
            boxWidth = Math.min(desiredWidth, Math.max(62, termWidth - 4));
            if (boxWidth < labelWidth + 22) {
                boxWidth = labelWidth + 22;
            }
        }
        boxWidth = Math.max(boxWidth, labelWidth + 22);

        int innerWidth = boxWidth - 2;
        int inputWidth = innerWidth - labelWidth - 9;
        int padLen = leftPaddingLength(boxWidth, termWidth);
        String pad = " ".repeat(padLen);
        int inputStartCol = padLen + labelWidth + 9; // 1-based ANSI column after "│ ▸ <label> : "

        StringBuilder sb = new StringBuilder(referenceHeader != null ? referenceHeader.length() + 1024 : 1024);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        if (referenceHeader != null && !referenceHeader.isEmpty()) {
            sb.append(referenceHeader);
            if (!referenceHeader.endsWith("\n")) {
                sb.append('\n');
            }
            sb.append('\n');
        }
        appendBoxBorder(sb, pad, '╭', '─', '╮', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + title + RESET, innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));

        for (FormField field : fields) {
            sb.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, "", inputWidth,
                    FieldState.PENDING)).append('\n');
        }

        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(cancelHint, innerWidth));
        appendBoxBorder(sb, pad, '╰', '─', '╯', innerWidth);

        writeOut(sb);

        String[] values = new String[fields.size()];
        int n = fields.size();

        for (int i = 0; i < n; i++) {
            FormField field = fields.get(i);
            // Distance up from errorRow: bottomBorder(1) + footerHint(2) + footerDivider(3)
            // + bottomPad(4) + field(5)
            int rowsUp = 5 + (n - 1 - i);

            while (true) {
                StringBuilder prompt = new StringBuilder(256);
                prompt.append(HIDE_CURSOR)
                        .append("\033[").append(rowsUp).append("A\033[1G").append(CLEAR_LINE)
                        .append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, "", inputWidth,
                                FieldState.ACTIVE))
                        .append("\033[").append(inputStartCol).append("G")
                        .append(SHOW_CURSOR);
                writeOut(prompt);

                String raw = scanner.nextLine().trim();

                if ("0".equals(raw)) {
                    writeOut(HIDE_CURSOR);
                    return null;
                }

                String error = field.validate(raw, values);

                StringBuilder update = new StringBuilder(256);
                update.append(HIDE_CURSOR).append("\033[1A\033[1G").append(CLEAR_LINE);

                if (error == null) {
                    String shown = raw.isEmpty() ? "(unchanged)" : raw;
                    update.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, shown, inputWidth,
                            FieldState.DONE));
                    update.append("\033[").append(rowsUp).append("B\033[1G").append(CLEAR_LINE);
                    writeOut(update);
                    values[i] = raw;
                    break;
                } else {
                    update.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, "", inputWidth,
                            FieldState.ERROR));
                    update.append("\033[").append(rowsUp).append("B\033[1G").append(CLEAR_LINE);
                    String errText = RED + "✗ " + error + RESET;
                    int errPad = leftPaddingLength(visibleLength(errText), termWidth);
                    update.append(" ".repeat(errPad)).append(errText).append("\033[1G");
                    writeOut(update);
                }
            }
        }

        System.out.println();
        return values;
    }

    /**
     * Renders equal-height Available Students (Unallotted) and Available Rooms
     * tables side-by-side
     * above the interactive allotment form, with the form box stretched to match
     * their exact combined width.
     * Falls back to a matched-width vertical stack on narrow terminals.
     */
    public static String[] showAllotmentForm(
            String title, List<Student> students, List<Room> rooms, List<FormField> fields) {
        int termWidth = getTerminalWidth();
        String referenceHeader = buildAllotmentReferenceHeader(students, rooms, termWidth);
        return showForm(title, fields, referenceHeader, measureReferenceWidth(referenceHeader));
    }

    public static String[] showTransferForm(
            String title, List<AllotmentView> allotments, List<Room> availableRooms, List<FormField> fields) {
        int termWidth = getTerminalWidth();
        String[] leftHeaders = { "Student ID", "Student Name", "Current Room" };
        List<String[]> leftRows = new ArrayList<>();
        for (AllotmentView a : allotments) {
            leftRows.add(new String[] {
                    String.valueOf(a.studentId()),
                    a.studentName(),
                    BOLD_CYAN + a.roomNumber() + RESET + MUTED_GRAY + " (" + a.roomType() + ")" + RESET
            });
        }
        String referenceHeader = buildDualTableHeader(
                "CURRENTLY ALLOTTED STUDENTS", leftHeaders, leftRows,
                "AVAILABLE TARGET ROOMS", roomRefHeaders(), buildRoomRefRows(availableRooms),
                termWidth);
        return showForm(title, fields, referenceHeader, measureReferenceWidth(referenceHeader));
    }

    public static String[] showFormWithReferenceTable(
            String formTitle, String refTitle, String[] refHeaders, List<String[]> refRows, List<FormField> fields) {
        return showFormWithReferenceTable(formTitle, refTitle, refHeaders, refRows, null, fields);
    }

    public static String[] showFormWithReferenceTable(
            String formTitle, String refTitle, String[] refHeaders, List<String[]> refRows,
            String hintLine, List<FormField> fields) {
        int termWidth = getTerminalWidth();
        List<String> lines = buildTableLines(refTitle, refHeaders, refRows, MAX_CELL_WIDTH, 0);
        int tableWidth = visibleLength(lines.get(0));
        String pad = " ".repeat(leftPaddingLength(tableWidth, termWidth));
        StringBuilder sb = new StringBuilder(1024);
        for (String line : lines) {
            sb.append(pad).append(line).append('\n');
        }
        if (hintLine != null && !hintLine.isBlank()) {
            sb.append('\n');
            sb.append(" ".repeat(leftPaddingLength(visibleLength(hintLine), termWidth)))
                    .append(hintLine).append('\n');
        }
        return showForm(formTitle, fields, sb.toString(), tableWidth);
    }

    private static int measureReferenceWidth(String referenceHeader) {
        if (referenceHeader == null || referenceHeader.isEmpty()) {
            return 0;
        }
        int maxWidth = 0;
        for (String line : referenceHeader.split("\n")) {
            String trimmed = line.stripLeading();
            if (!trimmed.isEmpty()) {
                maxWidth = Math.max(maxWidth, visibleLength(trimmed));
            }
        }
        return maxWidth;
    }

    private static String[] roomRefHeaders() {
        return new String[] { "ID", "Room No", "Type", "Occupancy", "Rent" };
    }

    private static List<String[]> buildRoomRefRows(List<Room> rooms) {
        List<String[]> rows = new ArrayList<>();
        for (Room room : rooms) {
            rows.add(new String[] {
                    String.valueOf(room.getRoomId()),
                    BOLD_WHITE + room.getRoomNumber() + RESET,
                    styleRoomType(room.getRoomType()),
                    formatOccupancy(room),
                    GREEN + String.format("₹%,.2f", room.getMonthlyRent()) + RESET
            });
        }
        return rows;
    }

    public static String buildAllotmentReferenceHeader(
            List<Student> students, List<Room> rooms, int termWidth) {
        String[] studentHeaders = { "ID", "Full Name", "Phone" };
        List<String[]> studentRows = new ArrayList<>();
        for (Student student : students) {
            studentRows.add(new String[] {
                    String.valueOf(student.getStudentId()),
                    student.getFullName(),
                    student.getPhone()
            });
        }
        return buildDualTableHeader(
                "AVAILABLE STUDENTS (UNALLOTTED)", studentHeaders, studentRows,
                "AVAILABLE ROOMS", roomRefHeaders(), buildRoomRefRows(rooms),
                termWidth);
    }

    private static String buildDualTableHeader(
            String leftTitle, String[] leftHeaders, List<String[]> leftRows,
            String rightTitle, String[] rightHeaders, List<String[]> rightRows,
            int termWidth) {
        List<String> probeLeft = buildTableLines(leftTitle, leftHeaders, leftRows, REFERENCE_CELL_WIDTH, 0);
        List<String> probeRight = buildTableLines(rightTitle, rightHeaders, rightRows, REFERENCE_CELL_WIDTH, 0);

        int leftWidth = visibleLength(probeLeft.get(0));
        int rightWidth = visibleLength(probeRight.get(0));
        int gap = 2;

        StringBuilder sb = new StringBuilder(2048);
        if (leftWidth + gap + rightWidth <= termWidth - 2) {
            int maxDataRows = Math.max(leftRows.size(), rightRows.size());
            List<String[]> paddedLeft = padRowsToSize(leftRows, leftHeaders.length, maxDataRows);
            List<String[]> paddedRight = padRowsToSize(rightRows, rightHeaders.length, maxDataRows);

            List<String> leftLines = buildTableLines(leftTitle, leftHeaders, paddedLeft, REFERENCE_CELL_WIDTH, 0);
            List<String> rightLines = buildTableLines(rightTitle, rightHeaders, paddedRight, REFERENCE_CELL_WIDTH, 0);

            int combinedWidth = leftWidth + gap + rightWidth;
            String pad = " ".repeat(leftPaddingLength(combinedWidth, termWidth));
            String spacer = " ".repeat(gap);

            for (int r = 0; r < leftLines.size(); r++) {
                sb.append(pad).append(leftLines.get(r)).append(spacer).append(rightLines.get(r)).append('\n');
            }
        } else {
            int targetWidth = Math.max(leftWidth, rightWidth);
            List<String> leftLines = buildTableLines(leftTitle, leftHeaders, leftRows, REFERENCE_CELL_WIDTH,
                    targetWidth);
            List<String> rightLines = buildTableLines(rightTitle, rightHeaders, rightRows, REFERENCE_CELL_WIDTH,
                    targetWidth);

            String pad = " ".repeat(leftPaddingLength(targetWidth, termWidth));
            for (String line : leftLines) {
                sb.append(pad).append(line).append('\n');
            }
            sb.append('\n');
            for (String line : rightLines) {
                sb.append(pad).append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static List<String[]> padRowsToSize(List<String[]> source, int colCount, int targetSize) {
        List<String[]> copy = new ArrayList<>(source);
        while (copy.size() < targetSize) {
            String[] blank = new String[colCount];
            java.util.Arrays.fill(blank, "");
            copy.add(blank);
        }
        return copy;
    }

    private static List<String> buildTableLines(
            String title, String[] headers, List<String[]> rows, int maxCellWidth, int minTableWidth) {
        int colCount = headers.length;
        int[] colWidths = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            colWidths[c] = visibleLength(headers[c]);
        }

        for (String[] row : rows) {
            for (int c = 0; c < colCount && c < row.length; c++) {
                int cellLen = visibleLength(row[c]);
                colWidths[c] = Math.min(maxCellWidth, Math.max(colWidths[c], cellLen));
            }
        }

        int tableWidth = 1;
        for (int w : colWidths) {
            tableWidth += w + 3;
        }

        int requiredWidth = Math.max(visibleLength(title) + 6, minTableWidth);
        if (tableWidth < requiredWidth) {
            colWidths[colCount - 1] += (requiredWidth - tableWidth);
            tableWidth = requiredWidth;
        }

        int innerWidth = tableWidth - 2;
        List<String> lines = new ArrayList<>(rows.size() + 6);
        lines.add(CYAN + "╭" + "─".repeat(innerWidth) + "╮" + RESET);
        lines.add(CYAN + "│" + RESET + centerVisible(BOLD_CYAN + title + RESET, innerWidth) + CYAN + "│" + RESET);
        lines.add(CYAN + "├" + buildInnerHorizontal('┬', colWidths) + "┤" + RESET);

        StringBuilder headerLine = new StringBuilder();
        headerLine.append(CYAN).append('│').append(RESET);
        for (int c = 0; c < colCount; c++) {
            headerLine.append(' ')
                    .append(BOLD_CYAN)
                    .append(padRightVisible(headers[c], colWidths[c]))
                    .append(RESET)
                    .append(' ')
                    .append(CYAN).append('│').append(RESET);
        }
        lines.add(headerLine.toString());
        lines.add(CYAN + "├" + buildInnerHorizontal('┼', colWidths) + "┤" + RESET);

        for (String[] row : rows) {
            StringBuilder rowLine = new StringBuilder();
            rowLine.append(CYAN).append('│').append(RESET);
            for (int c = 0; c < colCount; c++) {
                String rawCell = c < row.length && row[c] != null ? row[c] : "";
                rowLine.append(' ')
                        .append(formatCell(rawCell, colWidths[c]))
                        .append(' ')
                        .append(CYAN).append('│').append(RESET);
            }
            lines.add(rowLine.toString());
        }

        lines.add(CYAN + "╰" + buildInnerHorizontal('┴', colWidths) + "╯" + RESET);
        return lines;
    }

    private static String buildInnerHorizontal(char mid, int[] colWidths) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < colWidths.length; i++) {
            sb.append("─".repeat(colWidths[i] + 2));
            if (i < colWidths.length - 1) {
                sb.append(mid);
            }
        }
        return sb.toString();
    }

    private static String buildFormFieldLine(
            String pad, int innerWidth, String label, int labelWidth, String value, int inputWidth, FieldState state) {
        String paddedLabel = padRightVisible(label, labelWidth);
        String displayVal = truncatePlain(value, Math.max(1, inputWidth));
        String icon = switch (state) {
            case ACTIVE -> BOLD_CYAN + "▸" + RESET;
            case DONE -> GREEN + "✓" + RESET;
            case ERROR -> RED + "✗" + RESET;
            case PENDING -> MUTED_GRAY + "•" + RESET;
        };
        String labelColor = switch (state) {
            case ACTIVE -> BOLD_CYAN;
            case ERROR -> RED;
            default -> BOLD_WHITE;
        };
        String valueColor = "(unchanged)".equals(value) ? MUTED_GRAY : CYAN;
        String content = "  " + icon + " " + labelColor + paddedLabel + RESET
                + MUTED_GRAY + " : " + RESET + valueColor + displayVal + RESET;
        return pad + CYAN + "│" + RESET + padRightVisible(content, innerWidth) + CYAN + "│" + RESET;
    }

    private static String styleRoomType(String roomType) {
        if (roomType == null) {
            return "";
        }
        return switch (roomType.toUpperCase()) {
            case "SINGLE" -> CYAN + roomType + RESET;
            case "DOUBLE" -> BOLD_WHITE + roomType + RESET;
            case "TRIPLE" -> YELLOW + roomType + RESET;
            default -> roomType;
        };
    }

    /**
     * Renders a centered bordered table of Room records with color-coded visual
     * occupancy bars
     * and current occupants.
     */
    public static void printRoomsTable(String title, List<Room> rooms, String emptyMessage) {
        String[] headers = { "ID", "Room No", "Type", "Occupancy", "Occupants", "Monthly Rent" };
        List<String[]> rows = new ArrayList<>();
        for (Room room : rooms) {
            String rawOccupants = room.getOccupants();
            String occupantsDisplay = "None".equals(rawOccupants)
                    ? MUTED_GRAY + "None" + RESET
                    : rawOccupants;

            rows.add(new String[] {
                    String.valueOf(room.getRoomId()),
                    BOLD_WHITE + room.getRoomNumber() + RESET,
                    styleRoomType(room.getRoomType()),
                    formatOccupancy(room),
                    occupantsDisplay,
                    GREEN + String.format("₹%,.2f", room.getMonthlyRent()) + RESET
            });
        }
        printTable(title, headers, rows, emptyMessage);
    }

    private static String formatOccupancy(Room room) {
        int capacity = Math.max(0, room.getCapacity());
        int occupied = Math.max(0, Math.min(capacity, room.getOccupiedBeds()));
        return buildOccupancyBar(occupied, capacity);
    }

    private static String buildOccupancyBar(int occupied, int capacity) {
        int barSlots = Math.min(capacity, 10);
        int filledSlots = capacity == 0 ? 0 : (int) Math.round((double) occupied * barSlots / capacity);
        filledSlots = Math.max(0, Math.min(barSlots, filledSlots));
        int emptySlots = barSlots - filledSlots;
        int vacant = capacity - occupied;

        String bar = "[" + "█".repeat(filledSlots) + "░".repeat(emptySlots) + "]";
        String paddedBar = padRightVisible(bar, Math.max(5, barSlots + 2));
        if (vacant <= 0) {
            return RED + paddedBar + " FULL" + RESET;
        } else if (vacant == 1) {
            return YELLOW + paddedBar + " " + occupied + "/" + capacity + RESET;
        } else {
            return GREEN + paddedBar + " " + occupied + "/" + capacity + RESET;
        }
    }

    /**
     * Renders a centered bordered table of Student records including each student's
     * allotted room.
     */
    public static void printStudentsTable(
            String title, List<Student> students, Map<Integer, String> studentRooms, String emptyMessage) {
        String[] headers = { "ID", "Full Name", "Room", "Phone", "Email", "Guardian Phone", "Join Date", "Status" };
        List<String[]> rows = new ArrayList<>();
        for (Student student : students) {
            String rawStatus = student.getStatus() != null ? student.getStatus() : "-";
            String status;
            if ("ACTIVE".equalsIgnoreCase(rawStatus)) {
                status = GREEN + rawStatus + RESET;
            } else if ("LEFT".equalsIgnoreCase(rawStatus)) {
                status = RED + rawStatus + RESET;
            } else {
                status = YELLOW + rawStatus + RESET;
            }

            String roomNo = studentRooms != null ? studentRooms.get(student.getStudentId()) : null;
            String roomDisplay = (roomNo != null && !roomNo.isBlank())
                    ? BOLD_CYAN + roomNo + RESET
                    : DIM + "Unallotted" + RESET;

            rows.add(new String[] {
                    String.valueOf(student.getStudentId()),
                    student.getFullName(),
                    roomDisplay,
                    student.getPhone(),
                    student.getEmail() != null && !student.getEmail().isBlank() ? student.getEmail() : "-",
                    student.getGuardianPhone(),
                    student.getJoinDate() != null ? student.getJoinDate().toString() : "-",
                    status
            });
        }
        printTable(title, headers, rows, emptyMessage);
    }

    /**
     * Renders a centered bordered table of active room allotments.
     */
    public static void printAllotmentsTable(String title, List<AllotmentView> allotments, String emptyMessage) {
        String[] headers = { "Allotment ID", "Student ID", "Student Name", "Room No", "Room Type", "Allotted Date" };
        List<String[]> rows = new ArrayList<>();
        for (AllotmentView allotment : allotments) {
            rows.add(new String[] {
                    String.valueOf(allotment.allotmentId()),
                    String.valueOf(allotment.studentId()),
                    allotment.studentName(),
                    BOLD_CYAN + allotment.roomNumber() + RESET,
                    allotment.roomType(),
                    allotment.allottedDate() != null ? allotment.allottedDate().toString() : "-"
            });
        }
        printTable(title, headers, rows, emptyMessage);
    }

    public static void printTable(String title, String[] headers, List<String[]> rows, String emptyMessage) {
        if (rows == null || rows.isEmpty()) {
            printMessageBox(title, emptyMessage, YELLOW);
            return;
        }

        List<String> lines = buildTableLines(title, headers, rows, MAX_CELL_WIDTH, 0);
        int tableWidth = visibleLength(lines.get(0));
        int termWidth = getTerminalWidth();
        String pad = " ".repeat(leftPaddingLength(tableWidth, termWidth));

        StringBuilder sb = new StringBuilder(2048);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        for (String line : lines) {
            sb.append(pad).append(line).append('\n');
        }

        String countText = MUTED_GRAY + "• Total records: " + BOLD_WHITE + rows.size() + MUTED_GRAY + " •" + RESET;
        sb.append(" ".repeat(leftPaddingLength(visibleLength(countText), termWidth))).append(countText).append("\n\n");

        writeOut(sb);
    }

    private static String formatCell(String cell, int width) {
        if (visibleLength(cell) <= width) {
            return padRightVisible(cell, width);
        }
        String plain = stripAnsi(cell);
        return padRightVisible(truncatePlain(plain, width), width);
    }

    /**
     * Renders a centered rounded bordered message box in a single flush.
     */
    public static void printMessageBox(String title, String message, String color) {
        int termWidth = getTerminalWidth();
        int boxWidth = Math.max(52, Math.max(visibleLength(title), visibleLength(message)) + 8);
        int innerWidth = boxWidth - 2;
        String pad = " ".repeat(leftPaddingLength(boxWidth, termWidth));

        StringBuilder sb = new StringBuilder(512);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        appendBoxBorder(sb, pad, '╭', '─', '╮', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + title + RESET, innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxRow(sb, pad, '│', centerVisible(color + message + RESET, innerWidth));
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '╰', '─', '╯', innerWidth);
        sb.append('\n');

        writeOut(sb);
    }

    /**
     * Prints a centered green success message.
     */
    public static void printSuccess(String message) {
        printCenteredLine(GREEN + "✓ " + message + RESET);
    }

    /**
     * Prints a centered red error message.
     */
    public static void printError(String message) {
        printCenteredLine(RED + "✗ " + message + RESET);
    }

    /**
     * Prints a single centered line.
     */
    public static void printCenteredLine(String text) {
        int termWidth = getTerminalWidth();
        String pad = " ".repeat(leftPaddingLength(visibleLength(text), termWidth));
        System.out.println(pad + text);
        System.out.flush();
    }

    /**
     * Pauses execution until the user presses Enter.
     */
    public static void waitForEnter() {
        int termWidth = getTerminalWidth();
        String prompt = YELLOW + "Press Enter to return to the main menu..." + RESET;
        String pad = " ".repeat(leftPaddingLength(visibleLength(prompt), termWidth));
        writeOut("\n" + pad + prompt + HIDE_CURSOR);
        scanner.nextLine();
    }

    // --- Reusable Form Field Validators ---

    public static Function<String, String> positiveInt(String fieldName) {
        return input -> {
            try {
                int val = Integer.parseInt(input);
                if (val <= 0) {
                    return fieldName + " must be a positive number.";
                }
                return null;
            } catch (NumberFormatException e) {
                return "Invalid " + fieldName.toLowerCase() + ". Enter a valid integer.";
            }
        };
    }

    public static Function<String, String> positiveDouble(String fieldName) {
        return input -> {
            if (input == null || input.isEmpty()) {
                return "Invalid " + fieldName.toLowerCase() + ". Enter a valid numeric amount.";
            }
            try {
                double val = Double.parseDouble(input);
                if (!Double.isFinite(val)) {
                    return "Invalid " + fieldName.toLowerCase() + ". Enter a valid numeric amount.";
                }
                if (val <= 0) {
                    return fieldName + " must be greater than 0.";
                }
                if (!TWO_DECIMAL_PATTERN.matcher(input).matches()) {
                    return fieldName + " must be a standard number with at most 2 decimal places.";
                }
                if (val > MAX_DECIMAL_10_2) {
                    return fieldName + " must not exceed 99999999.99.";
                }
                return null;
            } catch (NumberFormatException e) {
                return "Invalid " + fieldName.toLowerCase() + ". Enter a valid numeric amount.";
            }
        };
    }

    private static Function<String, String> regexValidator(Pattern pattern, String errorMessage) {
        return input -> (input == null || !pattern.matcher(input).matches()) ? errorMessage : null;
    }

    public static Function<String, String> fullNameValidator() {
        return input -> {
            if (input == null || input.length() < 2 || !FULL_NAME_PATTERN.matcher(input).matches()) {
                return "Full Name must be at least 2 letters (single spaces between words, letters only).";
            }
            if (input.length() > MAX_NAME_LENGTH) {
                return "Full Name must not exceed 100 characters.";
            }
            return null;
        };
    }

    public static Function<String, String> phoneValidator(String fieldName) {
        return regexValidator(
                PHONE_PATTERN,
                fieldName + " must be a valid 10-digit mobile number starting with 6-9.");
    }

    public static BiFunction<String, String[], String> guardianPhoneValidator(int studentPhoneFieldIndex) {
        Function<String, String> phoneCheck = phoneValidator("Guardian Phone");
        return (input, previousValues) -> {
            String err = phoneCheck.apply(input);
            if (err != null) {
                return err;
            }
            if (previousValues != null
                    && studentPhoneFieldIndex >= 0
                    && studentPhoneFieldIndex < previousValues.length
                    && input.equals(previousValues[studentPhoneFieldIndex])) {
                return "Guardian Phone cannot be the same as Student Phone.";
            }
            return null;
        };
    }

    public static Function<String, String> emailValidator() {
        return input -> {
            if (input == null || input.isEmpty()) {
                return "Enter a valid email address (e.g., user@example.com).";
            }
            if (input.length() > MAX_EMAIL_LENGTH) {
                return "Email must not exceed 100 characters.";
            }
            if (!EMAIL_PATTERN.matcher(input).matches()) {
                return "Enter a valid email address (e.g., user@example.com).";
            }
            int atIdx = input.indexOf('@');
            if (atIdx > 64) {
                return "Email username before '@' must not exceed 64 characters.";
            }
            String[] domainLabels = input.substring(atIdx + 1).split("\\.");
            for (String label : domainLabels) {
                if (label.length() > 63 || label.contains("--")) {
                    return "Enter a valid email address (e.g., user@example.com).";
                }
            }
            return null;
        };
    }

    public static Function<String, String> blockValidator() {
        return regexValidator(
                BLOCK_PATTERN,
                "Block must be 1-2 letters (e.g., A, B, C, AB).");
    }

    public static Function<String, String> roomNumberValidator() {
        return regexValidator(
                ROOM_NUMBER_PATTERN,
                "Room Number must be 2-4 digits and cannot be all zeros (e.g., 101).");
    }

    public static Function<String, String> roomTypeValidator() {
        return oneOfValidator(Set.of("SINGLE", "DOUBLE", "TRIPLE"), "Room Type must be SINGLE, DOUBLE, or TRIPLE.");
    }

    public static Function<String, String> billingMonthValidator() {
        return regexValidator(BILLING_MONTH_PATTERN, "Billing Month must be in YYYY-MM format (e.g., 2026-12).");
    }

    public static Function<String, String> paymentModeValidator() {
        return oneOfValidator(
                Set.of("CASH", "UPI", "CARD", "BANK_TRANSFER"),
                "Payment Mode must be CASH, UPI, CARD, or BANK_TRANSFER.");
    }

    public static Function<String, String> optionalRemarksValidator() {
        return input -> (input != null && input.length() > MAX_CELL_WIDTH)
                ? "Remarks must not exceed " + MAX_CELL_WIDTH + " characters."
                : null;
    }

    public static Function<String, String> complaintCategoryValidator() {
        return oneOfValidator(
                Set.of("ELECTRICAL", "PLUMBING", "FURNITURE", "CLEANING", "INTERNET", "OTHER"),
                "Category must be ELECTRICAL, PLUMBING, FURNITURE, CLEANING, INTERNET, or OTHER.");
    }

    public static Function<String, String> complaintPriorityValidator() {
        return oneOfValidator(Set.of("HIGH", "MEDIUM", "LOW"), "Priority must be HIGH, MEDIUM, or LOW.");
    }

    public static Function<String, String> complaintStatusUpdateValidator() {
        return oneOfValidator(Set.of("IN_PROGRESS", "RESOLVED"), "Status must be IN_PROGRESS or RESOLVED.");
    }

    public static Function<String, String> descriptionValidator() {
        return input -> {
            if (input == null || input.isBlank() || input.length() < 5) {
                return "Description must be at least 5 characters.";
            }
            if (input.length() > MAX_CELL_WIDTH) {
                return "Description must not exceed " + MAX_CELL_WIDTH + " characters.";
            }
            return null;
        };
    }

    public static Function<String, String> studentStatusValidator() {
        return oneOfValidator(Set.of("ACTIVE", "LEFT"), "Status must be ACTIVE or LEFT.");
    }

    public static Function<String, String> yesNoValidator() {
        return oneOfValidator(Set.of("Y", "N", "YES", "NO"), "Enter Y or N.");
    }

    public static Function<String, String> allowBlankOr(Function<String, String> validator) {
        return input -> (input == null || input.isEmpty()) ? null : validator.apply(input);
    }

    public static BiFunction<String, String[], String> allowBlankOr(BiFunction<String, String[], String> validator) {
        return (input, prev) -> (input == null || input.isEmpty()) ? null : validator.apply(input, prev);
    }

    private static Function<String, String> oneOfValidator(Set<String> allowed, String errorMessage) {
        return input -> {
            String upper = input == null ? "" : input.trim().toUpperCase();
            return allowed.contains(upper) ? null : errorMessage;
        };
    }

    // --- v2 Module Renderers ---

    public static void printPendingDuesTable(String title, List<PendingDueView> dues) {
        if (dues == null || dues.isEmpty()) {
            printMessageBox(title, "No active allotted students for current month billing.", YELLOW);
            return;
        }
        String[] headers = { "ID", "Student Name", "Room", "Month", "Rent", "Paid", "Pending", "Status" };
        List<String[]> rows = new ArrayList<>();
        double totalCollected = 0;
        double totalPending = 0;
        for (PendingDueView d : dues) {
            totalCollected += d.totalPaid();
            totalPending += d.pendingAmount();
            rows.add(new String[] {
                    String.valueOf(d.studentId()),
                    d.fullName(),
                    BOLD_CYAN + d.roomNumber() + RESET,
                    d.billingMonth(),
                    String.format("₹%,.2f", d.monthlyRent()),
                    GREEN + String.format("₹%,.2f", d.totalPaid()) + RESET,
                    (d.pendingAmount() > 0 ? RED : GREEN) + String.format("₹%,.2f", d.pendingAmount()) + RESET,
                    stylePaymentStatus(d.paymentStatus())
            });
        }
        String footer = MUTED_GRAY + "• Collected: " + GREEN + String.format("₹%,.2f", totalCollected)
                + MUTED_GRAY + "  |  Pending: " + (totalPending > 0 ? RED : GREEN)
                + String.format("₹%,.2f", totalPending) + MUTED_GRAY + "  |  Students: "
                + BOLD_WHITE + dues.size() + MUTED_GRAY + " •" + RESET;
        printTableWithFooter(title, headers, rows, footer);
    }

    public static void printPaymentHistoryTable(String title, List<FeePayment> payments, String emptyMessage) {
        String[] headers = { "Pay ID", "Student ID", "Student Name", "Month", "Amount", "Date", "Mode", "Remarks" };
        List<String[]> rows = new ArrayList<>();
        for (FeePayment p : payments) {
            rows.add(new String[] {
                    String.valueOf(p.paymentId()),
                    String.valueOf(p.studentId()),
                    p.studentName() != null ? p.studentName() : "-",
                    p.billingMonth(),
                    GREEN + String.format("₹%,.2f", p.amountPaid()) + RESET,
                    p.paymentDate() != null ? p.paymentDate().toString() : "-",
                    CYAN + p.paymentMode() + RESET,
                    p.remarks() != null && !p.remarks().isBlank() ? p.remarks() : MUTED_GRAY + "-" + RESET
            });
        }
        printTable(title, headers, rows, emptyMessage);
    }

    public static void printComplaintsTable(
            String title, List<ComplaintView> complaints, boolean includeResolvedAt, String emptyMessage) {
        String[] headers = includeResolvedAt
                ? new String[] { "ID", "Student", "Room", "Category", "Priority", "Status", "Description", "Created",
                        "Resolved" }
                : new String[] { "ID", "Student", "Room", "Category", "Priority", "Status", "Description", "Created" };
        List<String[]> rows = new ArrayList<>();
        for (ComplaintView c : complaints) {
            String created = c.createdAt() != null ? c.createdAt().format(TS_FMT) : "-";
            if (includeResolvedAt) {
                String resolved = c.resolvedAt() != null ? c.resolvedAt().format(TS_FMT) : MUTED_GRAY + "-" + RESET;
                rows.add(new String[] {
                        String.valueOf(c.complaintId()),
                        c.studentName(),
                        c.roomNumber(),
                        c.category(),
                        stylePriority(c.priority()),
                        styleComplaintStatus(c.status()),
                        c.description(),
                        created,
                        resolved
                });
            } else {
                rows.add(new String[] {
                        String.valueOf(c.complaintId()),
                        c.studentName(),
                        c.roomNumber(),
                        c.category(),
                        stylePriority(c.priority()),
                        styleComplaintStatus(c.status()),
                        c.description(),
                        created
                });
            }
        }
        printTable(title, headers, rows, emptyMessage);
    }

    public static void printExportResultsTable(List<ReportExporter.ExportResult> results) {
        String[] headers = { "Report", "File Path", "Rows" };
        List<String[]> rows = new ArrayList<>();
        for (ReportExporter.ExportResult r : results) {
            rows.add(new String[] {
                    BOLD_WHITE + r.reportName() + RESET,
                    GREEN + r.filePath() + RESET,
                    String.valueOf(r.rowCount())
            });
        }
        printTable("MONTHLY CSV REPORTS", headers, rows, "No reports exported.");
    }

    public static void printAnalyticsDashboard(AnalyticsSummary summary) {
        int termWidth = getTerminalWidth();
        int boxWidth = Math.min(86, Math.max(70, termWidth - 4));
        int innerWidth = boxWidth - 2;
        String pad = " ".repeat(leftPaddingLength(boxWidth, termWidth));

        StringBuilder sb = new StringBuilder(2048);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        appendBoxBorder(sb, pad, '╭', '─', '╮', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + "HOSTEL ANALYTICS DASHBOARD" + RESET, innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);

        // Room occupancy by type
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxRow(sb, pad, '│', padRightVisible("  " + BOLD_CYAN + "ROOM OCCUPANCY BY TYPE" + RESET, innerWidth));
        if (summary.roomTypeStats().isEmpty()) {
            appendBoxRow(sb, pad, '│',
                    padRightVisible("    " + MUTED_GRAY + "No rooms configured." + RESET, innerWidth));
        } else {
            int maxBarWidth = 0;
            List<String> bars = new ArrayList<>();
            for (RoomTypeStats stat : summary.roomTypeStats()) {
                String bar = buildOccupancyBar(stat.occupiedBeds(), stat.totalCapacity());
                bars.add(bar);
                maxBarWidth = Math.max(maxBarWidth, visibleLength(bar));
            }
            for (int i = 0; i < summary.roomTypeStats().size(); i++) {
                RoomTypeStats stat = summary.roomTypeStats().get(i);
                String pctColor = stat.occupancyPercent() >= 80 ? RED : (stat.occupancyPercent() >= 40 ? YELLOW : GREEN);
                String line = "    " + BOLD_WHITE + String.format("%-8s", stat.roomType()) + RESET
                        + "  Rooms: " + CYAN + String.format("%-3d", stat.roomCount()) + RESET
                        + "  Beds: " + padRightVisible(bars.get(i), maxBarWidth)
                        + "   Occupancy: " + pctColor + String.format("%5.1f%%", stat.occupancyPercent()) + RESET;
                appendBoxRow(sb, pad, '│', padRightVisible(line, innerWidth));
            }
        }
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));

        // Financials
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxRow(sb, pad, '│',
                padRightVisible("  " + BOLD_CYAN + "RENT & CURRENT MONTH FINANCIALS" + RESET, innerWidth));
        DoubleSummaryStatistics rent = summary.rentStats();
        if (rent.getCount() > 0) {
            String rentRange = "    Rent Range    : Min " + CYAN + String.format("₹%,.2f", rent.getMin()) + RESET
                    + "  |  Avg " + BOLD_WHITE + String.format("₹%,.2f", rent.getAverage()) + RESET
                    + "  |  Max " + CYAN + String.format("₹%,.2f", rent.getMax()) + RESET;
            appendBoxRow(sb, pad, '│', padRightVisible(rentRange, innerWidth));
        }
        String financials = "    This Month    : Expected " + BOLD_WHITE + String.format("₹%,.2f", summary.totalExpectedRent()) + RESET
                + "  |  Paid " + GREEN + String.format("₹%,.2f", summary.totalCollectedThisMonth()) + RESET
                + "  |  Due " + (summary.totalPendingDues() > 0 ? RED : GREEN)
                + String.format("₹%,.2f", summary.totalPendingDues()) + RESET;
        appendBoxRow(sb, pad, '│', padRightVisible(financials, innerWidth));

        String studentSplit = "    Fee Status    : Fully Paid " + GREEN + summary.fullyPaidStudents() + RESET
                + "  |  Pending " + (summary.unpaidOrPartialStudents() > 0 ? YELLOW : GREEN)
                + summary.unpaidOrPartialStudents() + RESET;
        appendBoxRow(sb, pad, '│', padRightVisible(studentSplit, innerWidth));
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));

        // Complaints
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxRow(sb, pad, '│', padRightVisible("  " + BOLD_CYAN + "COMPLAINT BREAKDOWN" + RESET, innerWidth));
        long open = summary.complaintsByStatus().getOrDefault("OPEN", 0L);
        long inProg = summary.complaintsByStatus().getOrDefault("IN_PROGRESS", 0L);
        long resolved = summary.complaintsByStatus().getOrDefault("RESOLVED", 0L);
        String statusLine = "    By Status     : Open " + (open > 0 ? RED : MUTED_GRAY) + open + RESET
                + "  |  In Progress " + (inProg > 0 ? YELLOW : MUTED_GRAY) + inProg + RESET
                + "  |  Resolved " + (resolved > 0 ? GREEN : MUTED_GRAY) + resolved + RESET;
        appendBoxRow(sb, pad, '│', padRightVisible(statusLine, innerWidth));

        String categories = summary.complaintsByCategory().isEmpty()
                ? "None"
                : summary.complaintsByCategory().entrySet().stream()
                        .map(e -> e.getKey() + ": " + e.getValue())
                        .collect(java.util.stream.Collectors.joining("  |  "));
        appendWrappedKeyValue(sb, pad, innerWidth, "    By Category   : ", categories,
                summary.complaintsByCategory().isEmpty() ? MUTED_GRAY : RESET);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '╰', '─', '╯', innerWidth);
        sb.append('\n');

        writeOut(sb);
    }

    private static void appendWrappedKeyValue(
            StringBuilder sb, String pad, int innerWidth, String label, String value, String valueColor) {
        int prefixWidth = label.length();
        int maxValWidth = Math.max(12, innerWidth - prefixWidth - 2);
        String text = value == null ? "" : value;
        String indent = " ".repeat(prefixWidth);

        List<String> wrapped = wrapText(text, maxValWidth);
        for (int i = 0; i < wrapped.size(); i++) {
            String linePrefix = i == 0 ? (BOLD_WHITE + label + RESET) : indent;
            String lineContent = linePrefix + valueColor + wrapped.get(i) + RESET;
            appendBoxRow(sb, pad, '│', padRightVisible(lineContent, innerWidth));
        }
    }

    private static List<String> wrapText(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text.isEmpty()) {
            lines.add("");
            return lines;
        }
        String remaining = text;
        while (remaining.length() > maxWidth) {
            int split = remaining.lastIndexOf(' ', maxWidth);
            if (split <= 0) {
                split = maxWidth;
            }
            lines.add(remaining.substring(0, split).stripTrailing());
            remaining = remaining.substring(split).stripLeading();
        }
        if (!remaining.isEmpty()) {
            lines.add(remaining);
        }
        return lines;
    }

    private static void printTableWithFooter(String title, String[] headers, List<String[]> rows, String footerText) {
        List<String> lines = buildTableLines(title, headers, rows, MAX_CELL_WIDTH, 0);
        int tableWidth = visibleLength(lines.get(0));
        int termWidth = getTerminalWidth();
        String pad = " ".repeat(leftPaddingLength(tableWidth, termWidth));

        StringBuilder sb = new StringBuilder(2048);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        for (String line : lines) {
            sb.append(pad).append(line).append('\n');
        }
        sb.append(" ".repeat(leftPaddingLength(visibleLength(footerText), termWidth))).append(footerText)
                .append("\n\n");
        writeOut(sb);
    }

    private static String stylePaymentStatus(String status) {
        if (status == null) {
            return "-";
        }
        return switch (status.toUpperCase()) {
            case "PAID" -> GREEN + status + RESET;
            case "PARTIAL" -> YELLOW + status + RESET;
            case "UNPAID" -> RED + status + RESET;
            default -> status;
        };
    }

    private static String stylePriority(String priority) {
        if (priority == null) {
            return "-";
        }
        return switch (priority.toUpperCase()) {
            case "HIGH" -> RED + priority + RESET;
            case "MEDIUM" -> YELLOW + priority + RESET;
            case "LOW" -> CYAN + priority + RESET;
            default -> priority;
        };
    }

    private static String styleComplaintStatus(String status) {
        if (status == null) {
            return "-";
        }
        return switch (status.toUpperCase()) {
            case "RESOLVED" -> GREEN + status + RESET;
            case "IN_PROGRESS" -> YELLOW + status + RESET;
            case "OPEN" -> RED + status + RESET;
            default -> status;
        };
    }
}
