import java.time.Instant;

public class FintechSnapshotTest {
  public static void main(String[] args) {
    AuditNotification low = FintechSnapshotApp.decide(new PaymentEvent("p1", "learner", 9999, Instant.EPOCH));
    AuditNotification high = FintechSnapshotApp.decide(new PaymentEvent("p2", "learner", 100000, Instant.EPOCH));
    if (!low.decision().equals("ARCHIVE") || !high.decision().equals("REVIEW")) throw new AssertionError("risk policy changed");
    System.out.println("risk policy test passed");
  }
}
