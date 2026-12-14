package com.hostel.util;

import com.hostel.model.AllotmentView;
import com.hostel.model.Room;
import com.hostel.model.Student;

import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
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
    private static final Pattern ANSI_PATTERN = Pattern.compile("\033\\[[;\\d]*[ -/]*[@-~]");
    private static final Pattern MODE_CON_COLUMNS = Pattern.compile("(?i)columns\\s*:\\s*(\\d+)");
    private static final Pattern FULL_NAME_PATTERN = Pattern.compile("^[a-zA-Z ]{2,}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[0-9]{10}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern ROOM_NUMBER_PATTERN = Pattern.compile("^[A-Za-z0-9-]{2,10}$");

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
     * Configures Windows CMD for UTF-8 (chcp 65001), enables the Alternate Screen Buffer
     * for flicker-free in-place rendering, and registers a JVM shutdown hook to restore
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
            clearScreen();
        }
    }

    /**
     * Restores the normal terminal screen buffer and makes the cursor visible again.
     */
    public static void restoreConsole() {
        if (altBufferActive.compareAndSet(true, false)) {
            writeOut(ALT_SCREEN_OFF + SHOW_CURSOR + RESET);
        }
    }

    /**
     * Moves cursor to top-left and clears to end of screen without pushing frames to scrollback.
     */
    public static void clearScreen() {
        writeOut(CLEAR_IN_PLACE + HIDE_CURSOR);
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
     * Dynamically detects the live terminal width on every render using 'mode con' on Windows
     * (with inherited console stdin), falling back to the COLUMNS environment variable and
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
            int totalRooms, int availableBeds, int allottedStudents, int unallottedStudents) {
        String bedsColor = availableBeds == 0 ? RED : (availableBeds <= 2 ? YELLOW : GREEN);
        String unallottedColor = unallottedStudents > 0 ? YELLOW : GREEN;
        return BOLD_WHITE + "Rooms: " + BOLD_CYAN + totalRooms + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Available Beds: " + bedsColor + availableBeds + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Allotted Students: " + GREEN + allottedStudents + RESET
                + DIM + "  |  " + RESET
                + BOLD_WHITE + "Unallotted: " + unallottedColor + unallottedStudents + RESET;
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

    private static String buildMenuPromptLine(String pad, int innerWidth, String promptLabel, String value, int inputWidth) {
        String displayVal = truncatePlain(value, Math.max(1, inputWidth));
        String content = "   " + BOLD_WHITE + promptLabel + RESET + CYAN + displayVal + RESET;
        return pad + CYAN + "║" + RESET + padRightVisible(content, innerWidth) + CYAN + "║" + RESET;
    }

    /**
     * Draws an interactive single-line boxed form first in a single flush, then uses
     * ANSI cursor positioning to read and validate each field inline inside the box.
     * Typing '0' at any field cancels the form and returns null.
     */
    public static String[] showForm(String title, List<FormField> fields) {
        int termWidth = getTerminalWidth();

        int labelWidth = 0;
        for (FormField field : fields) {
            labelWidth = Math.max(labelWidth, field.getLabel().length());
        }

        String cancelHint = YELLOW + "Type '0' at any field to cancel" + RESET;
        int desiredWidth = Math.max(64, Math.max(labelWidth + 30, visibleLength(cancelHint) + 8));
        int boxWidth = Math.min(desiredWidth, Math.max(60, termWidth - 4));
        if (boxWidth < labelWidth + 18) {
            boxWidth = labelWidth + 18;
        }

        int innerWidth = boxWidth - 2;
        int inputWidth = innerWidth - 2 - labelWidth - 2 - 2;
        int padLen = leftPaddingLength(boxWidth, termWidth);
        String pad = " ".repeat(padLen);
        int inputStartCol = padLen + labelWidth + 6; // 1-based ANSI column

        StringBuilder sb = new StringBuilder(1024);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        appendBoxBorder(sb, pad, '┌', '─', '┐', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + title + RESET, innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));

        for (FormField field : fields) {
            sb.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, "", inputWidth)).append('\n');
        }

        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(cancelHint, innerWidth));
        appendBoxBorder(sb, pad, '└', '─', '┘', innerWidth);

        writeOut(sb);

        String[] values = new String[fields.size()];
        int n = fields.size();

        for (int i = 0; i < n; i++) {
            FormField field = fields.get(i);
            // Distance up from errorRow: bottomBorder(1) + footerHint(2) + footerDivider(3) + bottomPad(4) + field(5)
            int rowsUp = 5 + (n - 1 - i);

            while (true) {
                writeOut("\033[" + rowsUp + "A\033[" + inputStartCol + "G" + SHOW_CURSOR);

                String raw = scanner.nextLine().trim();

                if ("0".equals(raw)) {
                    writeOut(HIDE_CURSOR);
                    return null;
                }

                String error = field.validate(raw, values);

                StringBuilder update = new StringBuilder(256);
                update.append(HIDE_CURSOR).append("\033[1A\033[1G").append(CLEAR_LINE);

                if (error == null) {
                    update.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, raw, inputWidth));
                    update.append("\033[").append(rowsUp).append("B\033[1G").append(CLEAR_LINE);
                    writeOut(update);
                    values[i] = raw;
                    break;
                } else {
                    update.append(buildFormFieldLine(pad, innerWidth, field.getLabel(), labelWidth, "", inputWidth));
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

    private static String buildFormFieldLine(
            String pad, int innerWidth, String label, int labelWidth, String value, int inputWidth) {
        String paddedLabel = padRightVisible(label, labelWidth);
        String displayVal = truncatePlain(value, Math.max(1, inputWidth));
        String content = "  " + BOLD_WHITE + paddedLabel + RESET + ": " + CYAN + displayVal + RESET;
        return pad + CYAN + "│" + RESET + padRightVisible(content, innerWidth) + CYAN + "│" + RESET;
    }

    /**
     * Renders a centered bordered table of Room records with color-coded visual occupancy bars
     * and current occupants.
     */
    public static void printRoomsTable(String title, List<Room> rooms, String emptyMessage) {
        String[] headers = {"ID", "Room No", "Type", "Occupancy", "Occupants", "Monthly Rent"};
        List<String[]> rows = new ArrayList<>();
        for (Room room : rooms) {
            int capacity = Math.max(0, room.getCapacity());
            int occupied = Math.max(0, Math.min(capacity, room.getOccupiedBeds()));

            String occupancyBar = buildOccupancyBar(occupied, capacity);
            String rawOccupants = room.getOccupants();
            String occupantsDisplay = "None".equals(rawOccupants)
                    ? MUTED_GRAY + "None" + RESET
                    : rawOccupants;

            rows.add(new String[]{
                    String.valueOf(room.getRoomId()),
                    room.getRoomNumber(),
                    room.getRoomType(),
                    occupancyBar,
                    occupantsDisplay,
                    String.format("₹%.2f", room.getMonthlyRent())
            });
        }
        printTable(title, headers, rows, emptyMessage);
    }

    private static String buildOccupancyBar(int occupied, int capacity) {
        int barSlots = Math.min(capacity, 10);
        int filledSlots = capacity == 0 ? 0 : (int) Math.round((double) occupied * barSlots / capacity);
        filledSlots = Math.max(0, Math.min(barSlots, filledSlots));
        int emptySlots = barSlots - filledSlots;
        int vacant = capacity - occupied;

        String bar = "[" + "█".repeat(filledSlots) + "░".repeat(emptySlots) + "]";
        if (vacant <= 0) {
            return RED + bar + " FULL" + RESET;
        } else if (vacant == 1) {
            return YELLOW + bar + " " + occupied + "/" + capacity + RESET;
        } else {
            return GREEN + bar + " " + occupied + "/" + capacity + RESET;
        }
    }

    /**
     * Renders a centered bordered table of Student records including each student's allotted room.
     */
    public static void printStudentsTable(
            String title, List<Student> students, Map<Integer, String> studentRooms, String emptyMessage) {
        String[] headers = {"ID", "Full Name", "Room", "Phone", "Email", "Guardian Phone", "Join Date", "Status"};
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

            rows.add(new String[]{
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
        String[] headers = {"Allotment ID", "Student ID", "Student Name", "Room No", "Room Type", "Allotted Date"};
        List<String[]> rows = new ArrayList<>();
        for (AllotmentView allotment : allotments) {
            rows.add(new String[]{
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

    /**
     * Renders a generic centered single-line Unicode bordered table in a single flush
     * with cyan headers and subtle alternating row dimming.
     */
    public static void printTable(String title, String[] headers, List<String[]> rows, String emptyMessage) {
        if (rows == null || rows.isEmpty()) {
            printMessageBox(title, emptyMessage, YELLOW);
            return;
        }

        int colCount = headers.length;
        int[] colWidths = new int[colCount];
        for (int c = 0; c < colCount; c++) {
            colWidths[c] = visibleLength(headers[c]);
        }

        for (String[] row : rows) {
            for (int c = 0; c < colCount && c < row.length; c++) {
                int cellLen = visibleLength(row[c]);
                colWidths[c] = Math.min(MAX_CELL_WIDTH, Math.max(colWidths[c], cellLen));
            }
        }

        int tableWidth = 1;
        for (int w : colWidths) {
            tableWidth += w + 3;
        }

        int minTitleWidth = visibleLength(title) + 6;
        if (tableWidth < minTitleWidth) {
            colWidths[colCount - 1] += (minTitleWidth - tableWidth);
            tableWidth = minTitleWidth;
        }

        int termWidth = getTerminalWidth();
        String pad = " ".repeat(leftPaddingLength(tableWidth, termWidth));
        int innerWidth = tableWidth - 2;

        StringBuilder sb = new StringBuilder(2048);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');

        // Title banner
        appendBoxBorder(sb, pad, '┌', '─', '┐', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + title + RESET, innerWidth));

        // Header top border
        sb.append(pad).append(CYAN).append(buildHorizontalBorder('├', '┬', '┤', colWidths)).append(RESET).append('\n');

        // Header labels (cyan bold)
        sb.append(pad).append(CYAN).append('│').append(RESET);
        for (int c = 0; c < colCount; c++) {
            sb.append(' ')
                    .append(BOLD_CYAN)
                    .append(padRightVisible(headers[c], colWidths[c]))
                    .append(RESET)
                    .append(' ')
                    .append(CYAN).append('│').append(RESET);
        }
        sb.append('\n');

        // Header-body divider
        sb.append(pad).append(CYAN).append(buildHorizontalBorder('├', '┼', '┤', colWidths)).append(RESET).append('\n');

        // Data rows (crisp bright white text, preserving cell colors)
        for (String[] row : rows) {
            sb.append(pad).append(CYAN).append('│').append(RESET);
            for (int c = 0; c < colCount; c++) {
                String rawCell = c < row.length && row[c] != null ? row[c] : "";
                String formattedCell = formatCell(rawCell, colWidths[c]);
                sb.append(' ')
                        .append(formattedCell)
                        .append(' ')
                        .append(CYAN).append('│').append(RESET);
            }
            sb.append('\n');
        }

        // Bottom border
        sb.append(pad).append(CYAN).append(buildHorizontalBorder('└', '┴', '┘', colWidths)).append(RESET).append('\n');

        String countText = DIM + "Total records: " + rows.size() + RESET;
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

    private static String buildHorizontalBorder(char left, char mid, char right, int[] colWidths) {
        StringBuilder sb = new StringBuilder();
        sb.append(left);
        for (int i = 0; i < colWidths.length; i++) {
            sb.append("─".repeat(colWidths[i] + 2));
            sb.append(i == colWidths.length - 1 ? right : mid);
        }
        return sb.toString();
    }

    /**
     * Renders a centered single-line bordered message box in a single flush.
     */
    public static void printMessageBox(String title, String message, String color) {
        int termWidth = getTerminalWidth();
        int boxWidth = Math.max(52, Math.max(visibleLength(title), visibleLength(message)) + 8);
        int innerWidth = boxWidth - 2;
        String pad = " ".repeat(leftPaddingLength(boxWidth, termWidth));

        StringBuilder sb = new StringBuilder(512);
        sb.append(CLEAR_IN_PLACE).append(HIDE_CURSOR).append('\n');
        appendBoxBorder(sb, pad, '┌', '─', '┐', innerWidth);
        appendBoxRow(sb, pad, '│', centerVisible(BOLD_CYAN + title + RESET, innerWidth));
        appendBoxBorder(sb, pad, '├', '─', '┤', innerWidth);
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxRow(sb, pad, '│', centerVisible(color + message + RESET, innerWidth));
        appendBoxRow(sb, pad, '│', " ".repeat(innerWidth));
        appendBoxBorder(sb, pad, '└', '─', '┘', innerWidth);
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
            try {
                double val = Double.parseDouble(input);
                if (val <= 0) {
                    return fieldName + " must be greater than 0.";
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
        return regexValidator(FULL_NAME_PATTERN, "Full Name must be at least 2 characters (letters and spaces only).");
    }

    public static Function<String, String> phoneValidator(String fieldName) {
        return regexValidator(PHONE_PATTERN, fieldName + " must be exactly 10 digits.");
    }

    public static BiFunction<String, String[], String> guardianPhoneValidator(int studentPhoneFieldIndex) {
        return (input, previousValues) -> {
            if (input == null || !PHONE_PATTERN.matcher(input).matches()) {
                return "Guardian Phone must be exactly 10 digits.";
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
        return regexValidator(EMAIL_PATTERN, "Enter a valid email address (e.g., user@example.com).");
    }

    public static Function<String, String> roomNumberValidator() {
        return regexValidator(ROOM_NUMBER_PATTERN, "Room Number must be 2-10 characters (letters, digits, or hyphens).");
    }

    public static Function<String, String> roomTypeValidator() {
        return input -> {
            String upper = input == null ? "" : input.trim().toUpperCase();
            if (!upper.equals("SINGLE") && !upper.equals("DOUBLE") && !upper.equals("TRIPLE")) {
                return "Room Type must be SINGLE, DOUBLE, or TRIPLE.";
            }
            return null;
        };
    }

    public static BiFunction<String, String[], String> roomCapacityValidator(int roomTypeFieldIndex) {
        return (input, previousValues) -> {
            int capacity;
            try {
                capacity = Integer.parseInt(input);
            } catch (NumberFormatException e) {
                return "Invalid capacity. Enter a valid integer.";
            }
            if (previousValues != null
                    && roomTypeFieldIndex >= 0
                    && roomTypeFieldIndex < previousValues.length
                    && previousValues[roomTypeFieldIndex] != null) {
                String roomType = previousValues[roomTypeFieldIndex].trim().toUpperCase();
                int expected = switch (roomType) {
                    case "SINGLE" -> 1;
                    case "DOUBLE" -> 2;
                    case "TRIPLE" -> 3;
                    default -> -1;
                };
                if (expected > 0 && capacity != expected) {
                    return "Capacity must be " + expected + " for a " + roomType + " room.";
                }
            } else if (capacity <= 0) {
                return "Capacity must be a positive number.";
            }
            return null;
        };
    }
}
