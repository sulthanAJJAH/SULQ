const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write any user profile, tx, or eipo", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("eipo_orders").get());
});

test("Owner can create & update UserProfile; rejects cross-user, ghost fields, future timestamps", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Valid create matching Kotlin CloudUserProfile payload
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "SulthanDiviw",
      watchlistCodes: ["BBCA", "BBRI", "ANTM"],
      tradingBalanceIdr: 100000000,
      equityValueIdr: 100000000,
      accountLocked: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid partial update
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      watchlistCodes: ["BBCA", "TLKM"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));

  // Immutable createdAt mutation denied
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    bob.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      watchlistCodes: ["BBCA"],
      tradingBalanceIdr: 100000000,
      equityValueIdr: 100000000,
      accountLocked: false,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Transactions are append-only per owner and cannot be updated", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const txRef = alice.collection("users").doc(ALICE_UID).collection("transactions").doc("TX-001");

  await assertSucceeds(
    txRef.set({
      userId: ALICE_UID,
      type: "DEPOSIT",
      amountIdr: 100000000,
      note: "Saldo Awal",
      timestampWib: "20 Des 2026, 09:00 WIB",
      createdAt: new Date(Date.now() - 5000),
    })
  );

  // Empty/scoped list query succeeds for owner, fails for other
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("transactions").get());

  // Ledger update denied
  await assertFails(txRef.update({ amountIdr: 999999999 }));
});

test("e-IPO order supports completion update and locks terminal COMPLETED state", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = alice.collection("users").doc(ALICE_UID).collection("eipo_orders").doc("EIPO-2026-SLQ8842");
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      orderId: "EIPO-2026-SLQ8842",
      ticker: "SLQN",
      companyName: "PT Solusi Energi Nusantara Tbk",
      statusBadge: "CONFIRMED",
      allocationType: "Pool",
      lotOrdered: 150,
      warrantBonusLots: 30,
      pricePerShare: 240,
      orderValueIdr: 3600000,
      completed: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Complete order
  await assertSucceeds(
    ref.update({
      statusBadge: "COMPLETED",
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Subsequent update after COMPLETED is blocked
  await assertFails(
    ref.update({
      statusBadge: "CONFIRMED",
      completed: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
