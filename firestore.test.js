const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_spendflow_123";
const BOB_UID = "bob_spendflow_456";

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

// --- 1. UNAUTHENTICATED ACCESS DENIAL ---

test("Unauthenticated user: denied read and write on all user subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("settings").doc("budget").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("expenses").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").set({
      userId: ALICE_UID,
      categoryId: "cat_petrol",
      categoryName: "Petrol",
      categoryIconKey: "petrol",
      categoryColorHex: "#F59E0B",
      amountCents: 4500,
      note: "Shell station",
      expenseDateEpochDay: 20785,
      yearMonth: "2026-11",
      createdAt: now,
      updatedAt: now,
    })
  );
});

// --- 2. BUDGET SETTINGS CRUD & VALIDATION ---

test("BudgetSettings: owner create, partial update, and security guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("budget");

  // Valid create mirroring Kotlin repository
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      monthlyBudgetCents: 200000,
      alertThresholdPercent: 80,
      alertsEnabled: true,
      currencyCode: "USD",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    settingsRef.update({
      monthlyBudgetCents: 250000,
      alertThresholdPercent: 85,
      updatedAt: updated,
    })
  );

  // Reject ghost field (Shadow Update Test)
  await assertFails(
    settingsRef.update({
      monthlyBudgetCents: 250000,
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject createdAt mutation
  await assertFails(
    settingsRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject threshold outside bounds (50..100)
  await assertFails(
    settingsRef.update({
      alertThresholdPercent: 10,
      updatedAt: updated,
    })
  );

  // Reject future timestamp
  await assertFails(
    settingsRef.update({
      monthlyBudgetCents: 100000,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user isolation: Bob cannot read or modify Alice's settings
  const bobRefToAlice = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("settings")
    .doc("budget");
  await assertFails(bobRefToAlice.get());
  await assertFails(
    bobRefToAlice.update({ monthlyBudgetCents: 100, updatedAt: updated })
  );
});

// --- 3. CATEGORIES CRUD & VALIDATION ---

test("BudgetCategory: owner create, list, update, delete, and anti-spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const catRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("categories")
    .doc("cat_petrol");

  await assertSucceeds(
    catRef.set({
      userId: ALICE_UID,
      name: "Petrol",
      iconKey: "petrol",
      colorHex: "#F59E0B",
      allocatedBudgetCents: 15000,
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository (ordered by sortOrder)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .orderBy("sortOrder")
      .get()
  );

  // Partial update
  await assertSucceeds(
    catRef.update({
      name: "Petrol & Fuel",
      allocatedBudgetCents: 20000,
      updatedAt: updated,
    })
  );

  // Reject @DocumentId 'id' leakage in create payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_extra")
      .set({
        id: "cat_extra",
        userId: ALICE_UID,
        name: "Invalid",
        iconKey: "petrol",
        colorHex: "#F59E0B",
        allocatedBudgetCents: 5000,
        sortOrder: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject negative budget or empty name
  await assertFails(
    catRef.update({
      allocatedBudgetCents: -50,
      updatedAt: updated,
    })
  );
  await assertFails(
    catRef.update({
      name: "",
      updatedAt: updated,
    })
  );

  // Cross-user denial
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("categories").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("categories")
      .doc("cat_petrol")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(catRef.delete());
});

// --- 4. EXPENSES CRUD, QUERIES & VALIDATION ---

test("ExpenseItem: owner create, date-range query, update, delete, and validation bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const expRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("expenses")
    .doc("exp_petrol_1");

  // Valid create mirroring Kotlin repository
  await assertSucceeds(
    expRef.set({
      userId: ALICE_UID,
      categoryId: "cat_petrol",
      categoryName: "Petrol",
      categoryIconKey: "petrol",
      categoryColorHex: "#F59E0B",
      amountCents: 5250,
      note: "Full tank at Shell",
      expenseDateEpochDay: 20785,
      yearMonth: "2026-11",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Empty subcollection list + populated list matching Kotlin repository
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .orderBy("expenseDateEpochDay", "desc")
      .get()
  );

  // Valid partial update
  await assertSucceeds(
    expRef.update({
      amountCents: 5500,
      note: "Full tank + car wash",
      updatedAt: updated,
    })
  );

  // Reject zero or negative amount
  await assertFails(
    expRef.update({
      amountCents: 0,
      updatedAt: updated,
    })
  );

  // Reject malformed yearMonth
  await assertFails(
    expRef.update({
      yearMonth: "2026/11",
      updatedAt: updated,
    })
  );

  // Reject identity spoofing
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_spoof")
      .set({
        userId: BOB_UID,
        categoryId: "cat_petrol",
        categoryName: "Petrol",
        categoryIconKey: "petrol",
        categoryColorHex: "#F59E0B",
        amountCents: 1000,
        note: "",
        expenseDateEpochDay: 20785,
        yearMonth: "2026-11",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user isolation
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("expenses").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("expenses")
      .doc("exp_petrol_1")
      .get()
  );

  // Owner delete succeeds
  await assertSucceeds(expRef.delete());
});
