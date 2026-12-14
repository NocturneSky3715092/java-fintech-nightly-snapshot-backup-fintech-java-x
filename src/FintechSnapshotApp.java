import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.List;

record PaymentEvent(String id, String account, long amountCents, Instant occurredAt) {}
record AuditNotification(String eventId, String decision, String message) {}

final class InfraiClient {
  // Call sites mirror the capability name: infrai.storage.object.presign.
  private final HttpClient http = HttpClient.newHttpClient();
  private final String key = System.getenv("INFRAI_API_KEY");
  private final String base = "https://api.infrai.cc";

  private HttpResponse<String> request(String method, String path, String body) throws Exception {
    if (key == null || key.isBlank()) throw new IllegalStateException("INFRAI_API_KEY is required");
    HttpRequest request = HttpRequest.newBuilder(URI.create(base + path))
        .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
        .header("Authorization", "Bearer " + key)
        .header("Content-Type", "application/json")
        .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private String call(String method, String path, String body) throws Exception {
    HttpResponse<String> response = request(method, path, body);
    String envelope = response.body();
    if (!envelope.contains("\"ok\":true")) throw new IllegalStateException("Infrai request rejected: " + envelope);
    return envelope;
  }

  void createBucket(String bucket) throws Exception {
    call("POST", "/v1/storage/bucket/create", "{\"name\":\"" + bucket + "\"}");
  }

  void cleanup(String bucket, String key) throws Exception {
    HttpResponse<String> deleted = request("DELETE", "/v1/storage/object/delete/" + bucket + "/" + key, null);
    if (deleted.statusCode() != 404 && !deleted.body().contains("\"ok\":true")) {
      throw new IllegalStateException("Object cleanup rejected: " + deleted.body());
    }
    String listing = call("GET", "/v1/storage/object/list/" + bucket, null);
    if (!listing.replaceAll("\\s+", "").contains("\"items\":[]")) {
      throw new IllegalStateException("Object cleanup could not be verified: " + listing);
    }
    call("DELETE", "/v1/storage/bucket/delete/" + bucket, null);
    HttpResponse<String> missing = request("GET", "/v1/storage/object/list/" + bucket, null);
    if (missing.statusCode() != 404) {
      throw new IllegalStateException("Bucket deletion could not be verified: " + missing.body());
    }
    System.out.println("Deleted object and bucket; verified cleanup of " + bucket);
  }

  String presignPut(String bucket, String key, int expiresSeconds) throws Exception {
    String envelope = call("POST", "/v1/storage/object/presign/" + bucket + "/" + key,
        "{\"op\":\"put\",\"expires_seconds\":" + expiresSeconds + ",\"content_type\":\"application/json\"}");
    int start = envelope.indexOf("\"url\":\"") + 7;
    int end = envelope.indexOf('"', start);
    if (start < 7 || end < 0) throw new IllegalStateException("Presign response did not include a URL");
    return envelope.substring(start, end);
  }

  void upload(String url, String json) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create(url)).method("PUT", HttpRequest.BodyPublishers.ofString(json))
        .header("Content-Type", "application/json").build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() >= 300) throw new IllegalStateException("Snapshot upload rejected: " + response.statusCode());
  }
}

public class FintechSnapshotApp {
  static final String BUCKET = "fintech-nightly-snapshots";

  static AuditNotification decide(PaymentEvent event) {
    String decision = event.amountCents() >= 100_000 ? "REVIEW" : "ARCHIVE";
    String message = decision.equals("REVIEW") ? "Amount threshold requires a risk review" : "Payment is within the archive policy";
    return new AuditNotification(event.id(), decision, message);
  }

  static String snapshotJson(List<PaymentEvent> events) {
    StringBuilder out = new StringBuilder("{\"generatedAt\":\"").append(Instant.now()).append("\",\"events\":[");
    for (int i = 0; i < events.size(); i++) {
      PaymentEvent e = events.get(i); AuditNotification n = decide(e);
      if (i > 0) out.append(',');
      out.append("{\"id\":\"").append(e.id()).append("\",\"account\":\"").append(e.account())
          .append("\",\"amountCents\":").append(e.amountCents()).append(",\"decision\":\"").append(n.decision()).append("\"}");
    }
    return out.append("]}").toString();
  }

  public static void main(String[] args) throws Exception {
    List<PaymentEvent> events = List.of(new PaymentEvent("pay-1001", "course-learner-7", 2450, Instant.now()),
        new PaymentEvent("pay-1002", "course-learner-9", 150000, Instant.now()));
    String day = LocalDate.now().toString();
    InfraiClient infrai = new InfraiClient();
    String bucket = BUCKET + "-" + UUID.randomUUID().toString().substring(0, 12);
    infrai.createBucket(bucket);
    System.out.println("Created bucket " + bucket);
    String key = "snapshots/" + day + ".json";
    try {
      String url = infrai.presignPut(bucket, key, 900);
      infrai.upload(url, snapshotJson(events));
      System.out.println("Uploaded " + key + " with " + events.size() + " payment events.");
    } finally {
      infrai.cleanup(bucket, key);
    }
  }
}
