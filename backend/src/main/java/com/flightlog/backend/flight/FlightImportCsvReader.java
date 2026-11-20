package com.flightlog.backend.flight;

import com.flightlog.backend.common.web.ApiException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Strict UTF-8 CSV decoder for the documented flight schema. */
final class FlightImportCsvReader {
    private static final char BOM = '\uFEFF';

    private FlightImportCsvReader() {
    }

    static List<List<String>> read(byte[] bytes) {
        String text = decode(bytes);
        if (!text.isEmpty() && text.charAt(0) == BOM) {
            text = text.substring(1);
        }
        List<List<String>> records = new CsvReader(text).parse();
        if (records.isEmpty() || !FlightImportParser.HEADERS.equals(records.getFirst())
                && !FlightImportParser.LEGACY_HEADERS.equals(records.getFirst())) {
            throw ApiException.badRequest("CSV header does not match the documented flight schema");
        }
        List<List<String>> result = new ArrayList<>();
        result.add(records.getFirst());
        records.subList(1, records.size()).stream().map(FlightImportCsvReader::validateRow).forEach(result::add);
        return List.copyOf(result);
    }

    private static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException exception) {
            throw ApiException.badRequest("CSV file is not valid UTF-8");
        }
    }

    private static List<String> validateRow(List<String> row) {
        if (row.size() != FlightImportParser.HEADERS.size()
                && row.size() != FlightImportParser.LEGACY_HEADERS.size()) {
            throw ApiException.badRequest("CSV row has an inconsistent number of fields");
        }
        return row.stream().map(FlightImportCsvReader::unprotect).toList();
    }

    private static String unprotect(String value) {
        if (value.length() < 2 || value.charAt(0) != '\'') {
            return value;
        }
        char next = value.charAt(1);
        return next == '\'' || "=+-@".indexOf(next) >= 0 || next == '\t' || next == '\r'
                ? value.substring(1) : value;
    }

    private enum State {
        START, UNQUOTED, QUOTED, END_QUOTE
    }

    private static final class CsvReader {
        private final String text;
        private final List<List<String>> rows = new ArrayList<>();
        private List<String> row = new ArrayList<>();
        private final StringBuilder field = new StringBuilder();
        private State state = State.START;

        private CsvReader(String text) {
            this.text = text;
        }

        private List<List<String>> parse() {
            for (int index = 0; index < text.length(); index++) {
                index = consume(text.charAt(index), index);
            }
            if (state == State.QUOTED) {
                malformed();
            }
            if (state != State.START || !row.isEmpty() || !field.isEmpty()) {
                endRow();
            }
            return rows;
        }

        private int consume(char character, int index) {
            return switch (state) {
                case START -> consumeStart(character, index);
                case UNQUOTED -> consumeUnquoted(character, index);
                case QUOTED -> consumeQuoted(character, index);
                case END_QUOTE -> consumeEndQuote(character, index);
            };
        }

        private int consumeStart(char character, int index) {
            if (character == '"') {
                state = State.QUOTED;
            } else if (character == ',') {
                endField();
            } else if (isLineBreak(character)) {
                return endLine(index, character);
            } else {
                field.append(character);
                state = State.UNQUOTED;
            }
            return index;
        }

        private int consumeUnquoted(char character, int index) {
            if (character == '"') {
                malformed();
            } else if (character == ',') {
                endField();
                state = State.START;
            } else if (isLineBreak(character)) {
                return endLine(index, character);
            } else {
                field.append(character);
            }
            return index;
        }

        private int consumeQuoted(char character, int index) {
            if (character == '"' && isEscapedQuote(index)) {
                field.append('"');
                return index + 1;
            }
            if (character == '"') {
                state = State.END_QUOTE;
            } else {
                field.append(character);
            }
            return index;
        }

        private int consumeEndQuote(char character, int index) {
            if (character == ',') {
                endField();
                state = State.START;
            } else if (isLineBreak(character)) {
                return endLine(index, character);
            } else {
                malformed();
            }
            return index;
        }

        private boolean isEscapedQuote(int index) {
            return index + 1 < text.length() && text.charAt(index + 1) == '"';
        }

        private int endLine(int index, char character) {
            endRow();
            if (character == '\r') {
                if (index + 1 >= text.length() || text.charAt(index + 1) != '\n') {
                    malformed();
                }
                return index + 1;
            }
            return index;
        }

        private boolean isLineBreak(char character) {
            return character == '\n' || character == '\r';
        }

        private void endField() {
            row.add(field.toString());
            field.setLength(0);
        }

        private void endRow() {
            endField();
            if (rows.isEmpty() || row.size() != 1 || !row.getFirst().isEmpty()) {
                rows.add(List.copyOf(row));
            }
            row = new ArrayList<>();
            state = State.START;
        }

        private void malformed() {
            throw ApiException.badRequest("CSV file contains malformed quoting or line endings");
        }
    }
}
