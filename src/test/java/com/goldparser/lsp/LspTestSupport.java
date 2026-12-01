package com.goldparser.lsp;

import com.goldparser.lsp.analysis.Document;
import com.goldparser.lsp.analysis.DocumentStore;
import com.goldparser.lsp.analysis.LineIndex;
import com.goldparser.lsp.json.Json;
import com.goldparser.lsp.json.JsonObject;
import com.goldparser.lsp.rpc.MessageReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Helpers shared by the language server tests. */
public final class LspTestSupport {
    /** The marker for the cursor in test grammars. */
    public static final char CURSOR = '$';

    /** A grammar text with the cursor removed, and where the cursor was. */
    public record Cursor(Document doc, int offset) { }

    private LspTestSupport() { }

    /** @return the document for a text that contains one {@code $} where the cursor is */
    public static Cursor cursor(String textWithMarker) {
        int at = textWithMarker.indexOf(CURSOR);
        String text = textWithMarker.substring(0, at) + textWithMarker.substring(at + 1);
        return new Cursor(new DocumentStore().put("file:///t.grm", 1, text), at);
    }

    /** @return the document for a text */
    public static Document document(String text) {
        return new DocumentStore().put("file:///t.grm", 1, text);
    }

    /** @return the offset of the first occurrence of {@code what} in the document, plus {@code shift} */
    public static int offsetOf(Document doc, String what, int shift) {
        int i = doc.analysis().text().indexOf(what);
        if (i < 0) {
            throw new AssertionError("'" + what + "' not found");
        }
        return i + shift;
    }

    /** @return the text after applying LSP text edits (maps with {@code range} and {@code newText}) */
    @SuppressWarnings("unchecked")
    public static String apply(String text, List<?> edits) {
        LineIndex lines = new LineIndex(text);
        List<int[]> spans = new ArrayList<>();
        List<String> texts = new ArrayList<>();
        for (Object e : edits) {
            Map<String, Object> m = (Map<String, Object>) e;
            Map<String, Object> r = (Map<String, Object>) m.get("range");
            spans.add(new int[] {offset(lines, (Map<String, Object>) r.get("start")),
                    offset(lines, (Map<String, Object>) r.get("end")), spans.size()});
            texts.add((String) m.get("newText"));
        }
        spans.sort(Comparator.comparingInt((int[] s) -> s[0]).reversed());
        StringBuilder sb = new StringBuilder(text);
        for (int[] s : spans) {
            sb.replace(s[0], s[1], texts.get(s[2]));
        }
        return sb.toString();
    }

    private static int offset(LineIndex lines, Map<String, Object> position) {
        return lines.offset(((Number) position.get("line")).intValue(), ((Number) position.get("character")).intValue());
    }

    /** @return the edits a code action or workspace edit makes to {@code file:///t.grm} */
    @SuppressWarnings("unchecked")
    public static List<Object> editsOf(Object workspaceEdit) {
        Map<String, Object> changes = (Map<String, Object>) ((Map<String, Object>) workspaceEdit).get("changes");
        return (List<Object>) changes.get("file:///t.grm");
    }

    /** @return the labels of completion items */
    @SuppressWarnings("unchecked")
    public static List<String> labels(List<Object> items) {
        return items.stream().map(i -> (String) ((Map<String, Object>) i).get("label")).toList();
    }

    /** @return the framed bytes of one message */
    public static byte[] frame(Object message) {
        byte[] body = Json.write(message).getBytes(StandardCharsets.UTF_8);
        byte[] head = ("Content-Length: " + body.length + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII);
        byte[] all = new byte[head.length + body.length];
        System.arraycopy(head, 0, all, 0, head.length);
        System.arraycopy(body, 0, all, head.length, body.length);
        return all;
    }

    /** @return the messages found in framed bytes */
    public static List<JsonObject> unframe(byte[] bytes) throws IOException {
        MessageReader reader = new MessageReader(new ByteArrayInputStream(bytes));
        List<JsonObject> out = new ArrayList<>();
        Optional<String> next;
        while ((next = reader.read()).isPresent()) {
            out.add(Json.parseObject(next.get()));
        }
        return out;
    }

    /** @return a request message */
    public static Map<String, Object> request(int id, String method, Object params) {
        return Json.object("jsonrpc", "2.0", "id", id, "method", method, "params", params);
    }

    /** @return a notification message */
    public static Map<String, Object> notification(String method, Object params) {
        return Json.object("jsonrpc", "2.0", "method", method, "params", params);
    }
}
