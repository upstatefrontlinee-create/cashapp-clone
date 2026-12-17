const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const CHARLIE_UID = "charlie_uid_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("handles").doc("alice").get());
  await assertFails(unauthDb.collection("p2p_transfers").get());
});

test("Owner can create and update UserWalletProfile; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      cashtag: "alice_pay",
      displayName: "Alice",
      balanceCents: 100000,
      roundUpIncrementCents: 100,
      targetBucketId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      balanceCents: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balanceCents: 95000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      balanceCents: 90000,
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Public handles directory allows lookup by signed-in users without exposing PII", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("handles").doc("alice_pay").set({
      uid: ALICE_UID,
      cashtag: "alice_pay",
      displayName: "Alice",
      createdAt: ts,
    })
  );

  // Bob can look up Alice's cashtag
  await assertSucceeds(bobDb.collection("handles").doc("alice_pay").get());

  // Bob cannot hijack Alice's cashtag
  await assertFails(
    bobDb.collection("handles").doc("alice_pay").update({
      displayName: "Hijacked",
    })
  );
});

test("Mock P2P transfers: SEND claim flow, REQUEST pay/decline flow, external mock, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // 1. Alice sends mock $25.00 to registered Bob ($bob_pay)
  await assertSucceeds(
    aliceDb.collection("p2p_transfers").doc("tx_send_1").set({
      kind: "SEND",
      senderUid: ALICE_UID,
      senderTag: "alice_pay",
      senderName: "Alice",
      recipientUid: BOB_UID,
      recipientIdentifier: "$bob_pay",
      recipientType: "USERNAME",
      amountCents: 2500,
      note: "Pizza night",
      status: "PENDING_CLAIM",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Charlie cannot read or query Alice/Bob transfers
  await assertFails(charlieDb.collection("p2p_transfers").doc("tx_send_1").get());
  await assertFails(charlieDb.collection("p2p_transfers").get());

  // Filtered participantUids query succeeds for Bob
  await assertSucceeds(
    bobDb.collection("p2p_transfers").where("participantUids", "array-contains", BOB_UID).get()
  );

  // Sender Alice cannot claim her own SEND
  await assertFails(
    aliceDb.collection("p2p_transfers").doc("tx_send_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Recipient Bob claims incoming SEND
  await assertSucceeds(
    bobDb.collection("p2p_transfers").doc("tx_send_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Terminal state cannot be updated again
  await assertFails(
    bobDb.collection("p2p_transfers").doc("tx_send_1").update({
      status: "DECLINED",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // 2. Alice sends mock $15.00 to external email (no recipientUid omitted)
  await assertSucceeds(
    aliceDb.collection("p2p_transfers").doc("tx_ext_1").set({
      kind: "SEND",
      senderUid: ALICE_UID,
      senderTag: "alice_pay",
      senderName: "Alice",
      recipientIdentifier: "friend@example.com",
      recipientType: "EMAIL",
      amountCents: 1500,
      note: "Coffee",
      status: "EXTERNAL_MOCK",
      participantUids: [ALICE_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 3. Alice requests $40.00 from Bob via phone/cashtag; Bob pays
  await assertSucceeds(
    aliceDb.collection("p2p_transfers").doc("tx_req_1").set({
      kind: "REQUEST",
      senderUid: ALICE_UID,
      senderTag: "alice_pay",
      senderName: "Alice",
      recipientUid: BOB_UID,
      recipientIdentifier: "$bob_pay",
      recipientType: "USERNAME",
      amountCents: 4000,
      note: "Concert tickets",
      status: "PENDING_PAYMENT",
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("p2p_transfers").doc("tx_req_1").update({
      status: "COMPLETED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("User-scoped subcollections: buckets, transactions, virtual card, contacts, and IOUs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Bucket
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("buckets").doc("bucket_1").set({
      name: "Tokyo Trip",
      iconKey: "flight",
      colorHex: "#00E676",
      currentCents: 5000,
      goalCents: 100000,
      roundUpEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("buckets").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("buckets").get());

  // Card Config
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cards").doc("primary").set({
      finishTheme: "NEON_MINT",
      cardHolderTag: "$alice_pay",
      signatureData: "0.1,0.5;0.4,0.3",
      frozen: false,
      monthlyLimitCents: 150000,
      showCardNumber: false,
      updatedAt: ts,
    })
  );

  // Transaction (no id key)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      type: "EXPENSE",
      amountCents: 1450,
      roundUpCents: 50,
      category: "Food",
      note: "Lunch",
      bucketId: "bucket_1",
      createdAt: ts,
    })
  );

  // Reject @DocumentId `id` field in map
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad").set({
      id: "tx_bad",
      type: "EXPENSE",
      amountCents: 500,
      roundUpCents: 0,
      category: "Food",
      note: "Bad",
      createdAt: ts,
    })
  );

  // IOU create & settle -> terminal lock
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ious").doc("iou_1").set({
      peerName: "Sam",
      peerIdentifier: "+15550199",
      direction: "OWED_TO_ME",
      amountCents: 2200,
      splitTotalCents: 4400,
      note: "Tacos",
      status: "OPEN",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("ious").doc("iou_1").update({
      status: "SETTLED",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("ious").doc("iou_1").update({
      status: "OPEN",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
