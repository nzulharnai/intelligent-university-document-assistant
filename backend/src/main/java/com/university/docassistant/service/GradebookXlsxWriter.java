package com.university.docassistant.service;

import com.university.docassistant.dto.GradebookDtos.CellStatus;
import com.university.docassistant.dto.GradebookDtos.GradebookAssignment;
import com.university.docassistant.dto.GradebookDtos.GradebookCell;
import com.university.docassistant.dto.GradebookDtos.GradebookResponse;
import com.university.docassistant.dto.GradebookDtos.GradebookStudent;
import com.university.docassistant.entity.AssignmentStatus;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFormulaEvaluator;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * US-18: the gradebook as one sheet «Оценки».
 * <pre>
 * 1  CSS305 · Веб-разработка — журнал оценок
 * 2  Выгружено: 30.11.2026 14:05
 * 3  ФИО | Email | <задание>… | Итого | %          ← frozen down to here, with the ФИО column
 * 4  Срок        | 20.10.2026 23:59 …
 * 5  Макс. балл  | 10 …        | =SUM(…)
 * 6… one row per student: grades as numbers, Итого =SUM(…), % of the max scores
 *    Средний балл: =AVERAGE(…) per column
 *    the legend of the fills
 * </pre>
 * Nothing handed in is an empty cell filled grey, «просрочено» light red, «ждёт оценки» light yellow. Formulas are
 * evaluated before saving, so viewers that do not recalculate still show the numbers.
 */
final class GradebookXlsxWriter {

    static final String SHEET = "Оценки";
    /** Rows (0-based) of the header block. */
    static final int HEADER_ROW = 2;
    static final int DEADLINE_ROW = 3;
    static final int MAX_ROW = 4;
    static final int FIRST_STUDENT_ROW = 5;
    /** Columns (0-based): ФИО, Email, then one per assignment, then Итого and %. */
    static final int NAME_COL = 0;
    static final int EMAIL_COL = 1;
    static final int FIRST_ASSIGNMENT_COL = 2;

    static final byte[] GREY = {(byte) 0xD9, (byte) 0xD9, (byte) 0xD9};
    static final byte[] LIGHT_RED = {(byte) 0xFF, (byte) 0xC7, (byte) 0xCE};
    static final byte[] LIGHT_YELLOW = {(byte) 0xFF, (byte) 0xEB, (byte) 0x9C};

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
    private static final int MAX_TEXT_WIDTH = 50;
    private static final int MAX_ASSIGNMENT_WIDTH = 28;

    private GradebookXlsxWriter() {
    }

