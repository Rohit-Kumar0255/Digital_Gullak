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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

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

function buildAliceUser(createdAt = pastDate(10000)) {
  return {
    userId: ALICE_UID,
    displayName: "Aarav Sharma",
    email: "aarav@example.com",
    phoneNumber: "+91 9876543210",
    upiId: "aarav@okicici",
    bankAccountMasked: "HDFC Bank •••• 4821",
    balancePaise: 0,
    totalDepositedPaise: 0,
    totalWithdrawnPaise: 0,
    depositCount: 0,
    goalRemindersEnabled: true,
    monthlySummaryEnabled: true,
    createdAt,
    updatedAt: createdAt,
  };
}

test("Unauthenticated users cannot read or write any Digital Gullak collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(buildAliceUser())
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("goals").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
});

test("User account creation enforces zero starting balance and blocks ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject non-zero initial balance spoofing
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...buildAliceUser(),
      balancePaise: 50000,
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...buildAliceUser(),
      isAdmin: true,
    })
  );

  // Valid creation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAliceUser())
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's Gullak", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAliceUser())
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("transactions").get()
  );
});

test("Deposit & withdrawal ledger rules prevent negative balance and enforce atomic increments", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(userRef.set(buildAliceUser()));

  // Valid deposit increment (+10000 paise = ₹100)
  await assertSucceeds(
    userRef.update({
      balancePaise: 10000,
      totalDepositedPaise: 10000,
      depositCount: 1,
      updatedAt: pastDate(1000),
    })
  );

  // Reject negative balance withdrawal
  await assertFails(
    userRef.update({
      balancePaise: -500,
      totalWithdrawnPaise: 10500,
      updatedAt: pastDate(800),
    })
  );

  // Valid withdrawal decrement (-5000 paise = ₹50)
  await assertSucceeds(
    userRef.update({
      balancePaise: 5000,
      totalWithdrawnPaise: 5000,
      updatedAt: pastDate(500),
    })
  );

  // Reject profile update sneaking in balance mutation
  await assertFails(
    userRef.update({
      displayName: "Aarav Updated",
      balancePaise: 999999,
      updatedAt: pastDate(200),
    })
  );
});

test("Transactions are immutable audit records and mirror Kotlin payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAliceUser())
  );

  const txId = "req_1732899000_ab12";
  const txRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("transactions")
    .doc(txId);

  const now = pastDate(1000);
  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      referenceCode: "GUL-20261129-AB12",
      clientRequestId: txId,
      type: "DEPOSIT",
      status: "SUCCESS",
      mode: "DEMO_VIRTUAL",
      amountPaise: 10000,
      feePaise: 0,
      netAmountPaise: 10000,
      paymentMethod: "Google Pay (UPI)",
      destinationOrSource: "aarav@okicici",
      note: "Morning Gullak deposit",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject @DocumentId "id" inside payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .doc("req_with_id")
      .set({
        id: "req_with_id",
        userId: ALICE_UID,
        referenceCode: "GUL-20261129-CD34",
        clientRequestId: "req_with_id",
        type: "DEPOSIT",
        status: "SUCCESS",
        mode: "DEMO_VIRTUAL",
        amountPaise: 10000,
        feePaise: 0,
        netAmountPaise: 10000,
        paymentMethod: "PhonePe (UPI)",
        destinationOrSource: "aarav@ybl",
        createdAt: now,
        updatedAt: now,
      })
  );

  // Reject update or delete on transactions (audit log immutability)
  await assertFails(txRef.update({ amountPaise: 999999, updatedAt: pastDate(500) }));
  await assertFails(txRef.delete());

  // Subcollection list query succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("transactions")
      .orderBy("createdAt", "desc")
      .get()
  );
});

test("Savings goals and notifications enforce validation, updates, and terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(buildAliceUser())
  );

  const goalRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("goals")
    .doc("goal_diwali");
  const created = pastDate(5000);

  await assertSucceeds(
    goalRef.set({
      userId: ALICE_UID,
      title: "Festival Gold Gullak",
      cadence: "WEEKLY",
      targetAmountPaise: 500000,
      savedAmountPaise: 100000,
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Complete goal
  await assertSucceeds(
    goalRef.update({
      savedAmountPaise: 500000,
      status: "COMPLETED",
      updatedAt: pastDate(1000),
    })
  );

  // Terminal state lock rejects further updates once COMPLETED
  await assertFails(
    goalRef.update({
      savedAmountPaise: 550000,
      updatedAt: pastDate(500),
    })
  );

  // Notifications create & mark read
  const notifRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("notifications")
    .doc("notif_1");

  await assertSucceeds(
    notifRef.set({
      userId: ALICE_UID,
      type: "DEPOSIT_SUCCESS",
      title: "₹100 added to your Gullak",
      message: "Your demo UPI deposit is verified.",
      readFlag: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    notifRef.update({
      readFlag: true,
      updatedAt: pastDate(500),
    })
  );
});
