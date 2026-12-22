package catalogue;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

class Catalogue {
    record WorkshopKey(String clubCode, String workshopCode) {}
    record Workshop(String clubCode, String workshopCode, String title, String startsAt, int capacity) {}
    record Report(int accepted, int duplicates, List<String> rejected) {}
    record Snapshot(int schemaVersion, List<Workshop> workshops) {}
    final Map<WorkshopKey,Workshop> rows = new HashMap<>();
    static final ObjectMapper mapper = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private String field(JsonNode row, String name) {
        var value = row.path(name);
        if (!value.isTextual() || value.asText().isBlank()) throw new IllegalArgumentException(name);
        return value.asText().strip();
    }

    Report merge(String source) throws Exception {
        var array = mapper.readTree(source);
        if (!array.isArray()) throw new IllegalArgumentException("Expected a JSON array");
        int duplicates = 0, index = 0, before = rows.size();
        List<String> errors = new ArrayList<>();
        for (var row : array) {
            index++;
            try {
                var key = new WorkshopKey(field(row,"clubCode").toUpperCase(Locale.ROOT),
                        field(row,"workshopCode").toUpperCase(Locale.ROOT));
                var count = row.path("capacity");
                if (!count.isIntegralNumber() || !count.canConvertToInt() || count.intValue() <= 0)
                    throw new IllegalArgumentException("capacity must be a positive integer");
                String time = OffsetDateTime.parse(field(row,"startsAt")).toInstant().toString();
                var item = new Workshop(key.clubCode(),key.workshopCode(),field(row,"title"),time,count.intValue());
                var original = rows.putIfAbsent(key,item);
                if (item.equals(original)) duplicates++;
                else if (original != null) errors.add(index + ": conflicting workshop");
            } catch (RuntimeException e) {
                errors.add(index + ": " + e.getMessage());
            }
        }
        return new Report(rows.size()-before, duplicates, errors);
    }

    void load(String source) throws Exception {
        var root = mapper.readTree(source);
        if (!root.path("schemaVersion").equals(mapper.valueToTree(1))) throw new IllegalArgumentException("Expected v1");
        var result = merge(root.path("workshops").toString());
        if (!result.rejected().isEmpty() || result.duplicates()!=0) throw new IllegalArgumentException("Invalid snapshot");
    }

    String json() throws Exception {
        var sorted = rows.values().stream().sorted(Comparator.comparing(Workshop::clubCode)
                .thenComparing(Workshop::workshopCode)).toList();
        return mapper.writeValueAsString(new Snapshot(1,sorted));
    }

    Map<String,Long> totals() {
        return rows.values().stream().collect(Collectors.groupingBy(Workshop::clubCode,
                TreeMap::new,Collectors.summingLong(Workshop::capacity)));
    }

    void save(Path file) throws Exception {
        Path temp = Files.createTempFile(file.toAbsolutePath().getParent(),"catalogue",".tmp");
        try {
            Files.writeString(temp,json());
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