    static byte[] write(GradebookResponse gradebook) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            new Sheet(workbook, gradebook).fill();
            XSSFFormulaEvaluator.evaluateAllFormulaCells(workbook);
            workbook.setForceFormulaRecalculation(true);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not write the gradebook", ex);
        }
    }

    /** One export: the workbook's styles are made once (a workbook holds a limited number of them). */
    private static final class Sheet {

        private final GradebookResponse gradebook;
        private final XSSFSheet sheet;
        private final int assignments;
        private final int totalCol;
        private final int percentCol;
        private final int[] widths;
        private final CellStyle title;
        private final CellStyle muted;
        private final CellStyle header;
        private final CellStyle label;
        private final CellStyle number;
        private final CellStyle boldNumber;
        private final CellStyle percent;
        private final CellStyle boldPercent;
        private final CellStyle notSubmitted;
        private final CellStyle overdue;
        private final CellStyle waiting;

        Sheet(XSSFWorkbook workbook, GradebookResponse gradebook) {
            this.gradebook = gradebook;
            this.sheet = workbook.createSheet(SHEET);
            this.assignments = gradebook.assignments().size();
            this.totalCol = FIRST_ASSIGNMENT_COL + assignments;
            this.percentCol = totalCol + 1;
            this.widths = new int[percentCol + 1];

            Font bold = workbook.createFont();
            bold.setBold(true);
            Font big = workbook.createFont();
            big.setBold(true);
            big.setFontHeightInPoints((short) 14);
            Font grey = workbook.createFont();
            grey.setColor(org.apache.poi.ss.usermodel.IndexedColors.GREY_50_PERCENT.getIndex());

            title = workbook.createCellStyle();
            title.setFont(big);
            muted = workbook.createCellStyle();
            muted.setFont(grey);
            header = workbook.createCellStyle();
            header.setFont(bold);
            header.setWrapText(true);
            header.setVerticalAlignment(VerticalAlignment.TOP);
            header.setBorderBottom(BorderStyle.THIN);
            label = workbook.createCellStyle();
            label.setFont(bold);
            number = workbook.createCellStyle();
            number.setAlignment(HorizontalAlignment.RIGHT);
            boldNumber = workbook.createCellStyle();
            boldNumber.cloneStyleFrom(number);
            boldNumber.setFont(bold);
            percent = workbook.createCellStyle();
            percent.setDataFormat(workbook.createDataFormat().getFormat("0.0"));
            boldPercent = workbook.createCellStyle();
            boldPercent.cloneStyleFrom(percent);
            boldPercent.setFont(bold);
            notSubmitted = fill(workbook, GREY);
            overdue = fill(workbook, LIGHT_RED);
            waiting = fill(workbook, LIGHT_YELLOW);
        }

        void fill() {
            text(row(0), 0, heading(), title, false);
            text(row(1), 0, "Выгружено: " + DATE_TIME.format(gradebook.generatedAt()), muted, false);
            headerBlock();
            int next = FIRST_STUDENT_ROW;
            List<GradebookStudent> students = gradebook.students();
            for (GradebookStudent student : students) {
                studentRow(row(next++), student);
            }
            int lastStudentRow = next - 1;
            if (!students.isEmpty()) {
                averageRow(row(next++), lastStudentRow);
            }
            next++;
            if (assignments == 0) {
                text(row(next++), 0, "В курсе пока нет заданий", muted, false);
            }
            if (students.isEmpty()) {
                text(row(next++), 0, "На курсе пока нет студентов", muted, false);
            }
            legend(next);
            sheet.createFreezePane(NAME_COL + 1, FIRST_STUDENT_ROW);
            for (int col = 0; col < widths.length; col++) {
                sheet.setColumnWidth(col, (Math.max(widths[col], 6) + 2) * 256);
            }
        }

        private String heading() {
            String course = gradebook.courseCode() == null || gradebook.courseCode().isBlank()
                    ? gradebook.courseTitle() : gradebook.courseCode() + " · " + gradebook.courseTitle();
            return course + " — журнал оценок";
        }

        private void headerBlock() {
            Row head = row(HEADER_ROW);
            Row deadlines = row(DEADLINE_ROW);
            Row maxima = row(MAX_ROW);
            text(head, NAME_COL, "ФИО", header, true);
            text(head, EMAIL_COL, "Email", header, true);
            text(deadlines, NAME_COL, "Срок", label, true);
            text(maxima, NAME_COL, "Макс. балл", label, true);
            int lines = 1;
            for (int i = 0; i < assignments; i++) {
                GradebookAssignment assignment = gradebook.assignments().get(i);
                int col = FIRST_ASSIGNMENT_COL + i;
                String name = assignment.title() + (assignment.status() == AssignmentStatus.CLOSED ? " (закрыто)" : "");
                text(head, col, name, header, false);
                widths[col] = Math.max(widths[col], Math.min(name.length(), MAX_ASSIGNMENT_WIDTH));
                lines = Math.max(lines, (name.length() + MAX_ASSIGNMENT_WIDTH - 1) / MAX_ASSIGNMENT_WIDTH);
                text(deadlines, col, assignment.deadline() == null ? "без срока" : DATE_TIME.format(assignment.deadline()),
                        muted, true);
                if (assignment.maxScore() != null) {
                    numeric(maxima, col, assignment.maxScore(), boldNumber);
                }
            }
            text(head, totalCol, "Итого", header, true);
            text(head, percentCol, "%", header, true);
            if (assignments > 0) {
                formula(maxima, totalCol, "SUM(" + range(MAX_ROW) + ")", boldNumber, 6);
            }
            head.setHeightInPoints(Math.min(lines, 4) * 15f);
        }

        private void studentRow(Row row, GradebookStudent student) {
            text(row, NAME_COL, student.fullName() == null || student.fullName().isBlank() ? student.email()
                    : student.fullName(), null, true);
            text(row, EMAIL_COL, student.email(), null, true);
            for (int i = 0; i < assignments; i++) {
                GradebookCell cell = student.cells().get(i);
                int col = FIRST_ASSIGNMENT_COL + i;
                switch (cell.status()) {
                    case GRADED -> numeric(row, col, cell.score().doubleValue(), number);
                    case SUBMITTED -> row.createCell(col).setCellStyle(waiting);
                    case LATE -> row.createCell(col).setCellStyle(overdue);
                    case NOT_SUBMITTED -> row.createCell(col).setCellStyle(notSubmitted);
                }
            }
            if (assignments > 0) {
                int r = row.getRowNum();
                formula(row, totalCol, "SUM(" + range(r) + ")", boldNumber, 6);
                String max = "SUM(" + absoluteRange(MAX_ROW) + ")";
                formula(row, percentCol, "IF(" + max + "=0,\"\",ROUND(SUMIF(" + absoluteRange(MAX_ROW) + ",\">0\","
                        + range(r) + ")/" + max + "*100,1))", percent, 5);
            }
        }

        private void averageRow(Row row, int lastStudentRow) {
            text(row, NAME_COL, "Средний балл", label, true);
            for (int col = FIRST_ASSIGNMENT_COL; assignments > 0 && col <= percentCol; col++) {
                String column = CellReference.convertNumToColString(col);
                String cells = column + (FIRST_STUDENT_ROW + 1) + ":" + column + (lastStudentRow + 1);
                formula(row, col, "IF(COUNT(" + cells + ")=0,\"\",ROUND(AVERAGE(" + cells + "),2))",
                        col == percentCol ? boldPercent : boldNumber, 6);
            }
        }

        private void legend(int first) {
            Row title = row(first);
            text(title, 0, "Обозначения:", label, false);
            legendRow(row(first + 1), notSubmitted, "не сдано");
            legendRow(row(first + 2), overdue, "просрочено: срок прошёл, работы нет");
            legendRow(row(first + 3), waiting, "сдано, ждёт оценки");
        }

        private void legendRow(Row row, CellStyle style, String meaning) {
            row.createCell(0).setCellStyle(style);
            text(row, 1, meaning, muted, false);
        }

        /** C5:H5 for row index 4: the assignment cells of one row. */
        private String range(int rowIndex) {
            return CellReference.convertNumToColString(FIRST_ASSIGNMENT_COL) + (rowIndex + 1) + ":"
                    + CellReference.convertNumToColString(totalCol - 1) + (rowIndex + 1);
        }

        private String absoluteRange(int rowIndex) {
            return "$" + CellReference.convertNumToColString(FIRST_ASSIGNMENT_COL) + "$" + (rowIndex + 1) + ":$"
                    + CellReference.convertNumToColString(totalCol - 1) + "$" + (rowIndex + 1);
        }

        private Row row(int index) {
            Row row = sheet.getRow(index);
            return row != null ? row : sheet.createRow(index);
        }

        /** {@code measure}: the text counts for its column's width (the title lines and the legend do not). */
        private void text(Row row, int col, String value, CellStyle style, boolean measure) {
            Cell cell = row.createCell(col);
            cell.setCellValue(value);
            if (style != null) {
                cell.setCellStyle(style);
            }
            if (measure && value != null) {
                widths[col] = Math.max(widths[col], Math.min(value.length(), MAX_TEXT_WIDTH));
            }
        }

        private void numeric(Row row, int col, double value, CellStyle style) {
            Cell cell = row.createCell(col);
            cell.setCellValue(value);
            cell.setCellStyle(style);
            String shown = value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
            widths[col] = Math.max(widths[col], shown.length());
        }

        private void formula(Row row, int col, String formula, CellStyle style, int width) {
            Cell cell = row.createCell(col);
            cell.setCellFormula(formula);
            cell.setCellStyle(style);
            widths[col] = Math.max(widths[col], width);
        }

        private static CellStyle fill(XSSFWorkbook workbook, byte[] rgb) {
            XSSFCellStyle style = workbook.createCellStyle();
            style.setFillForegroundColor(new XSSFColor(rgb, null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            return style;
        }
    }
}
