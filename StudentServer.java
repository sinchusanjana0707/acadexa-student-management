import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

public class StudentServer {

    private static final int PORT = 8084;
    private static final Path DATA_FILE = Paths.get("students.dat");
    private static final Path PUBLIC_DIR = Paths.get("public").toAbsolutePath().normalize();

    private static List<Map<String, String>> students = new ArrayList<>();

    private static final String[] FIELDS = {
        "usn", "name", "department", "semester", "phone",
        "email", "father", "mother", "age", "marks",
        "gender", "address"
    };

    public static void main(String[] args) throws Exception {
        loadStudents();

        HttpServer server = HttpServer.create(
            new InetSocketAddress(PORT), 0
        );

        server.createContext("/students", StudentServer::handleStudents);
        server.createContext("/", StudentServer::serveFiles);

        server.setExecutor(null);
        server.start();

        System.out.println("ACADEXA server started!");
        System.out.println("Open: http://localhost:" + PORT);
        System.out.println("Saved student records: " + students.size());
    }

    private static synchronized void handleStudents(HttpExchange ex)
            throws IOException {

        ex.getResponseHeaders().set(
            "Content-Type", "application/json; charset=UTF-8"
        );

        String method = ex.getRequestMethod();

        try {
            if (method.equals("GET")) {
                send(ex, 200, toJson(students));
                return;
            }

            if (method.equals("POST")) {
                Map<String, String> student = parseJson(readBody(ex));

                for (String field : FIELDS) {
                    if (!student.containsKey(field)) {
                        send(ex, 400, error("Missing field: " + field));
                        return;
                    }
                }

                if (student.get("usn").isBlank()
                        || student.get("name").isBlank()) {
                    send(ex, 400, error("USN and name are required."));
                    return;
                }

                if (students.size() >= 1000) {
                    send(ex, 400, error("Maximum limit of 1000 students reached."));
                    return;
                }

                if (findStudent(student.get("usn")) != null) {
                    send(ex, 409, error("This USN already exists."));
                    return;
                }

                students.add(student);
                saveStudents();
                send(ex, 201, "{\"message\":\"Student registered successfully.\"}");
                return;
            }

            if (method.equals("PUT")) {
                Map<String, String> updated = parseJson(readBody(ex));
                String originalUsn = updated.remove("originalUsn");

                if (originalUsn == null) {
                    send(ex, 400, error("Original USN is missing."));
                    return;
                }

                Map<String, String> existing = findStudent(originalUsn);

                if (existing == null) {
                    send(ex, 404, error("Student not found."));
                    return;
                }

                for (String field : FIELDS) {
                    if (!updated.containsKey(field)) {
                        send(ex, 400, error("Missing field: " + field));
                        return;
                    }
                }

                Map<String, String> duplicate = findStudent(updated.get("usn"));
                if (duplicate != null && duplicate != existing) {
                    send(ex, 409, error("That USN belongs to another student."));
                    return;
                }

                existing.putAll(updated);
                saveStudents();
                send(ex, 200, "{\"message\":\"Student updated successfully.\"}");
                return;
            }

            if (method.equals("DELETE")) {
                String usn = queryValue(ex.getRequestURI(), "usn");
                Map<String, String> student = findStudent(usn);

                if (student == null) {
                    send(ex, 404, error("Student not found."));
                    return;
                }

                students.remove(student);
                saveStudents();
                send(ex, 200, "{\"message\":\"Student deleted successfully.\"}");
                return;
            }

            send(ex, 405, error("Method not allowed."));

        } catch (Exception e) {
            e.printStackTrace();
            send(ex, 500, error("Server error: " + e.getMessage()));
        }
    }

    private static void serveFiles(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();

        if (path.equals("/")) {
            path = "/index.html";
        }

        Path file = PUBLIC_DIR.resolve(path.substring(1)).normalize();

        if (!file.startsWith(PUBLIC_DIR) || !Files.exists(file)
                || Files.isDirectory(file)) {
            byte[] message = "404 - File not found".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(404, message.length);
            ex.getResponseBody().write(message);
            ex.close();
            return;
        }

        String type = "text/plain; charset=UTF-8";
        String name = file.toString().toLowerCase();

        if (name.endsWith(".html")) type = "text/html; charset=UTF-8";
        else if (name.endsWith(".css")) type = "text/css; charset=UTF-8";
        else if (name.endsWith(".js")) type = "application/javascript; charset=UTF-8";
        else if (name.endsWith(".json")) type = "application/json; charset=UTF-8";

        ex.getResponseHeaders().set("Content-Type", type);
        byte[] content = Files.readAllBytes(file);
        ex.sendResponseHeaders(200, content.length);
        ex.getResponseBody().write(content);
        ex.close();
    }

    private static String readBody(HttpExchange ex) throws IOException {
        return new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseJson(String json) {
        Map<String, String> result = new LinkedHashMap<>();

        Pattern pattern = Pattern.compile(
            "\"((?:\\\\.|[^\"\\\\])*)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\""
        );

        Matcher matcher = pattern.matcher(json);

        while (matcher.find()) {
            result.put(unescape(matcher.group(1)), unescape(matcher.group(2)));
        }

        return result;
    }

    private static String unescape(String value) {
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);

            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);

                switch (next) {
                    case 'n': result.append('\n'); break;
                    case 'r': result.append('\r'); break;
                    case 't': result.append('\t'); break;
                    case '"': result.append('"'); break;
                    case '\\': result.append('\\'); break;
                    case 'b': result.append('\b'); break;
                    case 'f': result.append('\f'); break;
                    default: result.append(next);
                }
            } else {
                result.append(c);
            }
        }

        return result.toString();
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
    }

    private static String toJson(List<Map<String, String>> list) {
        StringBuilder json = new StringBuilder("[");
        boolean firstStudent = true;

        for (Map<String, String> student : list) {
            if (!firstStudent) json.append(",");
            firstStudent = false;

            json.append("{");
            boolean firstField = true;

            for (String field : FIELDS) {
                if (!firstField) json.append(",");
                firstField = false;

                json.append("\"").append(field).append("\":\"")
                    .append(escape(student.getOrDefault(field, "")))
                    .append("\"");
            }

            json.append("}");
        }

        return json.append("]").toString();
    }

    private static String error(String message) {
        return "{\"error\":\"" + escape(message) + "\"}";
    }

    private static Map<String, String> findStudent(String usn) {
        for (Map<String, String> student : students) {
            if (student.getOrDefault("usn", "").equalsIgnoreCase(usn)) {
                return student;
            }
        }
        return null;
    }

    private static String queryValue(URI uri, String key) {
        String query = uri.getRawQuery();
        if (query == null) return "";

        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2 && pair[0].equals(key)) {
                try {
                    return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    return pair[1];
                }
            }
        }

        return "";
    }

    @SuppressWarnings("unchecked")
    private static void loadStudents() {
        if (!Files.exists(DATA_FILE)) return;

        try (ObjectInputStream input = new ObjectInputStream(
                Files.newInputStream(DATA_FILE))) {
            students = (List<Map<String, String>>) input.readObject();
            System.out.println("Student records loaded from students.dat");
        } catch (Exception e) {
            System.out.println("Could not load saved records: " + e.getMessage());
            students = new ArrayList<>();
        }
    }

    private static void saveStudents() throws IOException {
        try (ObjectOutputStream output = new ObjectOutputStream(
                Files.newOutputStream(DATA_FILE))) {
            output.writeObject(students);
        }
    }

    private static void send(HttpExchange ex, int status, String response)
            throws IOException {
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }
}