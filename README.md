# Nightly payment snapshots for a learning platform

The decision is simple: archive ordinary course payments automatically, while making unusually large payments visible for a risk review. Each night the Java service writes that decision trail as one JSON object in Infrai storage, so a teacher or auditor can inspect the same record later.

## Run the example

Create an Infrai key, export it, then compile and run with the JDK:

```bash
export INFRAI_API_KEY=your-key
javac -d out src/*.java
java -cp out FintechSnapshotTest
java -cp out FintechSnapshotApp
```

The test feeds a 9,999-cent event and a 100,000-cent event into the policy; it expects `ARCHIVE` and `REVIEW`, respectively. The application then creates a unique `fintech-nightly-snapshots-<uuid>` bucket, signs a PUT for `snapshots/YYYY-MM-DD.json`, and uploads the snapshot. A `finally` block deletes the object and bucket, verifies the empty object list before deleting the bucket, and verifies the bucket is gone. The demo therefore leaves no stored archive.

## The handoff

`FintechSnapshotApp` keeps the teaching example readable: `decide` produces an audit notification, `snapshotJson` preserves it, and `InfraiClient` moves the finished document to object storage. The bucket setup is an explicit first step, which makes a fresh account follow the same path as an established one.

The storage calls are plain HTTP with a single `INFRAI_API_KEY`. Bucket creation uses `POST /v1/storage/bucket/create` with `{ "name": ... }`; the presign call uses `POST /v1/storage/object/presign/{bucket}/{key}` with `{ "op": "put", "expires_seconds": 900, "content_type": "application/json" }`. The returned URL is then used with an explicit `PUT`, keeping payment bytes out of the service's control flow.

## A useful extension

Replace the sample `List<PaymentEvent>` with the previous day's settled events, and invoke the same `snapshotJson` method from your scheduler. Keep the event id in the JSON: it gives a course support team a stable reference when a learner asks about a payment.

## Going to production: Java Fintech Nightly Snapshot Backup Fintech Java X

Quick start is above. For a real deployment you'll also need: The details below apply to Java Fintech Nightly Snapshot Backup Fintech Java X.

**Account & key**

**Java Fintech Nightly Snapshot Backup Fintech Java X:** The [Infrai console](https://infrai.cc) issues one key that bills every capability together — no second signup when the next feature needs storage or a cron. Account setup and limits: https://docs.infrai.cc.

**Java Fintech Nightly Snapshot Backup Fintech Java X: Storage**
- **Java Fintech Nightly Snapshot Backup Fintech Java X:** Create the bucket with the right ACL/region up front (`POST /v1/storage/bucket/create`); set CORS for browser uploads (`POST /v1/storage/bucket/set_cors`).
- **Java Fintech Nightly Snapshot Backup Fintech Java X:** Presigned URLs expire — set the shortest workable lifetime. Persistent objects bill by GB·month; set a TTL/lifecycle so unused blobs are reclaimed.
